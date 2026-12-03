package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.SweepBook.ok;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.Severity;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.heal.GateResult;

/**
 * The rendering report of design D19, counted from the stored texts: a row's state is what a reader sees, not the
 * pinning rule. Invented English names rendered into Ukrainian.
 */
class ConsistencyPassReportTest {

    private static final String SPEECH = "\"Where is the key?\"";

    // Refuses every rewrite, as the document gate does for a swept text it cannot restore.
    private static final GateFunction REFUSING = (segment, masked) -> new GateResult.GateFailed(
            new QaFinding("placeholders", Severity.HIGH, "A tag was lost.", "gate"),
            AppError.of(ErrorCode.validation, "Refused", "The gate refused the rewrite."),
            null);

    @TempDir
    private Path tempDir;

    private static List<Map.Entry<String, String>> times(final int count, final String source, final String target) {
        return Collections.nCopies(count, Map.entry(source, target));
    }

    private static RenderingTally tally(
            final List<GlossaryEntry> entries, final List<List<Map.Entry<String, String>>> parts) {
        final List<Map.Entry<String, String>> pairs =
                parts.stream().flatMap(List::stream).toList();
        final Document document = ProofreadFixtures.chapter(
                "c", pairs.stream().map(Map.Entry::getKey).toArray(String[]::new));
        final List<SegmentRecord> records = IntStream.range(0, pairs.size())
                .mapToObj(at -> ProofreadFixtures.decided(
                        "c:" + at, SegmentStatus.ACCEPTED, pairs.get(at).getValue()))
                .toList();
        return RenderingTally.of(new MarkList.Book(ProofreadFixtures.brief("en", "uk"), document, entries), records);
    }

    private static GlossaryEntry row(final String term, final String target, final TermType type) {
        final GlossaryEntry entry = GlossaryEntry.of("id-" + term, "p", term, null, type, Gender.MALE, false);
        return target.isEmpty() ? entry : entry.withSuggestedTarget(target);
    }

    @Test
    void report_agreedSplitAndEmptyRows_areListedWithCounts() {
        final RenderingTally counted = tally(
                List.of(
                        row("Hale", "Гейл", TermType.CHARACTER),
                        row("Velk", "", TermType.PLACE),
                        row("Orrin", "Оррін", TermType.CHARACTER)),
                List.of(
                        times(4, "Hale nodded.", "Гейл кивнув."),
                        times(10, "Velk slept.", "Велк спав."),
                        times(5, "Velk was gone.", "Велка не було."),
                        times(11, "Velk slept on.", "Вельк спав далі."),
                        times(3, "Orrin waited.", "Хтось чекав."),
                        times(2, SPEECH, "— Де ключ?"),
                        times(1, SPEECH, "«Де ключ?»")));

        final RenderingReport report = counted.report(2, 1);

        assertThat(report).isEqualTo(new RenderingReport(threeRows(), 2, 1, 2, 1));
        assertThat(List.of(report.count(State.AGREED), report.count(State.SPLIT), report.count(State.NONE)))
                .containsExactly(1, 1, 1);
    }

    /** {@code Hale} agreed, {@code Velk} split, {@code Orrin} named with no rendering found. */
    private static List<Row> threeRows() {
        return List.of(
                new Row("Hale", TermType.CHARACTER, 4, List.of(new Rendering("Гейл", 4)), State.AGREED),
                new Row(
                        "Velk",
                        TermType.PLACE,
                        26,
                        List.of(new Rendering("Велк", 15), new Rendering("Вельк", 11)),
                        State.SPLIT),
                new Row("Orrin", TermType.CHARACTER, 3, List.of(), State.NONE));
    }

    @Test
    void report_rowNamedTwice_isLeftOut() {
        final RenderingTally counted = tally(
                List.of(row("Hale", "Гейл", TermType.CHARACTER), row("Velk", "Велк", TermType.PLACE)),
                List.of(times(2, "Hale nodded.", "Гейл кивнув."), times(3, "Velk slept.", "Велк спав.")));

        assertThat(counted.report(0, 0).rows()).extracting(Row::term).containsExactly("Velk");
    }

