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
}
