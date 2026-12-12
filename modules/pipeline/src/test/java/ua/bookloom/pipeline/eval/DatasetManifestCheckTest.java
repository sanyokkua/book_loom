package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DatasetManifestCheckTest {

    private static final String PANEL_DIR_VARIABLE = "BOOKLOOM_PANEL_DIR";
    private static final String HELLO_SHA256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";
    private static final String HELLO_ROOT_HASH = "2db69b8a944eea79eb93673ce833f9f51d195d3890a0474a9db91d85ce8bbd03";

    // An owner-data manifest points outside the repository, so it is checked only where that folder is named.
    static boolean checkable(final DatasetManifest stored, final @Nullable String panelDir) {
        return !stored.ownerData() || (panelDir != null && !panelDir.isBlank());
    }

    static boolean matchesStored(final Path folder, final @Nullable Path dataRoot) {
        final DatasetManifest stored = DatasetManifest.load(folder);
        final DatasetManifest recomputed = DatasetManifest.of(folder, dataRoot);
        return recomputed.files().equals(stored.files())
                && recomputed.rootHash().equals(stored.rootHash());
    }

    static Stream<Path> datasetFolders() throws IOException, URISyntaxException {
        final Path datasets = Path.of(
                DatasetManifestCheckTest.class.getResource("/eval/datasets").toURI());
        try (Stream<Path> dirs = Files.list(datasets)) {
            return dirs.filter(d -> Files.isRegularFile(d.resolve("manifest.json"))).sorted().toList().stream();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("datasetFolders")
    void manifest_everyDatasetFolder_hasFilesThatStillHashToTheirManifest(final Path folder) {
        final DatasetManifest stored = DatasetManifest.load(folder);
        final String panelDir = System.getenv(PANEL_DIR_VARIABLE);
        Assumptions.assumeTrue(checkable(stored, panelDir), stored.id() + " is owner data and no panel folder is set");

        final DatasetManifest recomputed = DatasetManifest.of(folder, panelDir == null ? null : Path.of(panelDir));

        assertThat(recomputed.files()).isEqualTo(stored.files());
        assertThat(recomputed.rootHash()).isEqualTo(stored.rootHash());
    }

    // The reference book's manifest names its twelve books and the four copies of its image, all invented data.
    @Test
    void manifest_articleGravity_listsTwelveBooksAndFourImagesOfInventedData() {
        final DatasetManifest manifest = DatasetManifest.loadBundled("article-gravity");

        assertThat(manifest.files()).hasSize(16);
        assertThat(manifest.files().stream().map(DatasetManifest.FileHash::path))
                .contains(
                        "datasets/article-gravity/en/gravity.md",
                        "datasets/article-gravity/fr/gravity.epub",
                        "datasets/article-gravity/ru/gravity.fb2",
                        "datasets/article-gravity/uk/Picture_of_earth.jpg");
        assertThat(manifest.pair()).isEqualTo("en-uk+en-ru+en-fr");
        assertThat(manifest.ownerData()).isFalse();
    }

    @Test
    void manifest_fileMissing_failsNamingThePath(@TempDir final Path root) throws IOException {
        final Path folder = Files.createDirectories(root.resolve("eval/datasets/demo"));
        Files.writeString(
                folder.resolve("manifest.json"),
                "{\"id\":\"demo\",\"version\":1,\"pair\":\"en-uk\",\"ownerData\":false,"
                        + "\"files\":[{\"path\":\"gone.txt\",\"sha256\":\"x\"}],\"rootHash\":\"x\"}");

        assertThatThrownBy(() -> DatasetManifest.of(folder))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("gone.txt");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void check_ownerDataManifestWithoutPanelDir_isSkipped(final @Nullable String panelDir, @TempDir final Path root)
            throws IOException {
        final Path folder = ownerFolder(root);

        assertThat(checkable(DatasetManifest.load(folder), panelDir)).isFalse();
        assertThat(checkable(DatasetManifest.loadBundled("article-gravity"), panelDir))
                .isTrue();
        assertThat(checkable(DatasetManifest.load(folder), "/some/folder")).isTrue();
    }

    @Test
    void check_ownerDataManifestWithChangedFile_fails(@TempDir final Path root) throws IOException {
        final Path folder = ownerFolder(root);
        final Path dataRoot = Files.createDirectories(root.resolve("data/panel-demo"));
        final Path book = dataRoot.resolve("book.epub");

        Files.writeString(book, "other");
        assertThat(matchesStored(folder, root.resolve("data"))).isFalse();

        Files.writeString(book, "hello");
        assertThat(matchesStored(folder, root.resolve("data"))).isTrue();
    }

    private static Path ownerFolder(final Path root) throws IOException {
        final Path folder = Files.createDirectories(root.resolve("eval/datasets/panel-demo"));
        Files.writeString(
                folder.resolve("manifest.json"),
                "{\"id\":\"panel-demo\",\"version\":1,\"pair\":\"en-uk\",\"ownerData\":true,"
                        + "\"files\":[{\"path\":\"panel-demo/book.epub\",\"sha256\":\"" + HELLO_SHA256 + "\"}],"
                        + "\"rootHash\":\"" + HELLO_ROOT_HASH + "\"}");
        return folder;
    }
}
