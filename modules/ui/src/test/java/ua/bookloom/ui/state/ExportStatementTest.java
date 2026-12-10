package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.ui.BookFixtures;

/** The figures the Export screen reads are read again when what export writes can have changed. */
class ExportStatementTest extends ExportViewModelTestBase {

    @TempDir
    private Path dir;

    @BeforeEach
    void openTheBook() {
        desk.willAnswerCounts(new ReviewCounts(10, 5, 0, 0, 0, 0, 0, 0, 0));
        openBook(dir.resolve("Frankenstein.epub"), BookFixtures.frankensteinImport());
    }

    private int untranslated() {
        return onFx(() -> exports.figures().get().open().untranslated());
    }

    private void storedCountIs(final int count) {
        exportService.openWorkIs(new ExportOpenWork(0, 0, List.of(), count, null));
    }

    // IF the figures were read only when a book opened, THEN a paragraph the person accepts on the review desk would
    // stay counted as untranslated on the Export screen.
    @Test
    void figures_reviewDeskActionStored_areReadAgain() {
        storedCountIs(3);
        onFx(() -> {
            exports.refreshStatement();
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(untranslated()).isEqualTo(3);
        storedCountIs(2);

        onFx(() -> {
            mirror.review().publishDecided("accept", "Book.md:0");
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(untranslated()).isEqualTo(2);
    }

    @Test
    void figures_runSettles_areReadAgain() {
        storedCountIs(3);
        onFx(() -> {
            exports.refreshStatement();
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
        storedCountIs(1);

        onFx(() -> {
            mirror.publishRunState(RunState.COMPLETED);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(untranslated()).isEqualTo(1);
    }

    // IF each desk action read the whole book's counts even after a newer action asked again, THEN quick decisions
    // would pile seconds-long reads on the background pool that the next action then waits behind.
    @Test
    void refresh_overtakenBeforeItStarts_readsNothing() {
        final QueuedExecutor held = new QueuedExecutor();
        final ExportStatement statement = new ExportStatement(desk, store, exportService, messages, held);
        final String projectId = onFx(() -> current.book().get().projectId());
        final long before = counted();

        onFx(() -> {
            statement.refresh(projectId);
            statement.refresh(projectId);
            return null;
        });
        held.runAll();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(counted() - before).isEqualTo(1);
    }

    private long counted() {
        return desk.calls().stream().filter(call -> call.startsWith("counts(")).count();
    }
}
