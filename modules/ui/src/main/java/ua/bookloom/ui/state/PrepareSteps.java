package ua.bookloom.ui.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.api.pipeline.StepState;
import ua.bookloom.api.pipeline.StepsPlanned;

/**
 * The steps of a run's Prepare stage as the live card lists them before the first paragraph: the brief's requests, then
 * the names pass's stages with their requests. The two are kept apart because each announces its steps counted from
 * zero, so one log would let the names pass's first request replace the brief's; the names pass begins with the plan
 * of its stages, which no brief step sends.
 *
 * @param brief the steps the brief suggestion announced
 * @param names the steps the names pass announced
 */
public record PrepareSteps(StepLog brief, StepLog names) {

    /** Nothing prepared with the model yet. */
    public static final PrepareSteps EMPTY = new PrepareSteps(StepLog.EMPTY, StepLog.EMPTY);

    /** The label of the brief's row, which {@code StepWords} names in the display language. */
    public static final String BRIEF_LABEL = "prepare-brief";

    /** The label of the names pass's row, which {@code StepWords} names in the display language. */
    public static final String NAMES_LABEL = "prepare-names";

    /** Rejects a missing log. */
    public PrepareSteps {
        Objects.requireNonNull(brief, "brief");
        Objects.requireNonNull(names, "names");
    }

    /**
     * Folds one event of the Prepare stage in.
     *
     * @param event any job event; only a step plan or a step change changes the steps
     * @return the steps with the event in the brief's log until the names pass has begun, else in the names pass's
     */
    public PrepareSteps apply(final JobEvent event) {
        Objects.requireNonNull(event, "event");
        final boolean namesBegin = event instanceof StepsPlanned planned && planned.kind() == StepKind.STAGE;
        return namesBegin || !names.isEmpty()
                ? new PrepareSteps(brief, names.apply(event))
                : new PrepareSteps(brief.apply(event), names);
    }

    /**
     * Whether either step announced anything.
     *
     * @return {@code true} while nothing was announced, {@code false} otherwise
     */
    public boolean isEmpty() {
        return brief.isEmpty() && names.isEmpty();
    }

    /**
     * The rows the live card lists: the brief's row with its requests, the names pass's row with its requests, then
     * the names pass's stages, each with its own; a step that announced nothing has no row.
     *
     * @return the rows in order; never null, empty when nothing was announced
     */
    public List<StepEntry> rows() {
        final List<StepEntry> rows = new ArrayList<>();
        if (!brief.isEmpty()) {
            rows.add(heading(BRIEF_LABEL, 0, brief, !names.isEmpty()));
        }
        if (!names.isEmpty()) {
            rows.add(heading(NAMES_LABEL, 1, names, false));
            rows.addAll(StageRows.of(names).rows());
        }
        return rows;
    }

    /**
     * Whether a row is one of the two steps rather than a stage of the names pass.
     *
     * @param row a row of {@link #rows()}
     * @return {@code true} for the brief's or the names pass's own row, {@code false} for a stage under it
     */
    public static boolean isStep(final StepEntry row) {
        return row.kind() == StepKind.STAGE && (BRIEF_LABEL.equals(row.label()) || NAMES_LABEL.equals(row.label()));
    }

    // A step ends when all it planned has ended, when the step after it has begun, or when it failed: a failed step
    // starts nothing more, and the run goes on with what the code's scans left.
    private static StepEntry heading(final String label, final int index, final StepLog log, final boolean followed) {
        final boolean failed = isFailed(log);
        final boolean ended = failed || followed || (log.running() == null && log.done() >= log.total());
        final StepResult result = failed ? StepResult.FAILED : StepResult.DONE;
        return new StepEntry(
                        StepKind.STAGE,
                        label,
                        index,
                        ended ? StepState.ENDED : StepState.STARTED,
                        null,
                        ended ? result : null,
                        null)
                .withRequests(requestsOf(log));
    }

    // A failed stage of the names pass, or a failed last request of the brief (its synthesis, or the window it
    // stopped at); a request sent again after a timeout ends failed too, but is never the last entry.
    private static boolean isFailed(final StepLog log) {
        final List<StepEntry> entries = log.entries();
        return !entries.isEmpty()
                && (entries.getLast().result() == StepResult.FAILED
                        || entries.stream()
                                .anyMatch(entry ->
                                        entry.kind() == StepKind.STAGE && entry.result() == StepResult.FAILED));
    }

    // A step that ended with no call (a skipped synthesis) sent no request.
    private static int requestsOf(final StepLog log) {
        return (int) log.entries().stream()
                .filter(entry -> entry.kind() == StepKind.REQUEST && entry.result() != StepResult.NO_CALL)
                .count();
    }
}
