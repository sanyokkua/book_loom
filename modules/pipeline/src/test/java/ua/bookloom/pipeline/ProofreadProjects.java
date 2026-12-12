package ua.bookloom.pipeline;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.Severity;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.glossary.GlossaryIds;
import ua.bookloom.pipeline.proofread.DeferralRegister;
import ua.bookloom.pipeline.proofread.Mark;
import ua.bookloom.pipeline.proofread.MarkList;

/** The stored state a Proofread stage test sets up before a run and reads after it, over a job test's project. */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ProofreadProjects {

    /** The marked segment of {@link #markedBell}. */
    static final String BELL = "Book.md:3";

    /** The text {@link #BELL} holds before the run: a Russian letter and a repair-level finding. */
    static final String BELL_BROKEN = "Дзвін ударив 3 разы на світанку.";

    private static final int SIXTEEN = 16;
    private static final QaFinding BELL_FINDING =
            new QaFinding("gender", Severity.MEDIUM, "A word to check.", "name-gender");

    /** Sixteen decided en→uk lines in {@code directory}, the one at {@link #BELL} holding {@link #BELL_BROKEN}. */
    static TestProject markedBell(final Path directory, final QualityDial dial) {
        final TestProject project = TranslationJobTestSupport.project(
                TestBooks.markdown(
                        directory.resolve("Book.md"),
                        "Hale went away.\n\n"
                                + lines(SIXTEEN - 1, line -> "The bell rang " + (line + 1) + " times at dawn.")),
                TranslationJobTestSupport.brief("en", "uk", dial));
        decideAll(project, SIXTEEN, line -> "Дзвін ударив " + line + " разів на світанку.");
        decide(project, "Book.md:0", "Хейл пішов.");
        update(
                project,
                BELL,
                record -> record.withStatus(SegmentStatus.ACCEPTED)
                        .withMachineTarget(BELL_BROKEN, BELL_BROKEN)
                        .withFindings(List.of(BELL_FINDING)));
        return project;
    }

    /** The mark list as the desk would read it from the stored state after the run. */
    static List<Mark> marks(final TestProject project) {
        final BookBrief brief =
                ok(project.stores().projects().find(project.id())).orElseThrow().brief();
        return MarkList.of(
                new MarkList.Book(
                        brief,
                        Objects.requireNonNull(project.stores().openProjects().get(project.id()), "open book"),
                        ok(project.stores().glossary().all(project.id()))),
                ok(project.stores().segments().all(project.id())),
                openDeferrals(project));
    }

    static GlossaryEntry character(
            final TestProject project, final String term, final String target, final Gender gender) {
        return GlossaryEntry.of(
                GlossaryIds.of(project.id(), term), project.id(), term, target, TermType.CHARACTER, gender, false);
    }

    static GlossaryEntry locked(final TestProject project, final String term, final String target) {
        return GlossaryEntry.of(
                GlossaryIds.of(project.id(), term), project.id(), term, target, TermType.CHARACTER, Gender.MALE, true);
    }

    static void decide(final TestProject project, final String segmentId, final String target) {
        update(
                project,
                segmentId,
                record -> record.withStatus(SegmentStatus.ACCEPTED).withMachineTarget(target, target));
    }

    static void decideWith(
            final TestProject project, final String segmentId, final String target, final QaFinding finding) {
        update(
                project,
                segmentId,
                record -> record.withStatus(SegmentStatus.ACCEPTED)
                        .withMachineTarget(target, target)
                        .withFindings(List.of(finding)));
    }

    static void decideAll(final TestProject project, final int count, final IntFunction<String> target) {
        IntStream.range(0, count).forEach(line -> decide(project, "Book.md:" + line, target.apply(line)));
    }

    static String lines(final int count, final IntFunction<String> line) {
        return IntStream.range(0, count).mapToObj(line).collect(Collectors.joining("\n\n"));
    }

    static void update(final TestProject project, final String segmentId, final UnaryOperator<SegmentRecord> change) {
        ok(project.stores().segments().update(project.id(), segmentId, change));
    }

    static void recordUnknownGender(
            final TestProject project, final String segmentId, final List<GlossaryEntry> glossary) {
        DeferralRegister.unknownGender(project.id(), segment(project, segmentId), glossary)
                .forEach(deferral -> ok(project.deferrals().add(deferral)));
    }

    static List<SegmentRecord> decided(final TestProject project) {
        return ok(project.stores().segments().all(project.id())).stream()
                .filter(record -> record.status() != SegmentStatus.PENDING)
                .toList();
    }

    static List<Deferral> openDeferrals(final TestProject project) {
        return ok(project.deferrals().open(project.id()));
    }

    static Segment segment(final TestProject project, final String segmentId) {
        return Objects.requireNonNull(project.stores().openProjects().get(project.id()), "open book").units().stream()
                .flatMap(unit -> unit.segments().stream())
                .filter(candidate -> candidate.id().equals(segmentId))
                .findFirst()
                .orElseThrow();
    }

    static <T> T ok(final Result<T> result) {
        return Objects.requireNonNull(result.data(), () -> "expected ok, got " + result.error());
    }
}
