package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.pipeline.BriefField;
import ua.bookloom.api.pipeline.BriefSuggestion;
import ua.bookloom.api.pipeline.FieldEvidence;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.api.pipeline.SetupAssistant;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.Register;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ScriptedSetupAssistant;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.state.SettingsViewModel;
import ua.bookloom.ui.state.WorkflowProgress;

/**
 * The book-brief screen the application builds, read from the real scene: the state with no book open and its way to
 * the import screen, the Languages card (the boxes, the source the book declares and the same-language refusal), and
 * the buttons that move around the workflow, and the evidence the model's style suggestion shows under each field. The
 * other cards are in {@code BookBriefScreenCardsTest}.
 */
class BookBriefScreenTest extends BookBriefScreenTestBase {

    // IF the brief showed an empty form with no book, THEN a person would fill in a language for nothing.
    @Test
    void screen_noBookOpen_reportsItAndPresentsNoLanguageBoxes() {
        showBrief();

        assertThat(isShown("nobook-card")).isTrue();
        assertThat(((Label) required("nobook-report")).getText()).isNotBlank();
        assertThat(optional("brief-target")).isNull();
        assertThat(optional("brief-languages-card")).isNull();
    }

    // IF the route to the import screen were not wired, THEN a person on an empty brief would have no way forward.
    @Test
    void nobookOpen_noBookOpen_firingItMovesToTheImportScreen() {
        showBrief();

        onFx(() -> button("nobook-open").fire());

        assertThat(currentView()).isEqualTo(ViewNames.IMPORT);
    }

    // IF the empty report stayed after a book was opened, THEN the brief would say no book is open beside a book.
    @Test
    void screen_bookOpenedThenBriefShownAgain_showsTheBriefAndNotTheReport() throws TimeoutException {
        showBrief();
        assertThat(isShown("nobook-card")).isTrue();

        openFrankensteinThenShowBrief();

        assertThat(isShown("brief-languages-card")).isTrue();
        assertThat(isShown("nobook-card")).isFalse();
    }

    // IF the opening of a book under a brief that is already showing were missed, THEN the report of no book would
    // stay up beside a book, until the person happened to navigate away and back.
    @Test
    void screen_bookOpenedWhileBriefDisplayed_swapsToBriefWithoutNavigating() throws TimeoutException {
        showBrief();
        projects.on(FRANKENSTEIN, Result.ok(BookFixtures.frankensteinImport()));

        openBook(FRANKENSTEIN);

        assertThat(currentView()).isEqualTo(ViewNames.BOOK_BRIEF);
        assertThat(isShown("brief-languages-card")).isTrue();
        assertThat(isShown("nobook-card")).isFalse();
    }

