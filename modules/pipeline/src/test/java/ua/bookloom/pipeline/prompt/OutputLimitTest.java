package ua.bookloom.pipeline.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.SourceSize;

/** The expected length and the hard cap a call states for one masked source. */
class OutputLimitTest {

    @Test
    void forBatch_shortSourceWithTwoTokens_capsAtTheShortSourceFloor() {
        final OutputLimit limit = OutputLimit.forBatch(List.of("He opened the ⟦g0⟧old⟦g1⟧ door."), "en", "uk");

        assertThat(limit.capTokens()).isEqualTo(128);
    }

    // A one-word source under a 64-token cap came back as an empty target; the floor leaves the reply room.
    @Test
    void forBatch_oneWord_capsAtTheShortSourceFloor() {
        assertThat(OutputLimit.forBatch(List.of("Well"), "en", "uk").capTokens())
                .isEqualTo(128);
    }

    // The source size sizes a thinking model's reasoning reserve: the source's own tokens and one item per source.
    @Test
    void forBatch_threeSources_statesTheirTokensAndCount() {
        final OutputLimit limit = OutputLimit.forBatch(List.of("a".repeat(400), "b".repeat(400), "Well"), "en", "uk");

        // 113 tokens for each 400-letter source, 2 for the one word.
        assertThat(limit.source()).isEqualTo(new SourceSize(228, 3));
    }

    @Test
    void forBatch_oneSource_statesItsTokensAndOneItem() {
        assertThat(OutputLimit.forBatch(List.of("a".repeat(400)), "en", "uk").source())
                .isEqualTo(new SourceSize(113, 1));
    }

    @Test
    void forPrescan_fortyCandidates_capsAtNineteenTwentyFour() {
        assertThat(OutputLimit.forPrescan(40)).isEqualTo(new OutputLimit(992, 1984, new SourceSize(0, 40)));
    }

    @Test
    void forSuggestions_twentyTerms_capsAtNineHundredTwentyEight() {
        assertThat(OutputLimit.forSuggestions(20)).isEqualTo(new OutputLimit(464, 928, new SourceSize(0, 20)));
    }
}
