package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.llm.TokenUsage;

/**
 * One model call as a line of {@code calls.jsonl}: what is needed to check a later request against it and to rebuild
 * the answer. The request is kept as a digest only, so the file holds the replies' book text and nothing else.
 *
 * @param index the call's 0-based position in the run
 * @param kind the call kind's name, or null for a call with none
 * @param digest the request's SHA-256, lower-case hex
 * @param json the whole line
 */
record RecordedCall(int index, @Nullable String kind, String digest, JsonNode json) {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Rejects a missing part. */
    RecordedCall {
        Objects.requireNonNull(digest, "digest");
        Objects.requireNonNull(json, "json");
    }

    /** The digest of a request: every field the request record carries, which holds nothing of one run's own. */
    static String digest(final ChatRequest request) {
        try {
            final byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(request.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is part of every JDK", e);
        }
    }

    /** The line for one answered or failed call. */
    static RecordedCall of(final int index, final ChatRequest request, final Result<ChatResponse> result) {
        final ObjectNode node = MAPPER.createObjectNode();
        final String kind =
                request.callKind() == null ? null : request.callKind().name();
        final String digest = digest(request);
        node.put("index", index);
        node.put("kind", kind);
        node.put("digest", digest);
        final ChatResponse response = result.data();
        if (response != null) {
            node.put("content", response.content());
            node.put("finish", response.finishReason().name());
            node.set("usage", usage(response.usage()));
        } else {
            node.set("error", error(Objects.requireNonNull(result.error(), "error")));
        }
        return new RecordedCall(index, kind, digest, node);
    }

    /** Reads one line back. */
    static RecordedCall parse(final String line) {
        try {
            final JsonNode node = MAPPER.readTree(line);
            return new RecordedCall(
                    node.get("index").asInt(),
                    node.get("kind").isNull() ? null : node.get("kind").asText(),
                    node.get("digest").asText(),
                    node);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The line's text, on one line. */
    String line() {
        return json.toString();
    }

    /** The recorded answer as the model gave it. */
    Result<ChatResponse> result() {
        final JsonNode error = json.get("error");
        if (error != null) {
            return Result.err(appError(error));
        }
        return Result.ok(new ChatResponse(
                json.get("content").asText(),
                FinishReason.valueOf(json.get("finish").asText()),
                usageOf(json.get("usage"))));
    }

    private static ObjectNode usage(@Nullable final TokenUsage usage) {
        if (usage == null) {
            return MAPPER.createObjectNode();
        }
        final ObjectNode node = MAPPER.createObjectNode();
        node.put("prompt", usage.prompt());
        node.put("completion", usage.completion());
        node.put("generationNanos", nanos(usage.generation()));
        node.put("promptEvalNanos", nanos(usage.promptEval()));
        node.put("cachedPrompt", usage.cachedPrompt());
        node.put("loadNanos", nanos(usage.load()));
        return node;
    }

    private static @Nullable TokenUsage usageOf(final JsonNode node) {
        if (node.isEmpty()) {
            return null;
        }
        return new TokenUsage(
                integer(node, "prompt"),
                integer(node, "completion"),
                duration(node, "generationNanos"),
                duration(node, "promptEvalNanos"),
                integer(node, "cachedPrompt"),
                duration(node, "loadNanos"));
    }

    private static ObjectNode error(final AppError error) {
        final ObjectNode node = MAPPER.createObjectNode();
        node.put("code", error.code().name());
        node.put("title", error.title());
        node.put("message", error.message());
        node.put("details", error.details());
        node.put("retryable", error.retryable());
        return node;
    }

    private static AppError appError(final JsonNode node) {
        final ErrorCode code = ErrorCode.valueOf(node.get("code").asText());
        return new AppError(
                code,
                node.get("title").asText(),
                node.get("message").asText(),
                node.get("details").isNull() ? null : node.get("details").asText(),
                code.isRetryable(),
                null);
    }

    private static @Nullable Long nanos(@Nullable final Duration duration) {
        return duration == null ? null : duration.toNanos();
    }

    private static @Nullable Integer integer(final JsonNode node, final String field) {
        return node.get(field).isNull() ? null : node.get(field).asInt();
    }

    private static @Nullable Duration duration(final JsonNode node, final String field) {
        return node.get(field).isNull()
                ? null
                : Duration.ofNanos(node.get(field).asLong());
    }
}
