package ua.bookloom.ui.screen;

import java.util.List;
import java.util.Objects;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.WeakChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.WeakListChangeListener;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.ui.MemorySource;
import ua.bookloom.ui.control.ModelFilterField;
import ua.bookloom.ui.control.RecommendationLine;
import ua.bookloom.ui.control.SearchableCombo;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ModelFactsSource;
import ua.bookloom.ui.state.ModelListing;
import ua.bookloom.ui.state.ModelNameFilter;
import ua.bookloom.ui.state.ModelRecommendation;
import ua.bookloom.ui.state.ProviderDraft;
import ua.bookloom.ui.state.ProviderForm;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * The Model entry with its name filter, refresh button, the hints about the listing and, under them, what BookLoom
 * says about the model: a free-text searchable combo whose text is the view model's typed model. The view model
 * outlives this field, so it is observed through weak listeners held by the fields below, which live exactly as long as
 * the nodes that use them.
 */
@Slf4j
final class ModelField {

    private static final double FACTS_GAP = 6;

    private final SettingsViewModel viewModel;
    private final ProviderForm form;
    private final Messages messages;
    private final MemorySource memory;
    private final SearchableCombo<String> combo = SearchableCombo.freeText(List.of(), id -> id, text -> text);
    private final ModelFilterField filter;
    private final ModelFactsSource facts;
    private final ModelFactsBlock factsBlock;

    private final VBox box = new VBox(6);
    private final ListChangeListener<String> onOffered = change -> showOffered();
    private final ChangeListener<String> onModel = (observed, was, now) -> showModel(now);
    private final ChangeListener<String> onProvider = (observed, was, now) -> providerChanged(now);
    private List<String> offered = List.of();

    // Set while the entry follows a model set from code (a provider opened, a model adopted), so that showing it is
    // not taken for the person settling on it; the facts follow that model once, from showModel. FX thread only.
    private boolean following;

    ModelField(
            final SettingsViewModel viewModel,
            final ProviderParts parts,
            final Messages messages,
            final MemorySource memory) {
        this.viewModel = Objects.requireNonNull(viewModel, "viewModel");
        this.form = Objects.requireNonNull(parts, "parts").form();
        this.facts = parts.facts();
        this.factsBlock = new ModelFactsBlock(facts, parts.advice(), viewModel, messages);
        this.messages = Objects.requireNonNull(messages, "messages");
        this.memory = Objects.requireNonNull(memory, "memory");
        this.filter = new ModelFilterField(
                messages, "settings-model-filter", "settings-model-filter-none", this::onFilterTyped, this::openList);
        build();
    }

    VBox node() {
        return box;
    }

    SearchableCombo<String> combo() {
        return combo;
    }

    /** Puts the caret in the entry. */
    void focus() {
        combo.getEditor().requestFocus();
    }

    /** Lists the models again when the person added or removed names of their own. */
    void showChoices() {
        if (!form.modelChoices().equals(offered)) {
            showOffered();
        }
    }

    private void build() {
        final ModelListing listing = viewModel.modelListing();
        configureCombo(listing);
        showOffered();
        showModel(viewModel.draftModel().get());
        combo.getEditor().textProperty().addListener((observed, was, now) -> onEntryTyped(now));
        combo.committedProperty().addListener((observed, was, now) -> onCommitted(now));
        viewModel.draftModel().addListener(new WeakChangeListener<>(onModel));
        listing.offered().addListener(new WeakListChangeListener<>(onOffered));
        viewModel.editedProviderId().addListener(new WeakChangeListener<>(onProvider));
        box.getChildren().addAll(filter.node(), entryRow());
        box.getChildren()
                .addAll(
                        hint(
                                "settings-model-listing",
                                messages.get(MessageKey.SETTINGS_MODEL_LISTING),
                                listing.listing()),
                        hint(
                                "settings-model-nolist",
                                messages.get(MessageKey.SETTINGS_MODEL_NO_LIST),
                                listing.noListObtained()),
                        refusal(listing),
                        Wrapped.label(messages.get(MessageKey.SETTINGS_FORM_MODEL_HINT), "hint"));
        addAdvice();
    }

    // The recommendation for this computer, then what BookLoom says about the chosen model.
    private void addAdvice() {
        final ObservableValue<Boolean> forOllama =
                Bindings.createBooleanBinding(() -> isOllama(form.draft().get()), form.draft());
        RecommendationLine.nodes(messages, memory, "settings-model").forEach(line -> {
            Visibility.bind(line, forOllama);
            box.getChildren().add(line);
        });
        // Twice the gap between the hints, so the facts about the chosen model read as their own group.
        VBox.setMargin(factsBlock.node(), new Insets(FACTS_GAP, 0, 0, 0));
        box.getChildren().add(factsBlock.node());
    }

    private static boolean isOllama(final ProviderDraft draft) {
        return ModelRecommendation.isOllamaServer(draft.kind(), draft.engine().effective());
    }

