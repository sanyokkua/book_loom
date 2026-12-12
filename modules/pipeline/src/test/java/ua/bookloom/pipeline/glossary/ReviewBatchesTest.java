package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.NameWindows.Evidence;

/** Which open entries the review decides by code with no call (design D6): only five agreeing past-tense verbs. */
class ReviewBatchesTest {

    private static final GlossaryEntry WREN =
            GlossaryEntry.of("p1:wren", "p1", "Wren", null, TermType.CHARACTER, Gender.UNKNOWN, false);

    // IF five "she" decided a character, THEN a neighbour's pronoun would be the book's gender.
    @Test
    void decidedByCode_characterWithFiveSheAndNoVerbs_isEmpty() {
        final PronounGender.Evidence fiveShe = new PronounGender.Evidence(Collections.nCopies(5, "she"), List.of());

        assertThat(ReviewBatches.decidedByCode(WREN, Map.of("Wren", new Evidence(5, List.of(), fiveShe))))
                .isEmpty();
    }
}
