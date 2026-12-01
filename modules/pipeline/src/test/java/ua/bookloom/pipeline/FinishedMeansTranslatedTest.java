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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.pipeline.prompt.ChatRequests;

/**
 * The acceptance cases of the group "finished-means-translated": a segment the model could not finish in one go is
 * asked again before it is given up on. Later tasks of the group add their cases here.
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
