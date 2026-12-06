package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.ExportJob;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.ExportRequest;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobListener;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.SideFile;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.SequenceJobs;
import ua.bookloom.pipeline.SequenceJobs.Prepared;
import ua.bookloom.pipeline.eval.BookRunCounts.Counted;
import ua.bookloom.pipeline.eval.BookRunSummary.BriefChoice;
import ua.bookloom.pipeline.eval.BookRunSummary.Calls;

/**
 * Runs one existing book the way a typical user does in the window, through the production classes over one imported
 * project and one model: a new project with the defaults, the translation job at the dial whose own Prepare stage does
 * the brief suggestion, the names pass and the narrator re-check, and the export written once. It carries the glossary
 * CSV and the quality report.
 */
@Slf4j
final class BookRunner {

    private static final double MS_PER_MINUTE = 60_000.0;
    private static final Set<SideFile> SIDE_FILES = Set.of(SideFile.GLOSSARY_CSV, SideFile.QUALITY_REPORT);

    /**
     * What to run.
     *
     * @param book the book file, in any of the four formats
     * @param outDir an existing directory the exports, the CSV and the report land in
     * @param sourceLanguage the source language tag
     * @param targetLanguage the target language tag
     * @param dial the quality dial of the brief
     * @param window the context window the provider is taken to report, or null for the run's default
     */
    record Options(
            Path book,
            Path outDir,
            String sourceLanguage,
            String targetLanguage,
            QualityDial dial,
            @Nullable Integer window) {

        /** Rejects a missing part. */
        Options {
            Objects.requireNonNull(book, "book");
            Objects.requireNonNull(outDir, "outDir");
            Objects.requireNonNull(sourceLanguage, "sourceLanguage");
            Objects.requireNonNull(targetLanguage, "targetLanguage");
            Objects.requireNonNull(dial, "dial");
        }
    }

    private final Options options;
    private final List<JobEvent> jobEvents = new CopyOnWriteArrayList<>();

    BookRunner(final Options options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    /** The job events of the run, in order. */
    List<JobEvent> jobEvents() {
        return List.copyOf(jobEvents);
    }

    /**
     * Runs the book and writes {@code book-run.json} beside the exports.
     *
     * @param model the model every stage calls
     * @param modelName the model's name, for the report
     * @return what the run decided and measured
     */
    BookRunSummary run(final ChatModel model, final String modelName) {
        return run(model, modelName, prepared -> event -> {});
    }

    /**
     * As {@link #run(ChatModel, String)}, with one more listener of the job's events, built once the book is imported.
     *
     * @param extra makes the listener from the imported project; its events arrive on the job's thread, in order
     * @return what the run decided and measured
     */
    BookRunSummary run(final ChatModel model, final String modelName, final Function<Prepared, JobListener> extra) {
        final Prepared prepared = importBook();
        final StageProbe probe = new StageProbe(model);
        final List<String> errors = new ArrayList<>();
        final Instant started = Instant.now();
        jobEvents.clear();
        final JobState end = translate(prepared, probe, errors, extra.apply(prepared));
        final Optional<Counted> exported = export(prepared, errors);
        final Calls calls = BookRunMeasures.calls(probe.callsSince(0));
        final boolean suggested =
                noteStep("brief suggestion", probe, BookRunMeasures.BRIEF_KINDS, CallKind.BRIEF_SUGGESTION, errors);
        noteStep("names pass", probe, BookRunMeasures.NAMES_KINDS, null, errors);
        final BookRunSummary summary =
                summary(prepared, modelName, suggested, end, calls, started, exported.orElse(null), probe, errors);
        write(summary);
        log.info("Book run end state={} calls={} minutes={} errors={}", end, calls, summary.minutes(), errors);
        return summary;
    }

    private Prepared importBook() {
        log.info(
                "Book run start book={} dial={} source={} target={} window={}",
                options.book().getFileName(),
                options.dial(),
                options.sourceLanguage(),
                options.targetLanguage(),
                options.window());
        final BookBrief initial = BookBrief.defaults(options.sourceLanguage())
                .withLanguages(options.sourceLanguage(), options.targetLanguage())
                .withDial(options.dial());
        return SequenceJobs.importBook(options.book(), initial);
    }

    // A step that made no answered call of its kinds went on with the code's defaults (design D20); the suggestion's
    // own call being answered stands in for its being used, because the job does not report the merge.
    private boolean noteStep(
            final String step,
            final StageProbe probe,
            final Set<CallKind> kinds,
            @Nullable final CallKind suggestion,
            final List<String> errors) {
        final boolean answered = probe.callsSince(0).stream()
                .anyMatch(call -> !call.failed()
                        && call.request().callKind() != null
                        && (suggestion == null
                                ? kinds.contains(call.request().callKind())
                                : call.request().callKind() == suggestion));
        if (!answered) {
            errors.add(step + ": failed");
            log.warn("Book run {} made no answered call", step);
        }
        return answered;
    }

    private Optional<Counted> export(final Prepared prepared, final List<String> errors) {
        log.info("Book run stage: exports");
        final Path destination = exportedBook();
        log.debug("Export to {}", destination);
        final ExportRequest request = new ExportRequest(prepared.projectId(), destination, true, SIDE_FILES);
        final Result<ExportJob> job = SequenceJobs.exportService(prepared).newExport(request);
        WholeBookStages.note("export", job, errors);
        if (job.isErr()) {
            return Optional.empty();
        }
        final Result<ExportReport> done =
                Objects.requireNonNull(job.data(), "job").run();
        WholeBookStages.note("export", done, errors);
        return done.isErr() ? Optional.empty() : Optional.of(counts(prepared, Objects.requireNonNull(done.data())));
    }

    /** The exported book, named after the source and the target language, which is the book a panel reads its targets from. */
    Path exportedBook() {
        return options.outDir().resolve(stem() + "." + options.targetLanguage() + "." + extension());
    }

    private Counted counts(final Prepared prepared, final ExportReport report) {
        final DocumentPort documents =
                Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);
        return BookRunCounts.written(
                documents,
                options.book(),
                report.destination(),
                report,
                options.sourceLanguage(),
                options.targetLanguage(),
                SequenceJobs.storedBrief(prepared).narrator());
    }

