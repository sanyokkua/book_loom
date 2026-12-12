package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NameKnowledge;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;

/**
 * The glossary's rows stay cheap to scroll: kind, state and gender are text until used, and a row's tooltips wait for
 * the pointer.
 */
class GlossaryCellsTest extends TranslatingScreenTestBase {

    private static final GlossaryEntry VICTOR =
            GlossaryEntry.of("e1", "p1", "Victor", null, TermType.CHARACTER, Gender.UNKNOWN, false);

    private void showGlossary() throws Exception {
        showGlossary(VICTOR);
    }

    private void showGlossary(final GlossaryEntry... entries) throws Exception {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(BOOK);
        chooseTarget();
        glossary.willAnswer(Result.ok(List.of(entries)));
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));
    }

    private Label genderLabel() {
        return required("names-style-table").lookupAll(".glossary-choice").stream()
                .map(node -> (Label) node)
                .filter(label -> label.getText().contains("male"))
                .findFirst()
                .orElseThrow();
    }

    private Label typeLabel() {
        return (Label) required("names-style-table").lookup(".glossary-choice");
    }

    private static TableCell<?, ?> cellOf(final Label shown) {
        return (TableCell<?, ?>) shown.getParent();
    }

    private static MouseEvent mouse(final javafx.event.EventType<MouseEvent> type) {
        return new MouseEvent(
                type,
                5,
                5,
                5,
                5,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                true,
                false,
                false,
                null);
    }

    // IF every row held two combo boxes, THEN each scrolled frame would repaint two heavy controls per row; a row only
    // read shows its type and gender as text.
    @Test
    void row_notUsed_showsTypeAsTextWithNoComboBox() throws Exception {
        showGlossary();

        assertThat(ThemeTestSupport.onFx(() -> typeLabel().getText())).isEqualTo("character · person");
        assertThat(required("names-style-table").lookupAll(".combo-box")).isEmpty();
    }

    // IF a click on the text did nothing, THEN a type could no longer be changed; the combo box takes its place and the
    // choice is stored at once.
    @Test
    void typeText_clickedAndAChoiceMade_storesTheNewType() throws Exception {
        showGlossary();
        final Label shown = typeLabel();
        final TableCell<?, ?> cell = cellOf(shown);
        glossary.willAnswer(
                Result.ok(GlossaryEntry.of("e1", "p1", "Victor", null, TermType.PLACE, Gender.UNKNOWN, false)));

        onFx(() -> Event.fireEvent(shown, mouse(MouseEvent.MOUSE_CLICKED)));
        @SuppressWarnings("unchecked")
        final ComboBox<TermType> combo = (ComboBox<TermType>) ThemeTestSupport.onFx(cell::getGraphic);
        onFx(() -> {
            combo.hide();
            combo.getSelectionModel().select(TermType.PLACE);
        });
        awaitFx(() -> !glossary.updated().isEmpty());

        assertThat(glossary.updated()).extracting(GlossaryEntry::type).containsExactly(TermType.PLACE);
    }

    // IF Tab skipped the text, THEN a keyboard user could not change a type; reaching it by focus opens the combo box
    // focused, without dropping its list.
    @Test
    void typeText_focused_isReplacedByAFocusedClosedComboBox() throws Exception {
        showGlossary();
        final Label shown = typeLabel();
        final TableCell<?, ?> cell = cellOf(shown);

        onFx(shown::requestFocus);
        final Node graphic = ThemeTestSupport.onFx(cell::getGraphic);

        assertThat(shown.isFocusTraversable()).isTrue();
        assertThat(graphic).isInstanceOf(ComboBox.class);
        assertThat(ThemeTestSupport.onFx(graphic::isFocused)).isTrue();
        assertThat(ThemeTestSupport.onFx(((ComboBox<?>) graphic)::isShowing)).isFalse();
    }

    // IF each row built its tooltips up front, THEN every row the table makes would pay for popups never shown; the
    // tooltip arrives with the pointer.
    @Test
    void targetField_firstHovered_getsItsTooltipThen() throws Exception {
        showGlossary();
        final TextField target = (TextField) required("names-style-table").lookup(".glossary-table .text-field");
        assertThat(target.getTooltip()).isNull();

        onFx(() -> Event.fireEvent(target, mouse(MouseEvent.MOUSE_ENTERED)));

        assertThat(target.getTooltip()).isNotNull();
        assertThat(target.getTooltip().getText()).isEqualTo(target.getAccessibleHelp());
    }

    // IF a book-proved gender kept the old rule wording, THEN the cell and its explanation would name an origin no
    // rule writes any more.
    @Test
    void genderCell_bookGender_readsMaleBook_andNeverRule() throws Exception {
        showGlossary(GlossaryBookMapScreenTest.withKnowledge(
                GlossaryEntry.of("e1", "p1", "Victor", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                        .withGenderFrom(Gender.MALE, Origin.BOOK),
                new NameKnowledge(Gender.FEMALE, TermType.CHARACTER, null, 0.9)));

        final Label shown = ThemeTestSupport.onFx(this::genderLabel);

        assertThat(shown.getText()).isEqualTo("male · book");
        assertThat(shown.getAccessibleHelp()).contains("person (you set it)").doesNotContain("rule");
    }

    // IF a carried-over RULE gender or a model guess read as anything but a guess, THEN the person would take it for a
    // fact; the model's disagreement is no longer shown.
    @ParameterizedTest
    @CsvSource({"LIKELY,FEMALE,female · likely", "RULE,MALE,male · likely"})
    void genderCell_likelyGender_readsLikely(final Origin origin, final Gender held, final String expected)
            throws Exception {
        final GlossaryEntry entry = GlossaryEntry.of(
                        "e1", "p1", "Victor", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                .withGenderFrom(held, origin);
        showGlossary(GlossaryBookMapScreenTest.withKnowledge(
                entry, new NameKnowledge(Gender.FEMALE, TermType.CHARACTER, null, 0.9)));

        assertThat(ThemeTestSupport.onFx(() -> genderLabel().getText())).isEqualTo(expected);
    }
}
