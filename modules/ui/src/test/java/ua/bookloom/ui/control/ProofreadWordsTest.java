package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.ui.i18n.LocaleProvider;
import ua.bookloom.ui.i18n.Messages;

/** The stored English "gender now known" reason is worded in the screen's language, the narrator named in words. */
class ProofreadWordsTest {

    private static Messages in(final String tag) {
        return new Messages((LocaleProvider) () -> Locale.forLanguageTag(tag));
    }

    @Test
    void genderKnown_narratorReason_ukrainianNamesTheNarratorInWords() {
        assertThat(ProofreadWords.genderKnown(in("uk"), "gender now known: narrator — male"))
                .hasValue("стать оповідача: чоловіча");
    }

    @Test
    void genderKnown_narratorReason_englishNamesTheNarratorInWords() {
        assertThat(ProofreadWords.genderKnown(in("en"), "gender now known: narrator — female"))
                .hasValue("the narrator's gender is female");
    }

    @Test
    void genderKnown_characterReason_keepsTheCharacterName() {
        assertThat(ProofreadWords.genderKnown(in("uk"), "gender now known: Ліна — female"))
                .hasValue("рід Ліна: жіночий");
    }

    @Test
    void genderKnown_otherNote_isEmpty() {
        assertThat(ProofreadWords.genderKnown(in("uk"), "number: the count differs"))
                .isEmpty();
    }

    @Test
    void verdict_keptForNarratorGender_saysTheNarratorInWordsNotTheToken() {
        final String line =
                ProofreadWords.verdict(in("uk"), ProofreadOutcome.KEPT, "gender now known: narrator — male", List.of());

        assertThat(line).contains("стать оповідача").doesNotContain("narrator");
    }
}