    private JobState translate(
            final Prepared prepared, final StageProbe probe, final List<String> errors, final JobListener extra) {
        log.info("Book run stage: prepare and translation");
        final JobListener own = BookRunMeasures.runEvents(jobEvents);
        return WholeBookStages.prepareAndTranslate(prepared, probe, options.window(), errors, event -> {
            own.onEvent(event);
            extra.onEvent(event);
        });
    }

    private BookRunSummary summary(
            final Prepared prepared,
            final String modelName,
            final boolean suggested,
            final JobState end,
            final Calls calls,
            final Instant started,
            final @Nullable Counted exported,
            final StageProbe probe,
            final List<String> errors) {
        final List<SegmentRecord> records = records(prepared);
        final List<String> sourceLanguageIds = exported == null ? List.of() : exported.sourceLanguageIds();
        return new BookRunSummary(
                options.book().getFileName().toString(),
                modelName,
                options.dial().name(),
                choice(SequenceJobs.storedBrief(prepared), suggested),
                end.name(),
                calls,
                BookRunSummary.PREPARATION_RUN,
                Math.round(minutesSince(started) * 100) / 100.0,
                records.size(),
                (int) records.stream()
                        .filter(r -> r.status() == SegmentStatus.FLAGGED)
                        .count(),
                BookRunCounts.characters(glossary(prepared)),
                exported == null ? null : exported.written(),
                BookRunMeasures.byKind(probe.callsSince(0)),
                sourceLanguageIds.size(),
                sourceLanguageIds,
                BookRunMeasures.proofreadReasons(prepared),
                BookRunMeasures.proofread(jobEvents, probe.callsSince(0)),
                BookRunMeasures.drafts(records),
                errors);
    }

    private static List<SegmentRecord> records(final Prepared prepared) {
        return Objects.requireNonNull(
                prepared.stores().segments().all(prepared.projectId()).data());
    }

    private static double minutesSince(final Instant started) {
        return Duration.between(started, Instant.now()).toMillis() / MS_PER_MINUTE;
    }

    private static List<GlossaryEntry> glossary(final Prepared prepared) {
        return Objects.requireNonNull(
                prepared.stores().glossary().all(prepared.projectId()).data());
    }

    private BriefChoice choice(final BookBrief brief, final boolean suggested) {
        return new BriefChoice(
                suggested,
                options.sourceLanguage(),
                options.targetLanguage(),
                brief.genre(),
                brief.register().name(),
                brief.voiceEra(),
                brief.audience(),
                brief.names().name(),
                brief.narrator().person().name(),
                brief.narrator().gender().name(),
                brief.narrator().genderOrigin().name());
    }

    private void write(final BookRunSummary summary) {
        try {
            new ObjectMapper()
                    .writerWithDefaultPrettyPrinter()
                    .writeValue(options.outDir().resolve(BookRunSummary.FILE).toFile(), summary);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // The book's name without its format ending, so "a.b.fb2.zip" becomes "a.b".
    private String stem() {
        final String name = options.book().getFileName().toString();
        return name.substring(0, name.length() - extension().length() - 1);
    }

    private String extension() {
        final String name = options.book().getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".fb2.zip") ? "fb2.zip" : name.substring(name.lastIndexOf('.') + 1);
    }
}
