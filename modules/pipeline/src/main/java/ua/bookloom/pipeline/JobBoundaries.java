package ua.bookloom.pipeline;

import static ua.bookloom.util.contract.ArgNames.ERROR;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.PauseReason;
import ua.bookloom.api.pipeline.Paused;
import ua.bookloom.api.pipeline.Resumed;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.run.PauseDecider;
import ua.bookloom.pipeline.run.PendingCommit;
import ua.bookloom.pipeline.run.RunBoundaries;
import ua.bookloom.pipeline.run.RunEnd;
import ua.bookloom.pipeline.run.RunRecorder;

/**
 * The job's answer at each place its run may pause or stop: it asks the control, commits the decided prefix before it
 * waits, announces the pause and the resume — naming the segment a review pause is about — and records both, so the
 * chunk runner never touches the control itself.
 */
@Slf4j
final class JobBoundaries implements RunBoundaries {

    private final JobControl control;
    private final PendingCommit pending;
    private final RunRecorder recorder;
    private final Consumer<JobEvent> emit;
    private final SegmentRepository segments;
    private final String projectId;
    private final AtomicBoolean skipRequested;
    private final UnattendedRecovery recovery;

    /**
     * What a pause is handled with.
     *
     * @param skipRequested set by the job's skip action while paused, cleared as each pause begins and taken once
     * @param recovery waits through a pause on an error the run recovers from by itself
     */
    record PauseHandling(AtomicBoolean skipRequested, UnattendedRecovery recovery) {}

    /** Creates the boundaries of one run. */
    JobBoundaries(
            final JobControl control,
            final PendingCommit pending,
            final RunRecorder recorder,
            final Consumer<JobEvent> emit,
            final SegmentRepository segments,
            final String projectId,
            final PauseHandling handling) {
        this.control = Objects.requireNonNull(control, "control");
        this.pending = Objects.requireNonNull(pending, "pending");
        this.recorder = Objects.requireNonNull(recorder, "recorder");
        this.emit = Objects.requireNonNull(emit, "emit");
        this.segments = Objects.requireNonNull(segments, "segments");
        this.projectId = Objects.requireNonNull(projectId, "projectId");
        this.skipRequested = Objects.requireNonNull(handling, "handling").skipRequested();
        this.recovery = handling.recovery();
    }

    @Override
    public void callAnswered() {
        recovery.callAnswered();
    }

    @Override
    public boolean takeRetryByPerson() {
        final boolean taken = recovery.takeRetriedByPerson();
        log.debug("Took the person's retry during an outage taken={}", taken);
        return taken;
    }

    @Override
    public boolean takeSkipRequest() {
        final boolean taken = skipRequested.getAndSet(false);
        log.debug("Took the skip request taken={}", taken);
        return taken;
    }

    @Override
    public boolean isStopRequested() {
        final boolean stop = control.isCancellationRequested();
        log.debug("Checked for a stop between steps stop={}", stop);
        return stop;
    }

    @Override
    public Optional<RunEnd> afterDecision(final Decision decision, final JobProgress progress) {
        Objects.requireNonNull(decision, "decision");
        forgetSkip();
        final BoundaryDecision answer =
                control.boundary(decision.flagged(), decision.endsSection(), decision.endsRun());
        final PauseReason reason = answer.pauseReason();
        if (reason != null && PauseDecider.namesSegment(reason)) {
            JobPauseLogger.reviewPause(reason, decision.segmentId(), progress);
            return pause(new Paused(reason, null, progress, decision.segmentId()), false);
        }
        return honor(answer, progress);
    }

    @Override
    public Optional<RunEnd> afterAbortedCall(final JobProgress progress) {
        forgetSkip();
        return honor(control.abortedCallBoundary(), progress);
    }

