package ua.bookloom.pipeline.checks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.document.UnitRole;

/** Reply residue (JSON closers, wrapper labels) the model leaves in a target, from the Glass Harbour hand run. */
class ResidueCheckTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "brace-bracket tail seg 182|\"Miles, where'd she go?\"|«Майлз, куди вона пішла?»}]}Outcome: {",
                "closers and dollar seg 31|\"Looks Russian to me,\" he said.|«Схоже на російську», — сказав він.»}]}}$",
                "label starting the text|He left.|Translation: Він пішов.",
                "label after a quote|\"He left.\"|«Output: Він пішов.»",
                "label before a brace|He left.|Він пішов. Outcome: {\"target\"",
                "label ending the text|He left.|Він пішов. Outcome:",
            })
    void find_residueInTarget_isBlocking(final String name, final String source, final String target) {
        assertThat(ResidueCheck.find(source, target, "uk")).hasValueSatisfying(finding -> {
            assertThat(finding.kind()).isEqualTo(FindingKind.PROTOCOL_LEAK);
            assertThat(finding.blocking()).isTrue();
        });
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "clean dialogue|\"Miles, where'd she go?\"|«Майлз, куди вона пішла?»",
                "braces the source has|Use {x} here.|Використай {x} тут.",
                "brackets the source has|See note [1].|Дивись примітку [1].",
                "label inside a sentence|He left. Done.|Він пішов. Translation: готово",
            })
    void find_cleanTarget_isEmpty(final String name, final String source, final String target) {
        assertThat(ResidueCheck.find(source, target, "uk")).isEmpty();
    }

    // IF the label rule read an English target, THEN a book's own "Target:" line could never be translated into
    // English.
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "en|Ціль: знищити міст.|Target: destroy the bridge.",
                "en-GB|Результат: нічия.|Outcome: a draw.",
            })
    void find_englishTargetStartingWithALabelWord_isEmpty(final String tag, final String source, final String target) {
        assertThat(ResidueCheck.find(source, target, tag)).isEmpty();
    }

    @Test
    void find_englishTargetWithReplyClosers_isStillBlocking() {
        assertThat(ResidueCheck.find("Він пішов.", "He left.}]}Outcome: {", "en"))
                .isPresent();
    }

    @Test
    void run_textChecks_includesResidueFinding() {
        assertThat(TextChecks.run("He left.", "Він пішов.}]}", "en", "uk", List.of(), List.of()))
                .extracting(CheckFinding::kind)
                .contains(FindingKind.PROTOCOL_LEAK);
    }

    @Test
    void find_labelBeforeAQuotedBraceOrBeforeAFinalLineEnd_isBlocking() {
        assertThat(ResidueCheck.find("He left {", "Він пішов. Target:  \"{", "uk"))
                .isPresent();
        assertThat(ResidueCheck.find("He left.", "Він пішов. Target:\u2028", "uk"))
                .isPresent();
        assertThat(ResidueCheck.find("He left.", "Він пішов. Target: далі", "uk"))
                .isEmpty();
    }

    @Test
    void find_sourceWithTheSameLabel_isNotASurplus() {
        assertThat(ResidueCheck.find("Output: x", "Вивід. Output:", "uk")).isEmpty();
    }

    @Test
    void addedLabel_titleOpeningWithALabelTheSourceLacks_isBlocking() {
        assertThat(ResidueCheck.addedLabel("The Quiet Shore", "Назва: Тихий берег", UnitRole.FRONT_MATTER))
                .hasValueSatisfying(finding -> {
                    assertThat(finding.kind()).isEqualTo(FindingKind.PROTOCOL_LEAK);
                    assertThat(finding.blocking()).isTrue();
                    assertThat(finding.span().text()).isEqualTo("Назва:");
                });
    }

    // A label the source has is the book's own; a colon after more than three words or inside the text is no label;
    // running prose may introduce speech with a colon after "he said".
    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "source has a label|FRONT_MATTER|Title: The Quiet Shore|Назва: Тихий берег",
                "colon later in the text|FRONT_MATTER|The Quiet Shore and the sea|Тихий берег і море: повість",
                "no label|FRONT_MATTER|The Quiet Shore|Тихий берег",
                "running prose|BODY|He said, \"Come.\"|Він сказав: «Іди».",
            })
    void addedLabel_noAddedLabel_isEmpty(
            final String name, final UnitRole role, final String source, final String target) {
        assertThat(ResidueCheck.addedLabel(source, target, role)).isEmpty();
    }

    @Test
    void find_longBlankRunsAfterLabels_isLinear() {
        final String target = "x " + ("Target:" + " ".repeat(2_000) + "x ").repeat(200);

        assertTimeoutPreemptively(
                Duration.ofSeconds(5),
                () -> assertThat(ResidueCheck.find("a", target, "uk")).isEmpty());
    }
}
