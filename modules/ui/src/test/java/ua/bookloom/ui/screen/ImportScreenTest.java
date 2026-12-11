package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.PauseReason;
import ua.bookloom.api.pipeline.Paused;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ProgressFixtures;
import ua.bookloom.ui.ScriptedChatModelFactory;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.state.BookBriefViewModel;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.ImportState;
import ua.bookloom.ui.state.RunState;
import ua.bookloom.ui.state.StateMirror;

/**
 * The import screen the application builds, read from the real scene: what each of its four states shows, what is
 * disabled while a book opens, what Continue and Translate automatically do, and how it reads in Ukrainian. "Wired" is asserted behaviourally,
 * by driving the view model and reading the node, and by firing the node and reading where the application went.
 *
 * <p>Two things are deliberately not driven through the real gesture. The JavaFX headless glass platform throws
 * "Not supported yet" for any drag-and-drop clipboard read, so a {@code DragEvent} can be built but its files cannot
 * be read, and the file chooser is a native dialog with no headless implementation; both funnel into the same
 * {@code ImportViewModel.open}, which is driven here and in {@code ImportViewModelTest}. The running-app check in the
 * Definition of Done covers the two gestures themselves.
 */
class ImportScreenTest extends TranslatingScreenTestBase {

    private static final String AUTO = "import-auto";

    @TempDir
    private Path dir;

    private ScriptedChatModelFactory chatModels = models;

    @Override
    protected Injector createInjector(final Locale locale) {
        return runGraph(locale).models(chatModels).errorPresenter(errors).build();
    }

    private void pressAutoAndAwaitTheRun() throws Exception {
        onFx(() -> button(AUTO).fire());
        job.awaitRunStarted();
        awaitFx(() -> labelText("shell-run-state").startsWith("0 % done"));
    }

    private void pauseWith(final JobProgress progress) throws TimeoutException {
        onFx(() -> button("translating-pause").fire());
        job.emit(new Paused(PauseReason.REQUESTED, null, progress, null, 0, 0));
        awaitFx(() -> labelText("shell-run-state").startsWith("Paused at"));
        openImport();
    }

    // IF the open book with a target and a model were not offered the one-press run, THEN the person would walk three
    // screens to start it; Continue stays as the step-by-step way.
    @Test
    void import_openBookWithTargetAndModel_offersTranslateAutomatically() throws TimeoutException {
        readyToStart();

        assertThat(button(AUTO).getText()).isEqualTo("Translate automatically");
        assertThat(button(AUTO).isDisabled()).isFalse();
        assertThat(button(AUTO).getStyleClass()).contains("btn-primary");
        assertThat(TooltipProbe.tipText(button(AUTO)))
                .isEqualTo("BookLoom fills in the Book Brief, finds and prepares the names, translates and proofreads"
                        + " the book by itself. You can review everything afterwards.");
        assertThat(button("import-continue").getStyleClass()).contains("btn-secondary");
    }

    // IF the press did not start the run where its progress and errors are shown, THEN nothing would seem to happen.
    @Test
    void import_translateAutomaticallyPressed_opensTranslatingAndStartsTheRun() throws Exception {
        readyToStart();

        onFx(() -> button(AUTO).fire());

        job.awaitRunStarted();
        assertThat(engine.requests()).hasSize(1);
        assertThat(currentView()).isEqualTo(ViewNames.TRANSLATING);
    }

    // IF the action sent a command of its own, THEN "automatic" would be a second kind of run; it is the one START,
    // and the run itself skips what the person already did.
    @Test
    void import_briefAndNamesDoneByThePerson_startsTheSameRunWithNoSecondCommand() throws Exception {
        readyToStart();
        onFx(() -> injector.getInstance(BookBriefViewModel.class).setGenre("Fantasy"));
        final String projectId = ThemeTestSupport.onFx(() -> Objects.requireNonNull(
                        injector.getInstance(CurrentProject.class).book().get())
                .projectId());

        onFx(() -> button(AUTO).fire());

        job.awaitRunStarted();
        assertThat(engine.requests()).singleElement().satisfies(request -> {
            assertThat(request.projectId()).isEqualTo(projectId);
            assertThat(request.modelPrepare()).isTrue();
        });
        assertThat(namesPass.runs()).isEmpty();
    }

