package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.SweepBook.ok;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.pipeline.proofread.DialogueSweep.Unified;
import ua.bookloom.pipeline.typography.DialogueStyle.Style;

/** Invented sentences; the book is the in-memory EPUB of the sweep fixtures, so the stored texts are read back. */
class DialogueSweepTest {

    private static final String DASH = "— Де ключ?";
    private static final String QUOTED = "«Де ключ?»";

    @TempDir
    private Path tempDir;

    private SweepBook open(final int paragraphs) {
        return SweepBook.openWith(
                tempDir,
                List.of(IntStream.range(0, paragraphs)
                        .mapToObj(index -> "\"Where is the key?\"")
                        .toList()));
    }

    private static String id(final int index) {
        return "ch01.xhtml:" + index;
    }

    private static void decideAll(final SweepBook book, final List<String> texts) {
        IntStream.range(0, texts.size()).forEach(index -> book.decide(id(index), texts.get(index), texts.get(index)));
    }

    private static List<String> mixed(final int dash, final int quoted) {
        return java.util.stream.Stream.concat(
                        java.util.stream.Stream.generate(() -> DASH).limit(dash),
                        java.util.stream.Stream.generate(() -> QUOTED).limit(quoted))
                .toList();
    }

    private static Unified unify(final SweepBook book, final String language) {
        return ok(new DialogueSweep(
                        book.desk().segments(),
                        new RevisionWriter(book.desk().segments(), book.desk().deferrals()))
                .unify(book.desk().projectId(), book.document(), Set.of(), book.gate(language), language));
    }

