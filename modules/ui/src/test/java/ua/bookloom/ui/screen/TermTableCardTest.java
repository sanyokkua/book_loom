package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.GlossaryReviewReport;
import ua.bookloom.api.project.Origin;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.control.PriorityRow;

/**
 * The glossary card of Names &amp; style, a {@link TermTableCard} (15i.U5): its toolbar in order, its look, Import and
 * Export folding into a menu first when the card is narrow, and the card filling the screen's width.
 */
class TermTableCardTest extends TermTableCardTestBase {

    // ---- the card ---------------------------------------------------------------------------------------------

    // IF the card were not built by TermTableCard, THEN its toolbar and table would drift from the shared look.
    @Test
    void card_glossary_isATermTableCard() throws Exception {
        showScreen("en", 1024, 700, ROSALIND);

        assertThat(required("names-style-card")).isInstanceOf(TermTableCard.class);
    }

    // IF the card lacked a button or kept it elsewhere, THEN the person would hunt for it.
    @ParameterizedTest
    @CsvSource({"en", "uk"})
    void toolbar_roomToSpare_offersSearchAddThenTheThreeModelActionsThenImportAndExport(final String tag)
            throws Exception {
        showScreen(tag, 1300, 800, ROSALIND);

        assertThat(shownParts("names-style")).containsExactlyElementsOf(UNFOLDED);
    }

    // IF the toolbar were a wrapping pane, THEN a narrow card would grow a second row instead of folding.
    @Test
    void toolbar_glossary_isAPriorityRow() throws Exception {
        showScreen("en", 1024, 700, ROSALIND);

        assertThat(required("names-style-toolbar")).isInstanceOf(PriorityRow.class);
    }

    @Test
    void table_glossary_hasTheCardLookAndRowHeight() throws Exception {
        showScreen("en", 1024, 700, ROSALIND);

        assertThat(table("names-style").getStyleClass()).contains("glossary-table");
        assertThat(table("names-style").getFixedCellSize()).isEqualTo(46.0);
        assertThat(required("names-style-card").getStyleClass()).contains("card");
    }

    // ---- the narrow card folds Import and Export first ----------------------------------------------------------

    // IF the narrow card dropped Scan or Add before Import and Export, THEN the actions a person uses most would be
    // the ones to vanish; Import and Export fold into the three-dot menu first.
    @ParameterizedTest
    @CsvSource({"en, 960, 640", "en, 980, 700", "uk, 960, 640", "uk, 980, 700"})
    void toolbar_narrowCard_foldsImportAndExportIntoTheMenuAndKeepsTheRest(
            final String tag, final double width, final double height) throws Exception {
        showScreen(tag, width, height, ROSALIND);

        assertThat(shownParts("names-style")).containsExactlyElementsOf(FOLDED);
    }

    @ParameterizedTest
    @CsvSource({"en, Import..., Export...", "uk, Імпорт..., Експорт..."})
    void menu_foldedToolbar_holdsImportThenExportWithTheirOwnWords(
            final String tag, final String importCaption, final String exportCaption) throws Exception {
        showScreen(tag, 960, 640, ROSALIND);

        final MenuButton more = (MenuButton) required("names-style-more");
        final List<MenuItem> files = ThemeTestSupport.onFx(() -> more.getItems().stream()
                .filter(item -> item.getId().endsWith("-import") || item.getId().endsWith("-export"))
                .toList());

        assertThat(files).extracting(MenuItem::getText).containsExactly(importCaption, exportCaption);
        assertThat(files)
                .extracting(MenuItem::getId)
                .containsExactly("names-style-more-import", "names-style-more-export");
    }

