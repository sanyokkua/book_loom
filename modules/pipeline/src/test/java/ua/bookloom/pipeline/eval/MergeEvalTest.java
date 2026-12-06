package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.pipeline.eval.CaseRecord.Entry;

/**
 * The merge-at-Max pass measured by a replayed fork (design D22), on the owner's two pinned books. Arm A
 * ({@code BOOKLOOM_MERGE_ARM=a}) runs each book at the dial and records every model call; arm B ({@code b}, on the
 * code with the merge pass, {@code BOOKLOOM_MERGE_RECORDING=<arm A's out dir>}) runs the same books on a fresh import,
 * replays arm A's replies for the calls before the Proofread stage and answers the rest live. Each arm is one history
 * run, {@code merge-a} or {@code merge-b}, whose cases are arm A's marked ids. Local-only:
 * {@code BOOKLOOM_EVAL_SUITE=merge BOOKLOOM_PANEL_DIR=<owner folder> BOOKLOOM_EVAL_OUT_DIR=<dir under .temporary_context/>
 * BOOKLOOM_MERGE_ARM=a ./gradlew :pipeline:promptEval --tests '*MergeEvalTest'}, or through
 * {@code scripts/eval-matrix.sh --suite merge}. {@code BOOKLOOM_EVAL_MODEL} and {@code BOOKLOOM_EVAL_DIAL} (default
 * {@code MAX}) pass through.
 */
@Slf4j
@Tag("promptEval")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_SUITE", matches = "merge")
class MergeEvalTest {

    private static final List<String> DATASETS = List.of("merge-en-uk", "merge-ru-uk");

    @Test
    void merge_realModel_writesTheArmsRun() {
        final Path panelDir =
                Path.of(required("BOOKLOOM_PANEL_DIR")).toAbsolutePath().normalize();
        final Path outDir = safeOutDir();
        final MergeRunner.Arm arm =
                MergeRunner.Arm.valueOf(required("BOOKLOOM_MERGE_ARM").toUpperCase(Locale.ROOT));
        final Path recording = arm == MergeRunner.Arm.B
                ? Path.of(required("BOOKLOOM_MERGE_RECORDING")).toAbsolutePath().normalize()
                : null;
        final QualityDial dial =
                QualityDial.valueOf(env("BOOKLOOM_EVAL_DIAL", "MAX").toUpperCase(Locale.ROOT));
        final String modelName = env("BOOKLOOM_EVAL_MODEL", PromptEvalTest.DEFAULT_MODEL);
        final ChatModel model = PromptEvalTest.chatModel(modelName);
        final List<DatasetManifest> manifests =
                DATASETS.stream().map(id -> pinned(id, panelDir)).toList();

        final List<Entry> entries = manifests.stream()
                .flatMap(manifest -> runDataset(manifest, panelDir, outDir, arm, recording, dial, model, modelName))
                .toList();

        MergeRunner.writeHistory(
                arm,
                modelName,
                dial,
                Path.of("build", "reports", "promptEval"),
                EvalOutput.historyRoot(System.getenv(), EvalProvenance.repoRoot()),
                entries);
        log.info("Merge eval done arm={} model={} cases={}", arm, modelName, entries.size());
    }

    private static Path safeOutDir() {
        final Path outDir =
                Path.of(required("BOOKLOOM_EVAL_OUT_DIR")).toAbsolutePath().normalize();
        assertThat(EvalOutput.isSafeForBookText(outDir, EvalProvenance.repoRoot()))
                .as("BOOKLOOM_EVAL_OUT_DIR must lie under the repository's .temporary_context/: the exports hold book"
                        + " text")
                .isTrue();
        return outDir;
    }

    private static Stream<Entry> runDataset(
            final DatasetManifest manifest,
            final Path panelDir,
            final Path outDir,
            final MergeRunner.Arm arm,
            final Path recording,
            final QualityDial dial,
            final ChatModel model,
            final String modelName) {
        final Path datasetOut = createDirectories(outDir.resolve(manifest.id()));
        final MergeRunner.Options options = new MergeRunner.Options(
                panelDir.resolve(manifest.id()).resolve("book.epub"),
                datasetOut,
                manifest.pair(),
                dial,
                EvalWindow.window(),
                arm,
                recording == null ? null : recording.resolve(manifest.id()));
        final MergeRunner.Outcome outcome = new MergeRunner(options).run(model, modelName);
        assertThat(outcome.mismatches())
                .as(manifest.id() + " replay mismatches")
                .isEmpty();
        assertThat(outcome.wentLive()).as(manifest.id() + " went live").isTrue();
        final List<String> ids = arm == MergeRunner.Arm.A ? outcome.marked() : MergeRunner.readIds(options.recording());
        return MergeRunner.cases(manifest.pair(), ids, outcome).stream();
    }

    private static DatasetManifest pinned(final String dataset, final Path panelDir) {
        try {
            final Path folder = Path.of(Objects.requireNonNull(
                            MergeEvalTest.class.getResource("/eval/datasets/" + dataset),
                            "no manifest folder for " + dataset)
                    .toURI());
            final DatasetManifest stored = DatasetManifest.load(folder);
            final DatasetManifest current = DatasetManifest.of(folder, panelDir);
            assertThat(current.rootHash())
                    .as(dataset + " owner files differ from the manifest")
                    .isEqualTo(stored.rootHash());
            assertThat(current.files()).as(dataset + " listed files").isEqualTo(stored.files());
            return stored;
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path createDirectories(final Path dir) {
        try {
            return Files.createDirectories(dir);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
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
