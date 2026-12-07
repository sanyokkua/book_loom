package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.state.ActivityKind;
import ua.bookloom.ui.state.ActivityTracker;
import ua.bookloom.ui.state.ResultOffer;

/**
 * The footer rule on the progress dialog: Cancel discards the work while it runs, so it is red then; once the work
 * holds its answer, Cancel only closes without taking it, so it is the outlined secondary button beside the filled one.
 */
class DialogFooterProgressRuleTest extends ProgressWorkTestBase {

    // IF a running pass's Cancel looked like Close, THEN stopping an hour of work would look harmless.
    @ParameterizedTest
    @EnumSource(
            value = ActivityKind.class,
            names = {"NAMES_PASS", "SUGGEST_STYLE", "SUGGEST_NAME"})
    void footer_workRunning_cancelIsTheRedOutline(final ActivityKind kind) throws TimeoutException {
        begin(kind);
        await(this::isDialogShown);

        assertThat(look("progress-cancel")).isEqualTo(FooterRule.DANGER);
        assertPrimaryRightmost();
    }

    // IF Cancel stayed red beside "Apply to the brief", THEN declining the answer would read as destroying something.
    @ParameterizedTest
    @EnumSource(
            value = ActivityKind.class,
            names = {"SUGGEST_STYLE", "SUGGEST_NAME"})
    void footer_answerOffered_cancelIsSecondary(final ActivityKind kind) throws TimeoutException {
        final ActivityTracker.Handle handle = begin(kind);
        await(this::isDialogShown);

        onFx(() -> handle.offer(new ResultOffer(MessageKey.BRIEF_APPLY, true, () -> {}, () -> {})));
        await(() -> !required("progress-apply").isDisabled());

        assertThat(look("progress-cancel")).isEqualTo(FooterRule.SECONDARY);
        assertPrimaryRightmost();
    }

    private String look(final String id) {
        return ThemeTestSupport.onFx(() -> FooterRule.look((Button) required(id)));
    }

    private void assertPrimaryRightmost() {
        final List<Button> footer = ThemeTestSupport.onFx(() -> FooterRule.footer(scene.getRoot()));
        assertThat(footer.stream().filter(FooterRule::isPrimary).toList()).isSubsetOf(List.of(footer.getLast()));
    }
}
