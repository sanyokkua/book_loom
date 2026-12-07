package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.BriefField;
import ua.bookloom.api.pipeline.BriefSuggestion;
import ua.bookloom.api.pipeline.FieldEvidence;
import ua.bookloom.api.pipeline.FieldEvidence.Basis;
import ua.bookloom.api.pipeline.SetupAssistant;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.Register;
import ua.bookloom.ui.FitProbe;
import ua.bookloom.ui.ScriptedSetupAssistant;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * What each predicted field says it stands on (15i.B4's basis, worded by 15i.U4): the passages that agreed, what the
 * model knows of the book, or the code's own count, and an "uncertain" chip on a field nothing supported.
 */
class BookBriefEvidenceBasisTest extends BookBriefScreenTestBase {

    private void suggestWithGenreEvidence(final FieldEvidence evidence) throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        ((ScriptedSetupAssistant) injector.getInstance(SetupAssistant.class))
                .answersBrief(Result.ok(new BriefSuggestion(
                        "Gothic novel",
                        Register.NEUTRAL,
                        null,
                        null,
                        NarratorPerson.UNSPECIFIED,
                        Gender.UNKNOWN,
                        Map.of(BriefField.GENRE, evidence))));
        fillInAndApply();
        awaitFx(() -> isShown("brief-evidence-genre"));
    }

    static Stream<Arguments> basisLines() {
        return Stream.of(
                Arguments.of(
                        Named.of("3 of 4 passages", new FieldEvidence(Basis.PASSAGES, List.of(), 3, 4)),
                        "3 of 4 passages"),
                Arguments.of(
                        Named.of("1 of 1 passage", new FieldEvidence(Basis.PASSAGES, List.of(), 1, 1)),
                        "1 of 1 passage"),
                Arguments.of(
                        Named.of("a quote", new FieldEvidence(Basis.PASSAGES, List.of("a lonely house"), 2, 3)),
                        "“a lonely house” · 2 of 3 passages"),
                Arguments.of(
                        Named.of("knowledge", new FieldEvidence(Basis.KNOWLEDGE, List.of(), 1, 4)),
                        "From what the model knows of this book"),
                Arguments.of(
                        Named.of("measured", new FieldEvidence(Basis.MEASURED, List.of(), 1, 1)),
                        "Counted over the whole book"));
    }

    // IF the basis were worded in "samples" or left out, THEN a person could not tell how many passages of the book
    // stood behind a field, or that it came from what the model remembers.
    @ParameterizedTest
    @MethodSource("basisLines")
    void evidenceLine_suggestedFieldWithABasis_saysWhatItStandsOnWithNoUncertainChip(
            final FieldEvidence evidence, final String expected) throws TimeoutException {
        suggestWithGenreEvidence(evidence);

        assertThat(((Label) required("brief-evidence-genre")).getText()).isEqualTo(expected);
        assertThat(isShown("brief-evidence-genre-uncertain")).isFalse();
    }

    // IF an unsupported field looked like a supported one, THEN a guess would pass for a reading of the book.
    @Test
    void evidenceLine_unsupportedField_showsTheUncertainChipBesideHowManyPassagesAgreed() throws TimeoutException {
        suggestWithGenreEvidence(new FieldEvidence(Basis.UNCERTAIN, List.of(), 1, 4));

        assertThat(isShown("brief-evidence-genre-uncertain")).isTrue();
        assertThat(((Label) required("brief-evidence-genre-uncertain")).getText())
                .isEqualTo("? Uncertain");
        assertThat(((Label) required("brief-evidence-genre")).getText()).isEqualTo("1 of 4 passages");
    }

    // IF a best guess were worded as "n of K passages agree", THEN it would read as a majority the code never found.
    @Test
    void evidenceLine_likelyField_saysItIsTheModelsBestGuessAndExplainsItOnHover() throws TimeoutException {
        suggestWithGenreEvidence(new FieldEvidence(Basis.LIKELY, List.of(), 1, 4));

        assertThat(((Label) required("brief-evidence-genre")).getText()).isEqualTo("The model's best guess");
        assertThat(isShown("brief-evidence-genre-uncertain")).isFalse();
        assertThat(TooltipProbe.tipText(required("brief-evidence-genre"))).contains("best guess");
    }

    @Test
    void evidenceLine_likelyFieldUnderUkrainian_isWordedInUkrainian() throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        suggestWithGenreEvidence(new FieldEvidence(Basis.LIKELY, List.of(), 1, 4));

        assertThat(((Label) required("brief-evidence-genre")).getText()).isEqualTo("Найкраще припущення моделі");
    }

    // IF the chip had no explanation, THEN "uncertain" would not say the field was left as it was.
    @Test
    void uncertainChip_shown_explainsItselfOnHover() throws TimeoutException {
        suggestWithGenreEvidence(new FieldEvidence(Basis.UNCERTAIN, List.of(), 1, 4));

        assertThat(TooltipProbe.tipText(required("brief-evidence-genre-uncertain")))
                .contains("left it as it was");
    }

    // IF the basis words were English only, THEN a Ukrainian session would read English under a Ukrainian field.
    @Test
    void evidenceLine_underUkrainian_isWordedInUkrainian() throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        suggestWithGenreEvidence(new FieldEvidence(Basis.PASSAGES, List.of(), 3, 4));

        assertThat(((Label) required("brief-evidence-genre")).getText())
                .matches(".*\\p{IsCyrillic}.*")
                .doesNotContain("passages");
    }

    // IF the evidence rows were not in the right column, THEN the basis would sit away from the field it vouches for.
    @Test
    void evidenceRows_suggestedField_sitInTheToneCardOfTheRightColumn() throws TimeoutException {
        suggestWithGenreEvidence(new FieldEvidence(Basis.PASSAGES, List.of(), 3, 4));

        assertThat(isInside("brief-evidence-genre", "brief-column-right")).isTrue();
        assertThat(isInside("brief-evidence-genre", "brief-tone-card")).isTrue();
    }

    private void openWithTarget(final String target) throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> briefModel().setTargetLanguage(target));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void answerFill(final BriefSuggestion suggestion) {
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        ((ScriptedSetupAssistant) injector.getInstance(SetupAssistant.class)).answersBrief(Result.ok(suggestion));
    }

    private static BriefSuggestion likelyRegister() {
        return new BriefSuggestion(
                null,
                Register.CASUAL,
                null,
                null,
                NarratorPerson.UNSPECIFIED,
                Gender.UNKNOWN,
                Map.of(BriefField.REGISTER, new FieldEvidence(FieldEvidence.Basis.LIKELY, List.of(), 0, 2)));
    }

    // IF a guess looked like a decision, THEN the person would trust it without looking.
    @Test
    void brief_analysisFilledField_showsLikelyUntilEdited() throws TimeoutException {
        openWithTarget("uk");
        answerFill(likelyRegister());

        fillInAndApply();
        awaitFx(() -> isShown("brief-likely-register"));

        assertThat(((Label) required("brief-likely-register")).getText()).isEqualTo("(likely)");
        assertThat(TooltipProbe.tipText(required("brief-likely-register"))).contains("confirm");
        assertThat(isShown("brief-likely-genre")).isFalse();

        onFx(() -> briefModel().setRegister(Register.NEUTRAL));

        assertThat(isShown("brief-likely-register")).isFalse();
    }

    // IF a "(ймовірно)" mark pushed a Ukrainian label or choice out of its card, THEN the mark would hide what it
    // marks.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"944, 600", "1024, 700", "1280, 800", "1440, 900", "1920, 700"})
    void brief_ukrainianLikelyMarks_fitWhole(final double width, final double height) throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));
        openWithTarget("uk");
        onFx(() -> briefModel().setNarratorPerson(NarratorPerson.FIRST));
        answerFill(new BriefSuggestion(
                null,
                Register.CASUAL,
                null,
                null,
                NarratorPerson.FIRST,
                Gender.FEMALE,
                Map.of(
                        BriefField.REGISTER,
                        new FieldEvidence(FieldEvidence.Basis.LIKELY, List.of(), 0, 2),
                        BriefField.NARRATOR_GENDER,
                        new FieldEvidence(FieldEvidence.Basis.LIKELY, List.of(), 0, 2))));
        fillInAndApply();
        awaitFx(() -> isShown("brief-likely-register"));

        showAtSceneSize(width, height);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(((Label) required("brief-tone-narrator-gender-origin")).getText())
                .isEqualTo("Жіноча (ймовірно)");
        assertThat(ThemeTestSupport.onFx(() -> FitProbe.cutParts(required("brief-tone-card"))))
                .isEmpty();
        assertThat(ThemeTestSupport.onFx(() -> FitProbe.squeezed(required("brief-tone-card"))))
                .isEmpty();
        assertThat(ThemeTestSupport.onFx(() -> FitProbe.overflowing(required("brief-tone-card"), width)))
                .isEmpty();
    }

    // IF a likely narrator's gender read like the book's own, THEN nobody would know to check it.
    @ParameterizedTest
    @CsvSource({
        "LIKELY, MALE, Male (likely)",
        "LIKELY, FEMALE, Female (likely)",
        "PASSAGES, MALE, 'Male, from the book'"
    })
    void brief_narratorGender_namesWhereItCameFrom(
            final FieldEvidence.Basis basis, final Gender gender, final String shown) throws TimeoutException {
        openWithTarget("uk");
        onFx(() -> briefModel().setNarratorPerson(NarratorPerson.FIRST));
        answerFill(new BriefSuggestion(
                null,
                Register.NEUTRAL,
                null,
                null,
                NarratorPerson.FIRST,
                gender,
                Map.of(BriefField.NARRATOR_GENDER, new FieldEvidence(basis, List.of("Hold on tight, Ray"), 1, 2))));

        fillInAndApply();
        awaitFx(() -> isShown("brief-tone-narrator-gender-origin"));

        assertThat(((Label) required("brief-tone-narrator-gender-origin")).getText())
                .isEqualTo(shown);
        assertThat(TooltipProbe.tipText(required("brief-tone-narrator-gender-origin")))
                .isNotBlank();

        onFx(() -> briefModel().setNarratorGender(gender == Gender.MALE ? Gender.FEMALE : Gender.MALE));

        assertThat(isShown("brief-tone-narrator-gender-origin")).isFalse();
    }
}
