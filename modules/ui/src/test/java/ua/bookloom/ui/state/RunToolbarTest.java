package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.ui.FxTestBase;
import ua.bookloom.ui.ScriptedReviewDesk;
import ua.bookloom.ui.i18n.LocaleProvider;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.RunStateView.RunAction;

/** The toolbar's run actions, read from the segment counts the review desk gives. */
@SuppressWarnings("NullAway.Init")
class RunToolbarTest extends FxTestBase {

    private static final Messages ENGLISH = new Messages((LocaleProvider) () -> Locale.ENGLISH);
    private static final int SEGMENTS = 142;
    private static final int AWAITING = 3;

    private final ScriptedReviewDesk desk = new ScriptedReviewDesk();
    private PendingCount stored;

    @Override
    public void start(final Stage stage) {
        stored = new PendingCount(desk, new DirectExecutor());
    }

    // IF the segments still waiting for their last draft counted as decided, THEN a project stopped inside the last
    // drafts would show Finished and offer no way to make the drafts that are missing.
    @Test
    void toolbar_stoppedWithSegmentsAwaitingLastDraft_offersContinueTranslation() {
        desk.willAnswerCounts(new ReviewCounts(SEGMENTS, 139, 0, AWAITING, 0, 0, 0, AWAITING, 0, 0, 0, 0, AWAITING));
        stored.refresh("p1");
        WaitForAsyncUtils.waitForFxEvents();
        final int decided = stored.total().get() - stored.count().get();
        final RunStateInputs inputs =
                RunInputs.in(RunState.IDLE).decided(decided).build();

        final List<RunAction> actions = RunToolbar.of(RunRow.of(inputs), inputs);

        assertThat(RunRow.of(inputs)).isEqualTo(RunRow.READY_TO_CONTINUE);
        assertThat(actions.getFirst().label().in(ENGLISH)).isEqualTo(ENGLISH.get(MessageKey.RUN_ACTION_CONTINUE));
        assertThat(actions.getFirst().enabled()).isTrue();
    }
}
