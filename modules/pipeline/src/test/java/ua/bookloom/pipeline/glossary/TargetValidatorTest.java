package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.ForeignPassagePolicy;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.TargetValidator.Flag;
import ua.bookloom.pipeline.glossary.TargetValidator.Reason;
import ua.bookloom.pipeline.glossary.TargetValidator.Verdict;
import ua.bookloom.pipeline.prompt.CallFrame;
import ua.bookloom.pipeline.prompt.NameRules;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.prompt.StyleSheet;

/**
 * A suggested target checked against the target language's own rules before anything accepts it (glossary "Check a
 * suggested target against the target language's rules", "Flag a target that is not a dictionary form"). Invented
 * names only.
 */
class TargetValidatorTest {

    private static final TargetValidator UKRAINIAN = validator("uk");

    @Test
    void validate_latinLetterWithoutIdentityRule_isRejected() {
        // The last letter is a Latin k, which reads right in a Cyrillic word and matches nothing.
        final Verdict mixed = UKRAINIAN.validate(name("Velk", TermType.CHARACTER), "Вел" + "k");
        final Verdict identifier = UKRAINIAN.validate(name("ZX-81", TermType.OTHER), "ZX-81");

        assertThat(mixed.rejections()).contains(Reason.FORBIDDEN_LETTER);
        assertThat(identifier.rejections()).isEmpty();
    }

    @Test
    void validate_forbiddenLetter_isRejectedWithItsReason() {
        final Verdict verdict = UKRAINIAN.validate(name("Sinn", TermType.CHARACTER), "Сын");

        assertThat(verdict.rejections()).containsExactly(Reason.FORBIDDEN_LETTER);
        assertThat(verdict.reasons()).containsExactly("letter not in the target alphabet");
    }

    @Test
    void validate_noCapitalForACapitalisedTerm_isRejected() {
        final Verdict verdict = UKRAINIAN.validate(name("Hale", TermType.CHARACTER), "гейл");

        assertThat(verdict.reasons()).containsExactly("capitalisation differs");
    }

