package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The searchable choice box narrows by name ignoring case and accents and settles typed text per its mode. */
class SearchableComboTest extends SearchableComboTestBase {

    private static String names(final SearchableCombo<String> combo) {
        return combo.getItems().stream().collect(Collectors.joining("|"));
    }

    @ParameterizedTest
    @CsvSource({
        "ukr,Ukrainian",
        "fren,French",
        "BOKMAL,Norwegian Bokmål",
        "chin,Chinese (Simplified)|Chinese (Traditional)"
    })
    void typing_text_narrowsToEntriesContainingItIgnoringCaseAndAccents(final String typed, final String expected) {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));

        typeInto(combo, typed);

        assertThat(names(combo)).contains(expected.split("\\|"));
        assertThat(combo.getItems()).hasSizeLessThan(LANGUAGES.size());
    }

    @Test
    void typing_ukr_leavesExactlyUkrainian() {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));

        typeInto(combo, "ukr");

        assertThat(combo.getItems()).containsExactly("Ukrainian");
    }

    // IF the list were searched by the shown name only, THEN a Ukrainian list could not be searched in English.
    @Test
    void typing_textOfTheSearchTextOnly_narrowsToThatEntry() {
        final SearchableCombo<String> combo = show(SearchableCombo.parsed(
                List.of("Англійська", "Українська"),
                s -> s,
                s -> "Українська".equals(s) ? s + " Ukrainian uk" : s + " English en",
                text -> Optional.empty()));

        typeInto(combo, "Ukr");

        assertThat(combo.getItems()).containsExactly("Українська");
    }

    @Test
    void strict_unknownText_keepsPreviousValueAndReportsInvalidText() {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));
        interact(() -> combo.select("Ukrainian"));

        typeInto(combo, "xyz");
        moveFocusAway();

        assertThat(combo.getCommitted()).isEqualTo("Ukrainian");
        assertThat(combo.getInvalidText()).isEqualTo("xyz");
        assertThat(combo.getEditor().getText()).isEqualTo("Ukrainian");
    }

    @Test
    void freeText_typedText_isCommittedAsTyped() {
        final SearchableCombo<String> combo = show(SearchableCombo.freeText(LANGUAGES, s -> s, s -> s));

        typeInto(combo, "solarpunk novella");
        moveFocusAway();

        assertThat(combo.getCommitted()).isEqualTo("solarpunk novella");
    }

    // IF a list arriving after the box was shown replaced what was settled in it, THEN a name typed before the server
    // answered would be lost; and IF the new rows were not offered, THEN the answer would never reach the list.
    @Test
    void setChoices_listArrivesLater_keepsTheCommittedTextAndOffersTheNewRows() {
        final SearchableCombo<String> combo = show(SearchableCombo.freeText(List.of(), s -> s, s -> s));
        typeInto(combo, "mistral-small:24b");
        moveFocusAway();

        interact(() -> combo.setChoices(List.of("gemma4:e4b", "qwen3:8b")));

        assertThat(combo.getEditor().getText()).isEqualTo("mistral-small:24b");
        assertThat(combo.getCommitted()).isEqualTo("mistral-small:24b");
        assertThat(combo.getItems()).containsExactly("gemma4:e4b", "qwen3:8b");
    }

    // IF the same list arriving again (a provider re-listed after a Test) closed the open list, THEN the list a person
    // just opened would shut under the pointer with nothing changed in it.
    @Test
    void setChoices_sameChoicesWhileOpen_keepsTheListOpen() {
        final SearchableCombo<String> combo =
                show(SearchableCombo.freeText(List.of("gemma4:e4b", "qwen3:8b"), s -> s, s -> s));
        interact(combo::show);

        interact(() -> combo.setChoices(List.of("gemma4:e4b", "qwen3:8b")));

        assertThat(combo.isShowing()).isTrue();
        assertThat(combo.getItems()).containsExactly("gemma4:e4b", "qwen3:8b");
    }

    private SearchableCombo<String> parsedCombo() {
        return show(SearchableCombo.parsed(
                List.of("English", "Polish", "Ukrainian"),
                s -> "la".equals(s) ? "Latin" : s,
                s -> "la".equals(s) ? "Latin" : s,
                text -> "Latin".equals(text) || "la".equals(text) ? Optional.of("la") : Optional.empty()));
    }

    @Test
    void parsed_valueTheListDoesNotHold_isCommitted() {
        final SearchableCombo<String> combo = parsedCombo();

        typeInto(combo, "Latin");
        moveFocusAway();

        assertThat(combo.getCommitted()).isEqualTo("la");
    }

    @Test
    void parsed_unrecognisedText_keepsPreviousAndLaterChoiceClearsInvalidText() {
        final SearchableCombo<String> combo = parsedCombo();
        interact(() -> combo.select("Polish"));

        typeInto(combo, "Elvish");
        moveFocusAway();
        assertThat(combo.getCommitted()).isEqualTo("Polish");
        assertThat(combo.getInvalidText()).isEqualTo("Elvish");

        interact(() -> combo.getSelectionModel().select("Ukrainian"));

        assertThat(combo.getCommitted()).isEqualTo("Ukrainian");
        assertThat(combo.getInvalidText()).isNull();
    }

    @Test
    void choosingFromNarrowedList_commitsItAndEmptiesFilter() {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));
        typeInto(combo, "ukr");

        interact(() -> combo.getSelectionModel().select("Ukrainian"));

        assertThat(combo.getCommitted()).isEqualTo("Ukrainian");
        assertThat(combo.getItems()).hasSize(LANGUAGES.size());
    }

    // IF focus left the caret inside the shown name, THEN typed letters would land in it ("Find out fromen the text").
    @Test
    void typing_boxShowingAValueClickedInto_replacesTheShownText() {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("auto"));

        clickOn(combo.getEditor());
        write("en");

        assertThat(combo.getEditor().getText()).isEqualTo("en");
    }

    // IF Tab left the caret at the start, THEN typed letters would go before the shown name ("enFind out from the
    // text").
    @Test
    void typing_boxShowingAValueTabbedInto_replacesTheShownText() {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("auto"));
        clickOn(elsewhere());

        type(KeyCode.TAB);
        write("en");

        assertThat(combo.getEditor().getText()).isEqualTo("en");
    }

    // IF the open list took a space as "choose this row", THEN a name with a space in it could not be typed.
    @Test
    void typing_spaceWhileTheListIsOpen_goesIntoTheText() {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));

        clickOn(combo.getEditor());
        write("chinese");
        type(KeyCode.SPACE);
        write("(s");

        assertThat(combo.getEditor().getText()).isEqualTo("chinese (s");
        assertThat(combo.getItems()).containsExactly("Chinese (Simplified)");
        assertThat(combo.getCommitted()).isNull();
    }
}
