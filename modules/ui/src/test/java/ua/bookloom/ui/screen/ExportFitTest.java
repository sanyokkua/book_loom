package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.ProofreadSummary;
import ua.bookloom.api.pipeline.ProofreadTally;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.api.pipeline.SourceFallback;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.FitProbe;
import ua.bookloom.ui.ReviewFixtures;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * The Export screen of a partly translated book, in English and Ukrainian: the tiles, the buttons and every line that
 * says what will be written in the source language, to review or kept as is are whole, and so is the line naming a
 * segment written in its source after the export.
 */
class ExportFitTest extends ExportScreenTestBase {

    // Absolute, as a chooser hands it over: a relative path would be shown against the working folder.
    private static final Path EPUB = Path.of("/books/Frankenstein.epub");

    // IF a long Ukrainian line about untranslated segments were cut, THEN the person would not know what is written.
    @ParameterizedTest(name = "{0} at {1} x {2}")
    @CsvSource({"en, 944, 600", "uk, 944, 600", "en, 1920, 700", "uk, 1920, 700"})
    void screen_partialBookWithEveryLine_cutsNothing(final String language, final double width, final double height)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        desk.willAnswerCounts(new ReviewCounts(142, 50, 0, 6, 6, 30, 2, 3, 4));
        openAndShowExport(EPUB);
        awaitFx(() -> exports().exportAvailable().get());
        resizeScene(width, height);
        exportService()
                .reportWith(new ExportReport(
                        Path.of("/books/Frankenstein.uk.epub"),
                        9,
                        1,
                        0,
                        0,
                        9,
                        0,
                        List.of(),
                        10,
                        ProofreadSummary.NONE,
                        0,
                        List.of(new SourceFallback("part0009.html:1", "ch12 · p02"))));
        onFx(() -> button("export-run").fire());
        awaitFx(() -> exports().outcome().get() != null);

        final List<String> cut = ThemeTestSupport.onFx(() -> FitProbe.cutParts(scene.getRoot()));