    // IF the folded menu opened no popup under a real click, THEN Import and Export would be out of reach in a narrow
    // window.
    @Test
    void menu_foldedToolbarClicked_opensAPopupOfferingImportAndExport() throws Exception {
        showScreen("en", 960, 640, ROSALIND);
        final MenuButton more = (MenuButton) required("names-style-more");
        // A window this small may leave the toolbar below the fold, where a person scrolls before clicking.
        ThemeTestSupport.onFx(() -> {
            scrollIntoView(more);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        clickOn(more);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(more::isShowing)).isTrue();
        assertThat(ThemeTestSupport.onFx(() -> Window.getWindows().stream()
                        .filter(window -> window instanceof ContextMenu && window.isShowing())
                        .flatMap(window -> window.getScene().getRoot().lookupAll(".label").stream())
                        .filter(Node::isVisible)
                        .map(label -> ((Labeled) label).getText())
                        .toList()))
                .contains("Import...", "Export...");
        clickOn("Export...");
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(ThemeTestSupport.onFx(more::isShowing)).isFalse();
    }

    // IF the menu showed Review and Translate while their buttons are in the row, THEN each action would be offered
    // twice; an item shows only once its button has folded into the menu.
    @Test
    void menu_reviewAndTranslateButtonsShown_itsItemsForThemAreHidden() throws Exception {
        showScreen("en", 1300, 800, ROSALIND);

        final MenuButton more = (MenuButton) required("names-style-more");

        assertThat(ThemeTestSupport.onFx(() -> more.getItems().stream()
                        .filter(item ->
                                item.getId().endsWith("-review") || item.getId().endsWith("-translate"))
                        .map(MenuItem::isVisible)
                        .toList()))
                .containsExactly(false, false);
    }

    // Scrolls the nearest scroll pane so that the node's top is in its viewport, as the person's wheel would.
    private static void scrollIntoView(final Node node) {
        Node walk = node.getParent();
        while (walk != null && !(walk instanceof ScrollPane)) {
            walk = walk.getParent();
        }
        if (walk instanceof ScrollPane pane && pane.getContent() != null) {
            final double top = pane.getContent()
                    .sceneToLocal(node.localToScene(node.getBoundsInLocal()))
                    .getMinY();
            final double room = pane.getContent().getBoundsInLocal().getHeight()
                    - pane.getViewportBounds().getHeight();
            pane.setVvalue(room <= 0 ? 0 : Math.min(1, top / room));
        }
    }

    /** The scene bounds of every toolbar part of a card that a person can see. */
    private List<javafx.geometry.Bounds> partBounds(final String card) {
        return ThemeTestSupport.onFx(() -> descendants(required(card + "-toolbar")).stream()
                .filter(node -> node.getId() != null && node.getId().startsWith(card + "-"))
                .filter(node -> TOOLBAR_PARTS.contains(node.getId().substring(card.length() + 1)))
                .filter(node -> node.isVisible() && node.isManaged())
                .map(node -> node.localToScene(node.getBoundsInLocal()))
                .toList());
    }

    private void assertOneLineInsideItsCard(final String card) {
        final double cardRight = ThemeTestSupport.onFx(() -> required(card + "-card")
                .localToScene(required(card + "-card").getBoundsInLocal())
                .getMaxX());
        final List<javafx.geometry.Bounds> parts = partBounds(card);
        final double firstTop = parts.get(0).getMinY();
        assertThat(parts).isNotEmpty().allSatisfy(bounds -> {
            assertThat(bounds.getMinY()).isCloseTo(firstTop, within(2.0));
            assertThat(bounds.getMaxX()).isLessThanOrEqualTo(cardRight);
        });
    }

    // IF the toolbar broke onto a second line or ran past the card, THEN the squeeze would look like a defect.
    @ParameterizedTest
    @CsvSource({"en, 960, 640", "en, 1024, 700", "en, 1920, 700", "uk, 960, 640", "uk, 1024, 700", "uk, 1920, 700"})
    void toolbar_atEachWindowSize_staysOnOneLineInsideItsCard(final String tag, final double width, final double height)
            throws Exception {
        showScreen(tag, width, height, ROSALIND);

        assertOneLineInsideItsCard("names-style");
    }

    // IF Stop pushed a caption off the row while the model works, THEN the one way out of a slow request would be
    // unreadable; Import and Export stay folded and the row stays whole.
    @ParameterizedTest
    @CsvSource({"en, 960, 640", "en, 1024, 700", "uk, 960, 640", "uk, 1024, 700"})
    void toolbar_modelActionRunning_showsStopAndStaysOnOneLine(
            final String tag, final double width, final double height) throws Exception {
        showScreen(tag, width, height, ROSALIND);
        glossary.willAnswer(Result.ok(new GlossaryReviewReport(0, 0, List.of())));
        glossary.holdModelCalls();

        onFx(() -> button("names-style-review").fire());
        awaitFx(() -> isShown("names-style-stop"));

        assertThat(shownParts("names-style"))
                .containsExactly("search", "add", "scan", "review", "translate", "stop", "more");
        assertThat(minY("names-style-stop")).isCloseTo(minY("names-style-scan"), within(2.0));
    }

    // IF the card kept the width it had beside a second card, THEN the one table would be cramped at the common window
    // widths; it fills the screen, keeps its height and folds what does not fit into the menu.
    @ParameterizedTest
    @CsvSource({"1500, 900", "1200, 800"})
    void glossaryCard_atWideWindows_fillsTheScreenWidthAndKeepsATallTable(final double width, final double height)
            throws Exception {
        showScreen("en", width, height, ROSALIND);

        final Node card = required("names-style-card");
        assertThat(card.getParent()).isInstanceOf(javafx.scene.layout.VBox.class);
        assertThat(optional("recurring-card")).isNull();
        assertThat(ThemeTestSupport.onFx(() -> card.getBoundsInLocal().getWidth()))
                .isEqualTo(ThemeTestSupport.onFx(() -> ((javafx.scene.layout.Region) card.getParent()).getWidth()));
        assertThat(ThemeTestSupport.onFx(
                        () -> required("names-style-table").getBoundsInLocal().getHeight()))
                .isGreaterThanOrEqualTo(400);
        final boolean fits = shownParts("names-style").containsAll(UNFOLDED);
        assertThat(fits || isShown("names-style-more")).isTrue();
    }

    // IF the three-dot menu kept Modena's drop-down arrow, THEN a stray triangle would sit beside the dots.
    @ParameterizedTest
    @CsvSource({"en", "uk"})
    void overflowMenu_narrow_showsNoArrow(final String tag) throws Exception {
        showScreen(tag, 960, 640, ROSALIND);

        final MenuButton more = (MenuButton) required("names-style-more");
        final double[] widths = ThemeTestSupport.onFx(() -> new double[] {
            more.lookup(".arrow-button").getLayoutBounds().getWidth(),
            more.lookup(".arrow").getLayoutBounds().getWidth()
        });

        assertThat(widths[0]).as("arrow button width").isCloseTo(0, within(0.5));
        assertThat(widths[1]).as("arrow width").isCloseTo(0, within(0.5));
    }

    // IF a header word started left of its column's values, THEN the header and the column would not line up.
    @ParameterizedTest
    @CsvSource({
        "en, 0, .text", "en, 1, .text", "en, 2, .text", "en, 3, .text-field", "en, 4, .text", "en, 5, .text",
        "uk, 0, .text", "uk, 1, .text", "uk, 2, .text", "uk, 3, .text-field", "uk, 4, .text", "uk, 5, .text"
    })
    void header_everyColumn_startsAtItsCellsTextX(final String tag, final int column, final String selector)
            throws Exception {
        showScreen(tag, 1300, 800, ROSALIND.withForms(List.of("Розалінди")));

        final TableCell<?, ?> cell = glossaryCell("Rosalind", column);
        final double[] x = ThemeTestSupport.onFx(() -> {
            final Node caption = table("names-style").getColumns().get(column).getGraphic();
            return new double[] {
                caption.lookup(".text")
                        .localToScene(caption.lookup(".text").getBoundsInLocal())
                        .getMinX(),
                cell.lookup(selector)
                        .localToScene(cell.lookup(selector).getBoundsInLocal())
                        .getMinX()
            };
        });

        assertThat(x[0]).as("header x against cell x").isCloseTo(x[1], within(1.0));
    }

    // IF the chip took its room from the field, THEN a row with a chip would have a narrower field than a row with
    // none.
    @ParameterizedTest
    @CsvSource({"en", "uk"})
    void translationField_rowsWithAndWithoutTheLikelyChip_haveOneWidth(final String tag) throws Exception {
        showScreen(
                tag,
                1300,
                800,
                ROSALIND.withSuggestedTarget("Розалінда"),
                WAND.withPinnedTarget("Паличка", Origin.USER),
                HALE);

        final List<TableCell<?, ?>> cells =
                List.of(glossaryCell("Rosalind", 3), glossaryCell("Wand", 3), glossaryCell("Hale", 3));
        final List<Double> widths = ThemeTestSupport.onFx(() -> cells.stream()
                .map(cell -> ((TextField) cell.lookup(".text-field")).getWidth())
                .toList());

        assertThat(widths).hasSize(3).allSatisfy(w -> assertThat(w).isCloseTo(widths.getFirst(), within(0.5)));
    }
}
