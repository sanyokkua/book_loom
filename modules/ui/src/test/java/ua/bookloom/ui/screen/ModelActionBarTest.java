package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * The names card offers a Scan, Review, Translate and Stop bar: the captions in that order, each button reaching the
 * glossary service, and one model action at a time.
 */
class ModelActionBarTest extends TranslatingScreenTestBase {

    private static final GlossaryEntry HALE =
            GlossaryEntry.of("e1", "p1", "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false);

    @AfterEach
    void releaseTheModel() {
        glossary.releaseModelCalls();
    }

    private void showScreen() throws Exception {
        readyToStart();
        glossary.willAnswer(Result.ok(List.of(HALE)));
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));
        awaitFx(() -> optional("names-style-toolbar") != null);
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
    }

    private List<String> modelButtonsIn(final String toolbarId) {
        return ua.bookloom.ui.ThemeTestSupport.onFx(() -> ((Pane) required(toolbarId))
                .getChildren().stream()
                        .filter(Node::isManaged)
                        .map(Node::getId)
                        .filter(id -> id.matches(".*-(scan|review|translate|stop)"))
                        .toList());
    }

    // IF the bar changed its order or offered Stop while idle, THEN the person would have to relearn it.
    @Test
    void bar_idle_offersScanReviewTranslateInThatOrderAndNoStop() throws Exception {
        showScreen();

        assertThat(modelButtonsIn("names-style-toolbar"))
                .containsExactly("names-style-scan", "names-style-review", "names-style-translate");
        assertThat(button("names-style-scan").getText()).isEqualTo("Scan");
        assertThat(button("names-style-review").getText()).isEqualTo("Review");
        assertThat(button("names-style-translate").getText()).isEqualTo("Translate");
    }

    // IF a button carried another control's words, THEN hovering it would explain the wrong action.
    @ParameterizedTest
    @CsvSource({
        "names-style-scan,NAMES_STYLE_MODEL_SCAN_TIP",
        "names-style-review,NAMES_STYLE_REVIEW_TIP",
        "names-style-translate,NAMES_STYLE_TRANSLATE_TIP"
    })
    void bar_eachButton_explainsItself(final String id, final String tip) throws Exception {
        showScreen();

        assertThat(TooltipProbe.tipText(required(id)))
                .isEqualTo(injector.getInstance(Messages.class).get(MessageKey.valueOf(tip)));
    }

    // IF Translate on the names card did not reach the glossary's translate-only action, THEN it would be a second
    // Review.
    @Test
    void namesTranslate_pressed_asksTheGlossaryToTranslateAndOpensItsResults() throws Exception {
        showScreen();
        final GlossaryEntry translated =
                GlossaryEntry.of("e1", "p1", "Hale", "Гейл", TermType.CHARACTER, Gender.UNKNOWN, false);
        glossary.willAnswer(Result.ok(
                new EntryChanges<>(List.of(), List.of(), List.of(new EntryChanges.Change<>(HALE, translated, null)))));

        onFx(() -> button("names-style-translate").fire());

        awaitFx(() -> scene.getRoot().lookup("#results-card") != null);
        assertThat(glossary.calls()).contains("translate(p1)");
        assertThat(textsUnder(required("results-card"))).contains("Translating names — results", "Гейл", "· character");
    }

    // IF a model action left the other buttons live, THEN two requests would queue in the gate.
    @Test
    void namesReview_running_disablesTheBarAndShowsStop() throws Exception {
        showScreen();
        glossary.holdModelCalls();

        onFx(() -> button("names-style-review").fire());
        awaitFx(() -> isShown("names-style-stop"));

        assertThat(List.of("scan", "review", "translate"))
                .allSatisfy(what ->
                        assertThat(button("names-style-" + what).isDisabled()).isTrue());
    }

    // IF the title bar called a translation a "model scan", THEN the person could not tell what is being changed.
    @Test
    void chip_namesTranslate_isNamedTranslatingNames() throws Exception {
        showScreen();
        glossary.holdModelCalls();

        onFx(() -> button("names-style-translate").fire());
        awaitFx(() -> isShown("shell-activity"));

        assertThat(labelText("shell-activity-text")).startsWith("Translating names");
    }
}
