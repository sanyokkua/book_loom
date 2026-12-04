package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Minority;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;

/**
 * Invented English names rendered into Ukrainian. The tally counts paragraphs, not words: each base spelling is a
 * group, and its inflected forms count with it.
 */
class RenderingTallyTest {

    private static final String UNRELATED_SOURCE = "The rain kept on.";
    private static final String UNRELATED_TARGET = "Дощ не вщухав.";

    /** Words that change from paragraph to paragraph, so no word but the rendering keeps company with the term. */
    private static final List<String> FILLERS = List.of(
            "ранок", "вечір", "річка", "камінь", "вітер", "поле", "хата", "двері", "сонце", "хмара", "гора", "ліс",
            "трава", "вогонь", "вода", "сіль", "хліб", "ніч", "зима", "весна", "літо", "осінь", "дорога", "міст", "сад",
            "озеро", "небо", "зоря", "пісок", "лист");

    /** {@code count} paragraphs pairing {@code source} with {@code target}. */
    private static List<Map.Entry<String, String>> times(final int count, final String source, final String target) {
        return Collections.nCopies(count, Map.entry(source, target));
    }

    /**
     * {@code count} paragraphs pairing a numbered {@code source} with {@code target}, whose {@code %s} takes a filler
     * word, starting at filler {@code from}.
     */
    private static List<Map.Entry<String, String>> varied(
            final int count, final String source, final String target, final int from) {
        return IntStream.range(0, count)
                .mapToObj(
                        at -> Map.entry(source + " " + at, target.formatted(FILLERS.get((from + at) % FILLERS.size()))))
                .toList();
    }

    private static GlossaryEntry title(final String term, final String target) {
        return GlossaryEntry.of("id-" + term, "p", term, null, TermType.TITLE, Gender.UNKNOWN, false)
                .withPinnedTarget(target, Origin.RULE);
    }

    private static List<Minority> minorities(final RenderingTally tally) {
        final Map<String, GlossaryEntry> current = new HashMap<>();
        tally.rows().forEach(row -> current.put(row.entry().term(), row.entry()));
        return RenderingAgreement.minorities(tally, current);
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

    // The learner's leader is the genitive (майстра), whose dropped vowel the forms table does not know: it is a case
    // of the title, not a second spelling, so nothing is left to sweep.
    @Test
    void of_titleWhoseGenitiveDropsAVowel_isOneGroupWithNoMinority() {
        final RenderingTally tally = tallyOf(
                List.of(title("craftsman", "майстер")),
                List.of(
                        varied(6, "The craftsman nodded.", "%s, і майстер.", 0),
                        varied(13, "She saw the craftsman.", "%s, і майстра.", 6)));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("майстер", 19));
        assertThat(minorities(tally)).isEmpty();
    }

    // старого shares the first letters of старець but is another word: a shared stem never makes a case form.
    @Test
    void of_heldTitleBesideAnotherWordOfTheSameStem_doesNotCountIt() {
        final RenderingTally tally = tallyOf(
                List.of(title("elder", "старець")),
                List.of(
                        varied(6, "The elder nodded.", "%s, і старець.", 0),
                        varied(13, "She saw the elder at the old house.", "%s, і старого дому.", 6)));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("старець", 6));
        assertThat(minorities(tally)).isEmpty();
    }

    // Ізабела is another spelling of the name, not a case of Ізабель, so the row stays split for the person to see.
    @Test
    void of_nameAndAnotherSpellingOfTheSameStem_areTwoGroups() {
        final RenderingTally tally = tallyOf(
                List.of(row("Isabel", "Ізабель", TermType.CHARACTER)),
                List.of(
                        varied(8, "Isabel laughed.", "%s, і Ізабель.", 0),
                        varied(12, "Isabel ran.", "%s, і Ізабела.", 8)));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base)
                .containsExactlyInAnyOrder("Ізабела", "Ізабель");
    }

    // The leader пана is a case of пан; its own forms (пані) are another title's and are not counted for this one.
    @Test
    void of_titleWhoseLeaderIsItsGenitive_countsNoOtherTitlesWord() {
        final RenderingTally tally = tallyOf(
                List.of(title("sir", "пан"), title("madam", "пані")),
                List.of(
                        varied(10, "Sir Vorn came.", "%s, і пан Ворн.", 0),
                        varied(5, "They saw sir Vorn.", "%s, і пана Ворна.", 10),
                        varied(4, "Sir and madam Vorn came.", "%s, і пан і пані Ворн.", 15)));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("пан", 19));
        assertThat(minorities(tally)).isEmpty();
    }

    // A word far from a held target (a rule's title) is no spelling of it: it is neither counted nor swept.
    @Test
    void of_heldTitleBesideAFarWordTheBookWritesMore_listsNoRival() {
        final RenderingTally tally = tallyOf(
                List.of(title("duke", "герцог")),
                List.of(
                        varied(3, "The duke came.", "%s, і Герцог.", 0),
                        varied(9, "The duke wore an anklet.", "%s, і браслет.", 12)));

        assertThat(tally.rows().getFirst().groups())
                .extracting(Group::base, Group::paragraphs)
                .containsExactly(tuple("герцог", 3));
        assertThat(minorities(tally)).isEmpty();
    }

    // A suggestion the book never writes as a word (a cut-off stem) is not pinned, even when its forms agree.
    @Test
    void of_suggestionTheBookNeverWritesAsAWord_isNotPinned() {
        final RenderingTally tally = tallyOf(
                List.of(row("Velma", "Вельм", TermType.PLACE)),
                List.of(
                        varied(2, "Velma lay ahead.", "%s, і Вельма.", 0),
                        varied(10, "They crossed Velma.", "%s, і Вельму.", 2),
                        varied(3, "The banks of Velma.", "%s, і Вельми.", 12)));

        assertThat(tally.rows().getFirst().groups()).extracting(Group::base).containsExactly("Вельм");
        assertThat(RenderingAgreement.decide(tally)).isEmpty();
    }

    @Test
    void of_emptyFeminineNameInThreeCases_isFilledWithItsNominative() {
        final RenderingTally tally = tallyOf(
                List.of(row("Velma", "", TermType.PLACE)),
                List.of(
                        varied(4, "Velma lay ahead.", "%s, і Вельма.", 0),
                        varied(5, "They crossed Velma.", "%s, і Вельму.", 4),
                        varied(6, "The banks of Velma.", "%s, і Вельми.", 9)));

        assertThat(RenderingAgreement.decide(tally)).containsExactly(new Decision("Velma", "Вельма", true));
    }

    // The book writes the name mostly in the locative; an oblique form is never pinned, so the row stays empty.
    @Test
    void of_emptyNameTheBookWritesMostlyInAnObliqueCase_isLeftEmpty() {
        final RenderingTally tally = tallyOf(
                List.of(row("Velma", "", TermType.PLACE)),
                List.of(
                        varied(2, "Velma lay ahead.", "%s, і Вельма.", 0),
                        varied(3, "They crossed Velma.", "%s, і Вельму.", 2),
                        varied(10, "They lived on Velma.", "%s, і на Вельмі.", 5),
                        varied(6, "The banks of Velma.", "%s, і Вельми.", 15)));

        assertThat(RenderingAgreement.decide(tally)).isEmpty();
    }
}
