package ua.bookloom.pipeline;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.pipeline.Finished;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.PausePoint;
import ua.bookloom.api.pipeline.ProviderProbe;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.pipeline.Subscription;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Project;
import ua.bookloom.pipeline.prompt.StyleSheet;
import ua.bookloom.pipeline.run.MemoryEvents;
import ua.bookloom.pipeline.run.PendingCommit;
import ua.bookloom.pipeline.run.PrepModelSteps;
import ua.bookloom.pipeline.run.PrepPorts;
import ua.bookloom.pipeline.run.PrepStage;
import ua.bookloom.pipeline.run.RunEnd;
import ua.bookloom.pipeline.run.RunRecorder;
import ua.bookloom.pipeline.run.RunReports;
import ua.bookloom.pipeline.run.RunSinks;
import ua.bookloom.pipeline.run.RunStart;
import ua.bookloom.pipeline.run.RunStores;
import ua.bookloom.pipeline.run.StageRunner;
import ua.bookloom.pipeline.run.WorkList;

/** The single-run translation lifecycle, including pause and cancellation boundaries. */
@Slf4j
final class TranslationJobImpl implements TranslationJob {

    private final RunRequest request;
    private final ChatModel model;
    private final RunWiring wiring;
    private final RunStores stores;
    private final Clock clock;
    private final JobControl control;
    private final JobSubscribers subscribers = new JobSubscribers();
    // Used from the job thread only, like every event it is handed.
    private final RunSummaryLogger runSummary;
    private final AtomicBoolean skipRequested = new AtomicBoolean();
    private final String jobId;
    private final RunRecorder recorder;
    // Used from the job thread only.
    private final PendingCommit pending;
    // Written and read only on the job thread, from the claim on.
    private Instant startedAt;
    private final UnattendedRecovery recovery;
    private final StallWatchdog watchdog;
    private final RunTicks ticks;
    private final @Nullable PrepPorts prep;

    /**
     * Creates a job paced by {@code pacing}, for a scripted clock; its start line names the provider kind {@code
     * logFacts} holds, the kind of server the model runs on or {@code unknown}.
     */
    TranslationJobImpl(
            final RunRequest request,
            final JobTools tools,
            final RunStores stores,
            final RunChecks checks,
            final RunPacing pacing,
            final RunLogFacts logFacts) {
        this(request, tools, stores, checks, pacing, logFacts, null);
    }

    /**
     * As the job above, with the services its Prepare stage asks the model through.
     *
     * @param prep the setup assistant and names pass, or null for a job that prepares with the code's scans only
     * @throws IllegalArgumentException when the request asks to prepare with the model and {@code prep} is null
     */
    TranslationJobImpl(
            final RunRequest request,
            final JobTools tools,
            final RunStores stores,
            final RunChecks checks,
            final RunPacing pacing,
            final RunLogFacts logFacts,
            @Nullable final PrepPorts prep) {
        if (request.modelPrepare() && prep == null) {
            throw new IllegalArgumentException("A run that prepares with the model needs the setup and names services");
        }
        this.prep = prep;
        this.jobId = pacing.idSource().newId();
        this.request = Objects.requireNonNull(request, "request");
        this.model = tools.model();
        this.stores = Objects.requireNonNull(stores, "stores");
        this.clock = pacing.clock();
        this.control = new JobControl(request.mode().pausePoints());
        this.runSummary = new RunSummaryLogger(clock, logFacts.ledger());
        this.recorder = new RunRecorder(stores.runs(), jobId, request.projectId(), clock, request.model());
        this.pending = new PendingCommit(stores.checkpoint(), request.projectId(), recorder);
        this.startedAt = clock.instant();
        this.recovery = new UnattendedRecovery(control, clock, pacing.timer(), this::emit);
        this.watchdog = new StallWatchdog(control, clock);
        this.ticks = pacing.ticks();
        this.wiring = new RunWiring(
                request, tools, stores, checks, pacing, logFacts, new RunLive(control, watchdog, this::emit));
    }

