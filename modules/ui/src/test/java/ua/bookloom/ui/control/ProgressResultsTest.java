package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.state.ChangeKind;
import ua.bookloom.ui.state.ChangeOrigin;
import ua.bookloom.ui.state.ChangeRow;
import ua.bookloom.ui.state.ChangeSection;
import ua.bookloom.ui.state.EditableTarget;

/**
 * The Results view of the progress dialog: the header with its counts, steps and time, the Changes tab with its rows
 * and columns, the Steps tab with each stage's requests, and the lines for a pass that changed nothing or was stopped.
 */
class ProgressResultsTest extends ProgressResultsTestBase {

    private static final int MANY_ROWS = 30;
    private static final double LIST_BOTTOM_PADDING = 40;
    // Tall enough that the dialog has more room than the 420 px the list was once capped at, and short enough for the
    // headless screen.
    private static final double TALL_WINDOW_WIDTH = 1280;
    private static final double TALL_WINDOW_HEIGHT = 780;
    private static final double NARROW_WINDOW_WIDTH = 960;
    private static final double EDGE = 0.5;

    // IF the header gave counts only, THEN the person could not tell how large and how long the operation was.
    @Test
    void subtitle_threeChanges_readsFiveAddedZeroRemovedOneChangedFortyNineStepsOneMinEightSeconds() {
        show(timed(
                49,
                108,
                added(0, "Mid"),
                added(1, "Hale"),
                added(2, "Fen"),
                added(3, "Oak"),
                added(4, "Elm"),
                changed(5, "Well")));

        assertThat(((Label) required("progress-title")).getText()).isEqualTo("Name review — results");
        assertThat(((Label) required("progress-subtitle")).getText())
                .isEqualTo("5 added · 0 removed · 1 changed · 49 steps · 1 min 48 s");
    }

    private static ChangeRow changed(final long id, final String term) {
        return new ChangeRow(
                id,
                ChangeKind.CHANGED,
                term,
                "No target · other",
                "No target · character",
                null,
                ChangeOrigin.MODEL,
                ChangeSection.NAMES);
    }

    // IF a change had no badge, THEN the Changes tab could not be scanned for what was added and what was dropped.
    @Test
    void changes_twoAddedOneRemoved_listsThreeRowsWithAChangeBadgeEach() {
        show(timed(3, 20, found(0, "Mira Holt"), found(1, "lantern"), removed(2, "Hale", "not a name")));

        assertThat(((Label) required("progress-subtitle")).getText()).startsWith("2 added · 1 removed · 0 changed");
        assertThat(texts()).contains("Change", "Mira Holt", "lantern", "Hale");
        assertThat(texts().stream().map(String::toLowerCase).toList()).contains("added", "removed");
    }

    // IF the Steps tab were missing, THEN a person could not see where the minutes of the pass went.
    @Test
    void tabs_opened_areChangesThenSteps() {
        show(ofPass(new int[] {0, 6, 2, 4, 0, 0}, added(0, "Mid")));

        final TabPane tabs = (TabPane) required("results-tabs");

        assertThat(ThemeTestSupport.onFx(
                        () -> tabs.getTabs().stream().map(Tab::getText).toList()))
                .containsExactly("Changes", "Steps");
        assertThat(ThemeTestSupport.onFx(() -> tabs.getSelectionModel().getSelectedIndex()))
                .isZero();
    }

    // An operation that made no request (Accept all) has no steps, so an empty Steps tab would only look broken.
    @Test
    void tabs_operationWithNoSteps_showsOnlyTheChanges() {
        show(results(false, added(0, "Mid")));

        final TabPane tabs = (TabPane) required("results-tabs");

        assertThat(ThemeTestSupport.onFx(
                        () -> tabs.getTabs().stream().map(Tab::getText).toList()))
                .containsExactly("Changes");
    }

    // IF the Steps tab listed requests, THEN a pass of forty calls would bury its six stages.
    @Test
    void tabs_stepsSelected_listsTheSixStepsWithTheirCounts() {
        show(ofPass(new int[] {0, 6, 2, 4, 0, 0}, added(0, "Mid")));

        selectTab(1);

        final ListView<?> steps = (ListView<?>) required("results-steps");
        assertThat(ThemeTestSupport.onFx(() -> steps.getItems().size())).isEqualTo(6);
        assertThat(texts())
                .contains(
                        "Find candidates in the book",
                        "Check which candidates are names",
                        "Write the results",
                        "4 requests",
                        "6 requests",
                        "no request");
    }

    // IF a name the pass could not give a target stayed unlisted, THEN the person would find it only by scanning the
    // table; as rows they type the target right there.
    @ParameterizedTest(name = "noRows={0}")
    @ValueSource(booleans = {false, true})
    void show_namesWithoutATarget_areRowsToTypeInUnderTheirHeadingWhateverTheOutcome(final boolean noRows) {
        final List<ChangeRow> without = List.of(untargeted(10, "Hale"), untargeted(11, "Well"));

        show(noRows ? withUntargeted(without) : withUntargeted(without, added(0, "Mid")));

        assertThat(texts()).contains("Still without a target (2)", "Hale", "Well");
        assertThat(fields()).hasSize(noRows ? 2 : 3);
    }

