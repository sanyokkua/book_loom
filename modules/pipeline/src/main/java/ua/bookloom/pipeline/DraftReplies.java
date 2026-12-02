package ua.bookloom.pipeline;

import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.PlaceholderRepair;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.pipeline.CallItem;
import ua.bookloom.api.pipeline.CallItemStatus;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.heal.GateResult;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ParsedReply;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ReplyKind;
import ua.bookloom.pipeline.prompt.DraftStep;
import ua.bookloom.pipeline.prompt.ModelCalls;
import ua.bookloom.pipeline.run.PauseDecider;

/**
 * How the draft step reads a reply, by design D3's precedence: a call's error, a blank or cut reply, a reply in the
 * wrong shape (one format re-ask), a reply that copies a shown example (one re-ask, then flagged), and then the
 * placeholder gate with the code repairs of what a reply lost. A reply cut off by length is read first (a runaway
 * one that closed its last text is taken as it is); one that holds no target but holds text is the one case of a cut
 * reply that is asked again (once, with a larger cap) before it is flagged.
 */
@Slf4j
final class DraftReplies {

    /** The error of a segment whose reply copied a shown example twice. */
    static final String EXAMPLE_COPIED = "Copied an example";

    /** The step key prefix of the re-ask of a reply that copied an example. */
    static final String ECHO_KEY = "echo:";

    /** The code repairs of a refused reply, in their order: put back what it lost, then place every token again. */
    private static final List<PlaceholderRepair> CODE_REPAIRS =
            List.of(PlaceholderRepair.RESTORE_MISSING, PlaceholderRepair.REWRAP_ALL);

    /** The step key prefix of the one more ask of a draft cut off by length. */
    private static final String CUT_KEY = "cut:";

    /**
     * Which asks a draft has used: the one format re-ask, the one re-ask of an item that copied an example, and the
     * one more ask of a draft cut off by length.
     */
    record Sent(boolean reasked, boolean echoAsked, boolean cutRetried) {
        static final Sent FIRST = new Sent(false, false, false);
    }

    /** Sends one step of a draft again, as the draft step sends its first. */
    @FunctionalInterface
    interface Sender {
        Result<DraftOutcome> send(DraftAttempt attempt, DraftStep step, String rejected, String diagnostic, Sent sent);
    }

    private final GateFunction gate;
    private final BookFormat format;
    private final DraftPrompts prompts;
    private final ModelCalls calls;
    private final Sender sender;

    DraftReplies(
            final GateFunction gate,
            final BookFormat format,
            final DraftPrompts prompts,
            final ModelCalls calls,
            final Sender sender) {
        this.gate = Objects.requireNonNull(gate, "gate");
        this.format = Objects.requireNonNull(format, "format");
        this.prompts = Objects.requireNonNull(prompts, "prompts");
        this.calls = Objects.requireNonNull(calls, "calls");
        this.sender = Objects.requireNonNull(sender, "sender");
    }

    // Design D3 rule 1: an error the routing table flags at once is the segment's, every other one is the run's.
    Result<DraftOutcome> decideModelError(final DraftAttempt attempt, final AppError error) {
        final Segment segment = attempt.segment();
        log.debug("Model reply segment={} kind=error code={}", segment.id(), error.code());
        return switch (PauseDecider.route(error)) {
            case FLAG_AT_ONCE -> DraftOutcomes.flaggedAtOnce(attempt, error, "model-error", "[]");
            case CANCELLED, PAUSE_OR_FAIL, FAIL -> DraftOutcomes.routed(segment, error, "model-error");
        };
    }

    // Design D3 rules 2-4, in their order: blank content, then an abnormal finish, then a reply that is not the JSON
    // object — so a cut-off reply is flagged at once rather than sent to a format re-ask. A reply cut off by length is
    // read first: a runaway one that closed its last text is taken as it is (design D14).
    Result<DraftOutcome> decideResponse(final DraftAttempt attempt, final ChatResponse response, final Sent sent) {
        if (response.content().isBlank()) {
            return DraftOutcomes.unfinished(attempt, response);
        }
        return switch (response.finishReason()) {
            case STOP -> read(attempt, response, sent, prompts.parse(response.content(), attempt));
            case LENGTH -> decideCut(attempt, response, sent);
            case OTHER -> DraftOutcomes.unfinished(attempt, response);
        };
    }

