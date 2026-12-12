package ua.bookloom.llm.http;

import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.FailureReason;
import ua.bookloom.api.SafeDetails;
import ua.bookloom.api.llm.ProviderConfig;

/**
 * The failure of a chat reply that arrived but cannot be read: an empty body, JSON that is not the dialect's reply, or
 * a reply with no message. The server answered, so it is the AI program's fault ({@link ErrorCode#upstream}, retried
 * and waited out like an HTTP 5xx), never an unexpected fault of BookLoom's and never "cannot reach".
 *
 * <p>What was wrong is told from a short fixed list, decided from the reply's shape only (owner decision
 * 2026-12-11), so the person learns whether the model, a proxy or the reply's form failed without seeing its text.
 */
@Slf4j
// Checkstyle parses source text before Lombok runs, so it cannot see the private constructor (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UnreadableReply {

    private static final String START = "The AI program answered, but its reply could not be read: ";
    private static final String HINT = ". Try again, or choose another model in Settings › Providers.";

    /** What was wrong with a reply that cannot be read, each with the words a person reads in English. */
    public enum Why {
        /** The body was empty. */
        EMPTY(FailureReason.EMPTY_REPLY, "the reply was empty"),
        /** The body was not JSON, most often a proxy's or a gateway's HTML page. */
        NOT_JSON(FailureReason.NOT_JSON, "the reply was not JSON — often a proxy or gateway page"),
        /** JSON with no choice (OpenAI) or no message (Ollama). */
        NO_CHOICES(FailureReason.NO_CHOICES, "the reply had no answer in it"),
        /** A choice with no message, or a message with no text and nothing else. */
        NO_MESSAGE(FailureReason.NO_MESSAGE, "the answer had no message"),
        /** A message with no text but tool calls. */
        TOOL_CALL(FailureReason.TOOL_CALL, "the model answered with a tool call instead of text"),
        /** A message with no text but a refusal. */
        REFUSAL(FailureReason.REFUSAL, "the model refused the request"),
        /** The text came in another JSON type than the dialect's string, such as a list of parts. */
        UNEXPECTED_FORM(FailureReason.UNEXPECTED_FORM, "the text came in an unexpected form");

        private final FailureReason reason;
        private final String words;

        Why(final FailureReason reason, final String words) {
            this.reason = reason;
            this.words = words;
        }

        /**
         * The reason a body that could not be parsed is read with: JSON whose fields have another type than the
         * dialect's is an unexpected form, anything else is not JSON.
         *
         * @param failure the parse failure, its cause chain searched for Jackson's type mismatch
         * @return never null
         */
        public static Why ofParseFailure(final Throwable failure) {
            Objects.requireNonNull(failure, "failure");
            for (@Nullable Throwable found = failure; found != null; found = found.getCause()) {
                if (found instanceof MismatchedInputException) {
                    return UNEXPECTED_FORM;
                }
            }
            return NOT_JSON;
        }
    }

    /**
     * The typed failure, logged once at WARN with its reason and the failure's type and never the body.
     *
     * @param config the provider that answered
     * @param modelId the model asked, or {@code null} when none was
     * @param why what was wrong with the reply
     * @param cause the parse failure, or {@code null} when the reply parsed but held no readable text
     * @return the {@code upstream} error with the reason, the endpoint and the model as its safe details
     */
    public static AppError error(
            final ProviderConfig config,
            final @Nullable String modelId,
            final Why why,
            final @Nullable Throwable cause) {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(why, "why");
        log.warn(
                "Chat reply unreadable reason={} provider={} host={} modelPresent={} failureType={} code={}",
                why.reason.token(),
                config.id(),
                config.baseUrl().getHost(),
                modelId != null,
                cause == null ? "none" : cause.getClass().getSimpleName(),
                ErrorCode.upstream);
        final SafeDetails details = SafeDetails.empty().withReason(why.reason).withEndpoint(config.baseUrl());
        return AppError.of(
                ErrorCode.upstream,
                "The reply could not be read",
                START + why.words + HINT,
                (modelId == null ? details : details.withModelName(modelId)).render(),
                cause);
    }
}
