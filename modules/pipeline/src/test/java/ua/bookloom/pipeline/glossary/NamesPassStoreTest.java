package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static ua.bookloom.pipeline.glossary.GlossaryServiceFixtures.PROJECT;

import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.PrepareState;
import ua.bookloom.pipeline.RecordingCheckpoint;
import ua.bookloom.pipeline.project.OpenProjects;

/**
 * How the names pass writes what it decided (15i review): a rendering it changes and locks over segments already decided leaves a term deferral, as the
 * person's edit does, and its whole result is one commit that a refusal leaves unwritten. The book is invented ({@link NamesPassFixture}).
 */
class NamesPassStoreTest {

    private final NamesPassFixture fixture = new NamesPassFixture();
    private final NamesPassTestBase base = new NamesPassTestBase() {};

    @AfterEach
    void clearInterrupt() {
        Thread.interrupted();
    }

    private void seeded(final String target) {
        fixture.open(NamesPassFixture.brief(target, NamePolicy.TRANSLITERATE));
        fixture.seedOpenNames().seedPersonsEntries();
    }

    // IF the pass wrote its renderings past the glossary service, THEN a name it locks with a new rendering over
    // segments already decided would leave them holding the old one with nothing to revise them.
    @Test
    void run_lockedRenderingChangedOverADecidedSegment_recordsATermDeferral() {
        seeded("de");
        fixture.glossary.update(PROJECT, "Brann", entry -> entry.withSuggestedTarget("Bran"));
        fixture.injector
                .getInstance(SegmentRepository.class)
                .saveAll(PROJECT, List.of(GlossaryServiceFixtures.decided("ch1:0", "Bran ging fort.")));

        final var result = fixture.pass().run(PROJECT, base.model().suggests("Brann", "Brann"), null, event -> {});

        assertThat(result.isOk()).as("%s", result.error()).isTrue();
        assertThat(fixture.injector
                        .getInstance(DeferralRepository.class)
                        .open(PROJECT)
                        .data())
                .extracting(Deferral::reason, Deferral::segmentId, Deferral::waitingOn, Deferral::replacedRendering)
                .containsExactly(tuple(DeferralReason.TERM, "ch1:0", "Brann", "Bran"));
    }

    // Proves the pass's result is one commit: its lists, its deferral and the mark arrive together.
    @Test
    void store_passResult_isOneCommitThatMarksNamesDone() {
        seeded("uk");
        final GlossaryEntry brann = held("Brann");
        final GlossaryEntry zorbo = held("Zorbo");
        final EntryChanges<GlossaryEntry> names = new EntryChanges<>(
                List.of(NamesPassFixture.untyped("Quillfeather")),
                List.of(new EntryChanges.Removal<>(zorbo, null)),
                List.of(new EntryChanges.Change<>(brann, brann.withSuggestedTarget("Бранн"), null)));
        final RecordingCheckpoint checkpoint =
                new RecordingCheckpoint(fixture.injector.getInstance(CheckpointPort.class));

        final var stored = store(checkpoint).store(PROJECT, names);

        assertThat(stored.isOk()).as("%s", stored.error()).isTrue();
        assertThat(checkpoint.namesCommits()).singleElement().satisfies(commit -> {
            assertThat(commit.removedEntryIds()).containsExactly(zorbo.id());
            assertThat(commit.changed()).extracting(GlossaryEntry::id).containsExactly(brann.id());
            assertThat(commit.added()).extracting(GlossaryEntry::term).containsExactly("Quillfeather");
        });
        assertThat(checkpoint.chunkCommits()).isEmpty();
        assertThat(prepareNow().namesDone()).isTrue();
        assertThat(fixture.glossaryNow())
                .extracting(GlossaryEntry::term)
                .contains("Quillfeather")
                .doesNotContain("Zorbo");
    }

    // IF the commit is refused, THEN the glossary would hold some of the pass's changes or the mark would be set.
    @Test
    void store_commitRefused_leavesGlossaryAndMarkUntouched() {
        seeded("uk");
        final List<GlossaryEntry> glossaryBefore = fixture.glossaryNow();
        final GlossaryEntry unknown = NamesPassFixture.untyped("Nowhere");
        final EntryChanges<GlossaryEntry> names = new EntryChanges<>(
                List.of(NamesPassFixture.untyped("Quillfeather")),
                List.of(new EntryChanges.Removal<>(held("Zorbo"), null)),
                List.of(new EntryChanges.Change<>(unknown, unknown.withSuggestedTarget("Ніде"), null)));

        final var stored = store(new RecordingCheckpoint(fixture.injector.getInstance(CheckpointPort.class)))
                .store(PROJECT, names);

        assertThat(Objects.requireNonNull(stored.error()).code()).isEqualTo(ErrorCode.validation);
        assertThat(fixture.glossaryNow()).containsExactlyInAnyOrderElementsOf(glossaryBefore);
        assertThat(prepareNow()).isEqualTo(PrepareState.none());
    }

    private NamesPassStore store(final CheckpointPort checkpoint) {
        return new NamesPassStore(
                checkpoint,
                fixture.injector.getInstance(SegmentRepository.class),
                fixture.injector.getInstance(OpenProjects.class),
                "uk");
    }

    private GlossaryEntry held(final String term) {
        return fixture.glossaryNow().stream()
                .filter(entry -> entry.term().equals(term))
                .findFirst()
                .orElseThrow();
    }

    private PrepareState prepareNow() {
        return Objects.requireNonNull(fixture.injector
                        .getInstance(ProjectRepository.class)
                        .find(PROJECT)
                        .data())
                .orElseThrow()
                .prepare();
    }
}
