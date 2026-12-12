package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.state.NamesStyleViewModel;

/**
 * The "Names and dialogue in the book" fold on Export: counted again from the stored texts each time the screen reads
 * its figures, the rows that need a decision first, and a row that leads to Names &amp; style (design D19). Its own
 * class because {@code ExportScreenTest} is near the 400-line limit.
 */
class ExportScreenRenderingsTest extends ExportScreenTestBase {

    private static final Path EPUB = Path.of("Frankenstein.epub");
    private static final Row VELK = new Row(
            "Velk", TermType.PLACE, 26, List.of(new Rendering("Велк", 15), new Rendering("Вельк", 11)), State.SPLIT);

    private static List<Row> agreed(final int count) {
        return IntStream.range(0, count)
                .mapToObj(at ->
                        new Row("Name" + at, TermType.CHARACTER, 5, List.of(new Rendering("Ім" + at, 5)), State.AGREED))
                .toList();
    }

    private void showWithRenderings(final RenderingReport renderings) throws TimeoutException {
        desk.willAnswerCounts(counts(0));
        exportService().openWorkIs(new ExportOpenWork(0, 0, List.of(), 0, renderings));
        openAndShowExport(EPUB);
        awaitFx(() -> isShown("export-renderings"));
    }

    private void readAgain(final RenderingReport renderings) throws TimeoutException {
        exportService().openWorkIs(new ExportOpenWork(0, 0, List.of(), 0, renderings));
        onFx(() -> exports().refreshStatement());
        awaitFx(() -> exports().figures().get() != null
                && renderings.equals(exports().figures().get().open().renderings()));
    }

    private String textOfNode(final String id) {
        return ((Labeled) required(id)).getText();
    }

    @Test
    void export_storedTextsWithOneSplitRow_showsTheFoldLine() throws TimeoutException {
        showWithRenderings(new RenderingReport(
                Stream.concat(agreed(41).stream(), Stream.of(VELK)).toList(), 1380, 46, 0, 0));

        assertThat(((TitledPane) required("export-renderings")).isExpanded()).isFalse();
        assertThat(textOfNode("export-renderings-summary"))
                .isEqualTo("Names: 41 the same all through, 1 written two ways, 0 without a translation · Speech:"
                        + " 1,380 with a dash, 46 in quotation marks");
        assertThat(textOfNode("export-renderings-row-0")).isEqualTo("Velk — Велк 15 · Вельк 11");
    }

    // The rows that need a decision come first: the split ones, then those the book never translated.
    @Test
    void export_splitAndEmptyRows_listsThemBeforeTheAgreedOnes() throws TimeoutException {
        final Row marrow = new Row("Marrow Lane", TermType.PLACE, 12, List.of(), State.NONE);
        showWithRenderings(new RenderingReport(
                Stream.concat(agreed(2).stream(), Stream.of(marrow, VELK)).toList(), 0, 0, 0, 0));

        assertThat(textOfNode("export-renderings-row-0")).isEqualTo("Velk — Велк 15 · Вельк 11");
        assertThat(textOfNode("export-renderings-row-1"))
                .isEqualTo("Marrow Lane — no translation found in 12 paragraphs");
        assertThat(textOfNode("export-renderings-agreed")).isEqualTo("The same all through: Name0, Name1");
    }

    @Test
    void export_noDecidedParagraph_showsNoFold() throws TimeoutException {
        desk.willAnswerCounts(counts(0));
        exportService().openWorkIs(new ExportOpenWork(0, 0, List.of(), 0, null));
        openAndShowExport(EPUB);
        awaitFx(() -> exports().figures().get() != null);

        assertThat(isShown("export-renderings")).isFalse();
    }

    // Hale read agreed with 24; an edit saved on the review desk writes the second spelling, and the next read shows
    // it.
    @Test
    void export_personEditsBackToTheMinoritySpelling_showsTheRowSplitOnTheNextRead() throws TimeoutException {
        showWithRenderings(new RenderingReport(
                List.of(new Row("Hale", TermType.CHARACTER, 24, List.of(new Rendering("Гейл", 24)), State.AGREED)),
                0,
                0,
                0,
                0));

        readAgain(new RenderingReport(
                List.of(new Row(
                        "Hale",
                        TermType.CHARACTER,
                        24,
                        List.of(new Rendering("Гейл", 23), new Rendering("Хейл", 1)),
                        State.SPLIT)),
                0,
                0,
                0,
                0));

        assertThat(textOfNode("export-renderings-row-0")).isEqualTo("Hale — Гейл 23 · Хейл 1");
    }

