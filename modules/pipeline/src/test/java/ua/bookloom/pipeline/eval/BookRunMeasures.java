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
import ua.bookloom.api.llm.CallRecord;
import ua.bookloom.pipeline.CallKindTotals;
import ua.bookloom.pipeline.SequenceJobs;
import ua.bookloom.pipeline.SequenceJobs.Prepared;
import ua.bookloom.pipeline.eval.BookRunSummary.KindTotals;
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
        Objects.requireNonNull(prepared, "prepared");
        final String id = prepared.projectId();
        final MarkList.Book book = new MarkList.Book(
                SequenceJobs.storedBrief(prepared),
                prepared.document(),
                Objects.requireNonNull(prepared.stores().glossary().all(id).data(), "glossary"),
                Objects.requireNonNull(prepared.stores().lexicon().all(id).data(), "lexicon"));
        final List<Mark> marks = MarkList.of(
                book,
                Objects.requireNonNull(prepared.stores().segments().all(id).data(), "segments"),
                Objects.requireNonNull(prepared.deferrals().open(id).data(), "deferrals"));
        final Map<String, Integer> counts = reasonPrefixes(marks);
        log.debug("Marks left after the run: {} segments, reasons {}", marks.size(), counts);
        return counts;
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
        final Set<String> prefixes = new HashSet<>();
        for (final String reason : mark.reasons()) {
            final int colon = reason.indexOf(':');
            prefixes.add((colon < 0 ? reason : reason.substring(0, colon)).strip());
        }
        return prefixes;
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
