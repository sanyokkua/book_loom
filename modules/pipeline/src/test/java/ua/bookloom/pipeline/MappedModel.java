package ua.bookloom.pipeline;

import static ua.bookloom.pipeline.ChunkRunFixtures.userMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;

/**
 * A chat model that never reports anything and translates each item of a request by a function of the request and the
 * item's source, so a test need not know in which order, or how batched, the run asks. A proofread call is answered
 * with the one reply set by {@link #proofreading}, or with no edit. Every request is recorded.
 */
final class MappedModel implements ChatModel {

    private static final Pattern ITEM = Pattern.compile("<s id=\"(\\d+)\">(.*)</s>");
    private static final Pattern SHOWN = Pattern.compile("<s id=\"1\">(.*?)</s>", Pattern.DOTALL);
    private static final String NO_EDIT = "{\"edits\":[]}";

    private final BiFunction<String, String, String> translation;
    private final List<ChatRequest> requests = new CopyOnWriteArrayList<>();
    private volatile @Nullable String proofreadReply;

    /** Translates by {@code translation}, given the request's user message and an item's source. */
    MappedModel(final BiFunction<String, String, String> translation) {
        this.translation = Objects.requireNonNull(translation, "translation");
    }

    /** Translates each source by {@code targets}, a source missing from it as itself. */
    static MappedModel of(final Map<String, String> targets) {
        return new MappedModel((user, source) -> targets.getOrDefault(source, source));
    }

    /** Answers every proofread call with {@code reply} from now on. */
    MappedModel proofreading(final String reply) {
        proofreadReply = Objects.requireNonNull(reply, "reply");
        return this;
    }

    List<ChatRequest> requests() {
        return List.copyOf(requests);
    }

    @Override
    public Result<ChatResponse> chat(final ChatRequest request) {
        requests.add(request);
        if ("proofread".equals(ScriptedChatModel.callName(request))) {
            final String reply = proofreadReply;
            return ok(reply == null ? NO_EDIT : reply);
        }
        final String user = userMessage(request);
        final Matcher items = ITEM.matcher(user);
        final List<String> entries = new ArrayList<>();
        while (items.find()) {
            entries.add("{\"id\":\"" + items.group(1) + "\",\"target\":\""
                    + translation.apply(user, unescaped(items.group(2))) + "\"}");
        }
        return ok(
                entries.isEmpty()
                        ? TranslationJobTestSupport.targetReply(translation.apply(user, unescaped(shown(user))))
                        : "{\"items\":[" + String.join(",", entries) + "]}");
    }

    private static Result<ChatResponse> ok(final String reply) {
        return Result.ok(new ChatResponse(reply, FinishReason.STOP));
    }

    private static String shown(final String user) {
        final Matcher matcher = SHOWN.matcher(user);
        return matcher.find() ? matcher.group(1) : "";
    }

    // A source is written into the request as XML text.
    private static String unescaped(final String text) {
        return text.replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
    }
}
