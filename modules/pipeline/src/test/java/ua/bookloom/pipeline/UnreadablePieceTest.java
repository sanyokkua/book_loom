package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.memory.ProtectedMask;

/** A piece of an oversized segment whose reply stays unusable after its re-ask is cut smaller, not left untranslated. */
class UnreadablePieceTest {

    private static final int BUDGET = 1200;
    private static final String SENTENCE = "The sea was calm tonight. ";
    private static final Pattern TEXT = Pattern.compile("<s id=\"1\">(.*?)</s>", Pattern.DOTALL);

    @TempDir
    private Path tempDir;

    // Three pieces; the model answers the middle one with prose twice — its draft (call 2) and its one re-ask (call 3)
    // — and every other call well: that piece is drafted again as smaller sentence-aligned parts that join to it, so
    // the paragraph is translated whole instead of flagged with no translation for one unreadable reply.
    @Test
    void translateSplit_pieceUnreadableAfterItsReask_isCutSmallerAndTranslated() {
        final Injector injector = Guice.createInjector(new DocumentModule());
        final DocumentPort documents = injector.getInstance(DocumentPort.class);
        final String text = SENTENCE.repeat(400).stripTrailing();
        final Segment segment = Objects.requireNonNull(documents
                        .open(TestBooks.markdown(tempDir.resolve("Book.md"), text))
                        .data())
                .units()
                .getFirst()
                .segments()
                .getFirst();
        final ProseOnSecondPieceModel model = new ProseOnSecondPieceModel();

        final Result<DraftOutcome> result = DraftStepFixtures.segmentTranslator(
                        documents, model, BookFormat.MARKDOWN, "uk", "en")
                .translateSplit(
                        segment,
                        null,
                        ProtectedMask.none(segment.masked()),
                        injector.getInstance(SentenceSplitter.class),
                        BUDGET,
                        false);

        assertThat(DraftStepFixtures.drafted(result).restoredTarget()).isEqualTo(text.toUpperCase(Locale.ROOT));
        final List<String> bodies = model.bodies();
        final List<String> parts = bodies.subList(3, bodies.size() - 1);
        assertThat(parts).hasSizeGreaterThanOrEqualTo(2);
        assertThat(String.join("", parts)).isEqualTo(bodies.get(1));
        assertThat(parts)
                .allSatisfy(part ->
                        assertThat(part.length()).isLessThan(bodies.get(1).length()));
    }

    /** Answers calls 2 and 3 with prose instead of the JSON object, every other draft with its body upper-cased. */
    private static final class ProseOnSecondPieceModel implements ChatModel {

        private final List<ChatRequest> requests = new ArrayList<>();

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            requests.add(request);
            final String reply = requests.size() == 2 || requests.size() == 3
                    ? "Sorry, here is the translation in prose."
                    : TranslationJobTestSupport.targetReply(bodyOf(request).toUpperCase(Locale.ROOT));
            return Result.ok(new ChatResponse(reply, FinishReason.STOP));
        }

        List<String> bodies() {
            return requests.stream().map(ProseOnSecondPieceModel::bodyOf).toList();
        }

        private static String bodyOf(final ChatRequest request) {
            final var matcher = TEXT.matcher(request.messages().get(1).content());
            return matcher.find() ? matcher.group(1) : "";
        }
    }
}
