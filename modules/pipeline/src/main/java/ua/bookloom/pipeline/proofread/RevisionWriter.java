package ua.bookloom.pipeline.proofread;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.heal.GateResult;
import ua.bookloom.pipeline.qa.QaResult;

/**
 * Stores one revised target: a machine-owned segment takes it as its machine target in both forms; a segment the
 * person edited or reviewed ({@link RevisionBase#isPersons}) keeps its text and gets it as a proposal in both forms
 * instead, so an accepted proposal can be edited again with its placeholders. The segment is checked and written in one step against the record the revision was
 * built from: if the person reverted, retried or edited it meanwhile — a revision call may wait through a whole pause —
 * the answer was written for text that is gone, so nothing is stored and the person's action stands.
 */
@Slf4j
@RequiredArgsConstructor
public final class RevisionWriter {

    private final SegmentRepository segments;
    private final DeferralRepository deferrals;

    /** How a revised target was stored. */
    public enum Stored {
        /**
         * The machine target was replaced; the segment takes {@link Change#statusAfter}'s status, so a FLAGGED one stays
         * FLAGGED while a finding remains unfixed.
         */
        MACHINE_TARGET,

        /** The person's edit was kept and the target waits as a proposal. */
        PROPOSAL,

        /** The segment changed after the revision was built, so the answer was discarded and nothing was stored. */
        STALE
    }

    /**
     * What a revision changes, and so which findings recorded against a FLAGGED segment it can be said to fix: a name
     * swap must never hide a real problem, so a FLAGGED segment becomes REVISED only when every finding it carries is
     * one of these.
     */
    public enum Change {
        /**
         * A renamed glossary target swept in. It fixes a {@code glossary} finding: a finding does not name its term, so
         * every glossary finding on the segment is taken to be about the swapped name. Only the spelling of a name the
         * person chose changed, so an ACCEPTED segment stays ACCEPTED.
         */
        NAME_SWAP(true, true),

        /** A re-render for a character's now-known gender. Agreement is never a recorded finding, so it fixes none. */
        GENDER(false, false),

        /** A fix made against the neighbouring paragraphs. It is a repair of unnamed defects, so it fixes no finding. */
        NEIGHBOUR(false, false),

        /**
         * A paragraph's speech rewritten into the book's one dialogue style: punctuation only, no word changes, so it
         * fixes no finding and an ACCEPTED segment stays ACCEPTED.
         */
        DIALOGUE_STYLE(false, true);

        private static final String GLOSSARY_KIND = "glossary";

        private final boolean fixesGlossaryFindings;
        private final boolean keepsAccepted;

        Change(final boolean fixesGlossaryFindings, final boolean keepsAccepted) {
            this.fixesGlossaryFindings = fixesGlossaryFindings;
            this.keepsAccepted = keepsAccepted;
        }

        /** The status a machine-owned segment takes once this change is written into it. */
        SegmentStatus statusAfter(final SegmentRecord current) {
            return switch (current.status()) {
                case FLAGGED -> canFixAll(current.findings()) ? SegmentStatus.REVISED : SegmentStatus.FLAGGED;
                case ACCEPTED -> keepsAccepted ? SegmentStatus.ACCEPTED : SegmentStatus.REVISED;
                case PENDING, REVISED -> SegmentStatus.REVISED;
            };
        }

        /** Whether this change fixes every one of {@code findings}; a segment flagged with none has nothing fixed. */
        boolean canFixAll(final List<QaFinding> findings) {
            return fixesGlossaryFindings
                    && !findings.isEmpty()
                    && findings.stream().allMatch(finding -> GLOSSARY_KIND.equals(finding.kind()));
        }
    }

    /**
     * Stores {@code revised} for its segment and resolves the deferrals it answers.
     *
     * @param base the segment as it was read when the revision was built; the write happens only if it still reads so
     * @param revised the new target, restored through the document gate
     * @param answered the open deferrals the new target answers, the first of which carries a proposal; not empty
     * @param change what the revision changed, which decides the status of a FLAGGED segment
     * @return how the target was stored — {@link Stored#STALE} when the segment changed meanwhile, with every
     *     deferral left open — or the storage error
     */
    public Result<Stored> store(
            final SegmentRecord base,
            final GateResult.Restored revised,
            final List<Deferral> answered,
            final Change change) {
        final AtomicReference<Stored> how = new AtomicReference<>(Stored.STALE);
        final Result<SegmentRecord> updated = segments.update(
                base.projectId(), base.segmentId(), current -> written(base, current, revised, change, how));
        if (updated.isErr()) {
            return Result.err(Objects.requireNonNull(updated.error(), "error"));
        }
        final SegmentRecord after = Objects.requireNonNull(updated.data(), "updated");
        final Stored stored = Objects.requireNonNull(how.get(), "how");
        log.debug(
                "Storing a revised target segmentId={} change={} stored={} answers={}",
                base.segmentId(),
                change,
                stored,
                answered.size());
        return switch (stored) {
            case STALE -> discarded(base);
            case PROPOSAL -> propose(revised, answered);
            case MACHINE_TARGET -> {
                logStatus(base, after, change);
                yield resolveAll(answered).map(done -> Stored.MACHINE_TARGET);
            }
        };
    }