    @Override
    public Result<JobReport> run() {
        log.debug("Running translation job project={} mode={}", request.projectId(), request.mode());
        if (!control.claimRun()) {
            return Result.err(TranslationJobErrors.alreadyRun());
        }
        MDC.put("job", jobId);
        Runnable stopWatchdog = () -> {};
        try {
            stopWatchdog = watchdog.start(ticks);
            return runClaimed();
        } catch (Exception cause) {
            control.finish(JobState.FAILED);
            return Result.err(unexpectedError(cause));
        } finally {
            stopWatchdog.run();
            MDC.remove("segment");
            MDC.remove("job");
        }
    }

    @Override
    public void pause() {
        log.info("Pause requested for translation job project={}", request.projectId());
        control.pause();
    }

    @Override
    public void resume() {
        log.info("Resume requested for translation job project={}", request.projectId());
        control.resume();
    }

    @Override
    public void skipSegment() {
        final boolean paused = control.state() == JobState.PAUSED;
        log.info("Skip requested for translation job project={} paused={}", request.projectId(), paused);
        if (paused) {
            skipRequested.set(true);
            control.resume();
        }
    }

    @Override
    public void recoverWith(final ProviderProbe probe, final Duration maxOutage) {
        log.debug("Recovery probe set for translation job project={} maxOutage={}", request.projectId(), maxOutage);
        recovery.probeWith(probe, maxOutage);
    }

    @Override
    public void cancel() {
        log.info("Stop requested for translation job project={}", request.projectId());
        control.cancel();
    }

    @Override
    public void pauseAt(final Set<PausePoint> points) {
        log.debug("Pause points requested for translation job project={} points={}", request.projectId(), points);
        control.pauseAt(points);
    }

    @Override
    public JobState state() {
        // Silent: a screen polls it as often as it draws.
        return control.state();
    }

    @Override
    public Subscription subscribe(final ua.bookloom.api.pipeline.JobListener listener) {
        log.debug("Subscribing translation job listener project={}", request.projectId());
        return subscribers.add(listener);
    }

    private Result<JobReport> runClaimed() {
        startedAt = clock.instant();
        final Result<RunStart.Started> started = RunStart.check(stores, request.projectId());
        if (started.isErr()) {
            control.finish(JobState.FAILED);
            return Result.err(errorOf(started));
        }
        final RunStart.Started run = dataOf(started);
        recorder.started();
        try {
            if (control.isCancellationRequested()) {
                return finish(JobState.CANCELLED, run, null, null);
            }
            final Result<WorkList> read = WorkList.read(stores, request.projectId(), run.document(), run.chapters());
            if (read.isErr()) {
                return finish(JobState.FAILED, run, errorOf(read), null);
            }
            final WorkList work = dataOf(read);
            JobLifecycleLogger.started(request, run, work, control.pausePoints());
            return translate(run, work);
        } catch (Exception cause) {
            return finish(JobState.FAILED, run, unexpectedError(cause), null);
        }
    }

    private Result<JobReport> translate(final RunStart.Started run, final WorkList work) {
        log.debug("Translation job stage change stage={} project={}", JobStage.PREP, request.projectId());
        emit(new StageStarted(JobStage.PREP, work.preparationProgress()));
        final Result<PrepStage.Prepared> prepared = PrepStage.prepare(
                stores.glossary(), request.projectId(), run.project().brief(), run.document(), run.index());
        if (prepared.isErr()) {
            return finish(JobState.FAILED, run, errorOf(prepared), null);
        }
        final int proposed = dataOf(prepared).proposed();
        if (proposed > 0) {
            emit(MemoryEvents.namesAdded(proposed));
        }
        final Optional<RunEnd> stopped = prepareWithModel(work);
        if (stopped.isPresent()) {
            return finish(stopped.get().state(), run, stopped.get().error(), null);
        }
        final Result<RunStart.Started> ready = settled(run).flatMap(found -> withDialOfTheModel(found, work));
        if (ready.isErr()) {
            return finish(JobState.FAILED, run, errorOf(ready), null);
        }
        return translated(dataOf(ready), dataOf(prepared), work);
    }

    // The run translates with the brief as stored after the Prepare stage: its style sheet, frame and settings.
    private Result<JobReport> translated(
            final RunStart.Started ready, final PrepStage.Prepared prepared, final WorkList work) {
        announceProfile();
        final Result<StageRunner> stages = wiring.stages(
                ready, prepared.withStyleSheet(StyleSheet.from(ready.project().brief())), sinks());
        if (stages.isErr()) {
            log.warn("The run's prompt frame could not be built project={}", request.projectId());
            return finish(JobState.FAILED, ready, errorOf(stages), null);
        }
        final RunEnd end = dataOf(stages).run(work);
        return finish(end.state(), ready, end.error(), end.renderings());
    }

