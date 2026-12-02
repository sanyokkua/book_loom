package ua.bookloom.pipeline.run;

import static ua.bookloom.util.contract.ArgNames.ERROR;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.document.Unit;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.heal.ChunkDecider;
import ua.bookloom.pipeline.heal.DraftOutcome;

/**
 * Makes the one more single draft of each segment that ended FLAGGED with no translation, once the last pending
 * segment is decided and before the consistency pass and the final audit read the text
 * ({@code specs/translation-pipeline/spec.md} "Draft once more a segment that ended with no translation"). It reads the
 * stored records itself, so the work list stays the list of pending segments, and it draws one chunk of one per
 * candidate so each draft sees the window, names and memory a first draft of that segment would see. A draft is decided
 * by the checks and the acceptance rule with no repair call and stored with the path {@code LAST_DRAFT}, whatever its
 * outcome, which is what keeps a paragraph the model cannot translate from costing a call on every Continue.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
final class LastDrafts {

    /** What a last draft came to, for the one summary line. */
    private enum Fate {
        ACCEPTED,
        KEPT_FLAGGED,
        NO_TRANSLATION;

        static Fate of(final SegmentRecord record) {
            if (record.status() != SegmentStatus.FLAGGED) {
                return ACCEPTED;
            }
            return record.machineTarget() != null ? KEPT_FLAGGED : NO_TRANSLATION;
        }
    }

    private final RunSteps steps;
    private final ChunkPlanner planner;
    private final RunStores stores;
    private final RunSinks sinks;
    private final Document document;
    private final ChunkDrafting drafting;
    private final ChunkDeciding deciding;
    private final LastDraftRecords records;

    LastDrafts(
            final RunSteps steps,
            final ChunkPlanner planner,
            final RunStores stores,
            final RunSinks sinks,
            final Document document,
            final ChunkDrafting drafting,
            final ChunkDeciding deciding) {
        this.steps = Objects.requireNonNull(steps, "steps");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.stores = Objects.requireNonNull(stores, "stores");
        this.sinks = Objects.requireNonNull(sinks, "sinks");
        this.document = Objects.requireNonNull(document, "document");
        this.drafting = Objects.requireNonNull(drafting, "drafting");
        this.deciding = Objects.requireNonNull(deciding, "deciding");
        this.records = new LastDraftRecords(stores.segments(), planner.settings(), steps.gate());
    }

    /**
     * Makes the last drafts and commits them together.
     *
     * @param work the non-null work list of the run, which no pending segment is left in
     * @return empty once every candidate has its draft and the decisions are stored, or how a stop, a pause or a
     *     failure ended the run, in which case the run's own ending stores the decisions made so far
     */
    Optional<RunEnd> run(final WorkList work) {
        Objects.requireNonNull(work, "work");
        final String projectId = planner.settings().projectId();
        final Result<List<WorkItem>> read = candidates(projectId);
        if (read.isErr()) {
            return Optional.of(RoutedCalls.failedBy(Objects.requireNonNull(read.error(), ERROR)));
        }
        final List<WorkItem> candidates = Objects.requireNonNull(read.data(), "candidates");
        log.debug("Last draft candidates project={} count={}", projectId, candidates.size());
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        log.info("Last drafts starting project={} candidates={}", projectId, candidates.size());
        final Map<Fate, Integer> tally = new EnumMap<>(Fate.class);
        for (final WorkItem candidate : candidates) {
            final Optional<RunEnd> end = SegmentLogContext.within(
                    candidate.segment().id(), () -> draftOne(work, projectId, candidate, tally));
            if (end.isPresent()) {
                log.info(
                        "Last drafts ended early project={} end={} made={}",
                        projectId,
                        end.get().state(),
                        tally);
                return end;
            }
        }
        return committed(projectId, candidates.size(), tally);
    }

    private Result<List<WorkItem>> candidates(final String projectId) {
        return WorkList.keptKinds(stores, projectId)
                .flatMap(kept -> stores.segments().all(projectId).map(records -> candidates(records, kept)));
    }

    // Reading order is the book's: the body units, then the auxiliary unit, as the work list walks them.
    private List<WorkItem> candidates(final List<SegmentRecord> records, final Set<SegmentKind> kept) {
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final List<Unit> ordered = new ArrayList<>(
                document.units().stream().filter(unit -> !unit.isAuxiliary()).toList());
        document.units().stream().filter(Unit::isAuxiliary).forEach(ordered::add);
        final List<WorkItem> items = new ArrayList<>();
        for (int section = 0; section < ordered.size(); section++) {
            for (final Segment segment : ordered.get(section).segments()) {
                final SegmentRecord record = byId.get(segment.id());
                if (record != null && record.isAwaitingLastDraft() && !record.isKeptAsSource(kept)) {
                    items.add(new WorkItem(segment, section, record));
                }
            }
        }
        return items;
    }

    private Optional<RunEnd> draftOne(
            final WorkList work, final String projectId, final WorkItem candidate, final Map<Fate, Integer> tally) {
        final String segmentId = candidate.segment().id();
        // The person may have edited or reviewed the segment while the run was paused on an earlier candidate.
        final Result<Optional<SegmentRecord>> stored = stores.segments().find(projectId, segmentId);
        if (stored.isErr()) {
            return Optional.of(RoutedCalls.failedBy(Objects.requireNonNull(stored.error(), ERROR)));
        }
        final Optional<SegmentRecord> now = Objects.requireNonNull(stored.data(), "stored");
        if (now.isEmpty() || !now.get().isAwaitingLastDraft()) {
            log.debug("Last draft skipped segmentId={}: it no longer awaits one", segmentId);
            return Optional.empty();
        }
        final Optional<RunEnd> end = draft(work, new WorkItem(candidate.segment(), candidate.section(), now.get()));
        if (end.isEmpty()) {
            sinks.pending().held(segmentId).map(Fate::of).ifPresent(fate -> tally.merge(fate, 1, Integer::sum));
        }
        return end;
    }

    private Optional<RunEnd> draft(final WorkList work, final WorkItem item) {
        final ChunkPlanner.Next next = planner.walk(List.of(item)).next();
        final Result<PromptRequests> read = PromptRequests.read(
                stores.glossary(),
                stores.lexicon(),
                planner.settings(),
                next.chunk(),
                steps.gate(),
                new PromptRequests.Steps(steps.translator(), steps.batch(), steps.planner()));
        if (read.isErr()) {
            return Optional.of(RoutedCalls.failedBy(Objects.requireNonNull(read.error(), ERROR)));
        }
        final Current chunk =
                Current.of(work, List.of(item), Objects.requireNonNull(read.data(), "requests"), next.budget());
        return switch (drafting.lastDraft(chunk, item)) {
            case Step.Stopped<DraftOutcome>(final RunEnd stopped) -> Optional.of(stopped);
            case Step.Done<DraftOutcome>(final DraftOutcome outcome) -> {
                final ChunkDecider decider = steps.loop()
                        .startLastDraft(
                                List.of(outcome), chunk.loop(), chunk.inputs().gate(), steps.calls());
                yield deciding.decideLast(chunk, item, decider, records);
            }
        };
    }

    private Optional<RunEnd> committed(final String projectId, final int candidates, final Map<Fate, Integer> tally) {
        final Result<Integer> flushed = sinks.pending().flush();
        log.info(
                "Last drafts done project={} candidates={} made={} committed={}",
                projectId,
                candidates,
                tally,
                flushed.isOk());
        return flushed.isErr()
                ? Optional.of(new RunEnd(JobState.FAILED, Objects.requireNonNull(flushed.error(), ERROR)))
                : Optional.empty();
    }
}
