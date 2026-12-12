package ua.bookloom.pipeline;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.pipeline.prompt.CallDescriptor;
import ua.bookloom.pipeline.prompt.ChatRequests;
import ua.bookloom.pipeline.prompt.DraftStep;

/**
 * The requests of a segment's draft — the first draft, its format re-ask and its one repair — built in one place. A
 * request is the one the step sends before the run's seam sizes it to the window.
 */
@Slf4j
final class DraftRequests {

    /** How many times the first cap the one more ask of a draft cut off by length may write. */
    private static final int CUT_RETRY_CAP_FACTOR = 2;

    private final DraftPrompts prompts;

    DraftRequests(final DraftPrompts prompts) {
        this.prompts = prompts;
    }

    /**
     * The defects a repair names, one {@code kind (severity): explanation} line each; the explanation quotes the span.
     *
     * @param defects the non-null findings
     * @return the lines joined by newlines; empty when there is none
     */
    static String defectLines(final List<QaFinding> defects) {
        return defects.stream()
                .map(finding -> finding.kind() + " (" + finding.severity() + "): " + finding.note())
                .collect(Collectors.joining("\n"));
    }

    ChatRequest build(
            final DraftAttempt attempt, final DraftStep step, final String rejected, final String diagnostic) {
        Objects.requireNonNull(attempt, "attempt");
        final ChatRequest built = prompts.build(attempt, step, rejected, diagnostic);
        final ChatRequest request = seeded(attempt, step, built);
        log.debug(
                "Built chat request segmentId={} step={} maskedLength={} messageCount={} expectedTokens={}"
                        + " capTokens={}",
                attempt.segment().id(),
                step,
                attempt.shownText().length(),
                request.messages().size(),
                request.expectedOutputTokens() == null ? "none" : request.expectedOutputTokens(),
                request.maxOutputTokens() == null ? "none" : request.maxOutputTokens());
        return request;
    }

    // A repair is sent with the retry seed; a draft with a seed of its own (a last draft) sends it on its first ask.
    private static ChatRequest seeded(final DraftAttempt attempt, final DraftStep step, final ChatRequest built) {
        final Integer own = attempt.seed();
        if (step == DraftStep.REPAIR) {
            log.debug("Seed segmentId={} step={} seed=retry", attempt.segment().id(), step);
            return built.withSeed(ChatRequests.RETRY_SEED);
        }
        if (own == null || step != DraftStep.DRAFT) {
            log.debug(
                    "Seed segmentId={} step={} seed=as-built", attempt.segment().id(), step);
            return built;
        }
        log.debug("Seed segmentId={} step={} seed=own:{}", attempt.segment().id(), step, own);
        return built.withSeed(own);
    }

    /**
     * The request of a draft's later ask: the one more ask of a draft cut off by length carries the retry seed and twice
     * the cap (the call seam then limits any cap to half the window), and an ask after an echoed reply the retry seed.
     * A cut batch piece ({@code PieceDrafter}) gets no such retry, as it is not a single draft.
     *
     * @param built the request as first built
     * @param step the step it is sent as
     * @param sent what was already asked of the draft
     * @return the request to send
     */
    static ChatRequest retried(final ChatRequest built, final DraftStep step, final DraftReplies.Sent sent) {
        if (sent.cutRetried() && step == DraftStep.DRAFT) {
            final ChatRequest retry = built.forRetry(ChatRequests.RETRY_SEED, doubled(built.maxOutputTokens()));
            log.debug("Cut draft sent again seed={} cap={}", retry.seed(), retry.maxOutputTokens());
            return retry;
        }
        return sent.echoAsked() ? built.withSeed(ChatRequests.RETRY_SEED) : built;
    }

    private static @Nullable Integer doubled(@Nullable final Integer cap) {
        return cap == null ? null : cap * CUT_RETRY_CAP_FACTOR;
    }

    /** What the shown call of a draft step names besides its request, built from the same values. */
    CallDescriptor descriptor(
            final DraftAttempt attempt, final DraftStep step, final String rejected, final String diagnostic) {
        return prompts.descriptor(Objects.requireNonNull(attempt, "attempt"), step, rejected, diagnostic);
    }
}