    @Test
    void renderingsRow_pressed_opensNamesStyleWithTheRowSelected() throws TimeoutException {
        final GlossaryEntry hale =
                GlossaryEntry.of("e:hale", "p1", "Hale", "Гейл", TermType.CHARACTER, Gender.MALE, false);
        final GlossaryEntry velk =
                GlossaryEntry.of("e:velk", "p1", "Velk", null, TermType.PLACE, Gender.UNKNOWN, false);
        showWithRenderings(new RenderingReport(List.of(VELK), 0, 0, 0, 0));
        glossary.willAnswer(Result.ok(List.of(hale, velk)));

        onFx(() -> ((Hyperlink) required("export-renderings-row-0")).fire());
        awaitFx(() -> selectedTerm().equals("Velk"));

        assertThat(ThemeTestSupport.onFx(() -> navigator.currentView().get())).isEqualTo(ViewNames.NAMES_STYLE);
        assertThat(selectedTerm()).isEqualTo("Velk");
    }

    // The person asked for this row, so a "changed only" filter that hides it gives way.
    @Test
    void renderingsRow_rowHiddenByTheChangedFilter_turnsTheFilterOffAndSelectsIt() throws TimeoutException {
        final GlossaryEntry velk =
                GlossaryEntry.of("e:velk", "p1", "Velk", null, TermType.PLACE, Gender.UNKNOWN, false);
        showWithRenderings(new RenderingReport(List.of(VELK), 0, 0, 0, 0));
        glossary.willAnswer(Result.ok(List.of(velk)));
        onFx(() -> names().marks().glossary().onlyChanged().set(true));

        onFx(() -> ((Hyperlink) required("export-renderings-row-0")).fire());
        awaitFx(() -> selectedTerm().equals("Velk"));

        assertThat(ThemeTestSupport.onFx(
                        () -> names().marks().glossary().onlyChanged().get()))
                .isFalse();
    }

    // A term the glossary no longer holds selects nothing, and the request does not linger for a later visit.
    @Test
    void renderingsRow_termNotInTheGlossary_dropsTheRequest() throws TimeoutException {
        final GlossaryEntry hale =
                GlossaryEntry.of("e:hale", "p1", "Hale", "Гейл", TermType.CHARACTER, Gender.MALE, false);
        showWithRenderings(new RenderingReport(List.of(VELK), 0, 0, 0, 0));
        glossary.willAnswer(Result.ok(List.of(hale)));

        onFx(() -> ((Hyperlink) required("export-renderings-row-0")).fire());
        awaitFx(() -> names().requestedRow().get() == null);

        assertThat(selectedTerm()).isEmpty();
    }

    // IF a row reached by Tab drew no ring, THEN a keyboard user could not see which name Enter would open.
    @Test
    void renderingsRow_reachedByTab_drawsTheFocusRing() throws TimeoutException {
        showWithRenderings(new RenderingReport(List.of(VELK), 0, 0, 0, 0));
        onFx(() -> {
            final TitledPane fold = (TitledPane) required("export-renderings");
            fold.setExpanded(true);
            fold.requestFocus();
        });

        final Node focused = ThemeTestSupport.onFx(this::pressTab);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(focused.getId()).isEqualTo("export-renderings-row-0");
        assertThat(ThemeTestSupport.onFx(() ->
                        ((Region) focused).getBorder().getStrokes().getFirst().getTopStroke()))
                .isNotEqualTo(Color.TRANSPARENT);
    }

    private NamesStyleViewModel names() {
        return injector.getInstance(NamesStyleViewModel.class);
    }

    @SuppressWarnings("unchecked")
    private String selectedTerm() {
        return ThemeTestSupport.onFx(() -> {
            final TableView<GlossaryEntry> table =
                    (TableView<GlossaryEntry>) scene.getRoot().lookup("#names-style-table");
            final GlossaryEntry selected =
                    table == null ? null : table.getSelectionModel().getSelectedItem();
            return selected == null ? "" : selected.term();
        });
    }
}
