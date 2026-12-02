package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.ProofreadFixtures.decided;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;

/**
 * A proofread reply's edits of one segment, each applied and judged on its own in reply order against the text the
 * kept edits left (design D11), through the real gates. Invented ru→uk lines.
 */
class WindowVerdictsEditsTest {

    private static final String ID = WindowVerdictsTest.ID;
    private static final String PRINT = WindowVerdictsTest.PRINT;
    private static final String MARE_SOURCE = "Он купил кобылу.";
    private static final String MARE_FLAGGED = "Він купив кобылу.";

    // The second edit brings a Russian letter back: it is refused, and the first edit stays.
    @Test
    void decide_secondEditRefused_keepsTheFirst() {
        final WindowVerdicts.Decided decided =
                marked(List.of(Map.entry("кобылу", "кобилу"), Map.entry("купив", "купыв")));

        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo("Він купив кобилу.");
        assertThat(record.status()).isEqualTo(SegmentStatus.REVISED);
        assertThat(record.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.KEPT);
    }

    @Test
    void decide_anchorRemovedByAnEarlierEdit_dropsIt() {
        final WindowVerdicts.Decided decided =
                marked(List.of(Map.entry("кобылу", "кобилу"), Map.entry("кобылу", "конячку")));

        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo("Він купив кобилу.");
        assertThat(record.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.KEPT);
    }

    // Both small rewrites are kept at an equal score, and together they give the text back.
    @Test
    void decide_editsCancelOut_unchangedWithNoRevision() {
        final String current = "Він пішов додому довгою дорогою.";
        final SegmentRecord record = decided(ID, SegmentStatus.ACCEPTED, current);

        final WindowVerdicts.Decided decided = markedRead(
                "Он пошёл домой по длинной дороге.",
                record,
                List.of(Map.entry("пішов", "рушив"), Map.entry("рушив", "пішов")));

        final SegmentRecord after = decided.records().getFirst();
        assertThat(after.machineTarget()).isEqualTo(current);
        assertThat(after.status()).isEqualTo(SegmentStatus.ACCEPTED);
        assertThat(after.proofread())
                .extracting(ProofreadVerdict::outcome, ProofreadVerdict::before)
                .containsExactly(ProofreadOutcome.UNCHANGED, null);
    }

    // Both edits are kept, but the dropped second sentence still blocks: the text both edits left waits on the desk.
    @Test
    void decide_flaggedStillBlockedAfterEdits_proposesTheFinalText() {
        final SegmentRecord record = decided(ID, SegmentStatus.FLAGGED, "Він купив кобылу в сусіда на ринку.");

        final WindowVerdicts.Decided decided = markedRead(
                "Он купил кобылу у соседа на рынке. Потом он долго шёл домой через поле.",
                record,
                List.of(Map.entry("кобылу", "кобилу"), Map.entry("в сусіда", "у сусіда")));

        final SegmentRecord after = decided.records().getFirst();
        assertThat(after.machineTarget()).isEqualTo("Він купив кобылу в сусіда на ринку.");
        assertThat(after.status()).isEqualTo(SegmentStatus.FLAGGED);
        assertThat(after.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.PROPOSED);
        assertThat(decided.proposals())
                .extracting(Deferral::maskedProposal)
                .containsExactly("Він купив кобилу у сусіда на ринку.");
    }

    // Two small edits kept at an equal score: the segment is listed; one kept because it clears a finding is not.
    @Test
    void decide_equalScoreEditKept_isListed() {
        final String current = "Він пішов додому довгою дорогою.";
        final WindowVerdicts.Decided decided = markedRead(
                "Он пошёл домой по длинной дороге.",
                decided(ID, SegmentStatus.ACCEPTED, current),
                List.of(Map.entry("пішов", "рушив")));

        assertThat(decided.equalScored()).containsExactly(ID);
    }

    @Test
    void decide_onlyAClearingEditKept_isNotListed() {
        assertThat(marked(List.of(Map.entry("кобылу", "кобилу"))).equalScored()).isEmpty();
    }

    private static WindowVerdicts.Decided marked(final List<Map.Entry<String, String>> edits) {
        final Segment segment = segment(MARE_SOURCE);
        return WindowVerdictsTest.verdicts(List.of(), List.of())
                .decide(
                        List.of(WindowVerdictsTest.read(segment, decided(ID, SegmentStatus.FLAGGED, MARE_FLAGGED))),
                        Map.of(ID, edits),
                        PRINT);
    }

    // A paragraph marked by a doubt no check names, so a small rewrite at an equal score is kept.
    private static WindowVerdicts.Decided markedRead(
            final String source, final SegmentRecord record, final List<Map.Entry<String, String>> edits) {
        return WindowVerdictsTest.verdicts(List.of(), List.of())
                .decide(
                        List.of(new WindowVerdicts.Read(
                                segment(source),
                                record,
                                Objects.requireNonNull(MarkList.maskedTarget(record)),
                                List.of("doubt: register"))),
                        Map.of(ID, edits),
                        PRINT);
    }

    private static Segment segment(final String source) {
        return ProofreadFixtures.chapter("ch02.md", source)
                .units()
                .getFirst()
                .segments()
                .getFirst();
    }
}
