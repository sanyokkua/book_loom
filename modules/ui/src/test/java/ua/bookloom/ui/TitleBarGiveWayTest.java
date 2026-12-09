package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import javafx.scene.control.Labeled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.ui.state.RunMode;
import ua.bookloom.ui.state.RunStage;
import ua.bookloom.ui.state.RunState;
import ua.bookloom.ui.state.StateMirror;
import ua.bookloom.ui.state.Throughput;
import ua.bookloom.ui.theme.ThemeMode;

/**
 * The title bar's items give way by the window's width class (app-shell "Let title-bar items give way by priority",
 * {@code LayoutClass}): below the wide class (1440 px) the quality and review mode, the elapsed time and the speed go;
 * in a compact window (below 1040) the project's name goes too; the state text and the AI-model chip always stay.
 */
class TitleBarGiveWayTest extends ShellTestBase {

    private static final double HEIGHT = 700;
    private static final List<String> PARTS = List.of(
            "shell-run-project",
            "shell-run-state",
            "shell-run-mode",
            "shell-run-elapsed",
            "shell-run-rate",
            "shell-run-connection");

    private void translating() {
        final StateMirror mirror = injector.getInstance(StateMirror.class);
        onFx(() -> {
            mirror.publishRunStarted(
                    "project-1", "Short.epub", new RunMode(QualityDial.BALANCED, ReviewMode.UNATTENDED));
            mirror.publishProgress(ProgressFixtures.progress(7, 11, 78, 0, 22));
            mirror.live()
                    .publishThroughput(new Throughput(9.4, false, Duration.ofMinutes(70), Duration.ofMinutes(62), 9.4));
            mirror.publishRunState(RunState.RUNNING);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private String shownParts() {
        return String.join(
                " ", PARTS.stream().filter(id -> required(id).isVisible()).toList());
    }

    // IF the state or the chip gave way, THEN a narrow window would hide whether the AI model is answering.
    @ParameterizedTest
    @CsvSource({
        "1440, shell-run-project shell-run-state shell-run-mode shell-run-elapsed shell-run-rate shell-run-connection",
        "1439, shell-run-project shell-run-state shell-run-connection",
        "1280, shell-run-project shell-run-state shell-run-connection",
        "1040, shell-run-project shell-run-state shell-run-connection",
        "1023, shell-run-state shell-run-connection",
        "1000, shell-run-state shell-run-connection"
    })
    void titleBar_windowWidth_givesWayByPriority(final double width, final String expected) {
        translating();

        resizeScene(width, HEIGHT);

        assertThat(shownParts()).isEqualTo(expected);
    }

    // IF a part hidden for a narrow window never came back, THEN widening the window would not restore it.
    @ParameterizedTest
    @CsvSource({"1000", "1200"})
    void titleBar_wideAgainAfterNarrow_showsEveryPart(final double narrow) {
        translating();
        resizeScene(narrow, HEIGHT);

        resizeScene(1440, HEIGHT);

        assertThat(shownParts()).isEqualTo(String.join(" ", PARTS));
    }

    private void translatingWithStage() {
        translating();
        final StateMirror mirror = injector.getInstance(StateMirror.class);
        onFx(() -> mirror.live().publishStage(new RunStage(JobStage.TRANSLATE, ProofreadCoverage.NONE, 0)));
        WaitForAsyncUtils.waitForFxEvents();
    }

    // IF the phase word stayed a pill, THEN a read-only word would look as pressable as the AI-model chip.
    @ParameterizedTest
    @CsvSource({"en", "uk"})
    void titleBar_translating_phaseIsNotAChipAndPauseIsALink(final String tag) {
        useLocale(Locale.forLanguageTag(tag));
        translatingWithStage();
        resizeScene(1440, HEIGHT);

        assertThat(required("shell-run-stage").getStyleClass())
                .contains("run-status-text")
                .doesNotContain("chip", "chip-info");
        assertThat(required("shell-run-connection").getStyleClass()).contains("chip");
        assertThat(required("shell-run-control").getStyleClass())
                .contains("btn-link")
                .doesNotContain("shell-title-button");
    }

    // IF the link used the information text role, THEN Pause would be 1.9:1 on the title bar in light.
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void pauseLink_bothThemes_holdsFourAndAHalfToOneOnTheTitleBar(final boolean dark) {
        translatingWithStage();
        resizeScene(1440, HEIGHT);
        onFx(() -> themeController.setMode(dark ? ThemeMode.DARK : ThemeMode.LIGHT));
        WaitForAsyncUtils.waitForFxEvents();
        final Labeled control = (Labeled) required("shell-run-control");

        final double ratio =
                Contrast.ratio((javafx.scene.paint.Color) control.getTextFill(), Contrast.surfaceBehind(control));

        assertThat(ratio).isGreaterThanOrEqualTo(4.5);
    }

    // IF the longer Ukrainian words pushed a part out, THEN a narrow window would lose the state or the control.
    @ParameterizedTest
    @CsvSource({"uk"})
    void titleBar_ukrainianAt1000_keepsStateConnectionAndControl(final String tag) {
        useLocale(Locale.forLanguageTag(tag));
        translatingWithStage();

        resizeScene(1000, HEIGHT);

        assertThat(shownParts()).isEqualTo("shell-run-state shell-run-connection");
        assertThat(required("shell-run-control").isVisible()).isTrue();
    }
}
