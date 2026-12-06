package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import javafx.scene.image.ImageView;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.LanguageEvidence;
import ua.bookloom.ui.BookFixtures;

/**
 * The "About this book" card of an open book, read from the real scene: which rows it holds, what each says, and the
 * cover it draws. Split from {@link ImportScreenTest}, which keeps the screen's states and its actions.
 */
class ImportCardScreenTest extends ImportScreenTestBase {

    @TempDir
    private Path dir;

    static Stream<Arguments> bookWithFewerFields() {
        return Stream.of(
                Arguments.of(
                        "notes.txt",
                        BookFormat.TXT,
                        null,
                        null,
                        null,
                        List.of("file", "format", "chapters", "drm"),
                        List.of("titleAuthor", "declaredLang")),
                Arguments.of(
                        "notes.md",
                        BookFormat.MARKDOWN,
                        null,
                        null,
                        null,
                        List.of("file", "format", "chapters", "drm"),
                        List.of("titleAuthor", "declaredLang")),
                Arguments.of(
                        "titled.md",
                        BookFormat.MARKDOWN,
                        null,
                        "Dune",
                        null,
                        List.of("file", "format", "titleAuthor", "chapters", "drm"),
                        List.of("declaredLang")));
    }

    // IF the card omitted a row the parse carries, showed one it does not, or offered no way on, THEN the screen would
    // misreport the book.
    @Test
    void card_enBookOpened_showsEverySixRowsAndContinueAndNoRefusal() throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinInspected()));
        openImport();

        openBook(source);

        openFold();
        assertThat(isShown("import-card")).isTrue();
        assertThat(idsStartingWith("import-row-"))
                .containsExactlyInAnyOrder(
                        "import-row-file",
                        "import-row-format",
                        "import-row-titleAuthor",
                        "import-row-declaredLang",
                        "import-row-chapters",
                        "import-row-drm");
        assertThat(optional("import-continue")).isNotNull();
        assertThat(button("import-continue").isDisable()).isFalse();
        assertThat(textOf("import-verdict-text")).startsWith("BookLoom can translate this book");
        assertThat(optional("import-verdict-choose")).isNull();
        assertThat(optional("import-verdict-bar")).isNull();
    }

    // IF a row reported the wrong value, THEN the person would see a different book from the one they opened.
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "file | Frankenstein.epub",
                "format | EPUB 2.0",
                "titleAuthor | Frankenstein · Mary Shelley",
                "declaredLang | English (en)",
                "chapters | 11 · about 78,200 words",
                "drm | none"
            })
    void card_enBookOpened_rowShowsItsValue(final String row, final String expected) throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinInspected()));
        openImport();

        openBook(source);

        assertThat(textOf("import-row-" + row)).contains(expected);
    }

    // IF the language row showed the raw declaration or the wrong name, THEN a person would be told a language the
    // application does not use; a tag the JDK names but the catalogue lacks must read like a catalogued one.
    @ParameterizedTest
    @CsvSource({"en-US, en, English (en)", "la, la, Latin (la)", "uk, uk, Ukrainian (uk)"})
    void card_declaredLanguage_isNamedInEnglishWithItsNormalizedTag(
            final String raw, final String declared, final String expected) throws TimeoutException {
        final Path source = dir.resolve("book.epub");
        projects.on(
                source,
                Result.ok(BookFixtures.inspected(
                        "p",
                        BookFormat.EPUB,
                        "3.0",
                        "T",
                        "A",
                        BookFixtures.evidence(raw, declared, declared, LanguageEvidence.Verdict.MATCH),
                        1,
                        10,
                        0,
                        0,
                        null)));
        openImport();

        openBook(source);

        assertThat(textOf("import-row-declaredLang")).contains(expected);
        assertThat(textOf("import-verdict-text")).startsWith("BookLoom can translate this book");
    }

    // IF a book with a cover drew the placeholder, or one without drew a picture, THEN the card would misreport the
    // book.
    @Test
    void card_bookWithACover_drawsThePictureNotThePlaceholder() throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinInspected()));
        openImport();

        openBook(source);

        assertThat(optional("import-cover")).isInstanceOf(ImageView.class);
        assertThat(optional("import-cover-placeholder")).isNull();
    }

    @Test
    void card_bookWithoutACover_drawsTheNeutralPlaceholder() throws TimeoutException {
        final Path source = dir.resolve("notes.txt");
        projects.on(source, Result.ok(BookFixtures.imported("notes", BookFormat.TXT, null, null, null, 1)));
        openImport();

        openBook(source);

        assertThat(optional("import-cover")).isNull();
        assertThat(required("import-cover-none").getStyleClass()).contains("cover-placeholder");
    }

    // IF a book of 1,499 or 640 words were shown with another figure, THEN the approximate size would mislead; the
    // rounding itself is owned by WordCount, so this only pins that the chapters row uses it.
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "640|640",
                "999|999",
                "1000|about 1,000",
                "1499|about 1,500",
                "1500|about 1,500",
                "78214|about 78,200"
            })
    void card_wordFigure_isExactBelowAThousandAndRoundedToTheNearestHundredFromThere(
            final int words, final String expected) throws TimeoutException {
        final Path source = dir.resolve("book.epub");
        projects.on(
                source,
                Result.ok(BookFixtures.inspected(
                        "p",
                        BookFormat.EPUB,
                        "3.0",
                        null,
                        null,
                        BookFixtures.evidence(null, null, null, LanguageEvidence.Verdict.ABSENT),
                        1,
                        words,
                        0,
                        0,
                        null)));
        openImport();

        openBook(source);

        assertThat(textOf("import-row-chapters")).contains("1 · " + expected + " words");
    }

    // IF a row for an undeclared field were shown as a placeholder, THEN the card would state something the file never
    // said; the row must be absent and nothing must be reported as an error.
    @ParameterizedTest(name = "{0}")
    @MethodSource("bookWithFewerFields")
    void card_bookDeclaringLittle_omitsTheUndeclaredRowsAndShowsNoError(
            final String fileName,
            final BookFormat format,
            final @Nullable String lang,
            final @Nullable String title,
            final @Nullable String author,
            final List<String> presentRows,
            final List<String> absentRows)
            throws TimeoutException {
        final Path source = dir.resolve(fileName);
        projects.on(source, Result.ok(BookFixtures.imported(fileName, format, lang, title, author, 4, 2)));
        openImport();

        openBook(source);

        assertThat(idsStartingWith("import-row-"))
                .containsExactlyInAnyOrderElementsOf(
                        presentRows.stream().map(row -> "import-row-" + row).toList())
                .doesNotContainAnyElementsOf(
                        absentRows.stream().map(row -> "import-row-" + row).toList());
        assertThat(textOf("import-verdict-text")).startsWith("BookLoom can translate this book");
        assertThat(optional("import-continue")).isNotNull();
    }

    // IF the card kept the mockup's valid badge or a source-language override, THEN it would claim a validation nothing
    // performs and offer a correction the brief owns.
    @Test
    void card_enBookOpened_hasNoValidBadgeAndNoLanguageOverride() throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinInspected()));
        openImport();

        openBook(source);

        assertThat(textOf("import-card")).doesNotContainIgnoringCase("valid").doesNotContainIgnoringCase("override");
        assertThat(required("import-screen").lookupAll(".combo-box, .choice-box, .toggle-button"))
                .isEmpty();
    }
}
