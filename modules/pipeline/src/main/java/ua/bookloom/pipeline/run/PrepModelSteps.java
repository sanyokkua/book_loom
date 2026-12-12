package ua.bookloom.pipeline.run;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.pipeline.BriefMerge;
import ua.bookloom.api.pipeline.BriefSuggestion;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.NamesPassReport;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.BriefField;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.PrepareState;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.Register;

/**
 * The Prepare stage's two model steps (design D20): the brief suggestion on a brief nobody touched, then the names
 * pass, each skipped once the project says it finished. Each step's result and its mark are one write. A stop or a
 * pause ends the step with nothing written; an error the provider's retry rule calls retryable pauses the run as a
 * draft's does and the step is made again; any other error is one WARN line, the step is marked finished by a save of
 * its own, and the run goes on with what the code's scans left.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
public final class PrepModelSteps {

    // The one likely mark a brief nobody filled may hold: the narrator the Book Brief preselected from the narration.
    private static final Set<BriefField> ONLY_THE_NARRATOR = Set.of(BriefField.NARRATOR);

    /** What became of one step, as the start line names it. */
    private enum Outcome {
        /** The step asked the model and stored its result. */
        RUN("run"),
        /** The step was finished before, or the person filled what it would. */
        SKIPPED("skipped"),
        /** The step's call or write failed; the step is marked and the run goes on. */
        FAILED("failed");

        private final String word;

        Outcome(final String word) {
            this.word = word;
        }

        String word() {
            return word;
        }
    }

    /** A step's call as the router sees it: an answer, or an error the run goes on past. */
    private sealed interface Attempt<T> {

        /** The call answered. */
        record Answered<T>(T value) implements Attempt<T> {}

        /** The call failed with an error that neither stops nor pauses the run. */
        record Failed<T>(AppError error) implements Attempt<T> {}
    }

    private final PrepPorts ports;
    private final ProjectRepository projects;
    private final RoutedCalls routed;
    private final Consumer<JobEvent> emit;

    /**
     * Creates the steps of one run.
     *
     * @param ports the setup assistant and the names pass the steps call
     * @param projects where the project is read and its brief and marks are saved
     * @param boundaries the job's boundaries, which answer a stop, a pause and a retryable error
     * @param emit the run's event sink, which every step and model call is announced through
     */
    public PrepModelSteps(
            final PrepPorts ports,
            final ProjectRepository projects,
            final RunBoundaries boundaries,
            final Consumer<JobEvent> emit) {
        this.ports = Objects.requireNonNull(ports, "ports");
        this.projects = Objects.requireNonNull(projects, "projects");
        this.routed = new RoutedCalls(Objects.requireNonNull(boundaries, "boundaries"));
        this.emit = Objects.requireNonNull(emit, "emit");
    }

    /**
     * Runs the brief step, then the names step.
     *
     * @param request the run's request, naming the project and the context length the provider reported
     * @param model the job's model, which a stop or a pause interrupts
     * @param progress the progress a pause reports, read when the pause happens
     * @return empty to go on to the Translate stage, or how the run ended during a step
     */
    public Optional<RunEnd> run(final RunRequest request, final ChatModel model, final Supplier<JobProgress> progress) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(progress, "progress");
        log.debug("Prepare model steps project={} detectedContext={}", request.projectId(), request.detectedContext());
        final Step<Outcome> brief = brief(request, model, progress);
        if (brief instanceof Step.Stopped<Outcome>(final RunEnd end)) {
            return Optional.of(end);
        }
        final Step<Outcome> names = names(request, model, progress);
        if (names instanceof Step.Stopped<Outcome>(final RunEnd end)) {
            return Optional.of(end);
        }
        log.info("prepare brief={} names={}", wordOf(brief), wordOf(names));
        return Optional.empty();
    }

    private Step<Outcome> brief(final RunRequest request, final ChatModel model, final Supplier<JobProgress> progress) {
        final String projectId = request.projectId();
        final Result<Project> found = stored(projectId);
        if (found.isErr()) {
            return new Step.Stopped<>(RoutedCalls.failedBy(errorOf(found)));
        }
        final Project project = dataOf(found);
        if (project.prepare().briefDone()) {
            log.debug("Prepare brief step skipped project={}: finished before", projectId);
            return new Step.Done<>(Outcome.SKIPPED);
        }
        if (!isUntouched(project.brief())) {
            log.debug("Prepare brief step skipped project={}: the brief was filled before Start", projectId);
            mark(projectId, PrepareState::withBriefDone);
            return new Step.Done<>(Outcome.SKIPPED);
        }
        log.debug("Prepare brief step asks the model project={}", projectId);
        final Step<Attempt<BriefSuggestion>> asked = routed.untilAnswered(
                progress,
                null,
                () -> attempt(ports.setup().suggestBrief(projectId, model, request.detectedContext(), emit)));
        return asked.fold(
                answer -> switch (answer) {
                    case Attempt.Answered<BriefSuggestion>(final BriefSuggestion suggestion) ->
                        saveBrief(projectId, suggestion);
                    case Attempt.Failed<BriefSuggestion>(final AppError error) ->
                        failed("brief", projectId, error, PrepareState::withBriefDone);
                },
                Step.Stopped::new);
    }

    private Step<Outcome> names(final RunRequest request, final ChatModel model, final Supplier<JobProgress> progress) {
        final String projectId = request.projectId();
        final Result<Project> found = stored(projectId);
        if (found.isErr()) {
            return new Step.Stopped<>(RoutedCalls.failedBy(errorOf(found)));
        }
        if (dataOf(found).prepare().namesDone()) {
            log.debug("Prepare names step skipped project={}: finished before", projectId);
            return new Step.Done<>(Outcome.SKIPPED);
        }
        log.debug("Prepare names step runs the names pass project={}", projectId);
        final Step<Attempt<NamesPassReport>> asked = routed.untilAnswered(
                progress, null, () -> attempt(ports.names().run(projectId, model, request.detectedContext(), emit)));
        final Step<Outcome> outcome = asked.fold(
                answer -> switch (answer) {
                    case Attempt.Answered<NamesPassReport> _ -> new Step.Done<>(Outcome.RUN);
                    case Attempt.Failed<NamesPassReport>(final AppError error) ->
                        failed("names", projectId, error, PrepareState::withNamesDone);
                },
                Step.Stopped::new);
        if (outcome instanceof Step.Done<Outcome>) {
            recheckNarrator(projectId);
        }
        return outcome;
    }

    // Only a stop, a pause or an error the provider's retry rule calls retryable goes back to the router; any other
    // error is an answer the step goes on past.
    private static <T> Result<Attempt<T>> attempt(final Result<T> result) {
        if (result.isOk()) {
            return Result.ok(new Attempt.Answered<>(dataOf(result)));
        }
        final AppError error = errorOf(result);
        final boolean routedBack = error.code() == ErrorCode.cancelled
                || (error.code().isRetryable() && PauseDecider.route(error) == PauseDecider.Route.PAUSE_OR_FAIL);
        log.debug("Prepare step call answered code={} routedBack={}", error.code(), routedBack);
        return routedBack ? Result.err(error) : Result.ok(new Attempt.Failed<>(error));
    }

    // The merged brief and the mark are one save, of the project as it is stored now.
    private Step<Outcome> saveBrief(final String projectId, final BriefSuggestion suggestion) {
        final Result<Project> saved = stored(projectId)
                .flatMap(project -> projects.save(project.withBrief(BriefMerge.apply(project.brief(), suggestion))
                        .withPrepare(project.prepare().withBriefDone())));
        if (saved.isErr()) {
            return failed("brief", projectId, errorOf(saved), PrepareState::withBriefDone);
        }
        log.debug(
                "Prepare brief step stored the suggestion project={} likely={}",
                projectId,
                dataOf(saved).brief().likely());
        return new Step.Done<>(Outcome.RUN);
    }

    private Step<Outcome> failed(
            final String step, final String projectId, final AppError error, final UnaryOperator<PrepareState> done) {
        log.warn("Prepare step {} failed code={}; going on with code defaults", step, error.code());
        mark(projectId, done);
        return new Step.Done<>(Outcome.FAILED);
    }

    // A save of its own that sets the step's mark and nothing else, so a continue does not repeat the step.
    private void mark(final String projectId, final UnaryOperator<PrepareState> done) {
        final Result<Project> saved =
                stored(projectId).flatMap(project -> projects.save(project.withPrepare(done.apply(project.prepare()))));
        if (saved.isErr()) {
            log.warn(
                    "Prepare step mark not saved project={} code={}",
                    projectId,
                    errorOf(saved).code());
            return;
        }
        log.debug(
                "Prepare step marked project={} prepare={}",
                projectId,
                dataOf(saved).prepare());
    }

    // The names may confirm the narrator's gender from a pending quote; nothing here stops the run.
    private void recheckNarrator(final String projectId) {
        final Result<Narrator> rechecked = ports.setup().recheckNarrator(projectId);
        if (rechecked.isErr()) {
            log.warn(
                    "Narrator re-check after the names failed project={} code={}",
                    projectId,
                    errorOf(rechecked).code());
            return;
        }
        final Narrator narrator = dataOf(rechecked);
        final Result<Project> found = stored(projectId);
        if (found.isErr() || dataOf(found).brief().narrator().equals(narrator)) {
            log.debug("Narrator re-check after the names changed nothing project={}", projectId);
            return;
        }
        final Project project = dataOf(found);
        final Result<Project> saved =
                projects.save(project.withBrief(project.brief().withNarrator(narrator)));
        if (saved.isErr()) {
            log.warn(
                    "Narrator after the names not saved project={} code={}",
                    projectId,
                    errorOf(saved).code());
            return;
        }
        log.debug("Narrator re-check after the names stored person={} gender={}", narrator.person(), narrator.gender());
    }

    private Result<Project> stored(final String projectId) {
        return projects.find(projectId)
                .flatMap(found -> found.<Result<Project>>map(Result::ok)
                        .orElseGet(() -> Result.err(AppError.of(
                                ErrorCode.validation, "This project is not known", "Import the book again."))));
    }

    // Untouched: nothing the person or an earlier suggestion filled, so the suggestion overwrites nobody's choice. A
    // narrator still marked likely is only the one the Book Brief preselected from the narration; nobody chose it, and
    // the suggestion keeps its person (BriefSuggestion.alignedTo).
    private static boolean isUntouched(final BookBrief brief) {
        final boolean narratorGuessed = brief.likely().contains(BriefField.NARRATOR);
        final boolean untouched = brief.genre() == null
                && brief.voiceEra() == null
                && brief.audience() == null
                && brief.register() == Register.NEUTRAL
                && (!brief.narrator().isSpecified() || narratorGuessed)
                && ONLY_THE_NARRATOR.containsAll(brief.likely());
        log.debug(
                "Prepare brief untouched={} narrator={} narratorLikely={} likely={}",
                untouched,
                brief.narrator().person(),
                narratorGuessed,
                brief.likely());
        return untouched;
    }

    private static String wordOf(final Step<Outcome> step) {
        return step.fold(Outcome::word, end -> end.state().name());
    }

    private static <T> T dataOf(final Result<T> result) {
        return Objects.requireNonNull(result.data(), "data");
    }

    private static AppError errorOf(final Result<?> result) {
        return Objects.requireNonNull(result.error(), "error");
    }
}
