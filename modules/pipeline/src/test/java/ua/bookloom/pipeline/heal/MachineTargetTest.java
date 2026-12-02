package ua.bookloom.pipeline.heal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.pipeline.qa.CheckName;
import ua.bookloom.pipeline.qa.CheckResult;
import ua.bookloom.pipeline.qa.QaResult;

/** What a draft that failed a gate keeps as the machine target, which export then writes for a flagged segment. */
class MachineTargetTest {

    private static final String DRAFT = "Двері були зачинені.";
    private static final String MASKED = "Двері були зачинені.";

    private static QaResult failing(final CheckName... gates) {
        final List<CheckResult> failed = List.of(gates).stream()
                .map(gate -> CheckResult.hardGateFailed(gate, "failed"))
                .toList();
        return new QaResult(failed, List.of(), 0.5, List.of(), false);
    }

    // A reply in the wrong alphabet is still a translation a person can fix, so it stays the segment's draft.
    @Test
    void standingOn_onlyAlphabetFails_keepsTheDraft() {
        final MachineTarget target = MachineTarget.standingOn(DRAFT, MASKED, failing(CheckName.ALPHABET));

        assertThat(target).isEqualTo(new MachineTarget(DRAFT, MASKED));
    }

    // A reply in a different language is no translation at all, so nothing is kept and export writes the source.
    @Test
    void standingOn_languageIdentityFails_keepsNone() {
        final MachineTarget target = MachineTarget.standingOn(DRAFT, MASKED, failing(CheckName.LANGUAGE_IDENTITY));

        assertThat(target).isEqualTo(MachineTarget.none());
    }
}
