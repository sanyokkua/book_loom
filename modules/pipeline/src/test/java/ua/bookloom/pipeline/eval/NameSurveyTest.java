package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.ProjectServices;
import ua.bookloom.pipeline.SourceLanguage;
import ua.bookloom.pipeline.glossary.NameCandidate;
import ua.bookloom.pipeline.glossary.SurveyScan;
import ua.bookloom.pipeline.index.BookIndex;
import ua.bookloom.pipeline.project.OpenProjects;

/**
 * Local-only survey of the name candidates the names pass would propose, over every book under
 * {@code BOOKLOOM_SURVEY_DIR} (one folder, or several joined by the path separator; no model). Each book is opened as the window does (the import service, so the source
 * language is the app's own preselection) and scanned as the names pass scans it. Output goes to
 * {@code BOOKLOOM_SURVEY_OUT} (default {@code .temporary_context/name-survey}): {@code candidates.jsonl} and
 * {@code books.jsonl}, books named only by a hash of their path. Run:
 * {@code BOOKLOOM_SURVEY_DIR=... ./gradlew :pipeline:corpus --tests '*NameSurveyTest'}.
 */
@Slf4j
@Tag("corpus")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_SURVEY_DIR", matches = ".+")
class NameSurveyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> EXTENSIONS = List.of(".epub", ".fb2", ".md", ".txt");
    private static final int HASH_CHARS = 10;

    /** One book's outcome: its language and candidates, or why it was skipped. */
    private record Surveyed(
            @Nullable String language,
            List<NameCandidate> candidates,
            @Nullable String error) {}

    @Test
    void survey_library_writesCandidatesAndBooks() throws IOException {
        final Path out = outDir();
        final List<Path> books = new ArrayList<>();
        final String roots = Objects.requireNonNull(System.getenv("BOOKLOOM_SURVEY_DIR"));
        for (final String root :
                Pattern.compile(File.pathSeparator).splitAsStream(roots).toList()) {
            books.addAll(booksUnder(Path.of(root)));
        }
        log.info("Name survey start books={} out={}", books.size(), out);
        int failed = 0;
        long candidates = 0;
        try (BufferedWriter candidateFile = Files.newBufferedWriter(out.resolve("candidates.jsonl"));
                BufferedWriter bookFile = Files.newBufferedWriter(out.resolve("books.jsonl"))) {
            for (final Path book : books) {
                final String hash = hashOf(book);
                final Surveyed surveyed = survey(book);
                failed += surveyed.error() == null ? 0 : 1;
                candidates += surveyed.candidates().size();
                writeBook(bookFile, hash, book, surveyed);
                writeCandidates(candidateFile, hash, surveyed);
            }
        }
        log.info("Name survey end books={} failed={} candidates={}", books.size(), failed, candidates);
        assertThat(books).isNotEmpty();
    }

    private static Path outDir() throws IOException {
        final Path repoRoot = EvalProvenance.repoRoot();
        final String asked = System.getenv("BOOKLOOM_SURVEY_OUT");
        final Path dir =
                asked == null || asked.isBlank() ? repoRoot.resolve(".temporary_context/name-survey") : Path.of(asked);
        assertThat(EvalOutput.isSafeForBookText(dir, repoRoot))
                .as("survey output stays under .temporary_context: " + dir)
                .isTrue();
        return Files.createDirectories(dir);
    }

    private static List<Path> booksUnder(final Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> EXTENSIONS.stream()
                            .anyMatch(ext -> path.getFileName()
                                    .toString()
                                    .toLowerCase(Locale.ROOT)
                                    .endsWith(ext)))
                    .sorted()
                    .toList();
        }
    }

    // One failing book is logged and skipped; the sweep goes on.
    private static Surveyed survey(final Path book) {
        log.debug("Name survey opens book hash={}", hashOf(book));
        try {
            return open(book);
        } catch (RuntimeException | StackOverflowError e) {
            log.warn("Name survey skipped book hash={}", hashOf(book), e);
            return new Surveyed(null, List.of(), e.getClass().getSimpleName());
        }
    }

    private static Surveyed open(final Path book) {
        final Injector injector = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule());
        final DocumentPort documents = injector.getInstance(DocumentPort.class);
        final OpenProjects open = injector.getInstance(OpenProjects.class);
        final Result<ImportedBook> imported = ProjectServices.service(
                        injector,
                        documents,
                        injector.getInstance(ProjectRepository.class),
                        injector.getInstance(SegmentRepository.class),
                        open)
                .create(book);
        final String id =
                imported.isOk() ? Objects.requireNonNull(imported.data()).projectId() : null;
        if (id == null) {
            return new Surveyed(null, List.of(), refusal(imported));
        }
        final Document document = Objects.requireNonNull(open.get(id), "open document");
        final BookIndex index = Objects.requireNonNull(open.index(id), "book index");
        final ImportedBook data = Objects.requireNonNull(imported.data());
        final String language = SourceLanguage.forAnalysis(
                data.brief() == null ? null : data.brief().sourceLanguage(), document);
        final List<NameCandidate> found = SurveyScan.forNamesPass(index, language);
        documents.close(document);
        log.debug("Name survey scanned hash={} language={} candidates={}", hashOf(book), language, found.size());
        return new Surveyed(language, found, null);
    }

    private static String refusal(final Result<ImportedBook> imported) {
        return imported.isErr()
                ? "import " + Objects.requireNonNull(imported.error()).code()
                : "refused "
                        + Objects.requireNonNull(imported.data()).inspection().verdict();
    }

    private static void writeBook(final BufferedWriter out, final String hash, final Path book, final Surveyed result)
            throws IOException {
        final ObjectNode line = MAPPER.createObjectNode()
                .put("book", hash)
                .put("path", book.toString())
                .put("lang", result.language())
                .put("candidates", result.candidates().size())
                .put("error", result.error());
        out.write(line.toString());
        out.newLine();
    }

    private static void writeCandidates(final BufferedWriter out, final String hash, final Surveyed result)
            throws IOException {
        for (final NameCandidate candidate : result.candidates()) {
            final ObjectNode line = MAPPER.createObjectNode()
                    .put("book", hash)
                    .put("lang", result.language())
                    .put("term", candidate.term())
                    .put("count", candidate.count())
                    .put("readingOnly", candidate.readingOnly());
            out.write(line.toString());
            out.newLine();
        }
    }

    private static String hashOf(final Path book) {
        try {
            final byte[] digest = MessageDigest.getInstance("SHA-1")
                    .digest(book.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, HASH_CHARS);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