    // IF a typed target stayed in the dialog, THEN the person would have to find the glossary row to give it.
    @Test
    void edit_targetTypedOnAnUntargetedRow_isWrittenThroughTheGlossaryEdit() {
        show(withUntargeted(List.of(untargeted(10, "Hale"))));

        type(0, "Хейл");

        assertThat(typed).containsExactly("NAMES:key-Hale=Хейл");
    }

    // IF only untargeted rows could be edited, THEN a wrong suggestion in an added row would need the table.
    @Test
    void edit_targetTypedOnTwoAddedNames_isWrittenToEachOwnEntry() {
        show(results(false, added(0, "Mid"), added(1, "Hale")));

        type(0, "Мід");
        type(1, "Гейл");

        assertThat(typed).containsExactly("NAMES:key-Mid=Мід", "NAMES:key-Hale=Гейл");
    }

    @Test
    void edit_untouchedField_writesNothing() {
        show(withUntargeted(List.of(untargeted(10, "Hale"))));

        onFx(() -> fields().getFirst().fireEvent(new ActionEvent()));

        assertThat(typed).isEmpty();
    }

    // IF the list kept its 420 px cap, THEN in a dialog with less room the body scrolled and the last row and the
    // Change badges were clipped under the footer.
    @Test
    void list_moreRowsThanFit_fillsTheRoomTheDialogHasWithoutPushingPastItsBody() {
        resizeScene(TALL_WINDOW_WIDTH, TALL_WINDOW_HEIGHT);
        show(results(false, manyAdded()));

        final ListView<?> list = (ListView<?>) required("results-list");
        final javafx.scene.Node body = scene.getRoot().lookup(".dialog-body");
        final javafx.scene.Node heads = required("results-columns");
        final double[] edges = ThemeTestSupport.onFx(() -> new double[] {
            body.localToScene(body.getLayoutBounds()).getMaxY()
                    - list.localToScene(list.getLayoutBounds()).getMaxY(),
            list.getWidth() - heads.getLayoutBounds().getWidth()
        });

        assertThat(edges[0]).as("room left under the list").isBetween(0.0, LIST_BOTTOM_PADDING);
        assertThat(edges[1]).as("columns as wide as the list").isZero();
    }

    // IF the After field took what the kind words beside it left, THEN every row's field had its own width and the
    // kind words started at a different place on each row.
    @ParameterizedTest(name = "width={0}")
    @ValueSource(doubles = {TALL_WINDOW_WIDTH, NARROW_WINDOW_WIDTH})
    void changes_rows_afterFieldsHaveOneWidth(final double width) {
        resizeScene(width, TALL_WINDOW_HEIGHT);
        show(results(
                false,
                addedAs(0, "Mid", "c"),
                addedAs(1, "Hale", "character of the second part"),
                addedAs(2, "Fen", "place"),
                removed(3, "Well", "not a name")));

        final List<double[]> boxes =
                ThemeTestSupport.onFx(() -> required("results-list").lookupAll(".list-cell").stream()
                        .map(ListCell.class::cast)
                        .filter(cell -> cell.isVisible()
                                && cell.getItem() instanceof ChangeRow shown
                                && shown.editable() != null)
                        .map(cell -> new double[] {
                            cell.lookup("#results-target").getLayoutBounds().getWidth(),
                            sceneX(cell.lookup(".results-tag")),
                            sceneMaxX(required("results-list")) - sceneMaxX(cell.lookup(".btn-ghost"))
                        })
                        .toList());

        assertThat(boxes).hasSize(3);
        assertThat(boxes).allSatisfy(box -> {
            assertThat(box[0]).as("field width").isCloseTo(boxes.getFirst()[0], within(EDGE));
            assertThat(box[1]).as("kind words x").isCloseTo(boxes.getFirst()[1], within(EDGE));
            assertThat(box[2]).as("room right of Revert").isGreaterThanOrEqualTo(0.0);
        });
    }

    // IF the headings were laid out apart from the rows, THEN each stood off its column by the cell's padding, by the
    // row's narrower width, or by the scroll bar's width once the list scrolled.
    @ParameterizedTest(name = "many={0}")
    @ValueSource(booleans = {false, true})
    void changes_headings_startAtTheirColumnsX(final boolean many) {
        resizeScene(TALL_WINDOW_WIDTH, TALL_WINDOW_HEIGHT);
        show(
                many
                        ? results(false, manyAdded())
                        : results(false, added(0, "Mid"), added(1, "Hale"), removed(2, "Well", "not a name")));

        final double[][] pairs = ThemeTestSupport.onFx(this::headingAndCellXs);

        assertThat(pairs).hasNumberOfRows(many ? 4 : 5);
        for (final double[] pair : pairs) {
            assertThat(pair[0]).isCloseTo(pair[1], within(EDGE));
        }
    }

