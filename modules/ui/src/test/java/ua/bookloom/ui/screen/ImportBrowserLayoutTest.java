package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import javafx.css.Styleable;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.BookStats;
import ua.bookloom.api.document.StructureNode;
import ua.bookloom.api.pipeline.BookPlan;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * How the import page of an open book is arranged: dropzone, verdict line, open fold, then the one split of chapters,
 * segments and text, with the text under the segments in the compact layout and the page fitting a large window.
 */
class ImportBrowserLayoutTest extends ImportBookTestBase {

    private static final String BROWSER = "import-browser";
    private static final double SAME_ROW = 1.0;
    private static final double BROWSER_MIN_HEIGHT = 360;
    private static final double CUT_TOLERANCE = 0.5;

    private SplitPane browser() {
        return (SplitPane) required(BROWSER);
    }

    // IF the three panes were separate boxes, THEN the person could not resize one against another.
    @Test
    void browser_regularWidth_isOneSplitOfChaptersSegmentsAndTextWithTwoDividers() throws TimeoutException {
        openFactsBook();

        showAtSceneSize(1440, 900);

        final List<String> ids = ThemeTestSupport.onFx(
                () -> browser().getItems().stream().map(Styleable::getId).toList());
        assertThat(ids).containsExactly("structure-card", "structure-segments-card", "structure-text-card");
        assertThat(ThemeTestSupport.onFx(() -> browser().getDividers().size())).isEqualTo(2);
        assertThat(boundsOf("structure-segments-card").getMinX())
                .isGreaterThanOrEqualTo(boundsOf("structure-card").getMaxX());
        assertThat(boundsOf("structure-text-card").getMinX())
                .isGreaterThanOrEqualTo(boundsOf("structure-segments-card").getMaxX());
        assertThat(boundsOf("structure-text-card").getMinY())
                .isCloseTo(boundsOf("structure-card").getMinY(), within(SAME_ROW));
    }

    // IF a pane could shrink without limit, THEN dragging a divider would leave an unreadable sliver.
    @ParameterizedTest
    @CsvSource({"structure-card, 160", "structure-segments-card, 240", "structure-text-card, 220"})
    void panes_everyone_haveTheirMinimumWidth(final String id, final double minimum) throws TimeoutException {
        openFactsBook();

        assertThat(ThemeTestSupport.onFx(((Region) required(id))::getMinWidth)).isEqualTo(minimum);
    }

    // IF the text stayed beside the segments on a narrow window, THEN both would be squeezed below their minimums.
    @Test
    void text_compactWidth_sitsBelowTheSegments() throws TimeoutException {
        openFactsBook();

        showAtSceneSize(960, 640);

        assertThat(boundsOf("structure-text-card").getMinY())
                .isGreaterThanOrEqualTo(boundsOf("structure-segments-card").getMaxY());
        assertThat(ThemeTestSupport.onFx(() -> required("structure-text-card").isManaged()))
                .isTrue();
    }

    // IF the browser were given what is left of the window, THEN a short window would leave it a few rows tall.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"960, 640", "1440, 900"})
    void browser_anySize_isAtLeast360PixelsHigh(final double width, final double height) throws TimeoutException {
        openFactsBook();

        showAtSceneSize(width, height);

        assertThat(boundsOf(BROWSER).getHeight()).isGreaterThanOrEqualTo(BROWSER_MIN_HEIGHT);
    }

    // IF the page needed a scroll bar on a large window with the fold closed, THEN "one screen" would not hold. The
    // full-HD size cannot run here: JavaFX's headless screen is a 1000 by 1000 pixel buffer, and a window past it
    // (1920 by 1080 or 1000) takes the toolkit down, so the largest size that fits is used; the page only gains room
    // above it.
    @Test
    void page_largeWindowFoldClosed_needsNoVerticalScroll() throws TimeoutException {
        openFactsBook();
        onFx(() -> ((TitledPane) required("import-about")).setExpanded(false));

        showAtSceneSize(1440, 900);

        final ScrollPane scroll = (ScrollPane) required("import-screen");
        assertThat(contentHeight(scroll)).isLessThanOrEqualTo(viewportHeight(scroll));
    }

    // IF the open fold took the browser's room, THEN the text would shrink; the design lets the page scroll instead
    // (D24), so the browser keeps its floor and the page reaches past the viewport.
    @Test
    void page_largeWindowFoldOpen_keepsTheBrowserItsFloorAndScrolls() throws TimeoutException {
        openFactsBook();

        showAtSceneSize(1440, 900);

        final ScrollPane scroll = (ScrollPane) required("import-screen");
        assertThat(boundsOf(BROWSER).getHeight()).isGreaterThanOrEqualTo(BROWSER_MIN_HEIGHT);
        assertThat(contentHeight(scroll)).isGreaterThan(viewportHeight(scroll));
    }

