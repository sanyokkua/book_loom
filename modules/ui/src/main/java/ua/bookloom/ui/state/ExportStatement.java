package ua.bookloom.ui.state;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntConsumer;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.ExportService;
import ua.bookloom.api.pipeline.ReviewCounts;
import ua.bookloom.api.pipeline.ReviewDesk;
import ua.bookloom.api.project.ExportRecord;
import ua.bookloom.ui.i18n.Messages;

/**
 * The lines stating what a book written now would contain, and the figures the tiles and banners read: the review
 * desk's counts and the project's last written export, read off the FX thread.
 *
 * <p>Each read bumps a counter and an answer is published only if the counter is unchanged, so a slow answer for an
 * earlier question never overwrites a newer one; a question overtaken before its read starts, with nothing waiting on
 * its answer, is not read at all, since each read walks the whole book. The list and the figures are touched on the FX
 * thread only.
 */
@Slf4j
final class ExportStatement {

    private final ReviewDesk desk;
    private final ProjectRepository projects;
    private final ExportService exports;
    private final Messages messages;
    private final ExecutorService executor;
    private final ObservableList<String> lines = FXCollections.observableArrayList();
    private final ObjectProperty<@Nullable ExportFigures> figures = new SimpleObjectProperty<>();
    // Bumped on the FX thread, read by the background read to skip an overtaken question.
    private final AtomicLong epoch = new AtomicLong();

    ExportStatement(
            final ReviewDesk desk,
            final ProjectRepository projects,
            final ExportService exports,
            final Messages messages,
            final ExecutorService executor) {
        this.desk = Objects.requireNonNull(desk, "desk");
        this.projects = Objects.requireNonNull(projects, "projects");
        this.exports = Objects.requireNonNull(exports, "exports");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    ObservableList<String> lines() {
        return lines;
    }

    /** The counts and the last written export, or null while they are not known. */
    ObjectProperty<@Nullable ExportFigures> figures() {
        return figures;
    }

    /** Asks the desk and the store about {@code projectId}; a null project clears the statement at once. */
    void refresh(final @Nullable String projectId) {
        ask(projectId, untranslated -> {}, true);
    }

    /**
     * As {@link #refresh(String)}, then tells {@code afterRead} the segments export would write in the source
     * language. It runs exactly once, on the FX thread, after the figures are published; with 0 when nothing could be
     * read (no project, a refused read, an unavailable count). An answer a later question has overtaken is not
     * published but still told, since it is what export decided when it was read.
     */
    void refresh(final @Nullable String projectId, final IntConsumer afterRead) {
        ask(projectId, afterRead, false);
    }

    // A plain refresh waits on nothing, so once overtaken before its read starts it can be skipped.
    private void ask(final @Nullable String projectId, final IntConsumer afterRead, final boolean skippable) {
        final long asked = epoch.incrementAndGet();
        if (projectId == null) {
            log.debug("statement cleared: no book is open");
            lines.clear();
            figures.set(null);
            afterRead.accept(0);
            return;
        }
        log.debug("export counts asked for project {} as question {}", projectId, asked);
        try {
            executor.execute(() -> read(projectId, asked, afterRead, skippable));
        } catch (RejectedExecutionException rejected) {
            log.warn("the export counts could not be asked; the statement keeps its last lines", rejected);
            afterRead.accept(0);
        }
    }

    /** Shows an export just written as the last one at once, before the store is read again. FX thread only. */
    void written(final ExportRecord record) {
        final ExportFigures now = figures.get();
        if (now != null) {
            log.debug("the tiles read the export just written: {} written", record.written());
            figures.set(new ExportFigures(now.counts(), record, now.open()));
        }
    }

    private void read(final String projectId, final long asked, final IntConsumer afterRead, final boolean skippable) {
        if (skippable && asked != epoch.get()) {
            log.debug("export counts question {} skipped: question {} was asked after it", asked, epoch.get());
            return;
        }
        final ReviewCounts counts = desk.counts(projectId).data();
        final ExportRecord last = lastExport(projectId);
        if (counts == null) {
            log.debug("export counts unavailable for project {}", projectId);
            Platform.runLater(() -> afterRead.accept(0));
            return;
        }
        log.debug(
                "export figures for project {}: total {}, last export stored {}",
                projectId,
                counts.total(),
                last != null);
        final List<String> worded = PartialExportStatement.lines(counts, messages);
        final ExportFigures read = new ExportFigures(counts, last, openWork(projectId));
        Platform.runLater(() -> {
            publish(asked, worded, read);
            afterRead.accept(read.open().untranslated());
        });
    }

    // A read that failed names no open work; the service logged its cause.
    private ExportOpenWork openWork(final String projectId) {
        final Result<ExportOpenWork> read = exports.openWork(projectId);
        final @Nullable AppError error = read.error();
        if (error != null) {
            log.warn(
                    "the open work of project {} could not be read code={}; no banner names it",
                    projectId,
                    error.code());
            return ExportOpenWork.NONE;
        }
        return Objects.requireNonNull(read.data());
    }

    private @Nullable ExportRecord lastExport(final String projectId) {
        final Result<Optional<ExportRecord>> stored = projects.lastExport(projectId);
        return stored.isErr() ? null : Objects.requireNonNull(stored.data()).orElse(null);
    }

    private void publish(final long asked, final List<String> worded, final ExportFigures read) {
        if (asked != epoch.get()) {
            log.debug("statement {} discarded: the current one is {}", asked, epoch.get());
            return;
        }
        lines.setAll(worded);
        figures.set(read);
    }
}
