package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.pipeline.eval.LastDraftCases.Case;
import ua.bookloom.pipeline.eval.LastDraftTally.Fate;

/** The last-draft replay on invented logged requests and a scripted model: it counts what it says it counts. */
class LastDraftReplayTest {

    private static final int SEED = 16381;
    private static final String MODEL = "m1";

    /** Answers by the source text the request carries, and remembers every request it was sent. */
    private static final class ScriptedModel implements ChatModel {

        private final Map<String, String> targets = Map.of(
                "The lamp went out.", "Лампа згасла.",
                "The door was open. Nobody came. She waited there.", "Двері були відчинені.",
                "The rain stopped at noon.", "The rain stopped at noon.");
        final List<ChatRequest> sent = new ArrayList<>();

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            sent.add(request);
            final String user = request.messages().getLast().content();
            final String target = targets.entrySet().stream()
                    .filter(entry -> user.contains(entry.getKey()))
                    .map(Map.Entry::getValue)
                    .findFirst()
                    .orElse("");
            return Result.ok(
                    new ChatResponse("{\"items\":[{\"id\":\"1\",\"target\":\"" + target + "\"}]}", FinishReason.STOP));
        }
    }

    private static Path log(final String name) throws URISyntaxException {
        return Path.of(
                LastDraftReplayTest.class.getResource("/eval/replay/" + name).toURI());
    }

    @Test
    void replay_scriptedModel_sendsTheLoggedRequestWithTheNewSeedAndCountsEachOutcome() throws URISyntaxException {
        final List<Case> cases = LastDraftCases.read(log("last-draft-trace.txt"));
        final ScriptedModel model = new ScriptedModel();

        final LastDraftTally tally = new LastDraftReplay(model, MODEL).run(cases);

        assertThat(model.sent)
                .containsExactlyElementsOf(cases.stream()
                        .map(found -> Objects.requireNonNull(found.request())
                                .chatRequest()
                                .withSeed(SEED))
                        .toList());
        assertThat(tally.rows()).hasSize(1);
        final LastDraftTally.Row row = tally.rows().getFirst();
        assertThat(row.model()).isEqualTo(MODEL);
        assertThat(row)
                .extracting(
                        LastDraftTally.Row::cases,
                        LastDraftTally.Row::accepted,
                        LastDraftTally.Row::kept,
                        LastDraftTally.Row::notRecovered,
                        LastDraftTally.Row::writtenByExport,
                        LastDraftTally.Row::noRequest,
                        LastDraftTally.Row::otherModel)
                .containsExactly(3, 1, 1, 1, 1, 0, 0);
        assertThat(tally.passed()).isTrue();
        assertThat(tally.recovered()).isEqualTo(2);
        assertThat(tally.verdicts()).extracting(LastDraftTally.Entry::segmentId).containsExactly("a", "b", "c");
    }

    @ParameterizedTest
    @CsvSource({"The lamp went out.", "The door was open", "The rain stopped", "Лампа", "Двері"})
    void reports_holdIdsAndCountsOnly_neverTheBookText(final String fragment) throws URISyntaxException {
        final LastDraftTally tally =
                new LastDraftReplay(new ScriptedModel(), MODEL).run(LastDraftCases.read(log("last-draft-trace.txt")));

        assertThat(tally.json()).doesNotContain(fragment);
        assertThat(tally.line()).doesNotContain(fragment).contains("PASS");
        assertThat(tally.table()).doesNotContain(fragment);
    }

    @Test
    void run_segmentOnlyEverInABatch_isSentAsABatchOfOneWithTheNewSeed() throws URISyntaxException {
        final List<Case> cases = LastDraftCases.read(log("last-draft-batch-only-trace.txt"));
        final ScriptedModel model = new ScriptedModel();

        final LastDraftTally tally = new LastDraftReplay(model, MODEL).run(cases);

        assertThat(cases).extracting(Case::segmentId).containsExactly("d", "g");
        assertThat(cases).extracting(Case::derived).containsExactly(true, false);
        assertThat(model.sent).hasSize(1);
        final ChatRequest sent = model.sent.getFirst();
        assertThat(sent.seed()).isEqualTo(SEED);
        assertThat(sent.messages().getFirst().content())
                .isEqualTo("You are a literary translator. Translate each item inside <Items> from English (en) into"
                        + " Ukrainian (uk).\nRules:\n1. Translate faithfully.");
        assertThat(sent.messages().getLast().content())
                .isEqualTo("Translate from English (en) to Ukrainian (uk).\n\n<Items>\n"
                        + "<s id=\"1\">The lamp went out.</s>\n</Items>\nReturn only the JSON object.");
        assertThat(tally.derived()).isEqualTo(1);
        assertThat(tally.replayed()).isEqualTo(1);
        assertThat(tally.verdicts())
                .extracting(LastDraftTally.Entry::fate)
                .containsExactly(LastDraftTally.Fate.ACCEPTED, LastDraftTally.Fate.NO_REQUEST);
    }

    @Test
    void passed_caseWithNoRequest_countsAsNotRecovered() {
        final LastDraftTally tally = tally(Fate.ACCEPTED, Fate.NO_REQUEST, Fate.NO_REQUEST);

        assertThat(tally.recovered()).isEqualTo(1);
        assertThat(tally.passed()).isFalse();
        assertThat(tally.line()).contains("FAIL", "cases=3", "replayed=1", "derived=0", "recovered=1");
    }

    @Test
    void passed_twoOfFiveRecovered_isFalse_threeOfFive_isTrue() {
        assertThat(tally(Fate.ACCEPTED, Fate.KEPT, Fate.NOT_RECOVERED, Fate.NOT_RECOVERED, Fate.NO_REQUEST)
                        .passed())
                .isFalse();
        assertThat(tally(Fate.ACCEPTED, Fate.KEPT, Fate.KEPT, Fate.NOT_RECOVERED, Fate.NO_REQUEST)
                        .passed())
                .isTrue();
    }

    @Test
    void passed_casesOfAnotherModel_areLeftOutOfTheGate() {
        assertThat(tally(Fate.ACCEPTED, Fate.OTHER_MODEL, Fate.OTHER_MODEL).passed())
                .isTrue();
    }

    private static LastDraftTally tally(final Fate... fates) {
        final List<LastDraftTally.Entry> entries = new ArrayList<>();
        for (int i = 0; i < fates.length; i++) {
            entries.add(new LastDraftTally.Entry("run", MODEL, "s" + i, false, false, fates[i]));
        }
        return new LastDraftTally(entries);
    }

    @Test
    void run_casesOfAnotherModel_areCountedAndNotSent() throws URISyntaxException {
        final ScriptedModel model = new ScriptedModel();

        final LastDraftTally tally =
                new LastDraftReplay(model, "other").run(LastDraftCases.read(log("last-draft-trace.txt")));

        assertThat(model.sent).isEmpty();
        assertThat(tally.rows().getFirst().otherModel()).isEqualTo(3);
        assertThat(tally.passed()).isFalse();
    }
}
