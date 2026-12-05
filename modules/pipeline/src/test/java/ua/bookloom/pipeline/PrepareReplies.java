package ua.bookloom.pipeline;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ua.bookloom.api.pipeline.CallKind;

/**
 * A scripted provider for a run that prepares with the model: it tells each request's kind by the first words of its
 * prompt file and answers the brief calls with a fantasy book in an informal register told in the first person, the
 * names calls with a name for every candidate but the words it calls no name, a rendering for every name it was told
 * of, and any other request as a draft. Each answer is built from the request's own data part, so a quote it gives is
 * one the book really holds.
 *
 * @param notNames the candidates the review and the reading call no name
 * @param renderings the rendering each listed name is given, as {@code term=target} pairs
 * @param draft the target every draft answers
 */
public record PrepareReplies(Set<String> notNames, List<String> renderings, String draft) {

    /**
     * An invented book told in the first person: a man, {@code Brann}, named mid-sentence in every paragraph, and a
     * word, {@code Perhaps}, that opens a sentence in every paragraph and names nothing.
     */
    public static final String BOOK = String.join(
            "\n\n",
            "I met Brann at the gate of the mill. Perhaps he had waited there all night.",
            "I gave Brann the lamp and the old map. Perhaps the road was still open.",
            "We walked with Brann along the river. Perhaps the rain would stop by noon.",
            "I asked Brann about the bridge. Perhaps he knew a safer path.",
            "At dusk I left Brann by the fire. Perhaps I should have stayed with him.",
            "I heard Brann sing in the dark. Perhaps he was not afraid at all.");

    /** The rendering of {@code Brann} the names step suggests. */
    public static final String BRANN_TARGET = "Бранн";

    /** The draft the run's translate calls answer. */
    public static final String DRAFT = "Я зустрів його біля воріт млина.";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern REVIEW_LINE = Pattern.compile("(?m)^- (.+?) — \\d+×");
    private static final Pattern SUGGEST_LINE = Pattern.compile("(?m)^- (.+?) — ");
    private static final Pattern READING_WINDOW = Pattern.compile("(?m)^\\[(\\d{1,6})] ");
    private static final Pattern MARKED = Pattern.compile("\\[\\[(.+?)]]");
    private static final String PASSAGE_START = "Read this one passage on its own:\n";
    private static final Pattern PASSAGE_LABEL = Pattern.compile("^Passage \\d+: ");
    private static final int QUOTE_WORDS = 5;

    /** What a request asks for, told by the first words of its prompt file. */
    public enum Ask {
        /** {@code book-knowledge.user.prompt}. */
        BOOK_KNOWLEDGE("Say what you know of one published book", CallKind.BOOK_KNOWLEDGE),
        /** {@code brief-suggestion.user.prompt}. */
        BRIEF_SUGGESTION("Read one passage of the book", CallKind.BRIEF_SUGGESTION),
        /** {@code brief-synthesis.user.prompt}. */
        BRIEF_SYNTHESIS("Decide five fields of the translation brief", CallKind.BRIEF_SYNTHESIS),
        /** {@code review-terms.user.prompt}. */
        REVIEW_TERMS("Review the name list of the translation", CallKind.REVIEW_TERMS),
        /** {@code term-reading.user.prompt}. */
        TERM_READING("Read how the book uses one name", CallKind.TERM_READING),
        /** {@code name-knowledge.user.prompt}. */
        NAME_KNOWLEDGE("Give your best guess about bare names", CallKind.NAME_KNOWLEDGE),
        /** {@code suggest-targets.user.prompt}. */
        SUGGEST_TARGETS("Suggest how each listed name or term of the book is written", CallKind.SUGGEST_TARGETS),
        /** {@code prescan.user.prompt}, which a run must never send. */
        PRESCAN("Extract a name and terminology list", CallKind.PRESCAN),
        /** The proofread prompt. */
        PROOFREAD("When no item needs a change", CallKind.PROOFREAD),
        /** Anything else: a translate-family call. */
        DRAFT("", CallKind.DRAFT);

        private final String marker;
        private final CallKind kind;

        Ask(final String marker, final CallKind kind) {
            this.marker = marker;
            this.kind = kind;
        }

        /** The kind of call this ask is. */
        public CallKind kind() {
            return kind;
        }

        /** The ask of a request whose user message is {@code user}. */
        public static Ask of(final String user) {
            return Arrays.stream(values())
                    .filter(ask -> !ask.marker.isEmpty() && user.contains(ask.marker))
                    .findFirst()
                    .orElse(DRAFT);
        }
    }

    /** Copies the lists. */
    public PrepareReplies {
        notNames = Set.copyOf(Objects.requireNonNull(notNames, "notNames"));
        renderings = List.copyOf(Objects.requireNonNull(renderings, "renderings"));
        Objects.requireNonNull(draft, "draft");
    }

    /** The replies of the invented book: {@code Perhaps} is no name and {@code Brann} is rendered. */
    public static PrepareReplies forBook() {
        return new PrepareReplies(Set.of("Perhaps"), List.of("Brann=" + BRANN_TARGET), DRAFT);
    }

    /** The last message of a chat request body, the same field in both dialects. */
    public static String lastMessage(final String body) {
        try {
            final JsonNode messages = MAPPER.readTree(body).path("messages");
            return messages.path(messages.size() - 1).path("content").asText();
        } catch (JsonProcessingException cause) {
            throw new AssertionError("could not read request body", cause);
        }
    }

