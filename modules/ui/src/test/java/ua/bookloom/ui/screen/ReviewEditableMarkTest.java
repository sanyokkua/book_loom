package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import javafx.geometry.Bounds;
import javafx.scene.control.Label;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.ReviewFilter;
import ua.bookloom.ui.ReviewDeskFixtures;
import ua.bookloom.ui.state.RunState;

/** The chip over the translation box says in lower case, as every other chip does, whether the box can be edited. */
class ReviewEditableMarkTest extends ReviewDeskTestBase {

    private static final String MARK = "review-editable-mark";

    // IF the chip shouted in capitals, THEN it would be the one upper-case chip of the app (W-21); and IF the longer
    // Ukrainian words were cut at the smallest window, THEN the person could not read them.
    @ParameterizedTest
    @CsvSource({"en, editable", "uk, можна редагувати"})
    void mark_pausedRun_readsEditableInLowerCaseUncut(final String language, final String words) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(960, 640);

        openDesk();

        assertThat(textOf(MARK)).isEqualTo(words);
        final double[] measured = fx(() -> {
            final Label mark = (Label) required(MARK);
            final Bounds drawn = mark.localToScene(mark.getBoundsInLocal());
            final Bounds target = required("review-target")
                    .localToScene(required("review-target").getBoundsInLocal());
            return new double[] {mark.getWidth(), mark.prefWidth(-1), drawn.getMaxX(), target.getMaxX()};
        });
        assertThat(measured[0]).as("whole width").isGreaterThanOrEqualTo(measured[1] - 0.5);
        assertThat(measured[2]).as("inside the box's edge").isLessThanOrEqualTo(measured[3] + 0.5);
    }

    @ParameterizedTest
    @CsvSource({"en, read-only", "uk, лише перегляд"})
    void mark_runIsTranslating_readsReadOnlyInLowerCase(final String language, final String words) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        readyToStart();
        script(ReviewDeskFixtures.sixToReview(), List.of());
        showTranslating();
        onFx(() -> button("translating-start").fire());
        job.awaitRunStarted();
        publish(RunState.RUNNING);
        onFx(() -> injector.getInstance(ReviewDeskLauncher.class).open(ReviewFilter.ALL_FLAGGED));
        awaitFx(() -> isShown(DESK) && !rowList().getItems().isEmpty());

        assertThat(textOf(MARK)).isEqualTo(words);
    }
}
