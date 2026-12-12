package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.llm.pseudo.PseudoChatModel;
import ua.bookloom.pipeline.PrepareReplies;
import ua.bookloom.pipeline.PrepareReplies.Ask;
import ua.bookloom.pipeline.TestBooks;

/**
 * The whole-book runner on the built-in pseudo model, which upper-cases its source: every stage a typical user passes
 * through runs on the invented EPUB, the export is written beside the glossary CSV and the report, and the counts
 * file holds values a pseudo run can meet.
 */
class BookRunnerOfflineTest {

    @TempDir
    private static Path workDir;

    private static Path outDir;
    private static Path book;
    private static BookRunSummary summary;
    private static JsonNode json;

    @BeforeAll
    static void runPseudoBook() throws IOException {
        book = MiniBook.load(MiniBook.MINI_EN).writeEpub(workDir);
        outDir = Files.createDirectory(workDir.resolve("out"));
        summary = new BookRunner(new BookRunner.Options(book, outDir, "en", "uk", QualityDial.FAST, null))
                .run(new PseudoChatModel(new ObjectMapper()), "pseudo");
        json = new ObjectMapper().readTree(Files.readString(outDir.resolve("book-run.json")));
    }

    @Test
    void run_pseudoModel_writesTheExportThatOpensAsABook() {
        final DocumentPort documents =
                Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);

        final Document exported = ExportedBooks.open(documents, outDir.resolve("mini-book.uk.epub"));

        assertThat(ExportedBooks.sourceCount(exported)).isEqualTo(39);
    }

    @Test
    void run_pseudoModel_writesTheGlossaryCsvAndTheReportOfTheExport() {
        assertThat(outDir.resolve("mini-book.uk.glossary.csv")).isRegularFile();
        assertThat(outDir.resolve("mini-book.uk.report.md")).isRegularFile();
    }

    // The brief and names calls are made by the run's own Prepare stage and counted by call kind. Counts of dataset
    // version 2: the scan sets no gender (design D6) and the pseudo model answers none, so no
    // character has one. The pseudo model answers no bare name, so the name-knowledge stage asks its batch once and
    // once more (two of the six names-pass calls).
    @ParameterizedTest
    @CsvSource({
        "/dial,FAST",
        "/end,COMPLETED",
        "/brief/suggested,true",
        "/brief/names,TRANSLITERATE",
        "/brief/narratorGender,UNKNOWN",
        "/segments,39",
        "/flaggedSegments,31",
        "/calls/briefSuggestion,2",
        "/calls/names,6",
        "/characters/verified,0",
        "/characters/suggested,0",
        "/characters/none,0",
        "/written/aligned,39",
        "/written/unaligned,0",
        "/written/latinWords,827",
        "/written/alphabetWords,0",
        "/written/awaitingGenderSegments,0",
        "/written/detectors/echo,39"
    })
    void run_pseudoModel_holdsTheCountsOfTheRun(final String pointer, final String expected) {
        assertThat(json.at(pointer).asText()).as(pointer).isEqualTo(expected);
    }

    @Test
    void run_pseudoModel_reportsNoErrorAndCountsEveryStagesCalls() {
        assertThat(json.get("errors")).isEmpty();
        assertThat(summary.errors()).isEmpty();
        assertThat(summary.calls().translation()).isPositive();
        assertThat(summary.minutes()).isNotNegative();
    }

    // The numbers are the scripted pseudo model's own, so they are exact.
    @Test
    void run_miniBook_reportsCallsAndSecondsPerKind() {
        // 51 first drafts, and one last draft for each of the 29 paragraphs the pseudo model leaves in the source
        // language
        assertThat(json.at("/byKind/DRAFT/calls").asInt()).isEqualTo(80);
        assertThat(json.at("/byKind/DRAFT/seconds").isNumber()).isTrue();
        assertThat(json.at("/byKind/DRAFT/seconds").asDouble()).isNotNegative();
        assertThat(json.fieldNames())
                .toIterable()
                .noneMatch(name -> name.toLowerCase(Locale.ROOT).contains("consistency"));
        assertThat(json.at("/sourceLanguageSegments").asInt()).isEqualTo(29);
        assertThat(json.at("/sourceLanguageIds"))
                .hasSize(json.at("/sourceLanguageSegments").asInt());
    }

    @Test
    void run_pseudoModel_recordsTheProofreadAndLastDraftFigures() {
        assertThat(summary.proofread()).isNotNull();
        assertThat(summary.proofread().windowsLost()).isNotNegative();
        assertThat(summary.drafts().lastDraftsMade()).isEqualTo(29);
        assertThat(json.at("/proofread/windowsPlanned").isNumber()).isTrue();
        assertThat(json.at("/drafts/noTranslation").isNumber()).isTrue();
    }

    @Test
    void run_miniBook_makesItsBriefAndNamesCallsInsideTheJob() throws IOException {
        final Path dir = Files.createDirectory(workDir.resolve("inside"));
        final Path mill = TestBooks.markdown(dir.resolve("Mill.md"), PrepareReplies.BOOK);
        final AskingModel model = new AskingModel();
        final BookRunner runner = new BookRunner(new BookRunner.Options(mill, dir, "en", "uk", QualityDial.FAST, null));

        final BookRunSummary run = runner.run(model, "scripted");

        final List<JobEvent> events = runner.jobEvents();
        final int prep = events.indexOf(events.stream()
                .filter(e -> e instanceof StageStarted s && s.stage() == JobStage.PREP)
                .findFirst()
                .orElseThrow());
        final int brief = firstCall(events, BookRunMeasures.BRIEF_KINDS);
        final int names = firstCall(events, BookRunMeasures.NAMES_KINDS);
        final int draft = firstCall(events, java.util.Set.of(CallKind.DRAFT));
        assertThat(prep).isLessThan(brief).isLessThan(names);
        assertThat(draft).isGreaterThan(brief).isGreaterThan(names);
        assertThat(model.asks).contains(Ask.BRIEF_SUGGESTION, Ask.TERM_READING).doesNotContain(Ask.PRESCAN);
        assertThat(new ObjectMapper()
                        .readTree(Files.readString(dir.resolve("book-run.json")))
                        .at("/preparation")
                        .asText())
                .isEqualTo("run");
        assertThat(run.calls().briefSuggestion()).isPositive();
        assertThat(run.calls().names()).isPositive();
    }

    private static int firstCall(final List<JobEvent> events, final java.util.Set<CallKind> kinds) {
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i) instanceof ModelCallStarted started && kinds.contains(started.kind())) {
                return i;
            }
        }
        throw new AssertionError("no call of " + kinds);
    }

    /** Answers as {@link PrepareReplies} does and keeps what each request asked. */
    private static final class AskingModel implements ChatModel {

        private final PrepareReplies replies = PrepareReplies.forBook();
        private final List<Ask> asks = new CopyOnWriteArrayList<>();

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            final String user = request.messages().getLast().content();
            asks.add(Ask.of(user));
            return Result.ok(new ChatResponse(replies.answer(user), FinishReason.STOP));
        }
    }
}