    @Test
    void report_inflectedFormsOfOneRendering_areOneGroupAndAgreed() {
        final RenderingTally counted = tally(
                List.of(row("Hale", "Гейл", TermType.CHARACTER)),
                List.of(
                        times(3, "Hale nodded.", "Гейл кивнув."),
                        times(2, "Nobody saw Hale.", "Ніхто не бачив Гейла."),
                        times(1, "They gave Hale bread.", "Хліб дали Гейлу.")));

        assertThat(counted.report(0, 0).rows())
                .containsExactly(
                        new Row("Hale", TermType.CHARACTER, 6, List.of(new Rendering("Гейл", 6)), State.AGREED));
    }

    @Test
    void report_afterTheSweep_countsTheCorrectedTexts() {
        final SweepBook book = haleBook(9);

        final RenderingReport report = passAndRecount(book, book.gate());

        assertThat(book.stored("ch01.xhtml:9").machineTarget()).isEqualTo("Гейл пішов.");
        assertThat(report)
                .isEqualTo(new RenderingReport(
                        List.of(new Row(
                                "Hale", TermType.CHARACTER, 10, List.of(new Rendering("Гейл", 10)), State.AGREED)),
                        0,
                        0,
                        1,
                        0));
    }

    @Test
    void report_nineteenToOneAfterARefusedReplacement_isSplitAlthoughPinned() {
        final SweepBook book = haleBook(19);

        final RenderingReport report = passAndRecount(book, REFUSING);

        assertThat(ok(book.desk().glossary().findByTerm(book.desk().projectId(), "Hale")))
                .hasValueSatisfying(stored -> assertThat(stored)
                        .extracting(GlossaryEntry::target, GlossaryEntry::targetState, GlossaryEntry::targetOrigin)
                        .containsExactly("Гейл", TargetState.PINNED, Origin.BOOK));
        assertThat(report.rows())
                .containsExactly(new Row(
                        "Hale",
                        TermType.CHARACTER,
                        20,
                        List.of(new Rendering("Гейл", 19), new Rendering("Хейл", 1)),
                        State.SPLIT));
        assertThat(List.of(report.fixedParagraphs(), report.notFixedParagraphs()))
                .containsExactly(0, 1);
    }

    @Test
    void report_foldEqualSpellingLeftByARefusedSweep_isSplit() {
        final SweepBook book = SweepBook.openWith(
                tempDir,
                List.of(Stream.concat(Collections.nCopies(636, "Brenz came.").stream(), Stream.of("Brenz came back."))
                        .toList()));
        book.add(book.character("Brenz", null, Gender.MALE, false).withSuggestedTarget("Бренз"));
        IntStream.range(0, 636).forEach(at -> book.decide("ch01.xhtml:" + at, "Бренз прийшов.", "Бренз прийшов."));
        book.decide("ch01.xhtml:636", "Бренс повернувся.", "Бренс повернувся.");

        final RenderingReport report = passAndRecount(book, REFUSING);

        assertThat(report.rows())
                .containsExactly(new Row(
                        "Brenz",
                        TermType.CHARACTER,
                        637,
                        List.of(new Rendering("Бренз", 636), new Rendering("Бренс", 1)),
                        State.SPLIT));
        assertThat(report.notFixedParagraphs()).isEqualTo(1);
    }

