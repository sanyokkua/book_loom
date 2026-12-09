package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Locale;
import java.util.function.Function;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.ui.FxTestBase;
import ua.bookloom.ui.Theme;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.i18n.LocaleProvider;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.Tone;

/**
 * A banner's mark is an icon of the tone, centred on the first line and never squeezed away by the words; its title,
 * text and action stand close together, so a welcome-back banner stays compact.
 */
@SuppressWarnings("NullAway.Init")
class BannerTest extends FxTestBase {

    private static final double NARROW = 320;
    // The banner slot at a 1440 px window: the window less the 236 px navigation and the content's 26 px each side.
    private static final double SLOT_AT_1440 = 1152;
    private static final double SCENE_WIDTH = 1200;
    private static final double SCENE_HEIGHT = 300;
    private static final double TOLERANCE = 0.5;
    private static final double MOST_GAP = 6;
    private static final double CENTRE_TOLERANCE = 1;
    private static final double MOST_COMPACT_HEIGHT = 96;
    private static final String LONG_WARNING = "5 segments to review have no translation and were written in the"
            + " source language: ch5 · p12, ch8 · p04, ch8 · p05, ch8 · p06, ch10 · p03";

    private VBox column;

    @Override
    public void start(final Stage stage) {
        // Wide enough for the 1440 px slot, low enough for the headless screen's buffer.
        column = new VBox();
        final StackPane root = new StackPane(column);
        root.setAlignment(Pos.TOP_LEFT);
        final Scene scene = new Scene(root, SCENE_WIDTH, SCENE_HEIGHT);
        scene.getStylesheets().add(Theme.stylesheet());
        stage.setScene(scene);
        stage.show();
    }

    private static Messages messages(final String language) {
        return new Messages((LocaleProvider) () -> Locale.forLanguageTag(language));
    }

    private Banner show(final double width, final Function<Messages, Banner> build, final String language) {
        final Banner banner = ThemeTestSupport.onFx(() -> {
            final Banner built = build.apply(messages(language));
            column.setMaxWidth(width);
            column.setPrefWidth(width);
            column.getChildren().setAll(built);
            return built;
        });
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.waitForFxEvents();
        return banner;
    }

    private static Banner welcome(final Messages messages) {
        return new Banner(
                "test-banner",
                Tone.INFO,
                messages.get(MessageKey.RUN_BANNER_WELCOME, 74, 142),
                messages.get(MessageKey.RUN_BANNER_WELCOME_TEXT, "none"));
    }

    private static Banner welcomeWithAction(final Messages messages) {
        final Banner banner = welcome(messages);
        banner.addTrailingAction("test-banner-go", messages.get(MessageKey.RUN_ACTION_GO_TRANSLATING), () -> {});
        return banner;
    }

    // The text node the label's skin draws its words with.
    private static Bounds wordsOf(final Banner banner, final String id) {
        return ThemeTestSupport.onFx(() -> {
            final Node words = banner.lookup("#" + id).lookup(".text");
            return words.localToScene(words.getLayoutBounds());
        });
    }

    private static Bounds iconOf(final Banner banner) {
        return ThemeTestSupport.onFx(() -> {
            final Node icon = banner.lookup(".banner-icon");
            return icon.localToScene(icon.getLayoutBounds());
        });
    }

    private static double centreY(final Bounds bounds) {
        return (bounds.getMinY() + bounds.getMaxY()) / 2;
    }

    // IF the mark shrank with the words, THEN the export dialog's warning showed "..." where its mark belonged.
    @Test
    void layout_longWordsInANarrowBanner_keepTheMarkWhole() {
        final Banner banner = show(NARROW, messages -> new Banner("test-banner", Tone.WARN, "", LONG_WARNING), "en");
        final Node mark = banner.lookup(".banner-mark");

        final double[] widths =
                ThemeTestSupport.onFx(() -> new double[] {mark.getLayoutBounds().getWidth(), mark.prefWidth(-1)});

        assertThat(widths[0]).isGreaterThanOrEqualTo(widths[1] - TOLERANCE);
    }

    // IF a one-line title reserved two lines, THEN a 34 px hole opened between it and its sentence.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void banner_titleAndOneSentence_areAtMostSixPixelsApart(final String language) {
        final Banner banner = show(SLOT_AT_1440, BannerTest::welcome, language);

        final double gap = wordsOf(banner, "test-banner-text").getMinY()
                - wordsOf(banner, "test-banner-title").getMaxY();

        assertThat(gap).isLessThanOrEqualTo(MOST_GAP);
    }

    // IF the mark hung at the top of its box, THEN it stood above the line it marks instead of beside it.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void banner_icon_isCentredOnTheFirstLine(final String language) {
        final Banner banner = show(SLOT_AT_1440, BannerTest::welcome, language);

        assertThat(centreY(iconOf(banner)))
                .isCloseTo(centreY(wordsOf(banner, "test-banner-title")), within(CENTRE_TOLERANCE));
    }

    // IF a builder chose its own mark, THEN the information banners showed a serif "i", a circled "i" and an icon.
    @Test
    void banner_infoTone_usesTheInfoIconWhoeverBuildsIt() {
        final Banner built = show(NARROW, messages -> new Banner("test-banner", Tone.INFO, "", LONG_WARNING), "en");
        final Banner turned = ThemeTestSupport.onFx(() -> {
            final Banner banner = new Banner("test-turned", Tone.WARN, "", LONG_WARNING);
            banner.setRole(Tone.INFO);
            return banner;
        });

        assertThat(((FontIcon) built.lookup(".banner-icon")).getIconCode()).isEqualTo(Feather.INFO);
        assertThat(((FontIcon) turned.lookup(".banner-icon")).getIconCode()).isEqualTo(Feather.INFO);
    }

    // IF two short lines and a button took 120 px, THEN the pinned banner pushed the screen's work out of view.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void banner_welcomeBack_isAtMost96PixelsHigh(final String language) {
        final Banner banner = show(SLOT_AT_1440, BannerTest::welcomeWithAction, language);

        assertThat(ThemeTestSupport.onFx(banner::getHeight)).isLessThanOrEqualTo(MOST_COMPACT_HEIGHT);
    }

    // IF a title standing alone were bold, THEN a whole sentence would shout; bold is for a short title over its text.
    @Test
    void banner_titleWithNoText_isSetInTheRegularWeight() {
        final Banner alone =
                show(SLOT_AT_1440, messages -> new Banner("test-banner", Tone.INFO, LONG_WARNING, ""), "en");
        final Label title = (Label) alone.lookup("#test-banner-title");

        assertThat(ThemeTestSupport.onFx(() -> title.getFont().getStyle())).doesNotContainIgnoringCase("bold");
    }
}
