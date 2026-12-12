package ua.bookloom.pipeline.proofread;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;

/**
 * How many windows a round holds, how many it has read, and where a Continue starts (design D15 "Resume"), counted one
 * way for the run's round lines and event and for the stored project's tally, so the log and the screen agree. A round
 * is planned again from the marks as they stand, and a kept rewrite can answer the very mark a window was read for:
 * the window then drops out of the plan though it was read. Such a window — the focus segments whose verdicts of this
 * round share one fingerprint, none of them in a window planned now — still counts, as read.
 *
 * @param windows the windows the round holds: those planned now and those it read that the plan no longer holds
 * @param read the windows of the round already read
 * @param next the window a Continue reads first, counted from 1 in reading order; 0 when none is left
 */
@Slf4j
record RoundCount(int windows, int read, int next) {

    /**
     * Counts a round.
     *
     * @param round the round, {@link WindowFingerprint#ROUND_MARKED} or {@link WindowFingerprint#ROUND_WHOLE_BOOK}
     * @param planned the non-null windows the round holds now, in reading order
     * @param unread the non-null windows of {@code planned} not read with the question they have now
     * @param records the non-null stored records by segment id
     * @param order the non-null story segment ids in reading order
     * @return never null
     */
    static RoundCount of(
            final int round,
            final List<ProofreadWindow> planned,
            final List<ProofreadWindow> unread,
            final Map<String, SegmentRecord> records,
            final List<String> order) {
        final Map<String, Integer> position = new HashMap<>();
        order.forEach(id -> position.put(id, position.size()));
        final List<Integer> away = answeredAway(round, planned, records, position);
        final int windows = planned.size() + away.size();
        final int next = unread.isEmpty() ? 0 : next(planned, unread.getFirst(), away, position);
        log.debug(
                "Proofread round {} count planned={} answeredAway={} unread={} next={}",
                round,
                planned.size(),
                away.size(),
                unread.size(),
                next);
        return new RoundCount(windows, windows - unread.size(), next);
    }

    // The first reading position of each window the round read that no window planned now holds a segment of.
    private static List<Integer> answeredAway(
            final int round,
            final List<ProofreadWindow> planned,
            final Map<String, SegmentRecord> records,
            final Map<String, Integer> position) {
        final Set<String> held = new HashSet<>();
        planned.forEach(window -> held.addAll(window.focusIds()));
        final Map<String, Set<String>> readTogether = records.values().stream()
                .filter(record -> position.containsKey(record.segmentId()) && isOfRound(record.proofread(), round))
                .collect(Collectors.groupingBy(
                        record -> Objects.requireNonNull(record.proofread()).fingerprint(),
                        Collectors.mapping(SegmentRecord::segmentId, Collectors.toSet())));
        return readTogether.values().stream()
                .filter(ids -> ids.stream().noneMatch(held::contains))
                .map(ids -> ids.stream().mapToInt(position::get).min().orElseThrow())
                .toList();
    }

    private static boolean isOfRound(final @Nullable ProofreadVerdict verdict, final int round) {
        return verdict != null && WindowFingerprint.isOfRound(verdict.fingerprint(), round);
    }

    private static int next(
            final List<ProofreadWindow> planned,
            final ProofreadWindow first,
            final List<Integer> away,
            final Map<String, Integer> position) {
        final int at = Objects.requireNonNull(position.get(first.focusIds().getFirst()), "first unread window");
        final long before = away.stream().filter(start -> start < at).count();
        return planned.indexOf(first) + 1 + (int) before;
    }
}
