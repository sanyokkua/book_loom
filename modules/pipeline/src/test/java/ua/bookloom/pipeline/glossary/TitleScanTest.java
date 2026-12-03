package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.google.inject.Guice;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;

/** The scan's title half: which forms of address a book uses often enough, and what each row is given. */
class TitleScanTest {

    private static final String PROJECT = "p1";

    private final GlossaryRepository glossary = Guice.createInjector(
                    new DocumentModule(), new InMemoryPersistenceModule())
            .getInstance(GlossaryRepository.class);

    private static List<String> copies(final String line, final int times) {
        return Collections.nCopies(times, line);
    }

    private List<GlossaryEntry> scan(
            final List<String> lines,
            @Nullable final String source,
            final String target,
            final List<GlossaryEntry> names) {
        final BookSlice book = GlossaryTestSegments.of(lines);
        return Objects.requireNonNull(
                TitleScan.addTo(PROJECT, book.index(), book.ordinals(), source, target, glossary, names)
                        .data());
    }

    // The row is lower case, of kind title, with no gender, and its target is the pair's rendering, pinned by rule.
    @Test
    @SuppressWarnings("UnicodeInCode") // the name states the rendering
    void titles_mrFourTimesEnglishToUkrainian_isPinnedRuleRowПан() {
        final List<GlossaryEntry> rows = scan(copies("Mr. Hale waited at the gate.", 4), "en", "uk", List.of());

        assertThat(rows)
                .extracting(
                        GlossaryEntry::term,
                        GlossaryEntry::target,
                        GlossaryEntry::targetState,
                        GlossaryEntry::targetOrigin,
                        GlossaryEntry::type,
                        GlossaryEntry::gender)
                .containsExactly(tuple("mr", "пан", TargetState.PINNED, Origin.RULE, TermType.TITLE, Gender.UNKNOWN));
    }

    // Two uses are below the floor of three.
    @Test
    void titles_twoUses_proposesNothing() {
        assertThat(scan(copies("Mrs. Hale waited at the gate.", 2), "en", "uk", List.of()))
                .isEmpty();
    }

    // A row the person removed is never brought back by a later scan.
    @Test
    void titles_removedByThePerson_isNotProposed() {
        final GlossaryEntry sir =
                GlossaryEntry.of("p1:sir", PROJECT, "sir", "сер", TermType.TITLE, Gender.UNKNOWN, false);
        glossary.add(sir);
        glossary.remove(PROJECT, sir.id());

        assertThat(scan(copies("Yes, sir, the gate is shut.", 4), "en", "uk", List.of()))
                .isEmpty();
    }

    // With no rendering in the pair's data the row is still proposed, with no target, for the book to fill later.
    @Test
    void titles_pairWithoutData_proposesTheRowWithNoTarget() {
        final List<GlossaryEntry> rows = scan(copies("Captain Hale waited at the gate.", 3), "en", "uk", List.of());

        assertThat(rows)
                .extracting(GlossaryEntry::term, GlossaryEntry::target, GlossaryEntry::type)
                .containsExactly(tuple("captain", null, TermType.TITLE));
    }

    // Without a source language no title list is chosen, so none is proposed.
    @Test
    void titles_noSourceLanguage_proposesNothing() {
        assertThat(scan(copies("Mr. Hale waited at the gate.", 4), null, "uk", List.of()))
                .isEmpty();
    }

    // A title the glossary holds already is left alone.
    @Test
    void titles_heldRow_isNotProposedAgain() {
        glossary.add(GlossaryEntry.of("p1:mr", PROJECT, "mr", "містер", TermType.TITLE, Gender.UNKNOWN, false));

        assertThat(scan(copies("Mr. Hale waited at the gate.", 4), "en", "uk", List.of()))
                .isEmpty();
    }

    // A name proposal with the title's key is dropped and the title row is kept.
    @Test
    void titles_nameProposalWithTheSameKey_isReplacedByTheTitleRow() {
        final GlossaryEntry name =
                GlossaryEntry.of("p1:Mr", PROJECT, "Mr", null, TermType.OTHER, Gender.UNKNOWN, false);

        final List<GlossaryEntry> rows = scan(copies("Mr. Hale waited at the gate.", 4), "en", "uk", List.of(name));

        assertThat(rows)
                .extracting(GlossaryEntry::term, GlossaryEntry::type)
                .containsExactly(tuple("mr", TermType.TITLE));
    }
}