    @ParameterizedTest(name = "{0} -> {1}: rejected {2}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Varno City|Варно|true",
                "Varno City|Варно Сіті|false",
                "Varno City|місто Варно|false",
                "Baker Street|Бейкер-стріт|false",
                "Smith-Jones|Сміт-Джонс|false",
            })
    void validate_wordCount_countsTheHyphenatedPartsOnBothSides(
            final String term, final String target, final boolean rejected) {
        final Verdict verdict = UKRAINIAN.validate(name(term, TermType.PLACE), target);

        assertThat(verdict.rejections().contains(Reason.WORD_COUNT)).isEqualTo(rejected);
        assertThat(verdict.flags().contains(Flag.WORD_COUNT_DIFFERS)).isEqualTo(rejected);
    }

    @Test
    void validate_hardGConvention_foldsGAndGhe() {
        final GlossaryEntry pinned = name("Garret", TermType.CHARACTER).withTarget("Гаррет");

        assertThat(UKRAINIAN.validate(pinned, "Ґаррета").rejections()).isEmpty();
    }

    @Test
    void check_hardGAlternative_isNotRefused() {
        assertThat(UKRAINIAN
                        .validate(name("Garcia", TermType.CHARACTER), "Ґарсія")
                        .rejections())
                .isEmpty();
    }

    @Test
    void check_pinnedNameWithTheOtherHardG_isReadAsTheSameName() {
        // A woman: the Ukrainian table declines an -я name as feminine only, so Ґарсії is a generated form of hers.
        final GlossaryEntry pinned = GlossaryEntry.of(
                        "p1:Garcia", "p1", "Garcia", null, TermType.CHARACTER, Gender.FEMALE, false)
                .withTarget("Гарсія");

        assertThat(UKRAINIAN.validate(pinned, "Ґарсії").rejections()).isEmpty();
    }

    @Test
    void validate_pinnedRespelling_isRejectedButCorrectGeneratedFormPasses() {
        final GlossaryEntry pinned = name("Alexei", TermType.CHARACTER).withTarget("Алєксєй");

        final Verdict vocative = UKRAINIAN.validate(pinned, "Алєксєю");
        final Verdict respelled = UKRAINIAN.validate(pinned, "Олексій");

        assertThat(vocative.rejections()).isEmpty();
        assertThat(respelled.rejections()).containsExactly(Reason.RESPELLING);
    }

    @Test
    void validate_obliqueEnding_isFlaggedNotRejected() {
        final Verdict instrumental = UKRAINIAN.validate(name("Valdor", TermType.CHARACTER), "Валдором");
        final Verdict vocative = UKRAINIAN.validate(name("Alexei", TermType.CHARACTER), "Алєксєю");
        final Verdict nominative = UKRAINIAN.validate(name("Valdor", TermType.CHARACTER), "Валдор");

        assertThat(instrumental.rejections()).isEmpty();
        assertThat(instrumental.flags()).containsExactly(Flag.OBLIQUE_ENDING);
        assertThat(instrumental.reasons()).containsExactly("not the dictionary form");
        assertThat(vocative.flags()).containsExactly(Flag.OBLIQUE_ENDING);
        assertThat(nominative.flags()).isEmpty();
        assertThat(nominative.passes()).isTrue();
    }

    @Test
    void validate_languageWithoutEndingKeys_neverFlagsAnEnding() {
        final Verdict verdict = validator("en").validate(name("Valdor", TermType.CHARACTER), "Valdorom");

        assertThat(verdict.flags()).isEmpty();
    }

    @Test
    void validate_stressMarkLeftInTheTarget_isRejected() {
        final Verdict verdict = UKRAINIAN.validate(name("Zotov", TermType.CHARACTER), "Зо\u0301тов");

        assertThat(verdict.rejections()).containsExactly(Reason.STRESS_MARK);
    }

    // A name with a meaning is answered in the target language; nothing refuses it for the letters it opens with.
    @Test
    void standing_translatedNicknameUnderTransliterate_isOpen() {
        assertThat(UKRAINIAN.standing(name("Thorn", TermType.CHARACTER), "Шип"))
                .isEqualTo(SuggestionReplies.Standing.OPEN);
        assertThat(UKRAINIAN.standing(name("Stone Bridge", TermType.PLACE), "Кам\u2019яний міст"))
                .isEqualTo(SuggestionReplies.Standing.OPEN);
    }

    @Test
    void suggestionRefusal_characterOfAnotherScript_isNamedInTheRetryRow() {
        final String reason = UKRAINIAN.suggestionRefusal(
                name("Bishop Arno Velt", TermType.CHARACTER),
                "\u0411\u0456\uC88D \u0410\u0440\u043D\u043E \u0412\u0435\u043B\u044C\u0442");

        assertThat(reason).isEqualTo("it has characters outside the Ukrainian alphabet: \"\uC88D\"");
    }

    @ParameterizedTest(name = "{0} -> {1} passes")
    @CsvSource(
            delimiter = '|',
            value = {
                "D@vid|\u0414@\u0432\u0456\u0434",
                "Star House|Star \u0445\u0430\u0443\u0441",
                "Star \u0445\u0430\u0443\u0441|Star \u0445\u0430\u0443\u0441",
                "Mirra Wood|\u041C\u0456\u0440\u0440\u0430 \u00AB\u041B\u0456\u0441\u00BB",
                "Sofia|\u0421\u043E\u0444\u0456\u044F",
                "Dr O\u2019Neil|\u0414\u0440 \u041E\u02BC\u041D\u0456\u043B",
            })
    void validate_whatTheTermHoldsAndPunctuation_isNeverRefusedForTheAlphabet(final String term, final String target) {
        final Verdict verdict = UKRAINIAN.validate(name(term, TermType.CHARACTER), target);

        assertThat(verdict.rejections()).doesNotContain(Reason.FORBIDDEN_LETTER);
    }

    @ParameterizedTest(name = "{0} -> {1} refused")
    @CsvSource(
            delimiter = '|',
            value = {
                "Sofia|\u0421\u043E\u0444i\u044F",
                "\u0421\u043E\u0444i\u044F|\u0421\u043E\u0444i\u044F",
                "Malcolm|\u041C\u0430\u043Bcolm",
                "Davy|David",
            })
    void validate_wordMixingTwoAlphabetsOrOutsideThem_isRefusedWithTheAlphabetReason(
            final String term, final String target) {
        final Verdict verdict = UKRAINIAN.validate(name(term, TermType.CHARACTER), target);

        assertThat(verdict.reasons()).contains("letter not in the target alphabet");
    }

    @Test
    void validate_latinTargetKeepsALatinLetterTheTermHolds_andRefusesAnotherScript() {
        final TargetValidator polish = validator("pl");

        final Verdict kept = polish.validate(name("S\u00F8ren", TermType.CHARACTER), "S\u00F8ren");
        final Verdict other = polish.validate(name("S\u00F8ren", TermType.CHARACTER), "S\u00F8\u043Aen");
        final Verdict unheld = polish.validate(name("Soren", TermType.CHARACTER), "S\u00F8ren");

        assertThat(kept.rejections()).doesNotContain(Reason.FORBIDDEN_LETTER);
        assertThat(other.rejections()).contains(Reason.FORBIDDEN_LETTER);
        assertThat(unheld.rejections()).contains(Reason.FORBIDDEN_LETTER);
    }

    @ParameterizedTest(name = "{0} -> {1}: copies an example {2}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Pellier|\u041C\u043E\u0441\u0441\u0433\u0440\u043E\u0443\u0432|true",
                "Pellier|\u041C\u043E\u0441\u0441\u0433\u0440\u043E|true",
                "Pellier|\u041C\u041E\u0421\u0421\u0413\u0420\u041E\u0423\u0412|true",
                "Pellier|\u041C\u043E\u0441|false",
                "Mossgrove|\u041C\u043E\u0441\u0441\u0433\u0440\u043E\u0443\u0432|false",
                "Pellier|\u041F\u0435\u043B\u044C\u0454|false",
            })
    void validate_renderingThatCopiesAnExampleOfTheRequest_isRefusedForAnotherTerm(
            final String term, final String target, final boolean copies) {
        final CallFrame frame =
                new CallFrame("en", "uk", StyleSheet.from(BookBrief.defaults("en")), ForeignPassagePolicy.KEEP);
        final String instructions = new PromptTemplates().nameExamples(frame, NamePolicy.TRANSLITERATE);
        final TargetValidator checks =
                new TargetValidator(frame, NamePolicy.TRANSLITERATE, TargetContext.none(), instructions);

        final String reason = checks.suggestionRefusal(name(term, TermType.CHARACTER), target);

        assertThat("it copies an example from the instructions".equals(reason)).isEqualTo(copies);
    }

    @Test
    void validate_arrowPairsOfTheConventionText_countAsExampleTargets() {
        final CallFrame frame =
                new CallFrame("en", "uk", StyleSheet.from(BookBrief.defaults("en")), ForeignPassagePolicy.KEEP);
        final TargetValidator checks = new TargetValidator(
                frame,
                NamePolicy.TRANSLITERATE,
                TargetContext.none(),
                "write H as G (Harlow \u2192 \u0413\u0430\u0440\u043B\u043E\u0443)");

        assertThat(checks.suggestionRefusal(
                        name("Pellier", TermType.CHARACTER), "\u0413\u0430\u0440\u043B\u043E\u0443"))
                .isEqualTo("it copies an example from the instructions");
        assertThat(checks.suggestionRefusal(name("Harlow", TermType.CHARACTER), "\u0413\u0430\u0440\u043B\u043E\u0443"))
                .isNull();
    }

    @Test
    void rule_ukrainianConvention_holdsNoNamePairs() {
        assertThat(NameRules.bundled().rule(NamePolicy.TRANSLITERATE, "uk")).doesNotContain("\u2192");
    }

    @Test
    void suggestionRefusal_inventedNameThatSoundsNothingLikeTheTerm_isRefusedForItsSound() {
        final TargetValidator checks = validator("uk");

        assertThat(checks.suggestionRefusal(name("Arvelle", TermType.CHARACTER), "\u0413\u0430\u0440\u0434"))
                .isEqualTo("it does not sound like the name");
        assertThat(checks.suggestionRefusal(name("Arvelle", TermType.PLACE), "\u0413\u0430\u0440\u0434"))
                .isEqualTo("it does not sound like the name");
        assertThat(checks.suggestionRefusal(
                        name("Arvelle", TermType.CHARACTER), "\u0410\u0440\u0432\u0435\u043B\u044C"))
                .isNull();
        assertThat(checks.suggestionRefusal(name("Jack", TermType.CHARACTER), "\u0414\u0436\u0435\u043A"))
                .isNull();
    }

    @Test
    void suggestionRefusal_speakingName_isNotJudgedForItsSound() {
        final GlossaryEntry entry = name("Thornwick", TermType.PLACE);
        final TermReading.Reading reading =
                new TermReading.Reading("Thornwick", List.of(), true, false, "thorn + wick");
        final TargetContext context = new TargetContext(List.of(), Map.of(entry.id(), reading), Set.of(), Map.of());
        final TargetValidator checks = TargetValidator.of("uk", "en", NamePolicy.TRANSLITERATE, context);

        assertThat(checks.suggestionRefusal(entry, "\u0422\u0435\u0440\u043D\u043E\u0432\u0438\u043A"))
                .isNull();
    }

    @Test
    void suggestionRefusal_namesOtherThanPersonsAndPlaces_orAnotherPolicy_areNotJudgedForSound() {
        final TargetValidator transliterate = validator("uk");
        final TargetValidator translate = TargetValidator.of("uk", "en", NamePolicy.TRANSLATE, TargetContext.none());

        assertThat(transliterate.suggestionRefusal(name("Arvelle", TermType.ORGANISATION), "\u0413\u0430\u0440\u0434"))
                .isNull();
        assertThat(translate.suggestionRefusal(name("Arvelle", TermType.CHARACTER), "\u0413\u0430\u0440\u0434"))
                .isNull();
    }

    private static TargetValidator validator(final String target) {
        return TargetValidator.of(target, "en", NamePolicy.TRANSLITERATE, TargetContext.none());
    }

    private static GlossaryEntry name(final String term, final TermType type) {
        return GlossaryEntry.of("p1:" + term, "p1", term, null, type, Gender.MALE, false);
    }
}
