package ua.bookloom.pipeline.proofread;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.pipeline.CallItem;
import ua.bookloom.api.pipeline.CallItemStatus;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.context.BookMap;
import ua.bookloom.pipeline.context.ContextBuilder;
import ua.bookloom.pipeline.context.Focus;
import ua.bookloom.pipeline.context.FocusItem;
import ua.bookloom.pipeline.context.TranslatePlanner;
import ua.bookloom.pipeline.context.Window;
import ua.bookloom.pipeline.context.WindowPair;
import ua.bookloom.pipeline.prompt.CallDescriptor;
import ua.bookloom.pipeline.prompt.ChatRequests;
import ua.bookloom.pipeline.prompt.JsonReplies;
import ua.bookloom.pipeline.prompt.ModelCalls;
import ua.bookloom.pipeline.prompt.OutputLimit;
import ua.bookloom.pipeline.prompt.PromptName;
import ua.bookloom.pipeline.prompt.StepAnnouncer;

/**
 * One proofread window's call (design D15 "Call", "Reply"): planned on the run's TRANSLATE frame, so its system part is
 * the drafts' byte for byte, with the window's map items, its read-only neighbours and each focus item's source,
 * current text and reasons; sent to the run's own model through the run's one call seam. The reply is a list of edits
 * (design D11), {@code {"edits":[{"id","find","replace"}]}}: an edit of an id outside the focus is dropped, a focus id
 * no edit names is unchanged, and a reply with no edit list is unreadable. Whether an edit applies is {@link #applied}.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
public final class ProofreadCall {

    private static final String EDITS = "edits";
    private static final String ID = "id";
    private static final String FIND = "find";
    private static final String REPLACE = "replace";
    private static final String ARROW = " → ";

    private final TranslatePlanner planner;
    private final ModelCalls calls;
    private final ObjectMapper mapper;

    /**
     * The texts a window shows, by segment id, its neighbours' included.
     *
     * @param sources each segment's masked source
     * @param currents each segment's decided text, document tokens in place
     */
    public record Texts(Map<String, String> sources, Map<String, String> currents) {

        /** Copies the maps. */
        public Texts {
            sources = Map.copyOf(Objects.requireNonNull(sources, "sources"));
            currents = Map.copyOf(Objects.requireNonNull(currents, "currents"));
        }

        String source(final String id) {
            return Objects.requireNonNull(sources.get(id), () -> "no source for " + id);
        }

        String current(final String id) {
            return Objects.requireNonNull(currents.get(id), () -> "no text for " + id);
        }
    }

    /**
     * What a window's reply said.
     *
     * @param readIds the focus segments the call read, in reading order: the whole focus unless the budgets cut it
     * @param edits each focus id's edits in reply order, an edit being the words to find and the words to put in; a
     *     focus id with no edit is absent
     * @param readable whether the reply could be read at all; an unreadable one changes nothing and stores no verdict
     */
    public record Answer(List<String> readIds, Map<String, List<Map.Entry<String, String>>> edits, boolean readable) {

        /** Copies the parts, keeping the reply's order of ids. */
        public Answer {
            readIds = List.copyOf(Objects.requireNonNull(readIds, "readIds"));
            final Map<String, List<Map.Entry<String, String>>> copied = new LinkedHashMap<>();
            Objects.requireNonNull(edits, "edits").forEach((id, list) -> copied.put(id, List.copyOf(list)));
            edits = Collections.unmodifiableMap(copied);
        }
    }

    /**
     * Binds the call to one run.
     *
     * @param planner the non-null planner bound to the run's frame and model
     * @param calls the non-null seam every call of the run goes through
     * @param mapper the non-null JSON reader
     */
    public ProofreadCall(final TranslatePlanner planner, final ModelCalls calls, final ObjectMapper mapper) {
        this.planner = Objects.requireNonNull(planner, "planner");
        this.calls = Objects.requireNonNull(calls, "calls");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    /**
     * One window's call as planned, before it is sent: what the context builder fitted and which focus items it kept.
     *
     * @param window the window
     * @param fitted the fitted plan
     */
    public record Planned(ProofreadWindow window, ContextBuilder.FittedPlan fitted) {

        /** Rejects a missing part. */
        public Planned {
            Objects.requireNonNull(window, "window");
            Objects.requireNonNull(fitted, "fitted");
        }

        /** {@return the focus segments the call reads, in reading order: the whole focus unless the budgets cut it} */
        List<String> readIds() {
            return window.focusIds().subList(0, fitted.keptItems());
        }
    }

    /** {@return the announcer of the run's steps, which a window's step is announced through} */
    StepAnnouncer steps() {
        return calls.steps();
    }

    /**
     * Reads one window: plans it and sends it.
     *
     * @param window the non-null window
     * @param texts the non-null texts of the window's segments
     * @param map the non-null book map as it stands now
     * @return the answer, or the plan's or the call's error, which the caller routes like a draft's
     */
    public Result<Answer> read(final ProofreadWindow window, final Texts texts, final BookMap map) {
        return plan(window, texts, map).flatMap(planned -> send(planned, texts));
    }

    /**
     * Plans one window's call with no model call.
     *
     * @param window the non-null window
     * @param texts the non-null texts of the window's segments
     * @param map the non-null book map as it stands now
     * @return the planned call, or the plan's error
     */
    public Result<Planned> plan(final ProofreadWindow window, final Texts texts, final BookMap map) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(texts, "texts");
        Objects.requireNonNull(map, "map");
        log.debug(
                "Proofread call planned window={} focus={} before={} after={}",
                window.label(),
                window.focusIds().size(),
                window.beforeId() != null,
                window.afterId() != null);
        return planner.planProofread(contextWindow(window, texts), map).map(fitted -> new Planned(window, fitted));
    }

    /**
     * Sends a planned window's call.
     *
     * @param planned the non-null planned call
     * @param texts the non-null texts it was planned with
     * @return the answer, or the call's error
     */
    public Result<Answer> send(final Planned planned, final Texts texts) {
        Objects.requireNonNull(planned, "planned");
        Objects.requireNonNull(texts, "texts");
        final List<String> readIds = planned.readIds();
        final String target = Objects.requireNonNull(planner.frame().brief().targetLanguage(), "targetLanguage");
        final OutputLimit limit = OutputLimit.forBatch(
                readIds.stream().map(texts::source).toList(),
                planner.frame().brief().sourceLanguage(),
                target);
        final ChatRequest request =
                ChatRequests.build(PromptName.PROOFREAD, planned.fitted().plan(), limit, false);
        if (log.isTraceEnabled()) {
            log.trace("Proofread prompt ids={} messages={}", readIds, request.messages());
        }
        return calls.callAbout(CallKind.PROOFREAD, readIds, request, descriptor(planned, texts))
                .map(response -> answer(readIds, response));
    }

    // Shown like a draft, so "All calls…" lists a Continue that only proofreads: each focus item's source and text.
    private static CallDescriptor descriptor(final Planned planned, final Texts texts) {
        final List<String> readIds = planned.readIds();
        return new CallDescriptor(
                PromptName.PROOFREAD.resourceBaseName(),
                null,
                readIds.stream().map(id -> DisplayText.of(texts.source(id))).toList(),
                planned.fitted().plan()::sections,
                readIds.stream().map(id -> DisplayText.of(texts.current(id))).toList());
    }

    private Answer answer(final List<String> readIds, final ChatResponse response) {
        log.trace("Proofread reply ids={} reply={}", readIds, response.content());
        final JsonNode edits = JsonReplies.tolerant(mapper, response.content())
                .map(root -> root.path(EDITS))
                .orElse(MissingNode.getInstance());
        if (!edits.isArray()) {
            log.warn("Proofread reply unreadable ids={}: no edit list; the window changes nothing", readIds);
            return new Answer(readIds, Map.of(), false);
        }
        final Map<String, List<Map.Entry<String, String>>> byId = new LinkedHashMap<>();
        edits.forEach(edit -> edit(edit, readIds)
                .ifPresent(kept -> byId.computeIfAbsent(edit.path(ID).asText(), id -> new ArrayList<>())
                        .add(kept)));
        log.debug(
                "Proofread reply ids={} edits={} read={} segments={}",
                readIds.size(),
                edits.size(),
                byId.values().stream().mapToInt(List::size).sum(),
                byId.size());
        calls.read(shown(byId));
        return new Answer(readIds, byId, true);
    }

    // An edit counts only for a focus id the call read and with text in both of its words; the rest is applied's.
    private static Optional<Map.Entry<String, String>> edit(final JsonNode edit, final List<String> readIds) {
        final String id = edit.path(ID).asText("");
        final JsonNode find = edit.path(FIND);
        final JsonNode replace = edit.path(REPLACE);
        if (!readIds.contains(id) || !find.isTextual() || !replace.isTextual()) {
            log.debug("Proofread edit dropped id={}: not a focus id or no text", id);
            return Optional.empty();
        }
        return Optional.of(Map.entry(find.asText(), replace.asText()));
    }

    // Each edited segment's edits as All calls… shows them, one line per edit.
    private static List<CallItem> shown(final Map<String, List<Map.Entry<String, String>>> byId) {
        return byId.entrySet().stream()
                .map(edited -> new CallItem(
                        edited.getKey(),
                        edited.getKey(),
                        edited.getValue().stream()
                                .map(edit -> DisplayText.of(edit.getKey()) + ARROW + DisplayText.of(edit.getValue()))
                                .collect(Collectors.joining("\n")),
                        CallItemStatus.OK,
                        List.of()))
                .toList();
    }

    /**
     * One edit applied to a text: matching is exact and case-sensitive, and an edit whose words do not stand in the
     * text exactly once, counted with overlaps, cannot say where it belongs.
     *
     * @param current the non-null text the edit is applied to
     * @param find the non-null words to replace
     * @param replace the non-null words to put in their place; empty deletes them
     * @return the text with the words replaced, or empty if {@code find} is empty, equals {@code replace}, is absent
     *     or occurs more than once
     */
    static Optional<String> applied(final String current, final String find, final String replace) {
        final int at = current.indexOf(find);
        final String refused;
        if (find.isEmpty()) {
            refused = "empty";
        } else if (find.equals(replace)) {
            refused = "no change";
        } else if (at < 0) {
            refused = "absent";
        } else if (current.indexOf(find, at + 1) >= 0) {
            refused = "more than once";
        } else {
            log.debug(
                    "Proofread edit applied at={} findLength={} replaceLength={}", at, find.length(), replace.length());
            return Optional.of(current.substring(0, at) + replace + current.substring(at + find.length()));
        }
        log.debug(
                "Proofread edit not applied: {} findLength={} replaceLength={} textLength={}",
                refused,
                find.length(),
                replace.length(),
                current.length());
        log.trace("Proofread edit not applied: {} find={} replace={}", refused, find, replace);
        return Optional.empty();
    }

    /** {@return the window as the context builder reads it: the neighbour before as a pair, the focus, the next one} */
    static Window contextWindow(final ProofreadWindow window, final Texts texts) {
        final List<FocusItem> items = new ArrayList<>();
        window.focusIds().forEach(id -> items.add(new FocusItem(id, texts.source(id), texts.current(id))));
        final @Nullable String before = window.beforeId();
        final List<WindowPair> previous = before == null
                ? List.of()
                : List.of(new WindowPair(before, texts.source(before), texts.current(before)));
        final @Nullable String after = window.afterId();
        return new Window(
                previous,
                new Focus(items, window.reasons()),
                after == null ? null : texts.source(after),
                after == null ? null : texts.current(after));
    }
}
