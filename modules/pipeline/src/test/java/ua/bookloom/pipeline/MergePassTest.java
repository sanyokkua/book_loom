package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.ChunkRunFixtures.target;
import static ua.bookloom.pipeline.ProofreadProjects.decide;
import static ua.bookloom.pipeline.ProofreadProjects.decideAll;
import static ua.bookloom.pipeline.ProofreadProjects.lines;
import static ua.bookloom.pipeline.ProofreadProjects.ok;
import static ua.bookloom.pipeline.ProofreadProjects.update;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.StepChanged;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.api.pipeline.StepState;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.Severity;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.review.SegmentActions;
import ua.bookloom.pipeline.run.RunStores;

/**
 * The merge at Max on a large model (design D22): a marked paragraph is drafted twice more and the three drafts are
 * merged into one text before the proofread windows; the merged text is kept only when it passes the hard gates and
 * adds no blocking or repair-level finding, and a kept merge is read in no window. Below Max or on a small model no
 * merge call is made. Invented en→uk lines, every segment decided before the run, so each run goes straight to
 * Proofread; {@code Book.md:3} is the one marked paragraph and carries an emphasis pair.
 */
class MergePassTest {

    private static final String DRAFT = "draft";
    private static final String MERGE = "merge";
    private static final String PROOFREAD = "proofread";
    private static final String MARKED = "Book.md:3";
    private static final String MARKED_FOCUS = "<s id=\"Book.md:3\">";
    private static final int SIXTEEN = 16;
    private static final String SOURCE = "The bell ⟦g0⟧rang⟦g1⟧ 3 times at dawn.";
    private static final String CURRENT = "Дзвін ⟦g0⟧ударив⟦g1⟧ 3 рази на світанку.";
    private static final String SECOND = "Дзвін ⟦g0⟧бамкнув⟦g1⟧ 3 рази на світанку.";
    private static final String THIRD = "Дзвін ⟦g0⟧задзвонив⟦g1⟧ 3 рази на світанку.";
    private static final String MERGED = "Дзвін ⟦g0⟧продзвонив⟦g1⟧ 3 рази на світанку.";
    private static final String LOSES_A_TOKEN = "Дзвін ⟦g0⟧продзвонив 3 рази на світанку.";
    private static final String SCRIPT_IMPURE = "Дзвін ⟦g0⟧продзвониw⟦g1⟧ 3 рази на світанку.";
    private static final String BLOCKED = "Дзвін ⟦g0⟧удариw⟦g1⟧ 3 рази на світанку.";
    private static final String STILL_BLOCKED = "Дзвін ⟦g0⟧удариw⟦g1⟧ 3 рази вранці.";
    private static final String PERSONS = "Дзвін бамкнув тричі.";
    private static final String TASK = "Below are one source paragraph and three translations of it, numbered 1 to 3.";

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    @Test
    void merge_markedParagraphAtMaxOnLargeTier_makesTwoDraftsAndOneMerge() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, DRAFT)).hasSize(2);
        assertThat(calls(model, MERGE)).hasSize(1);
    }

    @Test
    void merge_scriptedModel_mergeRequestHoldsTheRunsSystemPartAndTheThreeDrafts() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        final ChatRequest merge = calls(model, MERGE).getFirst();
        final ChatRequest proofread = calls(model, PROOFREAD).getFirst();
        assertThat(merge.messages().getFirst().content())
                .isEqualTo(proofread.messages().getFirst().content());
        assertThat(merge.messages().getLast().content())
                .contains(SOURCE, TASK, "1. " + CURRENT, "2. " + SECOND, "3. " + THIRD);
    }

    @Test
    void merge_balanced_makesNoCall() {
        final TestProject project = markedBook(QualityDial.BALANCED);
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, DRAFT)).isEmpty();
        assertThat(calls(model, MERGE)).isEmpty();
    }

    @Test
    void merge_maxOnSmallTier_makesNoCallAndReadsTheMarkedParagraphsInWindows() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = new ScriptedChatModel()
                .answerTo(DRAFT, target(SECOND))
                .answerTo(DRAFT, target(THIRD))
                .answerTo(MERGE, target(MERGED));

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, DRAFT)).isEmpty();
        assertThat(calls(model, MERGE)).isEmpty();
        assertThat(focusReads(model)).isNotEmpty();
    }

    @Test
    void merge_resultLosesAToken_keepsTheCurrentTarget() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = merging(LOSES_A_TOKEN);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, MERGE)).hasSize(1);
        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(CURRENT);
        assertThat(firstRoundFocus(model)).contains(MARKED_FOCUS);
    }

    @Test
    void merge_resultAddsAScriptPurityFinding_keepsTheCurrentTarget() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = merging(SCRIPT_IMPURE);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, MERGE)).hasSize(1);
        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(CURRENT);
        assertThat(firstRoundFocus(model)).contains(MARKED_FOCUS);
    }

    @Test
    void merge_keptMerge_isInNoWindowOfRoundOneOrTwo() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(MERGED);
        assertThat(stored(project, MARKED).proofread())
                .extracting(ProofreadVerdict::outcome, ProofreadVerdict::reason)
                .containsExactly(ProofreadOutcome.KEPT, "merged");
        assertThat(calls(model, PROOFREAD)).isNotEmpty();
        assertThat(focusReads(model)).isEmpty();
    }

    // IF Undo proofread could not reach a kept merge, THEN the person would have no way back to the Translate text.
    @Test
    void undoProofread_keptMerge_restoresTheTranslateText() {
        final TestProject project = markedBook(QualityDial.MAX);
        assertThat(report(job(project, merging(MERGED)).run()).end()).isEqualTo(JobState.COMPLETED);

        ok(actions(project).undoProofread(project.id(), MARKED));

        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(CURRENT);
        assertThat(stored(project, MARKED).status()).isEqualTo(SegmentStatus.FLAGGED);
    }

    // IF a Continue merged a kept merge again, THEN a paused Max run would pay for the same paragraph twice.
    @Test
    void merge_continueAfterAKeptMerge_makesNoMergeCall() {
        final TestProject project = markedBook(QualityDial.MAX);
        assertThat(report(job(project, merging(MERGED)).run()).end()).isEqualTo(JobState.COMPLETED);
        final ScriptedChatModel again = merging(MERGED);

        assertThat(report(job(project, again).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(again, DRAFT)).isEmpty();
        assertThat(calls(again, MERGE)).isEmpty();
        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(MERGED);
    }

    // IF a merge that leaves a blocking finding were kept, THEN a FLAGGED paragraph would lose its Translate text with
    // no Undo proofread (undo needs a REVISED segment).
    @Test
    void merge_flaggedParagraphStillBlocked_keepsTheCurrentTargetAndIsReadInAWindow() {
        final TestProject project = markedBook(QualityDial.MAX);
        update(project, MARKED, record -> record.withMachineTarget("Дзвін *удариw* 3 рази на світанку.", BLOCKED));
        final ScriptedChatModel model = merging(STILL_BLOCKED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, MERGE)).hasSize(1);
        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(BLOCKED);
        assertThat(firstRoundFocus(model)).contains(MARKED_FOCUS);
    }

    // IF a merge were made over an open deferral, THEN the gender it waits on would never be settled by a window.
    @Test
    void merge_paragraphWithAnOpenDeferral_makesNoCallAndIsReadInAWindow() {
        final TestProject project = markedBook(QualityDial.MAX);
        ok(project.deferrals()
                .add(new Deferral(
                        "d1", project.id(), MARKED, DeferralReason.GENDER_UNKNOWN, "Mirena", null, null, null)));
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, DRAFT)).isEmpty();
        assertThat(calls(model, MERGE)).isEmpty();
        assertThat(focusReads(model)).isNotEmpty();
    }

    @Test
    void merge_doubtfulOnlyParagraph_isMerged() {
        final TestProject project = markedBook(QualityDial.MAX);
        update(
                project,
                MARKED,
                record -> record.withStatus(SegmentStatus.ACCEPTED)
                        .withFindings(List.of(new QaFinding("omission", Severity.LOW, "a little short", "length"))));
        final ScriptedChatModel model = merging(MERGED);

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(calls(model, DRAFT)).hasSize(2);
        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(MERGED);
    }

    // The refusal is the record's note until the paragraph's window stores its own verdict; a stop right after the
    // merge step shows it.
    @Test
    void merge_refusedThenStopped_recordNotesTheRefusalWithTheCheck() {
        final TestProject project = markedBook(QualityDial.MAX);
        final TranslationJobImpl translation = job(project, merging(LOSES_A_TOKEN));
        translation.subscribe(event -> stopAfterTheMerge(translation, event));

        assertThat(report(translation.run()).end()).isEqualTo(JobState.CANCELLED);

        assertThat(stored(project, MARKED).proofread())
                .extracting(ProofreadVerdict::outcome, ProofreadVerdict::reason)
                .containsExactly(ProofreadOutcome.REJECTED, "merge refused: placeholder");
    }

    // A refused merge is a decision reached, as a window that keeps nothing is: its step is done, not failed.
    @Test
    void merge_refused_stepEndsDone() {
        final TestProject project = markedBook(QualityDial.MAX);
        final TranslationJobImpl translation = job(project, merging(LOSES_A_TOKEN));
        final List<JobEvent> events = new CopyOnWriteArrayList<>();
        translation.subscribe(events::add);

        assertThat(report(translation.run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(mergeStepResults(events)).containsExactly(StepResult.DONE);
    }

    // IF a merge written for text the person changed meanwhile were counted as kept, THEN the run would claim a merge
    // that is not stored.
    @Test
    void merge_personEditsDuringTheMerge_storesNothingAndTheStepFails() {
        final TestProject project = markedBook(QualityDial.MAX);
        final ScriptedChatModel model = new ScriptedChatModel()
                .withTier(ModelProfile.Tier.LARGE)
                .answerTo(DRAFT, target(SECOND))
                .answerTo(DRAFT, target(THIRD))
                .answerToAfter(
                        MERGE,
                        () -> update(project, MARKED, record -> record.withUserTarget(PERSONS, PERSONS)),
                        target(MERGED));
        final TranslationJobImpl translation = job(project, model);
        final List<JobEvent> events = new CopyOnWriteArrayList<>();
        translation.subscribe(events::add);

        assertThat(report(translation.run()).end()).isEqualTo(JobState.COMPLETED);

        assertThat(stored(project, MARKED).maskedMachineTarget()).isEqualTo(CURRENT);
        assertThat(mergeStepResults(events)).containsExactly(StepResult.FAILED);
    }

    /** Sixteen decided lines; {@code Book.md:3} holds an emphasis pair and is decided FLAGGED, the one mark. */
    private TestProject markedBook(final QualityDial dial) {
        final TestProject project = project(
                TestBooks.markdown(
                        tempDir.resolve("Book.md"),
                        "Hale went away.\n\n" + lines(SIXTEEN - 1, MergePassTest::sourceLine)),
                brief("en", "uk", dial));
        decideAll(project, SIXTEEN, line -> "Дзвін ударив " + line + " разів на світанку.");
        decide(project, "Book.md:0", "Хейл пішов.");
        update(
                project,
                MARKED,
                record -> record.withMachineTarget("Дзвін *ударив* 3 рази на світанку.", CURRENT)
                        .withStatus(SegmentStatus.FLAGGED));
        return project;
    }

    // The line of Book.md:3 is the third after the first line.
    private static String sourceLine(final int line) {
        return line == 2 ? "The bell *rang* 3 times at dawn." : "The bell rang " + (line + 1) + " times at dawn.";
    }

    private static ScriptedChatModel merging(final String merged) {
        return new ScriptedChatModel()
                .withTier(ModelProfile.Tier.LARGE)
                .answerTo(DRAFT, target(SECOND))
                .answerTo(DRAFT, target(THIRD))
                .answerTo(MERGE, target(merged));
    }

    private static List<ChatRequest> calls(final ScriptedChatModel model, final String name) {
        return model.requests().stream()
                .filter(request -> name.equals(ScriptedChatModel.callName(request)))
                .toList();
    }

    // The proofread requests that hold the marked paragraph as a focus item, not only as a neighbour.
    private static List<String> focusReads(final ScriptedChatModel model) {
        return calls(model, PROOFREAD).stream()
                .map(request -> request.messages().getLast().content())
                .filter(user -> user.contains(MARKED_FOCUS))
                .toList();
    }

    // Round 1 reads the marked windows first, so the first proofread request is the marked paragraph's window.
    private static String firstRoundFocus(final ScriptedChatModel model) {
        return calls(model, PROOFREAD).getFirst().messages().getLast().content();
    }

    private static void stopAfterTheMerge(final TranslationJobImpl translation, final JobEvent event) {
        if (event instanceof StepChanged changed
                && MERGE.equals(changed.label())
                && changed.state() == StepState.ENDED) {
            translation.cancel();
        }
    }

    private static List<StepResult> mergeStepResults(final List<JobEvent> events) {
        return events.stream()
                .filter(StepChanged.class::isInstance)
                .map(StepChanged.class::cast)
                .filter(changed -> MERGE.equals(changed.label()) && changed.state() == StepState.ENDED)
                .map(StepChanged::result)
                .toList();
    }

    private static SegmentActions actions(final TestProject project) {
        final RunStores stores = project.stores();
        return new SegmentActions(project.documents(), stores.openProjects(), stores.segments(), project.deferrals());
    }
}
