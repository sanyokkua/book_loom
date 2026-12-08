package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tab;
import javafx.scene.control.ToggleButton;
import org.controlsfx.control.SegmentedButton;
import org.controlsfx.control.ToggleSwitch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.settings.AppSetting;
import ua.bookloom.ui.FitProbe;
import ua.bookloom.ui.MemorySettings;
import ua.bookloom.ui.RecordingReviewModeChoice;
import ua.bookloom.ui.SwitchProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.UiTestInjector;
import ua.bookloom.ui.state.AutomationSettings;
import ua.bookloom.ui.state.DefaultQuality;
import ua.bookloom.ui.state.KeepAwakeGate;
import ua.bookloom.ui.state.RunState;
import ua.bookloom.ui.state.StateMirror;

/** Settings › Automation as the window builds it: the stored choices, their words and the notes around them. */
class SettingsAutomationScreenTest extends SettingsScreenTestBase {

    private final MemorySettings store = new MemorySettings();
    private final RecordingReviewModeChoice choice = new RecordingReviewModeChoice();

    @Override
    void customize(final UiTestInjector.Builder builder) {
        builder.settings(store).reviewModeChoice(choice);
    }

    private void openAutomation() throws TimeoutException {
        openSettings();
        final Tab tab = tabs().getTabs().stream()
                .filter(each -> "settings-tab-automation".equals(each.getId()))
                .findFirst()
                .orElseThrow();
        onFx(() -> tabs().getSelectionModel().select(tab));
        awaitFx(() ->
                injector.getInstance(AutomationSettings.class).loadedProperty().get());
    }

    private ToggleButton toggle(final String id) {
        return (ToggleButton) required(id);
    }

    private ToggleSwitch switchOf(final String id) {
        return (ToggleSwitch) required(id);
    }

