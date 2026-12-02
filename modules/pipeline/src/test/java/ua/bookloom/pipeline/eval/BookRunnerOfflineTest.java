package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.llm.pseudo.PseudoChatModel;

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

    // Counts of dataset version 2: the scan sets no gender (design D6) and the pseudo model answers none, so no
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
}
