package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.ui.i18n.LocaleProvider;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.RunStateView.RunAction;

/** The finished banner's action and the toolbar's Review tip name the flagged and the doubted segments apart. */
class RunStateReviewSplitTest {

    private static Messages in(final String tag) {
        return new Messages((LocaleProvider) () -> Locale.forLanguageTag(tag));
    }

    private static RunAction bannerAction(final RunInputs inputs) {
        return Objects.requireNonNull(inputs.view().banner()).actions().getFirst();
    }

    private static RunAction toolbarReview(final RunInputs inputs) {
        return inputs.view().toolbar().stream()
                .filter(action -> action.id().endsWith("review-flagged"))
                .findFirst()
                .orElseThrow();
    }

    // IF the banner said "Review 3 segments" while the card said 1 and 2, THEN the person would not know two kinds are
    // behind the one number.
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            en | 1 | Review 3 segments: 1 to review, 2 worth a second look | Opens the review desk: 1 to review, 2 worth a second look.
            en | 0 | Review 3 segments: 0 to review, 3 worth a second look | Opens the review desk: 0 to review, 3 worth a second look.
            uk | 1 | Переглянути 3 сегменти: на перевірку — 1, варто переглянути ще раз — 2 | Відкриває стіл перегляду: на перевірку — 1, варто переглянути ще раз — 2.
            uk | 0 | Переглянути 3 сегменти: на перевірку — 0, варто переглянути ще раз — 3 | Відкриває стіл перегляду: на перевірку — 0, варто переглянути ще раз — 3.
            """)
    void banner_finishedWithDoubts_actionAndToolbarTipNameTheSplit(
            final String tag, final int flagged, final String label, final String tip) {
        final RunInputs inputs =
                RunInputs.in(RunState.COMPLETED).decided(142).toReview(3).doubted(3 - flagged);

        assertThat(bannerAction(inputs).label().in(in(tag))).isEqualTo(label);
        assertThat(toolbarReview(inputs).tip().in(in(tag))).isEqualTo(tip);
        assertThat(toolbarReview(inputs).label().in(in(tag))).isIn("Review (3)", "Перегляд (3)");
    }

    // IF a run with no doubts changed its wording, THEN the plain case would carry a split of nothing.
    @ParameterizedTest
    @CsvSource({"en, Review 6 segments", "uk, Переглянути 6 сегментів"})
    void banner_finishedNoDoubts_actionKeepsThePlainLabel(final String tag, final String label) {
        final RunInputs inputs = RunInputs.in(RunState.COMPLETED).decided(142).toReview(6);

        assertThat(bannerAction(inputs).label().in(in(tag))).isEqualTo(label);
        assertThat(toolbarReview(inputs).tip().in(in(tag))).doesNotContain("—").doesNotContain("worth a second look");
    }
}
