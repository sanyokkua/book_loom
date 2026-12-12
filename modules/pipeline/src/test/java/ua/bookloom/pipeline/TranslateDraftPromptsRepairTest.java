package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.ByteSpanAnchor;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.pipeline.heal.RepairReplies;
import ua.bookloom.pipeline.heal.RepairReply;

/** A repair reply, read as a run reads it: a batch of one whose stray control code at an edge is dropped. */
class TranslateDraftPromptsRepairTest {

    private final TranslateDraftPrompts prompts =
            new TranslateDraftPrompts(TestPlanners.planner("en", "uk"), new ObjectMapper());

    private Result<RepairReply> readTarget(final String target, final String source) {
        final String reply = "{\"items\":[{\"id\":\"1\",\"target\":\"" + target + "\"}]}";
        final DraftAttempt attempt = new DraftAttempt(segment(source), null, source, "", null, List.of(), false, null);
        return RepairReplies.read(
                Result.ok(new ChatResponse(reply, FinishReason.STOP)), text -> prompts.parseRepair(text, attempt));
    }

    // IF a quote code at an edge of a repair reply made the whole reply malformed, THEN a clean text the model wrote
    // would be thrown away (the U+001E glitch of the Oct 10 runs).
    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(
            strings = {
                "\\u001eВін відчинив старі двері.",
                "Він відчинив старі двері.\\u001d",
                "\\u0001Він відчинив старі двері.",
                "Він відчинив старі двері.\\u0007",
                "\\u001eВін відчинив старі двері.\\u001d",
                "\\u0001Він відчинив старі двері.\\u0007"
            })
    void parseRepair_controlCodeAtAnEdgeOfAQuoteFreeText_returnsTheTextWithoutIt(final String target) {
        final Result<RepairReply> read = readTarget(target, "He opened the old door.");

        assertThat(read.data()).isEqualTo(new RepairReply.Rewritten("Він відчинив старі двері."));
    }

    // A code inside the text is not at an edge, so stripping the edges never hides a damaged middle.
    @Test
    void parseRepair_controlCodeInsideTheText_isStillMalformed() {
        final Result<RepairReply> read = readTarget("Він відчинив\\u0001 старі двері.", "He opened the old door.");

        assertThat(read.data()).isInstanceOf(RepairReply.Malformed.class);
    }

    @Test
    void parseRepair_pairedCodesAroundAQuoteTheSourceHas_mapToGuillemets() {
        final Result<RepairReply> read =
                readTarget("\\u001eНе сьогодні\\u001d, — сказала вона.", "\"Not tonight,\" she said.");

        assertThat(read.data()).isEqualTo(new RepairReply.Rewritten("«Не сьогодні», — сказала вона."));
    }

    private static Segment segment(final String masked) {
        return new Segment(
                "ch01.xhtml:1",
                "ch01.xhtml",
                1,
                SegmentKind.PARAGRAPH,
                masked,
                masked,
                Map.of(),
                "hash1",
                null,
                null,
                new ByteSpanAnchor(0, masked.length()),
                null,
                SegmentStatus.PENDING,
                0.0,
                null,
                List.of(),
                List.of());
    }
}
