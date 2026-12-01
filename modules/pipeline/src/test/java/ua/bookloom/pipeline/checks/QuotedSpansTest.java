package ua.bookloom.pipeline.checks;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What is left of a paragraph once its speakers' words are blanked out. */
class QuotedSpansTest {

    @Test
    void narration_quotedSpeech_isBlankedWithTheSameLength() {
        final String text = "Я сказав: «Йди геть» і пішов.";

        final String narration = QuotedSpans.narration(text, "uk");

        assertThat(narration).hasSameSizeAs(text).isEqualTo("Я сказав:            і пішов.");
    }

    @Test
    void narration_nestedQuotes_areBlankedToTheOuterClose() {
        assertThat(QuotedSpans.narration("A «b „c“ d» e", "uk")).isEqualTo("A           e");
    }

    @Test
    void narration_balancedEnglishCurlyQuotesInUkrainian_areBlankedToo() {
        assertThat(QuotedSpans.narration("Я сказав: “Йди геть” і пішов.", "uk"))
                .isEqualTo("Я сказав:            і пішов.");
    }

    @Test
    void narration_unclosedQuote_blanksTheRest() {
        assertThat(QuotedSpans.narration("Я пішов. «Далі", "uk")).isEqualTo("Я пішов.      ");
    }

    @Test
    void narration_dashDialogue_keepsOnlyTheAuthorsRemark() {
        final String text = "— Іди, — сказав він, — і не барись.";

        assertThat(QuotedSpans.narration(text, "uk")).isEqualTo("         сказав він,               ");
    }

    // Russian and Ukrainian books often put a no-break space (U+00A0) or a narrow one (U+202F) after the dash.
    @ParameterizedTest
    @ValueSource(strings = {" ", " "})
    void narration_dashDialogueWithNoBreakSpaces_keepsOnlyTheAuthorsRemark(final String space) {
        final String text = "–" + space + "Іди," + space + "– сказав він," + space + "–" + space + "і не барись.";

        // The remark keeps its own trailing space, so the no-break space before the second dash stays.
        assertThat(QuotedSpans.narration(text, "uk")).isEqualTo("         сказав він," + space + "              ");
    }

    // The same dialogue line is found as two speeches around the remark, whatever space follows the dash.
    @Test
    void speeches_dashThenNoBreakSpace_findsBothSpeeches() {
        final String text = "– Іди, – сказав він, – і не барись.";

        assertThat(QuotedSpans.speeches(text, "ru"))
                .extracting(TextSpan::text)
                .containsExactly("– Іди, ", " і не барись.");
    }

    @Test
    void narration_paragraphWithoutLeadingDash_isNotSplitOnItsDashes() {
        final String text = "Я зачинив двері — і пішов.";

        assertThat(QuotedSpans.narration(text, "uk")).isEqualTo(text);
    }
}
