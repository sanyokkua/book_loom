package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import com.google.inject.Injector;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.BriefField;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.NameOrigin;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.Narrator.GenderOrigin;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.Register;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.FxTestBase;
import ua.bookloom.ui.ProjectFixtures;
import ua.bookloom.ui.RecordingProjectRepository;
import ua.bookloom.ui.ScriptedProjectService;
import ua.bookloom.ui.UiTestInjector;

/**
 * The run writes the brief (its suggestion in Prepare, the dial it chose) while the window keeps a copy of its own; the
 * window must take the stored brief when the run leaves Prepare and when it ends, or the next brief edit saves the old
 * copy over what the run wrote. The real window graph is used, with the background executor held where a test needs
 * the reading to be late.
 */
class StoredBriefFollowerTest extends FxTestBase {

    private static final Path SOURCE = Path.of("Frankenstein.epub");
    private static final String PROJECT = "p1";
    private static final Narrator INFERRED_FEMALE =
            new Narrator(NarratorPerson.FIRST, Gender.FEMALE, GenderOrigin.INFERRED, List.of());

    private final ScriptedProjectService projects = new ScriptedProjectService();
    private final HoldableExecutor background = new HoldableExecutor();
    private Injector graph;
    private CurrentProject current;
    private StateMirror mirror;
    private RecordingProjectRepository store;
    private BookBriefViewModel brief;
    private BriefLock lock;

    @Override
    public void start(final Stage stage) {
        // The toolkit is all these tests need; nothing is shown.
    }

