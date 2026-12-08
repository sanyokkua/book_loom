package ua.bookloom.app;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Key;
import com.google.inject.util.Modules;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import javafx.stage.Stage;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ProviderConfigs;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.app.bootstrap.ReviewModeResolver;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.ui.AppShellView;
import ua.bookloom.ui.BackgroundExecutor;
import ua.bookloom.ui.Navigator;
import ua.bookloom.ui.UiModule;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.state.BookBriefViewModel;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.ExportViewModel;
import ua.bookloom.ui.state.ImportViewModel;
import ua.bookloom.ui.state.OpenedBook;
import ua.bookloom.ui.state.RunNotice;
import ua.bookloom.ui.state.RunState;
import ua.bookloom.ui.state.SettingsViewModel;
import ua.bookloom.ui.state.StateMirror;
import ua.bookloom.ui.state.TranslatingViewModel;
import ua.bookloom.util.paths.AppEnvironment;
import ua.bookloom.util.paths.AppPaths;

/**
 * The shared support of the workspace end-to-end tests: the real injector with the one substituted provider registry,
 * the window over it, and the steps that take a generated book from import to the end of its run.
 *
 * <p>The review mode is bound the way the launcher binds it: through {@link ReviewModeResolver}, into the
 * {@link StartupContext} the core modules read.
 */
@SuppressWarnings("NullAway.Init") // set by startWorkspace, which every test calls first
abstract class WorkspaceTestBase {

    protected static final long WAIT_SECONDS = 30;
    protected static final Set<RunState> TERMINAL_STATES =
            EnumSet.of(RunState.COMPLETED, RunState.FAILED, RunState.STOPPED);
    private static final double WINDOW_WIDTH = 1280;
    private static final double WINDOW_HEIGHT = 800;
    private static final String PAUSE_LOGGER = "ua.bookloom.pipeline.JobPauseLogger";

    @TempDir
    protected Path dataDir;

    @TempDir
    protected Path booksDir;

    protected Injector injector;
    protected AppShellView shell;
    private @Nullable AppLifecycle lifecycle;
    private final ListAppender<ILoggingEvent> pauseLog = new ListAppender<>();

    /** Boots the injector for {@code mode} and shows the window on the Import screen. */
    protected void startWorkspace(final ReviewMode mode) throws Exception {
        startWorkspace(mode, new AbstractModule() {});
    }

    /** As {@link #startWorkspace(ReviewMode)}, with {@code extra} replacing bindings of the graph as well. */
    protected void startWorkspace(final ReviewMode mode, final com.google.inject.Module extra) throws Exception {
        final Path logDir = Files.createDirectories(dataDir.resolve("logs"));
        final String flag = mode.name().toLowerCase(Locale.ROOT);
        final StartupContext startup = new StartupContext(
                AppPaths.of(dataDir, logDir),
                AppEnvironment.DEV,
                ReviewModeResolver.resolve(name -> "BOOKLOOM_REVIEW_MODE".equals(name) ? flag : null, name -> null));
        // The toolkit first: building the graph already hands work to the FX thread.
        FxToolkit.registerPrimaryStage();
        // Built here, not through BookLoomApplication.init(): that hard-codes its modules, and this test needs to
        // replace one. It therefore skips AppLifecycle's two phases, which open nothing over the in-memory adapters.
        showWindow(Guice.createInjector(
                Modules.override(new CoreModules(startup, new InMemoryPersistenceModule()), new UiModule())
                        .with(new PseudoOnlyModule(), extra)));
    }

    /**
     * Boots the window the way the desktop app does: the SQLite database in {@link #dataDir}, the real provider
     * registry, both lifecycle phases. A second call is a restart over the same file.
     */
    protected void startStoredWindow() throws Exception {
        startStoredWindow(false);
    }

    /**
     * As {@link #startStoredWindow()}; with {@code pseudo} the store also holds the pseudo provider a run can use, and
     * the window has read it.
     */
    protected void startStoredWindow(final boolean pseudo) throws Exception {
        startStoredWindow(pseudo, new AbstractModule() {});
    }

