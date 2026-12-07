package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import com.google.inject.Key;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.ui.BackgroundExecutor;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ProjectFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.dialog.RecordingTargetLanguagePrompt;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.TargetBeforeStart;

/**
 * Translate automatically on Import for a book whose brief has no target language (design D23): the press asks
 * "Translate into which language?", stores the answer in the brief and goes on with the one START; a cancel starts
 * nothing, and with no AI model the action stays off and asks nothing.
 */
class ImportAutoTargetScreenTest extends TranslatingScreenTestBase {

    private static final String AUTO = "import-auto";

    private final RecordingTargetLanguagePrompt target = new RecordingTargetLanguagePrompt();

    @Override
    protected Injector createInjector(final Locale locale) {
        return runGraph(locale)
                .prompt(prompt)
                .errorPresenter(errors)
                .targetLanguagePrompt(target)
                .build();
    }

    private void bookWithoutTarget() throws TimeoutException {
        projects.on(BOOK, Result.ok(BookFixtures.frankensteinImport()));
        openImport();
        openBook(BOOK);
    }

    private void pressAndAwaitTheQuestion() throws TimeoutException {
        onFx(() -> button(AUTO).fire());
        awaitFx(() -> !target.asked().isEmpty());
    }

    private BookBrief brief() {
        return ThemeTestSupport.onFx(() -> Objects.requireNonNull(
                injector.getInstance(CurrentProject.class).brief().get()));
    }

    // IF the press with no target were refused, THEN the first book of every person would need the Book Brief, the
    // screen the action exists to skip; it asks, stores the answer and starts.
    @Test
    void translateAutomatically_noTargetLanguage_asksAndStartsAfterTheAnswer() throws Exception {
        bookWithoutTarget();
        chooseModel();

        pressAndAwaitTheQuestion();
        assertThat(target.asked()).containsExactly(new RecordingTargetLanguagePrompt.Asked("en", List.of()));
        onFx(() -> target.choose("uk"));

        job.awaitRunStarted();
        assertThat(brief().targetLanguage()).isEqualTo("uk");
        assertThat(currentView()).isEqualTo(ViewNames.TRANSLATING);
        assertThat(engine.requests()).hasSize(1);
    }

    // IF the run started while the brief was still on its way to the store, THEN the engine would read a stored brief
    // with no target and refuse, or translate under the old one.
    @Test
    void translateAutomatically_answerWhileTheSaveIsHeld_startsOnlyOnceTheBriefIsStored() throws Exception {
        bookWithoutTarget();
        chooseModel();
        pressAndAwaitTheQuestion();
        projects.holdBriefSaves();

        onFx(() -> target.choose("uk"));
        awaitEverythingButTheHeldSave();

        assertThat(engine.requests()).isEmpty();
        projects.releaseBriefSaves();
        job.awaitRunStarted();
        assertThat(projects.briefs().getLast().targetLanguage()).isEqualTo("uk");
        assertThat(engine.requests()).hasSize(1);
    }

    // IF a refused save still started the run, THEN the run would go on under a brief the store does not hold.
    @Test
    void translateAutomatically_answerWhoseSaveIsRefused_startsNothing() throws Exception {
        bookWithoutTarget();
        chooseModel();
        pressAndAwaitTheQuestion();
        projects.onUpdateBrief(Result.err(AppError.of(ErrorCode.internal, "Not saved", "The disk is full.")));

        onFx(() -> target.choose("uk"));
        ProjectFixtures.awaitBackgroundIdle(injector);

        assertThat(projects.briefs()).isNotEmpty();
        assertThat(engine.requests()).isEmpty();
        assertThat(currentView()).isEqualTo(ViewNames.IMPORT);
    }

    // IF a second press asked again while the first question was open, THEN two answers could start two runs.
    @Test
    void translateAutomatically_pressedTwiceBeforeTheAnswer_asksOnce() throws Exception {
        bookWithoutTarget();
        chooseModel();

        onFx(() -> {
            injector.getInstance(TargetBeforeStart.class).thenStart(() -> {});
            injector.getInstance(TargetBeforeStart.class).thenStart(() -> {});
        });
        ProjectFixtures.awaitBackgroundIdle(injector);

        assertThat(target.asked()).hasSize(1);
    }

    // The held save keeps one pool thread busy; every other hop the answer makes has finished once the rest is idle,
    // unless the engine was already asked (a started run keeps its own thread).
    private void awaitEverythingButTheHeldSave() throws TimeoutException {
        final ThreadPoolExecutor pool =
                (ThreadPoolExecutor) injector.getInstance(Key.get(ExecutorService.class, BackgroundExecutor.class));
        for (int round = 0; round < 3; round++) {
            WaitForAsyncUtils.waitForFxEvents();
            WaitForAsyncUtils.waitFor(
                    10,
                    TimeUnit.SECONDS,
                    () -> !engine.requests().isEmpty()
                            || (pool.getActiveCount() == 1 && pool.getQueue().isEmpty()));
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    // IF a cancelled question started the run or raised the cannot-start banner, THEN Cancel would not mean "not now".
    @Test
    void translateAutomatically_noTargetLanguageCancelled_startsNothingAndRaisesNoBanner() throws Exception {
        bookWithoutTarget();
        chooseModel();

        pressAndAwaitTheQuestion();
        onFx(target::cancel);

        assertThat(brief().targetLanguage()).isNull();
        assertThat(currentView()).isEqualTo(ViewNames.IMPORT);
        assertThat(isShown("translating-banner")).isFalse();
        assertThat(engine.requests()).isEmpty();
    }

    // IF the action asked for a language with no model chosen, THEN the answer would lead to a start that cannot
    // happen; it stays off and names the model.
    @Test
    void translateAutomatically_noModelAndNoTarget_isDisabledAndAsksNothing() throws TimeoutException {
        bookWithoutTarget();

        onFx(() -> button(AUTO).fire());

        assertThat(button(AUTO).isDisabled()).isTrue();
        assertThat(TooltipProbe.tipText(button(AUTO)))
                .isEqualTo("Choose an AI model in Settings › Providers, then start the translation.");
        assertThat(target.asked()).isEmpty();
        assertThat(engine.requests()).isEmpty();
    }
}
