package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.await;
import static ua.bookloom.pipeline.TranslationJobTestSupport.awaitPaused;
import static ua.bookloom.pipeline.TranslationJobTestSupport.capturePaused;
import static ua.bookloom.pipeline.TranslationJobTestSupport.executor;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.llm.TokenUsage;
import ua.bookloom.api.persistence.RunRepository;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.ExportRequest;
import ua.bookloom.api.pipeline.ExportService;
import ua.bookloom.api.pipeline.GlossaryService;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.ModelCallFinished;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.PauseReason;
import ua.bookloom.api.pipeline.Paused;
import ua.bookloom.api.pipeline.ProjectService;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewDesk;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.pipeline.SegmentView;
import ua.bookloom.api.pipeline.SideFile;
import ua.bookloom.api.pipeline.TranslationEngine;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.llm.LlmModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;

/**
 * The whole-book scenario {@link WholeBookPipelineEndToEndTest} checks facet by facet: the real document, persistence
 * and pipeline modules wired as the app wires them, the WireMock-backed model passed to the run, and the four
 * provider answers stubbed in the order the engine asks for them: the first chunk's eight drafts are one batch call.
 *
 * <p>Code-point lengths of each stubbed target against its source (D-3 needs 0.81–1.69 and Cyrillic):
 * {@code Book.md:0} 32/37 = 0.86; {@code Book.md:1} 35/40 = 0.88 and its fix 37/40 = 0.93; {@code Book.md:2} 45/47 =
 * 0.96 in masked form; {@code Book.md:3} to {@code :6} the four filler paragraphs, each inside the band; {@code
 * Book.md:7} 26/26 = 1.00 and the edit 30/26 = 1.15; {@code Book.md:8} 30/35 = 0.86. The second and the eighth segment's drafts hold a
 * Russian letter, which the alphabet check fails outright; the eighth's repair keeps it.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class WholeBookRun {

    // The four filler paragraphs weigh about 190 estimated tokens each and the ninth about 500, so the chunk, which the
    // large tier's current part of 1,000 tokens closes, ends after the eighth paragraph and the ninth opens the next
    // one: only the token budget closes a chunk.
    private static final int FILLER_SENTENCES = 12;
    private static final int LAST_SENTENCES = 32;

    static final String DRAFT_0 = "Двері відчинив Гейл пізно вночі.";
    static final String DRAFT_1 = "Вона пішла з Гейлом до темної залы.";
    static final String DRAFT_3 = "Він пішов з дому вдосвітэ.";
    static final String DRAFT_2 = "Вони чекали на ⟦g0⟧Гейла⟦g1⟧ до самого ранку.";
    static final String FILLER_0 = "Рибалки лагодили свої сіті. " + padUk(FILLER_SENTENCES);
    static final String FILLER_1 = "Діти весело бігли вздовж берега. " + padUk(FILLER_SENTENCES);
    static final String FILLER_2 = "Пекар відчинив свою маленьку крамницю. " + padUk(FILLER_SENTENCES);
    static final String FILLER_3 = "Капітан вивчав стару карту. " + padUk(FILLER_SENTENCES);
    static final String FIX_1 = "Вона пройшла з Гейлом до темної зали.";
    static final String EDIT = "Він вийшов з дому на світанку.";
    static final String DRAFT_4 = "Того вечора дощ так і не вщух. " + padUk(LAST_SENTENCES);

    private static final String SOURCE_3 = "He left the house at dawn.";
    private static final String BOOK = String.join(
            "\n\n",
            "The door was opened by Hale at night.",
            "She walked with Hale into the dark hall.",
            "They waited for *Hale* until the morning.",
            "The fishermen mended their nets. " + padEn(FILLER_SENTENCES),
            "The children ran along the shore. " + padEn(FILLER_SENTENCES),
            "The baker opened his small shop. " + padEn(FILLER_SENTENCES),
            "The captain studied the old map. " + padEn(FILLER_SENTENCES),
            SOURCE_3,
            "The rain did not stop that evening. " + padEn(LAST_SENTENCES));
    // Two drafts of the batch hold a Russian letter, which the alphabet check blocks, so each segment gets its one
    // repair; the first repair answers a clean translation, the second one keeps the letter.
    private static final int PROMPT_TOKENS = 120;
    private static final int COMPLETION_TOKENS = 45;
    private static final long EVAL_NANOS = 1_500_000_000L;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final int SEGMENTS = 9;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** What the scenario left behind, read at the pause and after the export. */
    record BookRun(
            Paused pause,
            int requestsAtPause,
            List<SegmentStatus> statusesAtPause,
            SegmentView edited,
            JobReport report,
            JobState runState,
            List<JobEvent> events,
            List<String> bodies,
            List<GlossaryEntry> glossary,
            List<SegmentView> segments,
            ExportReport exported) {

        SegmentView segment(final String segmentId) {
            return segments.stream()
                    .filter(view -> view.segmentId().equals(segmentId))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no segment " + segmentId));
        }

        /** The kind and segment of every model call the run started, in order. */
        List<String> calls() {
            return events.stream()
                    .filter(ModelCallStarted.class::isInstance)
                    .map(ModelCallStarted.class::cast)
                    .map(started -> started.kind() + " " + started.segmentId())
                    .toList();
        }
    }

    /** The first chunk's eight paragraphs go to the model in one batch, as the scenario describes. */
    private static final int FIRST_BATCH = 8;

    /** An imported project on the real modules, and the services that act on it. */
    record Project(Injector injector, String id) {

        TranslationJob job(final ReviewMode mode, final ChatModel model) {
            return dataOf(injector.getInstance(TranslationEngine.class).newJob(new RunRequest(id, mode), model));
        }

        /** An unattended job whose Prepare stage asks the model, as the window and the command line start one. */
        TranslationJob preparingJob(final ChatModel model) {
            return dataOf(injector.getInstance(TranslationEngine.class)
                    .newJob(new RunRequest(id, ReviewMode.UNATTENDED, null, null, null, true), model));
        }

        ReviewDesk desk() {
            return injector.getInstance(ReviewDesk.class);
        }
    }

    static Project project(final Path book, final QualityDial dial) {
        return project(book, dial, "en", "uk");
    }

    static Project project(
            final Path book, final QualityDial dial, final String sourceLanguage, final String targetLanguage) {
        return imported(book, TranslationJobTestSupport.brief(sourceLanguage, targetLanguage, dial));
    }

    /** A new project as the window makes one: the default brief with only its two languages chosen. */
    static Project autonomousProject(final Path book, final String sourceLanguage, final String targetLanguage) {
        return imported(book, BookBrief.defaults(sourceLanguage).withLanguages(sourceLanguage, targetLanguage));
    }

    private static Project imported(final Path book, final BookBrief brief) {
        final Injector injector = Guice.createInjector(
                new DocumentModule(),
                new LlmModule(),
                new InMemoryPersistenceModule(),
                new PipelineModule(),
                new ReviewModeTestModule());
        final ProjectService projects = injector.getInstance(ProjectService.class);
        final ImportedBook imported = dataOf(projects.create(book));
        final String id = Objects.requireNonNull(imported.projectId(), "project id");
        dataOf(projects.updateBrief(id, brief));
        return new Project(injector, id);
    }

    /** The nine-paragraph book, three of whose paragraphs name Hale mid-sentence, written as {@code Book.md}. */
    static Path book(final Path directory) {
        return TestBooks.markdown(directory.resolve("Book.md"), BOOK);
    }

    /** Runs the whole scenario against a fresh WireMock server speaking {@code kind}. */
    static BookRun run(final ProviderKind kind, final Path directory) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubSequence(replies(provider));
            final Project project = project(book(directory), QualityDial.BALANCED);
            final TranslationJob job = project.job(ReviewMode.ASSISTED, profiled(provider));
            final List<JobEvent> events = new CopyOnWriteArrayList<>();
            final LinkedBlockingQueue<Paused> pauses = recordEvents(job, events);

            final Future<Result<JobReport>> running = executor().submit(job::run);
            final Paused pause = awaitPaused(pauses);
            assertFlaggedPause(pause);
            final int requestsAtPause = provider.chatRequests();
            final List<SegmentStatus> statusesAtPause = statuses(project);
            final SegmentView edited = editTheFlaggedSegment(project);
            job.resume();
            final JobReport ended = report(await(running));
            return new BookRun(
                    pause,
                    requestsAtPause,
                    statusesAtPause,
                    edited,
                    ended,
                    runState(project),
                    List.copyOf(events),
                    provider.chatBodies(),
                    dataOf(project.injector().getInstance(GlossaryService.class).entries(project.id())),
                    segments(project),
                    export(project, directory.resolve("Book.uk.md")));
        }
    }

    private static ChatModel profiled(final WireMockProvider provider) {
        return new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), FIRST_BATCH);
    }

    /** A pause for any other reason would mean the stubbed sequence was disturbed, so say what it was. */
    private static void assertFlaggedPause(final Paused pause) {
        assertThat(pause.reason()).as("pause error: %s", pause.error()).isEqualTo(PauseReason.ON_FLAGGED);
        assertThat(pause.segmentId())
                .as("pause on %s after %s", pause.segmentId(), pause.progress())
                .isEqualTo("Book.md:7");
    }

    /** Keeps every event the job announces in {@code events} and answers the queue its pauses arrive on. */
    private static LinkedBlockingQueue<Paused> recordEvents(final TranslationJob job, final List<JobEvent> events) {
        final LinkedBlockingQueue<Paused> pauses = new LinkedBlockingQueue<>();
        job.subscribe(event -> {
            events.add(event);
            capturePaused(pauses, event);
        });
        return pauses;
    }

    /** Saves the person's edit of the flagged Book.md:7 through the review desk, as the review panel would. */
    private static SegmentView editTheFlaggedSegment(final Project project) {
        dataOf(project.desk().saveEdit(project.id(), "Book.md:7", EDIT));
        return view(project, "Book.md:7");
    }

    /** The four answers, in the order the engine is predicted to ask. */
    private static List<ResponseDefinitionBuilder> replies(final WireMockProvider provider) {
        return List.of(
                provider.replyWithUsage(firstBatch(), PROMPT_TOKENS, COMPLETION_TOKENS, EVAL_NANOS),
                provider.target(FIX_1, Duration.ZERO),
                provider.target(DRAFT_3, Duration.ZERO),
                provider.target(DRAFT_4, Duration.ZERO));
    }

    /** The first chunk's eight drafts as one batch reply, ids numbered within the batch. */
    private static String firstBatch() {
        return batchReply(List.of(DRAFT_0, DRAFT_1, DRAFT_2, FILLER_0, FILLER_1, FILLER_2, FILLER_3, DRAFT_3));
    }

    /** A batch reply answering {@code targets} under the ids 1, 2, … in order. */
    static String batchReply(final List<String> drafts) {
        final List<Map<String, String>> items = IntStream.range(0, drafts.size())
                .mapToObj(index -> Map.of("id", Integer.toString(index + 1), "target", drafts.get(index)))
                .toList();
        try {
            return MAPPER.writeValueAsString(Map.of("items", items));
        } catch (JsonProcessingException cause) {
            throw new AssertionError("could not encode the batch reply", cause);
        }
    }

    static ExportReport export(final Project project, final Path destination) {
        final ExportRequest request = new ExportRequest(
                project.id(),
                destination,
                false,
                Set.of(SideFile.GLOSSARY_CSV, SideFile.BILINGUAL_HTML, SideFile.QUALITY_REPORT));
        return dataOf(dataOf(project.injector().getInstance(ExportService.class).newExport(request))
                .run());
    }

    private static List<SegmentStatus> statuses(final Project project) {
        return IntStream.range(0, SEGMENTS)
                .mapToObj(index -> view(project, "Book.md:" + index).status())
                .toList();
    }

    private static List<SegmentView> segments(final Project project) {
        return IntStream.range(0, SEGMENTS)
                .mapToObj(index -> view(project, "Book.md:" + index))
                .toList();
    }

    private static SegmentView view(final Project project, final String segmentId) {
        return dataOf(project.desk().segment(project.id(), segmentId));
    }

    private static JobState runState(final Project project) {
        return dataOf(project.injector().getInstance(RunRepository.class).latest(project.id()))
                .orElseThrow()
                .state();
    }

    /** The user message of a chat request body, the same field in both dialects. */
    static String userMessage(final String body) {
        try {
            return MAPPER.readTree(body)
                    .path("messages")
                    .path(1)
                    .path("content")
                    .asText();
        } catch (JsonProcessingException cause) {
            throw new AssertionError("could not read request body", cause);
        }
    }

    /** The window's previous pairs section of a draft prompt, up to the blank line that ends it, or empty. */
    static String previousPairs(final String body) {
        final String message = userMessage(body);
        final int start = message.indexOf("[Previous pairs");
        final int end = start < 0 ? -1 : message.indexOf("\n\n", start);
        return start < 0 ? "" : message.substring(start, end < 0 ? message.length() : end);
    }

    static TokenUsage usage(final ModelCallFinished finished) {
        return Objects.requireNonNull(finished.usage(), "usage");
    }

    static String read(final Path path) {
        try {
            return Files.readString(path);
        } catch (IOException cause) {
            throw new AssertionError("could not read " + path, cause);
        }
    }

    static <T> T dataOf(final Result<T> result) {
        assertThat(result.isOk()).as("result: " + result.error()).isTrue();
        return Objects.requireNonNull(result.data(), "result data");
    }

    /** Numbered English sentences, so a long paragraph repeats none; the digits survive the translation. */
    private static String padEn(final int sentences) {
        return IntStream.rangeClosed(1, sentences)
                .mapToObj(number -> "Lamp " + number + " was lit on the quay and the water stayed quiet.")
                .collect(Collectors.joining(" "));
    }

    private static String padUk(final int sentences) {
        return IntStream.rangeClosed(1, sentences)
                .mapToObj(number -> "Ліхтар " + number + " засвітили на набережній, і вода залишалася тихою.")
                .collect(Collectors.joining(" "));
    }
}
