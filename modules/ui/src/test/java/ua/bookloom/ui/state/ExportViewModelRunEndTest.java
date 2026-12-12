package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.RecordingToasts.Raised;
import ua.bookloom.ui.i18n.MessageKey;

/** How a run's end is announced: once, with the number export would write in the source language, read first. */
class ExportViewModelRunEndTest extends ExportViewModelTestBase {

    private static JobReport report(final int accepted, final int flagged) {
        return new JobReport(
                BookFormat.TXT, JobState.COMPLETED, accepted + flagged, accepted, flagged, List.of(), null, null);
    }

    private void complete(final JobReport report) {
        onFx(() -> {
            mirror.publishOutcome(RunState.COMPLETED, report, null, () -> {});
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    // IF a finished run raised nothing, THEN a person looking at another screen would not know it was done.
    @Test
    void run_completesWithNothingFlagged_raisesOneSuccessToastWithTheAcceptedCount() {
        openBook(Path.of("Frankenstein.epub"), BookFixtures.frankensteinImport());

        complete(report(10, 0));

        assertThat(toasts.raised()).containsExactly(new Raised("success", MessageKey.TOAST_RUN_FINISHED, List.of(10)));
    }

    // IF a run with flagged segments got the plain success message, THEN the flagged ones would be missed.
    @Test
    void run_completesWithFlaggedSegments_raisesOneWarningToastWithBothCounts() {
        openBook(Path.of("Frankenstein.epub"), BookFixtures.frankensteinImport());

        complete(report(7, 3));

        assertThat(toasts.raised())
                .containsExactly(new Raised("warning", MessageKey.TOAST_RUN_FINISHED_FLAGGED, List.of(7, 3)));
    }

    // IF the message said only "finished", THEN the person would learn of the paragraphs left in the source language
    // from the dialog after the file is written.
    @Test
    void run_completesWithParagraphsExportWouldWriteInSource_raisesOneWarningToastNamingThem() {
        desk.willAnswerCounts(new ReviewCounts(10, 7, 0, 3, 0, 0, 0, 3, 0));
        exportService.openWorkIs(new ExportOpenWork(0, 0, List.of(), 2, null));
        openBook(Path.of("Frankenstein.epub"), BookFixtures.frankensteinImport());

        complete(report(7, 3));

        assertThat(toasts.raised())
                .containsExactly(new Raised("warning", MessageKey.TOAST_RUN_FINISHED_UNTRANSLATED, List.of(2)));
    }

    // IF no book is open when the end arrives, THEN the message is still said, without a number.
    @Test
    void run_completesWithNoBookOpen_raisesTheMessageOnce() {
        complete(report(4, 0));

        assertThat(toasts.raised()).containsExactly(new Raised("success", MessageKey.TOAST_RUN_FINISHED, List.of(4)));
    }

    // IF a stopped run were announced, THEN a choice the person made would read as an outcome.
    @Test
    void run_isStopped_raisesNoToast() {
        openBook(Path.of("Frankenstein.epub"), BookFixtures.frankensteinImport());

        onFx(() -> {
            mirror.publishOutcome(RunState.STOPPED, report(4, 0), null, () -> {});
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(toasts.raised()).isEmpty();
    }
}
