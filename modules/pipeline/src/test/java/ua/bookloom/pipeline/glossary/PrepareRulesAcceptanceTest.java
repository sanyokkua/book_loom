package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.glossary.GlossaryServiceFixtures.PROJECT;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.NamesPassReport;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;

/**
 * What Prepare keeps and writes, proved on one invented book and the scripted model: a woman beside Corwin, a nickname
 * and a place the model answers in the target language, a held character, and an office written in two cases.
 */
class PrepareRulesAcceptanceTest extends NamesPassTestBase {

    private static List<String> inventedBook() {
        final List<String> lines = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            lines.add("Clementine waited beside Corwin. She smiled.");
            lines.add("The Warden nodded at the gate.");
            lines.add("Then Thorn laughed at the door.");
            lines.add("They met at Stone Bridge at dusk.");
        }
        lines.add("So Corwin climbed the hill. He did not pause.");
        for (int i = 0; i < 9; i++) {
            lines.add("And the warden lit a lantern.");
        }
        return lines;
    }

    private void prepared() {
        fixture.open(NamesPassFixture.brief("uk", NamePolicy.TRANSLITERATE), inventedBook());
        fixture.glossary.add(NamesPassFixture.untyped("Corwin"));
        fixture.glossary.add(NamesPassFixture.untyped("Thorn"));
        fixture.glossary.add(NamesPassFixture.untyped("Stone Bridge"));
        fixture.glossary.add(NamesPassFixture.untyped("Warden"));
        fixture.glossary.add(GlossaryEntry.of(
                GlossaryIds.of(PROJECT, "Clementine"),
                PROJECT,
                "Clementine",
                "Клементина",
                TermType.CHARACTER,
                Gender.UNKNOWN,
                false));
    }

    private NamesPassModel invented() {
        return new NamesPassModel()
                .reads("Corwin", "person", false, false)
                .reads("Thorn", "person", false, false)
                .reads("Stone Bridge", "place", false, false)
                .reads("Clementine", "person", false, false)
                .suggests("Corwin", "Корвін")
                .suggests("Thorn", "Шип")
                .suggests("Stone Bridge", "Кам’яний міст");
    }

    // A nickname and a place the model answers in Ukrainian are kept as answered: no rule asks for the letters they
    // open
    // with, and no name is written from another name's words.
    @Test
    void namesPass_translatedSpeakingName_isKept() {
        prepared();
        final NamesPassModel model = invented();

        final NamesPassReport report = succeeded(run(model));

        assertThat(held("Thorn"))
                .extracting(GlossaryEntry::target, GlossaryEntry::targetOrigin)
                .containsExactly("Шип", Origin.LIKELY);
        assertThat(held("Stone Bridge"))
                .extracting(GlossaryEntry::target, GlossaryEntry::targetOrigin)
                .containsExactly("Кам’яний міст", Origin.LIKELY);
        assertThat(report.untargeted()).doesNotContain("Thorn", "Stone Bridge");
        assertThat(model.formats().stream().filter("suggest-targets"::equals)).hasSize(1);
    }

    // Corwin is followed three times by the "she" of the woman beside him and once by his own "he", and the model
    // votes nothing: a count of the first pronoun after a name is no evidence, so his gender stays open.
    @Test
    void namesPass_neighbourPronouns_leaveGenderUnknown() {
        prepared();

        succeeded(run(invented()));

        assertThat(held("Corwin"))
                .extracting(GlossaryEntry::type, GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactly(TermType.CHARACTER, Gender.UNKNOWN, null);
    }

    // Clementine is on the English first-name list and followed by "she" three times, and the model votes nothing: a
    // first-name list and a pronoun count set no gender, so the held character stays without one.
    @Test
    void prepare_firstName_setsNoGender() {
        prepared();

        succeeded(run(invented()));

        assertThat(held("Clementine"))
                .extracting(GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactly(Gender.UNKNOWN, null);
    }

    // IF the pass still read the recurring words, THEN "warden" would cost a lexicon-reading call and land in the list.
    @Test
    void namesPass_commonWord_makesNoCallAndNoRow() {
        prepared();
        final NamesPassModel model = invented();

        succeeded(run(model));

        assertThat(model.formats()).doesNotContain("lexicon-reading", "term-choice");
        assertThat(model.kinds()).doesNotContain(CallKind.TERM_CHOICE);
        assertThat(fixture.lexiconNow()).isEmpty();
    }
}
