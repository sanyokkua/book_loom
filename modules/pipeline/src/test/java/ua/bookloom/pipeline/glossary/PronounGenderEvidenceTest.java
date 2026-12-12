package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.pipeline.glossary.PronounGender.Evidence;

/**
 * Past-tense verbs after a name add to its pronoun evidence, and only the verbs decide a gender with no model: five at
 * 90 % (design D6). All names are invented.
 */
class PronounGenderEvidenceTest {

    private static List<String> times(final int count, final String word) {
        return Collections.nCopies(count, word);
    }

    // Columns: feminine pronouns, masculine pronouns, feminine verbs, masculine verbs, the feminine and masculine votes
    // counted, and whether the verbs decide with no model (five verbs at 90 %; pronouns never decide, design D6).
    @ParameterizedTest
    @CsvSource({
        "2, 0, 1, 0, 3, 0, false",
        "2, 1, 0, 0, 2, 1, false",
        "1, 0, 1, 1, 2, 1, false",
        "3, 1, 1, 0, 4, 1, false",
        "4, 0, 5, 1, 9, 1, false",
        "0, 0, 5, 0, 5, 0, true",
        "0, 0, 0, 3, 0, 3, false"
    })
    void thresholds_pronounsAndVerbs_countTogetherAndOnlyVerbsDecide(
            final int femalePronouns,
            final int malePronouns,
            final int femaleVerbs,
            final int maleVerbs,
            final int female,
            final int male,
            final boolean strong) {
        final Evidence evidence = new Evidence(
                times(femalePronouns, "она"),
                times(malePronouns, "он"),
                List.of(),
                List.of(),
                times(femaleVerbs, "пришла"),
                times(maleVerbs, "ушёл"));

        assertThat(evidence.female()).isEqualTo(female);
        assertThat(evidence.male()).isEqualTo(male);
        assertThat(evidence.strongGender().isPresent()).isEqualTo(strong);
    }

    // Three feminine verbs after the name are counted with no pronoun at all.
    @Test
    void of_threeFeminineVerbsAfterTheName_countFemale() {
        final Evidence evidence =
                PronounGender.of("Ольга", List.of("Ольга пришла.", "Ольга сказала тихо.", "Ольга ушла."), "ru");

        assertThat(evidence.female()).isEqualTo(3);
        assertThat(evidence.male()).isZero();
    }

    // The verbs are shown beside the pronouns in the compact evidence line.
    @Test
    void compact_verbsAndPronouns_listsBoth() {
        final Evidence evidence = PronounGender.of("Ольга", List.of("Ольга пришла. Она устала.", "Ольга ушла."), "ru");

        assertThat(evidence.compact()).isEqualTo("она ×1, пришла/ушла ×2");
    }

    // A verb inside quoted speech is no vote.
    @Test
    void of_verbInsideSpeech_notCounted() {
        final Evidence evidence = PronounGender.of("Ольга", List.of("«Ольга пришла», сказал он."), "ru");

        assertThat(evidence.total()).isZero();
    }
}
