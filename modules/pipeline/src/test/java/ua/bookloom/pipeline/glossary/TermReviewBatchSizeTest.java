package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.ForeignPassagePolicy;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.TermType;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.AnalysisData;
import ua.bookloom.pipeline.PrepareReplies;
import ua.bookloom.pipeline.prompt.CallFrame;
import ua.bookloom.pipeline.prompt.ModelCalls;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.prompt.StyleSheet;

/**
 * The verdict calls of the names step's review take at most forty candidates each (design D20), so a book's many
 * candidates are never sent in one request a small model cannot answer whole.
 */
class TermReviewBatchSizeTest {

    private static final String PROJECT = "p1";
    private static final int OPEN_TERMS = 90;
    private static final int LETTERS = 26;
    private static final CallFrame FRAME =
            new CallFrame("en", "uk", StyleSheet.from(BookBrief.defaults("en")), ForeignPassagePolicy.KEEP);
    // No candidate is written in this book, so the plan reads none in context and every one goes to a verdict call.
    private static final BookSlice BOOK = GlossaryTestSegments.of(List.of("The road was long.", "Night fell."));

    @Test
    void review_ninetyOpenTermsNoneRead_areSentInBatchesOfAtMostForty() {
        final GlossaryRepository glossary = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule())
                .getInstance(GlossaryRepository.class);
        IntStream.range(0, OPEN_TERMS).forEach(index -> glossary.add(open(index)));
        final List<Integer> termsPerVerdictCall = new CopyOnWriteArrayList<>();
        final PrepareReplies replies = PrepareReplies.forBook();
        final ModelCalls calls = (kind, segmentId, request) -> {
            final String user = request.messages().getLast().content();
            countTerms(kind, user, termsPerVerdictCall);
            return Result.ok(new ChatResponse(replies.answer(user), FinishReason.STOP));
        };

        new TermReview(
                        new PromptTemplates(),
                        new ObjectMapper(),
                        glossary,
                        new SuggestTargets(new PromptTemplates(), new ObjectMapper()))
                .review(PROJECT, BOOK, FRAME, NamePolicy.TRANSLITERATE, QualityDial.BALANCED, calls);

        assertThat(termsPerVerdictCall).containsExactly(40, 40, 10);
    }

    private static void countTerms(final CallKind kind, final String user, final List<Integer> counts) {
        if (kind == CallKind.REVIEW_TERMS) {
            counts.add((int) AnalysisData.of(user)
                    .lines()
                    .filter(line -> line.startsWith("- "))
                    .count());
        }
    }

    // Invented two-letter-suffixed names, so no two are alike and none is a common word.
    private static GlossaryEntry open(final int index) {
        final String term = "Vael" + (char) ('a' + index / LETTERS) + (char) ('a' + index % LETTERS);
        return GlossaryEntry.of(PROJECT + ":" + term, PROJECT, term, null, TermType.OTHER, Gender.UNKNOWN, false);
    }
}