    // A cut reply that holds a target is read as a whole one; otherwise it is asked once more, and then flagged.
    private Result<DraftOutcome> decideCut(final DraftAttempt attempt, final ChatResponse response, final Sent sent) {
        final ParsedReply parsed = prompts.parseCut(response.content(), attempt);
        if (parsed.kind() == ReplyKind.STRUCTURED && !parsed.translation().isBlank()) {
            log.debug(
                    "Model reply segmentId={} finish=LENGTH branch=runaway-recovered",
                    attempt.segment().id());
            return read(attempt, response, sent, parsed);
        }
        if (isCutRetryDue(sent)) {
            return cutRetried(attempt, response, sent);
        }
        log.debug(
                "Model reply segmentId={} finish=LENGTH branch=unfinished reasked={} echoAsked={} cutRetried={}",
                attempt.segment().id(),
                sent.reasked(),
                sent.echoAsked(),
                sent.cutRetried());
        return DraftOutcomes.unfinished(attempt, response);
    }

    private Result<DraftOutcome> read(
            final DraftAttempt attempt, final ChatResponse response, final Sent sent, final ParsedReply parsed) {
        if (parsed.kind() == ReplyKind.INVALID_STRUCTURED) {
            return sent.reasked()
                    ? DraftOutcomes.invalidStructuredReply(attempt, response)
                    : reask(attempt, response.content(), parsed.diagnostic(), sent);
        }
        final String trimmed = parsed.translation().strip();
        DraftOutcomes.traceReply(response.content(), trimmed);
        log.debug(
                "Model reply segment={} kind={} finish={} empty={} replyLength={}",
                attempt.segment().id(),
                parsed.kind(),
                response.finishReason(),
                trimmed.isEmpty(),
                trimmed.length());
        if (trimmed.isEmpty()) {
            return DraftOutcomes.unfinished(attempt, response);
        }
        shownOnTheCall(attempt, parsed);
        return prompts.copiesExample(trimmed, attempt) ? echoed(attempt, response, sent) : restore(attempt, trimmed);
    }

    private static boolean isCutRetryDue(final Sent sent) {
        return !sent.reasked() && !sent.echoAsked() && !sent.cutRetried();
    }

    // A draft cut off by length that holds text is sent once more with the retry seed and twice the output cap (the
    // sender builds it); a second cut reply is flagged as before.
    private Result<DraftOutcome> cutRetried(final DraftAttempt attempt, final ChatResponse response, final Sent sent) {
        final String segmentId = attempt.segment().id();
        log.debug(
                "Model reply segmentId={} finish={} reasked={} echoAsked={} cutRetried={} branch=cut-retry",
                segmentId,
                response.finishReason(),
                sent.reasked(),
                sent.echoAsked(),
                sent.cutRetried());
        final String key = CUT_KEY + segmentId;
        log.warn("Model reply cut off by length segmentId={} reason=length; asking once more", segmentId);
        calls.steps().added(StepKind.RE_ASK, "re-ask", key, segmentId);
        final Result<DraftOutcome> again = sender.send(attempt, DraftStep.DRAFT, "", "", new Sent(false, false, true));
        final boolean drafted = again.data() instanceof DraftOutcome.Drafted;
        calls.steps().ended(StepKind.RE_ASK, key, drafted ? StepResult.DONE : StepResult.FAILED);
        return again;
    }

    // The reply's one item goes on the call that was answered, as a batch call's items do, so a person reading the call
    // sees the translation it brought back instead of being told the reply holds none.
    private void shownOnTheCall(final DraftAttempt attempt, final ParsedReply parsed) {
        final String segmentId = attempt.segment().id();
        log.debug("Showing the read item on the draft call segmentId={} kind={}", segmentId, parsed.kind());
        calls.parsed(
                List.of(segmentId),
                List.of(new CallItem(
                        TranslateDraftPrompts.ONE, segmentId, parsed.translation(), CallItemStatus.OK, List.of())));
    }

