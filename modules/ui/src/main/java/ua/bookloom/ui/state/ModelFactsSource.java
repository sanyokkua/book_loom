package ua.bookloom.ui.state;

import com.google.inject.Inject;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.WeakInvalidationListener;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ModelCapabilities;
import ua.bookloom.api.llm.ModelReport;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.ProbeVerdicts;
import ua.bookloom.api.llm.RefusedSetting;
import ua.bookloom.api.persistence.ModelSettingsRepository;
import ua.bookloom.ui.BackgroundExecutor;
import ua.bookloom.ui.IoExecutor;

/**
 * What the program says about one model, for whoever shows it: the stored Advanced features verdicts and refusals
 * first, then the report of the model's server. Each place that describes a model holds its own instance (the Models
 * tab's form, the provider form's picker), so one tab never moves the other's facts.
 *
 * <p>FX thread only. The server is asked only from {@link #follow}, which a caller makes when a model is chosen or
 * committed, never per typed key (offline rule). An answer for a model followed before the latest one is dropped.
 */
@Slf4j
public final class ModelFactsSource {

    private final ModelSettingsRepository store;
    private final ModelCapabilities capabilities;
    private final ModelQuantChips quantChips;
    private final StructuredAnswers structured;
    private final ExecutorService background;
    private final ExecutorService io;
    private final ReadOnlyObjectWrapper<@Nullable ModelSelection> followed = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<ModelFacts> facts = new ReadOnlyObjectWrapper<>(ModelFacts.NONE);
    private final ObservableList<RefusedSetting> refused = FXCollections.observableArrayList();
    private final ObservableList<RefusedSetting> refusedView = FXCollections.unmodifiableObservableList(refused);
    // The session answers outlive this source and hold their listener weakly; this field keeps it alive.
    private final InvalidationListener onStructured = observed -> followStructured();

    // Counts the models followed; an answer that arrives after another was followed is dropped. FX thread only.
    private long epoch;

    /**
     * Creates a source that follows no model yet.
     *
     * @param sources the per-model settings, what the providers say about a model, whether it answered in the
     *     structured form this session, and where a reported quant is published for the pickers' chips
     * @param background the executor the store is read on, never the FX thread
     * @param io the executor the model's server is asked on
     */
    @Inject
    public ModelFactsSource(
            final ModelSources sources,
            @BackgroundExecutor final ExecutorService background,
            @IoExecutor final ExecutorService io) {
        this.store = Objects.requireNonNull(sources, "sources").store();
        this.capabilities = sources.capabilities();
        this.quantChips = sources.quantChips();
        this.structured = sources.structured();
        this.background = Objects.requireNonNull(background, "background");
        this.io = Objects.requireNonNull(io, "io");
        structured.revision().addListener(new WeakInvalidationListener(onStructured));
    }

    /**
     * Describes another model. Following the model already followed changes nothing; null clears the facts and asks
     * nothing. Returns at once; the stored verdicts and the server's report arrive on the FX thread.
     *
     * @param chosen a saved provider and the model on it, or null for none
     */
    public void follow(final @Nullable ModelSelection chosen) {
        if (Objects.equals(chosen, followed.get())) {
            log.debug("facts already follow {}", chosen == null ? "no model" : chosen.modelId());
            return;
        }
        final long mine = ++epoch;
        followed.set(chosen);
        refused.clear();
        if (chosen == null) {
            log.debug("facts follow no model, reading #{}", mine);
            facts.set(ModelFacts.NONE);
            return;
        }
        log.debug("reading the facts of {} of {}, reading #{}", chosen.modelId(), chosen.providerId(), mine);
        facts.set(new ModelFacts(null, null, null, List.of(), ProbeVerdicts.none(), structuredOf(chosen), true, null));
        submit(background, () -> loadStored(chosen, mine), chosen, mine);
    }

