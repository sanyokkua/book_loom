package ua.bookloom.pipeline;

import static ua.bookloom.pipeline.ChunkRunFixtures.S3;
import static ua.bookloom.pipeline.ProofreadProjects.character;
import static ua.bookloom.pipeline.ProofreadProjects.decide;
import static ua.bookloom.pipeline.ProofreadProjects.decideWith;
import static ua.bookloom.pipeline.ProofreadProjects.decided;
import static ua.bookloom.pipeline.ProofreadProjects.locked;
import static ua.bookloom.pipeline.ProofreadProjects.ok;
import static ua.bookloom.pipeline.ProofreadProjects.recordUnknownGender;
import static ua.bookloom.pipeline.ProofreadProjects.update;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;

import java.nio.file.Path;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.Severity;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.proofread.CodeSweep;
import ua.bookloom.pipeline.proofread.DeferralRegister;
import ua.bookloom.pipeline.proofread.ProofreadTools;

/** The Proofread stage's collaborators a job test's run ends with, and the books its stage tests start from. */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ProofreadFixture {

    static final String HALE_LEFT = "Book.md:0";
    static final String SAM_LEFT = "Book.md:1";

    static ProofreadTools over(final TestProject project) {
        return new ProofreadTools(
                new CodeSweep(
                        project.stores().segments(),
                        project.deferrals(),
                        project.stores().glossary()),
                project.deferrals());
    }

    /**
     * A three-paragraph book whose first two are decided before the run: the first used {@code Хейл}, since renamed
     * {@code renamed} and locked, and the second names {@code Sam}, whose gender was unknown then and is female now.
     */
    static TestProject bookWithDeferrals(final Path directory, final QualityDial dial, final String renamed) {
        final TestProject project = project(
                TestBooks.markdown(directory.resolve("Book.md"), "Hale went away.\n\nSam went away.\n\n" + S3),
                brief("en", "uk", dial));
        final GlossaryEntry hale = locked(project, "Hale", "Хейл");
        final GlossaryEntry sam = character(project, "Sam", "Сем", Gender.UNKNOWN);
        ok(project.stores().glossary().add(hale));
        ok(project.stores().glossary().add(sam));
        decide(project, HALE_LEFT, "Хейл пішов.");
        decide(project, SAM_LEFT, "Сем пішов.");
        recordUnknownGender(project, SAM_LEFT, List.of(sam));
        final GlossaryEntry changed = locked(project, "Hale", renamed);
        ok(project.stores().glossary().update(changed));
        DeferralRegister.termChanged(hale, changed, decided(project), null)
                .forEach(deferral -> ok(project.deferrals().add(deferral)));
        ok(project.stores().glossary().update(character(project, "Sam", "Сем", Gender.FEMALE)));
        return project;
    }

    /**
     * Seven paragraphs, six decided before the run: five give the list one entry each — flagged, a gender now known
     * that the text contradicts, a map name missing, a note, a repair-level finding — the third gives none, and the
     * seventh is drafted clean.
     */
    static TestProject fiveMarkBook(final Path directory) {
        final TestProject project = project(
                TestBooks.markdown(
                        directory.resolve("Book.md"),
                        String.join(
                                "\n\n",
                                "Hale went away.",
                                "Sam went away.",
                                "The door creaked.",
                                "Ivar came in.",
                                "The boats rested.",
                                "The wind rose.",
                                S3)),
                brief("en", "uk", QualityDial.FAST));
        final GlossaryEntry sam = ok(project.stores().glossary().add(character(project, "Sam", "Сем", Gender.UNKNOWN)));
        ok(project.stores().glossary().add(character(project, "Ivar", "Івар", Gender.MALE)));
        decideSix(project);
        recordUnknownGender(project, SAM_LEFT, List.of(sam));
        ok(project.stores().glossary().update(sam.withGender(Gender.FEMALE)));
        return project;
    }

    private static void decideSix(final TestProject project) {
        update(
                project,
                HALE_LEFT,
                record -> record.withStatus(SegmentStatus.FLAGGED).withMachineTarget("Хейл пішов.", "Хейл пішов."));
        decide(project, SAM_LEFT, "Сем пішов.");
        decide(project, "Book.md:2", "Брама скрипнула.");
        decide(project, "Book.md:3", "Він увійшов.");
        decideWith(
                project,
                "Book.md:4",
                "Човни відпочивали.",
                new QaFinding("style", Severity.LOW, "A note.", "reviewer"));
        decideWith(
                project,
                "Book.md:5",
                "Вітер здійнявся.",
                new QaFinding("gender", Severity.MEDIUM, "A word to check.", "name-gender"));
    }
}
