package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import org.controlsfx.control.ToggleSwitch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.OutputLengthField;
import ua.bookloom.api.llm.ProbeVerdicts;
import ua.bookloom.api.llm.RefusedSetting;
import ua.bookloom.api.llm.SamplingOverride;
import ua.bookloom.api.llm.TemperatureChoice;
import ua.bookloom.api.llm.ThinkingOverride;
import ua.bookloom.ui.SwitchProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.state.TechnicalDetails;

/** The Models tab as the window builds it: the title of the current model and its settings, or the way to choose one. */
class SettingsModelsScreenTest extends SettingsModelsScreenTestBase {

    // IF the tab still offered a chooser, THEN a model could be chosen in two places that disagree.
    @Test
    void tab_modelChosen_showsItsNameAsTheTitleAndNoChooser() throws TimeoutException {
        openModels();

        assertThat(visible("models-title")).isTrue();
        assertThat(shown("models-title")).isEqualTo("gemma4:e4b · Ollama");
        assertThat(scene.getRoot().lookup("#models-model")).isNull();
        assertThat(scene.getRoot().lookup("#models-refresh")).isNull();
        assertThat(scene.getRoot().lookup("#models-filter")).isNull();
        assertThat(showing("models-none")).isFalse();
        assertThat(showing("models-scroll")).isTrue();
    }

    // IF the tab showed empty sections with no model, THEN Save would store settings for no model at all.
    @Test
    void tab_noModelChosen_showsTheLineTheLinkAndNoSections() throws TimeoutException {
        openWithNoModel();

        assertThat(showing("models-none")).isTrue();
        assertThat(shown("models-none-text"))
                .isEqualTo("No model is chosen yet. Choose one in the current provider's form.");
        assertThat(shown("models-none-link")).isEqualTo("Open Providers");
        assertThat(showing("models-title")).isFalse();
        assertThat(showing("models-scroll")).isFalse();
        assertThat(showing("models-form-save")).isFalse();
    }

    // IF the link did nothing, or only once, THEN the line would name a place the person cannot reach from here.
    @Test
    void tab_noneLinkPressed_opensProviders() throws TimeoutException {
        openWithNoModel();

        clickOn("#models-none-link");
        awaitFx(() -> "settings-tab-providers".equals(selectedTabId()) && fold().isExpanded());
        awaitFx(this::modelEntryFocused);
        onFx(() -> fold().setExpanded(false));
        onFx(() -> tabs().getSelectionModel().select(modelsTab()));
        awaitFx(() -> showing("models-none-link"));
        clickOn("#models-none-link");

        awaitFx(() -> "settings-tab-providers".equals(selectedTabId()) && fold().isExpanded());
        assertThat(ThemeTestSupport.onFx(this::selectedTabId)).isEqualTo("settings-tab-providers");
    }

