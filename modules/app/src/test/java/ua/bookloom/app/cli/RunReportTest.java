package ua.bookloom.app.cli;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.ProofreadSummary;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.project.TermType;

/** The report's export section's Proofread figures, and the rendering report printed and written at a run's end. */
class RunReportTest {

    @TempDir
    private Path tempDir;

    private RunReport newReport() throws IOException {
        final Path book = Files.writeString(tempDir.resolve("Book.txt"), "One.");
        return new RunReport(
                Objects.requireNonNull(
                        TranslateArguments.parse(List.of(book.toString())).data()),
                tempDir.resolve("out.txt"),
                Instant.EPOCH);
    }

    // 41 agreed rows and the split place Velk: the summary line and the split row are printed, the whole report
    // written.
    @Test
    void renderings_oneSplitRow_printsSummaryAndTheRow() throws IOException {
        final RunReport report = newReport();
        final List<String> printed = report.renderings(new RenderingReport(velkAndAgreed(41), 1380, 46, 14, 1));

        assertThat(printed)
                .containsExactly(
                        "renderings agreed=41 split=1 none=0 dash=1380 quotes=46 fixed=14 notFixed=1",
                        "renderings split Velk: Велк 15 · Вельк 11");
        final Path file = tempDir.resolve("report.json");
        report.write(file, Instant.EPOCH, 0);
        final JsonNode written = new ObjectMapper().readTree(file.toFile()).get("renderings");
        assertThat(written.get("split").asInt()).isEqualTo(1);
        assertThat(written.get("dash").asInt()).isEqualTo(1380);
        assertThat(written.get("rows")).hasSize(42);
        assertThat(written.get("rows").get(0).toString())
                .isEqualTo("{\"term\":\"Velk\",\"kind\":\"PLACE\",\"paragraphs\":26,\"state\":\"SPLIT\","
                        + "\"renderings\":[{\"text\":\"Велк\",\"count\":15},{\"text\":\"Вельк\",\"count\":11}]}");
    }

    private static List<Row> velkAndAgreed(final int agreed) {
        final Row velk = new Row(
                "Velk",
                TermType.PLACE,
                26,
                List.of(new Rendering("Велк", 15), new Rendering("Вельк", 11)),
                State.SPLIT);
        return Stream.concat(
                        Stream.of(velk),
                        IntStream.range(0, agreed)
                                .mapToObj(at -> new Row(
                                        "Name" + at,
                                        TermType.CHARACTER,
                                        5,
                                        List.of(new Rendering("Ім" + at, 5)),
                                        State.AGREED)))
                .toList();
    }

    // A run that did not complete has no report: nothing is printed and the file holds no section.
    @Test
    void renderings_noReport_printsNothing() throws IOException {
        final RunReport report = newReport();

        assertThat(report.renderings(null)).isEmpty();
        final Path file = tempDir.resolve("report.json");
        report.write(file, Instant.EPOCH, 0);
        assertThat(new ObjectMapper().readTree(file.toFile()).has("renderings")).isFalse();
    }

    @Test
    void export_proofreadSummary_writesReReadAndWaiting() throws IOException {
        final RunReport report = newReport();
        report.export(
                new ExportReport(
                        tempDir.resolve("out.txt"),
                        5,
                        0,
                        0,
                        0,
                        5,
                        0,
                        List.of(),
                        5,
                        new ProofreadSummary(4, 2),
                        0,
                        List.of(),
                        List.of()),
                false);

        final Path file = tempDir.resolve("report.json");
        report.write(file, Instant.EPOCH, 0);

        final JsonNode export = new ObjectMapper().readTree(file.toFile()).get("export");
        assertThat(export.get("proofreadReRead").asInt()).isEqualTo(4);
        assertThat(export.get("proofreadWaiting").asInt()).isEqualTo(2);
    }
}
