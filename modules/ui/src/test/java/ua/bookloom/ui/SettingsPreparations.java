package ua.bookloom.ui;

import static ua.bookloom.ui.ThemeTestSupport.onFx;

import com.google.inject.Injector;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TabPane;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.ProviderVerifier;
import ua.bookloom.api.llm.TemperatureChoice;
import ua.bookloom.api.llm.VerificationStage;
import ua.bookloom.api.persistence.ModelSettingsRepository;
import ua.bookloom.ui.dialog.ProviderTestDialog;
import ua.bookloom.ui.dialog.SwitchProviderDialog;
import ua.bookloom.ui.state.ActivityKind;
import ua.bookloom.ui.state.ActivityTracker;
import ua.bookloom.ui.state.ModelForm;
import ua.bookloom.ui.state.ProviderForm;
import ua.bookloom.ui.state.ProviderTest;
import ua.bookloom.ui.state.SettingsViewModel;

/** What the Providers form conformance cases do to the window before it is read. */
final class SettingsPreparations {

    private static final long WAIT_SECONDS = 10;

    private final Injector injector;

    SettingsPreparations(final Injector injector) {
        this.injector = injector;
    }

    /** Does what the settings case {@code preparation} asks of the window. */
    void prepare(final ConformanceCases.Preparation preparation) throws TimeoutException {
        switch (preparation) {
            case PROVIDER_FORM_DIRTY -> typeIntoTheForm();
            case PROVIDER_FOLD_OPEN -> openTheFold();
            case PROVIDER_TESTED -> runTheInferenceTest();
            case PROVIDER_CONNECTION_FAILED -> failTheConnectionTest();
            case PROVIDER_IN_USE -> putTheProviderToWork();
            case MODELS_OPEN -> openTheModelsTab();
            case MODELS_DIRTY -> changeTheModel();
            case GENERATION_OPEN -> openATab("settings-tab-generation");
            case APPEARANCE_OPEN -> openATab("settings-tab-appearance");
            case AUTOMATION_OPEN -> openATab("settings-tab-automation");
            case STORAGE_OPEN -> openATab("settings-tab-storage");
            default -> throw new IllegalArgumentException("not a settings preparation: " + preparation);
        }
    }

    /** Types into the request timeout, so the footer shows its unsaved mark. */
    void typeIntoTheForm() throws TimeoutException {
        awaitProviders();
        onFx(() -> {
            injector.getInstance(ProviderForm.class).edit(draft -> draft.withRequestSeconds("240"));
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Starts model work on the current provider, so Delete is off and the form says why on its own line. */
    void putTheProviderToWork() throws TimeoutException {
        awaitProviders();
        onFx(() -> {
            injector.getInstance(ActivityTracker.class).begin(ActivityKind.TRANSLATION, () -> {});
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Makes one stored model the current one, selects the Models tab and waits until the model is read. */
    void openTheModelsTab() throws TimeoutException {
        awaitProviders();
        ((ScriptedModelSettings) injector.getInstance(ModelSettingsRepository.class))
                .put(ModelSettings.defaults("ollama", "gemma4:e4b"));
        final ModelForm form = injector.getInstance(ModelForm.class);
        onFx(() -> {
            injector.getInstance(SettingsViewModel.class).adopt(new ModelSelection("ollama", "gemma4:e4b"));
            final TabPane tabs =
                    (TabPane) injector.getInstance(AppShellView.class).root().lookup("#settings-tabs");
            tabs.getSelectionModel().select(1);
            return null;
        });
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> onFx(() ->
                        form.selected().get() != null && !form.facts().get().loading()));
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Opens the Models tab and changes the temperature, so its footer shows the unsaved mark. */
    void changeTheModel() throws TimeoutException {
        openTheModelsTab();
        onFx(() -> {
            injector.getInstance(ModelForm.class).edit(draft -> draft.withChoice(TemperatureChoice.OMIT));
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Selects a settings tab by its id, the way a person clicks it. */
    void openATab(final String tabId) {
        onFx(() -> {
            final TabPane tabs =
                    (TabPane) injector.getInstance(AppShellView.class).root().lookup("#settings-tabs");
            tabs.getSelectionModel()
                    .select(tabs.getTabs().stream()
                            .filter(tab -> tabId.equals(tab.getId()))
                            .findFirst()
                            .orElseThrow());
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Chooses a model of the saved provider and opens the connection details, so the facts stand under the picker. */
    void openTheFold() throws TimeoutException {
        awaitProviders();
        onFx(() -> {
            injector.getInstance(SettingsViewModel.class).adopt(new ModelSelection("ollama", "gemma4:e4b"));
            injector.getInstance(ProviderForm.class).openFoldAt(ProviderForm.Spot.MODEL);
            return null;
        });
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> onFx(() -> {
                    final Node found =
                            injector.getInstance(AppShellView.class).root().lookup("#models-found");
                    return found != null && found.isVisible();
                }));
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Presses Delete... on the open provider, so the confirm question is on screen. */
    void askToDelete() {
        pressInScene("settings-provider-delete");
    }

    /** Switches to another provider with typing in the form, so the unsaved question is on screen. */
    void askAboutUnsaved() {
        onFx(() -> {
            injector.getInstance(AppShellView.class).activate(ViewNames.PROJECTS);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Runs the inference test against a verifier that answers, and waits for its three findings. */
    void runTheInferenceTest() throws TimeoutException {
        awaitProviders();
        final SettingsViewModel viewModel = injector.getInstance(SettingsViewModel.class);
        ((ScriptedProviderVerifier) injector.getInstance(ProviderVerifier.class))
                .respondWith(ProviderReports.allPassedWithExchanges());
        onFx(() -> {
            viewModel.draftModel().set("gemma3:12b");
            viewModel.tests().run(ProviderTest.INFERENCE);
            return null;
        });
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> onFx(() -> viewModel.tests().stages().size() == 3
                        && !viewModel.tests().checking().get()));
    }

    /**
     * Runs Test connection alone against a local program that is closed, the one test there is with no model chosen, so
     * the row holds the failed chip, the reason under it and Details beside it.
     */
    void failTheConnectionTest() throws TimeoutException {
        awaitProviders();
        final SettingsViewModel viewModel = injector.getInstance(SettingsViewModel.class);
        ((ScriptedProviderVerifier) injector.getInstance(ProviderVerifier.class))
                .respondWith(ProviderReports.connectionNotAnswered());
        onFx(() -> {
            viewModel.tests().run(ProviderTest.CONNECTION);
            return null;
        });
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> onFx(() -> viewModel.tests().stages().size() == 1
                        && !viewModel.tests().checking().get()));
    }

    /** Opens the test dialog on the inference test. */
    void openTheTestDialog() {
        onFx(() -> {
            injector.getInstance(ProviderTestDialog.class).open(VerificationStage.INFERENCE);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Shows the question asked before another provider takes over a started book. */
    void askAboutSwitching() {
        onFx(() -> {
            injector.getInstance(SwitchProviderDialog.class).ask("LM Studio", "Ollama", "gemma4:e4b", () -> {});
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    // The registry is read in the background; a draft typed before it arrives would be replaced by the stored one.
    private void awaitProviders() throws TimeoutException {
        final SettingsViewModel viewModel = injector.getInstance(SettingsViewModel.class);
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS,
                TimeUnit.SECONDS,
                () -> onFx(() -> !viewModel.providers().isEmpty()));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void pressInScene(final String id) {
        onFx(() -> {
            final Button button =
                    (Button) injector.getInstance(AppShellView.class).root().lookup("#" + id);
            button.fire();
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }
}
