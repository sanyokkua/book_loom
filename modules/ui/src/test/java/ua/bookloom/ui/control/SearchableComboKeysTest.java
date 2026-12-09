package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Down and Up move a highlight without choosing, Enter chooses by research rule 8, Escape cancels the edit. */
class SearchableComboKeysTest extends SearchableComboTestBase {

    private void typeIn(final SearchableCombo<String> combo, final String text) {
        clickOn(combo.getEditor());
        write(text);
    }

    // IF Enter picked the list's stale selection, THEN "eng" with "Find out from the text" committed would choose
    // nothing.
    @Test
    void enter_singleMatch_choosesIt() {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("auto"));
        typeIn(combo, "eng");

        type(KeyCode.ENTER);

        assertThat(combo.getCommitted()).isEqualTo("en");
        assertThat(combo.getEditor().getText()).isEqualTo("English");
        assertThat(combo.isShowing()).isFalse();
    }

    // IF Enter took the first of several rows, THEN "e" would commit an entry the person never pointed at.
    @Test
    void enter_severalMatchesNoneHighlighted_choosesNothing() {
        final SearchableCombo<String> combo = strictBox();
        typeIn(combo, "e");

        type(KeyCode.ENTER);

        assertThat(combo.getCommitted()).isNull();
        assertThat(combo.getEditor().getText()).isEqualTo("e");
    }

    // IF Enter rewrote the editor from the committed value, THEN an unmatched text would vanish without a word.
    @Test
    void enter_noMatch_keepsTheTypedText() {
        final SearchableCombo<String> combo = strictBox();
        typeIn(combo, "zz");

        type(KeyCode.ENTER);

        assertThat(combo.getEditor().getText()).isEqualTo("zz");
        assertThat(combo.getCommitted()).isNull();
    }

    // IF Down chose the next row, THEN the list could not be browsed from the keyboard.
    @Test
    void down_severalMatches_highlightsWithoutChoosing() {
        final SearchableCombo<String> combo = strictBox();
        typeIn(combo, "e");

        type(KeyCode.DOWN, KeyCode.DOWN);

        assertThat(combo.getCommitted()).isNull();
        assertThat(combo.isShowing()).isTrue();
        assertThat(combo.getEditor().getText()).isEqualTo("e");
        assertThat(popupList(combo).getFocusModel().getFocusedItem()).isEqualTo("be");
    }

    // IF Enter ignored the highlight, THEN a row reached with the arrows could not be chosen.
    @Test
    void downThenEnter_highlightedRow_choosesIt() {
        final SearchableCombo<String> combo = strictBox();
        typeIn(combo, "e");

        type(KeyCode.DOWN, KeyCode.DOWN, KeyCode.ENTER);

        assertThat(combo.getCommitted()).isEqualTo("be");
        assertThat(combo.getEditor().getText()).isEqualTo("Belarusian");
    }

    // IF Down on a closed box did nothing, THEN the list could not be opened without the mouse.
    @Test
    void down_closedBox_opensTheWholeList() {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("uk"));
        clickOn(combo.getEditor());

        type(KeyCode.DOWN);

        assertThat(combo.isShowing()).isTrue();
        assertThat(combo.getItems()).hasSize(TAGS.size());
        assertThat(popupList(combo).getSelectionModel().getSelectedItem()).isEqualTo("uk");
        assertThat(combo.getCommitted()).isEqualTo("uk");
    }

    // IF Escape only closed the list, THEN the next focus loss would commit the abandoned "eng" as English.
    @Test
    void escape_typedText_restoresTheCommittedName() {
        final SearchableCombo<String> combo = languageBox();
        interact(() -> combo.select("uk"));
        typeIn(combo, "eng");

        type(KeyCode.ESCAPE);
        moveFocusAway();

        assertThat(combo.getEditor().getText()).isEqualTo("Ukrainian");
        assertThat(combo.getCommitted()).isEqualTo("uk");
        assertThat(combo.getInvalidText()).isNull();
        assertThat(combo.getItems()).hasSize(TAGS.size());
    }

    // IF Enter took a listed row before asking the parser, THEN the tag "en" would choose French, the first row with
    // "en".
    @Test
    void parsed_exactTagAmongSeveralMatches_enterChoosesTheParsedValue() {
        final SearchableCombo<String> combo = show(SearchableCombo.parsed(
                List.of("fr", "en"),
                SearchableComboTestBase::nameOf,
                SearchableComboTestBase::nameOf,
                SearchableComboTestBase::parse));
        typeIn(combo, "en");

        type(KeyCode.ENTER);

        assertThat(combo.getCommitted()).isEqualTo("en");
    }

    // IF Enter in a free-text box waited for a single match, THEN a genre outside the list could not be entered by key.
    @Test
    void freeText_enter_commitsTheTypedText() {
        final SearchableCombo<String> combo =
                show(SearchableCombo.freeText(List.of("novel", "novella"), s -> s, s -> s));
        typeIn(combo, "solarpunk");

        type(KeyCode.ENTER);

        assertThat(combo.getCommitted()).isEqualTo("solarpunk");
        assertThat(combo.getEditor().getText()).isEqualTo("solarpunk");
    }

    // IF Home, End or a page key went to the list's own keys, THEN they would select a row and so commit it unasked.
    @ParameterizedTest
    @CsvSource({"DOWN DOWN,HOME,Belarusian", "DOWN,END,Vietnamese", "END,PAGE_UP,Polish", "DOWN,PAGE_DOWN,Estonian"})
    void navigationKeys_openList_moveTheHighlightWithoutChoosing(
            final String before, final KeyCode key, final String highlighted) {
        final SearchableCombo<String> combo = show(SearchableCombo.strict(LANGUAGES, s -> s));
        clickOn(combo.getEditor());
        type(KeyCode.DOWN);

        type(Arrays.stream(before.split(" ")).map(KeyCode::valueOf).toArray(KeyCode[]::new));
        type(key);

        assertThat(combo.isShowing()).isTrue();
        assertThat(popupList(combo).getFocusModel().getFocusedItem()).isEqualTo(highlighted);
        assertThat(combo.getCommitted()).isNull();
        assertThat(combo.getEditor().getText()).isEmpty();
    }
}
