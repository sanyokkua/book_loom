package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ReviewCounts;

/** A run's end is shown before the desk's whole-book counts are read: on a real book that read takes seconds. */
class RunSessionFinishTest extends LiveSessionTestBase {

    // IF the end waited for the kept-as-source count, THEN a finished run would show as running for that long.
    @Test
    void finish_deskCountsSlow_publishesTheOutcomeFirst() throws Exception {
        final RunSession session = session();
        desk.willAnswerCounts(new ReviewCounts(10, 5, 0, 0, 0, 0, 0, 0, 0));
        desk.holdCounts();

        final CompletableFuture<Void> finished =
                CompletableFuture.runAsync(() -> session.finish(Result.ok(completedReport(1)), () -> {}));
        WaitForAsyncUtils.waitFor(
                5, TimeUnit.SECONDS, () -> onFx(() -> mirror.runState().get()) == RunState.COMPLETED);
        desk.releaseCounts();
        finished.get(5, TimeUnit.SECONDS);

        assertThat(onFx(() -> mirror.runState().get())).isEqualTo(RunState.COMPLETED);
    }
}
