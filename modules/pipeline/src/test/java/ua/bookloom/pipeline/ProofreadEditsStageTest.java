package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.ProofreadProjects.BELL;
import static ua.bookloom.pipeline.ProofreadProjects.markedBell;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;

/**
 * The Proofread stage reading a reply of edits (design D11): each edit of a paragraph is judged on its own, so a
 * refused edit does not throw away a kept one. Invented en→uk lines, every segment decided before the run.
 */
class ProofreadEditsStageTest {

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    // The first edit mends the Russian letter; the second brings one back and is refused.
    @Test
    void run_twoEditsOneRefused_keepsTheOther() {
        final TestProject project = markedBell(tempDir, QualityDial.BALANCED);
        final ScriptedChatModel model = new ScriptedChatModel()
                .answerTo(
                        "proofread",
                        Result.ok(new ChatResponse(
                                TestReplies.proofreadEdits(BELL, "разы", "разів", "ударив", "ударыв"),
                                FinishReason.STOP)));

        assertThat(report(job(project, model).run()).end()).isEqualTo(JobState.COMPLETED);

        final SegmentRecord bell = stored(project, BELL);
        assertThat(bell.maskedMachineTarget()).isEqualTo("Дзвін ударив 3 разів на світанку.");
        assertThat(bell.status()).isEqualTo(SegmentStatus.REVISED);
        assertThat(bell.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.KEPT);
    }
}
