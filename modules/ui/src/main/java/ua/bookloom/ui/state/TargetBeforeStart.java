package ua.bookloom.ui.state;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ProjectService;
import ua.bookloom.api.pipeline.ProjectSummary;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.ui.BackgroundExecutor;
import ua.bookloom.ui.dialog.TargetLanguagePrompt;

/**
 * Asks for the target language before an automatic translation starts on a brief that has none (design D23): the
 * answer is stored in the brief, which unlocks Names &amp; style and Translating, and then the start goes on. The
 * languages the book's other projects already translate into are listed off the FX thread first, so the question
 * keeps Start off for a pair the store would refuse. The start waits until the brief holding the answer is stored,
 * because the run reads the stored brief; a refused or failed save starts nothing. A press while a question or its save
 * is pending is ignored. FX thread only.
 */
@Slf4j
@Singleton
public final class TargetBeforeStart {

    private final CurrentProject current;
    private final ProjectService projects;
    private final BookBriefViewModel brief;
    private final TargetLanguagePrompt prompt;
    private final OffThread calls;
    private boolean pending;

    /**
     * Builds the step.
     *
     * @param current the open project, whose brief is read and whose stored copy is matched in the listing
     * @param projects lists the stored projects, to find the book's other targets
     * @param brief where the chosen language is stored
     * @param prompt the question
     * @param executor the daemon executor the listing runs on, never the FX thread
     */
    @Inject
    public TargetBeforeStart(
            final CurrentProject current,
            final ProjectService projects,
            final BookBriefViewModel brief,
            final TargetLanguagePrompt prompt,
            @BackgroundExecutor final ExecutorService executor) {
        this.current = Objects.requireNonNull(current, "current");
        this.projects = Objects.requireNonNull(projects, "projects");
        this.brief = Objects.requireNonNull(brief, "brief");
        this.prompt = Objects.requireNonNull(prompt, "prompt");
        this.calls = new OffThread(Objects.requireNonNull(executor, "executor"));
    }

    /**
     * Runs {@code start} at once when the brief has a target language; otherwise asks for one, stores the answer and
     * then runs it. A cancelled question starts nothing.
     *
     * @param start what the press does once a target language is stored
     */
    public void thenStart(final Runnable start) {
        Objects.requireNonNull(start, "start");
        final @Nullable BookBrief now = current.brief().get();
        final @Nullable OpenedBook book = current.book().get();
        if (now == null || book == null || now.targetLanguage() != null) {
            log.debug("the brief has a target language (or no book is open): starting without a question");
            start.run();
            return;
        }
        if (pending) {
            log.debug("automatic translation pressed again while the target language is being asked: ignored");
            return;
        }
        pending = true;
        log.info("automatic translation pressed with no target language: asking for one");
        calls.call(
                "list the projects to find the targets the book already has",
                projects::list,
                listed -> ask(book, now.sourceLanguage(), listed, start));
    }

    private void ask(
            final OpenedBook book,
            final @Nullable String source,
            final Result<List<ProjectSummary>> listed,
            final Runnable start) {
        final @Nullable OpenedBook open = current.book().get();
        if (open == null || !open.projectId().equals(book.projectId())) {
            log.debug("project {} was closed while its projects were listed: nothing is asked", book.projectId());
            pending = false;
            return;
        }
        final List<String> used = usedTargets(book.projectId(), listed);
        prompt.ask(
                source,
                used,
                tag -> {
                    log.info("target language {} chosen at the start: stored in the brief, then starting", tag);
                    brief.setTargetLanguage(tag, stored -> startWhenStored(book.projectId(), tag, stored, start));
                },
                () -> {
                    pending = false;
                    log.debug("the target language question was cancelled: nothing is started");
                });
    }

    // The refusal or failure itself is reported where the save is answered (the same-pair question, its WARN line).
    private void startWhenStored(
            final String projectId, final String tag, final @Nullable BookBrief stored, final Runnable start) {
        pending = false;
        final @Nullable OpenedBook open = current.book().get();
        if (stored == null || !tag.equals(stored.targetLanguage())) {
            log.info(
                    "target language {} was not stored in the brief of project {}: nothing is started", tag, projectId);
        } else if (open == null || !open.projectId().equals(projectId)) {
            log.debug("project {} was closed while its brief was saved: nothing is started", projectId);
        } else {
            log.debug("target language {} is stored in the brief of project {}: starting", tag, projectId);
            start.run();
        }
    }

    // The targets of the book's other projects; with no listing the question still opens, with nothing marked.
    private static List<String> usedTargets(final String projectId, final Result<List<ProjectSummary>> listed) {
        final @Nullable List<ProjectSummary> summaries = listed.data();
        if (summaries == null) {
            log.warn("the projects could not be listed; the target language is asked with no language marked as used");
            return List.of();
        }
        final @Nullable String hash = summaries.stream()
                .filter(summary -> summary.project().id().equals(projectId))
                .map(summary -> summary.project().contentHash())
                .findFirst()
                .orElse(null);
        final List<String> used = summaries.stream()
                .map(ProjectSummary::project)
                .filter(project ->
                        !project.id().equals(projectId) && project.contentHash().equals(hash))
                .map(project -> project.brief().targetLanguage())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        log.debug("project {} of book {}: other projects translate into {}", projectId, hash, used);
        return used;
    }
}
