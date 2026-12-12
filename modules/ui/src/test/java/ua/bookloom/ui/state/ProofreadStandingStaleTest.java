package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.nio.file.Path;
import javafx.collections.FXCollections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ScriptedProofreadProgress;

/** A standing a newer one overtook before it started plans no window: each plan walks the whole book. */
class ProofreadStandingStaleTest extends ExportViewModelTestBase {

    @TempDir
    private Path dir;

    @BeforeEach
    void openTheBook() {
        openBook(dir.resolve("Frankenstein.epub"), BookFixtures.frankensteinImport());
    }

    // IF every desk action planned the windows even after a newer one asked again, THEN quick decisions would pile
    // seconds-long plans on the background pool that the next action then waits behind.
    @Test
    void refresh_overtakenBeforeItStarts_readsNoTally() {
        final ScriptedProofreadProgress progress = new ScriptedProofreadProgress();
        final QueuedExecutor held = new QueuedExecutor();
        final ProofreadStanding standing = onFx(() -> new ProofreadStanding(
                new ProofreadStanding.Ports(progress, new ModelBatchSize(models, settings)),
                settings,
                current,
                mirror,
                held,
                Runnable::run,
                FXCollections.observableArrayList()));
        held.runAll();

        onFx(() -> {
            standing.refresh();
            standing.refresh();
            return null;
        });
        held.runAll();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(progress.tallyReads()).isEqualTo(1);
    }
}
