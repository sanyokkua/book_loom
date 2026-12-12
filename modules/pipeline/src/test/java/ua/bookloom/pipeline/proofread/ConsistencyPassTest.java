package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.SweepBook.HALE_LEFT;
import static ua.bookloom.pipeline.proofread.SweepBook.SAM_DOOR;
import static ua.bookloom.pipeline.proofread.SweepBook.SAM_MET_HALE;
import static ua.bookloom.pipeline.proofread.SweepBook.ok;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;
import ua.bookloom.pipeline.review.ReviewFixtures.Desk;

/** Invented names only; the glossary is the in-memory store, so the pin is read back as stored. */
class ConsistencyPassTest {

    private static final String DASH = "— Де ключ?";
    private static final String QUOTED = "«Де ключ?»";

    private static ConsistencyPass passOver(final Injector injector) {
        return new ConsistencyPass(
                injector.getInstance(GlossaryRepository.class),
                injector.getInstance(DeferralRepository.class),
                new CodeSweep(
                        injector.getInstance(SegmentRepository.class),
                        injector.getInstance(DeferralRepository.class),
                        injector.getInstance(GlossaryRepository.class)),
                new DialogueSweep(
                        injector.getInstance(SegmentRepository.class),
                        new RevisionWriter(
                                injector.getInstance(SegmentRepository.class),
                                injector.getInstance(DeferralRepository.class))),
                "p");
    }

    private static List<String> ids(final int from, final int to) {
        return IntStream.range(from, to).mapToObj(at -> "c:" + at).toList();
    }

