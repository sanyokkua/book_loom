package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.BriefField;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/**
 * The Book Brief's narrator notice after Start stopped asking: shown for a book told as "I" whose narrator's gender
 * nobody stated, and worded as a fact with the field where it is set, not as an order.
 */
class NarratorNoticeTest extends BookBriefViewModelTestBase {

    // IF the notice still ordered "choose the narrator's gender", THEN a person who does not know it would think the
    // run cannot start without it; it can, and the run's Prepare stage reads the gender from the book itself.
    @Test
    void notice_firstPersonNoGender_saysItIsNotStatedAndWhereToSetIt() {
        openBook(BookFixtures.withNarratorHint(BookFixtures.frankensteinImport(), BookFixtures.firstPersonHint()));

        assertThat(brief.narratorNotice().get()).isTrue();
        assertThat(new Messages(() -> Locale.ENGLISH).get(MessageKey.BRIEF_NARRATOR_NOTICE))
                .isEqualTo("The narrator's gender is not stated. Set it under Who tells the story if you know it.");
        assertThat(new Messages(() -> Locale.forLanguageTag("uk")).get(MessageKey.BRIEF_NARRATOR_NOTICE))
                .isEqualTo("Стать оповідача не вказано. Якщо ви її знаєте, вкажіть у полі «Хто розповідає».");
    }

    // IF the preselected person were stored as the person's own choice, THEN the run would take the brief as filled
    // and never ask the model for the genre, the voice and the audience.
    @Test
    void preselect_firstPersonHint_isMarkedLikelyNotChosen() {
        openBook(BookFixtures.withNarratorHint(BookFixtures.frankensteinImport(), BookFixtures.firstPersonHint()));

        assertThat(current().narrator().person()).isEqualTo(NarratorPerson.FIRST);
        assertThat(current().likely()).isEqualTo(Set.of(BriefField.NARRATOR));
    }

    @Test
    void preselect_personPicksFirstPerson_confirmsIt() {
        openBook(BookFixtures.withNarratorHint(BookFixtures.frankensteinImport(), BookFixtures.firstPersonHint()));

        change(() -> brief.setNarratorPerson(NarratorPerson.FIRST));

        assertThat(current().narrator().person()).isEqualTo(NarratorPerson.FIRST);
        assertThat(current().likely()).isEmpty();
    }
}