    // IF a refused start were told on Import, THEN the person would read it where the run is not shown.
    @Test
    void import_startRefusedByTheProvider_bannerIsOnTranslatingAndNotOnImport() throws Exception {
        chatModels = ScriptedChatModelFactory.failing(
                AppError.of(ErrorCode.unreachable, "Ollama unreachable", "Ollama could not be reached."));
        useLocale(Locale.ENGLISH);
        readyToStart();

        onFx(() -> button(AUTO).fire());
        awaitFx(() -> isShown("translating-banner"));

        assertThat(currentView()).isEqualTo(ViewNames.TRANSLATING);
        openImport();
        assertThat(isShown("translating-banner")).isFalse();
        assertThat(engine.requests()).isEmpty();
    }

    // IF a paused run were offered a fresh start here, THEN a second run would begin beside the one to resume.
    @Test
    void import_pausedRun_offersGoToTranslating() throws Exception {
        readyToStart();
        pressAutoAndAwaitTheRun();
        pauseWith(ProgressFixtures.progress(1, 2, 5, 0, 5));

        assertThat(button(AUTO).getText()).isEqualTo("Go to Translating");
        onFx(() -> button(AUTO).fire());

        assertThat(currentView()).isEqualTo(ViewNames.TRANSLATING);
        assertThat(engine.requests()).hasSize(1);
        assertThat(job.calls()).doesNotContain("resume");
    }

    // IF "no segment decided" were read as "nothing started", THEN a run paused in its names step would be started
    // again from Import instead of resumed.
    @Test
    void import_runPausedInPrepareAtZeroPercent_offersGoToTranslatingAndNoStart() throws Exception {
        readyToStart();
        pressAutoAndAwaitTheRun();
        final JobProgress prepare = new JobProgress(JobStage.PREP, 1, 1, 0, 0, 142, 1, 1, 0, 0);
        job.emit(new StageStarted(JobStage.PREP, prepare));
        pauseWith(prepare);

        assertThat(button(AUTO).getText()).isEqualTo("Go to Translating");
        onFx(() -> button(AUTO).fire());
        assertThat(isShown("translating-resume")).isTrue();
        assertThat(isShown("translating-start")).isFalse();
    }

    // IF the action could be pressed with no model, THEN it would start nothing; and IF Import showed the cannot-start
    // banner, THEN a warning would stand where nothing in it can be done.
    @Test
    void import_noModel_actionIsDisabledAndNoBannerIsShown() throws TimeoutException {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(BOOK);
        chooseTarget();

        assertThat(button(AUTO).isDisabled()).isTrue();
        assertThat(TooltipProbe.tipText(button(AUTO)))
                .isEqualTo("Choose an AI model in Settings › Providers, then start the translation.");
        assertThat(isShown("translating-banner")).isFalse();
        assertThat(engine.requests()).isEmpty();
    }

