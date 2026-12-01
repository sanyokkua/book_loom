package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.DisplayText;

/**
 * The fixed real-book blind panel's two arms on the owner's pinned book (design D1): the app's own chain and a bare
 * ask by the same model, written as the history runs {@code panel-app} and {@code panel-plain}. Local-only:
 * {@code BOOKLOOM_EVAL_SUITE=panel BOOKLOOM_EVAL_URL=… BOOKLOOM_PANEL_DIR=<owner folder> BOOKLOOM_EVAL_PANEL=panel-en-uk
 * BOOKLOOM_EVAL_OUT_DIR=<dir under .temporary_context/ or outside the repository> ./gradlew :pipeline:promptEval --tests '*PanelEvalTest'}.
 * {@code BOOKLOOM_EVAL_MODEL}, {@code BOOKLOOM_EVAL_DIAL} (default {@code BALANCED}) and the provider settings pass
 * through. The output directory holds book text, so a directory inside the checkout is refused unless it lies under the git-ignored {@code .temporary_context/}, and so is a pinned file
 * whose hash differs from its manifest.
 *
 * <p>The one-off draw of a panel's {@code sample.json} (design D1, "Sample rule") runs instead of the arms with
 * {@code BOOKLOOM_PANEL_DRAW=1 BOOKLOOM_EVAL_SUITE=panel BOOKLOOM_PANEL_DIR=<owner folder> BOOKLOOM_EVAL_PANEL=panel-en-uk
 * ./gradlew :pipeline:promptEval --tests '*PanelEvalTest'}; it needs no model and refuses to replace a file.
 */
@Slf4j
@Tag("promptEval")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_SUITE", matches = "panel")
class PanelEvalTest {

    private static final int DRAW_PER_KIND = 50;

    @Test
    @EnabledIfEnvironmentVariable(named = "BOOKLOOM_PANEL_DRAW", matches = "1")
    void panel_drawEnabled_writesTheSampleFile() throws IOException {
        final Path panelDir =
                Path.of(required("BOOKLOOM_PANEL_DIR")).toAbsolutePath().normalize();
        final String panel = required("BOOKLOOM_EVAL_PANEL");
        assertThat(panel).as("BOOKLOOM_EVAL_PANEL").matches("panel-en-uk|panel-ru-uk");
        final String language = panel.substring("panel-".length(), panel.indexOf('-', "panel-".length()));
        final DocumentPort documents =
                Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);
        final Document book =
                ExportedBooks.open(documents, listedBook(DatasetManifest.loadBundled(panel), panelDir, panel));

        final PanelSample sample = PanelDraw.draw(book, language, PanelDraw.SEED, DRAW_PER_KIND);
        final Path file = panelDir.resolve(panel).resolve("sample.json");
        PanelDraw.write(sample, file);

        final PanelSample stored = PanelSample.read(file);
        final Map<String, String> ids = book.units().stream()
                .flatMap(unit -> unit.segments().stream())
                .collect(Collectors.toMap(Segment::id, Segment::masked));
        assertThat(new HashSet<>(stored.segmentIds())).hasSize(2 * DRAW_PER_KIND);
        assertThat(ids.keySet()).containsAll(stored.segmentIds());
        assertThat(stored.segmentIds().stream().filter(id -> PanelDraw.isSpeech(DisplayText.of(ids.get(id)), language)))
                .hasSize(DRAW_PER_KIND);
        log.info(
                "Panel sample written panel={} ids={}",
                panel,
                stored.segmentIds().size());
    }

    @Test
    @DisabledIfEnvironmentVariable(named = "BOOKLOOM_PANEL_DRAW", matches = "1")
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
                                .orElse(null),
                        panel))
                .run(PromptEvalTest.chatModel(model), model);

        log.info("Panel eval done panel={} model={}", panel, model);
    }

    private static Path listedBook(final DatasetManifest manifest, final Path panelDir, final String panel) {
        return panelDir.resolve(manifest.files().stream()
                .map(DatasetManifest.FileHash::path)
                .filter(path -> path.startsWith(panel + "/book."))
                .findFirst()
                .orElseThrow());
    }

    private static BookRunner.Options bookOptions(
            final DatasetManifest stored, final Path panelDir, final String panel, final Path outDir) {
        final int dash = stored.pair().indexOf('-');
        final Path book = listedBook(stored, panelDir, panel);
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
