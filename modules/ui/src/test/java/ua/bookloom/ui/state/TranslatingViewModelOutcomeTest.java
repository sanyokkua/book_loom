package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;

/** How a run's end is announced here: a stopped or failed run raises nothing (a completed one is the Export view model's). */
class TranslatingViewModelOutcomeTest extends TranslatingViewModelTestBase {

    // IF a stop raised a toast or a dialog, THEN a choice the person made would be reported as if it had gone wrong.
    @Test
    void run_isStopped_raisesNoToastAndPresentsNoError() throws Exception {
        openBookAndChooseModel();
        buildViewModel();
        startAndPrepare();
        press(viewModel::stop);

        job.finish(Result.ok(cancelledReport()));

        awaitState(RunState.STOPPED);
        assertThat(outcomeToasts()).isEmpty();
        assertThat(errors.presented()).isEmpty();
    }

    // IF a failed run raised the completion toast, THEN the person would be told a broken run had finished.
    @Test
    void run_fails_raisesNoCompletionToast() throws Exception {
        openBookAndChooseModel();
        buildViewModel();
        startAndPrepare();

        job.finish(Result.err(error()));

        awaitState(RunState.FAILED);
        assertThat(outcomeToasts()).isEmpty();
    }
}