    // Speech is reported by the dash and quotes counts only, so a paragraph whose spelling and speech both changed is
    // one fixed paragraph.
    @Test
    void report_spellingAndSpeechFixedInOneParagraph_countsOneFixed() {
        final SweepBook book = SweepBook.openWith(
                tempDir,
                List.of(Stream.concat(Collections.nCopies(12, "\"Hale nodded.\"").stream(), Stream.of("\"Hale left.\""))
                        .toList()));
        book.add(book.character("Hale", null, Gender.MALE, false).withSuggestedTarget("Гейл"));
        IntStream.range(0, 12).forEach(at -> book.decide("ch01.xhtml:" + at, "— Гейл кивнув.", "— Гейл кивнув."));
        book.decide("ch01.xhtml:12", "«Хейл пішов.»", "«Хейл пішов.»");

        final RenderingReport report = passAndRecount(book, book.gate());

        assertThat(book.stored("ch01.xhtml:12").machineTarget()).isEqualTo("— Гейл пішов.");
        assertThat(List.of(report.dashParagraphs(), report.fixedParagraphs(), report.notFixedParagraphs()))
                .containsExactly(13, 1, 0);
    }

    // The spec scenario "The dialogue counts and the fixes are reported": the 46 quoted paragraphs have a shape the
    // dialogue sweep leaves, and they are reported by the quotes count, not as paragraphs not fixed.
    @Test
    void report_dialogueCountsAndSpellingFixes_readAsTheScenario() {
        final SweepBook book = SweepBook.openWith(tempDir, List.of(scenarioSources()));
        book.add(book.character("Hale", null, Gender.MALE, false).withSuggestedTarget("Гейл"));
        final String narrated = "Він озирнувся й тихо спитав: «Де ключ?» Ніхто не відповів.";
        IntStream.range(0, 1380).forEach(at -> book.decide("ch01.xhtml:" + at, "— Де ключ?", "— Де ключ?"));
        IntStream.range(1380, 1426).forEach(at -> book.decide("ch01.xhtml:" + at, narrated, narrated));
        IntStream.range(1426, 1526).forEach(at -> book.decide("ch01.xhtml:" + at, "Гейл кивнув.", "Гейл кивнув."));
        IntStream.range(1526, 1540).forEach(at -> book.decide("ch01.xhtml:" + at, "Хейл пішов.", "Хейл пішов."));
        book.edit("ch01.xhtml:1540", "Хейл пішов.", "Хейл пішов.");

        final RenderingReport report = passAndRecount(book, book.gate());

        assertThat(List.of(
                        report.dashParagraphs(),
                        report.quoteParagraphs(),
                        report.fixedParagraphs(),
                        report.notFixedParagraphs()))
                .containsExactly(1380, 46, 14, 1);
    }

    /** 1,426 speech paragraphs, 100 naming {@code Hale} in agreement, then 15 holding its second spelling. */
    private static List<String> scenarioSources() {
        return Stream.of(
                        Collections.nCopies(1426, "\"Where is the key?\""),
                        Collections.nCopies(100, "Hale nodded."),
                        Collections.nCopies(15, "Hale left."))
                .flatMap(List::stream)
                .toList();
    }

    /** {@code agreeing} paragraphs read «Гейл», the last one «Хейл»; the row is suggested «Гейл». */
    private SweepBook haleBook(final int agreeing) {
        final SweepBook book = SweepBook.openWith(
                tempDir,
                List.of(Stream.concat(Collections.nCopies(agreeing, "Hale nodded.").stream(), Stream.of("Hale left."))
                        .toList()));
        book.add(book.character("Hale", null, Gender.MALE, false).withSuggestedTarget("Гейл"));
        IntStream.range(0, agreeing).forEach(at -> book.decide("ch01.xhtml:" + at, "Гейл кивнув.", "Гейл кивнув."));
        book.decide("ch01.xhtml:" + agreeing, "Хейл пішов.", "Хейл пішов.");
        return book;
    }

    // The pass, then the count the Proofread stage makes when it ends, over the texts as now stored.
    private static RenderingReport passAndRecount(final SweepBook book, final GateFunction gate) {
        final Optional<ConsistencyPass.Passed> passed =
                ok(book.pass(book.desk().deferrals()).run(book.markBook(), book.records(), gate, "uk", step -> false));
        final ConsistencyPass.Passed done = passed.orElseThrow();
        return RenderingTally.of(book.markBook(), book.records())
                .report(done.fixedParagraphs(), done.notFixedParagraphs());
    }
}
