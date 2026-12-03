package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.ProofreadItem;
import ua.bookloom.api.pipeline.ProofreadWindowRead;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.ui.i18n.MessageKey;

/**
 * The activity log's kinds and its entry for a read proofread window: the `proof` kind, naming the segments and never
 * their text.
 */
class ActivityLogTest extends LiveSessionTestBase {

    // IF a kind for work the run no longer does stayed in the list, THEN the log's filter would offer an empty kind.
    @Test
    void kinds_listed_areSeven() {
        assertThat(Arrays.stream(LogKind.values()).map(LogKind::tag).toList())
                .containsExactly("ok", "fix", "mem", "proof", "retry", "err", "info");
    }

    // IF a read proofread window left no `proof` line naming where it read, THEN the log could not say what the last
    // pass touched; the texts are book text and stay out of the entry.
    @Test
    void windowRead_kindProofNamesTheSegment() {
        final RunSession session = session();

        session.onEvent(new ProofreadWindowRead(
                1,
                List.of(new ProofreadItem(
                        "ch7.xhtml:42",
                        "ch7 · p42",
                        "Ліна сказав.",
                        "Ліна сказала.",
                        ProofreadOutcome.KEPT,
                        "",
                        List.of(),
                        false))));
        tick(session);

        assertThat(logEntries()).singleElement().satisfies(entry -> {
            assertThat(entry.kind()).isEqualTo(LogKind.PROOF);
            assertThat(entry.kind().tag()).isEqualTo("proof");
            assertThat(entry.messageKey()).isEqualTo(MessageKey.LOG_PROOFREAD);
            assertThat(entry.args()).containsExactly("ch7 · p42", "1", "0", "0", "0");
            assertThat(String.join(" ", entry.args())).doesNotContain("Ліна");
        });
    }
}
