package ua.bookloom.ui.screen;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.ui.Navigator;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.BookBriefViewModel;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * The Quality vs speed card: the dial, the line that says the AI model chooses it while the brief leaves it to the
 * model, a hint naming what the chosen position turns on, and the model the run will use
 * with a link to the settings where it is changed. The row carries no readiness badge, because no verification result
 * is kept between checks.
 */
@Slf4j
final class BriefQualityCard {

    private static final double ROW_SPACING = 8;

    private final Messages messages;
    private final SettingsViewModel settings;
    private final BriefChoice<QualityDial> dial;
    private final QualityWords quality;
    private final Label hint = new Label();
    private final Label same = new Label();
    private final Label byModel = new Label();
    private final BooleanBinding anyDecided;
    private QualityDial shown = QualityDial.BALANCED;
    private boolean shownByModel;
    private final Label model = new Label();
    private final Node node;
    // The settings are held by the view model, which outlives this card; the listeners reach it through weak
    // references.
    private final ChangeListener<Object> onSettings = (observed, was, now) -> showModel();
    private final ChangeListener<Boolean> onDecided = (observed, was, now) -> showByModel();

    BriefQualityCard(final BriefParts parts) {
        final BookBriefViewModel viewModel = parts.viewModel();
        this.messages = parts.messages();
        this.settings = parts.settings();
        this.quality = parts.quality();
        this.dial = new BriefChoice<>(
                "brief-quality",
                messages,
                List.of(
                        new BriefChoice.Option<>(QualityDial.FAST, MessageKey.BRIEF_QUALITY_FAST),
                        new BriefChoice.Option<>(QualityDial.BALANCED, MessageKey.BRIEF_QUALITY_BALANCED),
                        new BriefChoice.Option<>(QualityDial.MAX, MessageKey.BRIEF_QUALITY_MAX)),
                viewModel::setDial);
        Tips.install(messages, dial.node(), MessageKey.BRIEF_CARD_QUALITY_TIP);
        hint.setId("brief-quality-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        same.setId("brief-quality-same");
        same.getStyleClass().add("hint");
        same.setWrapText(true);
        same.setText(messages.get(MessageKey.SETTINGS_GENERATION_QUALITY_SAME));
        anyDecided = parts.lock().anyDecided();
        followByModel();
        model.setId("brief-model");
        settings.model().addListener(new WeakChangeListener<>(onSettings));
        settings.selectedProviderId().addListener(new WeakChangeListener<>(onSettings));
        showModel();
        this.node = card(parts);
    }

    private Node card(final BriefParts parts) {
        return BriefCards.card(
                "brief-quality-card",
                messages,
                MessageKey.BRIEF_CARD_QUALITY,
                dial.node(),
                byModel,
                hint,
                same,
                new BriefEstimateLines(messages, parts.estimate()).node(),
                new StartAdviceLines(parts.advice(), messages, parts.names()).node(),
                modelRow(parts.navigator()));
    }

    Node node() {
        return node;
    }

    void show(final BookBrief brief) {
        dial.show(brief.dial());
        shown = brief.dial();
        shownByModel = brief.dialByModel();
        showHint();
        showByModel();
    }

    private Node modelRow(final Navigator navigator) {
        final Label name = new Label(messages.get(MessageKey.BRIEF_MODEL_LABEL));
        name.getStyleClass().add("muted");
        final Button change = new Button(messages.get(MessageKey.BRIEF_MODEL_CHANGE));
        change.setId("brief-model-change");
        Tips.install(messages, change, MessageKey.BRIEF_MODEL_CHANGE_TIP);
        change.getStyleClass().add("btn-ghost");
        change.setOnAction(event -> {
            log.debug("the model row's change link pressed: opening the settings on the current provider");
            // The settings show the provider last edited there, which may be another than the run's.
            final String current = settings.selectedProviderId().get();
            if (!current.isEmpty()) {
                settings.editProvider(current);
            }
            navigator.navigate(ViewNames.SETTINGS);
        });
        final Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        final HBox row = new HBox(ROW_SPACING, name, model, spacer, change);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void showHint() {
        hint.setText(quality.hint(shown));
    }

    private void followByModel() {
        byModel.setId("brief-quality-by-model");
        byModel.getStyleClass().add("hint");
        Wrapped.wholeLines(byModel);
        anyDecided.addListener(new WeakChangeListener<>(onDecided));
        showByModel();
    }

    // Until a segment is decided a new start may choose again, so the line names the rule; afterwards, the choice.
    private void showByModel() {
        Visibility.show(byModel, shownByModel);
        if (!shownByModel) {
            return;
        }
        final boolean fixed = anyDecided.get();
        log.debug("quality chosen by the model dial={} fixed={}", shown, fixed);
        byModel.setText(
                fixed
                        ? messages.get(
                                MessageKey.BRIEF_QUALITY_BY_MODEL_CHOSEN,
                                shown.name().toLowerCase(Locale.ROOT))
                        : messages.get(MessageKey.BRIEF_QUALITY_BY_MODEL));
    }

    private void showModel() {
        showHint();
        final Optional<ModelSelection> chosen = settings.selection();
        model.setText(chosen.map(selection -> messages.get(
                        MessageKey.BRIEF_MODEL_VALUE,
                        selection.modelId(),
                        settings.providerName(selection.providerId())))
                .orElseGet(() -> messages.get(MessageKey.BRIEF_MODEL_NONE)));
    }
}
