package ua.bookloom.llm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;
import ua.bookloom.llm.http.Present;

/**
 * The reply fields consumed from an Ollama-native chat response.
 *
 * @param model nullable because provider replies may omit metadata
 * @param message nullable because unsuccessful or partial replies may omit generated content
 * @param doneReason nullable because providers may omit a finish reason
 * @param promptEvalCount nullable because providers may omit the prompt token count
 * @param evalCount nullable because providers may omit the completion token count
 * @param evalDuration nullable generation time in nanoseconds, because providers may omit it
 * @param promptEvalDuration nullable time spent evaluating the prompt in nanoseconds, because providers may omit it
 * @param promptEvalCachedCount nullable count of prompt tokens the server served from its prompt cache; on MLX
 *     runners {@code prompt_eval_count} already includes them while {@code prompt_eval_duration} covers only the rest
 * @param loadDuration nullable time in nanoseconds the server spent loading the model before it answered, because
 *     providers may omit it
 * @param error nullable; the failure a provider reports in place of a reply, which a stream may send after it began
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OllamaChatResponse(
        @JsonProperty("model") @Nullable String model,
        @JsonProperty("message") @Nullable Message message,
        @JsonProperty("done_reason") @Nullable String doneReason,
        @JsonProperty("prompt_eval_count") @Nullable Integer promptEvalCount,
        @JsonProperty("eval_count") @Nullable Integer evalCount,
        @JsonProperty("eval_duration") @Nullable Long evalDuration,
        @JsonProperty("prompt_eval_duration") @Nullable Long promptEvalDuration,
        @JsonProperty("prompt_eval_cached_count") @Nullable Integer promptEvalCachedCount,
        @JsonProperty("load_duration") @Nullable Long loadDuration,
        @JsonProperty("error") @Nullable String error) {

    /**
     * The generated content returned by Ollama.
     *
     * @param content nullable because malformed or partial replies may omit generated text
     * @param thinking a thinking model's reasoning, kept apart from the text; read only to tell a reply whose cap the
     *     reasoning used up, never part of the answer; nullable because most replies carry none
     * @param toolCalls the tool calls a model made instead of writing text; read only for whether any is there, to
     *     say why a reply holds no text, never their content
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Message(
            @JsonProperty("content") @Nullable String content,
            @JsonProperty("thinking") @Nullable String thinking,
            @JsonProperty("tool_calls") @Nullable JsonNode toolCalls) {

        /** A message with text and no reasoning. */
        public Message(final @Nullable String content) {
            this(content, null, null);
        }

        /**
         * Whether the model made a tool call in place of text.
         *
         * @return {@code true} if the tool calls field holds anything, {@code false} otherwise
         */
        public boolean hasToolCalls() {
            return Present.in(toolCalls);
        }
    }
}
