package ua.bookloom.pipeline;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.pipeline.chunk.OversizedSplit;
import ua.bookloom.pipeline.chunk.TokenEstimator;
import ua.bookloom.pipeline.heal.RepairReply;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ParsedReply;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ReplyKind;
import ua.bookloom.pipeline.prompt.DraftStep;
import ua.bookloom.pipeline.prompt.ModelCalls;
import ua.bookloom.pipeline.run.PauseDecider;

/**
 * Drafts one piece of an oversized segment: one call and the draft step's one structural re-ask; a piece whose
 * tokens differ is left to the joined segment's code repairs. A piece whose reply is still unusable is cut smaller at
 * its sentence ends once and each part asked, because a model that fails a long piece now and then would otherwise
 * leave the whole paragraph untranslated for that one reply. Whole-segment unmasking and the decision
 * stay with {@link SegmentTranslator}, because the pieces only make sense joined. One drafter drafts every piece
 * under the same extra instruction and temperature choice, through the same seam.
 */
@Slf4j
final class PieceDrafter {

    /** What one piece's draft came to: text to join, or a reply the step itself found unusable. */
    sealed interface Piece permits Text, Unusable {}

    /** The piece's trimmed translation. */
    record Text(String value) implements Piece {}

    /**
     * A reply the model gave but the step cannot use, so the segment is flagged. It is kept apart from a model-call
     * error, which the run's routing decides, because a piece's own {@code validation} must still flag.
     */
    record Unusable(AppError error) implements Piece {}

    private final SegmentTranslator owner;
    private final ModelCalls calls;
    private final SentenceSplitter splitter;
    private final String extraInstruction;
    private final boolean lowerTemperature;

