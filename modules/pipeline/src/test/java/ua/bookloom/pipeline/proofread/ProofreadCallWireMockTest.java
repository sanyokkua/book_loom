package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ModelWindow;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.pipeline.CallItem;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.CallSnapshotUpdated;
import ua.bookloom.api.pipeline.CallState;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TestReplies;
import ua.bookloom.pipeline.WireMockProvider;
import ua.bookloom.pipeline.context.CallInputs;
import ua.bookloom.pipeline.context.ContextBuilder;
import ua.bookloom.pipeline.context.TranslatePlanner;
import ua.bookloom.pipeline.context.Window;

/**
 * The proofread call at the HTTP seam, both dialects (design D15 "Call", "Reply"): one window per call with its
 * read-only neighbours, the drafts' system part, the target's instruction, and a reply read as a list of edits, a
 * focus item's edits alone kept (design D11). Invented ru→uk and en→ja lines.
 */
class ProofreadCallWireMockTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String BEFORE = "ch02.md:13";
    private static final String FOCUS = "ch02.md:14";
    private static final String AFTER = "ch02.md:15";
    private static final String BEFORE_TARGET = "Тарн мовчав біля дверей.";
    private static final String FOCUS_TARGET = "Мирена кивнула й промовила, що ключ має Тарн.";
    private static final String AFTER_TARGET = "Івар сказав, що повернеться.";
    private static final String NO_EDITS = "{\"edits\":[]}";

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_oneMark_oneCallWithNeighbours(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            read(provider, ProofreadFixtures.brief("ru", "uk"));

            assertThat(provider.chatBodies()).hasSize(1);
            final String user = user(provider.chatBodies().getFirst());
            assertThat(user)
                    .contains(
                            "<s id=\"" + FOCUS + "\">", "Current translation: " + FOCUS_TARGET, "Check: flagged: echo")
                    .contains(BEFORE_TARGET, AFTER_TARGET)
                    .doesNotContain("<s id=\"" + BEFORE + "\">", "<s id=\"" + AFTER + "\">");
        }
    }

    // The proofread temperature, the proofread schema's title on both dialects, and no thinking asked for.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_request_lowTemperatureProofreadSchemaNoThinking(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            read(provider, ProofreadFixtures.brief("ru", "uk"));

            final String body = provider.chatBodies().getFirst();
            assertThat(body).contains("\"title\":\"proofread\"", "\"temperature\":0.1", "\"required\":[\"edits\"]");
            assertThat(json(body).path("think").asBoolean(false)).isFalse();
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_ruUk_systemEqualsDraftAndUkInstruction(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);
            final BookBrief brief = ProofreadFixtures.brief("ru", "uk");

            final TranslatePlanner planner = read(provider, brief).planner();

            final String draftSystem = Objects.requireNonNull(new ContextBuilder(ProofreadFixtures.TEMPLATES)
                            .planFitted(
                                    CallKind.DRAFT,
                                    Window.of(TranslatePlanner.focusOf(FOCUS, "Мирена кивнула.")),
                                    ProofreadFixtures.map(List.of()),
                                    planner.frame(),
                                    planner.profile(),
                                    CallInputs.of(
                                            List.of(),
                                            ModelWindow.of(planner.profile().context(), null)))
                            .data())
                    .plan()
                    .systemText();
            final JsonNode messages = json(provider.chatBodies().getFirst()).path("messages");
            assertThat(messages.path(0).path("content").asText()).isEqualTo(draftSystem);
            assertThat(messages.path(1).path("content").asText())
                    .contains("Ти коректор перекладу з російської на українську.");
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_enJa_englishDefault(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            read(provider, ProofreadFixtures.brief("en", "ja"));

            assertThat(user(provider.chatBodies().getFirst()))
                    .contains("You proofread a translation from English into Japanese.");
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void read_emptyEdits_changesNothing(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            final ProofreadCall.Answer answer = answer(provider);

            assertThat(answer.readable()).isTrue();
            assertThat(answer.readIds()).containsExactly(FOCUS);
            assertThat(answer.edits()).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void read_editForNeighbour_isDropped(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> TestReplies.proofreadEdits(BEFORE, "мовчав", "стояв"));

            final ProofreadCall.Answer answer = answer(provider);

            assertThat(answer.readable()).isTrue();
            assertThat(answer.edits()).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void read_replyIsProse_isUnreadable(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> "Усе гаразд, змін не треба.");

            final ProofreadCall.Answer answer = answer(provider);

            assertThat(answer.readable()).isFalse();
            assertThat(answer.edits()).isEmpty();
        }
    }

    // The old whole-window answer is no edit list: the window changes nothing.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void read_noEditList_isUnreadable(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> "{\"unchanged\":true}");

            final ProofreadCall.Answer answer = answer(provider);

            assertThat(answer.readable()).isFalse();
            assertThat(answer.edits()).isEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void read_twoFocusEdits_keptInReplyOrder(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(
                    body -> TestReplies.proofreadEdits(FOCUS, "промовила", "сказала", "має Тарн", "у Тарна"));

            final ProofreadCall.Answer answer = answer(provider);

            assertThat(answer.edits())
                    .containsExactly(Map.entry(
                            FOCUS, List.of(Map.entry("промовила", "сказала"), Map.entry("має Тарн", "у Тарна"))));
        }
    }

    // A proofread call is shown like a draft: All calls… lists it with its window's sources and current texts.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_call_announcedAsShownCall(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);
            final List<JobEvent> events = new ArrayList<>();

            read(provider, ProofreadFixtures.brief("ru", "uk"), events::add);

            assertThat(events)
                    .filteredOn(CallSnapshotUpdated.class::isInstance)
                    .map(event -> ((CallSnapshotUpdated) event).snapshot())
                    .last()
                    .satisfies(snapshot -> {
                        assertThat(snapshot.kind()).isEqualTo(CallKind.PROOFREAD);
                        assertThat(snapshot.state()).isEqualTo(CallState.ANSWERED);
                        assertThat(snapshot.segments()).singleElement().satisfies(segment -> {
                            assertThat(segment.id()).isEqualTo(FOCUS);
                            assertThat(segment.currentTarget()).isEqualTo(FOCUS_TARGET);
                        });
                    });
        }
    }

    // IF the rewrites a proofread reply holds stayed off its call, THEN All calls…' Simple view would say the reply
    // holds no translated text while the window kept a rewrite.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_changedReply_itemsShownOnTheCall(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> TestReplies.proofreadEdits(FOCUS, "промовила", "сказала"));
            final List<JobEvent> events = new ArrayList<>();

            read(provider, ProofreadFixtures.brief("ru", "uk"), events::add);

            assertThat(events)
                    .filteredOn(CallSnapshotUpdated.class::isInstance)
                    .map(event -> ((CallSnapshotUpdated) event).snapshot())
                    .last()
                    .satisfies(snapshot -> assertThat(snapshot.items())
                            .extracting(CallItem::segmentId, CallItem::target)
                            .containsExactly(tuple(FOCUS, "промовила → сказала")));
        }
    }

    private static GlossaryEntry ivar() {
        return GlossaryEntry.of("p:Ивар", "p", "Ивар", "Івар", TermType.CHARACTER, Gender.UNKNOWN, false);
    }

    // IF a suggested gender were told to the model as a fact, THEN it would rewrite a right paragraph to match a guess.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_genderOnlySuggested_promptCarriesNoGenderForTheCharacter(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            read(provider, ProofreadFixtures.brief("ru", "uk"), List.of(ivar().withSuggestedGender(Gender.FEMALE)));

            assertThat(user(provider.chatBodies().getFirst()))
                    .contains("Івар")
                    .doesNotContain("female")
                    .doesNotContain("likely");
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void proofread_genderVerified_promptCarriesTheFact(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> NO_EDITS);

            read(provider, ProofreadFixtures.brief("ru", "uk"), List.of(ivar().withInferredGender(Gender.FEMALE)));

            assertThat(user(provider.chatBodies().getFirst())).contains("Ивар → Івар (character, female)");
        }
    }

    /** The planner a call was planned with and the answer it gave. */
    private record Called(TranslatePlanner planner, ProofreadCall.Answer answer) {}

    private static ProofreadCall.Answer answer(final WireMockProvider provider) {
        return read(provider, ProofreadFixtures.brief("ru", "uk")).answer();
    }

    private static Called read(final WireMockProvider provider, final BookBrief brief) {
        return read(provider, brief, event -> {});
    }

    private static Called read(
            final WireMockProvider provider, final BookBrief brief, final Consumer<JobEvent> events) {
        return read(provider, brief, events, List.of());
    }

    private static Called read(
            final WireMockProvider provider, final BookBrief brief, final List<GlossaryEntry> entries) {
        return read(provider, brief, event -> {}, entries);
    }

    private static Called read(
            final WireMockProvider provider,
            final BookBrief brief,
            final Consumer<JobEvent> events,
            final List<GlossaryEntry> entries) {
        final Document document = ProofreadFixtures.chapter(
                "ch02.md",
                ProofreadFixtures.lines(
                        16,
                        "13",
                        "Тарн молчал у двери.",
                        "14",
                        "Мирена кивнула и сказала, что ключ у Тарна.",
                        "15",
                        "Ивар сказал, что вернётся."));
        final ChatModel model = provider.model(TIMEOUT, ignored -> {});
        final TranslatePlanner planner = ProofreadFixtures.planner(ProofreadFixtures.TEMPLATES, document, brief, model);
        final ProofreadWindow window = ProofreadWindows.of(
                        List.of(new Mark(FOCUS, Mark.Tier.MARKED, List.of("flagged: echo"))),
                        document.units().getFirst().segments().stream()
                                .map(Segment::id)
                                .toList(),
                        id -> true,
                        id -> true,
                        4)
                .getFirst();
        final Result<ProofreadCall.Answer> answer = new ProofreadCall(
                        planner, ProofreadFixtures.calls(model, events), MAPPER)
                .read(window, texts(document), ProofreadFixtures.map(entries));
        assertThat(answer.isOk()).as("proofread call: %s", answer.error()).isTrue();
        return new Called(planner, Objects.requireNonNull(answer.data()));
    }

    private static ProofreadCall.Texts texts(final Document document) {
        final Map<String, String> sources = new HashMap<>();
        document.units().getFirst().segments().forEach(segment -> sources.put(segment.id(), segment.masked()));
        return new ProofreadCall.Texts(
                sources, Map.of(BEFORE, BEFORE_TARGET, FOCUS, FOCUS_TARGET, AFTER, AFTER_TARGET));
    }

    private static String user(final String body) {
        return json(body).path("messages").path(1).path("content").asText();
    }

    private static JsonNode json(final String body) {
        try {
            return MAPPER.readTree(body);
        } catch (JsonProcessingException cause) {
            throw new AssertionError("unreadable request body", cause);
        }
    }
}
