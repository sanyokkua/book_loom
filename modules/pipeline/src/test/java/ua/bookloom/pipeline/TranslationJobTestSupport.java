package ua.bookloom.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.CallLedger;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.LexiconRepository;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.persistence.PromptFrameRepository;
import ua.bookloom.api.persistence.RunRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.persistence.SummaryRepository;
import ua.bookloom.api.persistence.TmRepository;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.Paused;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.project.AlsoTranslate;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.SegmentCounts;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.batch.BatchDrafter;
import ua.bookloom.pipeline.checks.WordValidator;
import ua.bookloom.pipeline.heal.QualityLoop;
import ua.bookloom.pipeline.project.OpenProjects;
import ua.bookloom.pipeline.project.ProjectServiceImpl;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.run.RunStores;

/** Shared real-document and controlled-model setup for job acceptance tests. */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TranslationJobTestSupport {

    private static final long WAIT_SECONDS = 5;
    static final SentenceSplitter SPLITTER =
            Guice.createInjector(new DocumentModule()).getInstance(SentenceSplitter.class);
    private static final ConcurrentLinkedQueue<ExecutorService> EXECUTORS = new ConcurrentLinkedQueue<>();

    /** A book imported through a real {@code ProjectServiceImpl}, with the deferral and the (unread) lexicon store. */
    record TestProject(
            String id,
            RunStores stores,
            DocumentPort documents,
            DeferralRepository deferrals,
            LexiconRepository lexicon) {}

    static TestProject project(final Path book, final BookBrief brief) {
        return project(UnaryOperator.identity(), book, brief);
    }

    /** Imports through the injector's own document port, wrapped by {@code decorate} for the job. */
    static TestProject project(final UnaryOperator<DocumentPort> decorate, final Path book, final BookBrief brief) {
        return project(
                Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule()), decorate, book, brief);
    }

    /** Imports through the given injector, so a test can reach other services over the same stores. */
    static TestProject project(
            final Injector injector,
            final UnaryOperator<DocumentPort> decorate,
            final Path book,
            final BookBrief brief) {
        final DocumentPort documents = decorate.apply(injector.getInstance(DocumentPort.class));
        final RunStores stores = new RunStores(
                injector.getInstance(ProjectRepository.class),
                injector.getInstance(SegmentRepository.class),
                injector.getInstance(CheckpointPort.class),
                injector.getInstance(OpenProjects.class),
                injector.getInstance(RunRepository.class),
                injector.getInstance(GlossaryRepository.class),
                injector.getInstance(TmRepository.class),
                injector.getInstance(SummaryRepository.class),
                injector.getInstance(PromptFrameRepository.class));
        final ProjectServiceImpl service = ProjectServices.service(
                injector, documents, stores.projects(), stores.segments(), stores.openProjects());
        final Result<ImportedBook> importResult = service.create(book);
        final ImportedBook imported =
                Objects.requireNonNull(importResult.data(), () -> "imported book: " + importResult.error());
        final String id = Objects.requireNonNull(imported.projectId(), "project id");
        service.updateBrief(id, brief);
        final LexiconRepository lexicon = injector.getInstance(LexiconRepository.class);
        return new TestProject(id, stores, documents, injector.getInstance(DeferralRepository.class), lexicon);
    }

    /** The brief the job tests run with: the Fast dial and the given languages, everything else at its default. */
    static BookBrief brief(@Nullable final String sourceLanguage, @Nullable final String targetLanguage) {
        final BookBrief defaults = BookBrief.defaults(sourceLanguage);
        return new BookBrief(
                sourceLanguage,
                targetLanguage,
                defaults.genre(),
                defaults.register(),
                defaults.voiceEra(),
                defaults.audience(),
                defaults.names(),
                defaults.foreignPassages(),
                defaults.footnotes(),
                defaults.units(),
                defaults.balance(),
                defaults.alsoTranslate(),
                QualityDial.FAST);
    }

    /** The job-test brief on another dial. */
    static BookBrief brief(
            @Nullable final String sourceLanguage, @Nullable final String targetLanguage, final QualityDial dial) {
        final BookBrief fast = brief(sourceLanguage, targetLanguage);
        return new BookBrief(
                fast.sourceLanguage(),
                fast.targetLanguage(),
                fast.genre(),
                fast.register(),
                fast.voiceEra(),
                fast.audience(),
                fast.names(),
                fast.foreignPassages(),
                fast.footnotes(),
                fast.units(),
                fast.balance(),
                fast.alsoTranslate(),
                dial);
    }

    /**
     * The job-test brief with the book's metadata and navigation labels left untranslated, so a test that scripts one
     * reply per body segment of an EPUB never has an auxiliary segment ask for one.
     */
    static BookBrief epubBrief() {
        final BookBrief fast = brief("en", "uk");
        return new BookBrief(
                fast.sourceLanguage(),
                fast.targetLanguage(),
                fast.genre(),
                fast.register(),
                fast.voiceEra(),
                fast.audience(),
                fast.names(),
                fast.foreignPassages(),
                fast.footnotes(),
                fast.units(),
                fast.balance(),
                new AlsoTranslate(
                        false,
                        fast.alsoTranslate().altText(),
                        false,
                        fast.alsoTranslate().frontmatter()),
                fast.dial());
    }

    /** The job-test brief with the given "Also translate" switches. */
    static BookBrief briefWith(final AlsoTranslate alsoTranslate) {
        final BookBrief fast = brief("en", "uk");
        return new BookBrief(
                fast.sourceLanguage(),
                fast.targetLanguage(),
                fast.genre(),
                fast.register(),
                fast.voiceEra(),
                fast.audience(),
                fast.names(),
                fast.foreignPassages(),
                fast.footnotes(),
                fast.units(),
                fast.balance(),
                alsoTranslate,
                fast.dial());
    }

    static BookBrief withTarget(final BookBrief brief, final String targetLanguage) {
        return brief.withLanguages(brief.sourceLanguage(), targetLanguage);
    }

    /** The model id every test job is started with, which its run record keeps. */
    static final String MODEL_NAME = "scripted-model";

    static TranslationJobImpl job(final TestProject project, final ChatModel model) {
        return job(project, project.id(), model);
    }

    /** A job asked to run a project id that may not be the imported one. */
    static TranslationJobImpl job(final TestProject project, final String projectId, final ChatModel model) {
        return job(project, projectId, model, ReviewMode.UNATTENDED);
    }

    static TranslationJobImpl job(final TestProject project, final ChatModel model, final ReviewMode mode) {
        return job(project, project.id(), model, mode);
    }

    private static TranslationJobImpl job(
            final TestProject project, final String projectId, final ChatModel model, final ReviewMode mode) {
        return new TranslationJobImpl(
                new RunRequest(projectId, mode, null, MODEL_NAME, new ModelSelection("scripted-provider", MODEL_NAME)),
                new JobTools(project.documents(), model, new ObjectMapper(), new PromptTemplates()),
                project.stores(),
                new RunChecks(qualityLoop(), SPLITTER, ProofreadFixture.over(project), WordValidator.none()),
                new RunPacing(
                        Clock.systemUTC(),
                        new UuidIdSource(),
                        RecoveryTimer.REAL,
                        RunTicks.DAEMON,
                        BatchDrafter.NO_BATCHING),
                new RunLogFacts(CallLedger.none(), "unknown"));
    }

    /** The real quality loop over the real judge and self-heal calls, as Guice builds it for a run. */
    static QualityLoop qualityLoop() {
        return Guice.createInjector().getInstance(QualityLoop.class);
    }

    static TranslationJobImpl job(final Path source, final ChatModel model) {
        return job(project(source, brief("en", "uk")), model);
    }

    static TranslationJobImpl job(
            final UnaryOperator<DocumentPort> decorate, final Path source, final ChatModel model) {
        return job(project(decorate, source, brief("en", "uk")), model);
    }

    static SegmentCounts counts(final TestProject project) {
        return Objects.requireNonNull(
                project.stores()
                        .segments()
                        .countsByStatus(project.id(), new AlsoTranslate(false, false, false, false).keptKinds())
                        .data(),
                "counts");
    }

    static SegmentRecord stored(final TestProject project, final String segmentId) {
        return Objects.requireNonNull(
                        project.stores()
                                .segments()
                                .find(project.id(), segmentId)
                                .data(),
                        "find result")
                .orElseThrow();
    }

    static ScriptedChatModel replies(final String... content) {
        final ScriptedChatModel model = new ScriptedChatModel();
        for (final String reply : content) {
            model.answer(Result.ok(new ChatResponse(targetReply(reply), FinishReason.STOP)));
        }
        return model;
    }

    /**
     * A Balanced run's answers for one segment that earns the one repair: the draft, the reviewer's answer of no edit
     * when it reads the chunk, and the repair. Fast makes no repair, so a test of the repair runs at Balanced.
     */
    static ScriptedChatModel draftThenRepair(final String draft, final String repair) {
        return replies(draft).answerTo(ChunkRunFixtures.REPAIR, ChunkRunFixtures.target(repair));
    }

    /**
     * A reply cut off by the length limit, which the run flags as {@code validation} without a repair call; script it
     * twice, because a cut single draft is asked once more.
     */
    static Result<ChatResponse> cutOffReply() {
        return Result.ok(new ChatResponse("{\"items\":[{\"id\":\"1\",\"target\":\"HE OPEN", FinishReason.LENGTH));
    }

    /** A translate-family reply of one item; see {@link TestReplies#targetReply(String)}. */
    static String targetReply(final String target) {
        return TestReplies.targetReply(target);
    }

    static JobReport report(final Result<JobReport> result) {
        return java.util.Objects.requireNonNull(result.data(), "job report");
    }

    static ExecutorService executor() {
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        EXECUTORS.add(executor);
        return executor;
    }

    static <T> T await(final Future<T> future) {
        try {
            return future.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException cause) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted waiting for translation job", cause);
        } catch (Exception cause) {
            future.cancel(true);
            throw new AssertionError("timed out waiting for translation job", cause);
        }
    }

    static void await(final CountDownLatch latch) {
        awaitIgnoringInterrupt(latch, "a test signal");
    }

    static JobEvent await(final LinkedBlockingQueue<JobEvent> events) {
        try {
            final JobEvent event = events.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            return java.util.Objects.requireNonNull(event, "expected job event");
        } catch (InterruptedException cause) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted waiting for job event", cause);
        }
    }

    static Paused awaitPaused(final LinkedBlockingQueue<Paused> pauses) {
        try {
            final Paused pause = pauses.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            return java.util.Objects.requireNonNull(pause, "expected pause event");
        } catch (InterruptedException cause) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted waiting for pause event", cause);
        }
    }

    static void capturePaused(final LinkedBlockingQueue<Paused> pauses, final JobEvent event) {
        if (event instanceof Paused pause) {
            pauses.add(pause);
        }
    }

    static void shutdown(final ExecutorService executor) {
        EXECUTORS.remove(executor);
        executor.shutdownNow();
        awaitTermination(executor);
    }

    static void shutdownAll() {
        while (!EXECUTORS.isEmpty()) {
            shutdown(java.util.Objects.requireNonNull(EXECUTORS.poll(), "executor"));
        }
    }

    private static void awaitTermination(final ExecutorService executor) {
        try {
            if (!executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new AssertionError("translation job executor did not terminate");
            }
        } catch (InterruptedException cause) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while terminating translation job executor", cause);
        }
    }

    /**
     * Waits like a provider that does not honour an interrupt: the call keeps waiting and returns its answer, which
     * is what the boundary tests need, because they prove what the job does with an answer that arrives anyway.
     */
    static void awaitIgnoringInterrupt(final CountDownLatch latch, final String what) {
        boolean interrupted = false;
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        try {
            while (latch.getCount() > 0) {
                final long left = deadline - System.nanoTime();
                if (left <= 0) {
                    throw new AssertionError("timed out waiting for " + what);
                }
                try {
                    latch.await(left, TimeUnit.NANOSECONDS);
                } catch (InterruptedException _) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
