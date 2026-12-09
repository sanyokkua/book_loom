package ua.bookloom.api.project;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AppliedEditTest {

    @Test
    void from_findingMadeByToFinding_readsTheSameEditBack() {
        final AppliedEdit edit = new AppliedEdit("gender", "він пішла", "вона пішла");

        assertThat(AppliedEdit.from(stored(edit))).contains(edit);
    }

    @Test
    void from_deletionEdit_keepsAnEmptyReplacement() {
        final AppliedEdit edit = new AppliedEdit("invented-word", "абракадабра ", "");

        assertThat(AppliedEdit.from(stored(edit))).contains(edit);
    }

    @Test
    void from_findingOfAnotherCheck_isEmpty() {
        assertThat(AppliedEdit.from(new QaFinding("script", Severity.LOW, "x␞y", "script-purity")))
                .isEmpty();
    }

    /** The form the review desk stores an applied edit in: a low finding that never blocks, quote and replacement joined. */
    private static QaFinding stored(final AppliedEdit edit) {
        return new QaFinding(
                edit.criterion(),
                Severity.LOW,
                edit.quote() + AppliedEdit.SEPARATOR + edit.replacement(),
                AppliedEdit.RAISED_BY);
    }
}