    // Each heading's words beside where its column starts in the first row: Term, Change, Before, After and Why.
    private double[][] headingAndCellXs() {
        final List<Node> heads = required("results-columns").lookupAll(".results-head").stream()
                .filter(head -> head instanceof Label label && !label.getText().isEmpty())
                .toList();
        final Node row = required("results-list").lookupAll(".list-cell").stream()
                .map(ListCell.class::cast)
                .filter(cell -> cell.isVisible() && cell.getIndex() == 1)
                .findFirst()
                .orElseThrow()
                .getGraphic();
        final List<Node> cells = new ArrayList<>(List.of(
                row.lookup(".glossary-term").lookup(".text"),
                row.lookup(".results-change"),
                row.lookup(".kv-value").lookup(".text"),
                row.lookup("#results-target")));
        if (heads.size() > cells.size()) {
            cells.add(row.lookup(".results-why").lookup(".text"));
        }
        return IntStream.range(0, heads.size())
                .mapToObj(index -> new double[] {sceneX(heads.get(index).lookup(".text")), sceneX(cells.get(index))})
                .toArray(double[][]::new);
    }

    private static double sceneMaxX(final Node node) {
        return node.localToScene(node.getLayoutBounds()).getMaxX();
    }

    private static double sceneX(final Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinX();
    }

    private static ChangeRow addedAs(final long id, final String term, final String rest) {
        return new ChangeRow(
                id,
                ChangeKind.ADDED,
                term,
                "—",
                "Терм · " + rest,
                null,
                ChangeOrigin.MODEL,
                ChangeSection.NAMES,
                new EditableTarget("key-" + term, "Терм", rest));
    }

    private static ChangeRow[] manyAdded() {
        return IntStream.range(0, MANY_ROWS)
                .mapToObj(index -> added(index, "A" + index))
                .toArray(ChangeRow[]::new);
    }

    private List<TextField> fields() {
        return ThemeTestSupport.onFx(() -> scene.getRoot().lookupAll("#results-target").stream()
                .map(TextField.class::cast)
                .toList());
    }

    private void type(final int index, final String text) {
        onFx(() -> {
            final TextField field = fields().get(index);
            field.setText(text);
            field.fireEvent(new ActionEvent());
        });
    }

    // IF text finds and model additions shared one "Added" heading, THEN the person could not tell what needed no
    // model.
    @Test
    void show_addedRowsOfBothOrigins_groupsThemUnderFoundInTheTextAndAddedByTheModel() {
        show(results(false, found(0, "imp"), added(1, "pentacle"), found(2, "master")));

        assertThat(texts()).contains("Found in the text (2)", "Added by the model (1)");
        assertThat(texts().indexOf("Found in the text (2)")).isLessThan(texts().indexOf("Added by the model (1)"));
    }

    @Test
    void show_addedRowsOfOneOrigin_keepsThePlainAddedHeading() {
        show(results(false, added(0, "Mid"), added(1, "Hale")));

        assertThat(texts()).contains("Added (2)").doesNotContain("Added by the model (2)", "Found in the text (0)");
    }

    @Test
    void show_aRowWithAReason_showsTheWhyColumnWithTheReasonAndADashElsewhere() {
        show(results(false, added(0, "Mid"), removed(1, "Well", "not a name")));

        assertThat(texts()).contains("Why", "not a name", "—");
    }

    // IF the column showed with nothing in it, THEN every row would carry a dead cell.
    @Test
    void show_noRowHasAReason_hasNoWhyColumn() {
        show(results(false, added(0, "Mid")));

        assertThat(texts()).doesNotContain("Why", "not a name");
    }

    @Test
    void show_nothingChanged_saysSoInOnePlainLineWithNoRowsOrUndo() {
        show(results(false));

        assertThat(texts()).contains("Nothing changed.");
        assertThat(scene.getRoot().lookup("#results-undo-all")).isNull();
        assertThat(scene.getRoot().lookup("#results-list")).isNull();
    }

    @Test
    void show_stopped_saysNothingWasChanged() {
        show(results(true));

        assertThat(texts()).contains("Stopped. Nothing was changed.");
    }

    @Test
    void list_manyRows_hasFixedRowHeightsAndOneItemPerRowAndHeading() {
        show(results(false, added(0, "Mid"), removed(1, "Well", null)));

        final ListView<?> list = (ListView<?>) required("results-list");

        assertThat(list.getFixedCellSize()).isEqualTo(40.0);
        assertThat(ThemeTestSupport.onFx(() -> list.getItems().size())).isEqualTo(4);
    }
}
