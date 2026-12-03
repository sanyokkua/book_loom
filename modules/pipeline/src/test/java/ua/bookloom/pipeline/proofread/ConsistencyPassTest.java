package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;

/** Invented names only; the glossary is the in-memory store, so the pin is read back as stored. */
class ConsistencyPassTest {

    private static List<String> ids(final int from, final int to) {
        return IntStream.range(from, to).mapToObj(at -> "c:" + at).toList();
    }

    @Test
    void pin_agreedSuggestedRow_isStoredPinnedWithBookOrigin() {
        final GlossaryRepository glossary =
                Guice.createInjector(new InMemoryPersistenceModule()).getInstance(GlossaryRepository.class);
        final GlossaryEntry suggested = GlossaryEntry.of(
                        "id-Hale", "p", "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                .withSuggestedTarget("Хейл");
        glossary.add(suggested);
        final RenderingTally tally = new RenderingTally(List.of(new Row(
                suggested, 20, 20, List.of(new Group("Гейл", ids(0, 19)), new Group("Хейл", ids(19, 20))))));

        final ConsistencyPass.Pinned pinned = Objects.requireNonNull(
                new ConsistencyPass(glossary, "p").pin(tally).data(), "pinned");

        assertThat(glossary.findByTerm("p", "Hale").data())
                .hasValueSatisfying(stored -> assertThat(stored)
                        .extracting(GlossaryEntry::target, GlossaryEntry::targetState, GlossaryEntry::targetOrigin)
                        .containsExactly("Гейл", TargetState.PINNED, Origin.BOOK));
        assertThat(pinned.minorities()).containsExactly(new RenderingAgreement.Minority("Hale", "c:19", "Хейл"));
    }

    private static GlossaryEntry hale() {
        return GlossaryEntry.of("id-Hale", "p", "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false);
    }

    /** The row as counted, the row as stored when the pass writes, and what the pass reported. */
    private record Run(ConsistencyPass.Pinned pinned, GlossaryEntry stored) {}

    private static Run pin(final GlossaryEntry counted, final GlossaryEntry stored, final Group... groups) {
        final GlossaryRepository glossary =
                Guice.createInjector(new InMemoryPersistenceModule()).getInstance(GlossaryRepository.class);
        glossary.add(stored);
        final int rendered =
                List.of(groups).stream().mapToInt(Group::paragraphs).sum();
        final RenderingTally tally = new RenderingTally(List.of(new Row(counted, rendered, rendered, List.of(groups))));
        final ConsistencyPass.Pinned pinned = Objects.requireNonNull(
                new ConsistencyPass(glossary, "p").pin(tally).data(), "pinned");
        return new Run(
                pinned,
                Objects.requireNonNull(glossary.findByTerm("p", counted.term()).data(), "found")
                        .orElseThrow());
    }

    @Test
    void pin_lockedRow_isLeftAloneAndNotCounted() {
        final GlossaryEntry locked = hale().withTarget("Хейл").withLocked(true);

        final Run run = pin(locked, locked, new Group("Гейл", ids(0, 19)), new Group("Хейл", ids(19, 20)));

        assertThat(run.stored()).isEqualTo(locked);
        assertThat(run.pinned().changed()).isEmpty();
    }

    @Test
    void pin_personPinnedTheRowAfterTheTally_isLeftAloneAndNotCounted() {
        final GlossaryEntry personsPin = hale().withTarget("Гейл");

        final Run run = pin(
                hale().withSuggestedTarget("Хейл"),
                personsPin,
                new Group("Гейл", ids(0, 19)),
                new Group("Хейл", ids(19, 20)));

        assertThat(run.stored()).isEqualTo(personsPin);
        assertThat(run.pinned().changed()).isEmpty();
    }

    @Test
    void pin_rowSuggestedTheSameAfterTheTally_isNotCounted() {
        final GlossaryEntry velk =
                GlossaryEntry.of("id-Velk", "p", "Velk", null, TermType.PLACE, Gender.UNKNOWN, false);
        final GlossaryEntry suggested = velk.withSuggestedTarget("Велк");

        final Run run = pin(velk, suggested, new Group("Велк", ids(0, 15)), new Group("Вельк", ids(15, 26)));

        assertThat(run.stored()).isEqualTo(suggested);
        assertThat(run.pinned().changed()).isEmpty();
    }
}