    /** As {@link #startStoredWindow(boolean)}, with {@code extra} replacing bindings of the graph as well. */
    protected void startStoredWindow(final boolean pseudo, final com.google.inject.Module extra) throws Exception {
        closeStoredWindow();
        final Path logDir = Files.createDirectories(dataDir.resolve("logs"));
        // Assisted, so a run pauses on the pseudo model's first flagged segment as in startWorkspace.
        final StartupContext startup = new StartupContext(
                AppPaths.of(dataDir, logDir),
                AppEnvironment.DEV,
                ReviewModeResolver.resolve(
                        name -> "BOOKLOOM_REVIEW_MODE".equals(name) ? "assisted" : null, name -> null));
        FxToolkit.registerPrimaryStage();
        final Injector built = Guice.createInjector(Modules.override(
                        new CoreModules(startup, BookLoomApplication.windowPersistence(startup)), new UiModule())
                .with(extra));
        lifecycle = new AppLifecycle();
        lifecycle.phaseOne(built);
        lifecycle.phaseTwo(built);
        if (pseudo) {
            assertThat(built.getInstance(ProviderConfigs.class)
                            .save(PseudoOnlyModule.PSEUDO)
                            .isOk())
                    .isTrue();
        }
        BookLoomApplication.seedPreferences(built);
        showWindow(built);
        if (pseudo) {
            // As the first-launch look does: the rows are read again and the provider is made current.
            final SettingsViewModel settings = injector.getInstance(SettingsViewModel.class);
            onFx(settings::reloadProviders);
            waitUntil(() -> !settings.providers().isEmpty());
            onFx(() -> settings.adopt(new ModelSelection(PseudoOnlyModule.PSEUDO.id(), "uppercase")));
        }
    }

    // Stops the stored window's work and closes its database, as BookLoomApplication.stop() does.
    private void closeStoredWindow() throws Exception {
        if (lifecycle != null) {
            FxToolkit.cleanupStages();
            shutDown(injector);
            lifecycle.close();
            lifecycle = null;
        }
    }

    private void showWindow(final Injector built) {
        final Stage stage = FxToolkit.toolkitContext().getRegisteredStage();
        injector = built;
        shell = injector.getInstance(AppShellView.class);
        watchPauses();
        onFx(() -> {
            final Scene scene = shell.createScene(WINDOW_WIDTH, WINDOW_HEIGHT);
            stage.setScene(scene);
            // The registered stage outlives a test; a width one test set (a narrow window) must not reach the next.
            stage.sizeToScene();
            stage.show();
            injector.getInstance(Navigator.class).openImportEmpty();
        });
    }

