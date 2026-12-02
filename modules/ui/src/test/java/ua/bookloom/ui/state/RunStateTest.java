package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.ui.i18n.LocaleProvider;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.RunStateView.BannerView;

class RunStateTest {

    private static final Messages ENGLISH = new Messages((LocaleProvider) () -> Locale.ENGLISH);
    private static final Messages UKRAINIAN = new Messages((LocaleProvider) () -> Locale.forLanguageTag("uk"));

    private static String bannerText(final RunStateView view, final Messages messages) {
        return Objects.requireNonNull(view.banner(), "banner").title().in(messages);
    }

    @ParameterizedTest
    @CsvSource({
        "IDLE, true",
        "RUNNING, false",
        "PAUSING, false",
        "PAUSED, false",
        "STOPPING, false",
        "STOPPED, true",
        "COMPLETED, true",
        "FAILED, true"
    })
    void isIdleOrEnded_eachState_trueOnlyWhenNoRunIsAtWork(final RunState state, final boolean expected) {
        assertThat(state.isIdleOrEnded()).isEqualTo(expected);
    }

    // IF "Finished" hid the paragraphs export writes in the source language, THEN the person would learn of them from
    // the dialog after the file is written.
    @Test
    void finished_twoParagraphsExportWouldWriteInSource_titleAndBannerNameThem() {
        final RunStateView view = RunInputs.in(RunState.COMPLETED)
                .decided(142)
                .toReview(6)
                .untranslated(2)
                .view();

        assertThat(view.title().in(ENGLISH)).isEqualTo("Finished · 2 not translated");
        assertThat(bannerText(view, ENGLISH))
                .isEqualTo("Translation finished. 2 segments have no translation and will be exported in the source"
                        + " language. 6 segments need your review.");
    }

    @Test
    void finished_oneParagraphAndOneToReview_usesTheSingularForms() {
        final RunStateView view = RunInputs.in(RunState.COMPLETED)
                .decided(142)
                .toReview(1)
                .untranslated(1)
                .view();

        assertThat(view.title().in(ENGLISH)).isEqualTo("Finished · 1 not translated");
        assertThat(bannerText(view, ENGLISH))
                .isEqualTo("Translation finished. 1 segment has no translation and will be exported in the source"
                        + " language. 1 segment needs your review.");
    }

    // IF a paragraph with no translation were reviewable by no one, THEN the banner would still owe its number.
    @Test
    void finished_noneToReviewButUntranslated_bannerNamesOnlyTheUntranslated() {
        final RunStateView view = RunInputs.in(RunState.COMPLETED)
                .decided(142)
                .toReview(0)
                .untranslated(3)
                .view();

        assertThat(view.title().in(ENGLISH)).isEqualTo("Finished · 3 not translated");
        assertThat(bannerText(view, ENGLISH))
                .isEqualTo("Translation finished. 3 segments have no translation and will be exported in the source"
                        + " language.");
    }

    @Test
    void finished_everySegmentTranslated_readsAsBefore() {
        final RunStateView view = RunInputs.in(RunState.COMPLETED)
                .decided(142)
                .toReview(6)
                .untranslated(0)
                .view();

        assertThat(view.title().in(ENGLISH)).isEqualTo("Finished");
        assertThat(bannerText(view, ENGLISH))
                .isEqualTo("Translation finished. 6 segments need your review. You can export now and review later.");
    }

    @ParameterizedTest(name = "{0} segments in Ukrainian")
    @CsvSource({
        "1, Переклад завершено. 1 сегмент не має перекладу",
        "2, Переклад завершено. 2 сегменти не мають перекладу",
        "5, Переклад завершено. 5 сегментів не мають перекладу",
        "21, Переклад завершено. 21 сегмент не має перекладу",
    })
    void finished_ukrainianCounts_useTheirPluralForm(final int count, final String start) {
        final RunStateView view = RunInputs.in(RunState.COMPLETED)
                .decided(142)
                .toReview(6)
                .untranslated(count)
                .view();

        assertThat(view.title().in(UKRAINIAN)).isEqualTo("Завершено · " + count + " не перекладено");
        assertThat(bannerText(view, UKRAINIAN)).startsWith(start);
    }

    // IF the banner naming paragraphs with no translation read as a success, THEN the person would export unwarned.
    @Test
    void finished_noneToReviewButUntranslated_bannerIsAWarning() {
        final BannerView banner = Objects.requireNonNull(
                RunInputs.in(RunState.COMPLETED)
                        .decided(142)
                        .toReview(0)
                        .untranslated(3)
                        .view()
                        .banner(),
                "banner");

        assertThat(banner).extracting(BannerView::role, BannerView::glyph).containsExactly(Tone.WARN, "⚠");
    }

    @Test
    void finished_someToReviewAndUntranslated_bannerIsAWarning() {
        final BannerView banner = Objects.requireNonNull(
                RunInputs.in(RunState.COMPLETED)
                        .decided(142)
                        .toReview(6)
                        .untranslated(2)
                        .view()
                        .banner(),
                "banner");

        assertThat(banner).extracting(BannerView::role, BannerView::glyph).containsExactly(Tone.WARN, "⚠");
    }

    @Test
    void finished_everySegmentTranslated_bannerIsASuccess() {
        final BannerView banner = Objects.requireNonNull(
                RunInputs.in(RunState.COMPLETED)
                        .decided(142)
                        .toReview(0)
                        .untranslated(0)
                        .view()
                        .banner(),
                "banner");

        assertThat(banner).extracting(BannerView::role, BannerView::glyph).containsExactly(Tone.OK, "✓");
    }
}
