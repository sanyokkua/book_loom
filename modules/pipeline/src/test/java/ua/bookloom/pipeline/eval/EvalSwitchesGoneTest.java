package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * No application source may read an eval switch, or a release could be steered by a variable.
 */
class EvalSwitchesGoneTest {

    private static final List<String> SWITCHES =
            List.of("BOOKLOOM_EVAL_" + "RULES", "bookloom.eval." + "rules", "BOOKLOOM_EVAL_" + "VARIANTS");

    @Test
    void sources_noEvalSwitch_remainsInMain() throws IOException {
        final Path modules = EvalProvenance.repoRoot().resolve("modules");

        assertThat(mainSources(modules))
                .isNotEmpty()
                .allSatisfy(file -> assertThat(read(file)).as(file.toString()).doesNotContain(SWITCHES));
    }

    // Walks only each module's src/main: a walk over the whole tree enters build/, where tests running beside this one
    // delete their temporary folders mid-walk (NoSuchFileException).
    private static List<Path> mainSources(final Path modules) throws IOException {
        try (Stream<Path> roots = Files.list(modules)) {
            return roots.map(module -> module.resolve("src/main"))
                    .filter(Files::isDirectory)
                    .flatMap(EvalSwitchesGoneTest::filesUnder)
                    .toList();
        }
    }

    private static Stream<Path> filesUnder(final Path root) {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException(root.toString(), e);
        }
    }

    private static String read(final Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(file.toString(), e);
        }
    }
}
