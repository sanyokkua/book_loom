package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.pipeline.ControlCharacterMapper;
import ua.bookloom.pipeline.ControlCharacters;
import ua.bookloom.pipeline.prompt.JsonReplies;
import ua.bookloom.pipeline.prompt.ParsedReply;
import ua.bookloom.pipeline.prompt.ParsedReply.ReplyKind;

/**
 * Reads a reply in the retired single-object shape {@code {"target":"…"}}, which the recorded eval corpora and the
 * eval harness still hold; a run reads its replies as a batch of one instead. Closers after the object are cut, as the
 * retired reader cut them.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TargetReplies {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TARGET = "target";
    // A model that closes the object and then its imagined wrapper leaves only quotes, braces and brackets behind it.
    private static final Pattern TRAILING_CLOSERS = Pattern.compile("[\\s\\]}\"]*");

    /** The reply's target, its quote and dash codes mapped to marks, or an invalid reply when it is outside the shape. */
    static ParsedReply parse(final String reply, final String source) {
        final Optional<String> target = target(reply);
        if (target.isEmpty()) {
            return new ParsedReply(ReplyKind.INVALID_STRUCTURED, "", "was not one JSON object with a target");
        }
        final Optional<String> mapped = ControlCharacters.addsControl(source, target.get())
                ? ControlCharacterMapper.map(source, target.get(), null)
                : target;
        return mapped.map(text -> new ParsedReply(ReplyKind.STRUCTURED, text, ""))
                .orElseGet(() ->
                        new ParsedReply(ReplyKind.INVALID_STRUCTURED, "", ParsedReply.CONTROL_CHARACTERS_DIAGNOSTIC));
    }

    /** The reply's target as {@link #parse} reads it, or empty when it is outside the shape. */
    static Optional<String> target(final String reply, final String source) {
        final ParsedReply parsed = parse(reply, source);
        return parsed.kind() == ReplyKind.STRUCTURED ? Optional.of(parsed.translation()) : Optional.empty();
    }

    private static Optional<String> target(final String reply) {
        return object(reply).or(() -> withoutTrailingClosers(reply).flatMap(TargetReplies::object));
    }

    private static Optional<String> withoutTrailingClosers(final String reply) {
        final OptionalInt end = JsonReplies.firstObjectEnd(reply);
        if (end.isEmpty() || !reply.stripLeading().startsWith("{")) {
            return Optional.empty();
        }
        final String rest = reply.substring(end.getAsInt());
        return rest.isBlank() || !TRAILING_CLOSERS.matcher(rest).matches()
                ? Optional.empty()
                : Optional.of(reply.substring(0, end.getAsInt()));
    }

    private static Optional<String> object(final String reply) {
        try {
            final JsonNode root = MAPPER.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(reply);
            final boolean valid = root != null
                    && root.isObject()
                    && root.size() == 1
                    && root.path(TARGET).isTextual()
                    && !root.path(TARGET).textValue().isBlank();
            return valid ? Optional.of(root.path(TARGET).textValue()) : Optional.empty();
        } catch (JsonProcessingException _) {
            return Optional.empty();
        }
    }
}
