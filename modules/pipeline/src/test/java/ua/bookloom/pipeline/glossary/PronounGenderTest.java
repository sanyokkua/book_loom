package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.project.Gender;
import ua.bookloom.pipeline.glossary.PronounGender.Evidence;

class PronounGenderTest {

    private static final List<String> FEMALE_TEXTS = List.of(
            "Chisel poured the tea. She smiled at the cup.",
            "Chisel stopped at the door. She looked back at her friends.",
            "Chisel was tired; she sat.",
            "Chisel sat down.");

    @Test
    void of_pronounsAfterTheName_countsEachOccurrenceOnce() {
        final Evidence evidence = PronounGender.of("Chisel", FEMALE_TEXTS, "en");

        assertThat(evidence.female()).isEqualTo(3);
        assertThat(evidence.male()).isZero();
    }

    @Test
    void of_pronounInsideQuotedSpeech_isNotCounted() {
        final Evidence evidence =
                PronounGender.of("Flint", List.of("Flint said, “I will help him.” He nodded at the door."), "en");

        assertThat(evidence.male()).isEqualTo(1);
        assertThat(evidence.female()).isZero();
    }

    @Test
    void of_anotherNameBetweenNameAndPronoun_isNotCounted() {
        final Evidence evidence = PronounGender.of("Flint", List.of("Flint saw Chisel and she ran."), "en");

        assertThat(evidence.total()).isZero();
    }

    @Test
    void of_languageWithoutPronounTable_isEmpty() {
        assertThat(PronounGender.of("Chisel", FEMALE_TEXTS, "xx").total()).isZero();
    }

    // Both the name and its declined form find their pronoun; the verb after the name itself is a vote of its own.
    @Test
    void of_declinedNonLatinName_isFound() {
        final Evidence evidence = PronounGender.of(
                "Чизел", List.of("Чизел налила чаю. Она устала.", "Чизела никто не видел. Она ушла."), "ru");

        assertThat(evidence.femaleWords()).hasSize(2);
        assertThat(evidence.femaleVerbs()).containsExactly("налила");
    }

    @Test
    void compact_evidence_namesThePronounsSeen() {
        assertThat(PronounGender.of("Chisel", FEMALE_TEXTS, "en").compact()).isEqualTo("she ×3");
        assertThat(new Evidence(List.of(), List.of()).compact()).isEmpty();
    }

    // IF the narrator's "I" stopped the scan like a name, THEN a first-person book would give its characters nothing.
    @Test
    void of_firstPersonPronounBetweenNameAndPronoun_stillCounts() {
        final Evidence evidence =
                PronounGender.of("Kestrel", List.of("Kestrel looked at me and I knew she was gone."), "en");

        assertThat(evidence.femaleWords()).containsExactly("she");
    }

    @Test
    void of_onlyPossessivePronouns_countWhenSubjectPronounsAreScarce() {
        final List<String> texts =
                List.of("Wren shook her head.", "Wren lifted her bag.", "Wren rubbed her eyes and waited.");

        final Evidence evidence = PronounGender.of("Wren", texts, "en");

        assertThat(evidence.female()).isEqualTo(3);
        assertThat(evidence.male()).isZero();
        assertThat(evidence.compact()).isEqualTo("her ×3");
    }

    @Test
    void of_objectPronounsContradictedByASubjectPronoun_areNotCounted() {
        final List<String> texts = List.of("Wren shook her head.", "Wren lifted her bag.", "Wren sat. He left.");

        final Evidence evidence = PronounGender.of("Wren", texts, "en");

        assertThat(evidence.female()).isZero();
        assertThat(evidence.male()).isEqualTo(1);
    }

    @Test
    void of_enoughSubjectPronouns_leavesTheObjectFormsOut() {
        assertThat(PronounGender.of("Chisel", FEMALE_TEXTS, "en").compact()).isEqualTo("she ×3");
    }

    @Test
    void of_oddNumberOfStraightQuotes_readsTheParagraphAsNarration() {
        final Evidence evidence = PronounGender.of("Wren", List.of("Wren measured the 6\" shelf. She left."), "en");

        assertThat(evidence.femaleWords()).containsExactly("she");
    }

    // Only the past-tense verbs decide: five or more, nine in ten agreeing.
    @ParameterizedTest
    @CsvSource({"5,0,FEMALE", "4,0,", "9,1,FEMALE", "8,2,", "0,6,MALE"})
    void strongGender_verbCountsAndAgreement_decideWithoutTheModel(
            final int female, final int male, @Nullable final Gender expected) {
        final Evidence evidence = new Evidence(
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                Collections.nCopies(female, "сказала"),
                Collections.nCopies(male, "сказал"));

        assertThat(evidence.strongGender()).isEqualTo(Optional.ofNullable(expected));
    }

    // IF five pronouns made a gender the book's, THEN a neighbour's "she" would be enforced on a man.
    @Test
    void isStrong_fivePronounsAndNoVerb_isNotStrong() {
        final Evidence evidence = new Evidence(Collections.nCopies(5, "she"), List.of());

        assertThat(evidence.strongGender()).isEmpty();
    }

    // Five agreeing verbs right after the name decide, whatever pronoun a neighbour left after it.
    @Test
    void isStrong_fiveAgreeingVerbs_isStrong() {
        final Evidence evidence = new Evidence(
                List.of(), List.of("he"), List.of(), List.of(), Collections.nCopies(5, "сказала"), List.of());

        assertThat(evidence.strongGender()).contains(Gender.FEMALE);
    }
}