    @Test
    void pin_agreedSuggestedRow_isStoredPinnedWithBookOrigin() {
        final Injector injector = Guice.createInjector(new InMemoryPersistenceModule());
        final GlossaryRepository glossary = injector.getInstance(GlossaryRepository.class);
        final GlossaryEntry suggested = GlossaryEntry.of(
                        "id-Hale", "p", "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                .withSuggestedTarget("Хейл");
        glossary.add(suggested);
        final RenderingTally tally = new RenderingTally(
                List.of(new Row(
                        suggested,
                        20,
                        20,
                        List.of(new Group("Гейл", ids(0, 19), true), new Group("Хейл", ids(19, 20), true)))),
                20,
                0,
                0);

        final ConsistencyPass.Pinned pinned =
                Objects.requireNonNull(passOver(injector).pin(tally).data(), "pinned");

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
        final Injector injector = Guice.createInjector(new InMemoryPersistenceModule());
        final GlossaryRepository glossary = injector.getInstance(GlossaryRepository.class);
        glossary.add(stored);
        final int rendered =
                List.of(groups).stream().mapToInt(Group::paragraphs).sum();
        final RenderingTally tally =
                new RenderingTally(List.of(new Row(counted, rendered, rendered, List.of(groups))), rendered, 0, 0);
        final ConsistencyPass.Pinned pinned =
                Objects.requireNonNull(passOver(injector).pin(tally).data(), "pinned");
        return new Run(
                pinned,
                Objects.requireNonNull(glossary.findByTerm("p", counted.term()).data(), "found")
                        .orElseThrow());
    }

    @Test
    void pin_lockedRow_isLeftAloneAndNotCounted() {
        final GlossaryEntry locked = hale().withTarget("Хейл").withLocked(true);

        final Run run = pin(locked, locked, new Group("Гейл", ids(0, 19), true), new Group("Хейл", ids(19, 20), true));

        assertThat(run.stored()).isEqualTo(locked);
        assertThat(run.pinned().changed()).isEmpty();
    }

    @Test
    void pin_personPinnedTheRowAfterTheTally_isLeftAloneAndNotCounted() {
        final GlossaryEntry personsPin = hale().withTarget("Гейл");

        final Run run = pin(
                hale().withSuggestedTarget("Хейл"),
                personsPin,
                new Group("Гейл", ids(0, 19), true),
                new Group("Хейл", ids(19, 20), true));

        assertThat(run.stored()).isEqualTo(personsPin);
        assertThat(run.pinned().changed()).isEmpty();
    }

    @Test
    void pin_rowSuggestedTheSameAfterTheTally_isNotCounted() {
        final GlossaryEntry velk =
                GlossaryEntry.of("id-Velk", "p", "Velk", null, TermType.PLACE, Gender.UNKNOWN, false);
        final GlossaryEntry suggested = velk.withSuggestedTarget("Велк");

        final Run run =
                pin(velk, suggested, new Group("Велк", ids(0, 15), true), new Group("Вельк", ids(15, 26), true));

        assertThat(run.stored()).isEqualTo(suggested);
        assertThat(run.pinned().changed()).isEmpty();
    }

    @TempDir
    private Path tempDir;

    private SweepBook book;
    private ConsistencyPass pass;

    @BeforeEach
    void openBook() {
        book = SweepBook.open(tempDir);
        final Desk desk = book.desk();
        pass = new ConsistencyPass(
                desk.glossary(),
                desk.deferrals(),
                new CodeSweep(desk.segments(), desk.deferrals(), desk.glossary()),
                new DialogueSweep(desk.segments(), new RevisionWriter(desk.segments(), desk.deferrals())),
                desk.projectId());
    }

    private void pinBrenz() {
        book.add(book.character("Brenz", "Бренз", Gender.MALE, false));
    }

    private ConsistencyPass.Fixed sweep(final RenderingAgreement.Minority... minorities) {
        return ok(pass.sweep(List.of(minorities), book.document(), book.gate(), "uk"));
    }

    private static RenderingAgreement.Minority minority(final String segmentId) {
        return new RenderingAgreement.Minority("Brenz", segmentId, "Бренс");
    }

    @Test
    void sweep_secondSpellingInGenitive_isReplacedInTheSameCase() {
        pinBrenz();
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(HALE_LEFT), Set.of(), Set.of(), Set.of()));
        assertThat(book.stored(HALE_LEFT).machineTarget()).isEqualTo("Бренза не було вдома.");
        assertThat(book.openDeferrals()).isEmpty();
    }

    @Test
    void sweep_personEditedParagraph_getsAProposal() {
        pinBrenz();
        book.edit(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed)
                .isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(HALE_LEFT), Set.of(), Set.of(HALE_LEFT)));
        assertThat(book.stored(HALE_LEFT).userTarget()).isEqualTo("Бренса не було вдома.");
        assertThat(book.openDeferrals())
                .singleElement()
                .extracting(Deferral::proposal)
                .isEqualTo("Бренза не було вдома.");
    }

    // The owner's rule: machine text the person reviewed is never changed silently, so the fix waits as a proposal.
    @Test
    void sweep_reviewedParagraph_getsAProposalAndKeepsItsText() {
        pinBrenz();
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");
        book.review(HALE_LEFT);

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed)
                .isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(HALE_LEFT), Set.of(), Set.of(HALE_LEFT)));
        assertThat(book.stored(HALE_LEFT).machineTarget()).isEqualTo("Бренса не було вдома.");
        assertThat(book.openDeferrals())
                .singleElement()
                .extracting(Deferral::proposal)
                .isEqualTo("Бренза не було вдома.");
    }

    @Test
    void acceptProposal_reviewedParagraphWithASweptSpelling_appliesItAsTheEdit() {
        pinBrenz();
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");
        book.review(HALE_LEFT);
        sweep(minority(HALE_LEFT));

        final SegmentRecord applied = ok(book.desk()
                .reviewDesk(ReviewMode.ASSISTED)
                .acceptProposal(book.desk().projectId(), HALE_LEFT));

        assertThat(applied.userTarget()).isEqualTo("Бренза не було вдома.");
        assertThat(book.openDeferrals()).isEmpty();
    }

    @Test
    void sweep_sourceDoesNotNameTheRow_isUntouched() {
        pinBrenz();
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");
        book.decide(SAM_MET_HALE, "Бренса не було вдома.", "Бренса не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(HALE_LEFT), Set.of(), Set.of(), Set.of()));
        assertThat(book.stored(SAM_MET_HALE).machineTarget()).isEqualTo("Бренса не було вдома.");
        assertThat(book.openDeferrals()).isEmpty();
    }

    // The stored target lost its tags, so the real gate refuses the swept text.
    @Test
    void sweep_gateRefuses_countsNotFixed() {
        pinBrenz();
        book.decide(SAM_DOOR, "Бренса відчинив старі двері.", "Бренса відчинив старі двері.");

        final ConsistencyPass.Fixed fixed = sweep(minority(SAM_DOOR));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(), Set.of(SAM_DOOR), Set.of(SAM_DOOR)));
        assertThat(book.stored(SAM_DOOR).machineTarget()).isEqualTo("Бренса відчинив старі двері.");
    }

    @Test
    void sweep_minorityThatFoldsEqualToThePinnedSpelling_isReplaced() {
        pinBrenz();
        final List<String> ids = IntStream.range(0, 14)
                .mapToObj(at -> (at < 9 ? "ch01.xhtml:" + at : "ch02.xhtml:" + (at - 9)))
                .toList();
        ids.forEach(id -> book.decide(id, "Бренс і Бренса там були.", "Бренс і Бренса там були."));

        final ConsistencyPass.Fixed fixed =
                sweep(ids.stream().map(ConsistencyPassTest::minority).toArray(RenderingAgreement.Minority[]::new));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.copyOf(ids), Set.of(), Set.of(), Set.of()));
        assertThat(ids)
                .allSatisfy(id -> assertThat(book.stored(id).machineTarget()).isEqualTo("Бренз і Бренза там були."));
    }

    // A minority whose forms hold no case of the pinned target would be replaced by the bare target whatever its case
    // (свого Бренз), so the paragraph is left and counted not fixed.
    @Test
    void sweep_minorityWithNoCaseOfThePinnedTarget_isLeftAndCountedNotFixed() {
        pinBrenz();
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(new RenderingAgreement.Minority("Brenz", HALE_LEFT, "Бренса"));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(), Set.of(), Set.of(HALE_LEFT)));
        assertThat(book.stored(HALE_LEFT).machineTarget()).isEqualTo("Бренса не було вдома.");
        assertThat(book.openDeferrals()).isEmpty();
    }

    // One paragraph, two rows: the swept spelling does not make it fixed while the other is left; it counts once.
    @Test
    void sweep_paragraphWithASweptAndALeftMinority_countsOnceNotFixed() {
        pinBrenz();
        book.add(book.character("Vorn", "Ворн", Gender.MALE, false));
        book.decide(HALE_LEFT, "Бренс і Ворна не було вдома.", "Бренс і Ворна не було вдома.");

        final ConsistencyPass.Fixed fixed =
                sweep(minority(HALE_LEFT), new RenderingAgreement.Minority("Vorn", HALE_LEFT, "Ворна"));

        assertThat(fixed.fixed()).isEmpty();
        assertThat(fixed.notFixed()).containsExactly(HALE_LEFT);
    }

    // The deferral is resolved unswept when the paragraph no longer holds the spelling; it still counts, as not fixed.
    @Test
    void sweep_minorityTheParagraphNoLongerHolds_countsNotFixed() {
        pinBrenz();
        book.decide(HALE_LEFT, "Його не було вдома.", "Його не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(), Set.of(), Set.of(HALE_LEFT)));
    }

    @Test
    void sweep_lockedRow_isNotSwept() {
        book.add(book.character("Brenz", "Бренз", Gender.MALE, true));
        book.decide(HALE_LEFT, "Бренса не було вдома.", "Бренса не було вдома.");

        final ConsistencyPass.Fixed fixed = sweep(minority(HALE_LEFT));

        assertThat(fixed).isEqualTo(new ConsistencyPass.Fixed(Set.of(), Set.of(), Set.of(), Set.of(HALE_LEFT)));
        assertThat(book.stored(HALE_LEFT).machineTarget()).isEqualTo("Бренса не було вдома.");
        assertThat(book.openDeferrals()).isEmpty();
    }

    // A deferral the pass cannot store fails the run with that error; the pin already stored stays, the speech is not
    // touched.
    @Test
    void run_storageError_failsTheRun(@TempDir final Path own) {
        final SweepBook other = haleAndSpeech(own);
        final AppError full = AppError.of(ErrorCode.internal, "Not stored", "The deferral could not be stored.");
        final DeferralRepository failing = failingAdds(other.desk().deferrals(), full);

        final Result<Optional<ConsistencyPass.Passed>> result =
                other.pass(failing).run(other.markBook(), other.records(), other.gate(), "uk", step -> false);

        assertThat(result.error()).isSameAs(full);
        assertThat(ok(other.desk().glossary().findByTerm(other.desk().projectId(), "Hale")))
                .hasValueSatisfying(stored -> assertThat(stored.targetState()).isEqualTo(TargetState.PINNED));
        assertThat(other.stored("ch01.xhtml:24").machineTarget())
                .as("not unified")
                .isEqualTo(QUOTED);
    }

    /** Nine «Гейл» and one «Хейл» for the suggested row {@code Hale}, then twelve dash and three quoted speeches. */
    private static SweepBook haleAndSpeech(final Path directory) {
        final SweepBook other = SweepBook.openWith(
                directory,
                List.of(Stream.concat(
                                Stream.concat(Collections.nCopies(9, "Hale nodded.").stream(), Stream.of("Hale left.")),
                                Collections.nCopies(15, "\"Where is the key?\"").stream())
                        .toList()));
        other.add(other.character("Hale", null, Gender.MALE, false).withSuggestedTarget("Гейл"));
        IntStream.range(0, 9).forEach(at -> other.decide("ch01.xhtml:" + at, "Гейл кивнув.", "Гейл кивнув."));
        other.decide("ch01.xhtml:9", "Хейл пішов.", "Хейл пішов.");
        IntStream.range(10, 25)
                .forEach(at -> other.decide("ch01.xhtml:" + at, at < 22 ? DASH : QUOTED, at < 22 ? DASH : QUOTED));
        return other;
    }

    private static DeferralRepository failingAdds(final DeferralRepository store, final AppError error) {
        return new DeferralRepository() {
            @Override
            public Result<Deferral> add(final Deferral deferral) {
                return Result.err(error);
            }

            @Override
            public Result<List<Deferral>> open(final String projectId) {
                return store.open(projectId);
            }

            @Override
            public Result<Boolean> resolve(final String projectId, final String deferralId) {
                return store.resolve(projectId, deferralId);
            }
        };
    }
}
