package ua.bookloom.ui.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.ShellTestBase;
import ua.bookloom.ui.control.SearchableCombo;

/** The Translate into which language? card: the list without the source, Start held until a free language is chosen. */
class TargetLanguageDialogTest extends ShellTestBase {

    private final List<String> answers = new ArrayList<>();

    private void ask(final List<String> used) {
        onFx(() -> injector.getInstance(TargetLanguageDialog.class)
                .ask("en", used, tag -> answers.add("chosen:" + tag), () -> answers.add("cancelled")));
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> languages() {
        return (ComboBox<String>) required("targetlanguage-into");
    }

    private void choose(final String tag) {
        onFx(() -> languages().getSelectionModel().select(tag));
    }

    private Button start() {
        return (Button) required("targetlanguage-start");
    }

    // IF the book's own language were offered, THEN the person could translate the book into the language it is in.
    @Test
    void ask_sourceEnglish_listHoldsNoEnglish() {
        ask(List.of());

        assertThat(languages().getItems()).doesNotContain("en").contains("uk", "pl");
    }

    // IF Start could be pressed with no language, THEN it would store nothing and start a run that is refused.
    @Test
    void ask_nothingChosen_startIsDisabled() {
        ask(List.of());

        assertThat(start().isDisable()).isTrue();
        assertThat(start().getText()).isEqualTo("Start translation");
        assertThat(answers).isEmpty();
    }

    // IF a language the book already has were accepted, THEN the store would refuse the pair after the dialog closed.
    @Test
    void ask_languageAlreadyUsed_startStaysDisabledAndTheHintSaysWhy() {
        ask(List.of("uk"));

        choose("uk");

        assertThat(start().isDisable()).isTrue();
        assertThat(isVisibleInScene("targetlanguage-hint")).isTrue();
        assertThat(((Label) required("targetlanguage-hint")).getText())
                .isEqualTo("This book already has a project with these languages — choose them on the Book Brief,"
                        + " where it gets its own name.");
    }

    // IF Start did not report the committed language, THEN the brief would keep no target and nothing would start.
    @Test
    void ask_polishChosenAndStartPressed_reportsPl() {
        ask(List.of("uk"));

        choose("pl");
        onFx(() -> start().fire());

        assertThat(answers).containsExactly("chosen:pl");
        assertThat(isVisibleInScene("targetlanguage-card")).isFalse();
    }

    // IF the card's Enter ran before the box's, THEN a newly highlighted German would start the run with Polish.
    @Test
    void ask_committedThenTypedGerDownAndEnter_choosesGermanAndKeepsTheDialog() {
        ask(List.of());
        choose("pl");

        clickOn(languages());
        onFx(() -> languages().getEditor().clear());
        write("German");
        type(KeyCode.DOWN);
        type(KeyCode.ENTER);

        assertThat(((SearchableCombo<String>) languages()).getCommitted()).isEqualTo("de");
        assertThat(answers).isEmpty();
        assertThat(isVisibleInScene("targetlanguage-card")).isTrue();
    }

    // With no row left the list is closed, so the Enter reaches the card first; IF the card took it, THEN the run
    // would start with Polish while the box shows the tag the person typed.
    @Test
    void ask_committedThenTypedGermanTagAndEnter_choosesGermanAndKeepsTheDialog() {
        ask(List.of());
        choose("pl");

        clickOn(languages());
        onFx(() -> languages().getEditor().clear());
        write("de-LI");
        final SearchableCombo<String> box = (SearchableCombo<String>) languages();
        final boolean listOpen = box.isShowing();
        type(KeyCode.ENTER);

        assertThat(listOpen).isFalse();
        assertThat(box.getCommitted()).isEqualTo("de");
        assertThat(answers).isEmpty();
        assertThat(isVisibleInScene("targetlanguage-card")).isTrue();
        type(KeyCode.ENTER);
        assertThat(answers).containsExactly("chosen:de");
    }

    // IF Escape did not report the cancel, THEN the caller could not tell that nothing is to start.
    @Test
    void ask_escape_reportsCancelled() {
        ask(List.of());

        clickOn(languages());
        type(KeyCode.ESCAPE);

        assertThat(answers).containsExactly("cancelled");
    }
}
