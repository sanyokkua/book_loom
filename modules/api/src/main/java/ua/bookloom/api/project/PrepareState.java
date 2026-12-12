package ua.bookloom.api.project;

/**
 * Which Prepare steps of a project have finished, so a continued run starts at the step it still lacks and repeats
 * none that is stored.
 *
 * @param briefDone whether the brief step has finished
 * @param namesDone whether the names step has finished and its result is stored
 */
public record PrepareState(boolean briefDone, boolean namesDone) {

    /**
     * Returns the state of a project no step has finished for.
     *
     * @return a state with both steps open
     */
    public static PrepareState none() {
        return new PrepareState(false, false);
    }

    /**
     * Returns this state with the brief step finished.
     *
     * @return a state with {@code briefDone} set and {@code namesDone} unchanged
     */
    public PrepareState withBriefDone() {
        return new PrepareState(true, namesDone);
    }

    /**
     * Returns this state with the names step finished.
     *
     * @return a state with {@code namesDone} set and {@code briefDone} unchanged
     */
    public PrepareState withNamesDone() {
        return new PrepareState(briefDone, true);
    }
}