    @Override
    public Optional<RunEnd> afterRoutedError(final AppError error, final JobProgress progress, final FailingStep step) {
        Objects.requireNonNull(error, ERROR);
        Objects.requireNonNull(step, "step");
        forgetSkip();
        final BoundaryDecision decision = control.failureBoundary(error);
        if (decision.cancelled()) {
            return Optional.of(new RunEnd(JobState.CANCELLED, null, null));
        }
        final PauseReason reason = decision.pauseReason();
        if (reason == null) {
            log.debug("Ending the run on a provider error code={}: pausing on an error is off", error.code());
            return Optional.of(new RunEnd(JobState.FAILED, error, null));
        }
        JobPauseLogger.recoveryPause(error, reason, progress);
        // A pause the person asked for is theirs even when an error arrived with it: only an error pause wakes itself.
        final boolean automatic = step.automatic() && reason == PauseReason.ON_ERROR;
        log.debug(
                "Pausing on a provider error segmentId={} pauses={} of {} automatic={}",
                step.segmentId(),
                step.pauses(),
                step.pausesBeforeFlagging(),
                automatic);
        return pause(pausedOn(reason, error, progress, step, automatic), automatic);
    }

    // Cleared before a boundary can pause, so only a skip asked during the pause that follows may skip anything.
    private static Paused pausedOn(
            final PauseReason reason,
            final AppError error,
            final JobProgress progress,
            final FailingStep step,
            final boolean automatic) {
        return new Paused(
                reason, error, progress, step.segmentId(), step.pauses(), step.pausesBeforeFlagging(), automatic);
    }

    private void forgetSkip() {
        skipRequested.set(false);
        // A retry asked during an earlier pause that no step took is not this pause's either.
        recovery.takeRetriedByPerson();
    }

    private Optional<RunEnd> honor(final BoundaryDecision decision, final JobProgress progress) {
        if (decision.cancelled()) {
            return Optional.of(new RunEnd(JobState.CANCELLED, null, null));
        }
        final PauseReason reason = decision.pauseReason();
        if (reason == null) {
            return Optional.empty();
        }
        JobPauseLogger.boundaryPause(reason, progress);
        return pause(new Paused(reason, null, progress), false);
    }

    // A pause on an error names its segment for the person only; nothing about it was decided, so nothing is re-read.
    private Optional<RunEnd> pause(final Paused paused, final boolean automatic) {
        final JobProgress progress = paused.progress();
        final String segmentId = paused.error() == null ? paused.segmentId() : null;
        final Result<Integer> flushed = pending.flush();
        if (flushed.isErr()) {
            return Optional.of(new RunEnd(JobState.FAILED, Objects.requireNonNull(flushed.error(), ERROR), null));
        }
        recorder.paused();
        emit.accept(paused);
        final PauseWait wait = automatic ? recovery.await(paused) : control.awaitPause();
        if (wait == PauseWait.CANCELLED) {
            log.info("Translation job stopped after pause reason={}", paused.reason());
            return Optional.of(new RunEnd(JobState.CANCELLED, null, null));
        }
        log.info("Translation job resumed after pause reason={}", paused.reason());
        recorder.resumed();
        emit.accept(new Resumed(progress));
        return segmentId == null ? Optional.empty() : reread(segmentId);
    }

    /**
     * Reads the paused segment's stored decision again, which may now be the person's edit: the rest of the run
     * reads every earlier target from the store, and this is the record they will find.
     */
    private Optional<RunEnd> reread(final String segmentId) {
        final Result<Optional<SegmentRecord>> read = segments.find(projectId, segmentId);
        if (read.isErr()) {
            return Optional.of(new RunEnd(JobState.FAILED, Objects.requireNonNull(read.error(), ERROR), null));
        }
        final Optional<SegmentRecord> record = Objects.requireNonNull(read.data(), "record");
        log.debug(
                "Re-read the paused segment on resume segmentId={} status={} edited={}",
                segmentId,
                record.map(SegmentRecord::status).orElse(null),
                record.map(stored -> stored.userTarget() != null).orElse(false));
        return Optional.empty();
    }
}
