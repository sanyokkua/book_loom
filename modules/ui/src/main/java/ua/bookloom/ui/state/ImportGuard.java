package ua.bookloom.ui.state;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.function.Predicate;
import javafx.application.Platform;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ProjectService;
import ua.bookloom.api.pipeline.ProjectSummary;
import ua.bookloom.ui.BackgroundExecutor;
import ua.bookloom.ui.notify.ToastOccasion;
import ua.bookloom.ui.notify.Toasts;
import ua.bookloom.util.hash.HashUtil;

/**
 * What a chosen file passes through before {@link ImportViewModel#open} sees it.
 *
 * <p>A new book always becomes a new project, so the person is never asked about the project that is open: it stays in
 * Projects, saved, whatever its run is doing. A run that is still going is stopped and waited for first, since one
 * translation exists per application run (the screen says so meanwhile); a paused, stopped or finished run is left as
 * it is and can be continued from Projects. The file's content is then looked up among the stored projects: a book that
 * is already stored is named, never imported again, because importing resets a stored project's segments. Neither the
 * wait nor the lookup blocks the FX thread: the first follows the mirror's run state, the second runs on the background
 * executor. FX thread only.
 */
@Slf4j
@Singleton
public final class ImportGuard {

    private final StateMirror mirror;
    private final TranslationRunner runner;
    private final ImportViewModel imports;
    private final CurrentProject current;
    private final ProjectService projects;
    private final ExecutorService executor;
    private final Toasts toasts;
    // Set from the moment a chosen file waits for a run to stop until its lookup has answered; FX thread only.
    private boolean busy;

    /**
     * Wires the guard to the run it protects and the import it gates.
     *
     * @param run where the run's state is read and cleared, and what stops a run that is still going
     * @param imports where the file is finally opened
     * @param current the open book, whose presence decides whether a run belongs to a project left behind
     * @param projects what is asked for the stored projects, to find a book already stored
     * @param executor the daemon executor the lookup runs on, never the FX thread
     * @param toasts where a file that could not be checked is announced
     */
    @Inject
    public ImportGuard(
            final RunAccess run,
            final ImportViewModel imports,
            final CurrentProject current,
            final ProjectService projects,
            @BackgroundExecutor final ExecutorService executor,
            final Toasts toasts) {
        this.mirror = Objects.requireNonNull(run, "run").mirror();
        this.runner = run.runner();
        this.imports = Objects.requireNonNull(imports, "imports");
        this.current = Objects.requireNonNull(current, "current");
        this.projects = Objects.requireNonNull(projects, "projects");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.toasts = Objects.requireNonNull(toasts, "toasts");
    }

    /**
     * Opens the book as a new project once the open project's run lets it, after checking whether it is already
     * stored. Ignored while an earlier file still waits or is being checked. FX thread only.
     *
     * @param source the file the person chose
     */
    public void requestImport(final Path source) {
        Objects.requireNonNull(source, "source");
        if (busy) {
            log.warn("import of {} dropped: another file is still waiting or being checked", fileNameOf(source));
            return;
        }
        final RunState state = mirror.runState().get();
        final OpenedBook book = current.book().get();
        log.debug("import of {} requested: project open {}, run {}", fileNameOf(source), book != null, state);
        if (book == null) {
            log.debug("no project is open: {} is checked against the stored projects", fileNameOf(source));
            final boolean isOver = state == RunState.COMPLETED || state == RunState.FAILED;
            openChecked(source, isOver ? mirror::publishRunCleared : () -> {});
            return;
        }
        log.info("project {} is open: {} opens as a new project beside it", book.projectId(), fileNameOf(source));
        final Runnable proceed = () -> openChecked(source, this::clearEndedRun);
        switch (state) {
            case RUNNING -> whenReady(source, RunState::isIdleOrEnded, true, proceed);
            case PAUSING, STOPPING -> whenReady(source, now -> now == RunState.IDLE || now.isSettled(), false, proceed);
            case IDLE, PAUSED, STOPPED, COMPLETED, FAILED -> proceed.run();
        }
    }

