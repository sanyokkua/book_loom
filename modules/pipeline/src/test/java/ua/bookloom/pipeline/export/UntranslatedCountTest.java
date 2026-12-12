package ua.bookloom.pipeline.export;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.export.ExportJobFixture.ok;
import static ua.bookloom.pipeline.export.ExportJobFixture.request;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.project.AlsoTranslate;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.pipeline.TestBooks;

/**
 * The number the Export screen shows before anything is written is the number of paragraphs the export then writes in
 * the source language, because both come from {@link EffectiveTargets}.
 */
class UntranslatedCountTest {

    private static final String NO_TARGET = "He opened the door.";
    private static final String REFUSED_FIT = "She closed the window.";
    private static final String LOST_MARK = "He opened the *old* door.";
    private static final String PENDING = "It rained.";
    private static final String DONE = "She left.";
    private static final String REFUSED_REPLY = "Вона зачинила вікно.";

    @TempDir
    private Path tempDir;

    private ExportJobFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new ExportJobFixture();
    }

    private String book(final String... paragraphs) {
        return fixture.importBook(
                TestBooks.markdown(tempDir.resolve("Book.md"), String.join("\n\n", paragraphs)), "en");
    }

    private int untranslated(final String id) {
        return ok(fixture.service().openWork(id)).untranslated();
    }

    private void refusedReply(final String id, final String segmentId) {
        fixture.decide(
                id,
                segmentId,
                record -> record.withStatus(SegmentStatus.FLAGGED)
                        .withMachineTarget(null, null)
                        .withRejectedTarget(REFUSED_REPLY));
    }

    private void lostMark(final String id, final String segmentId) {
        fixture.decide(
                id,
                segmentId,
                record ->
                        record.withStatus(SegmentStatus.ACCEPTED).withMachineTarget("Зламано *тут", "Зламано ⟦g0⟧тут"));
    }

    // IF the count were read off the stored statuses, THEN it would call the fit refused reply untranslated and miss
    // the target whose marks cannot be restored.
    @Test
    void openWork_bookWithEveryCase_countsExactlyWhatExportWritesInSource() {
        final String id = book(NO_TARGET, REFUSED_FIT, LOST_MARK, "1984", PENDING, DONE);
        fixture.flag(id, "Book.md:0", null);
        refusedReply(id, "Book.md:1");
        lostMark(id, "Book.md:2");
        fixture.accept(id, "Book.md:3", "1984");
        fixture.decide(id, "Book.md:3", record -> record.withPath(SegmentPath.VERBATIM));
        fixture.accept(id, "Book.md:5", "Вона пішла.");
        final int counted = untranslated(id);

        final ExportReport report = ok(fixture.export(request(id, tempDir.resolve("Book.uk.md"), false)));

        assertThat(counted).isEqualTo(2);
        assertThat(report.sourceFallbacks()).hasSize(counted);
    }

    @Test
    void openWork_refusedReplyFitToWrite_isNotCountedAndIsWrittenTranslated() throws IOException {
        final String id = book(REFUSED_FIT, DONE);
        refusedReply(id, "Book.md:0");
        fixture.accept(id, "Book.md:1", "Вона пішла.");
        final Path destination = tempDir.resolve("Book.uk.md");

        final int counted = untranslated(id);
        ok(fixture.export(request(id, destination, false)));

        assertThat(counted).isZero();
        assertThat(Files.readString(destination)).contains(REFUSED_REPLY).doesNotContain(REFUSED_FIT);
    }

    @Test
    void openWork_storedTargetWithLostMark_isCountedAndWrittenInSource() throws IOException {
        final String id = book(LOST_MARK, DONE);
        lostMark(id, "Book.md:0");
        fixture.accept(id, "Book.md:1", "Вона пішла.");
        final Path destination = tempDir.resolve("Book.uk.md");

        final int counted = untranslated(id);
        ok(fixture.export(request(id, destination, false)));

        assertThat(counted).isEqualTo(1);
        assertThat(Files.readString(destination)).contains(LOST_MARK);
    }

    @Test
    void openWork_keptAsSourceAndVerbatim_areNotCounted() {
        final String image = "Before <img src=\"fig1.png\" alt=\"Figure 1\"/> after";
        final String id = fixture.importBook(
                TestBooks.epub(tempDir.resolve("Book.epub"), List.of(List.of(image, "1984")), "en"),
                "en",
                new AlsoTranslate(true, false, true, false));
        final var body = fixture.bodyRecords(id);
        fixture.accept(id, body.get(0).segmentId(), "Перед ⟦g0⟧ після");
        fixture.accept(id, body.get(1).segmentId(), "1984");
        fixture.decide(id, body.get(1).segmentId(), record -> record.withPath(SegmentPath.VERBATIM));

        assertThat(untranslated(id)).isZero();
    }

    // The alphabet gate alone leaves the model's words intact, so the draft stays the machine target and is written.
    @Test
    void openWork_flaggedDraftWithOnlyTheAlphabetGateFailed_isWrittenWithItsMachineTarget() throws IOException {
        final String id = book(NO_TARGET, DONE);
        fixture.flag(id, "Book.md:0", "Він відчинив двері.");
        fixture.accept(id, "Book.md:1", "Вона пішла.");
        final Path destination = tempDir.resolve("Book.uk.md");

        final int counted = untranslated(id);
        ok(fixture.export(request(id, destination, false)));

        assertThat(counted).isZero();
        assertThat(Files.readString(destination))
                .contains("Він відчинив двері.")
                .doesNotContain(NO_TARGET);
    }
}
