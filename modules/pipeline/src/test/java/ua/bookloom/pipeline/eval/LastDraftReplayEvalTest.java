package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.pipeline.eval.LastDraftCases.Case;

/**
 * Task 2.2 of {@code finish-app-for-release}: replays, on the model they came from, the paragraphs that the trace logs
 * named by {@code BOOKLOOM_EVAL_REPLAY_LOGS} show ended with no machine target, and reports whether at least half would be
 * recovered by one more single draft. Local-only: {@code scripts/eval-matrix.sh --suite last-draft}, or
 * {@code BOOKLOOM_EVAL_SUITE=last-draft ./gradlew :pipeline:promptEval} with {@code BOOKLOOM_EVAL_URL}. The report holds
 * counts and segment ids only.
 */
@Slf4j
@Tag("promptEval")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_SUITE", matches = "last-draft")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_REPLAY_LOGS", matches = ".+")
class LastDraftReplayEvalTest {

    private static final String SUITE = "last-draft";

    @Test
    void lastDraft_recordedParagraphs_areReplayedAndCounted() throws IOException {
        final String model = System.getenv().getOrDefault("BOOKLOOM_EVAL_MODEL", PromptEvalTest.DEFAULT_MODEL);
        final List<Path> logs = LastDraftCases.logs(System.getenv("BOOKLOOM_EVAL_REPLAY_LOGS"));
        final List<Case> cases =
                logs.stream().flatMap(log -> LastDraftCases.read(log).stream()).toList();

        final LastDraftTally tally = new LastDraftReplay(PromptEvalTest.chatModel(model), model).run(cases);

        final String name = model.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + SUITE;
        EvalOutput.write(EvalProvenance.capture(SUITE, model, ""), name, tally.table(), tally.json());
        log.info("Last-draft replay logs={} {}", logs.size(), tally.line());
        assertThat(tally.total()).isPositive();
    }
}
