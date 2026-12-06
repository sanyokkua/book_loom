package ua.bookloom.ui.state;

import java.time.Duration;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.ProofreadTally;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.state.RunStateView.BannerView;
import ua.bookloom.ui.state.RunStateView.BannerView.Where;
import ua.bookloom.ui.state.RunStateView.RunAction;
import ua.bookloom.ui.state.RunStateView.Text;

/**
 * The pinned banner of each run-state row (README "Run states", L3; notifications "Report a paused or failed run in
 * the run's own banner"). A pause on an error offers Try again now, Skip these N segments with the real count, and
 * Open settings; a missing model offers another model; a failed run offers its details and opens nothing by itself.
 * Pure; logs nothing.
 */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RunBanners {

    private static final String REACH = "reach";
    private static final String OTHER = "other";
    private static final String WARNING_GLYPH = "⚠";

    static @Nullable BannerView of(final RunRow row, final RunStateInputs in) {
        return switch (row) {
            case READY, TRANSLATING, PAUSING, PAUSED, STOPPING, STOPPED -> null;
            case READY_TO_CONTINUE -> welcome(in);
            case CANNOT_START -> cannotStart(in);
            case WAITING -> waiting(in);
            case PAUSED_AFTER_ERROR -> pausedAfterError(in);
            case STOPPED_TRYING -> gaveUp(in);
            case MODEL_MISSING -> modelMissing(in);
            case STUCK -> stuck(in);
            case FINISHED_TO_REVIEW -> finishedToReview(in);
            case FINISHED_NONE -> finishedNone(in);
            case FAILED -> failed();
        };
    }

    private static BannerView finishedNone(final RunStateInputs in) {
        final Text words = in.untranslated() > 0
                ? Text.of(MessageKey.RUN_BANNER_FINISHED_UNTRANSLATED, in.untranslated(), 0)
                : Text.of(MessageKey.RUN_BANNER_FINISHED_NONE);
        return new BannerView(
                "finishedNone", finishedTone(in), finishedGlyph(in), words, null, List.of(), Where.TRANSLATING);
    }

    // Paragraphs export writes in the source language are a warning, told as the other warnings are.
    private static Tone finishedTone(final RunStateInputs in) {
        return in.untranslated() > 0 ? Tone.WARN : Tone.OK;
    }

    private static String finishedGlyph(final RunStateInputs in) {
        return in.untranslated() > 0 ? WARNING_GLYPH : "✓";
    }

    private static BannerView failed() {
        return banner(
                "failed",
                Tone.ERR,
                "⛔",
                Text.of(MessageKey.RUN_BANNER_FAILED),
                null,
                List.of(action(
                        RunStateView.SHOW_DETAILS,
                        MessageKey.RUN_ACTION_SHOW_DETAILS,
                        MessageKey.RUN_ACTION_SHOW_DETAILS_TIP)));
    }

    private static BannerView welcome(final RunStateInputs in) {
        return banner(
                "welcome",
                Tone.INFO,
                "↺",
                Text.of(MessageKey.RUN_BANNER_WELCOME, in.decided(), in.total()),
                welcomeText(in),
                List.of());
    }

    // A decided book continues with its Proofread stage, at the window it names, not at a segment.
    private static Text welcomeText(final RunStateInputs in) {
        final ProofreadTally proofread = in.proofread();
        return proofread == null
                ? Text.of(MessageKey.RUN_BANNER_WELCOME_TEXT, RunStateView.orNone(in.continuesAt()))
                : Text.of(MessageKey.RUN_BANNER_WELCOME_PROOFREAD, proofread.next(), proofread.windows());
    }

    // "Cannot reach" only when nothing answered; a program that answered with an error or an unreadable reply is
    // told as such.
    private static BannerView waiting(final RunStateInputs in) {
        final String provider = in.model().provider();
        final boolean unreachable = RunChips.isUnreachable(RunChips.outageCode(in));
        return banner(
                "waiting",
                Tone.WARN,
                "⏳",
                Text.of(unreachable ? MessageKey.RUN_BANNER_WAITING : MessageKey.RUN_BANNER_PROGRAM_ERROR, provider),
                Text.of(
                        unreachable ? MessageKey.RUN_BANNER_WAITING_TEXT : MessageKey.RUN_BANNER_PROGRAM_ERROR_TEXT,
                        provider,
                        nextTry(in.recovery())),
                pausedOnErrorActions(in));
    }

    private static BannerView gaveUp(final RunStateInputs in) {
        final String provider = in.model().provider();
        return banner(
                "gaveUp",
                Tone.ERR,
                "⛔",
                Text.of(MessageKey.RUN_BANNER_GAVE_UP, provider, hoursGivenUp()),
                Text.of(MessageKey.RUN_BANNER_GAVE_UP_TEXT, provider),
                pausedOnErrorActions(in));
    }

    private static BannerView modelMissing(final RunStateInputs in) {
        return banner(
                "modelMissing",
                Tone.ERR,
                "⛔",
                Text.of(MessageKey.RUN_BANNER_MODEL_MISSING, in.model().modelId()),
                Text.of(MessageKey.RUN_BANNER_MODEL_MISSING_TEXT, in.model().provider()),
                List.of(action(
                        RunStateView.CHOOSE_MODEL,
                        MessageKey.RUN_ACTION_CHOOSE_MODEL,
                        MessageKey.RUN_ACTION_CHOOSE_MODEL_TIP)));
    }

    private static long hoursGivenUp() {
        return TranslationJob.DEFAULT_MAX_OUTAGE.toHours();
    }

    private static BannerView banner(
            final String key,
            final Tone role,
            final String glyph,
            final Text title,
            final @Nullable Text text,
            final List<RunAction> actions) {
        return new BannerView(key, role, glyph, title, text, actions, Where.EVERYWHERE);
    }

    // The README's case is a missing AI model; a refusal or a failed preparation is told in its own words. Each shows
    // on the two screens with a Start action only (design D23); a missing target language still shows everywhere until
    // Import asks for it (task 8.4).
    private static BannerView cannotStart(final RunStateInputs in) {
        final RunAction settings = openSettings();
        return switch (in.notice()) {
            // A refusal can come after work was done (an export refused at the run's end), so it is not "cannot start".
            case RunNotice.Refused(var error) ->
                new BannerView(
                        "refused",
                        Tone.WARN,
                        WARNING_GLYPH,
                        Text.of(MessageKey.TRANSLATING_REFUSED_TITLE),
                        Text.of(MessageKey.RUN_BANNER_PLAIN, error),
                        List.of(),
                        Where.START_SCREENS);
            case RunNotice.ProviderError provider ->
                cannotStartBanner(
                        OTHER,
                        Text.of(MessageKey.RUN_BANNER_PLAIN, provider.error()),
                        List.of(settings),
                        Where.START_SCREENS);
            case RunNotice.MissingInput(var which) -> missing(which, settings);
            case null -> missing(RunNotice.Input.MODEL, settings);
        };
    }

    private static BannerView missing(final RunNotice.Input which, final RunAction settings) {
        final String token = which.token();
        return cannotStartBanner(
                token,
                Text.of(MessageKey.TRANSLATING_MISSING_TEXT, token),
                fixFor(which, settings),
                which == RunNotice.Input.TARGET_LANGUAGE ? Where.EVERYWHERE : Where.START_SCREENS);
    }

    // Each missing input leads to where it is supplied: the model to the settings, the target language to the brief.
    private static List<RunAction> fixFor(final RunNotice.Input which, final RunAction settings) {
        return switch (which) {
            case MODEL -> List.of(settings);
            case TARGET_LANGUAGE ->
                List.of(action(
                        RunStateView.GO_BRIEF, MessageKey.RUN_ACTION_GO_BRIEF, MessageKey.RUN_ACTION_GO_BRIEF_TIP));
            case BOOK -> List.of();
        };
    }

    private static BannerView cannotStartBanner(
            final String token, final Text text, final List<RunAction> actions, final Where where) {
        return new BannerView(
                "cannotStart",
                Tone.WARN,
                WARNING_GLYPH,
                Text.of(MessageKey.RUN_BANNER_CANNOT_START, token),
                text,
                actions,
                where);
    }

    private static BannerView pausedAfterError(final RunStateInputs in) {
        final String reach = RunChips.isUnreachable(in.pausedOn()) ? REACH : OTHER;
        final String provider = in.model().provider();
        return banner(
                "pausedError",
                Tone.ERR,
                "⏸",
                Text.of(MessageKey.RUN_BANNER_PAUSED_ERROR, provider, reach),
                Text.of(MessageKey.RUN_BANNER_PAUSED_ERROR_TEXT, provider, reach),
                pausedOnErrorActions(in));
    }

    // The one clock of a stuck call: the attempt's wait against its own limit; nothing for the person to do.
    private static BannerView stuck(final RunStateInputs in) {
        final WaitingCall waiting = in.waiting();
        final @Nullable Duration limit = waiting == null ? null : waiting.timeout();
        return banner(
                "stuck",
                Tone.WARN,
                "⏳",
                Text.of(
                        MessageKey.RUN_BANNER_STUCK,
                        RunChips.stuckClock(in),
                        limit == null ? RunStateView.NONE : RunStateView.clock(limit)),
                null,
                List.of());
    }

    private static BannerView finishedToReview(final RunStateInputs in) {
        final RunAction review = new RunAction(
                RunStateView.REVIEW_SEGMENTS,
                Text.of(MessageKey.RUN_ACTION_REVIEW_SEGMENTS, in.toReview()),
                false,
                true,
                Text.of(MessageKey.RUN_ACTION_REVIEW_SEGMENTS_TIP));
        return new BannerView(
                "finishedReview",
                finishedTone(in),
                finishedGlyph(in),
                in.untranslated() > 0
                        ? Text.of(MessageKey.RUN_BANNER_FINISHED_UNTRANSLATED, in.untranslated(), in.toReview())
                        : Text.of(MessageKey.RUN_BANNER_FINISHED_REVIEW, in.toReview()),
                null,
                List.of(review),
                Where.TRANSLATING);
    }

    private static List<RunAction> pausedOnErrorActions(final RunStateInputs in) {
        final RunAction retry = new RunAction(
                RunStateView.RETRY,
                Text.of(MessageKey.RUN_ACTION_TRY_AGAIN),
                false,
                in.controls().resume().isEnabled(),
                Text.of(MessageKey.RUN_ACTION_TRY_AGAIN_TIP));
        final RunAction skip = new RunAction(
                RunStateView.SKIP,
                Text.of(MessageKey.RUN_ACTION_SKIP, Math.max(1, in.inFlight())),
                false,
                true,
                Text.of(MessageKey.RUN_ACTION_SKIP_TIP));
        return List.of(retry, skip, openSettings());
    }

    private static RunAction openSettings() {
        return action(
                RunStateView.OPEN_SETTINGS,
                MessageKey.TRANSLATING_OPEN_SETTINGS,
                MessageKey.TRANSLATING_OPEN_SETTINGS_TIP);
    }

    private static RunAction action(final String id, final MessageKey label, final MessageKey tip) {
        return new RunAction(id, Text.of(label), false, true, Text.of(tip));
    }

    private static String nextTry(final @Nullable RecoveryState recovery) {
        return RunStateView.clock(Duration.ofSeconds(recovery == null ? 0 : recovery.secondsLeft()));
    }
}