    // IF the action or its explanation stayed English, THEN the screen would be half translated.
    @Test
    void import_ukrainian_actionAndTooltipAreTranslated() throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));
        readyToStart();

        assertThat(button(AUTO).getText()).isEqualTo("Перекласти автоматично");
        assertThat(TooltipProbe.tipText(button(AUTO)))
                .isEqualTo("BookLoom сам заповнить опис книги, знайде й підготує імена, перекладе та вичитає книгу."
                        + " Усе можна переглянути потім.");
    }

    // IF a state's parts were shown before anything was chosen, THEN the person would see a card, a progress bar, a
    // refusal or a warning about nothing.
    @ParameterizedTest
    @ValueSource(strings = {"import-card", "import-verdict", "import-about", "import-verdict-bar"})
    void screen_nothingChosenYet_doesNotShowTheOtherStatesParts(final String id) {
        openImport();

        assertThat(isShown(id)).isFalse();
    }

    // IF the drop zone or the browse control were missing or disabled at rest, THEN a person could not choose a book at
    // all; and IF the drop zone did not accept a drag, THEN dropping a file would do nothing.
    @Test
    void screen_nothingChosenYet_showsDropzoneAndEnabledBrowseWithDragHandlers() {
        openImport();

        assertThat(isShown("import-dropzone")).isTrue();
        assertThat(required("import-dropzone").getOnDragOver()).isNotNull();
        assertThat(required("import-dropzone").getOnDragDropped()).isNotNull();
        assertThat(button("import-browse").getText()).isEqualTo("Browse files...");
        assertThat(button("import-browse").isDisable()).isFalse();
    }

    // IF Continue or any card row existed before a book was opened, THEN a person could proceed with no book.
    @Test
    void screen_nothingChosenYet_hasNoContinueAndNoCardRows() {
        openImport();

        assertThat(optional("import-continue")).isNull();
        assertThat(optional("import-verdict-choose")).isNull();
        assertThat(idsStartingWith("import-row-")).isEmpty();
    }

    // IF a drop that carried no file opened something, THEN a stray drag from another application would start an open.
    @Test
    void openDropped_noFiles_opensNothing() {
        openImport();

        onFx(() -> injector.getInstance(ImportController.class).openDropped(List.of()));

        assertThat(projects.imports()).isEmpty();
        assertThat(state()).isEqualTo(new ImportState.Idle());
    }

    // IF a drop of several files opened any but the first, THEN which book became the open one would be arbitrary; and
    // IF none were opened, THEN dropping on the zone would do nothing.
    @Test
    void openDropped_severalFiles_opensOnlyTheFirst() throws TimeoutException {
        final Path first = dir.resolve("first.epub");
        final Path second = dir.resolve("second.epub");
        projects.on(first, Result.ok(BookFixtures.frankensteinImport()));
        openImport();

        onFx(() -> injector.getInstance(ImportController.class).openDropped(List.of(first, second)));
        awaitFx(() -> !viewModel().opening().get());

        assertThat(projects.imports()).containsExactly(first);
        assertThat(state()).isInstanceOf(ImportState.Detected.class);
    }

    // IF a drop while a finished project is open still asked first, THEN a new book would wait on a question whose
    // only safe answer is always the same; and IF it replaced the open project, THEN a finished translation would go.
    @Test
    void openDropped_finishedProjectOpen_opensTheBookAsANewProjectWithoutAsking() throws TimeoutException {
        final Path first = dir.resolve("Frankenstein.epub");
        final Path second = dir.resolve("Dracula.epub");
        projects.on(first, Result.ok(BookFixtures.frankensteinImport()));
        projects.on(second, Result.ok(BookFixtures.imported("p2", BookFormat.EPUB, "en", "Dracula", "Bram Stoker", 5)));
        openImport();
        openBook(first);
        final StateMirror mirror = injector.getInstance(StateMirror.class);
        mirror.publishRunStarted("project-1", "Frankenstein.epub", null);
        mirror.publishRunState(RunState.COMPLETED);
        awaitFx(() -> mirror.runState().get() == RunState.COMPLETED);

        onFx(() -> injector.getInstance(ImportController.class).openDropped(List.of(second)));
        awaitFx(() -> projects.imports().size() == 2 && !viewModel().opening().get());

        assertThat(scene.getRoot().lookup(".dialog-card"))
                .as("no question is asked")
                .isNull();
        assertThat(projects.imports()).containsExactly(first, second);
        assertThat(projects.removedProjects()).isEmpty();
        assertThat(textOf("import-row-file")).contains("Dracula.epub");
    }

    // IF the screen said nothing while the run stopped, THEN the drop would seem lost; IF it took a second book
    // meanwhile, THEN two books would race to be the open one.
    @Test
    void openDropped_projectOpenAndRunRunning_saysTheRunIsStoppingThenOpensTheBook() throws TimeoutException {
        final Path first = dir.resolve("Frankenstein.epub");
        final Path second = dir.resolve("Dracula.epub");
        projects.on(first, Result.ok(BookFixtures.frankensteinImport()));
        projects.on(second, Result.ok(BookFixtures.imported("p2", BookFormat.EPUB, "en", "Dracula", "Bram Stoker", 5)));
        openImport();
        openBook(first);
        final StateMirror mirror = injector.getInstance(StateMirror.class);
        mirror.publishRunStarted("project-1", "Frankenstein.epub", null);
        mirror.publishRunState(RunState.RUNNING);
        awaitFx(() -> mirror.runState().get() == RunState.RUNNING);

        onFx(() -> injector.getInstance(ImportController.class).openDropped(List.of(second)));
        awaitFx(() -> state() instanceof ImportState.Stopping);

        assertThat(textOf("import-verdict-text"))
                .isEqualTo("Stopping the run... Dracula.epub opens once it has stopped.");
        assertThat(isShown("import-verdict-bar")).isTrue();
        assertThat(optional("import-verdict-cancel")).isNull();
        assertThat(button("import-browse").isDisabled()).isTrue();
        assertThat(scene.getRoot().lookup(".dialog-card")).isNull();
        assertThat(projects.imports()).containsExactly(first);

        mirror.publishRunState(RunState.STOPPED);
        awaitFx(() -> projects.imports().size() == 2 && !viewModel().opening().get());

        assertThat(projects.imports()).containsExactly(first, second);
        assertThat(projects.removedProjects()).isEmpty();
        assertThat(textOf("import-row-file")).contains("Dracula.epub");
    }

    // IF the open book were held by the screen instead of the view model, THEN leaving and returning would forget it
    // while the later screens still read it.
    @Test
    void screen_leftAndReturnedTo_stillReportsTheOpenBook() throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(source);
        onFx(() -> shell.activate(ViewNames.SETTINGS));

        openImport();

        openFold();
        assertThat(isShown("import-card")).isTrue();
        assertThat(textOf("import-row-file")).contains("Frankenstein.epub");
    }

    // IF the card still showed the first book after a second was opened, THEN the person would translate a different
    // book from the one on screen.
    @Test
    void card_secondBookOpened_reportsTheSecondAndTheFirstIsReleased() throws TimeoutException {
        final Path first = dir.resolve("Frankenstein.epub");
        final Path second = dir.resolve("Candide.epub");
        projects.on(first, Result.ok(BookFixtures.frankensteinImport()));
        projects.on(
                second,
                Result.ok(BookFixtures.imported("candide", BookFormat.EPUB, "fr", "Candide", "Voltaire", 1, 1)));
        openImport();
        openBook(first);

        openBook(second);

        assertThat(textOf("import-row-file")).contains("Candide.epub").doesNotContain("Frankenstein.epub");
        assertThat(textOf("import-row-titleAuthor")).contains("Candide");
        assertThat(projects.closedProjects()).hasSize(1);
    }

    // IF a label were still English in Ukrainian, THEN the screen would be half translated.
    @Test
    void screenInUkrainian_dropzoneAndCardLabelsDifferFromEnglish() throws TimeoutException {
        final Path source = dir.resolve("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        final String englishBrowse = button("import-browse").getText();
        openBook(source);
        final List<String> englishRow = textsUnder(required("import-row-file"));

        useLocale(Locale.forLanguageTag("uk"));
        openImport();
        final String ukrainianBrowse = button("import-browse").getText();
        openBook(source);
        final List<String> ukrainianRow = textsUnder(required("import-row-file"));

        assertThat(ukrainianBrowse).isNotBlank().isNotEqualTo(englishBrowse);
        assertThat(ukrainianRow).isNotEqualTo(englishRow);
        assertThat(String.join(" ", ukrainianRow)).contains("Frankenstein.epub");
    }
}
