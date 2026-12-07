package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/** Names & style explains itself: the steps under the title, and a hover explanation on every control it offers. */
class NamesStyleTipsTest extends TranslatingScreenTestBase {

    private void showWithOneTerm() throws Exception {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(BOOK);
        chooseTarget();
        // A model too: without one Start is off and its hover names the missing model instead (design D23).
        chooseModel();
        final GlossaryEntry entry =
                GlossaryEntry.of("e1", "p1", "Frankenstein", null, TermType.CHARACTER, Gender.UNKNOWN, false);
        glossary.willAnswer(Result.ok(List.of(entry)));
        glossary.willAnswer(Result.ok(List.of(entry)));
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));
    }

    private String expected(final String constant) {
        return injector.getInstance(Messages.class).get(MessageKey.valueOf(constant));
    }

    // IF a button carried another control's words, THEN hovering it would explain the wrong action.
    @ParameterizedTest
    @CsvSource({
        "names-style-auto,NAMES_STYLE_AUTO_TIP",
        "names-style-add,NAMES_STYLE_ADD_TIP",
        "names-style-scan,NAMES_STYLE_MODEL_SCAN_TIP",
        "names-style-review,NAMES_STYLE_REVIEW_TIP",
        "names-style-accept-all,NAMES_STYLE_ACCEPT_ALL_TIP",
        "names-style-stop,BAR_STOP_TIP",
        "names-style-search,NAMES_STYLE_SEARCH_TIP",
        "names-style-import,NAMES_STYLE_IMPORT_TIP",
        "names-style-export,NAMES_STYLE_EXPORT_TIP",
        "names-style-back,NAMES_STYLE_BACK_TIP",
        "names-style-start,NAMES_STYLE_START_TIP"
    })
    void screen_shown_eachActionExplainsItself(final String id, final String tip) throws Exception {
        showWithOneTerm();
        // Wide enough that Import and Export sit in the toolbar instead of the three-dot menu.
        showAtSceneSize(1300, 800);

        assertThat(TooltipProbe.tipText(required(id))).isEqualTo(expected(tip));
    }

    // IF a column header had no explanation, THEN Kind, Forms, State and Gender would stay jargon.
    @ParameterizedTest
    @CsvSource({
        "0,NAMES_STYLE_COLUMN_SOURCE_TIP",
        "1,NAMES_STYLE_COLUMN_TYPE_TIP",
        "2,NAMES_STYLE_COLUMN_FORMS_TIP",
        "3,NAMES_STYLE_COLUMN_TARGET_TIP",
        "4,NAMES_STYLE_COLUMN_STATE_TIP",
        "5,NAMES_STYLE_COLUMN_GENDER_TIP"
    })
    void table_columnHeader_explainsItsColumn(final int column, final String tip) throws Exception {
        showWithOneTerm();
        final TableView<?> table = (TableView<?>) required("names-style-table");

        assertThat(TooltipProbe.headerTipText(table.getColumns().get(column))).isEqualTo(expected(tip));
    }

    // IF the row's own controls were untipped, THEN the place where names are actually edited would stay silent.
    @Test
    void row_controls_eachExplainsItself() throws Exception {
        showWithOneTerm();
        // Wide enough that every column, the remove cross included, is in view.
        showAtSceneSize(1400, 800);
        final Node root = required("names-style-table");

        final List<Node> choices = List.copyOf(root.lookupAll(".glossary-choice"));
        assertThat(TooltipProbe.tipText(root.lookup(".glossary-remove"))).isEqualTo(expected("NAMES_STYLE_REMOVE_TIP"));
        assertThat(TooltipProbe.tipText(root.lookup(".text-field")))
                .isEqualTo(expected("NAMES_STYLE_COLUMN_TARGET_TIP"));
        assertThat(choices).hasSize(3).allMatch(Label.class::isInstance);
        // A value a narrow column cuts short is named whole before the column's explanation.
        assertThat(TooltipProbe.tipText(choices.get(0)))
                .startsWith(((Label) choices.get(0)).getText() + " — ")
                .endsWith(expected("NAMES_STYLE_COLUMN_TYPE_TIP"));
        assertThat(TooltipProbe.tipText(choices.get(1)))
                .startsWith(((Label) choices.get(1)).getText() + " — ")
                .endsWith(expected("NAMES_STYLE_COLUMN_STATE_TIP"));
        assertThat(TooltipProbe.tipText(choices.get(2)))
                .startsWith(((Label) choices.get(2)).getText() + " — ")
                .endsWith(expected("NAMES_STYLE_COLUMN_GENDER_TIP"));
        assertThat(root.lookup(".text-field")).isInstanceOf(TextField.class);
    }
}
