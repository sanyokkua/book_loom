package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.api.pipeline.QualityDial;

/**
 * The fixed real-book blind panel's two arms on the owner's pinned book (design D1): the app's own chain and a bare
 * ask by the same model, written as the history runs {@code panel-app} and {@code panel-plain}. Local-only:
 * {@code BOOKLOOM_EVAL_SUITE=panel BOOKLOOM_EVAL_URL=… BOOKLOOM_PANEL_DIR=<owner folder> BOOKLOOM_EVAL_PANEL=panel-en-uk
 * BOOKLOOM_EVAL_OUT_DIR=<dir under .temporary_context/ or outside the repository> ./gradlew :pipeline:promptEval --tests '*PanelEvalTest'}.
 * {@code BOOKLOOM_EVAL_MODEL}, {@code BOOKLOOM_EVAL_DIAL} (default {@code BALANCED}) and the provider settings pass
 * through. The output directory holds book text, so a directory inside the checkout is refused unless it lies under the git-ignored {@code .temporary_context/}, and so is a pinned file
 * whose hash differs from its manifest.
 */
@Slf4j
@Tag("promptEval")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_SUITE", matches = "panel")
class PanelEvalTest {

    @Test
    void panel_realModel_writesTheAppAndPlainRuns() throws IOException, URISyntaxException {
        final Path panelDir =
                Path.of(required("BOOKLOOM_PANEL_DIR")).toAbsolutePath().normalize();
        final String panel = required("BOOKLOOM_EVAL_PANEL");
        assertThat(panel).as("BOOKLOOM_EVAL_PANEL").matches("panel-en-uk|panel-ru-uk");
        final Path outDir =
                Path.of(required("BOOKLOOM_EVAL_OUT_DIR")).toAbsolutePath().normalize();
        assertThat(EvalOutput.isSafeForBookText(outDir, EvalProvenance.repoRoot()))
                .as(
                        "BOOKLOOM_EVAL_OUT_DIR must lie outside the repository or under its .temporary_context/: the exports hold book text")
                .isTrue();
        final DatasetManifest stored = pinnedManifest(panel, panelDir);
        Files.createDirectories(outDir);

        final String model = env("BOOKLOOM_EVAL_MODEL", PromptEvalTest.DEFAULT_MODEL);
        final BookRunner.Options bookOptions = bookOptions(stored, panelDir, panel, outDir);

        new PanelRunner(new PanelRunner.Options(
                        bookOptions,
                        PanelSample.read(panelDir.resolve(panel).resolve("sample.json")),
                        panel,
                        Path.of("build", "reports", "promptEval"),
                        EvalOutput.historyRoot(System.getenv(), EvalProvenance.repoRoot())
                                .orElse(null)))
                .run(PromptEvalTest.chatModel(model), model);

        log.info("Panel eval done panel={} model={}", panel, model);
    }

    private static BookRunner.Options bookOptions(
            final DatasetManifest stored, final Path panelDir, final String panel, final Path outDir) {
        final int dash = stored.pair().indexOf('-');
        final Path book = panelDir.resolve(stored.files().stream()
                .map(DatasetManifest.FileHash::path)
                .filter(path -> path.startsWith(panel + "/book."))
                .findFirst()
                .orElseThrow());
        final QualityDial dial =
                QualityDial.valueOf(env("BOOKLOOM_EVAL_DIAL", "BALANCED").toUpperCase(Locale.ROOT));
        return new BookRunner.Options(
                book,
                outDir,
                stored.pair().substring(0, dash),
                stored.pair().substring(dash + 1),
                dial,
                EvalWindow.window());
    }

    // Refuses a run when an owner file's hash, or the list of files, differs from the committed manifest.
    private DatasetManifest pinnedManifest(final String panel, final Path panelDir) throws URISyntaxException {
        final Path folder = Path.of(Objects.requireNonNull(
                        getClass().getResource("/eval/datasets/" + panel), "no manifest folder for " + panel)
                .toURI());
        final DatasetManifest stored = DatasetManifest.load(folder);
        final DatasetManifest current = DatasetManifest.of(folder, panelDir);
        assertThat(current.rootHash())
                .as(panel + " owner files differ from the manifest")
                .isEqualTo(stored.rootHash());
        assertThat(current.files()).as(panel + " listed files").isEqualTo(stored.files());
        return stored;
    }

    private static String required(final String name) {
        final String value = System.getenv(name);
        assertThat(value).as(name).isNotBlank();
        return value;
    }

    private static String env(final String name, final String fallback) {
        final String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}