    private static double contentHeight(final ScrollPane scroll) {
        return ThemeTestSupport.onFx(() -> scroll.getContent().getLayoutBounds().getHeight());
    }

    private static double viewportHeight(final ScrollPane scroll) {
        return ThemeTestSupport.onFx(() -> scroll.getViewportBounds().getHeight());
    }

    // IF the rows came in another order, THEN the verdict would not read as the answer to the dropped file.
    @Test
    void page_bookOpened_readsDropzoneVerdictFoldThenBrowser() throws TimeoutException {
        openFactsBook();

        showAtSceneSize(1440, 900);

        final Bounds dropzone = boundsOf("import-dropzone");
        final Bounds verdict = boundsOf("import-verdict");
        final Bounds fold = boundsOf("import-about");
        assertThat(dropzone.getMaxY()).isLessThanOrEqualTo(verdict.getMinY());
        assertThat(verdict.getMaxY()).isLessThanOrEqualTo(fold.getMinY());
        assertThat(fold.getMaxY()).isLessThanOrEqualTo(boundsOf(BROWSER).getMinY());
        assertThat(isInside("import-continue", "shell-actions")).isTrue();
    }

    // IF a wide pane pushed the content past the viewport, THEN a horizontal scroll bar would hide the right column.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"944, 600", "1440, 900"})
    void page_bookOpened_neverOverflowsTheViewportWidth(final double width, final double height)
            throws TimeoutException {
        openFactsBook();

        showAtSceneSize(width, height);

        final ScrollPane scroll = (ScrollPane) required("import-screen");
        assertThat(ThemeTestSupport.onFx(
                        () -> scroll.getContent().getLayoutBounds().getWidth()))
                .isLessThanOrEqualTo(
                        ThemeTestSupport.onFx(() -> scroll.getViewportBounds().getWidth()));
    }

    // IF an action were cut or pushed past the window at its smallest, THEN the person could not read or press it;
    // Import's three are the longest toolbar there is, and Ukrainian words are about a quarter longer.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void toolbar_smallestWindow_showsEveryActionWholeInsideTheWindow(final String language) throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        openFactsBook();

        showAtSceneSize(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);

        final List<String> parts = List.of("import-cancel", "import-continue", "import-auto");
        assertThat(ThemeTestSupport.onFx(() -> parts.stream()
                        .filter(id -> isCut((Region) required(id)))
                        .toList()))
                .as("toolbar actions shown shorter than their words")
                .isEmpty();
        assertThat(parts.stream().filter(id -> boundsOf(id).getMaxX() > CONTENT_AT_MINIMUM_WIDTH))
                .as("toolbar actions past the window's edge")
                .isEmpty();
    }

    private static boolean isCut(final Region part) {
        return part.getWidth() + CUT_TOLERANCE < part.prefWidth(-1);
    }

    // IF the disclosure arrow's room were kept for rows that have no children, THEN every chapter title would start
    // far right of the row's padding (W-31).
    @Test
    void chapters_flatBook_rowTextStartsAtTheRowPadding() throws TimeoutException {
        openFactsBook();
        showAtSceneSize(1440, 900);

        final double indent = ThemeTestSupport.onFx(() -> {
            final Node title = required("structure-card").lookup(".structure-row-title");
            final Node cell = required("structure-card").lookup(".structure-tree .tree-cell:filled");
            return title.localToScene(title.getBoundsInLocal()).getMinX()
                    - cell.localToScene(cell.getBoundsInLocal()).getMinX();
        });
        assertThat(indent).isLessThanOrEqualTo(12);
    }

    // IF the flat-tree fix removed the indent everywhere, THEN a part would no longer read as inside its chapter.
    @Test
    void chapters_nestedBook_keepsTheDisclosureIndent() throws TimeoutException {
        scriptChecksAndSegments(FAITHFUL, new BookPlan(Map.of(), List.of()));
        final var source = dir.resolve("nested.epub");
        projects.on(
                source,
                Result.ok(BookFixtures.structured(
                        "p1",
                        BookFormat.EPUB,
                        List.of(new StructureNode(
                                "Part", "unit-0", null, List.of(new StructureNode("Chapter", "unit-1", 1, List.of())))),
                        new BookStats(1, 10, 0, 0, 0, 0, 0, 0, Set.of()))));
        openImport();
        openBook(source);
        showAtSceneSize(1440, 900);

        final List<Double> starts =
                ThemeTestSupport.onFx(() -> required("structure-card").lookupAll(".structure-row-title").stream()
                        .map(title ->
                                title.localToScene(title.getBoundsInLocal()).getMinX())
                        .toList());
        assertThat(starts).hasSize(2);
        assertThat(starts.get(1)).isGreaterThan(starts.get(0));
    }
}
