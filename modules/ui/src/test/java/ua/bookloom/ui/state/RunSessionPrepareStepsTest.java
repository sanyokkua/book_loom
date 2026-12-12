package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.pipeline.StepChanged;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.api.pipeline.StepState;
import ua.bookloom.api.pipeline.StepsPlanned;

/**
 * The steps of the run's Prepare stage as the live card lists them: the brief's requests, then the names pass's stages
 * with their requests, each counted from zero by its own announcer.
 */
class RunSessionPrepareStepsTest extends LiveSessionTestBase {

    private static StepChanged step(
            final StepKind kind, final String label, final int index, final @Nullable StepResult ended) {
        return new StepChanged(kind, label, index, ended == null ? StepState.STARTED : StepState.ENDED, null, ended);
    }

    private static void briefOf(final RunSession session) {
        session.onEvent(new StepsPlanned(StepKind.REQUEST, 3, false));
        session.onEvent(step(StepKind.REQUEST, "knowledge", 0, null));
        session.onEvent(step(StepKind.REQUEST, "knowledge", 0, StepResult.DONE));
        session.onEvent(step(StepKind.REQUEST, "sample-1", 1, null));
        session.onEvent(step(StepKind.REQUEST, "sample-1", 1, StepResult.DONE));
        session.onEvent(step(StepKind.REQUEST, "synthesis", 2, StepResult.NO_CALL));
    }

    // The names pass: its six stages planned, the scan done with no call, the names stage sending two requests.
    private static void namesOf(final RunSession session) {
        session.onEvent(new StepsPlanned(StepKind.STAGE, 6, false));
        session.onEvent(step(StepKind.STAGE, "scan", 0, null));
        session.onEvent(step(StepKind.STAGE, "scan", 0, StepResult.NO_CALL));
        session.onEvent(new StepsPlanned(StepKind.REQUEST, 4, true));
        session.onEvent(step(StepKind.STAGE, "names", 1, null));
        session.onEvent(step(StepKind.REQUEST, "names", 0, null));
        session.onEvent(step(StepKind.REQUEST, "names", 0, StepResult.DONE));
        session.onEvent(step(StepKind.REQUEST, "names", 1, null));
    }

    private PrepareSteps shown() {
        return onFx(() -> mirror.live().prepareSteps().get());
    }

    private static List<String> labelsAndCounts(final PrepareSteps steps) {
        return steps.rows().stream()
                .map(row -> row.label() + ":" + row.requests())
                .toList();
    }

    // IF the brief's and the names pass's steps were folded into one log, THEN the names pass's first request
    // (index 0) would overwrite the brief's first request and the counts would mix.
    @Test
    void prepare_briefThenNames_keepsTwoLogs() {
        final RunSession session = session();
        session.onEvent(new StageStarted(JobStage.PREP, progress(0, 0, 3)));

        briefOf(session);
        namesOf(session);
        tick(session);

        assertThat(shown().brief().entries())
                .extracting(StepEntry::label)
                .containsExactly("knowledge", "sample-1", "synthesis");
        assertThat(shown().names().entries())
                .extracting(StepEntry::label)
                .containsExactly("scan", "names", "names", "names");
    }

    // IF the list showed the stages without the step they belong to, THEN the person could not tell the brief's
    // requests from the names pass's; a request skipped with no call is not counted.
    @Test
    void prepare_briefThenNames_rowsShowBothStepsThenTheSixStagesWithTheirRequests() {
        final RunSession session = session();
        session.onEvent(new StageStarted(JobStage.PREP, progress(0, 0, 3)));

        briefOf(session);
        namesOf(session);
        tick(session);

        assertThat(labelsAndCounts(shown()))
                .containsExactly(
                        PrepareSteps.BRIEF_LABEL + ":2",
                        PrepareSteps.NAMES_LABEL + ":2",
                        "scan:0",
                        "names:2",
                        "names-knowledge:0",
                        "names-translate:0",
                        "check:0",
                        "write:0");
        assertThat(shown().rows().get(0).isRunning()).isFalse();
        assertThat(shown().rows().get(1).isRunning()).isTrue();
    }

    // IF the Translate stage's steps (a timeout resend) were folded too, THEN they would land in the names pass's list.
    @Test
    void translateStage_stepsAreNotFolded() {
        final RunSession session = session();
        session.onEvent(new StageStarted(JobStage.PREP, progress(0, 0, 3)));
        briefOf(session);
        tick(session);
        final PrepareSteps prepared = shown();

        session.onEvent(new StageStarted(JobStage.TRANSLATE, progress(0, 0, 3)));
        session.onEvent(new StepsPlanned(StepKind.STAGE, 1, false));
        session.onEvent(step(StepKind.REQUEST, "resend", 0, null));
        tick(session);

        assertThat(shown()).isEqualTo(prepared);
    }

    // IF a names pass the model could not answer read as done, THEN the person would trust names the model never
    // checked.
    @Test
    void prepare_namesStageFailed_showsTheNamesStepFailed() {
        final RunSession session = session();
        session.onEvent(new StageStarted(JobStage.PREP, progress(0, 0, 3)));
        session.onEvent(new StepsPlanned(StepKind.STAGE, 6, false));
        session.onEvent(step(StepKind.STAGE, "scan", 0, StepResult.NO_CALL));
        session.onEvent(step(StepKind.STAGE, "names", 1, null));
        session.onEvent(step(StepKind.REQUEST, "names", 0, StepResult.FAILED));
        session.onEvent(step(StepKind.STAGE, "names", 1, StepResult.FAILED));
        tick(session);

        assertThat(shown().rows().getFirst().label()).isEqualTo(PrepareSteps.NAMES_LABEL);
        assertThat(shown().rows().getFirst().result()).isEqualTo(StepResult.FAILED);
    }
}
