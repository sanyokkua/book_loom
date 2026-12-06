package ua.bookloom.pipeline.qa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.Severity;

/**
 * The merge at Max's veto (design D22): a merged text is refused only for a failed hard gate or a blocking or
 * repair-level finding the text in place lacks; a note, or a defect both texts share, refuses nothing.
 */
class NeverWorseAddedDefectsTest {

    private static final QaFinding PURITY =
            new QaFinding("language", Severity.HIGH, "a Latin letter in a Cyrillic word", "script-purity");
    private static final QaFinding LENGTH_REPAIR = new QaFinding("length", Severity.MEDIUM, "too short", "length");
    private static final QaFinding NAME_A =
            new QaFinding("glossary", Severity.MEDIUM, "the locked name Mirena is missing", "glossary");
    private static final QaFinding NAME_B =
            new QaFinding("glossary", Severity.MEDIUM, "the locked name Tarn is missing", "glossary");
    private static final QaFinding TYPOGRAPHY_NOTE =
            new QaFinding("typography", Severity.LOW, "quotes normalised", "typography");

    @Test
    void addedDefects_newBlockingAndRepairFindings_namesBoth() {
        assertThat(NeverWorse.addedDefects(qa(List.of(), PURITY, LENGTH_REPAIR), qa(List.of())))
                .containsExactly("script-purity", "length");
    }

    @Test
    void addedDefects_findingTheCurrentTextHasToo_namesNothing() {
        assertThat(NeverWorse.addedDefects(qa(List.of(), PURITY), qa(List.of(), PURITY)))
                .isEmpty();
    }

    // A second missing name is a new defect even though the glossary check already raised one on the current text.
    @Test
    void addedDefects_secondFindingOfACheckTheCurrentTextHas_namesTheCheck() {
        assertThat(NeverWorse.addedDefects(qa(List.of(), NAME_A, NAME_B), qa(List.of(), NAME_A)))
                .containsExactly("glossary");
    }

    // A repair-level finding on the current text does not hide a blocking one of the same check on the new text.
    @Test
    void addedDefects_repairBecomesBlock_namesTheCheck() {
        final QaFinding purityRepair =
                new QaFinding("language", Severity.MEDIUM, "a Latin letter in a Cyrillic word", "script-purity");

        assertThat(NeverWorse.addedDefects(qa(List.of(), PURITY), qa(List.of(), purityRepair)))
                .containsExactly("script-purity");
    }

    @Test
    void addedDefects_newNoteOnly_namesNothing() {
        assertThat(NeverWorse.addedDefects(qa(List.of(), TYPOGRAPHY_NOTE), qa(List.of())))
                .isEmpty();
    }

    @Test
    void addedDefects_failedHardGate_namesTheGate() {
        final QaResult broken =
                qa(List.of(CheckResult.hardGateFailed(CheckName.PLACEHOLDER, "placeholder multiset mismatch")));

        assertThat(NeverWorse.addedDefects(broken, qa(List.of()))).containsExactly("placeholder");
    }

    private static QaResult qa(final List<CheckResult> gates, final QaFinding... findings) {
        return new QaResult(gates, List.of(), 1.0, List.of(findings), false);
    }
}
