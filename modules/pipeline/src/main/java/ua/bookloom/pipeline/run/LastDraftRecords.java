package ua.bookloom.pipeline.run;

import static ua.bookloom.util.contract.ArgNames.ERROR;

import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.project.ContextSnapshot;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.export.RefusedReplies;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.heal.GateResult;
import ua.bookloom.pipeline.heal.SegmentOutcome;
import ua.bookloom.pipeline.prompt.CallFrame;

/**
 * The record a last draft stores, built on the segment's record as the store holds it once the draft is decided. The
 * run can pause while the draft's call is out, and the review desk is open while it waits, so the person may have
 * edited, reviewed or skipped the segment by then: a segment that no longer awaits its last draft keeps what the person
 * made of it. A last draft with no translation keeps whichever refused reply export would write, so it never turns a
 * paragraph export writes in the target language into one it writes in the source.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
final class LastDraftRecords {

    private final SegmentRepository segments;
    private final String projectId;
    private final CallFrame frame;
    private final GateFunction documentGate;

    /**
     * Creates the reader of one run's last-draft records.
     *
     * @param segments the non-null store the records are read again from
     * @param settings the non-null settings of the run, naming its project and languages
     * @param documentGate the non-null gate over the document's own markup, which export restores a reply through
     */
    LastDraftRecords(final SegmentRepository segments, final RunSettings settings, final GateFunction documentGate) {
        this.segments = Objects.requireNonNull(segments, "segments");
        this.projectId = Objects.requireNonNull(settings, "settings").projectId();
        this.frame = settings.frame();
        this.documentGate = Objects.requireNonNull(documentGate, "documentGate");
    }

    /**
     * Builds the record a last draft stores from the segment's stored record.
     *
     * @param segment the non-null segment drafted
     * @param outcome the non-null decision on its last draft
     * @param context the non-null snapshot of what the draft saw
     * @return the record to store if the segment still awaits its last draft, empty if it no longer does, or the
     *     store's failure to read it
     */
    Result<Optional<SegmentRecord>> toStore(
            final Segment segment, final SegmentOutcome outcome, final ContextSnapshot context) {
        Objects.requireNonNull(segment, "segment");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(context, "context");
        final Result<Optional<SegmentRecord>> read = segments.find(projectId, segment.id());
        if (read.isErr()) {
            return Result.err(Objects.requireNonNull(read.error(), ERROR));
        }
        final Optional<SegmentRecord> stored = Objects.requireNonNull(read.data(), "stored");
        if (stored.isEmpty() || !stored.get().isAwaitingLastDraft()) {
            log.debug(
                    "Last draft dropped segmentId={}: the stored record no longer awaits one status={} edited={}"
                            + " reviewed={}",
                    segment.id(),
                    stored.map(SegmentRecord::status).orElse(null),
                    stored.map(record -> record.userTarget() != null).orElse(false),
                    stored.map(SegmentRecord::reviewed).orElse(false));
            return Result.ok(Optional.empty());
        }
        final SegmentRecord decided =
                OutcomeRecords.decided(stored.get(), outcome, context).withPath(SegmentPath.LAST_DRAFT);
        return Result.ok(Optional.of(withRefusedReply(segment, stored.get(), decided)));
    }

    // The new refused reply stands when export would write it, or when the earlier one would not be written either.
    private SegmentRecord withRefusedReply(
            final Segment segment, final SegmentRecord earlier, final SegmentRecord decided) {
        if (decided.machineTarget() != null) {
            log.debug("Last draft refused reply segmentId={} kept=none: it has a translation", segment.id());
            return decided;
        }
        final String fresh = decided.rejectedTarget();
        final String kept = earlier.rejectedTarget();
        final boolean freshStands = fresh != null && (isWritten(segment, fresh) || !isWritten(segment, kept));
        log.debug(
                "Last draft refused reply segmentId={} hasNew={} hasEarlier={} kept={}",
                segment.id(),
                fresh != null,
                kept != null,
                freshStands ? "new" : "earlier");
        return freshStands ? decided : decided.withRejectedTarget(kept);
    }

    private boolean isWritten(final Segment segment, @Nullable final String rejected) {
        return RefusedReplies.written(segment, rejected, this::unmask, frame.sourceLanguage(), frame.targetLanguage())
                .isPresent();
    }

    private Result<String> unmask(final Segment segment, final String masked) {
        return switch (documentGate.restore(segment, masked)) {
            case GateResult.Restored restored -> Result.ok(restored.restored());
            case GateResult.GateFailed failed -> Result.err(failed.error());
            case GateResult.StepError failed -> Result.err(failed.error());
        };
    }
}
