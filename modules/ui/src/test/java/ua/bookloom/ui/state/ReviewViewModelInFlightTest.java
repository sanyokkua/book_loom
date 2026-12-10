package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

/**
 * A desk action holds the actions until the desk answers: on a real book the answer takes seconds, and a person who sees
 * nothing change presses Accept again and again, each press one more whole-book read.
 */
class ReviewViewModelInFlightTest extends ReviewViewModelTestBase {

    private static final String SEGMENT = "ch05.xhtml:11";

    private void selectQueued() {
        chooseModel(MODEL);
        select(SEGMENT);
        queued.runAll();
        setRunState(RunState.COMPLETED);
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void accept_pressedAgainBeforeTheDeskAnswers_sendsOneAction() {
        buildReview(queued);
        buildViewModel();
        selectQueued();

        press(review::accept);
        press(review::accept);
        queued.runAll();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(desk.calls()).filteredOn(call -> call.startsWith("accept(")).hasSize(1);
    }

    @Test
    void accept_inFlight_holdsTheActionsWithNoLockNoteUntilTheDeskAnswers() {
        buildReview(queued);
        buildViewModel();
        selectQueued();

        press(review::accept);

        assertThat(onFx(() -> review.actionsAvailable().get())).isFalse();
        assertThat(onFx(() -> review.acceptAvailable().get())).isFalse();
        assertThat(onFx(() -> review.lockReason().get())).isNull();

        queued.runAll();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(onFx(() -> review.actionsAvailable().get())).isTrue();
    }
}
