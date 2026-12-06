package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.llm.pseudo.PseudoChatModel;

/** The merge eval's two arms on the invented fixture and the built-in pseudo model, which needs no server. */
class MergeEvalOfflineTest {

    @TempDir
    private Path workDir;

    @Test
    void armA_scriptedModel_writesTheMarkListAtRoundOneAndTheStageSeconds() throws IOException {
        final Path book = MiniBook.load(MiniBook.MINI_EN).writeEpub(workDir);
        final Path out = Files.createDirectory(workDir.resolve("merge-en-uk"));

        final MergeRunner.Outcome outcome = new MergeRunner(new MergeRunner.Options(
                        book, out, "en-uk", QualityDial.BALANCED, null, MergeRunner.Arm.A, null))
                .run(new PseudoChatModel(new ObjectMapper()), "pseudo");

        final JsonNode marks =
                new ObjectMapper().readTree(out.resolve(MergeRunner.MARKS).toFile());
        final JsonNode times =
                new ObjectMapper().readTree(out.resolve(MergeRunner.TIMES).toFile());
        assertThat(outcome.marked()).isNotEmpty().allMatch(id -> id.startsWith("en-uk:"));
        assertThat(Files.readAllLines(out.resolve(MergeRunner.MARKED))).isEqualTo(outcome.marked());
        assertThat(marks.get("marks").asInt()).isEqualTo(outcome.marked().size());
        assertThat(marks.get("marked").asInt() + marks.get("doubtful").asInt())
                .isEqualTo(marks.get("marks").asInt());
        assertThat(marks.get("storyParagraphs").asInt()).isPositive();
        assertThat(times.get("translateSeconds").asDouble()).isNotNegative();
        assertThat(times.get("proofreadSeconds").asDouble()).isNotNegative();
        assertThat(times.get("wholeSeconds").asDouble()).isPositive();
        assertThat(out.resolve(MergeRunner.CALLS)).isRegularFile();
    }

    @Test
    void armB_afterArmA_replaysEqualRequestsAndKeepsTheMarkList() throws IOException {
        final Path book = MiniBook.load(MiniBook.MINI_EN).writeEpub(workDir);
        final Path a = Files.createDirectory(workDir.resolve("a"));
        final Path b = Files.createDirectory(workDir.resolve("b"));
        final MergeRunner.Outcome first = new MergeRunner(
                        new MergeRunner.Options(book, a, "en-uk", QualityDial.BALANCED, null, MergeRunner.Arm.A, null))
                .run(new PseudoChatModel(new ObjectMapper()), "pseudo");

        final MergeRunner.Outcome second = new MergeRunner(
                        new MergeRunner.Options(book, b, "en-uk", QualityDial.BALANCED, null, MergeRunner.Arm.B, a))
                .run(new PseudoChatModel(new ObjectMapper()), "pseudo");

        assertThat(second.mismatches()).isEmpty();
        assertThat(second.wentLive()).isTrue();
        assertThat(second.replayed()).isPositive();
        assertThat(second.sameMarksAsRecording()).isTrue();
        assertThat(second.marked()).isEqualTo(first.marked());
    }
}
