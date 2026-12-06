package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.context.AcceptedTargets;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.prompt.Reseed;
import ua.bookloom.pipeline.run.RoutedCalls;
import ua.bookloom.pipeline.run.RunEnd;
import ua.bookloom.pipeline.run.RunSettings;
import ua.bookloom.pipeline.run.RunSinks;
import ua.bookloom.pipeline.run.RunStores;
import ua.bookloom.pipeline.run.Step;

/**
 * The merge at Max on a large model (design D22), before the proofread windows: each marked paragraph — both tiers of
 * the mark list — that no proofread verdict holds yet is drafted twice more with new seeds, and its stored text and
 * the two drafts go to one merge call. The merged text is kept when it passes the hard gates and adds no blocking or
 * repair-level finding; a kept merge leaves both proofread rounds. A refused or unusable merge keeps the text and is
 * read in its window as without the merge. Each paragraph is one PROOFREAD step; its calls are routed like a window's,
 * and a stop asked for is honoured between paragraphs.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
final class MergePass {

    private static final String STEP_LABEL = "merge";
    private static final String KEY_PREFIX = "m:";
    private static final String MERGED = "merged";
    private static final String REFUSED = "merge refused: ";

    private final ProofreadStage.Windows tools;
    private final RunSettings settings;
    private final RunSinks sinks;
    private final RunStores stores;
    private final RevisionWriter writer;

    /**
     * What the pass left for the windows.
     *
     * @param end how a stop or a failure ended the run, or null when the pass ran through
     * @param state the state the windows read, the kept merges out of its marks and its records as now stored
     */
    record Merged(@Nullable RunEnd end, ProofreadWindowPass.State state) {}

    /** How one paragraph's merge ended. */
    private enum Outcome {
        KEPT,
        REFUSED,
        UNUSABLE,
        /** The segment changed while the calls were out, so nothing was stored. */
        STALE;

        // A refused merge is a decision reached, as a window that keeps nothing is; only no decision fails the step.
        StepResult stepResult() {
            return this == KEPT || this == REFUSED ? StepResult.DONE : StepResult.FAILED;
        }
    }

    /** One paragraph to merge: the opened segment, its stored record and the masked text in place. */
    private record Paragraph(Segment segment, SegmentRecord record, String current) {}

    MergePass(
            final ProofreadStage.Windows tools,
            final RunSettings settings,
            final RunSinks sinks,
            final RunStores stores,
            final RevisionWriter writer) {
        this.tools = Objects.requireNonNull(tools, "tools");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.sinks = Objects.requireNonNull(sinks, "sinks");
        this.stores = Objects.requireNonNull(stores, "stores");
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    /**
     * Merges the marked paragraphs when the dial is Max and the model is large.
     *
     * @param state the non-null state the code part left
     * @param progress the non-null progress a pause reports
     * @return the state the windows read, or how a stop or a failure ended the run
     */
    Merged run(final ProofreadWindowPass.State state, final Supplier<JobProgress> progress) {
        final ProofreadCoverage coverage = settings.dial().proofreadCoverage();
        final ModelProfile.Tier tier = tools.planner().profile().tier();
        if (coverage != ProofreadCoverage.MARKED_AND_DOUBTFUL_THEN_EVERY_PARAGRAPH || tier != ModelProfile.Tier.LARGE) {
            log.debug("No merge pass: coverage={} tier={}", coverage, tier);
            return new Merged(null, state);
        }
        final List<Paragraph> paragraphs = paragraphs(state);
        log.info(
                "Merge pass started project={} marked={} toMerge={}",
                settings.projectId(),
                state.marks().size(),
                paragraphs.size());
        tools.call().steps().planned(StepKind.PROOFREAD, paragraphs.size(), false);
        final Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        final ProofreadJudge judge = ProofreadJudge.over(settings, state.book(), tools);
        for (final Paragraph paragraph : paragraphs) {
            final Optional<RunEnd> end = stopped(paragraph)
                    .or(() -> merged(paragraph, state, judge, progress)
                            .fold(outcome -> counted(counts, outcome), Optional::of));
            if (end.isPresent()) {
                return new Merged(end.get(), state);
            }
        }
        ended(counts);
        return after(state);
    }

    private void ended(final Map<Outcome, Integer> counts) {
        log.info(
                "Merge pass ended project={} kept={} refused={} unusable={} stale={}",
                settings.projectId(),
                counts.getOrDefault(Outcome.KEPT, 0),
                counts.getOrDefault(Outcome.REFUSED, 0),
                counts.getOrDefault(Outcome.UNUSABLE, 0),
                counts.getOrDefault(Outcome.STALE, 0));
    }

    // Both tiers of the mark list, a paragraph the machine still owns, holding no verdict yet: a Continue never merges
    // a paragraph twice, and a paragraph a window already read is not merged after it. A paragraph with an open
    // deferral is left to its window, which settles a gender now known; a merge would leave it open.
    private List<Paragraph> paragraphs(final ProofreadWindowPass.State state) {
        final Map<String, SegmentRecord> byId = byId(state.records());
        final Map<String, Segment> segments = new HashMap<>();
        MarkList.storySegments(state.book().document()).forEach(segment -> segments.put(segment.id(), segment));
        final Set<SegmentKind> kept = state.book().brief().alsoTranslate().keptKinds();
        final Set<String> deferred =
                state.open().stream().map(Deferral::segmentId).collect(Collectors.toSet());
        final List<Paragraph> paragraphs = new ArrayList<>();
        state.marks().stream()
                .filter(mark -> isFreeOfDeferrals(mark, deferred))
                .forEach(mark -> paragraphOf(mark, byId.get(mark.segmentId()), segments.get(mark.segmentId()), kept)
                        .ifPresent(paragraphs::add));
        return paragraphs;
    }

    private static boolean isFreeOfDeferrals(final Mark mark, final Set<String> deferred) {
        final boolean free = !deferred.contains(mark.segmentId());
        if (!free) {
            log.debug("Merge candidate segmentId={} skipped: an open deferral is left to its window", mark.segmentId());
        }
        return free;
    }

    private static Optional<Paragraph> paragraphOf(
            final Mark mark,
            final @Nullable SegmentRecord record,
            final @Nullable Segment segment,
            final Set<SegmentKind> kept) {
        final @Nullable String current = record == null ? null : record.maskedMachineTarget();
        if (record == null || segment == null || current == null || !isMergeable(record, kept)) {
            log.debug("Merge candidate segmentId={} tier={} mergeable=false", mark.segmentId(), mark.tier());
            return Optional.empty();
        }
        log.debug("Merge candidate segmentId={} tier={} mergeable=true", mark.segmentId(), mark.tier());
        return Optional.of(new Paragraph(segment, record, current));
    }

    private static boolean isMergeable(final SegmentRecord record, final Set<SegmentKind> kept) {
        return MarkList.isFocusable(record, kept) && !RevisionBase.isPersons(record) && record.proofread() == null;
    }

    private Optional<RunEnd> stopped(final Paragraph paragraph) {
        if (!sinks.boundaries().isStopRequested()) {
            return Optional.empty();
        }
        log.info(
                "Proofread stage stopped before the merge of {} project={}",
                paragraph.segment().id(),
                settings.projectId());
        return Optional.of(new RunEnd(JobState.CANCELLED, null, null));
    }

    private static Optional<RunEnd> counted(final Map<Outcome, Integer> counts, final Outcome outcome) {
        counts.merge(outcome, 1, Integer::sum);
        return Optional.empty();
    }

    // One PROOFREAD step: two extra drafts, the merge call, the judgement and its record.
    private Step<Outcome> merged(
            final Paragraph paragraph,
            final ProofreadWindowPass.State state,
            final ProofreadJudge judge,
            final Supplier<JobProgress> progress) {
        final String id = paragraph.segment().id();
        final String key = KEY_PREFIX + id;
        tools.call().steps().started(StepKind.PROOFREAD, STEP_LABEL, key, id);
        final Step<Outcome> step = drafts(paragraph, state, progress)
                .fold(
                        drafts -> drafts.isEmpty()
                                ? refused(paragraph, Outcome.UNUSABLE, "draft")
                                : mergedFrom(paragraph, drafts, state, judge, progress),
                        Step.Stopped::new);
        tools.call().steps().ended(StepKind.PROOFREAD, key, stepResult(step));
        return step;
    }

    private static StepResult stepResult(final Step<Outcome> step) {
        return switch (step) {
            case Step.Done<Outcome>(final Outcome outcome) -> outcome.stepResult();
            case Step.Stopped<Outcome>(final RunEnd end) ->
                end.state() == JobState.CANCELLED ? StepResult.STOPPED : StepResult.FAILED;
        };
    }

    // The text in place first, then the two reseeded drafts; empty when a draft gave no usable text.
    private Step<List<String>> drafts(
            final Paragraph paragraph, final ProofreadWindowPass.State state, final Supplier<JobProgress> progress) {
        final Map<String, SegmentRecord> byId = byId(state.records());
        final AcceptedTargets accepted =
                id -> Result.ok(Optional.ofNullable(byId.get(id)).flatMap(AcceptedTargets::of));
        final Segment segment = paragraph.segment();
        final List<String> drafts = new ArrayList<>(List.of(paragraph.current()));
        for (final Reseed reseed : Reseed.MERGE_DRAFTS) {
            final Step<DraftOutcome> step = routed(
                    progress,
                    segment.id(),
                    "d" + drafts.size(),
                    () -> tools.merge().extraDraft(segment, segment.unit(), accepted, reseed),
                    error -> new DraftOutcome.FlaggedAtOnce(segment, segment.masked(), List.of(), error));
            if (step instanceof Step.Stopped<DraftOutcome>(final RunEnd end)) {
                return new Step.Stopped<>(end);
            }
            final @Nullable String draft =
                    step instanceof Step.Done<DraftOutcome>(final DraftOutcome outcome) ? maskedFormOf(outcome) : null;
            log.debug("Merge extra draft segmentId={} draft={} usable={}", segment.id(), drafts.size(), draft != null);
            if (draft == null) {
                return new Step.Done<>(List.of());
            }
            drafts.add(draft);
        }
        return new Step.Done<>(drafts);
    }

    private static @Nullable String maskedFormOf(final DraftOutcome outcome) {
        return outcome instanceof DraftOutcome.Drafted drafted ? drafted.maskedForm() : null;
    }

    private Step<Outcome> mergedFrom(
            final Paragraph paragraph,
            final List<String> drafts,
            final ProofreadWindowPass.State state,
            final ProofreadJudge judge,
            final Supplier<JobProgress> progress) {
        final Segment segment = paragraph.segment();
        final Step<Optional<String>> step = routed(
                progress,
                segment.id(),
                STEP_LABEL,
                () -> tools.merge().merge(segment, state.book().glossary(), drafts),
                error -> Optional.empty());
        return switch (step) {
            case Step.Stopped<Optional<String>>(final RunEnd end) -> new Step.Stopped<>(end);
            case Step.Done<Optional<String>>(final Optional<String> merged) ->
                merged.map(text -> judged(paragraph, judge.judgeMerge(segment, paragraph.current(), text)))
                        .orElseGet(() -> refused(paragraph, Outcome.UNUSABLE, "reply"));
        };
    }

    private Step<Outcome> judged(final Paragraph paragraph, final ProofreadJudge.Judged judged) {
        return switch (judged) {
            case ProofreadJudge.Judged.Keep keep -> kept(paragraph, keep);
            case ProofreadJudge.Judged.Reject(final String reason) ->
                refused(paragraph, Outcome.REFUSED, ProofreadJudge.vetoOf(reason));
        };
    }

    // The verdict keeps the text, status and findings before, as a kept window rewrite does, so Undo proofread works.
    private Step<Outcome> kept(final Paragraph paragraph, final ProofreadJudge.Judged.Keep keep) {
        final SegmentRecord record = paragraph.record();
        final ProofreadVerdict verdict = new ProofreadVerdict(
                WindowFingerprint.merge(paragraph.segment(), paragraph.current()),
                ProofreadOutcome.KEPT,
                MERGED,
                record.machineTarget(),
                record.status(),
                record.maskedMachineTarget(),
                record.findings());
        log.debug("Merge kept segmentId={} statusBefore={}", record.segmentId(), record.status());
        log.trace(
                "Merge kept segmentId={} text={}",
                record.segmentId(),
                keep.restored().maskedForm());
        return stored(writer.storeMerge(record, keep.restored(), keep.qa(), verdict), Outcome.KEPT);
    }

    // A refused merge's verdict is no reading, so the paragraph's window reads it as without the merge.
    private Step<Outcome> refused(final Paragraph paragraph, final Outcome outcome, final String why) {
        log.warn(
                "Merge refused segmentId={} outcome={} veto={}",
                paragraph.segment().id(),
                outcome,
                why);
        final ProofreadVerdict verdict = new ProofreadVerdict(
                WindowFingerprint.merge(paragraph.segment(), paragraph.current()),
                ProofreadOutcome.REJECTED,
                REFUSED + why);
        return stored(writer.storeVerdict(paragraph.record(), verdict), outcome);
    }

    private static Step<Outcome> stored(final Result<RevisionWriter.Stored> stored, final Outcome outcome) {
        if (stored.isErr()) {
            final AppError error = Objects.requireNonNull(stored.error(), "error");
            log.debug("Merge not stored code={}", error.code());
            return new Step.Stopped<>(new RunEnd(JobState.FAILED, error, null));
        }
        if (stored.data() == RevisionWriter.Stored.STALE) {
            log.warn("Merge left undecided: the segment changed while its calls were out; outcome was {}", outcome);
            return new Step.Done<>(Outcome.STALE);
        }
        return new Step.Done<>(outcome);
    }

    private <T> Step<T> routed(
            final Supplier<JobProgress> progress,
            final String segmentId,
            final String part,
            final Supplier<Result<T>> call,
            final Function<AppError, T> flag) {
        final String name = KEY_PREFIX + segmentId + ":" + part;
        return tools.routed()
                .untilAnsweredOrFlagged(progress, segmentId, new RoutedCalls.StepName(STEP_LABEL, name), call, flag);
    }

    // The windows read the records as now stored, and no mark of a kept merge.
    private Merged after(final ProofreadWindowPass.State state) {
        final Result<List<SegmentRecord>> now = stores.segments().all(settings.projectId());
        if (now.isErr()) {
            return new Merged(new RunEnd(JobState.FAILED, Objects.requireNonNull(now.error(), "error"), null), state);
        }
        final List<SegmentRecord> records = Objects.requireNonNull(now.data(), "records");
        final Map<String, SegmentRecord> byId = byId(records);
        final List<Mark> marks = state.marks().stream()
                .filter(mark -> !WindowFingerprint.isKeptMerge(proofreadOf(byId.get(mark.segmentId()))))
                .toList();
        log.debug(
                "Merge pass marks for the windows={} droppedAsKeptMerges={}",
                marks.size(),
                state.marks().size() - marks.size());
        return new Merged(null, new ProofreadWindowPass.State(state.book(), records, state.open(), marks));
    }

    private static @Nullable ProofreadVerdict proofreadOf(final @Nullable SegmentRecord record) {
        return record == null ? null : record.proofread();
    }

    private static Map<String, SegmentRecord> byId(final List<SegmentRecord> records) {
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.putIfAbsent(record.segmentId(), record));
        return byId;
    }
}
