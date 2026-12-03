package ua.bookloom.pipeline.lexicon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import ua.bookloom.pipeline.lexicon.CooccurrenceLearner.Learned;

/**
 * Synthetic English to Ukrainian pairs only. The candidates are every rendering the learner holds for a name with its
 * support, which the consistency pass counts; the established rendering is the gated leader of that list.
 */
class CooccurrenceLearnerCandidatesTest {

    // Each pair names the place at the start of both texts, so no other capitalised word competes with its spellings.
    private static CooccurrenceLearner placeRenderedAs(final String... renderings) {
        final CooccurrenceLearner learner = CooccurrenceLearnerTest.learnerWithFiller();
        learner.trackName("Velk");
        List.of(renderings).forEach(rendering -> learner.observe("Velk rested.", rendering + " відпочивав."));
        return learner;
    }

    @Test
    void candidates_nameRenderedTwoWays_listsBothWithSupport() {
        final CooccurrenceLearner learner = placeRenderedAs("Велк", "Велк", "Велк", "Велк", "Вельк", "Вельк");

        assertThat(learner.candidates("Velk"))
                .extracting(Learned::rendering, Learned::support, Learned::occurrences)
                .containsExactly(tuple("Велк", 4, 6), tuple("Вельк", 2, 6));
    }

    @Test
    void established_isTheGatedLeaderOfCandidates() {
        final CooccurrenceLearner learner = placeRenderedAs("Велк", "Велк", "Велк", "Велк", "Велк", "Вельк");

        assertThat(learner.candidates("Velk")).extracting(Learned::rendering).containsExactly("Велк", "Вельк");
        assertThat(learner.established("Velk", Set.of()))
                .contains(learner.candidates("Velk").getFirst());
    }
}