    PieceDrafter(
            final SegmentTranslator owner,
            final ModelCalls calls,
            final SentenceSplitter splitter,
            final String extraInstruction,
            final boolean lowerTemperature) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.calls = Objects.requireNonNull(calls, "calls");
        this.splitter = Objects.requireNonNull(splitter, "splitter");
        this.extraInstruction = Objects.requireNonNull(extraInstruction, "extraInstruction");
        this.lowerTemperature = lowerTemperature;
    }

    /**
     * Drafts every piece again, each told to fix the findings — their notes, one line each — and hands the joined
     * result back as a rewrite of the whole segment, which the one repair gates and evaluates once like any other.
     *
     * @return the rewrite, a flag-now reply when a piece's answer is unusable or its error flags at once, or the error
     *     a call answered that the run routes
     */
    static Result<RepairReply> redraft(
            final SegmentTranslator owner,
            final DraftAttempt whole,
            final List<String> pieces,
            final List<QaFinding> findings,
            final SentenceSplitter splitter,
            final ModelCalls calls) {
        final Segment segment = whole.segment();
        final String instruction = findings.stream().map(QaFinding::note).collect(Collectors.joining("\n"));
        log.debug("Redrafting segment id={} pieces={} findings={}", segment.id(), pieces.size(), findings.size());
        if (log.isTraceEnabled()) {
            log.trace("Extra instruction segmentId={} instruction={}", segment.id(), instruction);
        }
        final Result<Piece> drafted =
                new PieceDrafter(owner, calls, splitter, instruction, false).draftAll(whole, pieces);
        if (drafted.isErr()) {
            final AppError error = Objects.requireNonNull(drafted.error());
            return PauseDecider.route(error) == PauseDecider.Route.FLAG_AT_ONCE
                    ? Result.ok(new RepairReply.FlagNow(error))
                    : Result.err(error);
        }
        return Result.ok(
                switch (Objects.requireNonNull(drafted.data())) {
                    case Unusable(final AppError unusable) -> new RepairReply.FlagNow(unusable);
                    case Text(final String joined) -> new RepairReply.Rewritten(joined);
                });
    }

    /**
     * Drafts every piece in order and joins the replies.
     *
     * @return the joined, stripped translation, the first piece's reply the step cannot use even cut smaller, or the
     *     error a call answered
     */
    Result<Piece> draftAll(final DraftAttempt whole, final List<String> pieces) {
        log.debug(
                "Drafting pieces segmentId={} pieces={} hasExtraInstruction={} lowerTemperature={}",
                whole.segment().id(),
                pieces.size(),
                !extraInstruction.isEmpty(),
                lowerTemperature);
        return joined(whole, pieces, true);
    }

    // The parts of a piece cut smaller are not cut again, so one unusable piece costs at most its parts' calls more.
    private Result<Piece> joined(final DraftAttempt whole, final List<String> pieces, final boolean mayCut) {
        final List<String> replies = new ArrayList<>();
        for (final String piece : pieces) {
            final Result<Piece> drafted = mayCut ? draftOrCut(whole, piece) : draft(whole, piece);
            if (drafted.isErr()) {
                return drafted;
            }
            switch (Objects.requireNonNull(drafted.data())) {
                case Unusable _ -> {
                    return drafted;
                }
                case Text(final String text) -> replies.add(WhitespaceRestoration.restore(piece, text));
            }
        }
        return Result.ok(new Text(String.join("", replies).strip()));
    }

    /** The piece's draft, or, when its reply is unusable, the joined drafts of its smaller parts. */
    private Result<Piece> draftOrCut(final DraftAttempt whole, final String piece) {
        final Result<Piece> drafted = draft(whole, piece);
        if (drafted.isErr()) {
            return drafted;
        }
        return switch (Objects.requireNonNull(drafted.data())) {
            case Text _ -> drafted;
            case Unusable(final AppError unusable) -> cutSmaller(whole, piece, unusable, drafted);
        };
    }

    private Result<Piece> cutSmaller(
            final DraftAttempt whole, final String piece, final AppError unusable, final Result<Piece> drafted) {
        final Segment segment = whole.segment();
        final String language = owner.prompts().sourceLanguage();
        final int half = Math.max(1, TokenEstimator.estimate(piece, language) / 2);
        return switch (OversizedSplit.plan(segment, piece, language, half, splitter)) {
            case OversizedSplit.Unsplittable _ -> {
                log.debug(
                        "Unusable piece cannot be cut smaller segmentId={} pieceLength={} code={}",
                        segment.id(),
                        piece.length(),
                        unusable.code());
                yield drafted;
            }
            case OversizedSplit.Pieces(final List<String> parts) -> {
                log.warn(
                        "Cutting an unusable piece of an oversized segment smaller segmentId={} pieceLength={}"
                                + " parts={} code={}",
                        segment.id(),
                        piece.length(),
                        parts.size(),
                        unusable.code());
                yield joined(whole, parts, false);
            }
        };
    }

    /** A copy of the segment whose masked text is one piece, so the prompt states that piece's own tokens. */
    static Segment pieceOf(final Segment segment, final String piece) {
        return new Segment(
                segment.id(),
                segment.unit(),
                segment.order(),
                segment.kind(),
                segment.sourceInner(),
                piece,
                segment.placeholders(),
                segment.sourceHash(),
                segment.prevKey(),
                segment.nextKey(),
                segment.anchor(),
                segment.targetInner(),
                segment.status(),
                segment.confidence(),
                segment.declaredLanguage(),
                segment.pairs(),
                segment.lineBreakTokens());
    }

    /** The piece's draft, or the error the model call answered. */
    private Result<Piece> draft(final DraftAttempt whole, final String text) {
        final DraftAttempt attempt = whole.ofPiece(pieceOf(whole.segment(), text), extraInstruction, lowerTemperature);
        final Segment piece = attempt.segment();
        log.debug(
                "Drafting piece segmentId={} pieceLength={}",
                piece.id(),
                piece.masked().length());
        if (log.isTraceEnabled()) {
            log.trace("Piece text segmentId={} text={}", piece.id(), piece.masked());
        }
        return answer(attempt, callFor(attempt, DraftStep.DRAFT, "", ""), false);
    }

    private Result<Piece> answer(
            final DraftAttempt attempt, final Result<ChatResponse> reply, final boolean structuralUsed) {
        if (reply.isErr()) {
            return Result.err(Objects.requireNonNull(reply.error()));
        }
        final Segment piece = attempt.segment();
        final ChatResponse response = Objects.requireNonNull(reply.data());
        final ParsedReply parsed = owner.prompts().parse(response.content(), attempt);
        if (parsed.kind() == ReplyKind.INVALID_STRUCTURED && !response.content().isBlank()) {
            return structuralUsed
                    ? failed(piece, ErrorCode.validation, "The model did not return the required translation JSON.")
                    : repairStructure(attempt, response.content(), parsed.diagnostic());
        }
        return accept(piece, response, parsed.translation().strip());
    }

    // A piece whose marks are wrong is still taken: the joined segment's code repairs put marks back, and a segment
    // they cannot save goes to its one repair.
    private static Result<Piece> accept(final Segment piece, final ChatResponse response, final String trimmed) {
        if (log.isTraceEnabled()) {
            log.trace("Piece reply segmentId={} raw={} trimmed={}", piece.id(), response.content(), trimmed);
        }
        if (trimmed.isEmpty()) {
            return failed(piece, ErrorCode.emptyCompletion, "The model returned no translated text.");
        }
        if (response.finishReason() != FinishReason.STOP) {
            return failed(piece, ErrorCode.validation, "The model response did not finish normally.");
        }
        if (!keepsItsTokens(trimmed, Tokens.inOrder(piece.masked()))) {
            log.debug(
                    "Piece marks differ from its source segmentId={}; left to the segment's code repairs", piece.id());
        }
        return Result.ok(new Text(trimmed));
    }

    /**
     * Whether a piece's reply holds its own tokens in order, apart from tokens it invented glued to a word, which the
     * whole segment's deterministic repair drops while keeping the word. An invented token standing for a word, or
     * a missing, repeated or moved own token, is left to the joined segment's code repairs.
     */
    private static boolean keepsItsTokens(final String reply, final List<String> expected) {
        final List<String> own =
                Tokens.inOrder(reply).stream().filter(expected::contains).toList();
        final boolean keeps = own.equals(expected)
                && Tokens.inventedStandingAlone(reply, expected).isEmpty();
        log.debug("Piece tokens kept={} expected={} observed={}", keeps, expected, Tokens.inOrder(reply));
        return keeps;
    }

    private Result<Piece> repairStructure(final DraftAttempt attempt, final String rejected, final String diagnostic) {
        log.warn(
                "Re-asking a piece of an oversized segment for its JSON segmentId={}",
                attempt.segment().id());
        return answer(attempt, callFor(attempt, DraftStep.STRUCTURAL_REPAIR, rejected, diagnostic), true);
    }

    private Result<ChatResponse> callFor(
            final DraftAttempt attempt, final DraftStep step, final String rejected, final String diagnostic) {
        final var request = owner.requestFor(attempt, step, rejected, diagnostic);
        return DraftCalls.call(
                step,
                attempt.segment(),
                request,
                owner.requests().descriptor(attempt, step, rejected, diagnostic),
                calls);
    }

    private static Result<Piece> failed(final Segment piece, final ErrorCode code, final String message) {
        log.debug("Piece failed segmentId={} code={}", piece.id(), code);
        return Result.ok(new Unusable(AppError.of(code, "Piece translation failed", message)));
    }
}
