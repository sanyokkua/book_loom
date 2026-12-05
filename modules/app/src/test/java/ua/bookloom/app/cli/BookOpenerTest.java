package ua.bookloom.app.cli;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.ProjectService;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.app.CoreModules;
import ua.bookloom.app.StartupContext;
import ua.bookloom.app.bootstrap.ReviewModeResolver;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.util.paths.AppEnvironment;
import ua.bookloom.util.paths.AppPaths;

/** A command-line run translates as a window run would: with no --quality the AI model's size chooses it. */
class BookOpenerTest {

    @TempDir
    private Path tempDir;

    @ParameterizedTest
    @CsvSource({
        "--from en, BALANCED, true",
        "--from en --quality max, MAX, false",
        "--from en --quality balanced, BALANCED, false"
    })
    void open_qualityFlag_savesTheDialOrLeavesItToTheModel(
            final String flags, final QualityDial dial, final boolean byModel) throws IOException {
        final Path book = Files.writeString(tempDir.resolve("Book.md"), "One.\n\nTwo.\n");
        final List<String> args = Stream.concat(Stream.of(book.toString()), Arrays.stream(flags.split(" ")))
                .toList();

        final BookBrief saved = Objects.requireNonNull(new BookOpener(core().getInstance(ProjectService.class))
                        .open(Objects.requireNonNull(
                                TranslateArguments.parse(args).data()))
                        .data())
                .brief();

        assertThat(saved.dial()).isEqualTo(dial);
        assertThat(saved.dialByModel()).isEqualTo(byModel);
    }

    private Injector core() throws IOException {
        final StartupContext startup = new StartupContext(
                AppPaths.of(
                        Files.createDirectories(tempDir.resolve("data")),
                        Files.createDirectories(tempDir.resolve("test-logs"))),
                AppEnvironment.DEV,
                ReviewModeResolver.resolve(name -> null, name -> null));
        return Guice.createInjector(new CoreModules(startup, new InMemoryPersistenceModule()));
    }
}