        assertThat(cut).as("parts drawn shorter than their words").isEmpty();
    }

    // IF the four warnings wrapped badly in Ukrainian, THEN the person would miss which one blocks what.
    @ParameterizedTest(name = "{0} at {1} x {2}")
    @CsvSource({"en, 944, 600", "uk, 944, 600"})
    void screen_allWarningBanners_cutNothing(final String language, final double width, final double height)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        proofread.tallyIs(new ProofreadTally(1, 120, 40, 41));
        exportService().openWorkIs(new ExportOpenWork(4, 3, List.of("Велемир", "Mara Quill"), 2, null));
        desk.willAnswerCounts(new ReviewCounts(142, 50, 0, 2, 6, 30, 2, 2, 0));
        openAndShowExport(EPUB);
        awaitFx(() -> exports().exportAvailable().get());
        resizeScene(width, height);
        awaitFx(() -> isShown("export-banner-proofread") && isShown("export-banner-open-marks"));

        final List<String> cut = ThemeTestSupport.onFx(() -> FitProbe.cutParts(scene.getRoot()));

        assertThat(isShown("export-banner-partial")).isTrue();
        assertThat(isShown("export-banner-waiting-fact")).isTrue();
        assertThat(isShown("export-banner-no-translation")).isTrue();
        assertThat(cut).as("parts drawn shorter than their words").isEmpty();
    }

    // IF the fold's long summary or a long row were cut, THEN the person would not see which name is spelled two ways.
    @ParameterizedTest(name = "{0} at {1} x {2}, open {3}")
    @CsvSource({
        "en, 944, 600, false",
        "uk, 944, 600, false",
        "en, 944, 600, true",
        "uk, 944, 600, true",
        "uk, 1920, 700, true"
    })
    void screen_renderingsFold_cutsNothing(
            final String language, final double width, final double height, final boolean open)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        exportService().openWorkIs(new ExportOpenWork(0, 0, List.of(), 0, longReport()));
        desk.willAnswerCounts(new ReviewCounts(142, 50, 0, 2, 6, 30, 2, 2, 0));
        openAndShowExport(EPUB);
        awaitFx(() -> isShown("export-renderings"));
        resizeScene(width, height);
        onFx(() -> ((TitledPane) required("export-renderings")).setExpanded(open));

        final List<String> cut = ThemeTestSupport.onFx(() -> FitProbe.cutParts(scene.getRoot()));

        assertThat(cut).as("parts drawn shorter than their words").isEmpty();
    }

    // IF the tiles took their pref widths plus a share of the rest, THEN four boxes in one row would differ in width.
    @ParameterizedTest(name = "{0} at {1} x {2}")
    @CsvSource({"en, 944, 600", "uk, 944, 600"})
    void tiles_englishAndUkrainian_haveEqualWidths(final String language, final double width, final double height)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        desk.willAnswerCounts(new ReviewCounts(142, 50, 0, 6, 6, 30, 2, 3, 4));
        openAndShowExport(EPUB);
        awaitFx(() -> exports().exportAvailable().get());
        resizeScene(width, height);

        assertThat(tileWidths())
                .as("before an export")
                .allSatisfy(w -> assertThat(w).isCloseTo(tileWidths().getFirst(), within(0.5)));
        exportService().reportWith(report(Path.of("/books/Frankenstein.uk.epub"), List.of(), ProofreadSummary.NONE));
        onFx(() -> button("export-run").fire());
        awaitFx(() -> exports().outcome().get() != null);

        assertThat(tileWidths())
                .as("after an export")
                .allSatisfy(w -> assertThat(w).isCloseTo(tileWidths().getFirst(), within(0.5)));
    }

    private List<Double> tileWidths() {
        return ThemeTestSupport.onFx(
                () -> List.of("export-written", "export-auto", "export-reviewed", "export-valid").stream()
                        .map(id -> required(id).getLayoutBounds().getWidth())
                        .toList());
    }

    // IF the read-only original were a different height from the field beside it, THEN the pair would not line up.
    // One-line values only: a text field cannot grow, so a wrapped original is taller by design.
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"en", "uk"})
    void titleFields_originalAndTranslated_haveOneHeight(final String language) throws TimeoutException {
        useLocale(Locale.forLanguageTag(language));
        desk.willAnswerSegment(
                ReviewFixtures.metadata("aux:title", SegmentStatus.ACCEPTED, "Amber Tide", "Бурштиновий Приплив"));
        desk.willAnswerSegment(
                ReviewFixtures.metadata("aux:creator:0", SegmentStatus.ACCEPTED, "Ann Hale", "Анна Гейл"));
        openAndShowExport(EPUB);
        awaitFx(() -> "Бурштиновий Приплив".equals(((TextField) required("export-book-title")).getText()));

        assertThat(heightOf("export-book-title-original")).isCloseTo(heightOf("export-book-title"), within(0.5));
        assertThat(heightOf("export-book-author-original")).isCloseTo(heightOf("export-book-author"), within(0.5));
    }

    private double heightOf(final String id) {
        return ThemeTestSupport.onFx(() -> required(id).getLayoutBounds().getHeight());
    }

    private static RenderingReport longReport() {
        return new RenderingReport(
                List.of(
                        new Row(
                                "Velk",
                                TermType.PLACE,
                                1426,
                                List.of(
                                        new Rendering("Велк", 1015),
                                        new Rendering("Вельк", 311),
                                        new Rendering("Велька", 100)),
                                State.SPLIT),
                        new Row("Marrow Lane of the Seven Bridges", TermType.PLACE, 12, List.of(), State.NONE),
                        new Row(
                                "Mara Quill",
                                TermType.CHARACTER,
                                40,
                                List.of(new Rendering("Мара Квілл", 40)),
                                State.AGREED),
                        new Row("Orrin", TermType.CHARACTER, 31, List.of(new Rendering("Оррін", 31)), State.AGREED)),
                1380,
                46,
                0,
                0);
    }
}
