package ua.bookloom.ui.screen;

import java.util.Objects;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.control.Button;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.Navigator;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.control.StepFooter;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.RunStateSource;
import ua.bookloom.ui.state.RunStateView;
import ua.bookloom.ui.state.RunStateView.RunAction;
import ua.bookloom.ui.state.TargetBeforeStart;
import ua.bookloom.ui.state.TranslatingViewModel;

/**
 * Import's main action (design D21): Translate automatically while the Translating toolbar offers a start, Go to
 * Translating while it does not (a run at work, paused or stopped, one paused in its Prepare stage at 0 % too).
 *
 * <p>Whether a start is offered, and why it cannot be pressed (no AI model, other model work), is read from the
 * toolbar's own start action, so Import never offers a command the run would refuse. A press on a brief with no target
 * language first asks for one (design D23) and stores it; then it sends the one START command Names &amp; style sends
 * and opens Translating first, where a refused start or a provider error is shown: "automatic" is not a second kind of
 * run, every run does the Prepare steps the person left undone. The row
 * source outlives the screen, so it is listened to weakly, with the strong reference held by the button.
 */
@Slf4j
final class ImportAutoAction {

    static final String ID = "import-auto";

    private static final String LISTENER_KEY = "import-auto-listener";

    private final Messages messages;
    private final Navigator navigator;
    private final RunStateSource runs;
    private final TranslatingViewModel translating;
    private final TargetBeforeStart target;

    ImportAutoAction(
            final Messages messages, final Navigator navigator, final RunView run, final TargetBeforeStart target) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.navigator = Objects.requireNonNull(navigator, "navigator");
        this.runs = Objects.requireNonNull(run, "run").runs();
        this.translating = run.translating();
        this.target = Objects.requireNonNull(target, "target");
    }

    StepFooter.Action action() {
        return new StepFooter.Action(
                ID,
                messages.get(MessageKey.IMPORT_AUTO),
                messages.get(MessageKey.IMPORT_AUTO_TIP),
                "btn-primary",
                this::onPress);
    }

    /** Keeps the footer's forward button worded and enabled as the run-state row says, for as long as it is shown. */
    void follow(final StepFooter footer) {
        final Button button = footer.forwardButton();
        final ChangeListener<RunStateView> onRow = (observed, was, now) -> show(button, now);
        button.getProperties().put(LISTENER_KEY, onRow);
        runs.view().addListener(new WeakChangeListener<>(onRow));
        show(button, runs.view().get());
    }

    // The row changes on every tick of the run's clocks, so the button is touched, and logged, only on a change.
    private void show(final Button button, final RunStateView row) {
        final @Nullable RunAction start = startOf(row);
        final boolean held = start != null && !start.enabled();
        final String label =
                messages.get(start == null ? MessageKey.RUN_ACTION_GO_TRANSLATING : MessageKey.IMPORT_AUTO);
        final String tip = tipFor(start);
        if (label.equals(button.getText())
                && button.isDisable() == held
                && tip.equals(Tips.explanationOf(button).orElse(""))) {
            return;
        }
        log.debug(
                "import offers {}, held {}, in run state {}",
                start == null ? "go to translating" : "translate automatically",
                held,
                row.row());
        button.setText(label);
        button.setDisable(held);
        // The reason a held action gives is its tooltip and accessible help only: a line beside it would not fit the
        // toolbar at the smallest window, and the title bar's chip and the navigation footer already name a missing
        // AI model on every screen (design D23).
        Tips.install(button, tip);
    }

    private String tipFor(final @Nullable RunAction start) {
        if (start == null) {
            return messages.get(MessageKey.RUN_ACTION_GO_TRANSLATING_TIP);
        }
        return start.enabled()
                ? messages.get(MessageKey.IMPORT_AUTO_TIP)
                : start.tip().in(messages);
    }

    private static @Nullable RunAction startOf(final RunStateView row) {
        return row.toolbar().stream()
                .filter(offered -> RunStateView.START.equals(offered.id()))
                .findFirst()
                .orElse(null);
    }

    private void onPress() {
        final RunStateView row = runs.view().get();
        if (startOf(row) == null) {
            log.debug("go to translating pressed on import, the run state is {}", row.row());
            navigator.navigate(ViewNames.TRANSLATING);
            return;
        }
        log.info("translate automatically pressed on import, the run state is {}", row.row());
        target.thenStart(() -> {
            // First, as on Names & style: starting registers the preparation as blocking work, which refuses
            // navigation.
            navigator.navigate(ViewNames.TRANSLATING);
            translating.start();
        });
    }
}
