package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.llm.LanguageAdvice;
import ua.bookloom.api.llm.ModelReport;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.QuantTier;
import ua.bookloom.ui.AdviceReports;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * The facts under the provider form's model picker (design D27): what BookLoom says about the model the picker holds
 * for a saved provider, in one text style, read when a model is chosen or committed and never while it is typed.
 */
class SettingsProviderModelFactsTest extends SettingsModelsScreenTestBase {

    private static final String BLOCK = "settings-model-facts";

    private static ModelReport understood(final String label) {
        return AdviceReports.report(
                ModelReport.Match.EXACT,
                null,
                AdviceReports.identity("gemma", 4.0, "Q4_K_M"),
                AdviceReports.notes(label, "Gemma 4"),
                QuantTier.ACCEPTABLE,
                List.of());
    }

    /** Opens Settings, makes the saved provider's model the current one and opens the fold under it. */
    private void factsFor(final String provider, final String model) throws TimeoutException {
        openSettingsSettled();
        onFx(() -> viewModel().adopt(new ModelSelection(provider, model)));
        openFold();
    }

    private void awaitText(final String id, final String start) throws TimeoutException {
        awaitFx(() -> {
            final Node node = scene.getRoot().lookup("#" + id);
            return node instanceof Label label
                    && label.isVisible()
                    && label.getText().startsWith(start);
        });
    }

    // IF the facts stayed on the Models tab, THEN the person would choose a model without seeing who it is.
    @Test
    void facts_savedProviderWithModel_showsTheUnderstoodLineUnderThePicker() throws TimeoutException {
        capabilities.advise("ollama", GEMMA, understood("Gemma 4 E4B"), LanguageAdvice.NEUTRAL);

        factsFor("ollama", GEMMA);

        awaitText("models-identity-line", "Understood: Gemma 4 E4B");
        assertThat(insideTheFoldUnderThePicker("models-identity-line")).isTrue();
    }

    @Test
    void facts_anotherModelPicked_describeThatModel() throws TimeoutException {
        capabilities.advise("ollama", GEMMA, understood("Gemma 4 E4B"), LanguageAdvice.NEUTRAL);
        capabilities.advise("ollama", GPT_OSS, understood("GPT-OSS 20B"), LanguageAdvice.NEUTRAL);
        factsFor("ollama", GEMMA);
        awaitText("models-identity-line", "Understood: Gemma 4 E4B");

        onFx(() -> modelCombo().getSelectionModel().select(GPT_OSS));

        awaitText("models-identity-line", "Understood: GPT-OSS 20B");
        assertThat(insideTheFoldUnderThePicker("models-identity-line")).isTrue();
    }

    // IF the facts followed the new model before its provider, THEN the provider left behind would be asked about it.
    @Test
    void facts_otherProvidersModelAdopted_asksOnlyThatProvider() throws TimeoutException {
        capabilities.advise("ollama", GEMMA, understood("Gemma 4 E4B"), LanguageAdvice.NEUTRAL);
        capabilities.advise("lmstudio", "lapa", understood("Lapa"), LanguageAdvice.NEUTRAL);
        factsFor("ollama", GEMMA);
        awaitText("models-identity-line", "Understood: Gemma 4 E4B");

        onFx(() -> viewModel().adopt(new ModelSelection("lmstudio", "lapa")));

        awaitText("models-identity-line", "Understood: Lapa");
        assertThat(capabilities.asked()).doesNotContain("ollama/lapa", "lmstudio/" + GEMMA);
    }

    // IF the facts followed the model while its provider was still the old one, THEN a change of event order would
    // send the question to the server left behind; the pair is never even looked up.
    @Test
    void facts_otherProvidersModelAdopted_neverPairsTheModelWithTheOldProvider() throws TimeoutException {
        capabilities.advise("lmstudio", "lapa", understood("Lapa"), LanguageAdvice.NEUTRAL);
        factsFor("ollama", GEMMA);

        onFx(() -> viewModel().adopt(new ModelSelection("lmstudio", "lapa")));

        awaitText("models-identity-line", "Understood: Lapa");
        assertThat(modelSettings.finds()).doesNotContain("ollama/lapa");
    }

    // IF a provider being added were described, THEN its server would be asked before the person saved it.
    @Test
    void facts_newProviderNothingTyped_showsNothingAndAsksNothing() throws TimeoutException {
        openSettingsSettled();
        WaitForAsyncUtils.waitForFxEvents();
        final List<String> before = capabilities.asked();

        onFx(() -> viewModel().startAdding());
        openFold();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> block().getChildren().stream()
                        .flatMap(SettingsProviderModelFactsTest::lines)
                        .filter(Node::isVisible)
                        .toList()))
                .isEmpty();
        assertThat(capabilities.asked()).isEqualTo(before);
    }

    // IF one line kept a banner or a heading style, THEN the block would not read as one quiet note.
    @Test
    void facts_everyLine_isAHintStyledLabel() throws TimeoutException {
        capabilities.factsDate("2026-10-28");
        capabilities.advise("ollama", GEMMA, understood("Gemma 4 E4B"), LanguageAdvice.NEUTRAL);
        factsFor("ollama", GEMMA);
        awaitText("models-identity-line", "Understood: Gemma 4 E4B");
        awaitText("models-found", "Found out from the program");

        final List<Node> shown = ThemeTestSupport.onFx(() -> block().getChildren().stream()
                .flatMap(SettingsProviderModelFactsTest::lines)
                .filter(Node::isVisible)
                .toList());

        assertThat(shown).extracting(Node::getId).contains("models-identity-line", "models-verdict", "models-found");
        assertThat(shown).allSatisfy(line -> {
            assertThat(line).isInstanceOf(Label.class);
            assertThat(line.getStyleClass()).contains("hint");
        });
        assertThat(ThemeTestSupport.onFx(() -> block().getSpacing())).isEqualTo(4.0);
    }

    // IF typing asked the server, THEN every key would send a request: the offline rule allows a choice, not typing.
    @Test
    void facts_modelTyped_asksNothing() throws TimeoutException {
        capabilities.advise("ollama", GEMMA, understood("Gemma 4 E4B"), LanguageAdvice.NEUTRAL);
        factsFor("ollama", GEMMA);
        awaitText("models-identity-line", "Understood: Gemma 4 E4B");
        final List<String> before = capabilities.asked();

        typeIntoModelEntry("-q8");
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(capabilities.asked()).isEqualTo(before);
    }

    private VBox block() {
        return (VBox) required(BLOCK);
    }

    // The block's lines are its labels, some of them inside the advice box.
    private static Stream<Node> lines(final Node node) {
        return node instanceof VBox box
                ? box.getChildren().stream().flatMap(SettingsProviderModelFactsTest::lines)
                : Stream.of(node);
    }

    private boolean insideTheFoldUnderThePicker(final String id) {
        return ThemeTestSupport.onFx(() -> {
            final Node line = required(id);
            final Node picker = required("settings-model");
            boolean inFold = false;
            for (@Nullable Node at = line; at != null; at = at.getParent()) {
                inFold |= "settings-connection".equals(at.getId());
            }
            final Bounds lineBounds = line.localToScene(line.getBoundsInLocal());
            final Bounds pickerBounds = picker.localToScene(picker.getBoundsInLocal());
            return inFold && lineBounds.getMinY() >= pickerBounds.getMaxY();
        });
    }
}
