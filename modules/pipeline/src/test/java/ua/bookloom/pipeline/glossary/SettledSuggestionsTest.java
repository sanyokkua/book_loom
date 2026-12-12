package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static ua.bookloom.pipeline.glossary.SuggestFixtures.entry;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.ForeignPassagePolicy;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.prompt.CallFrame;
import ua.bookloom.pipeline.prompt.StyleSheet;

/** The suggestions that need no model call. */
class SettledSuggestionsTest {

    // A title row the person adds by hand is rendered by the pair's data exactly as a scanned one is.
    @Test
    void of_titleRowAddedByHand_getsThePairsRenderingWithNoCall() {
        final CallFrame frame =
                new CallFrame("en", "uk", StyleSheet.from(BookBrief.defaults("en")), ForeignPassagePolicy.KEEP);

        final var settled = SettledSuggestions.of(
                List.of(entry("sir", TermType.TITLE, Gender.UNKNOWN, null)),
                frame,
                NamePolicy.TRANSLITERATE,
                TargetContext.none());

        assertThat(settled)
                .extracting(suggestion -> suggestion.entry().term(), SettledSuggestionsTest::target)
                .containsExactly(tuple("sir", "сер"));
    }

    private static String target(final SuggestionReplies.Suggestion suggestion) {
        return suggestion.target();
    }
}
