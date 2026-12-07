package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.LanguageAdvice;
import ua.bookloom.api.llm.ModelReport;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.OutputLengthField;
import ua.bookloom.api.llm.ProbeVerdicts;
import ua.bookloom.api.llm.ProviderConfig;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.llm.ReasoningControl;
import ua.bookloom.api.llm.RefusedSetting;
import ua.bookloom.api.llm.SamplingOverride;
import ua.bookloom.api.llm.ServerEngine;
import ua.bookloom.api.llm.TemperatureChoice;
import ua.bookloom.api.llm.ThinkingOverride;

/**
 * The verdict, the window line and the structured answers under the provider form's model picker, as the window shows
 * them for each engine.
 */
class SettingsProviderModelReportTest extends SettingsModelsScreenTestBase {

    private static ModelReport report(
            final @Nullable Integer context,
            final @Nullable Integer loaded,
            final String verdict,
            final List<String> warnings) {
        return new ModelReport(
                context,
                loaded,
                null,
                ModelReport.Match.DEFAULT,
                verdict,
                warnings,
                ReasoningControl.UNKNOWN,
                null,
                null,
                null,
                null);
    }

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

    /** Makes the saved provider's model the current one, opens the fold and waits until the program has answered. */
    private void factsFor(final String provider, final String model) throws TimeoutException {
        openSettingsSettled();
        // A provider a test saved is listed once the registry is read again.
        onFx(() -> viewModel().reloadProviders());
        awaitFx(() -> viewModel().providers().stream().anyMatch(row -> row.id().equals(provider)));
        onFx(() -> viewModel().adopt(new ModelSelection(provider, model)));
        openFold();
        awaitFx(() -> {
            final Node found = scene.getRoot().lookup("#models-found");
            return found instanceof Label label
                    && label.isVisible()
                    && label.getText().endsWith(".");
        });
    }

    // IF "unknown model" were left out, THEN the person could not tell a rated model from one nobody rated.
    @Test
    void verdict_unknownModel_isShownInTheVerdictLine() throws TimeoutException {
        capabilities.advise(
                "ollama", GEMMA, report(null, null, ModelReport.UNKNOWN_MODEL, List.of()), LanguageAdvice.NEUTRAL);

        factsFor("ollama", GEMMA);

        assertThat(shown("models-verdict")).isEqualTo("BookLoom's verdict: unknown model");
    }

    @Test
    void verdict_fineTune_isShownAsUnknownFineTune() throws TimeoutException {
        capabilities.advise(
                "ollama", GEMMA, report(null, null, ModelReport.UNKNOWN_FINE_TUNE, List.of()), LanguageAdvice.NEUTRAL);

        factsFor("ollama", GEMMA);

        assertThat(shown("models-verdict")).isEqualTo("BookLoom's verdict: unknown fine-tune");
    }

    // IF the licence note joined the verdict, THEN the same warning would show twice.
    @Test
    void verdict_licenceNoteAndAnotherWarning_onlyTheOtherIsInTheLine() throws TimeoutException {
        capabilities.advise(
                "ollama",
                GEMMA,
                report(null, null, "usable", List.of(ModelReport.WARNING_LICENCE_NOTE, "empty replies")),
                LanguageAdvice.NEUTRAL);

        factsFor("ollama", GEMMA);

        assertThat(shown("models-verdict")).isEqualTo("BookLoom's verdict: usable · empty replies");
    }

    @Test
    void verdict_ukrainian_isWrittenInUkrainian() throws TimeoutException {
        useLocale(Locale.of("uk"));
        capabilities.advise(
                "ollama", GEMMA, report(null, null, ModelReport.UNKNOWN_MODEL, List.of()), LanguageAdvice.NEUTRAL);

        factsFor("ollama", GEMMA);

        assertThat(shown("models-verdict")).isEqualTo("Оцінка BookLoom: невідома модель");
    }

    // IF only the context length were shown, THEN the loaded figure that suggests the window would be invisible.
    @Test
    void found_ollamaReportsBothFigures_showsReadableAndLoaded() throws TimeoutException {
        capabilities.report("ollama", GEMMA, 131072, 16384);

        factsFor("ollama", GEMMA);

        assertThat(shown("models-found")).contains("131,072 tokens").contains("16,384 loaded now");
        assertThat(shown("models-found-structured")).contains("structured answers: not checked yet");
    }

