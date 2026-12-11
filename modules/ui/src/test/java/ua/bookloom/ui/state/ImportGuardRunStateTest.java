package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.PauseReason;
import ua.bookloom.api.pipeline.Paused;

/**
 * What opening another book does to the open project's translation: a running run is stopped first and waited for (it
 * can be continued from Projects later), a paused, stopped or finished one is left as it is.
 */
class ImportGuardRunStateTest extends ImportGuardTestBase {

    @BeforeEach
    void openFirst() {
        openFirstBook();
    }

    /** Starts the run and brings it to RUNNING, or to PAUSED for the given reason. */
    private void runUntil(final @Nullable PauseReason reason) throws Exception {
        startJob();
        awaitState(RunState.RUNNING);
        if (reason != null) {
            job.emit(new Paused(reason, reason == PauseReason.ON_ERROR ? error() : null, progress(2, 0, 7)));
            job.drain();
            awaitState(RunState.PAUSED);
        }
    }

    private void stopRun() throws Exception {
        runUntil(null);
        job.finish(Result.ok(cancelledReport()));
        awaitState(RunState.STOPPED);
    }

    // IF a finished run still held the new book back, THEN the drop would seem to do nothing.
    @Test
    void requestImport_runCompleted_opensTheBookAtOnceAndClearsTheFinishedRun() throws Exception {
        runUntil(null);
        job.finish(Result.ok(completedReport(9)));
        awaitState(RunState.COMPLETED);

        requestImport(DRACULA);

        assertThat(job.calls()).doesNotContain("cancel");
        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
        assertThat(projects.removedProjects()).isEmpty();
        // The finished run belongs to the project left behind; the new book shows its own state.
        assertThat(state()).isEqualTo(RunState.IDLE);
    }

    // The run cannot keep running beside a second book, so it is stopped and waited for; Projects continues it later.
    @Test
    void requestImport_runIsRunning_stopsTheRunFirstThenOpensTheBookKeepingTheProject() throws Exception {
        runUntil(null);

        requestImport(DRACULA);

        assertThat(job.calls().stream().filter("cancel"::equals)).hasSize(1);
        assertThat(projects.imports())
                .as("nothing opens while the run is stopping")
                .containsExactly(FRANKENSTEIN);
        assertThat(shown()).isEqualTo(new ImportState.Stopping("Dracula.epub"));

        job.finish(Result.ok(cancelledReport()));
        awaitOpened();

        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
        assertThat(projects.removedProjects()).isEmpty();
        assertThat(shown()).isInstanceOf(ImportState.Detected.class);
    }

    // IF a second drop went through while the first waited, THEN two books would race to be the open one.
    @Test
    void requestImport_whileAnEarlierBookWaitsForTheStop_isIgnored() throws Exception {
        runUntil(null);
        requestImport(DRACULA);

        requestImport(FRANKENSTEIN);
        job.finish(Result.ok(cancelledReport()));
        awaitOpened();

        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
    }

    // A paused run is already not running, so it stays paused and nothing is cancelled.
    @ParameterizedTest
    @CsvSource({"REQUESTED", "ON_ERROR"})
    void requestImport_runIsPaused_opensTheBookAtOnceAndLeavesTheRunPaused(final PauseReason reason) throws Exception {
        runUntil(reason);

        requestImport(DRACULA);

        assertThat(job.calls()).doesNotContain("cancel");
        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
        assertThat(projects.removedProjects()).isEmpty();
        assertThat(state()).isEqualTo(RunState.PAUSED);
    }

    @Test
    void requestImport_runIsStopped_opensTheBookAtOnceAndLeavesTheStoppedRunBehind() throws Exception {
        stopRun();

        requestImport(DRACULA);

        assertThat(job.calls()).doesNotContain("cancel");
        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
        // The stopped run belongs to the project left behind; the new book shows its own state.
        assertThat(state()).isEqualTo(RunState.IDLE);
    }

    private void awaitOpened() throws TimeoutException {
        WaitForAsyncUtils.waitFor(
                WAIT_SECONDS, TimeUnit.SECONDS, () -> projects.imports().size() == 2);
        WaitForAsyncUtils.waitForFxEvents();
    }
}
