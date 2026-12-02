package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.ThemeTestSupport;

/** The columns and cells of the glossary table (15i.U5): what each shows, where the remove cross sits, what is gone. */
class TermTableCardColumnsTest extends TermTableCardTestBase {

    // ---- columns ---------------------------------------------------------------------------------------------

    // IF the glossary kept its Check column or hid the remove cross inside the Term cell, THEN the table would not
    // end in the one unnamed remove column.
    @ParameterizedTest
    @CsvSource({"en, Term, Kind, Forms, Translation, State, Gender", "uk, Термін, Вид, Форми, Переклад, Стан, Рід"})
    void glossaryColumns_shown_areTermKindFormsTranslationStateGenderThenAnUnnamedRemoveColumn(
            final String tag,
            final String term,
            final String type,
            final String forms,
            final String target,
            final String state,
            final String gender)
            throws Exception {
        showScreen(tag, 1024, 700, ROSALIND);

        assertThat(headers("names-style")).containsExactly(term, type, forms, target, state, gender, "");
    }

    // IF a column were squeezed below its header, THEN "Закріплено" would read "Закріпл..." at the smallest window.
    @ParameterizedTest
    @CsvSource({"en, 960", "uk, 960", "uk, 1040"})
    void glossaryHeaders_smallWindow_areWhole(final String tag, final double width) throws Exception {
        showScreen(tag, width, 640, ROSALIND);

        assertThat(ThemeTestSupport.onFx(() -> table("names-style").getColumns().stream()
                        .map(column -> (Label) column.getGraphic())
                        .filter(header -> header.getWidth() + 0.5 < header.prefWidth(-1))
                        .map(Label::getText)
                        .toList()))
                .as("headers drawn narrower than their words")
                .isEmpty();
    }

    // IF a row's remove cross sat anywhere but the last cell, THEN the table would not end the way the others do.
    @Test
    void removeCross_eachRow_sitsInTheLastColumnOnly() throws Exception {
        // Wide enough that the glossary's seven columns all fit, so its last cell is laid out.
        showScreen("en", 1400, 700, ROSALIND);
        awaitFx(() -> !firstRowCells("names-style").isEmpty());

        final List<TableCell<?, ?>> cells = firstRowCells("names-style");

        assertThat(ThemeTestSupport.onFx(() -> cells.stream()
                        .map(cell -> cell.lookup(".glossary-remove") != null)
                        .toList()))
                .last()
                .isEqualTo(true);
        assertThat(ThemeTestSupport.onFx(() -> cells.subList(0, cells.size() - 1).stream()
                        .filter(cell -> cell.lookup(".glossary-remove") != null)
                        .count()))
                .isZero();
    }

    // IF the Check chips stayed, THEN a junk-looking or targetless row would be flagged twice: by chip and by
    // placeholder. (The "No target" placeholder itself is the prompt text of the empty Target field, which is a text
    // node of its own, so it is not looked for here; a chip is what is absent.)
    @Test
    void table_junkLookingAndTargetlessRows_showNoCheckChips() throws Exception {
        showScreen("en", 1024, 700, SHOUTED, HALE);
        awaitFx(() -> !firstRowCells("names-style").isEmpty());

        assertThat(ThemeTestSupport.onFx(
                        () -> table("names-style").lookupAll(".glossary-flag").size()))
                .isZero();
        assertThat(textsUnder(required("names-style-table"))).doesNotContain("Likely junk", "Check");
    }

    // ---- the cells ---------------------------------------------------------------------------------------------

    // IF a row without a target showed an empty box, THEN it would look like a field that failed to load.
    @ParameterizedTest
    @CsvSource({"en, No target", "uk, Без перекладу"})
    void targetCell_rowWithoutTarget_askForTargetWithThePlaceholder(final String tag, final String placeholder)
            throws Exception {
        showScreen(tag, 1024, 700, HALE, ROSALIND);

        final TextField empty =
                (TextField) ThemeTestSupport.onFx(() -> glossaryCell("Hale", 3).lookup(".text-field"));
        final TextField filled = (TextField)
                ThemeTestSupport.onFx(() -> glossaryCell("Rosalind", 3).lookup(".text-field"));

        assertThat(ThemeTestSupport.<String>onFx(empty::getPromptText)).isEqualTo(placeholder);
        assertThat(ThemeTestSupport.<String>onFx(filled::getText)).isEqualTo("Розалінда");
    }

    // IF a place or a term showed "unknown" as its gender, THEN the person would try to settle something that has none.
    @Test
    void genderCell_nonCharacters_showADashAndCharactersTheirGender() throws Exception {
        showScreen("en", 1024, 700, ROSALIND, HALE, BROOK, WAND);

        assertThat(shownText(glossaryCell("Brook", 5))).isEqualTo("—");
        assertThat(shownText(glossaryCell("Wand", 5))).isEqualTo("—");
        assertThat(shownText(glossaryCell("Rosalind", 5))).isEqualTo("female · person");
        // Nobody read the book for Hale, so it does not claim the book holds no evidence.
        assertThat(shownText(glossaryCell("Hale", 5))).isEqualTo("not specified");
    }

    // IF a guess were drawn like a decision, THEN the person would not know what still wants a look; only the
    // SUGGESTED origin carries the mark.
    @Test
    void genderCell_suggestedCharacter_isMarkedAndAConfirmedOneIsNot() throws Exception {
        showScreen("en", 1024, 700, JOHN, ROSALIND);

        assertThat(shownText(glossaryCell("John", 5))).isEqualTo("male · likely");
        assertThat(shownText(glossaryCell("Rosalind", 5))).isEqualTo("female · person");
    }

    // IF the Kind cell ended "character · person" in an ellipsis, THEN the origin would be lost at the window sizes the
    // person uses most; the origin goes to a second line instead.
    @ParameterizedTest
    @CsvSource({"en, 960", "en, 1280", "uk, 960", "uk, 1280"})
    void kindCell_smallWindow_showsTheKindAndItsOriginWhole(final String tag, final double width) throws Exception {
        showScreen(tag, width, 700, ROSALIND, BROOK, WAND, ACME);

        assertThat(ThemeTestSupport.onFx(() -> List.of("Rosalind", "Brook", "Wand", "Acme").stream()
                        .map(term -> glossaryCell(term, 1))
                        .flatMap(cell -> cell.lookupAll(".text").stream())
                        .filter(javafx.scene.text.Text.class::isInstance)
                        .map(node -> ((javafx.scene.text.Text) node).getText())
                        .filter(drawn -> drawn.endsWith("…") || drawn.endsWith("..."))
                        .toList()))
                .as("kind cells drawn with an ellipsis")
                .isEmpty();
    }

    private static final GlossaryEntry ACME = GlossaryEntry.of(
                    "e7", "p1", "Acme", null, TermType.ORGANISATION, Gender.UNKNOWN, false)
            .withType(TermType.ORGANISATION, Origin.LIKELY);
}