    private Optional<RunEnd> prepareWithModel(final WorkList work) {
        if (!request.modelPrepare()) {
            log.debug("Prepare model steps off for this run project={}", request.projectId());
            return Optional.empty();
        }
        final ChatModel cancellable = new CancellableChatModel(model, control, () -> {}, watchdog);
        return new PrepModelSteps(Objects.requireNonNull(prep, "prep"), stores.projects(), boundaries(), this::emit)
                .run(request, cancellable, work::preparationProgress);
    }

    private Result<RunStart.Started> settled(final RunStart.Started run) {
        log.debug("Reading the project again after the Prepare stage project={}", request.projectId());
        return stores.projects()
                .find(request.projectId())
                .flatMap(found -> found.map(run::withProject)
                        .<Result<RunStart.Started>>map(Result::ok)
                        .orElseGet(() -> Result.err(TranslationJobErrors.projectGone())));
    }

    // Resolved before the frame and the settings are built, so a run that starts at Fast plans no proofread.
    private Result<RunStart.Started> withDialOfTheModel(final RunStart.Started ready, final WorkList work) {
        final Project project = ready.project();
        final BookBrief brief = project.brief();
        final int decided = work.decidedSegments().size();
        if (!brief.dialByModel() || decided > 0) {
            log.debug(
                    "Quality dial kept project={} dial={} byModel={} decided={}",
                    request.projectId(),
                    brief.dial(),
                    brief.dialByModel(),
                    decided);
            return Result.ok(ready);
        }
        final ModelProfile.Tier tier = model.profile().tier();
        final QualityDial dial = QualityDial.forTier(tier);
        return stores.projects()
                .save(project.withBrief(brief.withDialByModel(dial)))
                .map(saved -> {
                    log.info("quality chosen by the model dial={} tier={}", dial, tier);
                    return ready.withProject(saved);
                });
    }

    // The model's first profile ask is the run's start: it writes the profile line beside the start line.
    private void announceProfile() {
        final ModelProfile profile = model.profile();
        log.debug("Run model profile batch={} tier={}", profile.batchSize(), profile.tier());
    }

    private RunSinks sinks() {
        return new RunSinks(pending, recorder, this::emit, boundaries());
    }

    private JobBoundaries boundaries() {
        return new JobBoundaries(
                control,
                pending,
                recorder,
                this::emit,
                stores.segments(),
                request.projectId(),
                new JobBoundaries.PauseHandling(skipRequested, recovery));
    }

    private Result<JobReport> finish(
            final JobState end,
            final RunStart.Started run,
            @Nullable final AppError error,
            @Nullable final RenderingReport renderings) {
        final Result<Integer> flushed = pending.flush();
        final AppError unsaved = flushed.isErr() ? errorOf(flushed) : null;
        if (unsaved != null && end != JobState.FAILED) {
            return finish(JobState.FAILED, run, unsaved, null);
        }
        final JobReport report =
                RunReports.of(stores, run.project().id(), run.document().format(), end, error, renderings);
        recorder.ended(report.end());
        control.finish(report.end());
        emit(new Finished(report));
        JobLifecycleLogger.ended(
                report, Duration.between(startedAt, clock.instant()).toMillis());
        return Result.ok(report);
    }

    private void emit(final JobEvent event) {
        log.debug("Sending translation job event type={}", event.getClass().getSimpleName());
        runSummary.onEvent(event);
        watchdog.onEvent(event);
        subscribers.deliver(event);
    }

    private AppError unexpectedError(final Throwable cause) {
        log.error("Unexpected translation job boundary failure project={}", request.projectId(), cause);
        return AppError.of(
                ErrorCode.internal,
                "Translation job failed",
                "An unexpected error stopped the run outside any segment, so it could not be retried. The segments"
                        + " decided so far are kept, and the log names the error.",
                null,
                cause);
    }

    private static <T> T dataOf(final Result<T> result) {
        return Objects.requireNonNull(result.data(), "result data");
    }

    private static AppError errorOf(final Result<?> result) {
        return Objects.requireNonNull(result.error(), "result error");
    }
}
