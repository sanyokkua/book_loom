package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.StepChanged;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepState;
import ua.bookloom.api.pipeline.StepsPlanned;
import ua.bookloom.ui.state.ActivityKind;
import ua.bookloom.ui.state.ActivityTracker;

/** The progress dialog of work that never asks the model: its step reads as a sentence, with no model boxes. */
class ProgressDialogNoModelTest extends ProgressWorkTestBase {

    // IF work that never asks the model showed "What it reads" and "What it says", THEN the export would show two
    // boxes reading "Nothing yet." for as long as it ran, waiting on a reply that never comes.
    @Test
    void export_stepRunning_showsNoModelBoxesAndNoViewChoice() throws TimeoutException {
        final ActivityTracker.Handle export = begin(ActivityKind.EXPORT);
        onFx(() -> export.steps(new StepsPlanned(StepKind.REQUEST, 1, false)));
        onFx(() -> export.steps(new StepChanged(StepKind.REQUEST, "sample", 0, StepState.STARTED, null, null)));
        await(this::isDialogShown);

        assertThat(Stream.of("progress-input", "progress-output", "progress-mode")
                        .map(id -> required(id).isVisible()))
                .containsOnly(false);
    }
}
