package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.ProofreadTally;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.ui.state.RunState;

/** Before Export book, the screen says how many segments will be written in the source language. */
class ExportBannersTest extends ExportScreenTestBase {

    private static final Path EPUB = Path.of("Frankenstein.epub");

    private static ExportOpenWork untranslated(final int count) {
        return new ExportOpenWork(0, 0, List.of(), count, null);
    }

    private void showWith(final ReviewCounts counts) throws TimeoutException {
        desk.willAnswerCounts(counts);
        openAndShowExport(EPUB);
        awaitFx(() -> exports().exportAvailable().get());
    }

    // IF the screen stayed silent, THEN a person would export a book with paragraphs in the source language unaware.
    @Test
    void banner_threeParagraphsExportWouldWriteInSource_warnsWithTheirNumber() throws TimeoutException {
        showWithWork(untranslated(3));

        awaitFx(() -> isShown("export-banner-no-translation"));

        assertThat(textOf("export-banner-no-translation"))
                .contains("3 segments have no translation and will be written in the source language."
                        + " Translate or edit them on the review desk.");
    }

    @Test
    void banner_oneParagraph_usesTheSingularForm() throws TimeoutException {
        showWithWork(untranslated(1));

        awaitFx(() -> isShown("export-banner-no-translation"));

        assertThat(textOf("export-banner-no-translation"))
                .contains("1 segment has no translation and will be written in the source language."
                        + " Translate or edit it on the review desk.");
    }

    @Test
    void banner_nothingWouldBeWrittenInSource_showsNoWarning() throws TimeoutException {
        showWithWork(untranslated(0));

        assertThat(isShown("export-banner-no-translation")).isFalse();
    }

    // IF an edited segment stayed in the number, THEN the warning would not follow the person's own work.
    @Test
    void banner_segmentEdited_isNotCounted() throws TimeoutException {
        showWithWork(untranslated(3));
        awaitFx(() -> isShown("export-banner-no-translation"));

        exportService().openWorkIs(untranslated(2));
        onFx(() -> mirror().review().publishDecided("edit", "ch12 · p02"));

        awaitFx(() -> textOf("export-banner-no-translation").contains("2 segments have no translation"));
        assertThat(textOf("export-banner-no-translation")).contains("2 segments have no translation");
    }

    // The number is export's own decision, not the count of flagged segments with no stored target.
    @Test
    void banner_refusedReplyFitToWrite_isNotCounted() throws TimeoutException {
        exportService().openWorkIs(untranslated(2));
        showWith(new ReviewCounts(10, 7, 0, 3, 0, 0, 0, 3, 0));
        awaitFx(() -> exports().figures().get() != null);

        awaitFx(() -> isShown("export-banner-no-translation"));

        assertThat(textOf("export-banner-no-translation")).contains("2 segments have no translation");
    }

    @Test
    void banner_translationWithLostMark_isCounted() throws TimeoutException {
        showWithWork(untranslated(1));

        awaitFx(() -> isShown("export-banner-no-translation"));

        assertThat(textOf("export-banner-no-translation")).contains("1 segment has no translation");
    }

    // IF the banner stayed while a run translates, THEN it would state a count that is still changing.
    @Test
    void banner_runTranslating_showsNoWarning() throws TimeoutException {
        showWithWork(untranslated(2));
        awaitFx(() -> isShown("export-banner-no-translation"));

        publish(RunState.RUNNING);

        assertThat(isShown("export-banner-no-translation")).isFalse();
    }

    @ParameterizedTest(name = "{0} segments in Ukrainian")
    @CsvSource({
        "1, 1 сегмент не має перекладу",
        "2, 2 сегменти не мають перекладу",
        "5, 5 сегментів не мають перекладу",
        "21, 21 сегмент не має перекладу",
    })
    void banner_ukrainianCounts_useTheirPluralForm(final int count, final String start) throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        showWithWork(untranslated(count));
        awaitFx(() -> isShown("export-banner-no-translation"));

