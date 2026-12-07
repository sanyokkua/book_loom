package ua.bookloom.ui.screen;

import java.util.Objects;
import java.util.Optional;
import javafx.beans.InvalidationListener;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.ui.control.Visibility;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ModelAdviceSources;
import ua.bookloom.ui.state.ModelEntry;
import ua.bookloom.ui.state.ModelFacts;
import ua.bookloom.ui.state.ModelFactsSource;
import ua.bookloom.ui.state.ModelReportRows;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * Everything BookLoom says about the model a provider's picker holds, as one quiet block under it: the advice lines,
 * the verdict, what the program found out, the structured answers and the date of the model knowledge. Every line is a
 * {@code hint}, so the facts read as one note and none of them looks like a warning. A line with nothing to say leaves
 * the layout; nothing is shown while no model of a saved provider is followed.
 */
@Slf4j
final class ModelFactsBlock {

    private static final String HINT = "hint";

    private final ModelFactsSource source;
    private final SettingsViewModel viewModel;
    private final Messages messages;
    private final ModelReportRows rows;
    private final VBox root = new VBox(4);
    private final Label verdict = line("models-verdict");
    private final Label found = line("models-found");
    private final Label structured = line("models-found-structured");
    // Held here: the advice section's reading is observed weakly and lives as long as this block.
    private final ModelAdviceSection advice;

    ModelFactsBlock(
            final ModelFactsSource source,
            final ModelAdviceSources sources,
            final SettingsViewModel viewModel,
            final Messages messages) {
        this.source = Objects.requireNonNull(source, "source");
        this.viewModel = Objects.requireNonNull(viewModel, "viewModel");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.rows = new ModelReportRows(messages);
        this.advice = new ModelAdviceSection(sources, source.followed(), messages);
        root.setId("settings-model-facts");
        root.getChildren().addAll(advice.node(), verdict, found, structured, advice.foot());
        // The source lives exactly as long as this block (both belong to one settings screen), so plain listeners do.
        final InvalidationListener onFacts = observed -> show();
        source.facts().addListener(onFacts);
        source.refused().addListener(onFacts);
        show();
    }

    VBox node() {
        return root;
    }

    private void show() {
        final ModelFacts facts = source.facts().get();
        final @Nullable ModelSelection chosen = source.followed().get();
        log.debug(
                "model facts shown for {}, loading {}",
                chosen == null ? "no model" : chosen.modelId(),
                facts.loading());
        put(verdict, rows.verdict(facts));
        if (chosen == null) {
            put(found, "");
            put(structured, "");
        } else if (facts.loading()) {
            put(found, messages.get(MessageKey.SETTINGS_MODELS_FOUND_LOADING));
            put(structured, "");
        } else {
            put(
                    found,
                    entryOf(chosen)
                            .map(entry -> messages.get(MessageKey.SETTINGS_MODELS_FOUND, rows.context(entry, facts)))
                            .orElse(""));
            put(structured, String.join("\n", rows.structured(facts, source.refused())));
        }
    }

    // Who sets the window depends on the provider's dialect and engine, as stored.
    private Optional<ModelEntry> entryOf(final ModelSelection chosen) {
        return viewModel
                .configOf(chosen.providerId())
                .map(config -> new ModelEntry(
                        config.id(),
                        viewModel.providerName(config.id()),
                        config.kind(),
                        chosen.modelId(),
                        config.effectiveEngine()));
    }

    private static void put(final Label label, final String text) {
        label.setText(text);
        Visibility.show(label, !text.isEmpty());
    }

    private static Label line(final String id) {
        final Label label = Wrapped.label("", HINT);
        label.setId(id);
        return label;
    }
}
