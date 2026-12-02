package ua.bookloom.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.LexiconRepository;
import ua.bookloom.api.pipeline.ExportService;
import ua.bookloom.api.pipeline.GlossaryService;
import ua.bookloom.api.pipeline.JobListener;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.LexiconService;
import ua.bookloom.api.pipeline.NamesPass;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.Project;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.export.ExportServiceImpl;
import ua.bookloom.pipeline.glossary.GlossaryModelScans;
import ua.bookloom.pipeline.glossary.GlossaryServiceImpl;
import ua.bookloom.pipeline.glossary.LexiconReading;
import ua.bookloom.pipeline.glossary.NameServices;
import ua.bookloom.pipeline.glossary.NamesPassImpl;
import ua.bookloom.pipeline.glossary.PreScan;
import ua.bookloom.pipeline.glossary.SuggestTargets;
import ua.bookloom.pipeline.glossary.TermChoice;
import ua.bookloom.pipeline.glossary.TermReview;
import ua.bookloom.pipeline.heal.QualityLoop;
import ua.bookloom.pipeline.index.BookIndex;
import ua.bookloom.pipeline.lexicon.LexiconServiceImpl;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.review.RetryDraft;
import ua.bookloom.pipeline.run.RunStores;

/**
 * The package-private job wiring of the whole-book tests ({@link TranslationJobTestSupport}, {@link BatchedJobs}) made
 * reachable from the eval package, so the sequence eval runs the same job the tests do instead of a second copy of it.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SequenceJobs {

    /** A book imported through the real project service into the in-memory stores, ready to run. */
    public static final class Prepared {

        private final TestProject project;

        private Prepared(final TestProject project) {
            this.project = project;
        }

        /** The stored project's id. */
        public String projectId() {
            return project.id();
        }

        /** The deferrals of the stored project, as the review desk and the Proofread stage read them. */
        public DeferralRepository deferrals() {
            return project.deferrals();
        }

        /** The stores the run reads and writes. */
        public RunStores stores() {
            return project.stores();
        }

        /** The recurring-term store, which the run no longer reads and the lexicon service still does. */
        public LexiconRepository lexicon() {
            return project.lexicon();
        }

        /** The parsed book the run translates. */
        public Document document() {
            return Objects.requireNonNull(project.stores().openProjects().get(project.id()), "open document");
        }

        /** The project's book index, as the glossary and lexicon services read it. */
        public BookIndex index() {
            return Objects.requireNonNull(project.stores().openProjects().index(project.id()), "book index");
        }

        /** The body segments the scans read, in reading order. */
        public List<Segment> story() {
            final List<Segment> all = document().units().stream()
                    .flatMap(unit -> unit.segments().stream())
                    .toList();
            return index().story().stream().map(all::get).toList();
        }
    }

    /** A brief on the given dial and narrator, in the job tests' defaults otherwise. */
    public static BookBrief brief(
            final String source, final String target, final QualityDial dial, final Narrator narrator) {
        return TranslationJobTestSupport.brief(source, target, dial).withNarrator(narrator);
    }

    /** As {@link #brief(String, String, QualityDial, Narrator)} under the given name policy. */
    public static BookBrief brief(
            final String source,
            final String target,
            final QualityDial dial,
            final Narrator narrator,
            final NamePolicy names) {
        final BookBrief base = brief(source, target, dial, narrator);
        return new BookBrief(
                base.sourceLanguage(),
                base.targetLanguage(),
                base.genre(),
                base.register(),
                base.voiceEra(),
                base.audience(),
                names,
                base.foreignPassages(),
                base.footnotes(),
                base.units(),
                base.balance(),
                base.alsoTranslate(),
                base.dial(),
                base.narrator());
    }

    /** Imports {@code book} under {@code brief}. */
    public static Prepared importBook(final Path book, final BookBrief brief) {
        return new Prepared(TranslationJobTestSupport.project(book, brief));
    }

    /** The production export service over the prepared book's own stores, as the Export screen reaches it. */
    public static ExportService exportService(final Prepared prepared) {
        final TestProject project = prepared.project;
        return new ExportServiceImpl(project.stores(), project.documents(), project.deferrals());
    }

    /** The brief stored for the prepared book, as the window shows it. */
    public static BookBrief storedBrief(final Prepared prepared) {
        final Result<Optional<Project>> found = prepared.stores().projects().find(prepared.projectId());
        return Objects.requireNonNull(found.data(), "stored project")
                .orElseThrow()
                .brief();
    }

    /** Stores {@code brief} as the prepared book's brief, as a change in the Book Brief screen does. */
    public static void saveBrief(final Prepared prepared, final BookBrief brief) {
        final Result<Optional<Project>> found = prepared.stores().projects().find(prepared.projectId());
        final Project project =
                Objects.requireNonNull(found.data(), "stored project").orElseThrow();
        final Result<Project> saved = prepared.stores().projects().save(project.withBrief(brief));
        Objects.requireNonNull(saved.data(), () -> "saved brief: " + saved.error());
    }

    /** The review desk's retry over the prepared book's own stores. */
    public static RetryDraft retryDraft(final Prepared prepared) {
        final TestProject project = prepared.project;
        return new RetryDraft(
                project.documents(),
                project.stores().openProjects(),
                project.stores().projects(),
                project.stores().segments(),
                project.stores().glossary(),
                project.stores().promptFrames(),
                project.stores().runs(),
                project.stores().summaries(),
                new PromptTemplates(),
                new ObjectMapper(),
                Guice.createInjector().getInstance(QualityLoop.class),
                Guice.createInjector(new DocumentModule()).getInstance(SentenceSplitter.class),
                () -> ReviewMode.UNATTENDED,
                Clock.systemUTC());
    }

    /**
     * Names &amp; style as the app wires it, over the prepared book's own stores.
     *
     * @param glossary the production glossary service
     * @param lexicon the production lexicon service
     */
    public record Names(GlossaryService glossary, LexiconService lexicon) {}

    /** The glossary and lexicon services over the prepared book's stores (the names eval reaches them from here). */
    public static Names names(final Prepared prepared) {
        final PromptTemplates templates = new PromptTemplates();
        final ObjectMapper mapper = new ObjectMapper();
        final RunStores stores = prepared.stores();
        final SuggestTargets suggest = new SuggestTargets(templates, mapper);
        final TermReview review = new TermReview(templates, mapper, stores.glossary(), suggest);
        final GlossaryModelScans scans = new GlossaryModelScans(
                stores.projects(),
                stores.openProjects(),
                new PreScan(templates, mapper, stores.glossary(), review, suggest),
                review,
                suggest,
                new LexiconReading(templates, mapper, new TermChoice(templates, mapper)),
                Clock.systemUTC());
        return new Names(
                new GlossaryServiceImpl(
                        stores.glossary(),
                        stores.segments(),
                        prepared.project.deferrals(),
                        stores.projects(),
                        stores.openProjects(),
                        scans,
                        stores.summaries()),
                new LexiconServiceImpl(
                        prepared.lexicon(), stores.glossary(), stores.projects(), stores.openProjects(), scans));
    }

    /** The autonomous names pass ("Prepare names automatically") over the prepared book's own stores. */
    public static NamesPass namesPass(final Prepared prepared) {
        final PromptTemplates templates = new PromptTemplates();
        final ObjectMapper mapper = new ObjectMapper();
        final RunStores stores = prepared.stores();
        final SuggestTargets suggest = new SuggestTargets(templates, mapper);
        final TermReview review = new TermReview(templates, mapper, stores.glossary(), suggest);
        return new NamesPassImpl(
                stores,
                prepared.project.deferrals(),
                new NameServices(
                        new PreScan(templates, mapper, stores.glossary(), review, suggest),
                        suggest,
                        new LexiconReading(templates, mapper, new TermChoice(templates, mapper))),
                templates,
                mapper,
                Clock.systemUTC());
    }

    /** Runs the unattended job that drafts every segment alone over the prepared book to its end. */
    public static Result<JobReport> runAlone(final Prepared prepared, final ChatModel model) {
        return TranslationJobTestSupport.job(prepared.project, model).run();
    }

    /**
     * Runs the batched job over the prepared book to its end.
     *
     * @param window the context window the provider reported, or null for the run's default
     */
    public static Result<JobReport> run(
            final Prepared prepared,
            final ChatModel model,
            final ReviewMode mode,
            @Nullable final Integer window,
            final JobListener listener) {
        // The eval's variants reach the run frame and the context builder through the job's templates.
        final TranslationJobImpl job = BatchedJobs.batchedJob(
                prepared.project, model, new RunRequest(prepared.project.id(), mode, window), new PromptTemplates());
        job.subscribe(listener);
        return job.run();
    }
}
