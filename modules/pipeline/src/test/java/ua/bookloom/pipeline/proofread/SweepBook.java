package ua.bookloom.pipeline.proofread;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.GlossaryIds;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.review.ReviewFixtures;
import ua.bookloom.pipeline.review.ReviewFixtures.Desk;
import ua.bookloom.pipeline.typography.TypographyGate;

/**
 * A two-chapter EPUB, English to Ukrainian, opened over the in-memory stores through the review desk's fixture, for the
 * tests of the code sweep: the steps that leave deferrals behind as the application does (a glossary change recorded
 * through {@link DeferralRegister#termChanged}), and the sweep itself. No model is involved.
 */
final class SweepBook {

    static final String HALE_LEFT = "ch01.xhtml:3";
    static final String SAM_MET_HALE = "ch01.xhtml:7";
    static final String SAM_DOOR = "ch01.xhtml:9";
    static final String DOOR_MASKED = "Сем відчинив ⟦g0⟧старі⟦g1⟧ двері.";
    static final String DOOR_PLAIN = "Сем відчинив <em>старі</em> двері.";

    private final Desk desk;

    private SweepBook(final Desk desk) {
        this.desk = desk;
    }

    static SweepBook open(final Path directory) {
        return new SweepBook(ReviewFixtures.epubChapters(directory, List.of(chapter(1, 10), chapter(2, 7))));
    }

    /** A book of {@code chapters}, each a list of source paragraphs; the first paragraph of chapter 1 is {@code ch01.xhtml:0}. */
    static SweepBook openWith(final Path directory, final List<List<String>> chapters) {
        return new SweepBook(ReviewFixtures.epubChapters(directory, chapters));
    }

    Desk desk() {
        return desk;
    }

    /** The opened book the sweep reads its sources from. */
    Document document() {
        return Objects.requireNonNull(desk.openProjects().get(desk.projectId()), "open book");
    }

    /** The document gate with the typography step, as the run builds it. */
    GateFunction gate() {
        return gate("uk");
    }

    GateFunction gate(final String language) {
        return TypographyGate.around(GateFunction.of(desk.documents(), BookFormat.EPUB), language);
    }

    /** Runs the Proofread stage's code sweep over the book. */
    Result<TermSweep.Swept> sweep() {
        return new CodeSweep(desk.segments(), desk.deferrals(), desk.glossary())
                .run(desk.projectId(), document(), gate(), "uk");
    }

    /** The consistency pass over this book's stores, its deferrals written to {@code deferrals}. */
    ConsistencyPass pass(final DeferralRepository deferrals) {
        return new ConsistencyPass(
                desk.glossary(),
                deferrals,
                new CodeSweep(desk.segments(), deferrals, desk.glossary()),
                new DialogueSweep(desk.segments(), new RevisionWriter(desk.segments(), deferrals)),
                desk.projectId());
    }

    /** The book as the Proofread stage reads it now: an English-to-Ukrainian brief, the stored glossary. */
    MarkList.Book markBook() {
        return new MarkList.Book(
                ProofreadFixtures.brief("en", "uk"),
                document(),
                ok(desk.glossary().all(desk.projectId())));
    }

    List<SegmentRecord> records() {
        return ok(desk.segments().all(desk.projectId()));
    }

    GlossaryEntry character(
            final String term, @Nullable final String target, final Gender gender, final boolean locked) {
        return GlossaryEntry.of(
                GlossaryIds.of(desk.projectId(), term),
                desk.projectId(),
                term,
                target,
                TermType.CHARACTER,
                gender,
                locked);
    }

    GlossaryEntry add(final GlossaryEntry entry) {
        return ok(desk.glossary().add(entry));
    }

    void glossaryUpdate(final GlossaryEntry entry) {
        ok(desk.glossary().update(entry));
    }

    /** Changes an entry as the glossary service does: stores it, then records the TERM deferrals it leaves. */
    void change(final GlossaryEntry before, final GlossaryEntry after) {
        glossaryUpdate(after);
        DeferralRegister.termChanged(before, after, ok(desk.segments().all(desk.projectId())), null)
                .forEach(this::recordDeferral);
    }

    /** Changes an entry as the glossary service does for a Ukrainian book, so a pinned target's forms are matched. */
    void changeInUkrainian(final GlossaryEntry before, final GlossaryEntry after) {
        glossaryUpdate(after);
        DeferralRegister.termChanged(before, after, ok(desk.segments().all(desk.projectId())), "uk")
                .forEach(this::recordDeferral);
    }

    void recordUnknownGender(final String segmentId) {
        DeferralRegister.unknownGender(
                        desk.projectId(), segment(segmentId), ok(desk.glossary().all(desk.projectId())))
                .forEach(this::recordDeferral);
    }

    void recordDeferral(final Deferral deferral) {
        ok(desk.deferrals().add(deferral));
    }

    void decide(final String segmentId, final String plain, final String masked) {
        decide(segmentId, SegmentStatus.ACCEPTED, plain, masked);
    }

    void decide(final String segmentId, final SegmentStatus status, final String plain, final String masked) {
        ReviewFixtures.update(
                desk, segmentId, record -> record.withStatus(status).withMachineTarget(plain, masked));
    }

    /** Stores the segment as the person's edit, as a saved edit leaves it: REVISED with the edit in both forms. */
    void edit(final String segmentId, final String plain, final String masked) {
        ReviewFixtures.update(
                desk,
                segmentId,
                record -> record.withStatus(SegmentStatus.REVISED)
                        .withMachineTarget(plain, masked)
                        .withUserTarget(plain, masked));
    }

    /** Marks the segment reviewed as the person's Accept leaves it: ACCEPTED, reviewed, the machine text kept. */
    void review(final String segmentId) {
        ReviewFixtures.update(
                desk,
                segmentId,
                record -> record.withStatus(SegmentStatus.ACCEPTED).withReviewed(true));
    }

    void findings(final String segmentId, final List<ua.bookloom.api.project.QaFinding> findings) {
        ReviewFixtures.update(desk, segmentId, record -> record.withFindings(findings));
    }

    SegmentRecord stored(final String segmentId) {
        return ReviewFixtures.stored(desk, segmentId);
    }

    List<Deferral> openDeferrals() {
        return ok(desk.deferrals().open(desk.projectId()));
    }

    static <T> T ok(final Result<T> result) {
        return Objects.requireNonNull(result.data(), () -> "expected ok, got " + result.error());
    }

    Segment segment(final String segmentId) {
        return Objects.requireNonNull(desk.openProjects().get(desk.projectId()), "open book").units().stream()
                .flatMap(unit -> unit.segments().stream())
                .filter(candidate -> candidate.id().equals(segmentId))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> chapter(final int number, final int paragraphs) {
        return IntStream.range(0, paragraphs)
                .mapToObj(index -> paragraph(number, index))
                .toList();
    }

    private static String paragraph(final int chapter, final int index) {
        return switch (chapter + ":" + index) {
            case "1:3" -> "Hale went away.";
            case "1:7" -> "\"Sam met Hale.\"";
            case "1:9" -> "Sam opened the <em>old</em> door.";
            default -> "Chapter " + chapter + " line " + index + ".";
        };
    }
}