    // The format re-ask fixes the envelope, not the translation, so it never uses up the segment's one repair.
    private Result<DraftOutcome> reask(
            final DraftAttempt attempt, final String rejectedReply, final String diagnostic, final Sent sent) {
        log.warn(
                "Re-asking an unreadable model reply segmentId={}",
                attempt.segment().id());
        return sender.send(attempt, DraftStep.STRUCTURAL_REPAIR, rejectedReply, diagnostic, sent);
    }

    // An item that copies a shown example is asked once more with another seed; a second copy flags the segment.
    private Result<DraftOutcome> echoed(final DraftAttempt attempt, final ChatResponse response, final Sent sent) {
        final String segmentId = attempt.segment().id();
        final String key = ECHO_KEY + segmentId;
        if (sent.echoAsked()) {
            log.warn("Model reply copied an example again segmentId={}; flagged", segmentId);
            calls.steps().ended(StepKind.RE_ASK, key, StepResult.FAILED);
            return DraftOutcomes.flaggedAtOnce(
                    attempt,
                    AppError.of(
                            ErrorCode.validation,
                            EXAMPLE_COPIED,
                            "The model copied a shown example instead of translating this segment."),
                    response.finishReason().name(),
                    DraftOutcomes.observedTokens(response.content()));
        }
        log.warn("Model reply copied an example segmentId={}; asking once more", segmentId);
        calls.steps().added(StepKind.RE_ASK, "re-ask", key, segmentId);
        return echoReask(attempt, sent.reasked());
    }

    // The one re-ask of an answer that copied an example, with the retry seed so the model does not repeat it.
    Result<DraftOutcome> echoReask(final DraftAttempt attempt, final boolean reasked) {
        final Result<DraftOutcome> again =
                sender.send(attempt, DraftStep.DRAFT, "", "", new Sent(reasked, true, false));
        if (again.data() instanceof DraftOutcome.Drafted) {
            calls.steps().ended(StepKind.RE_ASK, ECHO_KEY + attempt.segment().id(), StepResult.DONE);
        }
        return again;
    }

    Result<DraftOutcome> restore(final DraftAttempt attempt, final String trimmed) {
        final Segment segment = attempt.segment();
        log.debug("Restoring segment id={} format={} trimmedLength={}", segment.id(), format, trimmed.length());
        final String restoredWhitespace = WhitespaceRestoration.restore(segment.masked(), trimmed);
        logTraceRestoration(restoredWhitespace);
        return switch (gate.restore(segment, restoredWhitespace)) {
            case GateResult.Restored restored -> DraftOutcomes.drafted(attempt, restoredWhitespace, restored);
            case GateResult.GateFailed failed -> recover(attempt, restoredWhitespace, failed);
            case GateResult.StepError(var error) -> {
                log.debug("Gate completed segmentId={} result=StepError code={}", segment.id(), error.code());
                yield DraftOutcomes.routed(segment, error, "unmask");
            }
        };
    }

    // A reply the placeholder gate refused gets the code repairs before any model call: what it lost is put back, then
    // every token is placed again by position; a reply neither saves goes to the quality loop's one repair.
    private Result<DraftOutcome> recover(
            final DraftAttempt attempt, final String rejected, final GateResult.GateFailed failed) {
        final Segment segment = attempt.segment();
        log.debug(
                "Gate completed segmentId={} result=GateFailed code={}",
                segment.id(),
                failed.error().code());
        for (final PlaceholderRepair mode : CODE_REPAIRS) {
            if (gate.restoreRepairing(segment, rejected, mode) instanceof GateResult.Restored restored) {
                log.debug("Lost marks put back by code segmentId={} mode={}", segment.id(), mode);
                return DraftOutcomes.drafted(attempt, rejected, restored);
            }
        }
        return DraftOutcomes.stillFailingTheGate(attempt, rejected, failed);
    }

    private static void logTraceRestoration(final String restored) {
        if (log.isTraceEnabled()) {
            log.trace("Segment reply restored={}", restored);
        }
    }
}
