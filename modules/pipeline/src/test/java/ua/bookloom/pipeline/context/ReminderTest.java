package ua.bookloom.pipeline.context;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.context.FrameFixtures.DIALOGUE;
import static ua.bookloom.pipeline.context.FrameFixtures.MARKED;
import static ua.bookloom.pipeline.context.FrameFixtures.NARRATION;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.NarratorPerson;

class ReminderTest {

    private static final RunFrame FRAME = FrameFixtures.frame(FrameFixtures.book(NARRATION, DIALOGUE, MARKED));

    @Test
    void reminder_noMarkNoDialogue_empty() {
        assertThat(Reminder.of(List.of(new FocusItem("ch1:0", NARRATION)), FRAME))
                .isEmpty();
    }

    @Test
    void of_dialogueItemWithMarks_remindsOfMarksOnly() {
        final FocusItem item = new FocusItem("ch1:0", "— Подожди ⟦g0⟧меня⟦g1⟧, — сказала она.");

        assertThat(Reminder.of(List.of(item), FRAME)).containsExactly("Keep every ⟦…⟧ mark exactly once.");
    }

    @Test
    void of_dialogueItemWithoutMarks_isEmpty() {
        assertThat(Reminder.of(List.of(new FocusItem("ch1:1", DIALOGUE)), FRAME))
                .isEmpty();
    }

    @Test
    void reminder_firstPersonNarrationStatedGender_namesTheNarrator() {
        final String paragraph = "Я долго стоял у окна и смотрел на дорогу.";
        final BookBrief brief =
                FrameFixtures.brief("ru", "uk").withNarrator(new Narrator(NarratorPerson.FIRST, Gender.MALE));
        final RunFrame frame = FrameFixtures.frame(FrameFixtures.book(paragraph), brief, ModelProfile.defaults());

        assertThat(Reminder.of(List.of(new FocusItem("ch1:0", paragraph)), frame))
                .singleElement()
                .asString()
                .contains("male");
    }
}