    // Runs inside the repository's one-record update, so the check and the write see the same record.
    private static SegmentRecord written(
            final SegmentRecord base,
            final SegmentRecord current,
            final GateResult.Restored revised,
            final Change change,
            final AtomicReference<Stored> how) {
        if (!readsAs(base, current)) {
            return current;
        }
        if (RevisionBase.isPersons(current)) {
            log.debug(
                    "Revision kept as a proposal segmentId={} edited={} reviewed={}",
                    current.segmentId(),
                    current.userTarget() != null,
                    current.reviewed());
            how.set(Stored.PROPOSAL);
            return current;
        }
        how.set(Stored.MACHINE_TARGET);
        return current.withMachineTarget(revised.restored(), revised.maskedForm())
                .withStatus(change.statusAfter(current));
    }

    /**
     * Stores a kept merge as the machine target with its fresh findings, REVISED, and its verdict, in one step against
     * the record the merge was built from. A merge is kept only when it passes acceptance, so it clears a FLAGGED
     * segment and Undo proofread can always reach it.
     *
     * @param base the non-null segment as it was read when the merge was built; the write happens only if it still
     *     reads so and the machine still owns it
     * @param merged the non-null merged text, restored through the document gate
     * @param qa the non-null evaluation of the merged text
     * @param verdict the non-null KEPT verdict carrying the text, status and findings before, for Undo proofread
     * @return {@link Stored#MACHINE_TARGET}, or {@link Stored#STALE} with nothing written; or the storage error
     */
    public Result<Stored> storeMerge(
            final SegmentRecord base,
            final GateResult.Restored merged,
            final QaResult qa,
            final ProofreadVerdict verdict) {
        Objects.requireNonNull(merged, "merged");
        Objects.requireNonNull(qa, "qa");
        return storeIfUnchanged(
                base,
                current -> current.withMachineTarget(merged.restored(), merged.maskedForm())
                        .withFindings(qa.findings())
                        .withStatus(SegmentStatus.REVISED)
                        .withProofread(verdict));
    }

    /**
     * Stores a verdict alone, in one step against the record it was reached on: a refused merge's note.
     *
     * @param base the non-null segment as it was read; the write happens only if it still reads so
     * @param verdict the non-null verdict
     * @return {@link Stored#MACHINE_TARGET} when written, {@link Stored#STALE} with nothing written; or the error
     */
    public Result<Stored> storeVerdict(final SegmentRecord base, final ProofreadVerdict verdict) {
        Objects.requireNonNull(verdict, "verdict");
        return storeIfUnchanged(base, current -> current.withProofread(verdict));
    }

    private Result<Stored> storeIfUnchanged(final SegmentRecord base, final UnaryOperator<SegmentRecord> change) {
        Objects.requireNonNull(base, "base");
        final AtomicReference<Stored> how = new AtomicReference<>(Stored.STALE);
        final Result<SegmentRecord> updated = segments.update(base.projectId(), base.segmentId(), current -> {
            if (!readsAs(base, current) || RevisionBase.isPersons(current)) {
                return current;
            }
            how.set(Stored.MACHINE_TARGET);
            return change.apply(current);
        });
        if (updated.isErr()) {
            return Result.err(Objects.requireNonNull(updated.error(), "error"));
        }
        final Stored stored = Objects.requireNonNull(how.get(), "how");
        log.debug("Storing a merge decision segmentId={} stored={}", base.segmentId(), stored);
        return stored == Stored.STALE ? discarded(base) : Result.ok(stored);
    }

    private static boolean readsAs(final SegmentRecord base, final SegmentRecord current) {
        return base.status() == current.status()
                && Objects.equals(base.machineTarget(), current.machineTarget())
                && Objects.equals(base.maskedMachineTarget(), current.maskedMachineTarget())
                && Objects.equals(base.userTarget(), current.userTarget())
                && Objects.equals(base.maskedUserTarget(), current.maskedUserTarget());
    }

    private static Result<Stored> discarded(final SegmentRecord base) {
        log.debug(
                "Revised answer discarded segmentId={}: the segment changed after the revision was built from it",
                base.segmentId());
        return Result.ok(Stored.STALE);
    }

    private static void logStatus(final SegmentRecord base, final SegmentRecord after, final Change change) {
        if (base.status() == SegmentStatus.FLAGGED) {
            log.debug(
                    "Flagged segment revised segmentId={} change={} findings={} fixed={} status={}",
                    base.segmentId(),
                    change,
                    after.findings().stream().map(QaFinding::kind).toList(),
                    change.canFixAll(after.findings()),
                    after.status());
        }
    }

    // The carrier is resolved and added again with the proposal, since an open deferral is never changed in place.
    private Result<Stored> propose(final GateResult.Restored revised, final List<Deferral> answered) {
        if (answered.isEmpty()) {
            log.debug("A revision with no deferral to carry it is dropped: the segment is the person's now");
            return Result.ok(Stored.STALE);
        }
        final Deferral carrier = answered.getFirst();
        final Deferral withProposal = new Deferral(
                carrier.id(),
                carrier.projectId(),
                carrier.segmentId(),
                carrier.reason(),
                carrier.waitingOn(),
                carrier.replacedRendering(),
                revised.restored(),
                revised.maskedForm());
        return resolveAll(answered).flatMap(done -> deferrals.add(withProposal)).map(added -> Stored.PROPOSAL);
    }

    public Result<Boolean> resolveAll(final List<Deferral> answered) {
        for (final Deferral deferral : answered) {
            final Result<Boolean> resolved = deferrals.resolve(deferral.projectId(), deferral.id());
            if (resolved.isErr()) {
                return resolved;
            }
        }
        return Result.ok(true);
    }
}
