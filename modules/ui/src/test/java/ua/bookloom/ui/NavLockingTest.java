package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.ui.state.BookBriefViewModel;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.ImportViewModel;
import ua.bookloom.ui.state.OpenedBookFixture;
import ua.bookloom.ui.state.RunState;
import ua.bookloom.ui.state.SettingsViewModel;
import ua.bookloom.ui.state.StateMirror;

/** The navigation column shows a locked step as locked, says why on hover and still answers a click. */
class NavLockingTest extends ShellTestBase {

    private static final String LOCKED = "nav-item-locked";

    private static final Path BOOK = Path.of("Frankenstein.epub");

    private final ScriptedProjectService projects = new ScriptedProjectService();

    @Override
    protected Injector createInjector(final Locale locale) {
        return UiTestInjector.builder(locale).projects(projects).gated().build();
    }

    private void openBook(final String source, final @Nullable String target) {
        final CurrentProject project = injector.getInstance(CurrentProject.class);
        onFx(() -> OpenedBookFixture.open(project, source, target));
    }

    @ParameterizedTest
    @ValueSource(strings = {"nav-import", "nav-book-brief", "nav-names-style", "nav-translating", "nav-export"})
    void navigation_noProject_lockedEntriesCarryTheStyleAndSayStepsUnlockWhenAProjectIsOpen(final String id) {
        // IF the column did not follow the lock, THEN every step would look available with no project open.
        final Button entry = (Button) required(id);

        assertThat(entry.getStyleClass()).contains(LOCKED);
        assertThat(entry.isDisabled()).isFalse();
        assertThat(TooltipProbe.tipText(entry)).isEqualTo("Steps unlock when a project is open");
    }

    @ParameterizedTest
    @ValueSource(strings = {"nav-projects", "nav-settings"})
    void navigation_noProject_projectsAndSettingsAreNotLocked(final String id) {
        final Button entry = (Button) required(id);

        assertThat(entry.getStyleClass()).doesNotContain(LOCKED);
        assertThat(TooltipProbe.tipText(entry))
                .isNotEqualTo("Steps unlock when a project is open")
                .isNotBlank();
    }

    @Test
    void navigation_noProject_clickingALockedEntryChangesNothing() {
        onFx(((Button) required("nav-translating"))::fire);

        assertThat(navigator.currentView().get()).isNull();
    }

    @Test
    void navigation_bookWithoutLanguages_locksOnlyTheLanguageStepsAndNamesTheBrief() {
        openBook("en", null);

        assertThat(required("nav-book-brief").getStyleClass()).doesNotContain(LOCKED);
        assertThat(required("nav-export").getStyleClass()).doesNotContain(LOCKED);
        assertThat(required("nav-names-style").getStyleClass()).contains(LOCKED);
        assertThat(TooltipProbe.tipText(required("nav-translating"))).isEqualTo("Choose the languages in Book Brief");
    }

    @Test
    void navigation_languagesChosen_unlocksAndRestoresTheOrdinaryExplanation() {
        openBook("en", null);
        openBook("en", "uk");

        final Button translating = (Button) required("nav-translating");
        assertThat(translating.getStyleClass()).doesNotContain(LOCKED);
        assertThat(TooltipProbe.tipText(translating)).isNotEqualTo("Choose the languages in Book Brief");
    }

    @Test
    void navigation_underUkrainian_theReasonIsInUkrainian() {
        useLocale(Locale.forLanguageTag("uk"));

        assertThat(TooltipProbe.tipText(required("nav-export")))
                .isEqualTo("Кроки стануть доступні, коли відкрито проєкт");
    }

    private void show(final ViewNames view) {
        onFx(() -> navigator.navigate(view));
    }

    private void press(final String id) {
        onFx(((Button) required(id))::fire);
    }

    // IF a footer's Continue could step into a locked screen, THEN it would bypass the lock the navigation column
    // keeps; it stands disabled beside the same reason, pressing it goes nowhere, and the footer's Back always leads
    // out.
    @Test
    void footer_continueIntoALockedStep_isDisabledWithTheReasonAndBackLeadsOut() {
        openBook("en", null);
        show(ViewNames.BOOK_BRIEF);

        press("brief-continue");

        assertThat(navigator.currentView().get()).isEqualTo(ViewNames.BOOK_BRIEF);
        assertThat(required("brief-continue").isDisabled()).isTrue();
        assertThat(((Label) required("brief-continue-hint")).getText()).isEqualTo("Choose the languages in Book Brief");
        press("brief-back");
        assertThat(navigator.currentView().get()).isEqualTo(ViewNames.IMPORT);
    }

