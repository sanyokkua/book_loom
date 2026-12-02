package ua.bookloom.pipeline.heal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.pipeline.TestDocuments;
import ua.bookloom.pipeline.qa.CheckName;
import ua.bookloom.pipeline.qa.CheckResult;
import ua.bookloom.pipeline.qa.QaResult;

/** What a refused last draft keeps as the machine target: a text that is a translation, however a check judged it. */
class MachineTargetLastDraftTest {

    private static final String SOURCE = "She closed the window. Then she sat down.";
    private static final String REPLY = "Вона зачинила вікно і сіла.";

    @TempDir
    private Path tempDir;

    private DraftOutcome.Drafted draft(final String reply) {
        return QualityLoopFixtures.drafted(
                QualityLoopFixtures.markdownSegment(tempDir.resolve("Book.md"), SOURCE),
                TestDocuments.documents(),
                reply);
    }

    private static QaResult hardFailing(final CheckName gate) {
        return new QaResult(List.of(CheckResult.hardGateFailed(gate, "failed")), List.of(), 0.5, List.of(), true);
    }

    private static QaResult softFailing(final CheckName check) {
        return new QaResult(List.of(), List.of(CheckResult.fail(check, "failed")), 0.5, List.of(), true);
    }

    // A reply that lost a sentence is still a paragraph a reader can read, so it is kept for export and for review.
    @Test
    void ofLastDraft_sentenceCountFails_keepsTheText() {
        final DraftOutcome.Drafted drafted = draft(REPLY);

        final MachineTarget target = MachineTarget.ofLastDraft(drafted, hardFailing(CheckName.SENTENCE_COUNT));

        assertThat(target).isEqualTo(new MachineTarget(drafted.restoredTarget(), drafted.maskedForm()));
        assertThat(target.restored()).isEqualTo(REPLY);
    }

    // A reply that is still in the source language is no translation, so nothing is kept.
    @Test
    void ofLastDraft_languageIdentityFails_keepsNone() {
        assertThat(MachineTarget.ofLastDraft(draft(SOURCE), hardFailing(CheckName.LANGUAGE_IDENTITY)))
                .isEqualTo(MachineTarget.none());
    }

    // A soft check that fails outright (here the echo of the source) says the text is no translation.
    @Test
    void ofLastDraft_echoFailsOutright_keepsNone() {
        assertThat(MachineTarget.ofLastDraft(draft(SOURCE), softFailing(CheckName.ECHO)))
                .isEqualTo(MachineTarget.none());
    }

    // A soft check outside the three that name a non-translation (length) leaves the text kept.
    @Test
    void ofLastDraft_lengthFailsOutright_keepsTheText() {
        assertThat(MachineTarget.ofLastDraft(draft(REPLY), softFailing(CheckName.LENGTH))
                        .restored())
                .isEqualTo(REPLY);
    }
}
