package ua.bookloom.pipeline.eval;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.FailureReason;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.CallRecord;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobListener;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.ProofreadItem;
import ua.bookloom.api.pipeline.ProofreadRoundStarted;
import ua.bookloom.api.pipeline.ProofreadWindowRead;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.CallKindTotals;
import ua.bookloom.pipeline.SequenceJobs;
import ua.bookloom.pipeline.SequenceJobs.Prepared;
import ua.bookloom.pipeline.eval.BookRunSummary.Calls;
import ua.bookloom.pipeline.eval.BookRunSummary.Drafts;
import ua.bookloom.pipeline.eval.BookRunSummary.KindTotals;
import ua.bookloom.pipeline.eval.BookRunSummary.Proofread;
import ua.bookloom.pipeline.proofread.Mark;
import ua.bookloom.pipeline.proofread.MarkList;

/**
 * The figures of a whole-book run that are not read from the exported file: what the model calls cost, by call kind,
 * and why segments are still marked once the run is over. Counts and times only, never book text.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BookRunMeasures {

    private static final double MS_PER_SECOND = 1000.0;
    private static final double HUNDREDTHS = 100.0;
    private static final String UNMARKED = "unmarked";

    /** The call kinds of the run's brief step. */
    static final Set<CallKind> BRIEF_KINDS =
            Set.of(CallKind.BOOK_KNOWLEDGE, CallKind.BRIEF_SUGGESTION, CallKind.BRIEF_SYNTHESIS);

    /** The call kinds of the run's names step. */
    static final Set<CallKind> NAMES_KINDS =
            Set.of(CallKind.TERM_READING, CallKind.REVIEW_TERMS, CallKind.NAME_KNOWLEDGE, CallKind.SUGGEST_TARGETS);

    /** Counts the calls of a whole run by what they are for: the brief step, the names step, and the translation. */
    static Calls calls(final List<StageProbe.Call> calls) {
        Objects.requireNonNull(calls, "calls");
        final int brief =
                (int) calls.stream().filter(c -> isKind(c, BRIEF_KINDS)).count();
        final int names =
                (int) calls.stream().filter(c -> isKind(c, NAMES_KINDS)).count();
        log.debug("Run calls brief={} names={} total={}", brief, names, calls.size());
        return new Calls(brief, names, calls.size() - brief - names);
    }

    private static boolean isKind(final StageProbe.Call call, final Set<CallKind> kinds) {
        final CallKind kind = call.request().callKind();
        return kind != null && kinds.contains(kind);
    }

    /** Sums the probe's calls per kind with the production totals, so the figures are the ones the app would show. */
    static Map<String, KindTotals> byKind(final List<StageProbe.Call> calls) {
        Objects.requireNonNull(calls, "calls");
        log.debug("Summing {} calls by kind", calls.size());
        final Map<String, KindTotals> byName = new TreeMap<>();
        CallKindTotals.of(calls.stream().map(BookRunMeasures::recordOf).toList())
                .totals()
                .forEach((kind, t) -> byName.put(
                        kind.name(),
                        new KindTotals(
                                t.attempts(),
                                Math.round(t.elapsed().toMillis() / MS_PER_SECOND * HUNDREDTHS) / HUNDREDTHS,
                                t.promptTotal().orElse(null),
                                t.completionTotal().orElse(null))));
        return byName;
    }

    /**
     * The segments marked after the run, counted once per reason prefix (the reason's text up to its first colon).
     * These are the marks left after the run, composed as the review desk composes them from the stored state.
     */
    static Map<String, Integer> proofreadReasons(final Prepared prepared) {
        final List<Mark> marks = marks(prepared);
        final Map<String, Integer> counts = reasonPrefixes(marks);
        log.debug("Marks left after the run: {} segments, reasons {}", marks.size(), counts);
        return counts;
    }

    /** The marks of both tiers the stored state gives now, in reading order, as the review desk composes them. */
    static List<Mark> marks(final Prepared prepared) {
        Objects.requireNonNull(prepared, "prepared");
        final String id = prepared.projectId();
        final MarkList.Book book = new MarkList.Book(
                SequenceJobs.storedBrief(prepared),
                prepared.document(),
                Objects.requireNonNull(prepared.stores().glossary().all(id).data(), "glossary"));
        return MarkList.of(
                book,
                Objects.requireNonNull(prepared.stores().segments().all(id).data(), "segments"),
                Objects.requireNonNull(prepared.deferrals().open(id).data(), "deferrals"));
    }

    /** The marks per reason prefix, a mark counted once for each distinct prefix its reasons carry. */
    static Map<String, Integer> reasonPrefixes(final List<Mark> marks) {
        final Map<String, Integer> counts = new TreeMap<>();
        for (final Mark mark : marks) {
            prefixes(mark).forEach(prefix -> counts.merge(prefix, 1, Integer::sum));
        }
        return counts;
    }

    private static Set<String> prefixes(final Mark mark) {
        return distinctPrefixes(mark.reasons());
    }

    // One rule for "the reason's text up to its first colon", shared by the marks left and the reasons Proofread
    // listed.
    private static Set<String> distinctPrefixes(final List<String> reasons) {
        final Set<String> prefixes = new HashSet<>();
        for (final String reason : reasons) {
            final int colon = reason.indexOf(':');
            prefixes.add((colon < 0 ? reason : reason.substring(0, colon)).strip());
        }
        return prefixes;
    }

    /** A listener that keeps only the Proofread events, which hold ids and reasons; the others carry prompts. */
    static JobListener proofreadEvents(final List<JobEvent> into) {
        Objects.requireNonNull(into, "into");
        return event -> {
            if (event instanceof ProofreadRoundStarted || event instanceof ProofreadWindowRead) {
                into.add(event);
            }
        };
    }

    /** As {@link #proofreadEvents(List)}, and the stage and model-call starts, which hold kinds and ids only. */
    static JobListener runEvents(final List<JobEvent> into) {
        Objects.requireNonNull(into, "into");
        final JobListener proofread = proofreadEvents(into);
        return event -> {
            if (event instanceof StageStarted || event instanceof ModelCallStarted) {
                into.add(event);
            } else {
                proofread.onEvent(event);
            }
        };
    }

    /** What the Proofread stage did, counted from its events and from the finish of its calls. */
    static Proofread proofread(final List<JobEvent> events, final List<StageProbe.Call> calls) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(calls, "calls");
        final int planned = events.stream()
                .filter(ProofreadRoundStarted.class::isInstance)
                .mapToInt(e -> ((ProofreadRoundStarted) e).toRead())
                .sum();
        final List<ProofreadItem> items = events.stream()
                .filter(ProofreadWindowRead.class::isInstance)
                .flatMap(e -> ((ProofreadWindowRead) e).items().stream())
                .toList();
        final int read = (int)
                events.stream().filter(ProofreadWindowRead.class::isInstance).count();
        final int cut = (int) calls.stream()
                .filter(c -> c.request().callKind() == CallKind.PROOFREAD && c.finish() == FinishReason.LENGTH)
                .count();
        final Proofread result = new Proofread(
                planned,
                read,
                Math.max(0, planned - read),
                cut,
                listedReasons(items),
                outcomes(items),
                refusedBy(items),
                idsOf(items, ProofreadOutcome.KEPT),
                equalScoreIdsOf(items),
                idsOf(items, ProofreadOutcome.REJECTED));
        log.debug("Proofread: {}", result);
        return result;
    }

    /** The last-draft figures of the stored segments. */
    static Drafts drafts(final List<SegmentRecord> records) {
        Objects.requireNonNull(records, "records");
        final int made = (int)
                records.stream().filter(r -> r.path() == SegmentPath.LAST_DRAFT).count();
        final int bare = (int) records.stream()
                .filter(r -> r.status() == SegmentStatus.FLAGGED && r.machineTarget() == null && r.userTarget() == null)
                .count();
        final int bareNoDraft = (int)
                records.stream().filter(SegmentRecord::isAwaitingLastDraft).count();
        log.debug("Drafts: made={} noTranslation={} withoutLastDraft={}", made, bare, bareNoDraft);
        return new Drafts(made, bare, bareNoDraft);
    }

    private static Map<String, Integer> listedReasons(final List<ProofreadItem> items) {
        final Map<String, Integer> counts = new TreeMap<>();
        for (final ProofreadItem item : items) {
            final Set<String> prefixes = distinctPrefixes(item.marks());
            (prefixes.isEmpty() ? Set.of(UNMARKED) : prefixes).forEach(p -> counts.merge(p, 1, Integer::sum));
        }
        return counts;
    }

    private static Map<String, Integer> outcomes(final List<ProofreadItem> items) {
        final Map<String, Integer> counts = new TreeMap<>();
        items.forEach(item -> counts.merge(item.outcome().name(), 1, Integer::sum));
        return counts;
    }

    // The veto's name only, as the judge logs it: what follows ": " is the book's words.
    private static Map<String, Integer> refusedBy(final List<ProofreadItem> items) {
        final Map<String, Integer> counts = new TreeMap<>();
        items.stream()
                .filter(item -> item.outcome() == ProofreadOutcome.REJECTED)
                .forEach(item -> {
                    final int end = item.reason().indexOf(": ");
                    counts.merge(end < 0 ? item.reason() : item.reason().substring(0, end), 1, Integer::sum);
                });
        return counts;
    }

    private static List<String> equalScoreIdsOf(final List<ProofreadItem> items) {
        return items.stream()
                .filter(ProofreadItem::equalScore)
                .map(ProofreadItem::segmentId)
                .toList();
    }

    private static List<String> idsOf(final List<ProofreadItem> items, final ProofreadOutcome outcome) {
        return items.stream()
                .filter(item -> item.outcome() == outcome)
                .map(ProofreadItem::segmentId)
                .toList();
    }

    private static CallRecord recordOf(final StageProbe.Call call) {
        return new CallRecord(
                call.request().callKind(),
                call.usage(),
                call.elapsed(),
                null,
                call.failed() ? FailureReason.UNCLASSIFIED : null);
    }
}