        assertThat(textOf("export-banner-no-translation")).contains(start);
    }

    private void showWithWork(final ExportOpenWork work) throws TimeoutException {
        exportService().openWorkIs(work);
        showWith(counts(0));
        awaitFx(() -> exports().figures().get() != null);
    }

    // IF the screen stayed silent, THEN a person would think the Proofread stage had read the whole book.
    @Test
    void proofread_stoppedAt40Of120_banner() throws TimeoutException {
        proofread.tallyIs(new ProofreadTally(1, 120, 40, 41));

        showWith(counts(0));
        awaitFx(() -> isShown("export-banner-proofread"));

        assertThat(textOf("export-banner-proofread"))
                .contains("Proofread has read 40 of 120 windows — Continue on Translating to read the rest, or export"
                        + " as it is.");
    }

    // Desk edits leave early windows unread while later ones hold verdicts, so the banner counts windows read and
    // never names a place the stage stopped at (550 read while Continue starts at window 23).
    @Test
    void proofread_earlyWindowUnreadAfterLaterOnesRead_countsTheWindowsRead() throws TimeoutException {
        proofread.tallyIs(new ProofreadTally(1, 644, 550, 23));

        showWith(counts(0));
        awaitFx(() -> isShown("export-banner-proofread"));

        assertThat(textOf("export-banner-proofread"))
                .startsWith("Proofread has read 550 of 644 windows")
                .doesNotContain("stopped at");
    }

    @Test
    void proofread_noTally_noBanner() throws TimeoutException {
        showWith(counts(0));

        assertThat(isShown("export-banner-proofread")).isFalse();
    }

    @Test
    void waitingFact_twoFacts_namesBoth() throws TimeoutException {
        showWithWork(new ExportOpenWork(0, 3, List.of("Велемир", "Mara Quill"), 0, null));
        awaitFx(() -> isShown("export-banner-waiting-fact"));

        assertThat(textOf("export-banner-waiting-fact"))
                .contains("3 segments wait on a fact learned after they were translated (gender of Велемир, gender of"
                        + " Mara Quill). Continue on Translating to apply it.");
    }

    // The narrator's gender may be the run's own reading of the translation, so the line neither names a raw token nor
    // says the person gave it.
    @Test
    void waitingFact_narrator_namesTheNarratorsGender() throws TimeoutException {
        showWithWork(new ExportOpenWork(0, 7, List.of(ExportOpenWork.NARRATOR_FACT), 0, null));
        awaitFx(() -> isShown("export-banner-waiting-fact"));

        assertThat(textOf("export-banner-waiting-fact"))
                .contains("7 segments wait on a fact learned after they were translated (the narrator's gender).")
                .doesNotContain("you have")
                .doesNotContain(ExportOpenWork.NARRATOR_FACT);
    }

    @Test
    void waitingFact_narratorInUkrainian_namesTheNarratorsGenderInUkrainian() throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        showWithWork(new ExportOpenWork(0, 12, List.of(ExportOpenWork.NARRATOR_FACT), 0, null));
        awaitFx(() -> isShown("export-banner-waiting-fact"));

        assertThat(textOf("export-banner-waiting-fact"))
                .contains("12 сегментів чекають на факт, що з’ясувався вже після їхнього перекладу (стать оповідача).")
                .doesNotContain("ви вже вказали")
                .doesNotContain("narrator");
    }

    @Test
    void waitingFact_none_noBanner() throws TimeoutException {
        showWithWork(ExportOpenWork.NONE);

        assertThat(isShown("export-banner-waiting-fact")).isFalse();
    }

    @ParameterizedTest(name = "{0} waiting in Ukrainian")
    @CsvSource({
        "1, 1 сегмент чекає на факт, що з’ясувався вже після його перекладу",
        "2, 2 сегменти чекають на факт, що з’ясувався вже після їхнього перекладу",
        "5, 5 сегментів чекають на факт, що з’ясувався вже після їхнього перекладу",
        "21, 21 сегмент чекає на факт, що з’ясувався вже після його перекладу",
    })
    void waitingFact_ukrainianCounts_useTheirPluralForm(final int count, final String start) throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        showWithWork(new ExportOpenWork(0, count, List.of("Велемир"), 0, null));
        awaitFx(() -> isShown("export-banner-waiting-fact"));

        assertThat(textOf("export-banner-waiting-fact")).contains(start).contains("(стать персонажа Велемир)");
    }

    @Test
    void openMarks_four_pluralBanner() throws TimeoutException {
        showWithWork(new ExportOpenWork(4, 0, List.of(), 0, null));
        awaitFx(() -> isShown("export-banner-open-marks"));

        assertThat(textOf("export-banner-open-marks"))
                .contains("4 segments still carry a proofread mark. They are written as they are; review them on the"
                        + " desk.");
    }

    @Test
    void openMarks_one_singularBanner() throws TimeoutException {
        showWithWork(new ExportOpenWork(1, 0, List.of(), 0, null));
        awaitFx(() -> isShown("export-banner-open-marks"));

        assertThat(textOf("export-banner-open-marks"))
                .contains("1 segment still carries a proofread mark. It is written as it is; review it on the desk.");
    }

    @Test
    void openMarks_runRunning_noBanner() throws TimeoutException {
        showWithWork(new ExportOpenWork(4, 0, List.of(), 0, null));
        awaitFx(() -> isShown("export-banner-open-marks"));

        publish(RunState.RUNNING);

        assertThat(isShown("export-banner-open-marks")).isFalse();
    }

    @ParameterizedTest(name = "{0} marks in Ukrainian")
    @CsvSource({
        "1, 1 сегмент досі має позначку вичитки",
        "2, 2 сегменти досі мають позначку вичитки",
        "5, 5 сегментів досі мають позначку вичитки",
        "21, 21 сегмент досі має позначку вичитки",
    })
    void openMarks_ukrainianCounts_useTheirPluralForm(final int count, final String start) throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        showWithWork(new ExportOpenWork(count, 0, List.of(), 0, null));
        awaitFx(() -> isShown("export-banner-open-marks"));

        assertThat(textOf("export-banner-open-marks")).contains(start);
    }
}
