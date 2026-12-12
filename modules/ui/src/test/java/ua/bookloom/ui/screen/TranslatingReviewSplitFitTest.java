package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.ui.FitProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.state.RunState;

/** The finished banner's longest action, the Ukrainian split of the review count, at the window's 1000 px width. */
class TranslatingReviewSplitFitTest extends TranslatingScreenTestBase {

    // IF the split label were cut or pushed past the banner's edge, THEN the person would lose the very numbers it
    // adds.
    @Test
    void banner_ukrainianSplitAction_isWholeAndInsideTheBannerAt1000px() throws Exception {
        useLocale(Locale.forLanguageTag("uk"));
        resizeScene(1000, 700);
        readyToStart();
        desk.willAnswerCounts(new ReviewCounts(1240, 0, 0, 12, 0, 0, 0, 0, 0, 25));
        showTranslating();
        mirror().publishRunStarted("project-1", "Frankenstein.epub", null);
        mirror().live().publishSuspicious(25);
        mirror().publishOutcome(RunState.COMPLETED, completedReport(), null, () -> {});
        WaitForAsyncUtils.waitForFxEvents();

        final Button action = button("translating-review-segments");
        final Node banner = required("translating-banner");

        assertThat(action.getText())
                .startsWith("Переглянути ")
                .contains("на перевірку")
                .contains("варто переглянути");
        assertThat(ThemeTestSupport.onFx(() -> FitProbe.cutParts(banner))).isEmpty();
        assertThat(ThemeTestSupport.onFx(() -> action.getWidth() >= action.prefWidth(-1) - 0.5))
                .isTrue();
        assertThat(ThemeTestSupport.onFx(
                        () -> banner.localToScene(banner.getLayoutBounds()).getMaxX()))
                .isGreaterThanOrEqualTo(ThemeTestSupport.onFx(
                        () -> action.localToScene(action.getLayoutBounds()).getMaxX()));
    }
}