    // IF the Ukrainian hint named a label the Providers tab does not show, THEN the person could not find the test.
    @Test
    void found_ukrainianNoInferenceTest_namesTheUkrainianTestLabel() throws TimeoutException {
        useLocale(Locale.of("uk"));

        factsFor("ollama", GEMMA);

        assertThat(shown("models-found-structured")).contains("«Перевірити відповідь»");
    }

    // IF /v1 of Ollama showed a window as BookLoom's, THEN a person would type one that Ollama ignores.
    @Test
    void context_ollamaThroughV1_saysSetInOllama() throws TimeoutException {
        addProvider("ollamav1", ServerEngine.OLLAMA, "v1-model");
        capabilities.advise("ollamav1", "v1-model", report(131072, null, "usable", List.of()), LanguageAdvice.NEUTRAL);

        factsFor("ollamav1", "v1-model");

        assertThat(shown("models-found")).contains("Window: set in Ollama, not by BookLoom");
    }

    @Test
    void context_lmStudioLoaded8192_saysLoadedInLmStudio() throws TimeoutException {
        capabilities.report("lmstudio", "lapa", 131072, 8192);

        factsFor("lmstudio", "lapa");

        assertThat(shown("models-found")).contains("loaded in LM Studio: 8,192");
    }

    @Test
    void context_llamaServer16384_saysPerSlot() throws TimeoutException {
        addProvider("llama", ServerEngine.LLAMA_CPP, "llama-model");
        capabilities.report("llama", "llama-model", 32768, 16384);

        factsFor("llama", "llama-model");

        assertThat(shown("models-found")).contains("set at llama-server start: 16,384 per slot");
    }

    // IF a generic server's loaded figure were shown, THEN it would claim a window nobody reported.
    @Test
    void context_genericServer_showsTheReadableFigureAndNoLoadedOne() throws TimeoutException {
        addProvider("generic", ServerEngine.GENERIC, "gen-model");
        capabilities.report("generic", "gen-model", 4096, 2048);

        factsFor("generic", "gen-model");

        assertThat(shown("models-found"))
                .contains("4,096 tokens")
                .doesNotContain("loaded")
                .doesNotContain("2,048");
    }

    // IF a refused kind made every kind plain JSON, THEN Translate would look worse than it is.
    @Test
    void structured_gptOss20b_translateSchemaNameReadingPlainJson() throws TimeoutException {
        modelSettings.put(storedWith(GPT_OSS));

        factsFor("ollama", GPT_OSS);

        assertThat(shown("models-found-structured")).isEqualTo("Translate: schema\nName reading: plain JSON");
    }

    @Test
    void structured_nothingKnown_notCheckedYetNamesTheTest() throws TimeoutException {
        factsFor("ollama", GEMMA);

        assertThat(shown("models-found-structured"))
                .isEqualTo("structured answers: not checked yet — Test inference on the Providers tab checks it");
    }

    @Test
    void structured_ukrainianStoredVerdicts_areWrittenInUkrainian() throws TimeoutException {
        useLocale(Locale.of("uk"));
        modelSettings.put(storedWith(GPT_OSS));

        factsFor("ollama", GPT_OSS);

        assertThat(shown("models-found-structured")).isEqualTo("Переклад: схема\nЧитання імен: простий JSON");
    }

    // The answer schema was honoured on the last Advanced features check, and name reading fell back to plain JSON.
    private static ModelSettings storedWith(final String model) {
        return new ModelSettings(
                "ollama",
                model,
                TemperatureChoice.CHOOSE,
                null,
                null,
                null,
                OutputLengthField.MAX_TOKENS,
                List.of(new RefusedSetting("response_format", LocalDate.of(2026, 10, 2), "plain JSON", "term-reading")),
                Map.of(),
                new ProbeVerdicts(
                        new ProbeVerdicts.Verdict(
                                ProbeVerdicts.Outcome.HONOURED,
                                "advanced features",
                                Instant.parse("2026-10-02T00:00:00Z")),
                        null,
                        null,
                        null),
                ThinkingOverride.RECOMMENDED,
                SamplingOverride.profileDefault());
    }
}
