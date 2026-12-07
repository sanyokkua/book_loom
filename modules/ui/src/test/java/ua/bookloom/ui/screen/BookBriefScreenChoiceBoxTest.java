package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;

/** The Book Brief's language and genre boxes as the person uses them: by keyboard, typing over the shown name. */
class BookBriefScreenChoiceBoxTest extends BookBriefScreenTestBase {

    // IF Tab into a box kept the caret inside the shown name, THEN typing "pol" would leave "Ukrainianpol".
    @Test
    void targetBox_tabbedIntoAndTypedPol_showsPolishOnly() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> box("brief-target").select("uk"));

        clickOn(box("brief-source").getEditor());
        type(KeyCode.TAB);
        awaitFx(() -> box("brief-target").getEditor().isFocused());
        write("pol");

        assertThat(box("brief-target").getEditor().getText()).isEqualTo("pol");
        assertThat(box("brief-target").getItems()).containsExactly("pl");
        assertThat(box("brief-target").getCommitted()).isEqualTo("uk");
        assertThat(brief().targetLanguage()).isEqualTo("uk");
    }

    @Test
    void genreBox_typedTextThenEnter_keepsTheText() throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> scrollIntoView(box("brief-tone-genre")));
        clickOn(box("brief-tone-genre").getEditor());
        write("solarpunk novella");
        type(KeyCode.ENTER);

        assertThat(box("brief-tone-genre").getCommitted()).isEqualTo("solarpunk novella");
        assertThat(box("brief-tone-genre").getEditor().getText()).isEqualTo("solarpunk novella");
        assertThat(brief().genre()).isEqualTo("solarpunk novella");
    }

    // The genre box sits below the fold of a small window; a click needs it in view.
    private static void scrollIntoView(final Node node) {
        for (Node up = node.getParent(); up != null; up = up.getParent()) {
            if (up.getParent() instanceof ScrollPane pane) {
                pane.setVvalue(pane.getVmax());
                return;
            }
        }
    }
}
