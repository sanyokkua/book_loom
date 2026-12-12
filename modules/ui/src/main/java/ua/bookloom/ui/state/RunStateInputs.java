package ua.bookloom.ui.state;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.pipeline.ProofreadTally;

/**
 * Everything the run-state table reads, gathered in one place so the table itself is a pure function of it.
 *
 * @param state where the run is
 * @param notice what a start or its preparation was refused with, or {@code null}
 * @param recovery the wait for the AI program after an error, or {@code null} when none runs or ran
 * @param pausedOn the code of the error the run is paused on, or {@code null}
 * @param waiting the call the run waits on, or {@code null} while no call is overdue
 * @param percent the share of the work done, 0 to 100
 * @param timeLeft the time left already worded ("about 1 h 10 min"), or {@code null} while it is not known
 * @param decided the segments decided so far; at least zero
 * @param total the book's segments; at least zero
 * @param toReview the segments that need the person's review; at least zero
 * @param doubted how many of {@code toReview} are accepted segments the audit still doubts rather than flagged ones;
 *     at least zero and at most {@code toReview}
 * @param untranslated the segments export would write in the source language for want of a translation; at least
 *     zero
 * @param inFlight the segments of the call in flight, which Skip and Stop name; at least zero
 * @param model the AI program and model chosen
 * @param controls which run controls the view model offers, the one command gate
 * @param otherWork other model work that holds start and resume, or {@code null}
 * @param span the segments of the current call as worded for a person ("ch2 · p05–ch2 · p08"), or {@code null}
 * @param continuesAt where a stopped or reopened project continues, or {@code null} while not known
 * @param proofread where a stopped or reopened project's Proofread stage stands, or {@code null} when it has no window
 *     left or the Translate stage still has work
 * @param stage the stage a run at work is in, or {@code null} while none is shown
 */
public record RunStateInputs(
        RunState state,
        @Nullable RunNotice notice,
        @Nullable RecoveryState recovery,
        @Nullable ErrorCode pausedOn,
        @Nullable WaitingCall waiting,
        int percent,
        @Nullable String timeLeft,
        int decided,
        int total,
        int toReview,
        int doubted,
        int untranslated,
        int inFlight,
        ModelChoice model,
        Controls controls,
        @Nullable ActivityKind otherWork,
        @Nullable String span,
        @Nullable String continuesAt,
        @Nullable ProofreadTally proofread,
        @Nullable RunStage stage) {

    /** Rejects a missing part or a negative count. */
    public RunStateInputs {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(controls, "controls");
        if (decided < 0 || total < 0 || toReview < 0 || doubted < 0 || untranslated < 0 || inFlight < 0) {
            throw new IllegalArgumentException("counts must not be negative");
        }
    }

    /** The segments to review that the pipeline flagged, as against the audit's doubts. */
    public int flagged() {
        return toReview - doubted;
    }
}
