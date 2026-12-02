package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatRole;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.ProofreadItem;
import ua.bookloom.api.pipeline.ProofreadRoundStarted;
import ua.bookloom.api.pipeline.ProofreadWindowRead;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.proofread.Mark;
import ua.bookloom.pipeline.proofread.Mark.Tier;

class BookRunMeasuresTest {

    @Test
    void reasonPrefixes_marksWithRepeatedAndColonlessReasons_countsEachMarkOncePerPrefix() {
        final List<Mark> marks = List.of(
                new Mark("m1", Tier.MARKED, List.of("name form missing: A → B", "gender ending against: x")),
                new Mark("m2", Tier.MARKED, List.of("name form missing: C → D", "name form missing: E → F")),
                new Mark("m3", Tier.DOUBTFUL, List.of("no colon here")));

        assertThat(BookRunMeasures.reasonPrefixes(marks))
                .containsExactly(
                        entry("gender ending against", 1), entry("name form missing", 2), entry("no colon here", 1));
    }

    @Test
    void proofread_twoWindowsOneLost_countsReasonsOutcomesAndIds() {
        final List<JobEvent> events = twoWindowsOfThreePlanned();
        final List<StageProbe.Call> calls =
                List.of(call(CallKind.PROOFREAD, FinishReason.LENGTH), call(CallKind.PROOFREAD, FinishReason.STOP));

        final BookRunSummary.Proofread result = BookRunMeasures.proofread(events, calls);

        assertThat(result.windowsPlanned()).isEqualTo(3);
        assertThat(result.windowsRead()).isEqualTo(2);
        assertThat(result.windowsLost()).isEqualTo(1);
        assertThat(result.cutReplies()).isEqualTo(1);
        assertThat(result.listedReasons())
                .containsExactly(entry("audit negation", 1), entry("name form missing", 2), entry("unmarked", 1));
        assertThat(result.outcomes()).containsExactly(entry("KEPT", 1), entry("REJECTED", 2), entry("UNCHANGED", 1));
        assertThat(result.refusedBy()).containsExactly(entry("no-gain", 1), entry("score", 1));
        assertThat(result.keptIds()).containsExactly("s1");
        assertThat(result.refusedIds()).containsExactly("s2", "s3");
    }

    @Test
    void proofread_equalScoreKept_listsItsIds() {
        final List<JobEvent> events = List.of(
                new ProofreadRoundStarted(1, 1, 3, 3),
                new ProofreadWindowRead(
                        1,
                        List.of(
                                item("s1", ProofreadOutcome.KEPT, "", List.of(), true),
                                item("s2", ProofreadOutcome.KEPT, "", List.of(), false),
                                item("s3", ProofreadOutcome.REJECTED, "no-gain", List.of(), false))));

        final BookRunSummary.Proofread result = BookRunMeasures.proofread(events, List.of());

        assertThat(result.keptIds()).containsExactly("s1", "s2");
        assertThat(result.equalScoreKeptIds()).containsExactly("s1");
    }

    @Test
    void proofread_noEvents_isAllZero() {
        final BookRunSummary.Proofread result = BookRunMeasures.proofread(List.of(), List.of());

        assertThat(result.windowsPlanned()).isZero();
        assertThat(result.windowsRead()).isZero();
        assertThat(result.windowsLost()).isZero();
        assertThat(result.cutReplies()).isZero();
        assertThat(result.listedReasons()).isEmpty();
        assertThat(result.keptIds()).isEmpty();
    }

    @Test
    void drafts_lastDraftAndBareFlagged_countsEach() {
        final List<SegmentRecord> records = List.of(
                record("a", SegmentStatus.ACCEPTED, "t", SegmentPath.LAST_DRAFT),
                record("b", SegmentStatus.FLAGGED, null, SegmentPath.LAST_DRAFT),
                record("c", SegmentStatus.FLAGGED, null, SegmentPath.DRAFT),
                record("d", SegmentStatus.FLAGGED, "t", SegmentPath.DRAFT));

        final BookRunSummary.Drafts result = BookRunMeasures.drafts(records);

        assertThat(result.lastDraftsMade()).isEqualTo(2);
        assertThat(result.noTranslation()).isEqualTo(2);
        assertThat(result.noTranslationWithoutLastDraft()).isEqualTo(1);
    }

    @Test
    void proofreadEvents_snapshotAndWindowEvents_keepsOnlyTheProofreadOnes() {
        final ProofreadRoundStarted started = new ProofreadRoundStarted(1, 1, 1, 1);
        final ProofreadWindowRead read =
                new ProofreadWindowRead(1, List.of(item("s1", ProofreadOutcome.UNCHANGED, "", List.of())));
        final List<JobEvent> events = new java.util.concurrent.CopyOnWriteArrayList<>();

        final ua.bookloom.api.pipeline.JobListener listener = BookRunMeasures.proofreadEvents(events);
        listener.onEvent(started);
        listener.onEvent(read);
        listener.onEvent(new ua.bookloom.api.pipeline.StageStarted(
                ua.bookloom.api.pipeline.JobStage.TRANSLATE,
                new ua.bookloom.api.pipeline.JobProgress(ua.bookloom.api.pipeline.JobStage.TRANSLATE, 1, 2, 0, 0, 0)));

        assertThat(events).containsExactly(started, read);
    }

    private static List<JobEvent> twoWindowsOfThreePlanned() {
        return List.of(
                new ProofreadRoundStarted(1, 1, 3, 3),
                new ProofreadWindowRead(
                        1,
                        List.of(
                                item(
                                        "s1",
                                        ProofreadOutcome.KEPT,
                                        "",
                                        List.of("name form missing: A → B", "name form missing: C → D")),
                                item("s2", ProofreadOutcome.REJECTED, "no-gain", List.of("audit negation: x")))),
                new ProofreadWindowRead(
                        1,
                        List.of(
                                item(
                                        "s3",
                                        ProofreadOutcome.REJECTED,
                                        "score: words",
                                        List.of("name form missing: E → F")),
                                item("s4", ProofreadOutcome.UNCHANGED, "", List.of()))));
    }

    private static ProofreadItem item(
            final String id, final ProofreadOutcome outcome, final String reason, final List<String> marks) {
        return item(id, outcome, reason, marks, false);
    }

    private static ProofreadItem item(
            final String id,
            final ProofreadOutcome outcome,
            final String reason,
            final List<String> marks,
            final boolean equalScore) {
        return new ProofreadItem(id, "loc", "before", "after", outcome, reason, marks, equalScore);
    }

    private static StageProbe.Call call(final CallKind kind, final FinishReason finish) {
        final ChatRequest request = new ChatRequest(
                List.of(new ChatMessage(ChatRole.USER, "x")), null, null, null, null, null, null, null, kind);
        return new StageProbe.Call(request, false, "", null, Duration.ZERO, finish);
    }

    private static SegmentRecord record(
            final String id, final SegmentStatus status, final String target, final SegmentPath path) {
        return new SegmentRecord(
                "p1",
                id,
                "u1",
                0,
                SegmentKind.PARAGRAPH,
                status,
                target,
                target,
                null,
                null,
                1.0,
                null,
                List.of(),
                path,
                false,
                null);
    }
}
