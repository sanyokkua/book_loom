package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.inject.Guice;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.document.DocumentModule;

/** The panel draw over the invented mini book: the seed freezes the ids, and a pool too small fails by name. */
class PanelDrawTest {

    private static final List<String> FROZEN =
            List.of("OEBPS/ch0.xhtml:3", "OEBPS/ch0.xhtml:7", "OEBPS/ch1.xhtml:1", "OEBPS/ch1.xhtml:13");

    // Hand-checked against the mini book (ids count from 0): speech are m04 and m26 of its four speech paragraphs
    // (m04, m23, m25, m26); plain are m08 and m14. Headings, the note and the short m29/m30 never qualify.
    private static final List<String> SPEECH = List.of("OEBPS/ch0.xhtml:3", "OEBPS/ch1.xhtml:13");
    ;

    @TempDir
    private Path work;

    private Document miniBook() throws IOException {
        final Path epub = MiniBook.load(MiniBook.MINI_EN).writeEpub(work);
        return ExportedBooks.open(Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class), epub);
    }

    // Proves the frozen draw: two speech and two plain paragraphs of 12+ words, in reading order, the same every time.
    @Test
    void draw_miniBookSeed20261114TwoPerKind_returnsTheFrozenIdsInReadingOrder() throws IOException {
        final Document book = miniBook();

        final PanelSample first = PanelDraw.draw(book, "en", PanelDraw.SEED, 2);
        final PanelSample second = PanelDraw.draw(book, "en", PanelDraw.SEED, 2);

        assertThat(first.seed()).isEqualTo(PanelDraw.SEED);
        assertThat(first.segmentIds()).containsExactlyElementsOf(FROZEN);
        assertThat(first.segmentIds()).filteredOn(SPEECH::contains).containsExactlyElementsOf(SPEECH);
        assertThat(second).isEqualTo(first);
    }

    // Proves a short pool is reported by kind and count, never padded from the other kind.
    @Test
    void draw_tooFewSpeechParagraphs_failsNamingTheKind() throws IOException {
        final Document book = miniBook();

        assertThatThrownBy(() -> PanelDraw.draw(book, "en", PanelDraw.SEED, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("speech");
    }

    // A dash followed by a no-break space is dialogue in the owner's Russian text; QuotedSpans reads only plain spaces.
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "\u2013\u00A0Мы пойдём туда завтра утром, сказал он тихо.|true",
                "\u2014\u202FМы пойдём туда завтра утром, сказал он тихо.|true",
                "Мы пошли туда на следующее утро и долго молчали по дороге.|false"
            })
    void isSpeech_dashThenNoBreakSpace_isSpeech(final String text, final boolean expected) {
        assertThat(PanelDraw.isSpeech(text, "ru")).isEqualTo(expected);
    }
}
