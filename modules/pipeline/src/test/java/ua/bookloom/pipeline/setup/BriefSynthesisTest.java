package ua.bookloom.pipeline.setup;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The input of the brief's synthesis: every sentence of the test book opens with {@link #QUOTE}, so each passage's
 * opening holds it.
 */
class BriefSynthesisTest extends SetupAssistantBriefTestBase {

    // The synthesis sees only reports, so each report carries its passage's opening.
    @Test
    void synthesisInput_eachReport_holdsItsPassagesOpening() {
        knowledgeAnswers(KNOWN);
        everyWindowAnswers(window("crime story", "casual"));
        synthesisAnswers(SYNTHESIS);
        suggested();

        assertThat(synthesisUserMessage())
                .contains("Passage 1: opening \"" + QUOTE, "Passage " + WINDOWS + ": opening \"" + QUOTE);
    }
}
