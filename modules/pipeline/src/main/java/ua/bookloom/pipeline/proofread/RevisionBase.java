package ua.bookloom.pipeline.proofread;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.review.Proposals;

/**
 * The masked target a revision of one segment starts from. The term sweep and the gender revision share it so that a
 * person-edited segment is always revised from the proposal already waiting on it: the new proposal then holds every
 * earlier fix and supersedes the old one, and exactly one proposal waits on the segment.
 *
 * <p>Known limit, accepted as it is: a locked term renamed twice before the person applies the waiting proposal
 * ({@code Хейл} → {@code Гейл} → {@code Гаїл}) leaves the proposal holding the first new rendering, because the second
 * rename records no deferral on a segment whose own text never held {@code Гейл}; the person ignores the proposal or
 * edits by hand.
 *
 * @param masked the masked text the revision is applied to
 * @param proposal the open deferral carrying the waiting proposal the text came from, which the new one supersedes, or
 *     null when the text is the person's own or the machine target
 * @param read the stored record the text was taken from; the revision is stored only while the segment still reads so
 */
public record RevisionBase(String masked, @Nullable Deferral proposal, SegmentRecord read) {

    /**
     * Whether the segment's text is the person's: they edited it, or they reviewed its machine text — accepted it,
     * reverted to it or undid a rewrite of it — which a stored revision would change silently (the owner's rule, as
     * {@link MarkList#isFocusable} applies it). A revision of such a segment only ever waits as a proposal.
     *
     * @param record the non-null stored segment
     * @return {@code true} if the person edited or reviewed it, {@code false} if the machine still owns it
     */
    public static boolean isPersons(final SegmentRecord record) {
        return record.userTarget() != null || (record.reviewed() && record.maskedUserTarget() == null);
    }

    /**
     * Picks the text a revision of {@code record} starts from.
     *
     * @param record the stored segment
     * @param open the project's open deferrals
     * @return the machine target for a machine-owned segment; for the person's one the waiting proposal, else the
     *     text they edited or reviewed; null when that text has no masked form
     */
    public static @Nullable RevisionBase of(final SegmentRecord record, final List<Deferral> open) {
        if (!isPersons(record)) {
            final String machine = record.maskedMachineTarget();
            return machine == null ? null : new RevisionBase(machine, null, record);
        }
        final String own = record.userTarget() == null ? record.maskedMachineTarget() : record.maskedUserTarget();
        final Optional<Deferral> proposal = Proposals.waitingOn(open, record.segmentId());
        final String masked = proposal.map(Deferral::maskedProposal).orElse(own);
        return masked == null ? null : new RevisionBase(masked, proposal.orElse(null), record);
    }

    /**
     * The deferrals a new target answers: those it resolved, then the superseded proposal's carrier when there is one.
     *
     * @param resolved the non-empty deferrals the new target answers, the first of which will carry it as a proposal
     * @return never null; {@code resolved} followed by the superseded carrier unless it is already among them
     */
    public List<Deferral> answering(final List<Deferral> resolved) {
        final Deferral superseded = proposal;
        if (superseded == null || resolved.contains(superseded)) {
            return List.copyOf(resolved);
        }
        return Stream.concat(resolved.stream(), Stream.of(superseded)).toList();
    }
}
