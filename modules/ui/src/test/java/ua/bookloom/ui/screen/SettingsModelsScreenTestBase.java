package ua.bookloom.ui.screen;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.OutputLengthField;
import ua.bookloom.api.llm.ProbeVerdicts;
import ua.bookloom.api.llm.RefusedSetting;
import ua.bookloom.api.llm.SamplingOverride;
import ua.bookloom.api.llm.TemperatureChoice;
import ua.bookloom.api.llm.ThinkingOverride;
import ua.bookloom.ui.ScriptedModelCapabilities;
import ua.bookloom.ui.ScriptedModelSettings;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.UiTestInjector;
import ua.bookloom.ui.state.ModelForm;

/**
 * What the Settings › Models tests share: two providers (Ollama with two models, LM Studio with one), a recording
 * store and a scripted provider report, and the steps that choose the current model and open the tab on it.
 */
abstract class SettingsModelsScreenTestBase extends SettingsScreenTestBase {

    static final String GEMMA = "gemma4:e4b";
    static final String GPT_OSS = "gpt-oss:20b";

    final ScriptedModelSettings modelSettings = new ScriptedModelSettings();
    final ScriptedModelCapabilities capabilities = ScriptedModelCapabilities.idle();

    @Override
    void customize(final UiTestInjector.Builder builder) {
        builder.modelSettings(modelSettings).capabilities(capabilities);
    }

    @BeforeEach
    void listModels() {
        catalog.respondFor("ollama", GEMMA, GPT_OSS);
        catalog.respondFor("lmstudio", "lapa");
    }

    /**
     * Opens Settings, makes Ollama's {@code gemma4:e4b} the current model, selects the Models tab and waits until the
     * model is read.
     */
    void openModels() throws TimeoutException {
        openSettings();
        awaitProviders();
        onFx(() -> viewModel().adopt(new ModelSelection("ollama", GEMMA)));
        onFx(() -> tabs().getSelectionModel().select(modelsTab()));
        awaitRead(GEMMA);
    }

    void awaitProviders() throws TimeoutException {
        awaitFx(() -> !viewModel().providers().isEmpty());
    }

    Tab modelsTab() {
        return tabs().getTabs().stream()
                .filter(tab -> "settings-tab-models".equals(tab.getId()))
                .findFirst()
                .orElseThrow();
    }

    ModelForm modelForm() {
        return injector.getInstance(ModelForm.class);
    }

    TextField modelsField(final String id) {
        return (TextField) required(id);
    }

    String shown(final String id) {
        return ThemeTestSupport.onFx(((Labeled) required(id))::getText);
    }

    boolean visible(final String id) {
        return ThemeTestSupport.onFx(() -> scene.getRoot().lookup("#" + id) != null
                && scene.getRoot().lookup("#" + id).isVisible()
                && scene.getRoot().lookup("#" + id).isManaged());
    }

    /**
     * Makes a model the current one, as choosing it on the Providers tab does, and waits until the Models tab has read
     * it. A provider stored after Settings opened is read in first.
     */
    void chooseModel(final String providerId, final String modelId) throws TimeoutException {
        if (ThemeTestSupport.onFx(() -> viewModel().configOf(providerId).isEmpty())) {
            onFx(() -> viewModel().reloadProviders());
            awaitFx(() -> viewModel().configOf(providerId).isPresent());
        }
        onFx(() -> viewModel().adopt(new ModelSelection(providerId, modelId)));
        awaitRead(modelId);
    }

    private void awaitRead(final String modelId) throws TimeoutException {
        awaitFx(() -> modelForm().selected().get() != null
                && modelId.equals(modelForm().selected().get().modelId())
                && !modelForm().reading().get()
                && !modelForm().facts().get().loading());
    }

    static ModelSettings with(
            final String provider,
            final String model,
            final TemperatureChoice choice,
            final @Nullable Double temperature,
            final @Nullable Integer context,
            final @Nullable Integer limit) {
        return new ModelSettings(
                provider,
                model,
                choice,
                temperature,
                context,
                limit,
                OutputLengthField.MAX_TOKENS,
                List.<RefusedSetting>of(),
                Map.of(),
                ProbeVerdicts.none(),
                ThinkingOverride.RECOMMENDED,
                SamplingOverride.profileDefault());
    }

    Button press(final String id) {
        final Button button = (Button) required(id);
        onFx(button::fire);
        return button;
    }
}
