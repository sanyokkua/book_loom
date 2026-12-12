package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.ProofreadFixtures.decided;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.ProofreadItem;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;

/**
 * A proofread edit that changes few words is kept at an equal score, marked paragraph or not, and the window tells it
 * (design D14). A word doubled across a comma is a slip no check scores (the doubled-word check leaves it to speech),
 * so its fix leaves the score equal. Invented ru→uk lines.
 */
class WindowVerdictsEqualScoreTest {

    private static final String ID = WindowVerdictsTest.ID;
    private static final String SOURCE = "Он пошёл домой по длинной дороге.";
    private static final String DOUBLED = "Він пішов, пішов додому довгою дорогою.";
    private static final String FIXED = "Він пішов додому довгою дорогою.";
    private static final String REGISTER = "Він взял ключ і вийшов геть.";
    private static final String REGISTER_SOURCE = "Он взял ключ и вышел прочь.";
    private static final String BIG = "Ми обіцяли усім обов'язково повернутися невдовзі.";

    @Test
    void rewrite_unmarkedParagraph_keptRevised() {
        final WindowVerdicts.Decided decided = decide(SOURCE, DOUBLED, List.of(), Map.entry(DOUBLED, FIXED));

        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo(FIXED);
        assertThat(record.status()).isEqualTo(SegmentStatus.REVISED);
        assertThat(record.proofread())
                .extracting(ProofreadVerdict::outcome, ProofreadVerdict::before)
                .containsExactly(ProofreadOutcome.KEPT, DOUBLED);
        assertThat(decided.equalScored()).containsExactly(ID);
    }

    @Test
    void rewrite_markedParagraph_keptRevised() {
        final WindowVerdicts.Decided decided =
                decide(REGISTER_SOURCE, REGISTER, List.of("doubt: register"), Map.entry("взял", "взяв"));

        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo("Він взяв ключ і вийшов геть.");
        assertThat(record.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.KEPT);
        assertThat(decided.equalScored()).containsExactly(ID);
    }

    @Test
    void rewrite_largeRewriteAtEqualScore_rejectedNoGain() {
        final WindowVerdicts.Decided decided = decide(SOURCE, DOUBLED, List.of(), Map.entry(DOUBLED, BIG));

        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo(DOUBLED);
        assertThat(record.proofread())
                .extracting(ProofreadVerdict::outcome, ProofreadVerdict::reason)
                .containsExactly(ProofreadOutcome.REJECTED, "no-gain");
        assertThat(decided.equalScored()).isEmpty();
    }

    @Test
    void notice_equalScoreKeep_itemTellsIt() {
        final WindowVerdicts.Decided decided = decide(SOURCE, DOUBLED, List.of(), Map.entry(DOUBLED, FIXED));
        final ProofreadWindow window = new ProofreadWindow(List.of(ID), Map.of(), null, null);
        final WindowReader.Question question = new WindowReader.Question(
                1, window, new ProofreadCall.Texts(Map.of(ID, SOURCE), Map.of(ID, DOUBLED)), null, "fp");

        final ProofreadItem item =
                WindowNotice.of(question, decided, Map.of()).items().getFirst();

        assertThat(item.outcome()).isEqualTo(ProofreadOutcome.KEPT);
        assertThat(item.equalScore()).isTrue();
    }

    private static WindowVerdicts.Decided decide(
            final String source,
            final String current,
            final List<String> reasons,
            final Map.Entry<String, String> edit) {
        final Segment segment = ProofreadFixtures.chapter("ch02.md", source)
                .units()
                .getFirst()
                .segments()
                .getFirst();
        final SegmentRecord record = decided(ID, SegmentStatus.ACCEPTED, current);
        return WindowVerdictsTest.verdicts(List.of(), List.of())
                .decide(
                        List.of(new WindowVerdicts.Read(
                                segment, record, Objects.requireNonNull(MarkList.maskedTarget(record)), reasons)),
                        Map.of(ID, List.of(edit)),
                        "r2:whole");
    }
}