    @Test
    void unify_twelveDashThreeQuoted_rewritesTheThree() {
        final SweepBook book = open(15);
        decideAll(book, mixed(12, 3));

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.DASH, 12, 3, 3, 0));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo(DASH);
        assertThat(book.stored(id(14)).status()).isEqualTo(SegmentStatus.ACCEPTED);
    }

    @Test
    void unify_tieInUkrainian_takesDash() {
        final SweepBook book = open(20);
        decideAll(book, mixed(10, 10));

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.DASH, 10, 10, 10, 0));
    }

    @Test
    void unify_sixSpeechParagraphsInEnglish_keepsQuotes() {
        final SweepBook book = open(6);
        decideAll(book, List.of("“Where?”", "“Here.”", "“Why?”", "“No.”", "“Yes.”", "— Where?"));

        final Unified result = unify(book, "en");

        assertThat(result.style()).isEqualTo(Style.QUOTES);
        assertThat(result.rewritten()).isZero();
        assertThat(result.left()).isEqualTo(1);
        assertThat(book.stored(id(5)).machineTarget()).isEqualTo("— Where?");
    }

    @Test
    void unify_personEdited_isLeft() {
        final SweepBook book = open(15);
        decideAll(book, mixed(12, 3));
        book.edit(id(13), QUOTED, QUOTED);

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.DASH, 12, 3, 2, 1));

        assertThat(book.stored(id(13)).userTarget()).isEqualTo(QUOTED);
        assertThat(book.openDeferrals()).isEmpty();
    }

    // The owner's rule: machine text the person reviewed is never changed silently.
    @Test
    void unify_reviewedParagraph_keepsItsQuotesAndIsLeft() {
        final SweepBook book = open(15);
        decideAll(book, mixed(12, 3));
        book.review(id(13));

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.DASH, 12, 3, 2, 1));

        assertThat(book.stored(id(13)).machineTarget()).isEqualTo(QUOTED);
        assertThat(book.openDeferrals()).isEmpty();
    }

    @Test
    void unify_rewriteWouldUnbalanceQuotes_isLeft() {
        final SweepBook book = open(13);
        final List<String> texts = new java.util.ArrayList<>(mixed(12, 0));
        texts.add("«Іди, — сказав він, — „додому“.");
        decideAll(book, texts);

        assertThat(unify(book, "uk").rewritten()).isZero();

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo("«Іди, — сказав він, — „додому“.");
    }

    @Test
    void unify_shapeNotSupported_isLeftAndCounted() {
        final SweepBook book = open(13);
        final String narrated = "Він озирнувся й тихо спитав: «Де ключ?» Ніхто не відповів.";
        final List<String> texts = new java.util.ArrayList<>(mixed(12, 0));
        texts.add(narrated);
        decideAll(book, texts);

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.DASH, 12, 1, 0, 1));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo(narrated);
    }

    // A real parse of lines joined by <br />: each line after a break is a segment that starts with a newline.
    @Test
    void unify_dashLinesAfterLineBreaks_countAsDash() {
        final SweepBook book = SweepBook.openWith(
                tempDir,
                List.of(List.of("He was silent."
                        + "<br />\n— Where is the key?".repeat(12)
                        + "<br />\n\"Where is the key?\"".repeat(11))));
        assertThat(book.segment(id(1)).masked()).isEqualTo("\n— Where is the key?");
        IntStream.rangeClosed(1, 23).forEach(index -> {
            final String text = index <= 12 ? "\n— Де ключ?" : "\n«Де ключ?»";
            book.decide(id(index), text, text);
        });

        final Unified unified = unify(book, "uk");

        assertThat(List.of(unified.style(), unified.dashParagraphs())).containsExactly(Style.DASH, 12);
    }

    private static SweepBook quoteBookWith(final Path directory, final String lastSource) {
        final List<String> sources =
                new java.util.ArrayList<>(java.util.Collections.nCopies(12, "\"Where is the key?\""));
        sources.add(lastSource);
        return SweepBook.openWith(directory, List.of(sources));
    }

    private static void decideQuotedAndLast(final SweepBook book, final String last) {
        final List<String> texts = new java.util.ArrayList<>(mixed(0, 12));
        texts.add(last);
        decideAll(book, texts);
    }

    // The source ends in narration after its closing quote; quoting the whole dash line would swallow that narration.
    @Test
    void unify_sourceEndsInNarrationButTheQuotesWouldEndTheParagraph_isLeft() {
        final SweepBook book =
                quoteBookWith(tempDir, "\"Not now.\" Gathering my courage, I opened the door. It creaked!");
        final String dash = "— Не зараз. Зібравши мужність, я відчинив двері. Вони рипнули!";
        decideQuotedAndLast(book, dash);

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.QUOTES, 1, 12, 0, 1));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo(dash);
    }

    @Test
    void unify_sourceEndsInNarrationAndTheQuotesKeepIt_isRewritten() {
        final SweepBook book = quoteBookWith(tempDir, "\"Too much noise spoils sleep,\" she said.");
        decideQuotedAndLast(book, "— Забагато шуму псує сон, — сказала вона.");

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.QUOTES, 1, 12, 1, 0));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo("«Забагато шуму псує сон», — сказала вона.");
    }

    @Test
    void unify_sourceEndsInAQuote_isRewrittenAsBefore() {
        final SweepBook book = quoteBookWith(tempDir, "\"Not now. The door is locked!\"");
        decideQuotedAndLast(book, "— Не зараз. Двері замкнені!");

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.QUOTES, 1, 12, 1, 0));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo("«Не зараз. Двері замкнені!»");
    }

    // Narration, then speech after a dash on the same line: no line opens with a dash, so it is neither style.
    @Test
    void unify_narrationThenMidLineDash_isNeitherCountedNorRewritten() {
        final SweepBook book = quoteBookWith(tempDir, "He sighed. \"Where is the key? I have looked everywhere.\"");
        final String narrated = "Він зітхнув. — Де ключ? Я шукав усюди.";
        decideQuotedAndLast(book, narrated);

        assertThat(unify(book, "uk")).isEqualTo(new Unified(Style.QUOTES, 0, 12, 0, 0));

        assertThat(book.stored(id(12)).machineTarget()).isEqualTo(narrated);
    }
}
