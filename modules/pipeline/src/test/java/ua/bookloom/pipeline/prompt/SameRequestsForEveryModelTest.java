package ua.bookloom.pipeline.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.ScriptedCalls;
import ua.bookloom.pipeline.ScriptedChatModel;
import ua.bookloom.pipeline.SegmentTranslator;
import ua.bookloom.pipeline.TestPlanners;
import ua.bookloom.pipeline.context.AcceptedTargets;
import ua.bookloom.pipeline.context.BookMap;
import ua.bookloom.pipeline.context.Focus;
import ua.bookloom.pipeline.context.FocusItem;
import ua.bookloom.pipeline.context.TranslateContext;
import ua.bookloom.pipeline.context.TranslatePlanner;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.index.IndexTestBooks;
import ua.bookloom.pipeline.memory.ProtectedMask;
import ua.bookloom.pipeline.run.JobModelCalls;

/**
 * No model gets a profile, prompt or format of its own (design D21, "Special models"): a translation-only model is
 * given the very request any general model is given, built from its profile and sent through the run's call seam.
 */
class SameRequestsForEveryModelTest {

    private static final Injector DOCUMENT_MODULE = Guice.createInjector(new DocumentModule());
    private static final DocumentPort DOCUMENTS = DOCUMENT_MODULE.getInstance(DocumentPort.class);
    private static final SentenceSplitter SPLITTER = DOCUMENT_MODULE.getInstance(SentenceSplitter.class);
    // A budget no segment reaches, so the draft is sent whole.
    private static final int WHOLE = Integer.MAX_VALUE;
    private static final String MASKED = "He opened the ⟦g0⟧old⟦g1⟧ door.";
    private static final int WINDOW = 16384;

    /** A model that is told apart by its id only; its profile is the default one, as a model with no row has. */
    private static final class NamedModel implements ChatModel {

        private final String id;
        private final ScriptedChatModel recorder = new ScriptedChatModel()
                .answer(Result.ok(new ChatResponse("Він відчинив старі двері.", FinishReason.STOP)));

        NamedModel(final String id) {
            this.id = id;
        }

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            return recorder.chat(request);
        }

        @Override
        public ModelProfile profile() {
            return ModelProfile.defaults();
        }

        List<ChatRequest> sent() {
            return recorder.requests();
        }

        @Override
        public String toString() {
            return id;
        }
    }

    private static ChatRequest sentDraftRequest(final NamedModel model) {
        final BookBrief brief = BookBrief.defaults("en").withLanguages("en", "uk");
        final Document document = IndexTestBooks.oneUnit(MASKED);
        final TranslatePlanner planner = TestPlanners.planner(brief, document, model.profile());
        final Segment segment = document.units().getFirst().segments().getFirst();
        final AcceptedTargets none = segmentId -> Result.ok(Optional.empty());
        final Focus focus = new Focus(List.of(new FocusItem(segment.id(), segment.masked())), java.util.Map.of());
        final TranslateContext context = new TranslateContext(
                Objects.requireNonNull(planner.window(focus, none).data(), "window"),
                new BookMap(List.of()),
                List.of(),
                java.util.Map.of());
        final JobModelCalls calls = new JobModelCalls(onSent -> model, event -> {}, Clock.systemUTC(), "uk", WINDOW);
        final SegmentTranslator translator = new SegmentTranslator(
                GateFunction.of(DOCUMENTS, BookFormat.EPUB),
                ScriptedCalls.before(calls, 1),
                BookFormat.EPUB,
                planner,
                new ObjectMapper());
        translator.translateSplit(segment, context, ProtectedMask.none(segment.masked()), SPLITTER, WHOLE, false);
        return model.sent().getFirst();
    }

    @Test
    void draftRequest_translationOnlyModelId_equalsTheGeneralModelsRequest() {
        final ChatRequest general = sentDraftRequest(new NamedModel("gemma4:26b"));
        final ChatRequest translationOnly = sentDraftRequest(new NamedModel("translategemma:27b"));

        assertThat(translationOnly).isEqualTo(general);
    }
}
