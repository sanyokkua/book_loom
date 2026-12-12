package ua.bookloom.ui.state;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.pipeline.GlossaryReviewReport;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.NamesPassReport;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.ui.i18n.MessageKey;

/**
 * What the screen shows when a model action of Names &amp; style answers: the rows it changed, the line that words the
 * outcome and the results the dialog lists. Kept apart from {@link GlossaryModelRuns}, which starts, stops and counts
 * the actions. FX thread only.
 */
@Slf4j
final class ModelAnswers {

    /** What the automatic pass did, with the glossary as it left it. */
    record AutoNames(NamesPassReport report, List<GlossaryEntry> glossary) {}

    private final GlossaryModelRuns.Screen screen;
    private final GlossaryCalls calls;

    ModelAnswers(final GlossaryModelRuns.Screen screen, final GlossaryCalls calls) {
        this.screen = Objects.requireNonNull(screen, "screen");
        this.calls = Objects.requireNonNull(calls, "calls");
    }

    // The pass writes the glossary itself, so it is read again before anything is shown. The model's context length
    // is asked here, in the job, off the FX thread. The seconds per call the pass measured are stored on the chosen
    // model whatever its end, since every answered call measured one.
    Result<AutoNames> prepare(
            final String project,
            final @Nullable ModelSelection chosen,
            final ChatModel model,
            final Consumer<JobEvent> progress) {
        final @Nullable Integer detectedContext =
                chosen == null ? null : screen.detection().apply(chosen).orElse(null);
        final long mark = screen.measured().mark();
        final Result<NamesPassReport> ran = screen.namesPass().run(project, model, detectedContext, progress);
        screen.measured().keep(chosen, mark, "names pass");
        return ran.flatMap(report -> screen.glossary().entries(project).map(names -> new AutoNames(report, names)));
    }

    void autoPrepared(final ChangeOperation operation, final AutoNames answer) {
        final NamesPassReport report = answer.report();
        log.info(
                "automatic names: {} calls in {}; {} glossary rows now",
                report.calls(),
                report.elapsed(),
                answer.glossary().size());
        screen.rows().setAll(answer.glossary());
        info(screen.messages().get(MessageKey.NAMES_STYLE_AUTO_DONE, report.calls()));
        screen.changes().names(operation, report.names(), withoutTarget(answer.glossary(), report.untargeted()));
    }

    // The pass names its untargeted terms; the dialog needs their rows to write a typed target into.
    private static List<GlossaryEntry> withoutTarget(final List<GlossaryEntry> glossary, final List<String> terms) {
        final Set<String> wanted = Set.copyOf(terms);
        return glossary.stream().filter(entry -> wanted.contains(entry.term())).toList();
    }

    // Whatever a pass that Stop interrupted stored: the screen shows the glossary as it is, with no results to undo.
    void reloadGlossary(final String project) {
        calls.run("glossary reload", () -> screen.glossary().entries(project), answer -> {
            final List<GlossaryEntry> held = answer.data();
            if (held == null || !project.equals(screen.project().get())) {
                return;
            }
            screen.rows().setAll(held);
            log.debug("reloaded {} glossary rows", held.size());
        });
    }

    void scanned(final ChangeOperation operation, final EntryChanges<GlossaryEntry> changes) {
        log.info("model scan proposed {} entries", changes.added().size());
        changes.added().stream()
                .filter(entry -> GlossaryEdits.indexOf(screen.rows(), entry.id()) < 0)
                .forEach(screen.rows()::add);
        screen.changes().names(operation, changes);
    }

    void reviewed(final ChangeOperation operation, final GlossaryReviewReport report) {
        log.info(
                "model review removed {}, updated {} and suggested targets for {} entries",
                report.removed(),
                report.updated(),
                report.suggested());
        screen.rows().setAll(report.entries());
        info(screen.messages()
                .get(MessageKey.NAMES_STYLE_REVIEWED, report.removed(), report.updated(), report.suggested()));
        screen.changes().names(operation, report.changes());
    }

    void translated(final ChangeOperation operation, final EntryChanges<GlossaryEntry> changes) {
        log.info(
                "model translate suggested targets for {} entries",
                changes.changed().size());
        changes.changed().forEach(change -> {
            final int at = GlossaryEdits.indexOf(screen.rows(), change.after().id());
            if (at >= 0) {
                screen.rows().set(at, change.after());
            }
        });
        info(screen.messages()
                .get(MessageKey.NAMES_STYLE_TRANSLATED, changes.changed().size()));
        screen.changes().names(operation, changes);
    }

    private void info(final String text) {
        screen.notice().set(new GlossaryNotice(GlossaryNotice.Level.INFO, text));
    }
}