    private void configureCombo(final ModelListing listing) {
        combo.setId("settings-model");
        combo.setPromptText(messages.get(MessageKey.SETTINGS_MODEL_NOT_CHOSEN));
        combo.getStyleClass().add("w-model");
        combo.setAccessibleText(messages.get(MessageKey.SETTINGS_FORM_MODEL));
        Tips.install(messages, combo, MessageKey.SETTINGS_FORM_MODEL_TIP);
        combo.setRowFactory(() -> new ModelChoiceCell(
                listing,
                viewModel.quantChips(),
                () -> viewModel.editedProviderId().get(),
                messages));
    }

    private HBox entryRow() {
        final Button refresh = new Button(messages.get(MessageKey.SETTINGS_FORM_MODEL_REFRESH));
        refresh.setId("settings-model-refresh");
        refresh.getStyleClass().add("btn-secondary");
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        Tips.install(messages, refresh, MessageKey.SETTINGS_FORM_MODEL_REFRESH_TIP);
        // The button shows only an arrow; a screen reader reads what it does instead.
        refresh.setAccessibleText(messages.get(MessageKey.SETTINGS_FORM_MODEL_REFRESH_TIP));
        refresh.setOnAction(event -> viewModel.refreshModels());
        HBox.setHgrow(combo, Priority.SOMETIMES);
        return new HBox(8, combo, refresh);
    }

    private Label refusal(final ModelListing listing) {
        final Label refusal = new Label();
        refusal.setId("settings-model-refusal");
        refusal.getStyleClass().add("hint");
        refusal.setWrapText(true);
        refusal.textProperty().bind(listing.refusal());
        Visibility.bind(
                refusal,
                Bindings.createBooleanBinding(() -> !listing.refusal().get().isEmpty(), listing.refusal()));
        return refusal;
    }

    private static Label hint(final String id, final String text, final ObservableBooleanValue shown) {
        final Label label = Wrapped.label(text, "hint");
        label.setId(id);
        Visibility.bind(label, shown);
        return label;
    }

    // Every key counts at once, so the check is enabled by typing alone; nothing is asked of the server here.
    private void onEntryTyped(final String text) {
        log.trace("model entry now holds '{}'", text);
        viewModel.setModelText(text);
    }

    // The combo writes its editor before it reports the commit, so the draft already matches the entry here.
    private void onCommitted(final @Nullable String value) {
        if (following) {
            log.debug("model entry follows a model set from code; nothing is read");
            return;
        }
        final String model = value == null ? "" : value;
        log.debug("model entry committed ({} characters)", model.length());
        viewModel.setModelText(model);
        viewModel.commitModel();
        followFacts(model);
    }

    // The filter only changes which names are listed; the entry, the committed name and the draft stay as they are.
    private boolean onFilterTyped(final String typed) {
        combo.setExtraFilter(typed.isBlank() ? null : id -> ModelNameFilter.matches(id, id, typed));
        return !combo.getItems().isEmpty();
    }

    // A filter typed for one server's names would hide another's whole list, so it belongs to the provider it was
    // typed for.
    private void providerChanged(final String providerId) {
        if (filter.clear()) {
            log.debug("model filter cleared: provider {} is edited now", providerId);
        }
        followSettled();
    }

    private void openList() {
        combo.requestFocus();
        combo.show();
    }

    // A model set from code (a provider opened, a model adopted) is shown as the committed one; the draft following
    // the entry's own text is already there.
    private void showModel(final String model) {
        if (model.equals(combo.getEditor().getText())) {
            return;
        }
        log.debug("model text of {} character(s) shown in the entry", model.length());
        following = true;
        try {
            combo.select(model.isBlank() ? null : model);
        } finally {
            following = false;
        }
        followSettled();
    }

    // The view model sets a model and its provider one after the other, in either order, so the facts follow once the
    // event is over and both have settled: a model is never paired with the provider left behind.
    private void followSettled() {
        Platform.runLater(() -> followFacts(viewModel.draftModel().get()));
    }

    // Choosing or committing a model of a saved provider reads its facts, which asks its server; typing never does,
    // and a provider being added is asked nothing until it is saved.
    private void followFacts(final String model) {
        final String providerId = viewModel.editedProviderId().get();
        final String chosen = model.strip();
        final boolean saved =
                !viewModel.adding().get() && viewModel.configOf(providerId).isPresent();
        log.debug("model facts: provider '{}' saved {}, model named {}", providerId, saved, !chosen.isEmpty());
        facts.follow(saved && !chosen.isEmpty() ? new ModelSelection(providerId, chosen) : null);
    }

    private void showOffered() {
        final List<String> choices = form.modelChoices();
        log.debug("showing {} model(s) to choose from", choices.size());
        offered = choices;
        combo.setChoices(choices);
        filter.showNone(combo.getItems().isEmpty());
        viewModel.quantChips().fromNames(viewModel.editedProviderId().get(), choices);
    }
}
