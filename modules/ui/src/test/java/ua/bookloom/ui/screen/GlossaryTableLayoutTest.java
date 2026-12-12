package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Locale;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumnBase;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.FitProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;

/** The glossary table's rows: every cell's content sits on the row's centre line, and an empty table says why. */
class GlossaryTableLayoutTest extends TranslatingScreenTestBase {

    private static final double ROW_CENTRE = 23;
    private static final double ONE_PIXEL = 1;
    // Measured at 13 px in Ukrainian: "персонаж · книга" 98.6 px and "жіночий · книга" 87.9 px, plus 26 px of cell.
    private static final double KIND_ONE_LINE = 126;
    private static final double GENDER_ONE_LINE = 115;
    private static final GlossaryEntry VICTOR =
            GlossaryEntry.of("e1", "p1", "Victor", "Віктор", TermType.CHARACTER, Gender.MALE, true);

    private void showGlossary(final List<GlossaryEntry> entries) throws Exception {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(BOOK);
        chooseTarget();
        glossary.willAnswer(Result.ok(entries));
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));
    }

    private TableView<?> table() {
        return (TableView<?>) required("names-style-table");
    }

    private List<Double> contentCentreOffsets() {
        return ThemeTestSupport.onFx(() -> {
            final TableRow<?> row = table().lookupAll(".table-row-cell").stream()
                    .map(node -> (TableRow<?>) node)
                    .filter(candidate -> candidate.getItem() != null)
                    .findFirst()
                    .orElseThrow();
            final Bounds rowBounds = row.localToScene(row.getBoundsInLocal());
            return row.getChildrenUnmodifiable().stream()
                    .map(child -> child instanceof TableCell<?, ?> cell ? cell.getGraphic() : null)
                    .filter(java.util.Objects::nonNull)
                    .map(graphic -> centreY(graphic) - rowBounds.getMinY())
                    .toList();
        });
    }

    private static double centreY(final Node graphic) {
        final Bounds bounds = graphic.localToScene(graphic.getBoundsInLocal());
        return (bounds.getMinY() + bounds.getMaxY()) / 2;
    }

    // IF a cell's padding or border pushed its content off the row's middle, THEN the type, target and lock would sit
    // at
    // different heights; every cell's content centre is at the middle of the 46 px row, within a pixel.
    @Test
    void row_rendered_hasEveryCellContentCentredOnTheRow() throws Exception {
        showGlossary(List.of(VICTOR));
        awaitFx(() -> !contentCentreOffsets().isEmpty());

        assertThat(contentCentreOffsets())
                .hasSizeGreaterThanOrEqualTo(5)
                .allSatisfy(offset -> assertThat(offset).isCloseTo(ROW_CENTRE, within(ONE_PIXEL)));
    }

    // IF a column could be dragged narrower than its header and a typical value, THEN its content would vanish.
    @Test
    void glossaryColumns_minimumWidths_holdTheHeaderAndAValue() throws Exception {
        showGlossary(List.of(VICTOR));

        assertThat(ThemeTestSupport.onFx(() -> table().getColumns().stream()
                        .map(TableColumnBase::getMinWidth)
                        .toList()))
                .satisfiesExactly(
                        term -> assertThat(term).isGreaterThanOrEqualTo(96),
                        kind -> assertThat(kind).isGreaterThanOrEqualTo(KIND_ONE_LINE),
                        forms -> assertThat(forms)
                                .as("an empty Forms column is its header's width")
                                .isLessThan(76),
                        target -> assertThat(target).isGreaterThanOrEqualTo(170),
                        state -> assertThat(state).isGreaterThanOrEqualTo(80),
                        gender -> assertThat(gender).isGreaterThanOrEqualTo(GENDER_ONE_LINE),
                        remove -> assertThat(remove).isGreaterThanOrEqualTo(36));
        assertThat(ThemeTestSupport.onFx(() -> table().getFixedCellSize())).isEqualTo(46);
    }

    // IF an empty table drew nothing, THEN a person would not know whether the scan is pending or found nothing.
    @Test
    void table_withNoNames_saysSoAndHowToAddSome() throws Exception {
        showGlossary(List.of());

        awaitFx(() -> table().lookupAll(".glossary-empty").stream().anyMatch(Node::isVisible));

        assertThat(ThemeTestSupport.onFx(() -> table().lookupAll(".glossary-empty").stream()
                        .map(node -> ((Label) node).getText())
                        .findFirst()))
                .hasValue("No names yet. Scan the book for them, or add one.");
    }

    // IF a search that matches nothing showed "no names yet", THEN the person would think the book has none.
    @Test
    void table_searchMatchesNothing_saysTheSearchMatchedNone() throws Exception {
        showGlossary(List.of(VICTOR));
        awaitFx(() -> !contentCentreOffsets().isEmpty());

        onFx(() -> ((TextField) required("names-style-search")).setText("zzz"));

        awaitFx(() -> table().lookupAll(".glossary-empty").stream()
                .anyMatch(node -> node.isVisible() && "No name matches the search.".equals(((Label) node).getText())));
        assertThat(table().lookupAll(".glossary-empty").stream()
                        .filter(Node::isVisible)
                        .map(node -> ((Label) node).getText()))
                .contains("No name matches the search.");
    }

    // IF a value that fits its column in one line still wrapped, THEN every row would grow tall: a value whose words,
    // measured in the platform's font, fit the column's text width is one line; a longer one wraps at most once. On the
    // owner's Mac both common Ukrainian values fit; the Ubuntu font is a fifth wider, so there they wrap once.
    @ParameterizedTest
    @CsvSource({"1000", "1024"})
    void kindAndGender_ukrainianCommonValues_areOneLineWhenTheyFit(final double width) throws Exception {
        useLocale(Locale.forLanguageTag("uk"));
        resizeScene(width, 700);
        final GlossaryEntry book =
                VICTOR.withType(TermType.CHARACTER, Origin.BOOK).withGenderFrom(Gender.FEMALE, Origin.BOOK);
        showGlossary(List.of(book));
        awaitFx(() -> table().getWidth() > 0 && table().lookup(".glossary-wraps .text") != null);

        final List<String> verdicts = ThemeTestSupport.onFx(() -> table().lookupAll(".glossary-wraps").stream()
                .filter(Node::isVisible)
                .map(node -> (Text) node.lookup(".text"))
                .map(GlossaryTableLayoutTest::verdict)
                .toList());

        assertThat(verdicts)
                .hasSize(2)
                .allSatisfy(verdict -> assertThat(verdict).isEmpty());
        assertThat(ThemeTestSupport.onFx(() -> FitProbe.cutParts(table()))).isEmpty();
    }

    // Empty when the value is one line if it fits its width and at most two lines if not.
    private static String verdict(final Text shown) {
        final Text probe = new Text(shown.getText());
        probe.setFont(shown.getFont());
        final double oneLine = probe.getLayoutBounds().getHeight();
        final boolean fits = probe.getLayoutBounds().getWidth() <= shown.getWrappingWidth();
        final double lines = shown.getLayoutBounds().getHeight() / oneLine;
        final boolean right = fits ? lines < 1.5 : lines < 2.5;
        return right ? "" : shown.getText() + (fits ? " fits but wraps" : " wraps more than once");
    }
}