    // IF the lock outlived the choice it waited for, THEN Continue would stay refused after the languages were set.
    @Test
    void footer_continueOnceTheLanguagesAreChosen_opensTheNextStepAndItsBackReturns() {
        openBook("en", "uk");
        show(ViewNames.BOOK_BRIEF);

        press("brief-continue");
        assertThat(navigator.currentView().get()).isEqualTo(ViewNames.NAMES_STYLE);

        press("names-style-back");
        assertThat(navigator.currentView().get()).isEqualTo(ViewNames.BOOK_BRIEF);
    }

    // IF the run's state locked a step, THEN a person could not reach Settings to fix an unreachable program, or Import
    // while a run waits; the run-state table locks model actions, never navigation (the no-project lock is a separate
    // rule).
    @ParameterizedTest
    @EnumSource(RunState.class)
    void navigation_everyRunState_locksNoStep(final RunState state) {
        openBook("en", "uk");
        final StateMirror mirror = injector.getInstance(StateMirror.class);

        onFx(() -> {
            mirror.publishRunStarted("project-1", "Frankenstein.epub", null);
            mirror.publishRunState(state);
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(scene.getRoot().lookupAll("." + LOCKED)).isEmpty();
    }

    // Imports the fixture through the real path, so Import shows its footer with Translate automatically.
    private void importBook() throws TimeoutException {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        show(ViewNames.IMPORT);
        final ImportViewModel imports = injector.getInstance(ImportViewModel.class);
        onFx(() -> imports.open(BOOK));
        WaitForAsyncUtils.waitFor(
                10,
                TimeUnit.SECONDS,
                () -> ThemeTestSupport.onFx(() -> !imports.opening().get()));
        WaitForAsyncUtils.waitForFxEvents();
        show(ViewNames.IMPORT);
    }

    private void chooseModel() {
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
    }

    // IF a step that needs the target language opened without it, THEN its Start would have nothing to translate into
    // (owner decision of 2026-11-15); both stay locked and name the brief.
    @Test
    void bookWithoutTarget_locksNamesAndStyleAndTranslating() throws TimeoutException {
        importBook();
        chooseModel();

        assertThat(required("nav-names-style").getStyleClass()).contains(LOCKED);
        assertThat(required("nav-translating").getStyleClass()).contains(LOCKED);
        assertThat(TooltipProbe.tipText(required("nav-names-style"))).isEqualTo("Choose the languages in Book Brief");
        assertThat(isVisibleInScene("translating-banner")).isFalse();
    }

    // IF the language chosen in Import's question did not reach the brief, THEN the two steps would stay locked after
    // the person answered it.
    @Test
    void targetChosenInTheDialog_unlocksBoth() throws TimeoutException {
        importBook();
        chooseModel();

        press("import-auto");
        WaitForAsyncUtils.waitFor(
                10, TimeUnit.SECONDS, () -> ThemeTestSupport.onFx(() -> isVisibleInScene("targetlanguage-card")));
        @SuppressWarnings("unchecked")
        final ComboBox<String> into = (ComboBox<String>) required("targetlanguage-into");
        onFx(() -> into.getSelectionModel().select("uk"));
        press("targetlanguage-start");

        assertThat(required("nav-names-style").getStyleClass()).doesNotContain(LOCKED);
        assertThat(required("nav-translating").getStyleClass()).doesNotContain(LOCKED);
    }

    // IF a start action could be pressed with no model, THEN it would start nothing; each is off and names the model.
    @ParameterizedTest
    @CsvSource({"IMPORT, import-auto", "NAMES_STYLE, names-style-start", "TRANSLATING, translating-start"})
    void noModelChosen_everyStartActionIsDisabledWithTheModelTooltip(final ViewNames view, final String id)
            throws TimeoutException {
        importBook();
        onFx(() -> injector.getInstance(BookBriefViewModel.class).setTargetLanguage("uk"));

        show(view);

        assertThat(required(id).isDisabled()).isTrue();
        assertThat(TooltipProbe.tipText(required(id)))
                .isEqualTo("Choose an AI model in Settings › Providers, then start the translation.");
        press(id);
        assertThat(navigator.currentView().get()).isEqualTo(view);
    }
}
