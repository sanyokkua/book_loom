package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Minority;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;

/** Invented names only. The agreement rule reads the tally's paragraph counts and decides with no model call. */
class RenderingAgreementTest {

    private static GlossaryEntry empty(final String term) {
        return GlossaryEntry.of("id-" + term, "p", term, null, TermType.PLACE, Gender.UNKNOWN, false);
    }

    private static GlossaryEntry suggested(final String term, final String target) {
        return empty(term).withSuggestedTarget(target);
    }

    /** A row named in {@code named} paragraphs whose groups hold the given counts, each paragraph an id of its own. */
    private static RenderingTally tally(final GlossaryEntry entry, final int named, final Object... baseAndCount) {
        final AtomicInteger next = new AtomicInteger();
        final List<Group> groups = IntStream.range(0, baseAndCount.length / 2)
                .mapToObj(at -> new Group(
                        (String) baseAndCount[2 * at],
                        IntStream.range(0, (Integer) baseAndCount[2 * at + 1])
                                .mapToObj(any -> "c:" + next.getAndIncrement())
                                .toList(),
                        true))
                .toList();
        return new RenderingTally(List.of(new Row(entry, named, next.get(), groups)), named, 0, 0);
    }

    private static List<Decision> decide(final GlossaryEntry entry, final int named, final Object... baseAndCount) {
        return RenderingAgreement.decide(tally(entry, named, baseAndCount));
    }

    private static List<String> ids(final int from, final int to) {
        return IntStream.range(from, to).mapToObj(at -> "c:" + at).toList();
    }

    @Test
    void pin_nineteenOfTwenty_pinsWithBookOrigin() {
        assertThat(decide(suggested("Hale", "Гейл"), 20, "Гейл", 19, "Хейл", 1))
                .containsExactly(new Decision("Hale", "Гейл", true));
    }

    @Test
    void pin_bookDisagreesWithSuggestion_takesTheBooksRendering() {
        assertThat(decide(suggested("Hale", "Хейл"), 20, "Гейл", 19, "Хейл", 1))
                .containsExactly(new Decision("Hale", "Гейл", true));
    }

    @Test
    void pin_fifteenToEleven_staysSuggested() {
        assertThat(decide(suggested("Velk", "Велк"), 26, "Велк", 15, "Вельк", 11))
                .isEmpty();
    }

    @Test
    void pin_fourParagraphs_staysSuggested() {
        assertThat(decide(suggested("Tobin", "Тобін"), 4, "Тобін", 4)).isEmpty();
    }

    @Test
    void pin_personsPinnedRow_isNeverChanged() {
        final GlossaryEntry persons =
                GlossaryEntry.of("id-Milton", "p", "Milton", "Мілтон", TermType.CHARACTER, Gender.UNKNOWN, false);

        assertThat(decide(persons, 10, "Мільтон", 9, "Мілтон", 1)).isEmpty();
    }

    @Test
    void fill_emptyRowTwentyThreeToFour_isPinned() {
        assertThat(decide(empty("Harrowgate"), 27, "Гарроуґейт", 23, "Харроугейт", 4))
                .containsExactly(new Decision("Harrowgate", "Гарроуґейт", true));
    }

    @Test
    void fill_emptyRowFifteenToEleven_isSuggestedWithTheLeader() {
        assertThat(decide(empty("Velk"), 26, "Велк", 15, "Вельк", 11))
                .containsExactly(new Decision("Velk", "Велк", false));
    }

    @Test
    void fill_nineParagraphs_staysEmpty() {
        assertThat(decide(empty("Tobin"), 9, "Тобін", 9)).isEmpty();
    }

    @Test
    void pin_sixHundredTwentyThreeToFourteen_pinsTheMajorityAndListsTheFourteenAsMinority() {
        final RenderingTally tally = tally(suggested("Brenz", "Бренз"), 637, "Бренз", 623, "Бренс", 14);
        final GlossaryEntry pinned = empty("Brenz").withPinnedTarget("Бренз", Origin.BOOK);

        assertThat(RenderingAgreement.decide(tally)).containsExactly(new Decision("Brenz", "Бренз", true));
        assertThat(RenderingAgreement.minorities(tally, Map.of("Brenz", pinned)))
                .containsExactlyElementsOf(ids(623, 637).stream()
                        .map(id -> new Minority("Brenz", id, "Бренс"))
                        .toList());
    }

    @Test
    void pin_suggestedRowOfSeveralWords_isReportedOnly() {
        assertThat(decide(suggested("Marrow Lane", "Марроу-лейн"), 20, "Марроу-лейн", 1))
                .isEmpty();
    }

    @Test
    void fill_emptyRowOfSeveralWords_staysEmpty() {
        assertThat(decide(empty("Marrow Lane"), 12, "Марроу-лейн", 12)).isEmpty();
    }

    @Test
    void pin_lockedRow_isNeverChanged() {
        final GlossaryEntry locked =
                GlossaryEntry.of("id-Hale", "p", "Hale", "Хейл", TermType.CHARACTER, Gender.UNKNOWN, true);

        assertThat(decide(locked, 20, "Гейл", 19, "Хейл", 1)).isEmpty();
    }
}
