package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.google.inject.Guice;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallItem;
import ua.bookloom.api.pipeline.CallItemStatus;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.memory.ProtectedMask;
import ua.bookloom.pipeline.prompt.ModelCalls;

/** Each call the translator makes for a segment goes through the run's seam under its own kind. */
class SegmentTranslatorCallKindTest {

    private static final String ACCEPTED = "HE OPENED THE ⟦g0⟧OLD⟦g1⟧ DOOR.";

    @TempDir
    private Path tempDir;

    private DocumentPort documents;
    private final List<String> calls = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        documents = Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);
    }

    // Naming the repair DRAFT would tell a screen the model is still on the first attempt.
    @Test
    void translate_invalidStructuredReply_callsDraftThenStructuralRepairForTheSegment() {
        final ScriptedChatModel model = new ScriptedChatModel()
                .answer(Result.ok(new ChatResponse("{\"segments\":", FinishReason.STOP)))
                .answer(Result.ok(
                        new ChatResponse(TranslationJobTestSupport.targetReply(ACCEPTED), FinishReason.STOP)));

        translator(model)
                .translateSplit(
                        segment(),
                        null,
                        ProtectedMask.none(segment().masked()),
                        DraftStepFixtures.NEVER_SPLITS,
                        Integer.MAX_VALUE,
                        false);

        assertThat(calls).containsExactly("DRAFT Book.md:0", "STRUCTURAL_REPAIR Book.md:0");
    }

    // A swapped pair is placed again by code, by position, so the draft step makes no model call after the draft.
    @Test
    void translate_swappedPair_isPlacedAgainByCodeWithNoSecondCall() {
        final ScriptedChatModel model = TranslationJobTestSupport.replies("HE OPENED THE ⟦g1⟧OLD⟦g0⟧ DOOR.", ACCEPTED);

        final Result<DraftOutcome> drafted = translator(model)
                .translateSplit(
                        segment(),
                        null,
                        ProtectedMask.none(segment().masked()),
                        DraftStepFixtures.NEVER_SPLITS,
                        Integer.MAX_VALUE,
                        false);

        assertThat(calls).containsExactly("DRAFT Book.md:0");
        assertThat(drafted.data())
                .isInstanceOfSatisfying(
                        DraftOutcome.Drafted.class,
                        draft -> assertThat(draft.restoredTarget()).isNotNull());
    }

    // IF a single draft's call carried no item, THEN "All calls" would say its reply holds no translated text, though
    // the reply holds the segment's translation, as a batch call's items do.
    @Test
    void translate_singleDraftAnswered_putsTheTargetItReadOnItsCall() {
        final ScriptedChatModel model = TranslationJobTestSupport.replies(ACCEPTED);
        final List<List<String>> parsedFor = new CopyOnWriteArrayList<>();
        final List<CallItem> read = new CopyOnWriteArrayList<>();
        final ModelCalls seam = new ModelCalls() {
            @Override
            public Result<ChatResponse> call(
                    final CallKind kind, @Nullable final String segmentId, final ChatRequest request) {
                return model.chat(request);
            }

            @Override
            public void parsed(final List<String> segmentIds, final List<CallItem> items) {
                parsedFor.add(segmentIds);
                read.addAll(items);
            }
        };

        DraftStepFixtures.segmentTranslator(
                        GateFunction.of(documents, BookFormat.MARKDOWN), seam, BookFormat.MARKDOWN, "uk", "en")
                .translateSplit(
                        segment(),
                        null,
                        ProtectedMask.none(segment().masked()),
                        DraftStepFixtures.NEVER_SPLITS,
                        Integer.MAX_VALUE,
                        false);

        assertThat(parsedFor).containsExactly(List.of("Book.md:0"));
        assertThat(read)
                .extracting(CallItem::id, CallItem::segmentId, CallItem::target, CallItem::status)
                .containsExactly(tuple("1", "Book.md:0", ACCEPTED, CallItemStatus.OK));
    }

    private SegmentTranslator translator(final ScriptedChatModel model) {
        return DraftStepFixtures.segmentTranslator(
                GateFunction.of(documents, BookFormat.MARKDOWN),
                (kind, segmentId, request) -> {
                    calls.add(kind + " " + segmentId);
                    return model.chat(request);
                },
                BookFormat.MARKDOWN,
                "uk",
                "en");
    }

    private Segment segment() {
        final Path path = TestBooks.markdown(tempDir.resolve("Book.md"), "He opened the *old* door.");
        return Objects.requireNonNull(documents.open(path).data(), "opened document")
                .units()
                .getFirst()
                .segments()
                .getFirst();
    }
}