    /** The first message of a chat request body: the system message of a draft. */
    public static String firstMessage(final String body) {
        try {
            return MAPPER.readTree(body)
                    .path("messages")
                    .path(0)
                    .path("content")
                    .asText();
        } catch (JsonProcessingException cause) {
            throw new AssertionError("could not read request body", cause);
        }
    }

    /** Answers a request body as the provider would, in content only. */
    public String answerBody(final String body) {
        return answer(lastMessage(body));
    }

    /** Answers a request by its user message. */
    public String answer(final String user) {
        final String data = AnalysisData.of(user);
        return switch (Ask.of(user)) {
            case BOOK_KNOWLEDGE ->
                "{\"known\":false,\"title\":\"\",\"author\":\"\",\"year\":0,\"genre\":\"\",\"audience\":\"\","
                        + "\"era\":\"\",\"narration\":\"\",\"summary\":\"\",\"confidence\":0.0}";
            case BRIEF_SUGGESTION -> windowReply(user);
            case BRIEF_SYNTHESIS -> SYNTHESIS;
            case REVIEW_TERMS -> reviewReply(data);
            case TERM_READING -> readingReply(data);
            case NAME_KNOWLEDGE -> "{\"items\":[]}";
            case SUGGEST_TARGETS -> suggestReply(data);
            case PRESCAN -> "{\"terms\":[]}";
            case PROOFREAD -> "{\"edits\":[]}";
            case DRAFT -> TestReplies.targetReply(draft);
        };
    }

    // Genre, audience and the casual register on the first passage; a voice and a narrator's gender no passage shows,
    // so
    // both stay the model's guess.
    private static final String SYNTHESIS = "{\"genre\":{\"basis\":{\"knowledge\":false,\"passages\":[1]},"
            + "\"value\":\"Fantasy\"},\"audience\":{\"basis\":{\"knowledge\":false,\"passages\":[1]},"
            + "\"value\":\"adult\"},\"voice\":{\"basis\":{\"knowledge\":false,\"passages\":[]},\"value\":\"plain first-person telling\"},"
            + "\"register\":{\"basis\":{\"knowledge\":false,\"passages\":[1]},\"value\":\"casual\"},"
            + "\"narrator\":{\"gender\":\"male\",\"quote\":\"\",\"name\":\"\"}}";

    // Every field quotes the passage's first words, which the code finds in the passage.
    private static String windowReply(final String user) {
        final int start = user.indexOf(PASSAGE_START);
        final String passage = start < 0
                ? ""
                : PASSAGE_LABEL
                        .matcher(user.substring(start + PASSAGE_START.length()))
                        .replaceFirst("");
        final String quote = String.join(
                " ", Arrays.stream(passage.split("\\s+")).limit(QUOTE_WORDS).toList());
        return "{" + field("genre", "fantasy", quote) + "," + field("register", "casual", quote) + ","
                + field("voice", "", "") + "," + field("audience", "adult readers", quote) + ","
                + field("narrator", "first", quote) + ","
                + "\"narratorGender\":{\"evidence\":\"\",\"value\":\"unknown\",\"name\":\"\",\"confidence\":0.5}}";
    }

    private static String field(final String name, final String value, final String quote) {
        return "\"" + name + "\":{\"evidence\":" + quoted(quote) + ",\"value\":\"" + value + "\",\"confidence\":0.9}";
    }

    private String reviewReply(final String data) {
        final Matcher matcher = REVIEW_LINE.matcher(data);
        final List<String> verdicts = new ArrayList<>();
        while (matcher.find()) {
            final String term = matcher.group(1);
            final boolean noName = notNames.contains(term);
            verdicts.add("{\"term\":%s,\"verdict\":\"%s\",\"type\":\"%s\",\"gender\":\"unknown\",\"windows\":[],"
                            .formatted(quoted(term), noName ? "not-a-name" : "name", noName ? "other" : "person")
                    + "\"evidence\":" + quoted(noName ? term : "") + "}");
        }
        return "{\"verdicts\":[" + String.join(",", verdicts) + "]}";
    }

    private String readingReply(final String data) {
        final Matcher marked = MARKED.matcher(data);
        final String term = marked.find() ? marked.group(1) : "";
        final boolean noName = notNames.contains(term);
        final Matcher matcher = READING_WINDOW.matcher(data);
        final List<String> windows = new ArrayList<>();
        while (matcher.find()) {
            windows.add("{\"window\":%s,\"quote\":\"none\",\"usage\":\"%s\",\"kind\":\"%s\",\"gender\":\"none\"}"
                    .formatted(matcher.group(1), noName ? "word" : "name", noName ? "other" : "person"));
        }
        return "{\"windows\":[%s],\"speaking\":false,\"brand\":false,\"explainsName\":0}"
                .formatted(String.join(",", windows));
    }

    private String suggestReply(final String data) {
        final Matcher matcher = SUGGEST_LINE.matcher(data);
        final List<String> suggestions = new ArrayList<>();
        while (matcher.find()) {
            final String term = matcher.group(1);
            final String target = renderings.stream()
                    .filter(pair -> pair.startsWith(term + "="))
                    .map(pair -> pair.substring(term.length() + 1))
                    .findFirst()
                    .orElse("");
            suggestions.add("{\"term\":%s,\"target\":%s,\"gender\":\"unknown\",\"meaning\":\"\"}"
                    .formatted(quoted(term), quoted(target)));
        }
        return "{\"suggestions\":[" + String.join(",", suggestions) + "]}";
    }

    private static String quoted(final String text) {
        try {
            return MAPPER.writeValueAsString(text);
        } catch (JsonProcessingException cause) {
            throw new AssertionError("could not encode a scripted value", cause);
        }
    }
}
