package ua.bookloom.ui.screen;

import com.google.inject.Inject;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ModelForm;
import ua.bookloom.ui.state.ProviderForm;
import ua.bookloom.ui.state.SettingsViewModel;
import ua.bookloom.ui.state.TechnicalDetails;

/**
 * The Models area of the settings screen: the settings of the current provider's current model under its name, with
 * the pinned footer. A model is chosen on the Providers tab only, so with none chosen the area says so and links there.
 */
@Slf4j
public final class ModelsController {

    private final ModelForm form;
    private final Messages messages;
    private final TechnicalDetails technical;
    private final SettingsViewModel viewModel;
    private final ProviderForm providerForm;
    private final SettingsTabGuard guard;

    @FXML
    private Label title;

    @FXML
    private Label explain;

    @FXML
    private VBox none;

    @FXML
    private Label noneText;

    @FXML
    private Button noneLink;

    @FXML
    private ScrollPane scroll;

    @FXML
    private VBox body;

    @FXML
    private HBox foot;

    @FXML
    private Label dirty;

    @FXML
    private Label saved;

    @FXML
    private Button cancel;

    @FXML
    private Button save;

    /**
     * Receives the collaborators the injector owns.
     *
     * @param form what the current model's form holds and saves
     * @param messages the catalogue the built nodes are worded from
     * @param technical whether the technical names are shown
     * @param viewModel names the current provider, whose form the no-model link opens
     * @param providerForm the Providers form, opened at its model entry by the link
     * @param guard asks before opening another provider's form would drop its typing
     */
    // The FXML loader assigns the labelled fields after construction, which NullAway cannot see.
    @SuppressWarnings("NullAway.Init")
    @Inject
    public ModelsController(
            final ModelForm form,
            final Messages messages,
            final TechnicalDetails technical,
            final SettingsViewModel viewModel,
            final ProviderForm providerForm,
            final SettingsTabGuard guard) {
        this.form = Objects.requireNonNull(form, "form");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.technical = Objects.requireNonNull(technical, "technical");
        this.viewModel = Objects.requireNonNull(viewModel, "viewModel");
        this.providerForm = Objects.requireNonNull(providerForm, "providerForm");
        this.guard = Objects.requireNonNull(guard, "guard");
    }

    @FXML
    void initialize() {
        log.debug("building the models area");
        body.getChildren().setAll(new ModelsFormView(form, messages, technical).node());
        Wrapped.wholeLines(title);
        Wrapped.wholeLines(explain);
        Wrapped.wholeLines(noneText);
        title.textProperty().bind(Bindings.createStringBinding(form::subject, form.selected()));
        bindVisibility();
        bindFooter();
        noneLink.setOnAction(event -> openProviders());
        cancel.setOnAction(event -> form.discard());
        save.setOnAction(event -> form.save(() -> log.debug("model form saved")));
        Tips.install(messages, noneLink, MessageKey.SETTINGS_MODELS_NONE_LINK_TIP);
        Tips.install(messages, cancel, MessageKey.SETTINGS_FORM_CANCEL_TIP);
        Tips.install(messages, save, MessageKey.SETTINGS_MODELS_SAVE_TIP);
    }

    private void bindVisibility() {
        final BooleanBinding chosen = form.selected().isNotNull();
        Visibility.bind(title, chosen);
        Visibility.bind(explain, chosen);
        Visibility.bind(scroll, chosen);
        Visibility.bind(foot, chosen);
        Visibility.bind(none, chosen.not());
    }

    private void bindFooter() {
        Visibility.bind(dirty, form.dirty());
        Visibility.bind(saved, form.justSaved());
        cancel.disableProperty().bind(form.dirty().not());
        save.disableProperty().bind(form.dirty().not().or(form.saving()));
    }

    // The settings screen moves to the Providers tab when its form is asked to show the model entry.
    private void openProviders() {
        final String current = viewModel.selectedProviderId().get();
        final boolean shown = !viewModel.adding().get()
                && current.equals(viewModel.editedProviderId().get());
        log.info("no model chosen: opening the model entry of provider '{}' (its form shown: {})", current, shown);
        if (current.isEmpty() || shown) {
            providerForm.openFoldAt(ProviderForm.Spot.MODEL);
            return;
        }
        guard.guardProvider(() -> {
            viewModel.editProvider(current);
            providerForm.openFoldAt(ProviderForm.Spot.MODEL);
        });
    }
}
