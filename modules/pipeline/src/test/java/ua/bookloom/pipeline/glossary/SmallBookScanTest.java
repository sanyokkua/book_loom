package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.google.inject.Guice;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;

/**
 * A small book of six invented paragraphs ({@code small-book-ru.txt}) through the name scan: a few paragraphs are
 * enough for entries and their forms, and the scan sets no gender — the names reading and the review decide it (design
 * D6).
 */
class SmallBookScanTest {

    private static final String LANGUAGE = "ru";

    private static List<GlossaryEntry> scanned() {
        final List<String> paragraphs = Arrays.stream(read().split("\\R\\R+"))
                .map(String::strip)
                .filter(paragraph -> !paragraph.isEmpty())
                .toList();
        final GlossaryRepository glossary = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule())
                .getInstance(GlossaryRepository.class);
        final BookSlice slice = GlossaryTestSegments.of(paragraphs);
        return Objects.requireNonNull(
                        FrequencyScan.proposals("p1", slice.index(), slice.ordinals(), LANGUAGE, null, glossary)
                                .data())
                .seededFor(slice, LANGUAGE, null);
    }

    private static String read() {
        try (InputStream in = SmallBookScanTest.class.getResourceAsStream("small-book-ru.txt")) {
            return new String(Objects.requireNonNull(in, "small-book-ru.txt").readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // Five feminine votes follow Ведана and three masculine verbs Остромир, yet the scan writes no gender: a gender is
    // the review's to decide.
    @Test
    void scan_smallBook_givesEntriesWithNoGender() {
        assertThat(scanned())
                .filteredOn(entry -> List.of("Ведана", "Остромир").contains(entry.term()))
                .extracting(GlossaryEntry::term, GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactlyInAnyOrder(
                        tuple("Ведана", Gender.UNKNOWN, null), tuple("Остромир", Gender.UNKNOWN, null));
    }

    // Горята is named four times and its declined forms join the one entry.
    @Test
    void scan_nameWithTooLittleEvidence_staysUnknown() {
        assertThat(scanned())
                .filteredOn(entry -> "Горята".equals(entry.term()))
                .singleElement()
                .extracting(GlossaryEntry::gender, GlossaryEntry::forms)
                .containsExactly(Gender.UNKNOWN, List.of("Горяту", "Горяты"));
    }
}
