package ua.bookloom.pipeline.eval;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.ChatRole;
import ua.bookloom.api.llm.ReasoningLevel;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.prompt.PromptName;

/**
 * The panel's control arm: the same model asked the way a person would in a chat window, with no brief, no glossary,
 * no context and no checks, so the panel shows whether the app's rules and context help at all. A failed or empty
 * answer is asked again, because a paragraph left out would hide a hard case from the comparison.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PlainAsk {

    static final int ATTEMPTS = 3;

    /**
     * The one-message ask for a paragraph.
     *
     * @param sourceTag the source language tag
     * @param targetTag the target language tag
     * @param masked the paragraph's masked text; its placeholder tokens are dropped
     * @return a user-only request at the draft's temperature, with no response format
     */
    static ChatRequest request(final String sourceTag, final String targetTag, final String masked) {
        Objects.requireNonNull(sourceTag, "sourceTag");
        Objects.requireNonNull(targetTag, "targetTag");
        log.debug("plain request source={} target={} maskedLength={}", sourceTag, targetTag, masked.length());
        final String text = "Translate the following text from " + name(sourceTag) + " into " + name(targetTag)
                + ". Reply with the translation only.\n\n" + DisplayText.of(masked);
        return new ChatRequest(
                List.of(new ChatMessage(ChatRole.USER, text)),
                PromptName.TRANSLATE.temperature(false),
                null,
                ReasoningLevel.OFF,
                null,
                null,
                null,
                null,
                CallKind.DRAFT);
    }

    /**
     * Asks up to {@link #ATTEMPTS} times for a non-blank reply.
     *
     * @param model the non-null model
     * @param segmentId the sampled segment's id, for the log
     * @param request the non-null ask from {@link #request}
     * @return the first non-blank reply, else the last failure; a blank reply is an internal error
     */
    static Result<String> ask(final ChatModel model, final String segmentId, final ChatRequest request) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(request, "request");
        log.debug("plain ask id={} attempts<={}", segmentId, ATTEMPTS);
        Result<String> last = Result.err(AppError.of(ErrorCode.internal, "No attempt", "no attempt was made"));
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            last = attempt(model, request);
            if (last.isOk()) {
                log.trace("plain ask id={} reply={}", segmentId, last.data());
                return last;
            }
            log.warn("plain ask failed id={} attempt={} code={}", segmentId, attempt, codeOf(last.error()));
        }
        return last;
    }

    private static Result<String> attempt(final ChatModel model, final ChatRequest request) {
        final Result<ChatResponse> answer = model.chat(request);
        if (answer.isErr()) {
            return Result.err(Objects.requireNonNull(answer.error(), "error"));
        }
        final String reply = Objects.requireNonNull(answer.data(), "response").content();
        return reply.isBlank()
                ? Result.err(AppError.of(ErrorCode.internal, "Blank reply", "blank reply"))
                : Result.ok(reply);
    }

    private static String codeOf(@Nullable final AppError error) {
        return error == null ? "none" : error.code().name();
    }

    private static String name(final String tag) {
        return Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH);
    }
}
