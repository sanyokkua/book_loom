package ua.bookloom.pipeline.run;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.persistence.RunRepository;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.project.RunRecord;

/**
 * Writes the run's state — running, paused, then completed, cancelled or failed — and nothing else, because the
 * review desk allows or refuses a retry by reading it. A write that fails is logged and does not stop the run: the
 * run's own decisions are stored elsewhere and stay valid.
 *
 * <p>Used from the job thread only, which is why the counters are plain fields.
 */
@Slf4j
public final class RunRecorder {

    private final RunRepository runs;
    private final String runId;
    private final String projectId;
    private final Clock clock;
    private final @Nullable ModelSelection model;
    private Instant startedAt;
    private int accepted;
    private int flagged;
    private final Set<String> flaggedHere = new HashSet<>();
    private @Nullable JobState state;
    private @Nullable Instant endedAt;

    /**
     * Creates a recorder for one run.
     *
     * @param runs the non-null store the state is written to
     * @param runId the non-null id of the run
     * @param projectId the non-null id of the project it runs
     * @param clock the non-null clock the start and end are read from
     * @param model the provider and model the run uses, or null when none was named
     */
    public RunRecorder(
            final RunRepository runs,
            final String runId,
            final String projectId,
            final Clock clock,
            @Nullable final ModelSelection model) {
        this.runs = Objects.requireNonNull(runs, "runs");
        this.runId = Objects.requireNonNull(runId, "runId");
        this.projectId = Objects.requireNonNull(projectId, "projectId");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.model = model;
        this.startedAt = clock.instant();
    }

    /** Writes {@code RUNNING} with the moment the run began. */
    public void started() {
        startedAt = clock.instant();
        write(JobState.RUNNING, null);
    }

    /** Writes {@code PAUSED}. */
    public void paused() {
        write(JobState.PAUSED, null);
    }

    /** Writes {@code RUNNING} again after a pause. */
    public void resumed() {
        write(JobState.RUNNING, null);
    }

    /**
     * Counts a segment this run decided, so the record's totals are the run's own and not the project's.
     *
     * @param segmentId the non-null id of the segment
     * @param status the non-null status the run gave the segment
     */
    public void decided(final String segmentId, final SegmentStatus status) {
        Objects.requireNonNull(segmentId, "segmentId");
        Objects.requireNonNull(status, "status");
        switch (status) {
            case ACCEPTED, REVISED -> accepted++;
            case FLAGGED -> {
                flagged++;
                flaggedHere.add(segmentId);
            }
            case PENDING -> log.debug("A pending segment is not a decision runId={}", runId);
        }
    }

    /**
     * Counts a segment's last draft, which decides again a segment that already ended flagged: one that stays flagged
     * counts nothing new, and one accepted moves from this run's flagged to its accepted, or is counted accepted when
     * an earlier run flagged it.
     *
     * @param segmentId the non-null id of the segment
     * @param status the non-null status its last draft gave it
     */
    public void lastDrafted(final String segmentId, final SegmentStatus status) {
        Objects.requireNonNull(segmentId, "segmentId");
        Objects.requireNonNull(status, "status");
        switch (status) {
            case ACCEPTED, REVISED -> {
                accepted++;
                final boolean flaggedByThisRun = flaggedHere.remove(segmentId);
                if (flaggedByThisRun) {
                    flagged--;
                }
                log.debug(
                        "Last draft accepted runId={} segmentId={} flaggedByThisRun={}",
                        runId,
                        segmentId,
                        flaggedByThisRun);
            }
            case FLAGGED, PENDING ->
                log.debug("Last draft counts nothing new runId={} segmentId={} status={}", runId, segmentId, status);
        }
    }

    /**
     * Writes the terminal state with the moment the run ended.
     *
     * @param end the non-null terminal state
     */
    public void ended(final JobState end) {
        Objects.requireNonNull(end, "end");
        write(end, clock.instant());
    }

    /**
     * Returns the run's record as it stands: the state last written with the counts so far, so a chunk commit can
     * store the counts together with the decisions they count.
     *
     * @return the record, or null before the first state is written
     */
    public @Nullable RunRecord current() {
        final JobState written = state;
        final RunRecord record = written == null
                ? null
                : new RunRecord(runId, projectId, startedAt, endedAt, written, accepted, flagged, model);
        log.debug("Current run record runId={} state={}", runId, written);
        return record;
    }

    private void write(final JobState next, @Nullable final Instant end) {
        log.debug("Writing run state runId={} state={}", runId, next);
        state = next;
        endedAt = end;
        final Result<RunRecord> saved =
                runs.save(new RunRecord(runId, projectId, startedAt, end, next, accepted, flagged, model));
        if (saved.isErr()) {
            log.warn("The run state could not be stored runId={} state={}", runId, next);
        }
    }
}
