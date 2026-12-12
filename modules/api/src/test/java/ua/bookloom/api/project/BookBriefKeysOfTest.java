package ua.bookloom.api.project;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class BookBriefKeysOfTest {

    @Test
    void withKeysOf_otherBrief_takesItsLikelyMarksAndKeepsTheRest() {
        final BookBrief other = BookBrief.defaults("en").withLikely(Set.of(BriefField.GENRE));
        final BookBrief base = BookBrief.defaults("uk").withGenre("Fable");

        final BookBrief merged = base.withKeysOf(other);

        assertThat(merged.likely()).containsExactly(BriefField.GENRE);
        assertThat(merged.sourceLanguage()).isEqualTo("uk");
        assertThat(merged.genre()).isEqualTo("Fable");
    }
}