    // IF the tab kept the model it showed first, THEN settings typed after a change on Providers would go to the old
    // model.
    @Test
    void tab_currentModelChangedOnProviders_showsTheOtherModelsSettings() throws TimeoutException {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.CHOOSE, null, 16384, null));
        openModels();
        assertThat(modelsField("models-context").getText()).isEqualTo("16384");

        clickOn("#settings-tab-providers");
        chooseModel("ollama", GPT_OSS);
        onFx(() -> tabs().getSelectionModel().select(modelsTab()));
        awaitFx(() -> showing("models-title"));

        assertThat(shown("models-title")).isEqualTo("gpt-oss:20b · Ollama");
        assertThat(ThemeTestSupport.onFx(((ToggleSwitch) required("models-context-on"))::isSelected))
                .isFalse();
    }

    private void openWithNoModel() throws TimeoutException {
        openSettings();
        awaitProviders();
        onFx(() -> tabs().getSelectionModel().select(modelsTab()));
        awaitFx(() -> showing("models-none"));
    }

    private boolean modelEntryFocused() {
        final Node entry = required("settings-model");
        Node focused = scene.getFocusOwner();
        while (focused != null && !focused.equals(entry)) {
            focused = focused.getParent();
        }
        return focused != null;
    }

    private String selectedTabId() {
        return tabs().getSelectionModel().getSelectedItem().getId();
    }

    // Visible with every parent, so a node inside a hidden footer counts as hidden.
    private boolean showing(final String id) {
        return ThemeTestSupport.onFx(() -> {
            Node node = scene.getRoot().lookup("#" + id);
            if (node == null) {
                return false;
            }
            for (; node != null; node = node.getParent()) {
                if (!node.isVisible()) {
                    return false;
                }
            }
            return true;
        });
    }

    // IF a stored value were not shown, THEN Save would overwrite it with defaults.
    @Test
    void temperature_storedMyValue_showsValueSliderAndHint() throws TimeoutException {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.VALUE, 0.5, null, null));

        openModels();

        assertThat(ThemeTestSupport.onFx(((ToggleButton) required("models-temperature-value"))::isSelected))
                .isTrue();
        assertThat(ThemeTestSupport.onFx(((Slider) required("models-temperature-slider"))::getValue))
                .isEqualTo(0.5);
        assertThat(shown("models-temperature-hint")).isEqualTo("Every request uses this value.");
        assertThat(shown("models-temperature-readout")).isEqualTo("0.50");
    }

    @Test
    void temperature_storedDontSend_saysNotSentAtAll() throws TimeoutException {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.OMIT, null, null, null));

        openModels();

        assertThat(shown("models-temperature-hint")).startsWith("Not sent at all");
        assertThat(visible("models-temperature-slider")).isFalse();
    }

    // IF the loaded figure were not offered, THEN the person would type a window the server may not hold.
    @Test
    void context_nothingStoredLoaded16384_fieldSuggestsItWhileOff() throws TimeoutException {
        capabilities.report("ollama", GEMMA, 131072, 16384);

        openModels();

        assertThat(ThemeTestSupport.onFx(((ToggleSwitch) required("models-context-on"))::isSelected))
                .isFalse();
        assertThat(modelsField("models-context").getText()).isEqualTo("16384");
        assertThat(modelsField("models-context").isDisabled()).isTrue();
        assertThat(modelForm().dirty().get()).isFalse();
    }

    @Test
    void context_storedForGemma_switchOnAndFieldEditable() throws TimeoutException {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.CHOOSE, null, 16384, null));

        openModels();

        assertThat(ThemeTestSupport.onFx(((ToggleSwitch) required("models-context-on"))::isSelected))
                .isTrue();
        assertThat(modelsField("models-context").getText()).isEqualTo("16384");
        assertThat(modelsField("models-context").isDisabled()).isFalse();
    }

    // IF the Ollama fold offered a field choice, THEN a person would pick a field Ollama never reads.
    @Test
    void advanced_ollamaModel_hasNoFieldChoiceButSaysSo() throws TimeoutException {
        openModels();

        assertThat(visible("models-field-ollama")).isTrue();
        assertThat(shown("models-field-ollama")).isEqualTo("Not used for Ollama, which has its own option.");
        assertThat(visible("models-field-completion")).isFalse();
        assertThat(visible("models-field-tokens")).isFalse();
    }

    @Test
    void advanced_openAiCompatibleModel_offersBothFields() throws TimeoutException {
        openModels();

        chooseModel("lmstudio", "lapa");

        assertThat(visible("models-field-ollama")).isFalse();
        assertThat(shown("models-field-completion")).isEqualTo("max_completion_tokens (standard)");
        assertThat(shown("models-field-tokens")).isEqualTo("max_tokens (older servers)");
        assertThat(ThemeTestSupport.onFx(((ToggleButton) required("models-field-tokens"))::isSelected))
                .isTrue();
    }

    // IF the date or the action were missing, THEN the person could not tell when it happened or how to undo it.
    @Test
    void refused_gptOssTemperature_rowShowsDateWhyAndSendAgain() throws TimeoutException {
        modelSettings.put(refusedTemperature());

        openModels();
        chooseModel("ollama", GPT_OSS);

        assertThat(visible("models-refused-row-temperature")).isTrue();
        assertThat(shown("models-refused-why-temperature"))
                .startsWith("Refused on Oct 2.")
                .contains("stopped sending it");
        assertThat(shown("models-refused-send-temperature")).isEqualTo("Try again now");
        assertThat(visible("models-refused-none")).isFalse();
    }

    // IF Try again now waited for Save, THEN the next request would still leave the setting out.
    @Test
    void sendAgain_pressed_rowGoesAndTheStoreForgotIt() throws TimeoutException {
        modelSettings.put(refusedTemperature());
        openModels();
        chooseModel("ollama", GPT_OSS);

        press("models-refused-send-temperature");
        awaitFx(() -> !modelForm().sendingAgain().get());

        assertThat(scene.getRoot().lookup("#models-refused-row-temperature")).isNull();
        assertThat(modelSettings.stored("ollama", GPT_OSS).orElseThrow().refused())
                .isEmpty();
        assertThat(visible("models-refused-none")).isTrue();
    }

    // IF the empty list were blank, THEN a person could not tell whether refusals are tracked at all.
    @Test
    void refused_nothingRefused_saysSoAndExplainsWhy() throws TimeoutException {
        openModels();

        assertThat(shown("models-refused-none")).isEqualTo("Nothing refused");
        assertThat(shown("models-refused-none-hint")).startsWith("When a model refuses a setting");
    }

    @Test
    void techDetails_ollamaModel_showsTheNumCtxName() throws TimeoutException {
        openModels();
        assertThat(visible("models-context-tech")).isFalse();

        onFx(() -> injector.getInstance(TechnicalDetails.class).property().set(true));

        assertThat(visible("models-context-tech")).isTrue();
        assertThat(shown("models-context-tech")).isEqualTo("num_ctx (Ollama)");
        assertThat(visible("models-limit-tech")).isTrue();
    }

    @Test
    void context_openAiCompatibleModel_saysNoWindowIsSent() throws TimeoutException {
        openModels();

        chooseModel("lmstudio", "lapa");

        assertThat(visible("models-context-openai")).isTrue();
        assertThat(visible("models-context-tech")).isFalse();
    }

    // IF the form waited for the program's answer, THEN a slow server would lock it for seconds.
    @Test
    void tab_programSlowToAnswer_storedSettingsShownAndFormUsable() throws Exception {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.CHOOSE, null, 16384, null));
        final CountDownLatch release = new CountDownLatch(1);
        capabilities.holdUntil("ollama", GEMMA, release);
        openSettings();
        awaitProviders();
        onFx(() -> viewModel().adopt(new ModelSelection("ollama", GEMMA)));
        onFx(() -> tabs().getSelectionModel().select(modelsTab()));
        awaitFx(() ->
                modelForm().selected().get() != null && !modelForm().reading().get());

        assertThat(modelsField("models-context").getText()).isEqualTo("16384");
        assertThat(ThemeTestSupport.onFx(() ->
                        required("models-body").lookup("#models-temperature").isDisabled()))
                .isFalse();
        assertThat(ThemeTestSupport.onFx(() -> modelForm().facts().get().loading()))
                .isTrue();
        release.countDown();
        awaitFx(() -> !modelForm().facts().get().loading());
    }

    private static ModelSettings refusedTemperature() {
        return new ModelSettings(
                "ollama",
                GPT_OSS,
                TemperatureChoice.OMIT,
                null,
                null,
                null,
                OutputLengthField.MAX_TOKENS,
                List.of(new RefusedSetting("temperature", LocalDate.of(2026, 10, 2), "omitted")),
                Map.of(),
                ProbeVerdicts.none(),
                ThinkingOverride.RECOMMENDED,
                SamplingOverride.profileDefault());
    }

    // IF each switch's thumb followed its own words, THEN the two thumbs and the number fields after them would stand
    // at two x (S-06).
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void switches_limits_startAtOneXAndSoDoTheirFields(final String language) throws TimeoutException {
        useLocale(Locale.of(language));
        // Taller than 700 px, the headless window fails the next test's blit (task 9.12's note).
        resizeScene(1440, 700);
        openModels();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(SwitchProbe.thumbX((ToggleSwitch) required("models-limit-on")))
                .isCloseTo(SwitchProbe.thumbX((ToggleSwitch) required("models-context-on")), within(0.5));
        assertThat(minX("models-limit")).isCloseTo(minX("models-context"), within(0.5));
    }

    private double minX(final String id) {
        return ThemeTestSupport.onFx(() -> {
            final Node node = required(id);
            return node.localToScene(node.getBoundsInLocal()).getMinX();
        });
    }
}
