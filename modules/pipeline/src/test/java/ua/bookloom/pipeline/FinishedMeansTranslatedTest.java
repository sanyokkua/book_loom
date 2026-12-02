package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.await;
import static ua.bookloom.pipeline.TranslationJobTestSupport.executor;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.pipeline.SegmentView;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.pipeline.prompt.ChatRequests;

/**
 * The acceptance cases of the group "finished-means-translated": a segment the model could not finish in one go is
 * asked again before it is given up on, and a segment that ends with no translation gets one last draft before the
 * audit. Later tasks of the group add their cases here.
 */
// `slow`: a whole run over the real HTTP seam; `test` and the gate run it, the `fastTest` inner loop leaves it out.
@Tag("slow")
class FinishedMeansTranslatedTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final String DOOR = "He opened the old door.";
    private static final String DOOR_TARGET = "Він відчинив старі двері.";
    private static final String CUT_BATCH = "{\"items\":[{\"id\":\"1\",\"target\":\"Він відчинив ста";
    private static final int WINDOW_DIVISOR = 2;
    private static final String ITEMS = "<Items>";
    private static final String UNCHANGED = "{\"unchanged\":true}";
    private static final String TWO_SENTENCES = "She closed the window. Then she sat down.";
    private static final String ONE_SENTENCE = "Вона зачинила вікно.";
    private static final String TWO_SENTENCES_TARGET = "Вона зачинила вікно. Потім вона сіла.";
    private static final String REFUSAL = "I'm sorry, but I can't translate this text.";
    // the draft, its one repair, then the last draft
    private static final int LAST_DRAFT_CALL = 3;

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    // The first reply of the one draft is cut by the length limit and holds text: it is asked once more, with the
    // retry seed and twice the cap, and the second, whole reply is accepted.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_cutSingleDraft_isAskedOnceMoreAndAccepted(final ProviderKind kind) throws JsonProcessingException {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubSequence(List.of(
                    provider.replyCut(CUT_BATCH),
                    provider.reply(WholeBookRun.batchReply(List.of(DOOR_TARGET)), Duration.ZERO)));
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("Book.md"), DOOR), QualityDial.FAST);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED, new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1));

            final JobReport ended = report(await(executor().submit(job::run)));

            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(ended.accepted()).isEqualTo(1);
            assertThat(ended.flagged()).isZero();
            final List<JsonNode> bodies = new java.util.ArrayList<>();
            for (final String body : provider.chatBodies()) {
                bodies.add(MAPPER.readTree(body));
            }
            assertThat(bodies).hasSize(2);
            assertThat(seed(kind, bodies.get(0))).isNotEqualTo(ChatRequests.RETRY_SEED);
            assertThat(seed(kind, bodies.get(1))).isEqualTo(ChatRequests.RETRY_SEED);
            final int firstCap = cap(kind, bodies.get(0));
            final int secondCap = cap(kind, bodies.get(1));
            assertThat(secondCap).isEqualTo(Math.min(2 * firstCap, window(kind, bodies.get(1)) / WINDOW_DIVISOR));
        }
    }

    // The draft and its repair both lose a sentence, so the segment ends with no translation; its last draft is clean,
    // so it is accepted before the Proofread stage reads the book.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_segmentWithNoTranslation_getsOneLastDraftBeforeTheAudit(final ProviderKind kind)
            throws JsonProcessingException {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            final AtomicInteger translateCalls = new AtomicInteger();
            provider.stubResponder(body -> body.contains(ITEMS)
                    ? WholeBookRun.batchReply(List.of(
                            translateCalls.incrementAndGet() < LAST_DRAFT_CALL ? ONE_SENTENCE : TWO_SENTENCES_TARGET))
                    : UNCHANGED);
            final WholeBookRun.Project project = WholeBookRun.project(
                    TestBooks.markdown(tempDir.resolve("Book.md"), TWO_SENTENCES), QualityDial.BALANCED);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED, new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1));

            final List<JobEvent> events = new CopyOnWriteArrayList<>();
            job.subscribe(events::add);

            final JobReport ended = report(await(executor().submit(job::run)));

            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(ended.accepted()).isEqualTo(1);
            assertThat(ended.flagged()).isZero();
            final SegmentView segment = WholeBookRun.dataOf(project.desk().segment(project.id(), "Book.md:0"));
            assertThat(segment.status()).isEqualTo(SegmentStatus.ACCEPTED);
            assertThat(segment.path()).isEqualTo(SegmentPath.LAST_DRAFT);
            final List<String> bodies = provider.chatBodies();
            final List<String> translating =
                    bodies.stream().filter(body -> body.contains(ITEMS)).toList();
            assertThat(translating).hasSize(LAST_DRAFT_CALL);
            assertThat(seed(kind, MAPPER.readTree(translating.getLast()))).isEqualTo(ChatRequests.LAST_DRAFT_SEED);
            // the last draft is decided before the Proofread stage starts
            assertThat(events.indexOf(lastDraftDecision(events))).isLessThan(events.indexOf(proofreadStart(events)));
        }
    }

    // A last draft the checks refuse too is the last one: the next run makes no draft call for the segment.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_lastDraftRefusedTwiceOverTwoRuns_isMadeOnce(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(
                    body -> body.contains(ITEMS) ? WholeBookRun.batchReply(List.of(REFUSAL)) : UNCHANGED);
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("Book.md"), DOOR), QualityDial.FAST);
            final ChatModel model = new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1);

            final JobReport first = report(await(executor().submit(project.job(ReviewMode.UNATTENDED, model)::run)));
            final long translatingAfterFirst = translatingRequests(provider);
            final JobReport second = report(await(executor().submit(project.job(ReviewMode.UNATTENDED, model)::run)));

            assertThat(first.flagged()).isEqualTo(1);
            assertThat(translatingAfterFirst).isEqualTo(2);
            assertThat(second.flagged()).isEqualTo(1);
            assertThat(translatingRequests(provider)).isEqualTo(translatingAfterFirst);
        }
    }

    private static JobEvent lastDraftDecision(final List<JobEvent> events) {
        return events.stream()
                .filter(event -> event instanceof SegmentDecided decided
                        && decided.detail() != null
                        && Objects.requireNonNull(decided.detail()).path() == SegmentPath.LAST_DRAFT)
                .findFirst()
                .orElseThrow();
    }

    private static JobEvent proofreadStart(final List<JobEvent> events) {
        return events.stream()
                .filter(event -> event instanceof StageStarted started && started.stage() == JobStage.PROOFREAD)
                .findFirst()
                .orElseThrow();
    }

    private static long translatingRequests(final WireMockProvider provider) {
        return provider.chatBodies().stream()
                .filter(body -> body.contains(ITEMS))
                .count();
    }

    private static int seed(final ProviderKind kind, final JsonNode body) {
        final JsonNode holder = kind == ProviderKind.OLLAMA ? body.path("options") : body;
        return holder.path("seed").asInt(-1);
    }

    private static int cap(final ProviderKind kind, final JsonNode body) {
        if (kind == ProviderKind.OLLAMA) {
            return body.path("options").path("num_predict").asInt(-1);
        }
        return body.has("max_tokens")
                ? body.path("max_tokens").asInt(-1)
                : body.path("max_completion_tokens").asInt(-1);
    }

    private static int window(final ProviderKind kind, final JsonNode body) {
        return kind == ProviderKind.OLLAMA
                ? body.path("options").path("num_ctx").asInt(Integer.MAX_VALUE)
                : Integer.MAX_VALUE;
    }
}
