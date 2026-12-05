package ua.bookloom.ui.state;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Project;
import ua.bookloom.ui.BackgroundExecutor;

/**
 * Brings the brief the run stored into the window when the run leaves its Prepare stage and when it stops working
 * (paused or ended). The run writes the brief (its suggestion, the dial it chose) while the window keeps a copy of its
 * own; a brief edit saves the whole brief, so without this the first edit afterwards would write the old copy over what
 * the run wrote. The Book Brief is read-only while the run works, so the stored brief is the newer one.
 *
 * <p>It follows the state mirror, not the run-state source: it is built with the injector, before the source, so its
 * listener runs first and {@link #adopting()} is already true when the source tells the Book Brief that the run
 * stopped working. The lock therefore never opens between the run's stop and the delivered reading.
 *
 * <p>A singleton created with the injector, because a run can end while no brief screen exists. FX thread only, apart
 * from the reading itself.
 */
@Slf4j
@Singleton
public final class StoredBriefFollower {

    private final StateMirror mirror;
    private final CurrentProject current;
    private final ProjectRepository store;
    private final ExecutorService executor;
    private final ReadOnlyBooleanWrapper adopting = new ReadOnlyBooleanWrapper(false);
    private int pending;
    private boolean wasWorking;
    private boolean wasPreparing;

    /**
     * Starts following the run.
     *
     * @param mirror the run's state and stage, whose change triggers the reading
     * @param current the open book and its brief, which takes the stored brief
     * @param store the stored projects, read off the FX thread; never the project service, whose open would close the
     *     open book
     * @param executor the daemon executor the stored project is read on, never the FX thread
     */
    @Inject
    public StoredBriefFollower(
            final StateMirror mirror,
            final CurrentProject current,
            final ProjectRepository store,
            @BackgroundExecutor final ExecutorService executor) {
        this.mirror = Objects.requireNonNull(mirror, "mirror");
        this.current = Objects.requireNonNull(current, "current");
        this.store = Objects.requireNonNull(store, "store");
        this.executor = Objects.requireNonNull(executor, "executor");
        mirror.runState().addListener(observed -> onRun());
        mirror.live().stage().addListener(observed -> onRun());
    }

    /**
     * Whether a reading of the stored brief has started and is not delivered yet, so the Book Brief stays read-only.
     *
     * @return a read-only property; FX thread only
     */
    public ReadOnlyBooleanProperty adopting() {
        return adopting.getReadOnlyProperty();
    }

    // Not logged on every call: the stage and the state change often; only a decision to read is logged.
    private void onRun() {
        final RunState state = mirror.runState().get();
        final @Nullable RunStage stage = mirror.live().stage().get();
        final boolean working = !state.isSettled() && state != RunState.IDLE;
        final boolean preparing = working && stage != null && stage.stage() == JobStage.PREP;
        final boolean leftPrepare = wasPreparing && working && stage != null && !preparing;
        final boolean stopped = wasWorking && !working;
        wasWorking = working;
        wasPreparing = preparing;
        if (leftPrepare || stopped) {
            log.debug(
                    "the run {} (state {}): reading the stored brief",
                    stopped ? "stopped working" : "left Prepare",
                    state);
            startReading();
        }
    }

    private void startReading() {
        final OpenedBook book = current.book().get();
        final @Nullable String runProject = mirror.runProjectId().get();
        final @Nullable String projectId = runProject != null ? runProject : book == null ? null : book.projectId();
        if (projectId == null) {
            log.debug("no project to read the stored brief of: no run project and no book open");
            return;
        }
        pending++;
        adopting.set(true);
        try {
            executor.execute(() -> read(projectId));
        } catch (RejectedExecutionException rejected) {
            log.warn("the stored brief of project {} could not be read", projectId, rejected);
            delivered();
        }
    }

    private void read(final String projectId) {
        @Nullable Result<Optional<Project>> found = null;
        try {
            found = store.find(projectId);
        } catch (RuntimeException thrown) {
            log.error("reading the stored brief of project {} threw instead of returning a result", projectId, thrown);
        }
        final @Nullable Result<Optional<Project>> answer = found;
        Platform.runLater(() -> deliver(projectId, answer));
    }

    private void deliver(final String projectId, final @Nullable Result<Optional<Project>> answer) {
        try {
            if (answer != null) {
                adopt(projectId, answer);
            }
        } finally {
            delivered();
        }
    }

    private void delivered() {
        pending--;
        adopting.set(pending > 0);
        log.debug("a reading of the stored brief is delivered; {} still out", pending);
    }

    private void adopt(final String projectId, final Result<Optional<Project>> answer) {
        final @Nullable AppError error = answer.error();
        if (error != null) {
            log.warn(
                    "the stored brief of project {} could not be read: code {}",
                    projectId,
                    error.code(),
                    error.cause());
            return;
        }
        final @Nullable Project project =
                Objects.requireNonNull(answer.data(), "data").orElse(null);
        final OpenedBook book = current.book().get();
        final BookBrief shown = current.brief().get();
        if (project == null
                || book == null
                || shown == null
                || !book.projectId().equals(projectId)) {
            log.debug("the stored brief of project {} is not taken: not stored, or another book is open", projectId);
            return;
        }
        final List<String> changed = changedFields(shown, project.brief());
        if (changed.isEmpty()) {
            log.debug("the stored brief of project {} changes nothing in the window", projectId);
            return;
        }
        log.info("the window takes the brief the run stored for project {}; changed fields: {}", projectId, changed);
        current.replaceBrief(project.brief());
    }

    // The names of the components that differ, never their values: a brief holds the person's free text.
    static List<String> changedFields(final BookBrief was, final BookBrief now) {
        return Arrays.stream(BookBrief.class.getRecordComponents())
                .filter(component -> !Objects.equals(valueOf(component, was), valueOf(component, now)))
                .map(RecordComponent::getName)
                .toList();
    }

    private static @Nullable Object valueOf(final RecordComponent component, final BookBrief brief) {
        try {
            return component.getAccessor().invoke(brief);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the brief's accessor " + component.getName() + " could not be read", e);
        }
    }
}
