package ua.bookloom.api.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.pipeline.QualityDial;

/**
 * {@code BookBrief}'s defaults and balance validation.
 */
class BookBriefTest {

    @Test
    void defaults_noArguments_matchesTheBriefDefaults() {
        final BookBrief brief = BookBrief.defaults("en");

        assertThat(brief.sourceLanguage()).isEqualTo("en");
        assertThat(brief.targetLanguage()).isNull();
        assertThat(brief.genre()).isNull();
        assertThat(brief.register()).isEqualTo(Register.NEUTRAL);
        assertThat(brief.voiceEra()).isNull();
        assertThat(brief.audience()).isNull();
        assertThat(brief.names()).isEqualTo(NamePolicy.TRANSLITERATE);
        assertThat(brief.foreignPassages()).isEqualTo(ForeignPassagePolicy.KEEP);
        assertThat(brief.footnotes()).isEqualTo(FootnotePolicy.TRANSLATE);
        assertThat(brief.units()).isEqualTo(UnitPolicy.KEEP);
        assertThat(brief.balance()).isEqualTo(55);
        assertThat(brief.dial()).isEqualTo(QualityDial.BALANCED);
        assertThat(brief.alsoTranslate()).isEqualTo(new AlsoTranslate(true, true, true, false));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void constructor_balanceOutsideRange_throws(final int balance) {
        final var arg1 = AlsoTranslate.defaults();
        assertThatThrownBy(() -> new BookBrief(
                        "en",
                        null,
                        null,
                        Register.NEUTRAL,
                        null,
                        null,
                        NamePolicy.TRANSLITERATE,
                        ForeignPassagePolicy.KEEP,
                        FootnotePolicy.TRANSLATE,
                        UnitPolicy.KEEP,
                        balance,
                        arg1,
                        QualityDial.BALANCED))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100})
    void constructor_balanceAtBounds_isAccepted(final int balance) {
        final BookBrief brief = new BookBrief(
                "en",
                null,
                null,
                Register.NEUTRAL,
                null,
                null,
                NamePolicy.TRANSLITERATE,
                ForeignPassagePolicy.KEEP,
                FootnotePolicy.TRANSLATE,
                UnitPolicy.KEEP,
                balance,
                AlsoTranslate.defaults(),
                QualityDial.BALANCED);

        assertThat(brief.balance()).isEqualTo(balance);
    }

    @Test
    void defaults_noNarratorChosen_narratorIsUnspecified() {
        final Narrator narrator = BookBrief.defaults("en").narrator();

        assertThat(narrator).isEqualTo(Narrator.unspecified());
        assertThat(narrator.isSpecified()).isFalse();
        assertThat(narrator.hasCheckableGender()).isFalse();
    }

    @Test
    void withNarrator_firstPersonFemale_keepsEveryOtherChoiceAndSurvivesLanguageChange() {
        final BookBrief base = BookBrief.defaults("en").withLanguages("en", "uk");
        final Narrator chosen = new Narrator(NarratorPerson.FIRST, Gender.FEMALE);

        final BookBrief brief = base.withNarrator(chosen).withLanguages("en", "pl");

        assertThat(brief.narrator()).isEqualTo(chosen);
        assertThat(brief.targetLanguage()).isEqualTo("pl");
        assertThat(brief.withNarrator(Narrator.unspecified())).isEqualTo(base.withLanguages("en", "pl"));
    }

    @Test
    void hasCheckableGender_thirdPersonOrNeuter_isFalse() {
        assertThat(new Narrator(NarratorPerson.THIRD, Gender.FEMALE).hasCheckableGender())
                .isFalse();
        assertThat(new Narrator(NarratorPerson.FIRST, Gender.NEUTER).hasCheckableGender())
                .isFalse();
        assertThat(new Narrator(NarratorPerson.FIRST, Gender.MALE).hasCheckableGender())
                .isTrue();
    }

    // The likely marks survive a change of language and default to none.
    @Test
    void withLikely_thenLanguages_keepsThemAndDefaultsAreEmpty() {
        final BookBrief base = BookBrief.defaults("en");
        final BookBrief declared = base.withLikely(Set.of(BriefField.GENRE)).withLanguages("en", "uk");

        assertThat(declared.likely()).containsExactly(BriefField.GENRE);
        assertThat(base.likely()).isEmpty();
    }

    // Every other change keeps the mark, so the run still chooses; only the person's own dial removes it.
    @Test
    void withDialByModel_thenOtherChanges_keepsTheMarkUntilTheDialIsChosen() {
        final BookBrief byModel = BookBrief.defaults("en").withDialByModel(QualityDial.FAST);

        final BookBrief edited = byModel.withLanguages("en", "uk")
                .withNarrator(new Narrator(NarratorPerson.FIRST, Gender.FEMALE))
                .withGenre("fantasy")
                .withLikely(Set.of(BriefField.GENRE));

        assertThat(edited.dialByModel()).isTrue();
        assertThat(edited.dial()).isEqualTo(QualityDial.FAST);
        assertThat(edited.withDial(QualityDial.MAX).dialByModel()).isFalse();
        assertThat(BookBrief.defaults("en").dialByModel()).isFalse();
    }

    // The record holds only what the window sets (design D26): no apostrophe, quotation marks, address or conventions.
    @Test
    void components_areExactlyTheOnesTheWindowSets() {
        assertThat(Arrays.stream(BookBrief.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly(
                        "sourceLanguage",
                        "targetLanguage",
                        "genre",
                        "register",
                        "voiceEra",
                        "audience",
                        "names",
                        "foreignPassages",
                        "footnotes",
                        "units",
                        "balance",
                        "alsoTranslate",
                        "dial",
                        "narrator",
                        "likely",
                        "dialByModel");
    }
}
