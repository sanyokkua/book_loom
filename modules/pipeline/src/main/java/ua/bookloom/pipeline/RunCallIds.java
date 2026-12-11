package ua.bookloom.pipeline;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.pipeline.CallSnapshot;
import ua.bookloom.api.pipeline.CallSnapshotUpdated;
import ua.bookloom.api.pipeline.CallState;
import ua.bookloom.api.pipeline.JobEvent;

/**
 * Numbers the calls of a whole run in one sequence. The brief, the names pass and the Translate stage each number
 * their own calls from one, because the brief and the names pass are services of their own that a run only lends its
 * event sink; this gives each call the next run-wide number when its first attempt is announced, and every later
 * snapshot of that call the same number. The steps run one after another and a step's calls are numbered in order, so
 * a step's number seen again with a first attempt is a new call of a later step.
 *
 * <p>Used from the job thread only, the one thread that announces calls.
 */
@Slf4j
final class RunCallIds {

    // More than the calls a step keeps following (CallSnapshots keeps 64), so a late outcome still finds its number.
    private static final int KEPT = 256;

    private final Map<Long, Long> runIdOf = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Long, Long> eldest) {
            return size() > KEPT;
        }
    };
    private long last;

    /**
     * The event as the run shows it.
     *
     * @param event any job event
     * @return a call snapshot under its run-wide number, or the event itself for any other event
     */
    JobEvent renumbered(final JobEvent event) {
        if (!(event instanceof CallSnapshotUpdated(final CallSnapshot snapshot))) {
            return event;
        }
        final long stepId = snapshot.callId();
        final Long known = runIdOf.get(stepId);
        final boolean opened = snapshot.state() == CallState.WAITING && snapshot.attempt() == 1;
        final long runId = known == null || opened ? ++last : known;
        if (known == null || opened) {
            runIdOf.put(stepId, runId);
        }
        log.debug("Call renumbered stepCallId={} runCallId={} opened={}", stepId, runId, opened);
        return new CallSnapshotUpdated(snapshot.withCallId(runId));
    }
}