    // IF a switch that does nothing stayed on the brief, THEN the person would set a choice the run never reads.
    @Test
    void brief_shown_hasNoChapterSummariesSwitchAndNoStoryShape() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(isShown("brief-languages-card")).isTrue();
        assertThat(optional("brief-summaries")).isNull();
        assertThat(optional("brief-tone-story-shape-field")).isNull();
        assertThat(optional("brief-tone-story-shape")).isNull();
    }

    // IF the source were a fixed label, THEN a mis-declared book could not be corrected.
    @Test
    void source_bookDeclaringEnglish_isAnEnabledSearchableBoxShowingEnglish() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(box("brief-source").isDisabled()).isFalse();
        assertThat(box("brief-source").isEditable()).isTrue();
        assertThat(box("brief-source").getCommitted()).isEqualTo("en");
        assertThat(box("brief-source").getEditor().getText()).isEqualTo("English");
    }

    // IF a book declaring nothing were shown with a guessed language, THEN the screen would state a fact nobody knows;
    // IF Auto blocked Continue, THEN the person would have to guess one.
    @Test
    void source_bookDeclaringNothing_isAutoSaysSoAndLeavesContinueOpen() throws TimeoutException {
        openBookThenShowBrief(Path.of("Diary.txt"), BookFixtures.declaringNoLanguage("diary", BookFormat.TXT, 1));
        onFx(() -> briefModel().setTargetLanguage("uk"));

        assertThat(brief().sourceLanguage()).isNull();
        assertThat(box("brief-source").getEditor().getText()).isEqualTo("Find out from the text");
        assertThat(isShown("brief-source-undeclared")).isTrue();
        assertThat(button("brief-continue").isDisabled()).isFalse();

        onFx(() -> box("brief-source").select("en"));

        assertThat(brief().sourceLanguage()).isEqualTo("en");
        assertThat(isShown("brief-source-undeclared")).isFalse();
        assertThat(button("brief-continue").isDisabled()).isFalse();
    }

    // IF the two lists differed or were cut short, THEN a language could be a source and not a target; the source list
    // is the target's with Auto in front.
    @Test
    void boxes_bookOpened_bothHoldTheSameThirtyFourLanguagesAndTheSourceAlsoAuto() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(box("brief-source").getItems()).hasSize(35);
        assertThat(box("brief-target").getItems()).hasSize(34);
        assertThat(box("brief-source").getItems().subList(1, 35))
                .containsExactlyElementsOf(box("brief-target").getItems());
        assertThat(box("brief-target").getCommitted()).isNull();
    }

    // IF an empty target looked like any optional field, THEN a person would not see why Continue stays unavailable.
    @Test
    void target_empty_isMarkedRequiredUntilALanguageIsChosen() throws TimeoutException {
        openFrankensteinThenShowBrief();
        assertThat(isShown("brief-target-required")).isTrue();
        assertThat(((Label) required("brief-target-required")).getText())
                .isEqualTo("Required: choose the language to translate into.");

        onFx(() -> box("brief-target").select("uk"));

        assertThat(isShown("brief-target-required")).isFalse();
    }

    // IF a choice in the box did not reach the brief, THEN the run would use a language the person did not pick.
    @ParameterizedTest
    @ValueSource(strings = {"pl", "de", "la"})
    void target_chosenInTheBox_reachesTheBrief(final String tag) throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> box("brief-target").select(tag));

        assertThat(brief().targetLanguage()).isEqualTo(tag);
    }

    // IF the box did not follow the view model, THEN it would show one language while the run used another.
    @ParameterizedTest
    @ValueSource(strings = {"pl", "de"})
    void target_setInTheViewModel_isShownInTheBox(final String tag) throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> briefModel().setTargetLanguage(tag));

        assertThat(box("brief-target").getCommitted()).isEqualTo(tag);
    }

    // IF a language outside the list were refused, THEN a person translating Latin could not say so.
    @Test
    void target_latinTypedAndFocusLeft_isAcceptedAsLa() throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> {
            box("brief-target").getEditor().requestFocus();
            box("brief-target").getEditor().setText("Latin");
        });
        onFx(() -> button("brief-back").requestFocus());

        assertThat(brief().targetLanguage()).isEqualTo("la");
        assertThat(box("brief-target").getEditor().getText()).isEqualTo("Latin");
    }

    // IF unrecognised text were taken as a language, THEN the model would be told to translate into Elvish.
    @Test
    void target_elvishTypedAndFocusLeft_keepsThePreviousChoice() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> briefModel().setTargetLanguage("pl"));

        onFx(() -> {
            box("brief-target").getEditor().requestFocus();
            box("brief-target").getEditor().setText("Elvish");
        });
        onFx(() -> button("brief-back").requestFocus());

        assertThat(brief().targetLanguage()).isEqualTo("pl");
    }

    // IF the same language on both sides raised no message, THEN a run would translate a book into its own language.
    @Test
    void sameLanguage_sourceAndTargetEnglish_showsTheMessageAndBlocksContinueUntilTheyDiffer() throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> box("brief-target").select("en"));

        assertThat(isShown("brief-languages-same")).isTrue();
        assertThat(textOf("brief-languages-same")).contains("The source and target languages are the same.");
        assertThat(button("brief-continue").isDisabled()).isTrue();
        // A disabled button shows no tooltip, so the toolbar says what is missing beside it.
        assertThat(((Label) required("brief-continue-hint")).getText()).isEqualTo("Choose the languages in Book Brief");

        onFx(() -> box("brief-target").select("uk"));

        assertThat(isShown("brief-languages-same")).isFalse();
        assertThat(button("brief-continue").isDisabled()).isFalse();
        assertThat(scene.getRoot().lookup("#brief-continue-hint")).isNull();
    }

    // IF Back were not wired, THEN a person could not return to the book they opened.
    @Test
    void backControl_bookOpened_firingItMovesToTheImportScreen() throws TimeoutException {
        openFrankensteinThenShowBrief();

        onFx(() -> button("brief-back").fire());

        assertThat(currentView()).isEqualTo(ViewNames.IMPORT);
    }

    // IF Continue were not wired to the workflow, THEN a person who has briefed the run could not go on; and
    // IF it did not mark the step, THEN the navigation would never show the brief as done.
    @Test
    void continueControl_bothLanguagesChosen_movesToNamesAndStyleAndMarksTheBriefDone() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> briefModel().setTargetLanguage("uk"));

        assertThat(button("brief-continue").getText()).isEqualTo("Continue to names & style");
        onFx(() -> button("brief-continue").fire());

        assertThat(currentView()).isEqualTo(ViewNames.NAMES_STYLE);
        assertThat(ThemeTestSupport.onFx(() ->
                        injector.getInstance(WorkflowProgress.class).done().contains(ViewNames.BOOK_BRIEF)))
                .isTrue();
    }

    // IF Continue were available with no target, THEN a run could start toward no language.
    @Test
    void continueControl_noTargetChosen_isUnavailable() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(button("brief-continue").isDisabled()).isTrue();
    }

    // IF the brief were built only for English, THEN a Ukrainian session would show an empty or untranslated report.
    @Test
    void screen_noBookOpenUnderUkrainian_reportsInThatLanguage() {
        useLocale(Locale.forLanguageTag("uk"));
        showBrief();

        assertThat(((Label) required("nobook-report")).getText()).isNotBlank().matches(".*\\p{IsCyrillic}.*");
    }

    // IF the brief showed no evidence, THEN a person would accept the model's register with nothing to judge it by;
    // IF a field the samples disagreed on looked like any other, THEN a guess would pass for a reading of the book.
    @Test
    void suggestStyle_answerWithEvidence_showsTheQuoteAndAgreementAndAnUncertainChip() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        ((ScriptedSetupAssistant) injector.getInstance(SetupAssistant.class))
                .answersBrief(Result.ok(new BriefSuggestion(
                        null,
                        Register.CASUAL,
                        null,
                        null,
                        NarratorPerson.UNSPECIFIED,
                        Gender.UNKNOWN,
                        Map.of(
                                BriefField.REGISTER,
                                        new FieldEvidence(FieldEvidence.Basis.PASSAGES, List.of("Hold on, man"), 2, 2),
                                BriefField.GENRE, new FieldEvidence(FieldEvidence.Basis.UNCERTAIN, List.of(), 1, 2)))));

        fillInAndApply();
        awaitFx(() -> isShown("brief-evidence-register"));

        assertThat(((Label) required("brief-evidence-register")).getText())
                .isEqualTo("“Hold on, man” · 2 of 2 passages");
        assertThat(isShown("brief-evidence-register-uncertain")).isFalse();
        assertThat(isShown("brief-evidence-genre-uncertain")).isTrue();
        assertThat(((Label) required("brief-evidence-genre-uncertain")).getText())
                .isEqualTo("? Uncertain");
        assertThat(((Label) required("brief-evidence-genre")).getText()).isEqualTo("1 of 2 passages");
        assertThat(isShown("brief-evidence-voice")).isFalse();
    }

    // IF the evidence stayed after the person changed the field, THEN it would vouch for a choice the model never made.
    @Test
    void suggestStyle_personChangesASuggestedField_hidesThatFieldsEvidence() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        ((ScriptedSetupAssistant) injector.getInstance(SetupAssistant.class))
                .answersBrief(Result.ok(new BriefSuggestion(
                        null,
                        Register.CASUAL,
                        null,
                        null,
                        NarratorPerson.UNSPECIFIED,
                        Gender.UNKNOWN,
                        Map.of(
                                BriefField.REGISTER,
                                new FieldEvidence(FieldEvidence.Basis.PASSAGES, List.of("Hold on, man"), 2, 2)))));
        fillInAndApply();
        awaitFx(() -> isShown("brief-evidence-register"));

        onFx(() -> briefModel().setRegister(Register.FORMAL_LITERARY));

        assertThat(isShown("brief-evidence-register")).isFalse();
    }

    // IF a gender the book proved looked like the person's own choice, THEN nobody would know to check it.
    @Test
    void suggestStyle_provenNarratorGender_isShownFromTheBookUntilThePersonChangesIt() throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        onFx(() -> briefModel().setNarratorPerson(NarratorPerson.FIRST));
        ((ScriptedSetupAssistant) injector.getInstance(SetupAssistant.class))
                .answersBrief(Result.ok(new BriefSuggestion(
                        null,
                        Register.NEUTRAL,
                        null,
                        null,
                        NarratorPerson.FIRST,
                        Gender.MALE,
                        Map.of(
                                BriefField.NARRATOR_GENDER,
                                new FieldEvidence(
                                        FieldEvidence.Basis.PASSAGES, List.of("Hold on tight, Ray"), 1, 2)))));

        fillInAndApply();
        awaitFx(() -> isShown("brief-tone-narrator-gender-origin"));

        assertThat(((Label) required("brief-tone-narrator-gender-origin")).getText())
                .isEqualTo("Male, from the book");
        assertThat(((Label) required("brief-evidence-narrator-gender")).getText())
                .isEqualTo("“Hold on tight, Ray” · 1 of 2 passages");
        assertThat(isShown("brief-evidence-narrator-gender-uncertain")).isFalse();

        onFx(() -> briefModel().setNarratorGender(Gender.FEMALE));

        assertThat(isShown("brief-tone-narrator-gender-origin")).isFalse();
    }

    // IF the screen showed Balanced as if the person chose it, THEN nobody would know the model picks at the start.
    @Test
    void quality_dialByModel_saysTheModelChooses() throws TimeoutException {
        openBookThenShowBrief(FRANKENSTEIN, leftToTheModel(BookFixtures.frankensteinImport()));

        assertThat(isShown("brief-quality-by-model")).isTrue();
        assertThat(textOf("brief-quality-by-model"))
                .isEqualTo("Chosen for the AI model when the translation starts: Fast on a small model, Balanced"
                        + " otherwise.");
        assertThat(segmented("brief-quality").getButtons().get(1).isSelected()).isTrue();
    }

    private static ImportedBook leftToTheModel(final ImportedBook book) {
        final BookBrief brief = Objects.requireNonNull(book.brief());
        return new ImportedBook(
                book.projectId(), book.inspection(), book.profile(), brief.withDialByModel(brief.dial()));
    }
}
