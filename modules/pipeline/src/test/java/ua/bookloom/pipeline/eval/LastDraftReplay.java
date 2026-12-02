package ua.bookloom.pipeline.eval;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.pipeline.batch.BatchItem;
import ua.bookloom.pipeline.batch.BatchReply;
import ua.bookloom.pipeline.batch.BatchReplyParser;
import ua.bookloom.pipeline.batch.ItemOutcome;
import ua.bookloom.pipeline.batch.ItemStatus;
import ua.bookloom.pipeline.eval.LastDraftCases.Case;
import ua.bookloom.pipeline.eval.LastDraftTally.Fate;
import ua.bookloom.pipeline.heal.DraftJudge;
import ua.bookloom.pipeline.qa.CheckName;
import ua.bookloom.pipeline.qa.CheckResult;

/**
 * Sends the request a last draft would send — the logged single draft of a segment that ended with no translation,
 * with one new seed — to the model the case came from, and decides the reply with the production checks and acceptance
 * rule and no repair. Harness only: no production class holds a last draft. A project rebuilt from a log has no
 * glossary, so the locked-term and name checks cannot fire here.
 */
@Slf4j
final class LastDraftReplay {

    /** The seed the replay sends; the one the step would use if it is built. */
    static final int LAST_DRAFT_SEED = 16381;

    /** What one reply came to. */
    enum Verdict {
        /** The production acceptance rule takes it. */
        ACCEPTED,
        /** Not accepted, but restores and fails none of the eight checks that make a text no translation. */
        KEPT,
        /** No translation. */
        NOT_RECOVERED
    }

    private static final Set<CheckName> HARD_NOT_A_TRANSLATION = Set.of(
            CheckName.LANGUAGE_IDENTITY,
            CheckName.REFUSAL,
            CheckName.LOCKED_TERM,
            CheckName.KEPT_RUN,
            CheckName.PROTOCOL_LEAK);
    private static final Set<CheckName> SOFT_NOT_A_TRANSLATION =
            Set.of(CheckName.ECHO, CheckName.SCRIPT, CheckName.REPETITION);
    private static final String ITEM_ID = "1";
    private static final BatchReplyParser PARSER =
            new BatchReplyParser(new com.fasterxml.jackson.databind.ObjectMapper());

    private final ChatModel model;
    private final String modelId;

    LastDraftReplay(final ChatModel model, final String modelId) {
        this.model = Objects.requireNonNull(model, "model");
        this.modelId = Objects.requireNonNull(modelId, "modelId");
    }

    /** Replays every case of this replay's model that has a request; the others are counted and not sent. */
    LastDraftTally run(final List<Case> cases) {
        Objects.requireNonNull(cases, "cases");
        log.info("Last-draft replay starting model={} cases={}", modelId, cases.size());
        final LastDraftTally tally =
                new LastDraftTally(cases.stream().map(this::replay).toList());
        log.info("Last-draft replay done {}", tally.line());
        return tally;
    }

    private LastDraftTally.Entry replay(final Case recorded) {
        return new LastDraftTally.Entry(
                recorded.source(),
                recorded.model(),
                recorded.segmentId(),
                recorded.writtenByExport(),
                recorded.derived(),
                fateOf(recorded));
    }

    private Fate fateOf(final Case recorded) {
        final LoggedCall request = recorded.request();
        final Fate fate;
        if (request == null) {
            // A case the log holds no call for names no model, so no replay run could ever send it: it counts against.
            fate = LastDraftCases.UNKNOWN_MODEL.equals(recorded.model()) || modelId.equals(recorded.model())
                    ? Fate.NO_REQUEST
                    : Fate.OTHER_MODEL;
        } else if (!modelId.equals(recorded.model())) {
            fate = Fate.OTHER_MODEL;
        } else {
            fate = Fate.valueOf(send(request).name());
        }
        log.debug("Last-draft case segmentId={} derived={} fate={}", recorded.segmentId(), recorded.derived(), fate);
        return fate;
    }

    private Verdict send(final LoggedCall call) {
        final Result<ChatResponse> sent = model.chat(call.chatRequest().withSeed(LAST_DRAFT_SEED));
        if (sent.isErr()) {
            log.debug(
                    "Last-draft call failed code={}",
                    Objects.requireNonNull(sent.error()).code());
            return Verdict.NOT_RECOVERED;
        }
        return decide(call, Objects.requireNonNull(sent.data()).content());
    }

    /** What the production checks and acceptance rule make of a model's reply to the logged single draft. */
    static Verdict decide(final LoggedCall call, final String reply) {
        Objects.requireNonNull(call, "call");
        Objects.requireNonNull(reply, "reply");
        final EvalProject project = ReplayScoring.project(call);
        final List<BatchItem> items =
                List.of(new BatchItem(ITEM_ID, project.mask(0).maskedText()));
        final BatchReply parsed = PARSER.parse(reply, items, call.sourceLanguage(), call.targetLanguage());
        final Optional<ItemOutcome> outcome = parsed.outcome(ITEM_ID).filter(item -> item.status() == ItemStatus.OK);
        final Optional<DraftJudge.Judged> judged =
                outcome.flatMap(item -> ReplyJudge.judged(project, 0, item.target()));
        return judged.map(LastDraftReplay::verdictOf).orElse(Verdict.NOT_RECOVERED);
    }

    private static Verdict verdictOf(final DraftJudge.Judged judged) {
        if (judged.accepted()) {
            return Verdict.ACCEPTED;
        }
        return judged.outcome().restoredTarget() != null && isTranslation(judged)
                ? Verdict.KEPT
                : Verdict.NOT_RECOVERED;
    }

    private static boolean isTranslation(final DraftJudge.Judged judged) {
        final boolean hardFailed = judged.qa().hardGates().stream()
                .anyMatch(result -> !result.passed() && HARD_NOT_A_TRANSLATION.contains(result.check()));
        final boolean softFailed = judged.qa().soft().stream()
                .anyMatch(result -> isBlockingFailure(result) && SOFT_NOT_A_TRANSLATION.contains(result.check()));
        return !hardFailed && !softFailed;
    }

    private static boolean isBlockingFailure(final CheckResult result) {
        return !result.passed() && result.blocking();
    }
}