    // A refused task (the executor shut down) still ends the loading, with no facts.
    private void submit(
            final ExecutorService executor, final Runnable task, final ModelSelection chosen, final long mine) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException rejected) {
            log.warn("the facts of model {} could not be read: the task was refused", chosen.modelId(), rejected);
            reported(chosen, mine, ModelReport.windowsOnly(null, null));
        }
    }

    /** What the program says about the followed model; {@link ModelFacts#NONE} while none is followed. */
    public ReadOnlyObjectProperty<ModelFacts> facts() {
        return facts.getReadOnlyProperty();
    }

    /** The model described; null while none is. */
    public ReadOnlyObjectProperty<@Nullable ModelSelection> followed() {
        return followed.getReadOnlyProperty();
    }

    /** The settings the followed model refused, as stored when it was followed; read-only. */
    public ObservableList<RefusedSetting> refused() {
        return refusedView;
    }

    // The form that edits the settings reports an unreadable store; here the verdicts are simply not known.
    private void loadStored(final ModelSelection chosen, final long mine) {
        @Nullable ModelSettings settings = null;
        try {
            final Result<Optional<ModelSettings>> found = store.find(chosen.providerId(), chosen.modelId());
            settings = found.isOk() ? Objects.requireNonNull(found.data()).orElse(null) : null;
            log.debug(
                    "stored settings of {} read: found {}, failed {}",
                    chosen.modelId(),
                    settings != null,
                    found.isErr());
        } catch (RuntimeException thrown) {
            log.warn(
                    "reading the stored settings of model {} threw; its verdicts are not known",
                    chosen.modelId(),
                    thrown);
        }
        final @Nullable ModelSettings read = settings;
        Platform.runLater(() -> stored(chosen, mine, read));
    }

    private void stored(final ModelSelection chosen, final long mine, final @Nullable ModelSettings settings) {
        if (mine != epoch) {
            log.debug("stored facts #{} of {} dropped: the latest is #{}", mine, chosen.modelId(), epoch);
            return;
        }
        if (settings != null) {
            refused.setAll(settings.refused());
            facts.set(facts.get().withVerdicts(settings.probeVerdicts()));
        }
        submit(io, () -> askReport(chosen, mine), chosen, mine);
    }

    private void askReport(final ModelSelection chosen, final long mine) {
        ModelReport report = ModelReport.windowsOnly(null, null);
        try {
            final Result<ModelReport> asked = capabilities.report(chosen);
            if (asked.isOk()) {
                report = Objects.requireNonNull(asked.data());
            }
            quantChips.publishFacts(chosen, report.quantAdvice());
        } catch (RuntimeException thrown) {
            log.warn("asking the server about model {} threw; it is described with no facts", chosen.modelId(), thrown);
        }
        final ModelReport answered = report;
        Platform.runLater(() -> reported(chosen, mine, answered));
    }

    private void reported(final ModelSelection chosen, final long mine, final ModelReport report) {
        if (mine != epoch) {
            log.debug("report #{} of {} dropped: the latest is #{}", mine, chosen.modelId(), epoch);
            return;
        }
        facts.set(new ModelFacts(
                report.contextLength(),
                report.loadedContext(),
                report.verdict(),
                report.warnings(),
                facts.get().verdicts(),
                structuredOf(chosen),
                false,
                report.thinking()));
        log.debug(
                "model {} reported: context {}, loaded {}, verdict {}, warnings {}, thinking {}",
                chosen.modelId(),
                report.contextLength(),
                report.loadedContext(),
                report.verdict(),
                report.warnings().size(),
                report.thinking().kind());
    }

    private void followStructured() {
        final @Nullable ModelSelection chosen = followed.get();
        if (chosen != null) {
            facts.set(facts.get().withStructured(structuredOf(chosen)));
        }
    }

    private @Nullable Boolean structuredOf(final ModelSelection chosen) {
        return structured.lookup(chosen.providerId(), chosen.modelId()).orElse(null);
    }
}