    // A run that has ended belongs to the project left behind, so the new one does not show it; a paused run stays.
    private void clearEndedRun() {
        final RunState state = mirror.runState().get();
        final boolean ended = state.hasEnded();
        log.debug("the run of the project left behind is {}: cleared {}", state, ended);
        if (ended) {
            mirror.publishRunCleared();
        }
    }

    // Carries on from the first state that satisfies done; the run is told to stop first when cancel is set. A run that
    // is stopping, as opposed to pausing, is shown as such while the book waits.
    private void whenReady(
            final Path source, final Predicate<RunState> done, final boolean cancel, final Runnable then) {
        final RunState state = mirror.runState().get();
        final boolean waits = !done.test(state);
        log.debug("{} waits for the run {} ({}), cancelling {}", fileNameOf(source), waits, state, cancel);
        if (waits) {
            busy = true;
            if (cancel || state == RunState.STOPPING) {
                imports.showStopping(source);
            }
        }
        RunWaits.when(mirror, done, () -> {
            busy = false;
            then.run();
        });
        if (waits && cancel) {
            runner.cancel();
        }
    }

    // The file is read and looked up off the FX thread; the run is cleared only when the import goes ahead. Any stored
    // copy counts as a duplicate: creating over it would reset its segments.
    private void openChecked(final Path source, final Runnable clearRun) {
        busy = true;
        try {
            executor.execute(() -> lookUp(source, clearRun));
        } catch (RuntimeException rejected) {
            log.warn("{} could not be looked up: opening without checking", fileNameOf(source), rejected);
            busy = false;
            clearRun.run();
            imports.open(source);
        }
    }

    // Whatever the check meets, even an Error, the answer goes back to the FX thread, which clears the busy flag: a
    // check that never answered would drop every later import.
    private void lookUp(final Path source, final Runnable clearRun) {
        log.debug(
                "looking up {} on {}",
                fileNameOf(source),
                Thread.currentThread().getName());
        @Nullable List<ProjectSummary> found = null;
        try {
            found = matchesOf(source);
        } catch (Exception failed) {
            log.warn("{} could not be checked against the stored projects: opening it anyway", fileNameOf(source));
            log.debug("the check failed", failed);
        } finally {
            final @Nullable List<ProjectSummary> answered = found;
            Platform.runLater(() -> checked(source, answered, clearRun));
        }
    }

    // The stored copies of the file; null when the file could not be checked, which
    // never stops a book from opening.
    private @Nullable List<ProjectSummary> matchesOf(final Path source) {
        try {
            final String hash = HashUtil.sha256HexOfFile(source);
            final Result<List<ProjectSummary>> listed = projects.list();
            final List<ProjectSummary> all = listed.data();
            if (all == null) {
                log.warn("the stored projects could not be listed for {}: {}", fileNameOf(source), listed.error());
                return null;
            }
            return EarlierProjects.matching(all, hash);
        } catch (RuntimeException failed) {
            log.warn("{} could not be checked against the stored projects: opening it anyway", fileNameOf(source));
            log.debug("the check failed", failed);
            return null;
        }
    }

    private void checked(final Path source, final @Nullable List<ProjectSummary> matches, final Runnable clearRun) {
        busy = false;
        if (matches == null) {
            log.debug("{} was not checked: the person is told and it is opened", fileNameOf(source));
            toasts.raise(ToastOccasion.IMPORT_UNCHECKED, fileNameOf(source));
        }
        final List<ProjectSummary> found = matches == null ? List.of() : matches;
        if (found.isEmpty()) {
            log.debug("{} matches no stored project: opening it", fileNameOf(source));
            clearRun.run();
            imports.open(source);
            return;
        }
        log.info("{} is already stored as {} project(s)", fileNameOf(source), found.size());
        imports.showAlready(source, found);
    }

    private static String fileNameOf(final Path source) {
        final Path name = source.getFileName();
        return name == null ? source.toString() : name.toString();
    }
}
