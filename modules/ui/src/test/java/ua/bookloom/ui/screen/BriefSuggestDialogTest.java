package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;

/**
 * A value nothing supports in "What it decides", shown as likely with no agreement count (book-brief "Show what the
 * suggestion decides with its agreement and verified quote").
 */
class BriefSuggestDialogTest extends BriefSuggestTestBase {

    // IF a value nothing supports showed a count, THEN "1 of 4" would read like a reading of the book.
    @Test
    void decides_unsupportedGenre_showsLikelyWithoutCount() throws Exception {
        openAndShowBrief();
        assistant.answersBrief(Result.ok(BriefFillFixtures.UNSUPPORTED_GENRE_ANSWER));
        assistant.announces(BriefFillFixtures.threeOfFourCasual(false));
        fillIn();
        awaitApplicable();

        assertThat(textOf("progress-decisions"))
                .contains("Genre\nfantasy (likely)")
                .doesNotContain("fantasy (likely) —")
                .doesNotContain("1 of 4");
    }
}
