package ua.bookloom.ui.screen;

import com.google.inject.Inject;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.ui.state.AutomationSettings;
import ua.bookloom.ui.state.DetailedLogSwitch;
import ua.bookloom.ui.state.DiagnosticActions;
import ua.bookloom.ui.state.ModelForm;
import ua.bookloom.ui.state.StorageSettings;

/**
 * What entering a settings tab reads again. The current model and the stored choices are read on every entry, not
 * once, so a change made meanwhile (a model chosen on Providers, a setting changed from the Export screen) shows.
 */
@Slf4j
final class SettingsTabEntries {

    private static final String MODELS_TAB = "settings-tab-models";
    private static final String AUTOMATION_TAB = "settings-tab-automation";
    private static final String STORAGE_TAB = "settings-tab-storage";

    private final ModelForm models;
    private final AutomationSettings automation;
    private final StorageSettings storage;
    private final DetailedLogSwitch detailedLog;
    private final DiagnosticActions diagnostics;

    @Inject
    SettingsTabEntries(
            final ModelForm models,
            final AutomationSettings automation,
            final StorageSettings storage,
            final DetailedLogSwitch detailedLog,
            final DiagnosticActions diagnostics) {
        this.models = Objects.requireNonNull(models, "models");
        this.automation = Objects.requireNonNull(automation, "automation");
        this.storage = Objects.requireNonNull(storage, "storage");
        this.detailedLog = Objects.requireNonNull(detailedLog, "detailedLog");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    /** Reads what the tab with {@code tabId} shows; a tab with nothing stored reads nothing. */
    void entered(final String tabId) {
        switch (Objects.requireNonNull(tabId, "tabId")) {
            case MODELS_TAB -> {
                log.debug("models tab opened: following the current model");
                models.followCurrent();
            }
            case AUTOMATION_TAB -> {
                log.debug("automation tab opened: reading the stored choices");
                automation.load();
            }
            case STORAGE_TAB -> {
                log.debug("storage tab opened: reading the saved work and the log marker");
                diagnostics.clearStatus();
                storage.load();
                detailedLog.load();
            }
            default -> log.debug("tab {} reads nothing on entry", tabId);
        }
    }
}
