package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.SegmentView;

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

    // The whole-book count takes seconds on a real book: the next segment shows without waiting for it.
    @Test
    void accept_answered_showsTheNextSegmentBeforeTheCountIsRead() {
        buildReview(queued);
        buildViewModel();
        selectQueued();
        queued.runAll();
        WaitForAsyncUtils.waitForFxEvents();
        final int before = desk.calls().size();

        press(review::accept);
        queued.runAt(0);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(desk.calls().subList(before, desk.calls().size())).noneMatch(call -> call.startsWith("counts("));
        assertThat(onFx(() -> review.selected().get()))
                .isNotNull()
                .extracting(SegmentView::segmentId)
                .isNotEqualTo(SEGMENT);
        assertThat(queued.pending()).isPositive();
    }
}
