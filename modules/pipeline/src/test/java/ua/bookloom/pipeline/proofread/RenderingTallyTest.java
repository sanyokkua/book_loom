package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;

/**
 * Invented English names rendered into Ukrainian. The tally counts paragraphs, not words: each base spelling is a
 * group, and its inflected forms count with it.
 */
class RenderingTallyTest {

    private static final String UNRELATED_SOURCE = "The rain kept on.";
    private static final String UNRELATED_TARGET = "Дощ не вщухав.";

    /** {@code count} paragraphs pairing {@code source} with {@code target}. */
    private static List<Map.Entry<String, String>> times(final int count, final String source, final String target) {
        return Collections.nCopies(count, Map.entry(source, target));
    }

    private static Row tally(final GlossaryEntry entry, final List<List<Map.Entry<String, String>>> parts) {
        return tallyOf(List.of(entry), parts).rows().getFirst();
    }

    private static RenderingTally tallyOf(
            final List<GlossaryEntry> entries, final List<List<Map.Entry<String, String>>> parts) {
        final List<Map.Entry<String, String>> pairs = Stream.concat(
                        parts.stream().flatMap(List::stream), times(3, UNRELATED_SOURCE, UNRELATED_TARGET).stream())
                .toList();
        final Document document = ProofreadFixtures.chapter(
                "c", pairs.stream().map(Map.Entry::getKey).toArray(String[]::new));
        final List<SegmentRecord> records = IntStream.range(0, pairs.size())
                .mapToObj(at -> ProofreadFixtures.decided(
                        "c:" + at, SegmentStatus.ACCEPTED, pairs.get(at).getValue()))
                .toList();
        final MarkList.Book book = new MarkList.Book(ProofreadFixtures.brief("en", "uk"), document, entries);
        return RenderingTally.of(book, records);
    }

    private static GlossaryEntry row(final String term, final String target, final TermType type) {
        final GlossaryEntry entry = GlossaryEntry.of("id-" + term, "p", term, null, type, Gender.UNKNOWN, false);
        return target.isEmpty() ? entry : entry.withSuggestedTarget(target);
    }

    @Test
    void of_rowWithTarget_countsParagraphsPerFormGroup() {
        final Row row = tally(
                row("Hale", "Гейл", TermType.CHARACTER),
                List.of(
                        times(12, "Hale nodded.", "Гейл кивнув."),
                        times(5, "Nobody saw Hale.", "Ніхто не бачив Гейла."),
                        times(3, "They gave Hale bread.", "Хліб дали Гейлу."),
                        times(1, "Hale left.", "Хейл пішов.")));

        assertThat(row.named()).isEqualTo(21);
        assertThat(row.rendered()).isEqualTo(21);
        assertThat(row.groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("Гейл", 20), tuple("Хейл", 1));
    }

    @Test
    void of_emptyRowWithTwoCandidates_countsParagraphsForEach() {
        final Row row = tally(
                row("Velk", "", TermType.PLACE),
                List.of(
                        times(10, "Velk slept.", "Велк спав."),
                        times(5, "Velk was gone.", "Велка не було."),
                        times(11, "Velk slept on.", "Вельк спав далі.")));

        assertThat(row.named()).isEqualTo(26);
        assertThat(row.groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("Велк", 15), tuple("Вельк", 11));
    }

    @Test
    void of_twoSpellingsTheFoldMakesEqual_areTwoGroups() {
        final Row row = tally(
                row("Brenz", "Бренз", TermType.CHARACTER),
                List.of(
                        times(400, "Brenz came.", "Бренз прийшов."),
                        times(150, "Brenz was gone.", "Бренза не було."),
                        times(73, "They gave Brenz bread.", "Брензу дали хліб."),
                        times(10, "Brenz came back.", "Бренс повернувся."),
                        times(4, "Brenz was not there.", "Бренса там не було.")));

        assertThat(row.groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("Бренз", 623), tuple("Бренс", 14));
    }

    @Test
    void of_bookUsesARenderingFarFromTheTarget_pinsItAndListsTheTargetAsMinority() {
        final RenderingTally tally = tallyOf(
                List.of(row("Smith", "Сміт", TermType.CHARACTER)),
                List.of(times(19, "Smith worked.", "Коваль працював."), times(1, "Smith rested.", "Сміт відпочивав.")));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("Коваль", 19), tuple("Сміт", 1));
        assertThat(RenderingAgreement.decide(tally))
                .containsExactly(new RenderingAgreement.Decision("Smith", "Коваль", true));
        assertThat(RenderingAgreement.minorities(
                        tally,
                        Map.of(
                                "Smith",
                                row("Smith", "Коваль", TermType.CHARACTER).accepted())))
                .containsExactly(new RenderingAgreement.Minority("Smith", "c:19", "Сміт"));
    }

    @Test
    void of_twoEmptyRowsNamedTogether_doNotTakeEachOthersRendering() {
        final RenderingTally tally = tallyOf(
                List.of(row("Harrow", "", TermType.CHARACTER), row("Kell", "", TermType.CHARACTER)),
                List.of(times(12, "Harrow met Kell.", "Гарроу зустрів Келла.")));

        assertThat(tally.rows())
                .extracting(
                        found -> found.entry().term(), found -> found.groups().size())
                .containsExactly(tuple("Harrow", 0), tuple("Kell", 0));
    }

    @Test
    void of_emptyRowOfSeveralWords_hasNoGroupAndStaysEmpty() {
        final RenderingTally tally = tallyOf(
                List.of(row("Marrow Lane", "", TermType.PLACE)),
                List.of(times(12, "Marrow Lane was wet.", "Марроу-лейн була мокра.")));

        assertThat(tally.rows().getFirst())
                .extracting(Row::named, found -> found.groups().size())
                .containsExactly(12, 0);
        assertThat(RenderingAgreement.decide(tally)).isEmpty();
    }

    // A name the Names step never classified stays kind other; the book's spelling still fills and pins it.
    @Test
    void of_emptyOneWordRowOfKindOther_isFilledFromTheBook() {
        final RenderingTally tally = tallyOf(
                List.of(row("Vorn", "", TermType.OTHER)),
                List.of(
                        times(8, "Vorn smiled.", "Ворн усміхнувся."),
                        times(4, "They waited for Vorn.", "Вони чекали на Ворна.")));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("Ворн", 12));
        assertThat(RenderingAgreement.decide(tally)).containsExactly(new Decision("Vorn", "Ворн", true));
    }
}