    private void awaitStored(final AppSetting<?> setting) throws TimeoutException {
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS, TimeUnit.SECONDS, () -> store.stored(setting).isPresent());
    }

    private static void collectSwitches(final Node node, final List<ToggleSwitch> found) {
        if (node instanceof ToggleSwitch each) {
            found.add(each);
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectSwitches(child, found));
        }
    }

    // IF the tab did not say when a change takes effect, THEN a person would expect a running translation to change.
    @Test
    void automation_opened_saysChangesApplyAtOnce() throws TimeoutException {
        openAutomation();

        assertThat(text("automation-instant"))
                .isEqualTo("✓ Changes apply at once. When to stop and ask you reaches the next translation that"
                        + " starts.");
    }

    // IF the choices were worded as the short mode names, THEN the tab would not say what each one does.
    @Test
    void reviewMode_choices_areTheThreeLongPhrases() throws TimeoutException {
        openAutomation();

        assertThat(List.of(
                        toggle("automation-review-unattended").getText(),
                        toggle("automation-review-assisted").getText(),
                        toggle("automation-review-manual").getText()))
                .containsExactly("Never — translate unattended", "When something needs review", "After every segment");
    }

    // IF a choice were not stored the moment it is made, THEN the next run would not use it.
    @Test
    void reviewMode_assistedChosen_storedAssisted() throws TimeoutException {
        openAutomation();

        onFx(() -> toggle("automation-review-assisted").fire());

        awaitStored(AppSetting.REVIEW_MODE);
        assertThat(store.stored(AppSetting.REVIEW_MODE)).contains(ReviewMode.ASSISTED);
    }

    // IF the stored mode were not shown when the tab opens, THEN it would claim a different way of stopping.
    @Test
    void reviewMode_manualStored_manualSelectedWhenOpened() throws TimeoutException {
        store.put(AppSetting.REVIEW_MODE, ReviewMode.MANUAL);

        openAutomation();

        assertThat(toggle("automation-review-manual").isSelected()).isTrue();
        assertThat(toggle("automation-review-unattended").isSelected()).isFalse();
    }

    // IF a launch value decided silently, THEN the choice made here would look ignored for no reason.
    @Test
    void reviewMode_launchOverride_noteNamesBookloomReviewMode() throws TimeoutException {
        choice.overriddenBy("BOOKLOOM_REVIEW_MODE");

        openAutomation();

        assertThat(isShown("automation-review-override")).isTrue();
        assertThat(text("automation-review-override")).startsWith("BOOKLOOM_REVIEW_MODE is set for this launch");
    }

    // IF a fresh installation showed a fixed quality, THEN a small model would spend a quarter of the run proofreading.
    @Test
    void quality_freshDatabase_byTheModelIsOfferedFirstAndChosen() throws TimeoutException {
        openAutomation();

        assertThat(injector.getInstance(AutomationSettings.class)
                        .defaultQualityProperty()
                        .get())
                .isEqualTo(DefaultQuality.BY_MODEL);
        assertThat(toggle("automation-quality-by-model").getText()).isEqualTo("By the AI model");
        assertThat(((SegmentedButton) required("automation-quality"))
                        .getButtons()
                        .getFirst()
                        .getId())
                .isEqualTo("automation-quality-by-model");
        assertThat(text("automation-quality-hint"))
                .startsWith("By the AI model: Fast on a small model, Balanced otherwise.");
    }

    // IF the chosen segment were not selected before the first click, THEN the control would show no choice at all
    // although "Never - translate unattended" and "By the AI model" are what is in force (S-01).
    @Test
    void segments_freshData_showUnattendedAndByTheAiModelSelected() throws TimeoutException {
        openAutomation();

        final ToggleButton review = toggle("automation-review-unattended");
        final ToggleButton quality = toggle("automation-quality-by-model");
        assertThat(List.of(review.isSelected(), quality.isSelected())).containsOnly(true);
        assertThat(List.of(
                        review.getPseudoClassStates().toString(),
                        quality.getPseudoClassStates().toString()))
                .allSatisfy(states -> assertThat(states).contains("selected"));
        assertThat(review.getToggleGroup().getSelectedToggle()).isSameAs(review);
    }

    // IF a segment ended its words in an ellipsis, THEN "Залежно від моделі ШІ" could not be chosen with confidence.
    @ParameterizedTest(name = "{0} at {1} x {2}")
    @CsvSource({"en, 944, 600", "uk, 944, 600", "uk, 1920, 700"})
    void quality_smallestWindow_cutsNoWord(final String language, final double width, final double height)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        openAutomation();
        resizeScene(width, height);

        final List<String> cut = ThemeTestSupport.onFx(() -> FitProbe.cutParts(required("automation-quality")));

        assertThat(cut).as("segments drawn shorter than their words").isEmpty();
    }

    @Test
    void quality_byTheModelChosenAfterMax_forgetsTheStoredQuality() throws TimeoutException {
        store.put(AppSetting.DEFAULT_DIAL, QualityDial.MAX);
        openAutomation();

        onFx(() -> toggle("automation-quality-by-model").fire());

        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> store.stored(AppSetting.DEFAULT_DIAL).isEmpty());
        assertThat(toggle("automation-quality-max").isSelected()).isFalse();
    }

    @Test
    void quality_maxChosen_storedMax() throws TimeoutException {
        openAutomation();

        onFx(() -> toggle("automation-quality-max").fire());

        awaitStored(AppSetting.DEFAULT_DIAL);
        assertThat(store.stored(AppSetting.DEFAULT_DIAL)).contains(QualityDial.MAX);
    }

    @Test
    void openDesk_switchedOff_storedFalse() throws TimeoutException {
        openAutomation();

        onFx(() -> switchOf("automation-open-desk").setSelected(false));

        awaitStored(AppSetting.OPEN_REVIEW_DESK);
        assertThat(store.stored(AppSetting.OPEN_REVIEW_DESK)).contains(false);
    }

    // IF the retired last-check switch came back, THEN a person could set a default for a pass that no longer runs.
    @Test
    void noLastCheckSwitch() throws TimeoutException {
        openAutomation();

        assertThat(scene.getRoot().lookup("#automation-last-check")).isNull();
        assertThat(scene.getRoot().lookup("#automation-last-check-hint")).isNull();
    }

    // IF the switch only changed the stored value, THEN the computer would stay awake until the next launch.
    @Test
    void keepAwake_switchedOff_storedFalseAndGateOff() throws TimeoutException {
        openAutomation();

        onFx(() -> switchOf("automation-keep-awake").setSelected(false));

        awaitStored(AppSetting.KEEP_AWAKE);
        assertThat(store.stored(AppSetting.KEEP_AWAKE)).contains(false);
        assertThat(injector.getInstance(KeepAwakeGate.class).isOn()).isFalse();
    }

    @Test
    void reopen_switchedOff_storedFalse() throws TimeoutException {
        openAutomation();

        onFx(() -> switchOf("automation-reopen").setSelected(false));

        awaitStored(AppSetting.REOPEN_LAST_PROJECT);
        assertThat(store.stored(AppSetting.REOPEN_LAST_PROJECT)).contains(false);
    }

    // IF a notification switch were offered, THEN the tab would promise something the program does not do.
    @Test
    void automation_opened_noNotificationSwitch() throws TimeoutException {
        openAutomation();

        final List<ToggleSwitch> switches = ThemeTestSupport.onFx(() -> {
            final List<ToggleSwitch> found = new java.util.ArrayList<>();
            collectSwitches(required("settings-automation-host"), found);
            return found;
        });
        final List<String> words = ThemeTestSupport.onFx(() -> {
            final List<String> all = new java.util.ArrayList<>(textsUnder(required("settings-automation-host")));
            switches.forEach(each -> all.add(each.getText()));
            return all;
        });
        assertThat(switches).hasSize(3);
        assertThat(words).noneMatch(word -> word.matches("(?is).*(notif|сповіщ).*"));
    }

    // IF a running translation looked affected by the change, THEN a person would expect it to switch mid-run.
    @ParameterizedTest
    @CsvSource({"RUNNING,true", "PAUSING,true", "PAUSED,true", "STOPPING,true", "IDLE,false", "COMPLETED,false"})
    void automation_runUnderWay_runningNoteShown(final RunState state, final boolean expected) throws TimeoutException {
        openAutomation();

        onFx(() -> injector.getInstance(StateMirror.class).publishRunState(state));

        assertThat(isShown("automation-running")).isEqualTo(expected);
    }

    // IF a failed save were silent, THEN the choice would be lost at the next launch without a word.
    @Test
    void automation_storeFails_saveFailedShown() throws TimeoutException {
        openAutomation();
        store.failPuts();

        onFx(() -> switchOf("automation-reopen").setSelected(false));

        WaitForAsyncUtils.waitFor(WAIT_SECONDS, TimeUnit.SECONDS, () -> isShown("automation-save-error"));
        assertThat(((Labeled) required("automation-save-error")).getText())
                .isEqualTo("The choice could not be saved. It holds until BookLoom closes.");
    }

    // IF each switch's thumb followed its own words, THEN the three would stand at three x (S-06).
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void switches_oneGroup_startAtOneX(final String language) throws TimeoutException {
        useLocale(Locale.of(language));
        resizeScene(1440, 700);
        openAutomation();
        WaitForAsyncUtils.waitForFxEvents();

        final double first = SwitchProbe.thumbX(switchOf("automation-open-desk"));

        assertThat(List.of(
                        SwitchProbe.thumbX(switchOf("automation-keep-awake")),
                        SwitchProbe.thumbX(switchOf("automation-reopen"))))
                .allSatisfy(x -> assertThat(x).isCloseTo(first, within(0.5)));
    }
}