    @AfterEach
    void cleanup() throws Exception {
        ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(PAUSE_LOGGER)).detachAppender(pauseLog);
        pauseLog.stop();
        FxToolkit.cleanupStages();
        shutDown(injector);
        closeStoredWindow();
    }

    /**
     * Stops the background executor and absorbs what stopping it does on the FX thread. Cancelling a paused run changes
     * its state, and the view model's refresh of the pending count is then rejected by the very executor being shut
     * down; TestFX would otherwise hand that exception to whichever test next touches the FX thread.
     */
    static void shutDown(final @Nullable Injector built) {
        Optional.ofNullable(built)
                .map(injector -> injector.getInstance(Key.get(ExecutorService.class, BackgroundExecutor.class)))
                .ifPresent(ExecutorService::shutdownNow);
        WaitForAsyncUtils.waitForFxEvents();
        try {
            WaitForAsyncUtils.checkException();
        } catch (Throwable _) {
            // The rejected refresh described above, from a run this test had already finished with.
        }
    }

    /** The messages the engine logged for each review pause of this run, in order. */
    protected List<String> pauseMessages() {
        return pauseLog.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private void watchPauses() {
        final ch.qos.logback.classic.Logger logger =
                (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(PAUSE_LOGGER);
        logger.setLevel(Level.INFO);
        pauseLog.start();
        logger.addAppender(pauseLog);
    }

    /** {@return the project of a short TXT whose run Assisted paused, in a stored window built with {@code extra}} */
    protected String pausedRun(final com.google.inject.Module extra) throws Exception {
        // Long enough for the pseudo model's capitals to be flagged, so Assisted pauses on the first segment.
        final Path book = Files.writeString(
                booksDir.resolve("Curtain.txt"),
                "It was a dark night.\n\nThe rain fell on the old house.\n\nNobody came to the door.\n",
                StandardCharsets.UTF_8);
        startStoredWindow(true, extra);
        openBook(book, 3);
        chooseBrief("uk", booksDir.resolve("Curtain.uk.txt"));
        chooseModel();
        onFx(() -> shell.activate(ViewNames.TRANSLATING));
        startRun();
        waitUntil(() -> injector.getInstance(StateMirror.class).runState().get() == RunState.PAUSED);
        final OpenedBook open = Objects.requireNonNull(
                onFx(() -> injector.getInstance(CurrentProject.class).book().get()));
        return open.projectId();
    }

    protected OpenedBook openBook(final Path book, final int segments) throws Exception {
        onFx(() -> injector.getInstance(ImportViewModel.class).open(book));
        waitUntil(() -> injector.getInstance(CurrentProject.class).book().get() != null);
        final OpenedBook opened =
                onFx(() -> injector.getInstance(CurrentProject.class).book().get());
        assertThat(opened).isNotNull();
        assertThat(opened.projectId()).isNotBlank();
        assertThat(opened.source()).isEqualTo(book);
        assertThat(opened.profile()).isNotNull();
        assertThat(Objects.requireNonNull(opened.profile()).stats().segments()).isEqualTo(segments);
        return opened;
    }

    /** Chooses the source the TXT does not declare and a target, and checks the proposed destination follows the target. */
    protected void chooseBrief(final String language, final Path proposed) throws Exception {
        final BookBriefViewModel brief = injector.getInstance(BookBriefViewModel.class);
        final ExportViewModel exports = injector.getInstance(ExportViewModel.class);
        assertThat(onFx(() -> brief.sourceUndeclared().get())).isTrue();
        assertThat(onFx(() -> brief.canContinue().get())).isFalse();
        onFx(() -> brief.setSourceLanguage("en"));
        onFx(() -> brief.setTargetLanguage(language));
        assertThat(onFx(() -> brief.canContinue().get())).isTrue();
        // The run reads the stored brief, so the saves the two choices started must have reached the project.
        waitUntil(() -> !brief.saving().get());
        assertThat(onFx(() -> exports.destination().get())).isEqualTo(proposed.toString());
    }

    // The registry is read on the background executor; a model typed before its rows arrive belongs to no provider.
    protected void chooseModel() throws Exception {
        waitUntil(
                () -> !injector.getInstance(SettingsViewModel.class).providers().isEmpty());
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("uppercase"));
        assertThat(onFx(() -> injector.getInstance(SettingsViewModel.class).selection()))
                .contains(new ModelSelection("pseudo", "uppercase"));
    }

    /** Starts the run and waits for it to end, or for the reason it could not start, so a failure names its cause. */
    protected void runToTheEnd() throws Exception {
        startRun();
        awaitCompletion();
    }

    protected void startRun() {
        onFx(() -> injector.getInstance(TranslatingViewModel.class).start());
    }

    protected void awaitCompletion() throws Exception {
        waitUntil(() -> TERMINAL_STATES.contains(runState()) || refusal() != null);
        assertThat(runState())
                .as(
                        "the run's failure: %s; a refused start: %s",
                        onFx(() -> failureOf(injector.getInstance(StateMirror.class))), refusal())
                .isEqualTo(RunState.COMPLETED);
    }

    /**
     * Opens the Export screen and presses Export book, as a person does after the run, then waits for the file. The
     * export-complete dialog is the one announcement: it names the file and no transient message is raised.
     */
    protected void exportBook(final Path written) throws Exception {
        onFx(() -> shell.activate(ViewNames.EXPORT));
        // Save as reads as a short path ending in the file name; the full path is the destination itself.
        assertThat(exportText("#export-save-to")).endsWith(written.getFileName().toString());
        assertThat(onFx(() -> injector.getInstance(ExportViewModel.class)
                        .destination()
                        .get()))
                .isEqualTo(written.toString());
        waitUntil(() ->
                injector.getInstance(ExportViewModel.class).exportAvailable().get());
        // A card left open (the review desk a run opened) would hold the complete card back until it is closed.
        onFx(() -> injector.getInstance(ua.bookloom.ui.ModalHost.class).hide());
        onFx(((Button) exportNode("#export-run"))::fire);
        waitUntil(() -> injector.getInstance(ExportViewModel.class).outcome().get() != null);
        WaitForAsyncUtils.waitForFxEvents();
        assertThat(exportText("#export-complete-card .dialog-text"))
                .contains(written.getFileName().toString());
        assertThat(onFx(() -> exportNode("#export-reveal"))).isNotNull();
        // A count of toasts would race the run's own (raised late under load, or timing out), so the words are read.
        assertThat(onFx(this::toastTexts))
                .as("no transient message announces the export")
                .noneMatch(text -> text.contains(written.getFileName().toString()));
    }

    private List<String> toastTexts() {
        return FxToolkit.toolkitContext().getRegisteredStage().getScene().getRoot().lookupAll(".toast").stream()
                .flatMap(toast -> toast.lookupAll(".label").stream())
                .filter(Labeled.class::isInstance)
                .map(label -> ((Labeled) label).getText())
                .filter(Objects::nonNull)
                .toList();
    }

    protected void assertReopensWithSegments(final Path written, final int expectedSegments) {
        final DocumentPort documents = injector.getInstance(DocumentPort.class);
        final Result<Document> reopened = documents.open(written);
        assertThat(reopened.isOk())
                .as("the written book opens again: %s", reopened.error())
                .isTrue();
        assertThat(segmentCount(Objects.requireNonNull(reopened.data()))).isEqualTo(expectedSegments);
        assertThat(documents.close(reopened.data()).isOk()).isTrue();
    }

    protected static int segmentCount(final Document document) {
        return document.units().stream()
                .mapToInt(unit -> unit.segments().size())
                .sum();
    }

    protected static String failureOf(final StateMirror mirror) {
        return Optional.ofNullable(mirror.failure().get())
                .map(AppError::toString)
                .orElse("none");
    }

    protected @Nullable RunNotice refusal() {
        return onFx(
                () -> injector.getInstance(TranslatingViewModel.class).notice().get());
    }

    protected RunState runState() {
        return onFx(() -> injector.getInstance(StateMirror.class).runState().get());
    }

    protected String exportText(final String selector) {
        return onFx(() -> {
            final Node node = exportNode(selector);
            return node instanceof TextInputControl input ? input.getText() : ((Label) node).getText();
        });
    }

    protected Node exportNode(final String selector) {
        return FxToolkit.toolkitContext().getRegisteredStage().getScene().lookup(selector);
    }

    protected static <T> T onFx(final Callable<T> action) {
        try {
            return WaitForAsyncUtils.asyncFx(action).get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception failure) {
            throw new IllegalStateException("the action on the FX thread did not complete", failure);
        }
    }

    protected static void onFx(final Runnable action) {
        onFx(() -> {
            action.run();
            return null;
        });
    }

    protected static void waitUntil(final Supplier<Boolean> condition) throws Exception {
        WaitForAsyncUtils.waitFor(WAIT_SECONDS, TimeUnit.SECONDS, () -> onFx(condition::get));
    }
}
