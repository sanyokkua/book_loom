package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** One proofread edit applied to the current text: exact, case-sensitive, and only where its words occur once. */
class ProofreadCallEditTest {

    @Test
    void applied_findOccursOnce_replacesIt() {
        assertThat(ProofreadCall.applied("Івар взял ключ і вийшов.", "взял", "взяв"))
                .hasValue("Івар взяв ключ і вийшов.");
    }

    @Test
    void applied_findOccursTwice_isEmpty() {
        assertThat(ProofreadCall.applied("Тоді він сказав, що він прийде.", "він", "вона"))
                .isEmpty();
    }

    @Test
    void applied_findDiffersOnlyInCase_isEmpty() {
        assertThat(ProofreadCall.applied("Він прийшов.", "він", "вона")).isEmpty();
    }

    @Test
    void applied_findAbsent_isEmpty() {
        assertThat(ProofreadCall.applied("Він прийшов.", "пішов", "вийшов")).isEmpty();
    }

    @Test
    void applied_findEqualsReplace_isEmpty() {
        assertThat(ProofreadCall.applied("Він прийшов.", "прийшов", "прийшов")).isEmpty();
    }

    // Counted with overlaps: "аа" stands twice in "ааа", so the edit cannot say which one it means.
    @Test
    void applied_findOverlapsItself_isEmpty() {
        assertThat(ProofreadCall.applied("ааа", "аа", "б")).isEmpty();
    }

    @Test
    void applied_emptyFind_isEmpty() {
        assertThat(ProofreadCall.applied("Він прийшов.", "", "вона")).isEmpty();
    }

    @Test
    void applied_emptyReplace_deletesTheWords() {
        assertThat(ProofreadCall.applied("Він дуже швидко пішов.", "дуже ", "")).hasValue("Він швидко пішов.");
    }
}
