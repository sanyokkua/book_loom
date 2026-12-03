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
        final List<Map.Entry<String, String>> pairs = Stream.concat(
                        parts.stream().flatMap(List::stream), times(3, UNRELATED_SOURCE, UNRELATED_TARGET).stream())
                .toList();
        final Document document = ProofreadFixtures.chapter(
                "c", pairs.stream().map(Map.Entry::getKey).toArray(String[]::new));
        final List<SegmentRecord> records = IntStream.range(0, pairs.size())
                .mapToObj(at -> ProofreadFixtures.decided(
                        "c:" + at, SegmentStatus.ACCEPTED, pairs.get(at).getValue()))
                .toList();
        final MarkList.Book book = new MarkList.Book(ProofreadFixtures.brief("en", "uk"), document, List.of(entry));
        return RenderingTally.of(book, records).rows().getFirst();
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
}
