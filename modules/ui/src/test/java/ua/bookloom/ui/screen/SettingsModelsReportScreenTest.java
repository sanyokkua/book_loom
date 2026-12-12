package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.controlsfx.control.ToggleSwitch;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.OutputLengthField;
import ua.bookloom.api.llm.ProbeVerdicts;
import ua.bookloom.api.llm.ProviderConfig;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.llm.RefusedSetting;
import ua.bookloom.api.llm.SamplingOverride;
import ua.bookloom.api.llm.ServerEngine;
import ua.bookloom.api.llm.TemperatureChoice;
import ua.bookloom.api.llm.ThinkingOverride;
import ua.bookloom.ui.ThemeTestSupport;

/** The window field, the answer-length note and the advanced fold of the Models tab, for each engine. */
class SettingsModelsReportScreenTest extends SettingsModelsScreenTestBase {

    private void addProvider(final String id, final ServerEngine engine, final String model) {
        configs.save(new ProviderConfig(
                        id,
                        ProviderKind.OPENAI_COMPATIBLE,
                        URI.create("http://localhost:9/v1"),
                        ProviderConfig.DEFAULT_CONNECT_TIMEOUT,
                        ProviderConfig.DEFAULT_REQUEST_TIMEOUT)
                .withEngine(engine));
        catalog.respondFor(id, model);
    }

    private static ModelSettings storedWith(
            final String provider,
            final String model,
            final List<RefusedSetting> refused,
            final ProbeVerdicts verdicts) {
        return new ModelSettings(
                provider,
                model,
                TemperatureChoice.CHOOSE,
                null,
                null,
                null,
                OutputLengthField.MAX_TOKENS,
                refused,
                Map.of(),
                verdicts,
                ThinkingOverride.RECOMMENDED,
                SamplingOverride.profileDefault());
    }

    private static ProbeVerdicts.Verdict verdict(final ProbeVerdicts.Outcome outcome) {
        return new ProbeVerdicts.Verdict(outcome, "advanced features", Instant.parse("2026-10-02T00:00:00Z"));
    }

    private boolean contextFieldDisabled() {
        return ThemeTestSupport.onFx(modelsField("models-context")::isDisabled);
    }

    // IF the window stayed editable where LM Studio sets it, THEN a typed number would be ignored by the server.
    @Test
    void context_lmStudio_fieldReadOnlyAndNoDirtyMark() throws TimeoutException {
        capabilities.report("lmstudio", "lapa", 131072, 8192);
        openModels();

        chooseModel("lmstudio", "lapa");

        assertThat(contextFieldDisabled()).isTrue();
        assertThat(ThemeTestSupport.onFx(((ToggleSwitch) required("models-context-on"))::isDisabled))
                .isTrue();
        assertThat(modelsField("models-context").getText()).isEqualTo("8192");
        assertThat(shown("models-context-engine")).contains("LM Studio");
        assertThat(modelForm().dirty().get()).isFalse();
    }

    @Test
    void context_ollamaThroughV1_fieldReadOnlyAndNamesOllama() throws TimeoutException {
        addProvider("ollamav1", ServerEngine.OLLAMA, "v1-model");
        capabilities.report("ollamav1", "v1-model", 131072, null);
        openModels();

        chooseModel("ollamav1", "v1-model");

        assertThat(contextFieldDisabled()).isTrue();
        assertThat(modelsField("models-context").getText()).isEqualTo("131072");
        assertThat(shown("models-context-engine")).contains("Ollama");
        assertThat(modelForm().dirty().get()).isFalse();
    }

    @Test
    void context_nativeOllama_stillEditable() throws TimeoutException {
        modelSettings.put(with("ollama", GEMMA, TemperatureChoice.CHOOSE, null, 16384, null));

        openModels();

        assertThat(contextFieldDisabled()).isFalse();
        assertThat(visible("models-context-engine")).isFalse();
    }

    // IF the cap were shown as working, THEN a person would trust a limit the server ignored.
    @Test
    void limit_storedCapIgnored_showsNoteUnderAnswerLength() throws TimeoutException {
        modelSettings.put(storedWith(
                "ollama",
                GEMMA,
                List.of(),
                new ProbeVerdicts(null, null, null, verdict(ProbeVerdicts.Outcome.IGNORED))));

        openModels();

        assertThat(visible("models-limit-ignored")).isTrue();
        assertThat(shown("models-limit-ignored"))
                .isEqualTo("The server ignored this limit on the last Advanced features check.");
    }

    @Test
    void limit_nothingStored_noIgnoredNote() throws TimeoutException {
        openModels();

        assertThat(visible("models-limit-ignored")).isFalse();
    }

    @Test
    void advanced_ollamaThroughV1_noFieldChoice() throws TimeoutException {
        addProvider("ollamav1", ServerEngine.OLLAMA, "v1-model");
        openModels();

        chooseModel("ollamav1", "v1-model");

        assertThat(visible("models-field-ollama")).isTrue();
        assertThat(visible("models-field-completion")).isFalse();
        assertThat(visible("models-field-tokens")).isFalse();
    }
}
