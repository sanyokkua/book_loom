package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;

class MarkDetectorsMemoTest {

    private static final String SOURCE = "Ivar came home.";
    private static final String TARGET = "Він прийшов додому.";

    // Four whole-book readers ask for the same segment's doubts after each desk action, so a repeat is not detected
    // again.
    @Test
    void find_sameTextsAndGlossary_returnsTheRememberedReasons() {
        final List<GlossaryEntry> glossary = List.of(ivar("Івар"));

        final List<String> first = MarkDetectors.find(glossary, SOURCE, TARGET, "uk", "en");
        final List<String> second = MarkDetectors.find(List.copyOf(glossary), SOURCE, TARGET, "uk", "en");

        assertThat(first).containsExactly("name form missing: Ivar → Івар");
        assertThat(second).isSameAs(first);
    }

    // A changed glossary rendering is read afresh, never answered from what the old one found.
    @Test
    void find_glossaryChanged_detectsAgain() {
        MarkDetectors.find(List.of(ivar("Івар")), SOURCE, TARGET, "uk", "en");

        final List<String> changed = MarkDetectors.find(List.of(ivar("Іван")), SOURCE, TARGET, "uk", "en");

        assertThat(changed).containsExactly("name form missing: Ivar → Іван");
    }

    private static GlossaryEntry ivar(final String target) {
        return GlossaryEntry.of("p:ivar", "p", "Ivar", target, TermType.CHARACTER, Gender.MALE, false);
    }
}
