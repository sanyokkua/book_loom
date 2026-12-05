package ua.bookloom.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.project.ExportRecord;
import ua.bookloom.api.project.Project;

/**
 * A hand-written {@link ProjectRepository} for the window's tests: it keeps each project's last {@link ExportRecord}
 * as the real store does, remembers every one it was asked to record, and holds only the projects a test stores in
 * it, since the window reads the others through the project service.
 */
public final class RecordingProjectRepository implements ProjectRepository {

    private final Map<String, ExportRecord> last = new ConcurrentHashMap<>();
    private final List<ExportRecord> recorded = new CopyOnWriteArrayList<>();
    private final Map<String, Project> projects = new ConcurrentHashMap<>();
    private volatile @Nullable AppError recordFailure;
    private volatile @Nullable AppError findFailure;

    /** Stores {@code project}, as a run that wrote it would, so that {@code find} answers it. */
    public void holds(final Project project) {
        projects.put(project.id(), Objects.requireNonNull(project, "project"));
    }

    /** Makes every later {@code find} fail with {@code error}. */
    public void failFindWith(final AppError error) {
        findFailure = Objects.requireNonNull(error, "error");
    }

    /** Makes every later {@code recordExport} fail with {@code error}; {@code null} makes it succeed again. */
    public void failRecordingWith(@Nullable final AppError error) {
        recordFailure = error;
    }

    /** Every record the window asked to store, in order, including ones stored before the test began. */
    public List<ExportRecord> recorded() {
        return List.copyOf(recorded);
    }

    @Override
    public Result<ExportRecord> recordExport(final String projectId, final ExportRecord record) {
        final AppError failure = recordFailure;
        if (failure != null) {
            return Result.err(failure);
        }
        recorded.add(Objects.requireNonNull(record, "record"));
        last.put(Objects.requireNonNull(projectId, "projectId"), record);
        return Result.ok(record);
    }

    @Override
    public Result<Optional<ExportRecord>> lastExport(final String projectId) {
        return Result.ok(Optional.ofNullable(last.get(projectId)));
    }

    @Override
    public Result<Project> save(final Project project) {
        return Result.ok(project);
    }

    @Override
    public Result<Optional<Project>> find(final String projectId) {
        final AppError failure = findFailure;
        if (failure != null) {
            return Result.err(failure);
        }
        return Result.ok(Optional.ofNullable(projects.get(projectId)));
    }

    @Override
    public Result<Boolean> delete(final String projectId) {
        return Result.ok(false);
    }

    @Override
    public Result<List<Project>> all() {
        return Result.ok(List.of());
    }

    @Override
    public Result<Optional<Project>> findByPair(
            final String contentHash, @Nullable final String sourceLanguage, @Nullable final String targetLanguage) {
        return Result.ok(Optional.empty());
    }

    @Override
    public Result<Optional<Project>> findByNameKey(final String contentHash, final String nameKey) {
        return Result.ok(Optional.empty());
    }

    @Override
    public Result<List<Project>> relocateBook(final String contentHash, final Path newPath) {
        return Result.ok(List.of());
    }
}
