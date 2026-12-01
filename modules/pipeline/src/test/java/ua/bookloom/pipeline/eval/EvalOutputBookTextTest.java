package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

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
    void isSafeForBookText_outsideTheCheckout_isAllowed() {
        assertThat(EvalOutput.isSafeForBookText(Path.of("/work/other/out"), REPO))
                .isTrue();
        assertThat(EvalOutput.isSafeForBookText(Path.of("/work/repo-two/out"), REPO))
                .isTrue();
    }
}
