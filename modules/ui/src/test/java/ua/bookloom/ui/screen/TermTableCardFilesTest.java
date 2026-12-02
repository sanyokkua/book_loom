package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.GlossaryImportReport;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.ui.RecordingFileChooser;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.state.FileChooserPort;

/** Search, CSV import and export and the hover explanations of the glossary card (15i.U5). */
class TermTableCardFilesTest extends TermTableCardTestBase {

    // ---- search and CSV ---------------------------------------------------------------------------------------

    private void type(final String id, final String text) {
        onFx(() -> ((TextField) required(id)).setText(text));
    }

    private List<String> listedTerms() {
        return ThemeTestSupport.onFx(() -> table("names-style").getItems().stream()
                .map(item -> ((GlossaryEntry) item).term())
                .toList());
    }

    private static List<String> termsOf(final String commaSeparated) {
        return commaSeparated.isEmpty() ? List.of() : List.of(commaSeparated.split(","));
    }

    // IF the search missed a term or its translation, THEN a long list would be read row by row.
    @ParameterizedTest
    @CsvSource(value = {"ros, Rosalind", "HAL, Hale", "Розалінда, Rosalind", "ZZZ, ''"})
    void search_glossary_keepsTheRowsWhoseTermOrTargetMatches(final String typed, final String kept) throws Exception {
        showScreen("en", 1024, 700, ROSALIND, HALE);
        awaitFx(() -> table("names-style").getItems().size() == 2);

        type("names-style-search", typed);

        assertThat(listedTerms()).containsExactlyElementsOf(termsOf(kept));
    }

    @Test
    void search_glossary_escapeClearsItAndShowsEveryRowAgain() throws Exception {
        showScreen("en", 1024, 700, ROSALIND, HALE);
        awaitFx(() -> table("names-style").getItems().size() == 2);
        type("names-style-search", "ros");

        onFx(() -> required("names-style-search")
                .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));

        assertThat(((TextField) required("names-style-search")).getText()).isEmpty();
        assertThat(listedTerms()).containsExactlyInAnyOrder("Rosalind", "Hale");
    }

    private RecordingFileChooser chooser() {
        return (RecordingFileChooser) injector.getInstance(FileChooserPort.class);
    }

    private void queueImportAnswers() {
        glossary.willAnswer(Result.ok(new GlossaryImportReport(0, List.of(), List.of())));
        glossary.willAnswer(Result.ok(List.of()));
    }

    private javafx.scene.control.MenuItem menuItem(final String card, final String part) {
        return ((MenuButton) required(card + "-more"))
                .getItems().stream()
                        .filter(item -> (card + "-more-" + part).equals(item.getId()))
                        .findFirst()
                        .orElseThrow();
    }

    /** Presses a card's Import: the button while the card is wide, the menu item while it is folded. */
    private void pressImport(final String card, final boolean folded) {
        onFx(() -> {
            if (folded) {
                menuItem(card, "import").fire();
            } else {
                button(card + "-import").fire();
            }
        });
    }

    private void pressExport(final String card, final boolean folded) {
        onFx(() -> {
            if (folded) {
                menuItem(card, "export").fire();
            } else {
                button(card + "-export").fire();
            }
        });
    }

    private boolean called(final String what) {
        return glossary.calls().stream().anyMatch(call -> call.startsWith(what + "(") && call.endsWith("csv)"));
    }

    // IF Import did not reach the glossary service, THEN the button would be decoration.
    @ParameterizedTest
    @CsvSource({"1300, 800, false", "960, 640, true"})
    void import_fileChosen_readsItThroughTheGlossaryService(
            final double width, final double height, final boolean folded) throws Exception {
        showScreen("en", width, height, ROSALIND);
        queueImportAnswers();
        chooser().answer(CHOSEN);

        pressImport("names-style", folded);

        awaitFx(() -> called("importCsv"));
        assertThat(chooser().asked()).containsExactly("open");
    }

    @ParameterizedTest
    @CsvSource({"1300, 800, false", "960, 640, true"})
    void export_fileChosen_writesItThroughTheGlossaryServiceStartingFromItsName(
            final double width, final double height, final boolean folded) throws Exception {
        showScreen("en", width, height, ROSALIND);
        glossary.willAnswer(Result.ok(Path.of("out.csv")));
        chooser().answer(Path.of("out.csv"));

        pressExport("names-style", folded);

        awaitFx(() -> called("exportCsv"));
        assertThat(chooser().asked()).containsExactly("save:glossary.csv");
    }

    // IF a cancelled dialog still called the service, THEN a stray click would overwrite or re-import a file.
    @Test
    void importAndExport_dialogCancelled_callsNoService() throws Exception {
        showScreen("en", 1300, 800, ROSALIND);
        chooser().answer(null);

        pressImport("names-style", false);
        pressExport("names-style", false);

        assertThat(chooser().asked()).containsExactly("open", "save:glossary.csv");
        assertThat(called("importCsv")).isFalse();
        assertThat(called("exportCsv")).isFalse();
    }

    // IF the dialogs had no owner, THEN on some platforms they would open behind the app window and look like a hang.
    @Test
    void importAndExport_dialogAsked_isOwnedByTheWindowOfTheCard() throws Exception {
        showScreen("en", 1300, 800, ROSALIND);
        chooser().answer(null);

        pressImport("names-style", false);
        pressExport("names-style", false);

        assertThat(chooser().owners()).hasSize(2).containsOnly(ThemeTestSupport.onFx(() -> scene.getWindow()));
    }

    // ---- every control explains itself ---------------------------------------------------------------------------

    // IF a control in the card had no hover text, THEN the person would have to guess what it does.
    @ParameterizedTest
    @CsvSource({"en, 960, 640", "en, 1300, 800", "uk, 960, 640", "uk, 1300, 800"})
    void cards_everyOperableControl_hasAHoverExplanation(final String tag, final double width, final double height)
            throws Exception {
        showScreen(tag, width, height, ROSALIND, HALE);
        awaitFx(() -> !table("names-style").getItems().isEmpty());

        assertThat(ThemeTestSupport.onFx(() -> TooltipProbe.untipped(required("names-style-card"))))
                .isEmpty();
    }

    @Test
    void menu_foldedToolbar_explainsItself() throws Exception {
        showScreen("en", 960, 640, ROSALIND);

        assertThat(TooltipProbe.tipText(required("names-style-more"))).isNotBlank();
        assertThat(TooltipProbe.tipText(required("names-style-search"))).isNotBlank();
    }
}
