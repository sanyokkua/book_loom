package ua.bookloom.persistence.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamesCommit;
import ua.bookloom.api.project.PrepareState;
import ua.bookloom.api.project.TermType;

/**
 * The names step's commit in both adapters: its removals, changes, additions and deferrals are stored with the mark
 * that the step finished, or nothing is. The names are invented.
 */
public abstract class NamesCommitContractTest extends CheckpointContractTest {

    // Proves the whole commit lands: every list is applied and the project's mark is set.
    @Test
    void commitNames_removedChangedAddedAndDeferrals_areAllStoredAndNamesDoneIsSet() {
        givenProjects("p1");
        seedGlossary();
        final Deferral deferral = deferral("d1");

        final Result<Integer> result = checkpointPort()
                .commitNames(new NamesCommit(
                        "p1",
                        List.of("e1"),
                        List.of(entry("e2", "Ярина").withTarget("Ярина")),
                        List.of(entry("e4", "Мирон")),
                        List.of(deferral)));

        assertThat(result.data()).isEqualTo(4);
        assertThat(glossaryRepository().all("p1").data())
                .extracting(GlossaryEntry::id, GlossaryEntry::target)
                .containsExactlyInAnyOrder(tuple("e2", "Ярина"), tuple("e3", null), tuple("e4", null));
        assertThat(glossaryRepository().wasRemoved("p1", "Велемир").data()).isTrue();
        assertThat(deferralRepository().open("p1").data()).containsExactly(deferral);
        assertThat(projectRepository().find("p1").data())
                .hasValueSatisfying(p -> assertThat(p.prepare()).isEqualTo(new PrepareState(false, true)));
    }

    // Proves a refusal is total: one unknown changed id leaves the other lists and the mark unwritten.
    @Test
    void commitNames_unknownChangedEntry_returnsValidationAndWritesNothing() {
        givenProjects("p1");
        seedGlossary();
        final List<GlossaryEntry> before = glossaryRepository().all("p1").data();

        final Result<Integer> result = checkpointPort()
                .commitNames(new NamesCommit(
                        "p1",
                        List.of("e1"),
                        List.of(entry("e2", "Ярина").withTarget("Ярина"), entry("nope", "Хтось")),
                        List.of(entry("e4", "Мирон")),
                        List.of(deferral("d1"))));

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.validation);
        assertThat(glossaryRepository().all("p1").data()).containsExactlyElementsOf(before);
        assertThat(glossaryRepository().wasRemoved("p1", "Велемир").data()).isFalse();
        assertThat(deferralRepository().open("p1").data()).isEmpty();
        assertThat(projectRepository().find("p1").data())
                .hasValueSatisfying(p -> assertThat(p.prepare()).isEqualTo(PrepareState.none()));
    }

    // Proves a second commit does not clear the mark, and a brief step already finished stays finished.
    @Test
    void commitNames_secondCommit_keepsNamesDone() {
        givenProjects("p1");
        final NamesCommit first =
                new NamesCommit("p1", List.of(), List.of(), List.of(entry("e1", "Велемир")), List.of());
        final NamesCommit second =
                new NamesCommit("p1", List.of(), List.of(), List.of(entry("e2", "Ярина")), List.of());

        checkpointPort().commitNames(first);
        checkpointPort().commitNames(second);

        assertThat(projectRepository().find("p1").data())
                .hasValueSatisfying(p -> assertThat(p.prepare().namesDone()).isTrue());
        assertThat(glossaryRepository().all("p1").data())
                .extracting(GlossaryEntry::id)
                .containsExactly("e1", "e2");
    }

    // Proves a project that is not stored is refused, so no glossary is written under a missing project.
    @Test
    void commitNames_projectNotStored_returnsValidationAndWritesNothing() {
        final Result<Integer> result = checkpointPort()
                .commitNames(
                        new NamesCommit("ghost", List.of(), List.of(), List.of(entry("e1", "Велемир")), List.of()));

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.validation);
        assertThat(glossaryRepository().all("ghost").data()).isEmpty();
    }

    private void seedGlossary() {
        final GlossaryRepository glossary = glossaryRepository();
        glossary.add(entry("e1", "Велемир"));
        glossary.add(entry("e2", "Ярина"));
        glossary.add(entry("e3", "Орест"));
    }

    private static Deferral deferral(final String id) {
        return new Deferral(id, "p1", "ch1:0", DeferralReason.TERM, "Ярина", null, null, "Ярина");
    }

    private static GlossaryEntry entry(final String id, final String term) {
        return GlossaryEntry.of(id, "p1", term, null, TermType.CHARACTER, Gender.UNKNOWN, false);
    }
}
