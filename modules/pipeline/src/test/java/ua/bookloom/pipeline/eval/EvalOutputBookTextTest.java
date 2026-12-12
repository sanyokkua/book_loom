package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EvalOutputBookTextTest {

    private static final Path REPO = Path.of("/work/repo");

    @Test
    void isSafeForBookText_insideTheIgnoredFolder_isAllowed() {
        assertThat(EvalOutput.isSafeForBookText(REPO.resolve(".temporary_context/eval-artifacts/runs/a"), REPO))
                .isTrue();
    }

    @Test
    void isSafeForBookText_elsewhereInTheCheckout_isRefused() {
        assertThat(EvalOutput.isSafeForBookText(REPO.resolve("build/out"), REPO))
                .isFalse();
        assertThat(EvalOutput.isSafeForBookText(REPO.resolve(".temporary_context/../docs"), REPO))
                .isFalse();
    }

    @Test
    void isSafeForBookText_outsideTheCheckout_isRefused() {
        assertThat(EvalOutput.isSafeForBookText(Path.of("/work/other/out"), REPO))
                .isFalse();
        assertThat(EvalOutput.isSafeForBookText(Path.of("/work/repo-two/.temporary_context/out"), REPO))
                .isFalse();
    }

    // Proves a link under the ignored folder that points back into the checkout is refused, whether or not the target
    // exists.
    @Test
    void isSafeForBookText_linkUnderIgnoredFolderPointsIntoCheckout_isRefused(@TempDir final Path repo)
            throws IOException {
        Files.createDirectories(repo.resolve("docs"));
        Files.createDirectories(repo.resolve(".temporary_context"));
        final Path link = Files.createSymbolicLink(repo.resolve(".temporary_context/link"), repo.resolve("docs"));

        assertThat(EvalOutput.isSafeForBookText(link.resolve("x"), repo)).isFalse();
        assertThat(EvalOutput.isSafeForBookText(repo.resolve(".temporary_context/real/x"), repo))
                .isTrue();
    }
}