    @BeforeEach
    void openTheBook() {
        graph = UiTestInjector.builder(Locale.ENGLISH)
                .projects(projects)
                .backgroundExecutor(background)
                .build();
        current = graph.getInstance(CurrentProject.class);
        mirror = graph.getInstance(StateMirror.class);
        store = (RecordingProjectRepository) graph.getInstance(ProjectRepository.class);
        brief = onFx(() -> graph.getInstance(BookBriefViewModel.class));
        lock = onFx(() -> graph.getInstance(BriefLock.class));
        projects.on(SOURCE, Result.ok(BookFixtures.frankensteinImport()));
        onFx(() -> {
            graph.getInstance(ImportViewModel.class).open(SOURCE);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private BookBrief windowBrief() {
        return onFx(() -> current.brief().get());
    }

    // What the run stored: register and narrator from its suggestion, each marked likely, over the window's own brief.
    private BookBrief runsBrief() {
        return BriefRebuild.of(windowBrief(), Register.CASUAL)
                .withNarrator(INFERRED_FEMALE)
                .withLikely(Set.of(BriefField.REGISTER, BriefField.NARRATOR));
    }

    private void storeHolds(final String projectId, final BookBrief stored) {
        store.holds(ProjectFixtures.project(
                        projectId, "Frankenstein.epub", "hash", "en", "uk", NameOrigin.AUTO, "Book", Instant.EPOCH)
                .withBrief(stored));
    }

    private void runPrepares(final String projectId) {
        mirror.publishRunStarted(projectId, "Frankenstein.epub", null);
        mirror.live().publishStage(new RunStage(JobStage.PREP, ProofreadCoverage.NONE, 0));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void prepareEnds() {
        mirror.live().publishStage(new RunStage(JobStage.TRANSLATE, ProofreadCoverage.NONE, 0));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void runEnds() {
        mirror.live().publishStage(null);
        mirror.publishRunState(RunState.COMPLETED);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void editAudience(final String audience) {
        onFx(() -> {
            brief.setAudience(audience);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private BookBrief lastSaved() {
        return projects.briefs().getLast();
    }

    // IF the window kept its copy, THEN the Book Brief would show the old register and narrator after Prepare.
    @Test
    void prepareEnded_runWroteRegisterAndNarrator_windowBriefHoldsThemWithTheirLikelyMarks() {
        storeHolds(PROJECT, runsBrief());
        runPrepares(PROJECT);

        prepareEnds();

        final BookBrief shown = windowBrief();
        assertThat(shown.register()).isEqualTo(Register.CASUAL);
        assertThat(shown.narrator()).isEqualTo(INFERRED_FEMALE);
        assertThat(shown.likely()).contains(BriefField.REGISTER, BriefField.NARRATOR);
    }

    // IF a later edit saved the window's old copy, THEN the register and narrator the run filled would be lost.
    @Test
    void laterEditOnTheBookBrief_savesOnTopOfTheRunsFields() {
        storeHolds(PROJECT, runsBrief());
        runPrepares(PROJECT);
        prepareEnds();
        runEnds();

        editAudience("young adults");

        assertThat(lastSaved().register()).isEqualTo(Register.CASUAL);
        assertThat(lastSaved().narrator()).isEqualTo(INFERRED_FEMALE);
        assertThat(lastSaved().audience()).isEqualTo("young adults");
    }

    // IF the follower took another project's brief, THEN the open book would show a brief that is not its own.
    @Test
    void prepareEnded_anotherBookOpen_takesNothing() {
        storeHolds("p2", runsBrief());
        final BookBrief before = windowBrief();
        runPrepares("p2");

        prepareEnds();

        assertThat(windowBrief()).isEqualTo(before);
    }

    // IF the brief opened before the reading arrived, THEN an edit made meanwhile would be undone by the replacement.
    @Test
    void runEnded_readingNotYetDelivered_briefIsStillReadOnly() {
        storeHolds(PROJECT, runsBrief());
        runPrepares(PROJECT);
        background.hold();

        runEnds();
        editAudience("young adults");

        assertThat(onFx(() -> lock.readOnly().get())).isTrue();
        assertThat(windowBrief().audience()).isNotEqualTo("young adults");
    }

    @Test
    void runEnded_delayedReadingDeliveredThenAudienceEdited_savedBriefHoldsTheRunsFieldsAndTheEdit() {
        storeHolds(PROJECT, runsBrief());
        runPrepares(PROJECT);
        background.hold();
        runEnds();

        background.release();
        WaitForAsyncUtils.waitForFxEvents();
        editAudience("young adults");

        assertThat(onFx(() -> lock.readOnly().get())).isFalse();
        assertThat(lastSaved().register()).isEqualTo(Register.CASUAL);
        assertThat(lastSaved().narrator()).isEqualTo(INFERRED_FEMALE);
        assertThat(lastSaved().audience()).isEqualTo("young adults");
    }

    // IF a failed reading kept the lock, THEN the Book Brief could never be edited again in this session.
    @Test
    void runEnded_readingFails_briefOpensForEditingWithTheWindowsCopy() {
        store.failFindWith(AppError.of(ErrorCode.internal, "Storage", "The project could not be read."));
        final BookBrief before = windowBrief();
        runPrepares(PROJECT);

        runEnds();

        assertThat(onFx(() -> lock.readOnly().get())).isFalse();
        assertThat(windowBrief()).isEqualTo(before);
    }

    // IF the window kept its dial, THEN the Book Brief would show a quality the run did not translate with.
    @Test
    void runEnded_dialChosenByTheRun_isShown() {
        final BookBrief window = windowBrief();
        final QualityDial chosen = window.dial() == QualityDial.FAST ? QualityDial.BALANCED : QualityDial.FAST;
        storeHolds(PROJECT, window.withDial(chosen));
        runPrepares(PROJECT);

        runEnds();

        assertThat(onFx(() -> brief.brief().get().dial())).isEqualTo(chosen);
    }

    // The inferred-narrator cases of the follower this one widens: the person's own later choice still wins.
    @Test
    void runEnds_thenThePersonPicksAGender_thePersonsChoiceIsSaved() {
        storeHolds(PROJECT, windowBrief().withNarrator(INFERRED_FEMALE));
        runPrepares(PROJECT);
        runEnds();

        onFx(() -> {
            brief.setNarratorGender(Gender.MALE);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(lastSaved().narrator())
                .isEqualTo(new Narrator(NarratorPerson.FIRST, Gender.MALE, GenderOrigin.PERSON, List.of()));
    }

    @Test
    void runEnds_storedBriefIsTheWindowsOwn_changesNothing() {
        final BookBrief before = windowBrief();
        storeHolds(PROJECT, before);
        final int savedBefore = projects.briefs().size();
        runPrepares(PROJECT);

        runEnds();

        assertThat(windowBrief()).isEqualTo(before);
        assertThat(projects.briefs()).hasSize(savedBefore);
    }
}
