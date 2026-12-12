package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.llm.pseudo.PseudoChatModel;

/**
 * The panel runner over the invented mini book and the built-in pseudo model: both arms answer the same three
 * paragraphs, the control arm sends a bare ask, and one paragraph the control cannot get fails the whole run.
 */
class PanelRunnerOfflineTest {

    private static final String ID_1 = "OEBPS/ch0.xhtml:1";
    private static final String ID_2 = "OEBPS/ch0.xhtml:2";
    private static final String ID_3 = "OEBPS/ch0.xhtml:3";
    private static final PanelSample SAMPLE = new PanelSample(20261114L, List.of(ID_1, ID_2, ID_3));
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    private static Path workDir;

    private static Path book;
    private static Path history;

    @BeforeAll
    static void runPanel() throws IOException {
        book = MiniBook.load(MiniBook.MINI_EN).writeEpub(workDir);
        history = Files.createDirectory(workDir.resolve("history"));
        runInto(history, new PseudoChatModel(MAPPER));
    }

    private static void runInto(final Path historyDir, final ChatModel model) throws IOException {
        final Path out = Files.createDirectories(workDir.resolve("out-" + historyDir.getFileName()));
        final BookRunner.Options bookOptions = new BookRunner.Options(book, out, "en", "uk", QualityDial.FAST, null);
        new PanelRunner(new PanelRunner.Options(bookOptions, SAMPLE, "panel-en-uk", out, historyDir, "mini-en"))
                .run(model, "pseudo");
    }

    private static Path runDir(final Path historyDir, final String arm) throws IOException {
        try (Stream<Path> runs = Files.list(historyDir)) {
            return runs.filter(run -> run.getFileName().toString().contains("-" + arm + "-"))
                    .findFirst()
                    .orElseThrow();
        }
    }

    // Proves both arms are written with the same three ids, each case holding its source and its output.
    @ParameterizedTest
    @ValueSource(strings = {"panel-app", "panel-plain"})
    void run_miniBookAndThreeSampleIds_writesTwoRunsWithTheSameCaseIds(final String arm) throws IOException {
        final List<JsonNode> cases = Files.readAllLines(runDir(history, arm).resolve("cases.jsonl")).stream()
                .map(PanelRunnerOfflineTest::parse)
                .toList();

        assertThat(cases).extracting(c -> c.get("caseId").asText()).containsExactlyInAnyOrder(ID_1, ID_2, ID_3);
        assertThat(cases).allSatisfy(c -> {
            assertThat(c.get("source").asText()).isNotBlank();
            assertThat(c.get("output").asText()).isNotBlank();
        });
    }

    // Proves each arm's report names the bundled dataset it read, with the manifest's root hash.
    @ParameterizedTest
    @ValueSource(strings = {"panel-app", "panel-plain"})
    void run_bundledDatasetGiven_reportProvenanceCarriesDatasetIdAndRootHash(final String arm) throws IOException {
        final JsonNode report =
                MAPPER.readTree(runDir(history, arm).resolve("report.json").toFile());

        assertThat(report.at("/provenance/dataset/id").asText()).isEqualTo("mini-en");
        assertThat(report.at("/provenance/dataset/rootHash").asText())
                .isEqualTo(DatasetManifest.loadBundled("mini-en").rootHash());
    }

    // Proves the control arm's call is a bare ask: one user message and no system message.
    @Test
    void run_miniBookAndThreeSampleIds_plainRequestHoldsOneUserMessageOnly() throws IOException {
        final String calls = Files.readString(runDir(history, "panel-plain").resolve("calls/OEBPS_ch0.xhtml_1-0.json"));

        assertThat(calls)
                .contains("[user] Translate the following text from English into Ukrainian. Reply with the")
                .doesNotContain("[system]");
    }

    // Proves a paragraph the control never gets fails the run by id after exactly three tries, writing no run.
    @Test
    void run_plainAskFailsForOneSampleId_failsNamingTheIdAndWritesNoShortRun() throws IOException {
        final Path emptyHistory = Files.createDirectory(workDir.resolve("history-failing"));
        final AtomicInteger refused = new AtomicInteger();
        final ChatModel pseudo = new PseudoChatModel(MAPPER);
        final ChatModel failing = new ChatModel() {
            @Override
            public ModelProfile profile() {
                return pseudo.profile();
            }

            @Override
            public Result<ChatResponse> chat(final ChatRequest request) {
                final boolean plainAsk = request.messages().size() == 1
                        && request.messages().getFirst().content().contains("met on the quay");
                if (plainAsk) {
                    refused.incrementAndGet();
                    return Result.err(AppError.of(ErrorCode.internal, "scripted failure", "the model refused"));
                }
                return pseudo.chat(request);
            }
        };

        assertThatThrownBy(() -> runInto(emptyHistory, failing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ID_2);
        assertThat(refused).hasValue(PlainAsk.ATTEMPTS);
        assertThat(emptyHistory).isEmptyDirectory();
    }

    private static JsonNode parse(final String line) {
        try {
            return MAPPER.readTree(line);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
