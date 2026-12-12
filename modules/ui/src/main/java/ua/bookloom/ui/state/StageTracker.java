package ua.bookloom.ui.state;

import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.pipeline.ProofreadForecast;
import ua.bookloom.api.pipeline.ProofreadRoundStarted;
import ua.bookloom.api.pipeline.ProofreadWindowRead;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.pipeline.SegmentDetail;
import ua.bookloom.api.project.SegmentPath;

/**
 * Follows the stage a run is in, what its Prepare stage announces and what its Proofread stage does: it lists the
 * Prepare stage's steps for the live card, publishes the stage when it changes (the stage
 * chip and the strip read it, and it is withdrawn when the run ends), feeds the ledger the Proofread forecast, the
 * marks and the rounds, and turns each read window into a live row and a log entry. Not thread-safe: {@link
 * RunSession} calls it under its publish lock.
 */
@Slf4j
final class StageTracker {

    private final LiveSection live;
    private final RunLedger progress;
    private final LiveCallState liveCalls;
    private final ActivityLogFeed feed;
    private ProofreadCoverage coverage = ProofreadCoverage.NONE;
    private @Nullable RunStage shown;
    private PrepareSteps prepare = PrepareSteps.EMPTY;

    StageTracker(
            final LiveSection live,
            final RunLedger progress,
            final LiveCallState liveCalls,
            final ActivityLogFeed feed) {
        this.live = Objects.requireNonNull(live, "live");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.liveCalls = Objects.requireNonNull(liveCalls, "liveCalls");
        this.feed = Objects.requireNonNull(feed, "feed");
    }

    void forecast(final ProofreadForecast forecast) {
        coverage = forecast.coverage();
        progress.proofread().forecast(forecast);
        final RunStage now = shown;
        if (now != null) {
            show(new RunStage(now.stage(), coverage, now.round()));
        }
    }

    // The Prepare stage's steps are listed by the live card until the first paragraph; a later stage's steps (a
    // timeout resend) are the ledger's only.
    void step(final JobEvent event) {
        final RunStage now = shown;
        if (now == null || now.stage() != JobStage.PREP) {
            log.trace(
                    "{} outside the Prepare stage is not listed",
                    event.getClass().getSimpleName());
            return;
        }
        final PrepareSteps next = prepare.apply(event);
        if (!next.equals(prepare)) {
            log.debug(
                    "prepare steps now brief {} entries, names {} entries",
                    next.brief().entries().size(),
                    next.names().entries().size());
            prepare = next;
            live.publishPrepareSteps(next);
        }
    }

    void started(final JobStage stage) {
        show(new RunStage(stage, coverage, 0));
    }

    // Only Max reads in two rounds; its second round is a stage of its own in the log, as on the stage chip.
    Optional<LogEntry> round(final ProofreadRoundStarted round) {
        log.debug(
                "proofread round {} of {} started: {} of {} windows to read",
                round.round(),
                round.rounds(),
                round.toRead(),
                round.windows());
        progress.proofread().roundStarted(round.round());
        show(new RunStage(JobStage.PROOFREAD, coverage, round.round()));
        return round.rounds() > 1
                ? Optional.of(feed.stageStarted(JobStage.PROOFREAD, round.round()))
                : Optional.empty();
    }

    LogEntry windowRead(final ProofreadWindowRead read) {
        liveCalls.windowRead(read);
        return feed.windowRead(read);
    }

    // A flagged segment, or an accepted one with a finding left, is a mark the Proofread stage reads (design D15). A
    // last draft decides again a segment already marked at its first decision, so it is no new mark.
    void decided(final SegmentDecided decided) {
        final SegmentDetail detail = decided.detail();
        if (detail != null && detail.path() == SegmentPath.LAST_DRAFT) {
            log.debug(
                    "segment {} last draft decided {}: marked at its first decision",
                    decided.segmentId(),
                    decided.status());
            return;
        }
        if (decided.status() == SegmentStatus.FLAGGED
                || (detail != null && !detail.findingKinds().isEmpty())) {
            progress.proofread().marked();
        }
    }

    void ended() {
        log.debug("run stage withdrawn: the run ended");
        shown = null;
        live.publishStage(null);
    }

    private void show(final RunStage stage) {
        if (stage.equals(shown)) {
            return;
        }
        log.debug("run stage now {} round {} (coverage {})", stage.stage(), stage.round(), stage.coverage());
        shown = stage;
        live.publishStage(stage);
    }
}
