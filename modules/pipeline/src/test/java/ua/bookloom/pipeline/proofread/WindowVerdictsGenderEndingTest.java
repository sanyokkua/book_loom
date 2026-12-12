package ua.bookloom.pipeline.proofread;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.proofread.ProofreadFixtures.PROJECT;
import static ua.bookloom.pipeline.proofread.ProofreadFixtures.decided;
import static ua.bookloom.pipeline.proofread.ProofreadFixtures.whole;

import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TestDocuments;
import ua.bookloom.pipeline.audit.FinalAudit;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.typography.TypographyGate;

/**
 * The gender-scope limit of a proofread fix for a gender now known (owner decision 2026-12-12): a fix for the
 * narrator's gender may also change a word only in its gender ending, at the same word count; a fix for a character's
 * gender may still change only the words the gender check found wrong. Invented ru→uk lines.
 */
class WindowVerdictsGenderEndingTest {

    private static final BookBrief BRIEF = ProofreadFixtures.brief("ru", "uk");
    private static final String ID = "ch02.md:0";
    private static final String NARRATOR_REASON = "gender now known: narrator — male";

    private static final String NARRATOR_SOURCE =
            "Я услышала крик и, раздираемая страхом, спряталась, как настоящая трусиха.";
    private static final String NARRATOR_CURRENT =
            "Я почула крик і, роздерта страхом, сховалася, мов справжня боягузка.";

    private static final GlossaryEntry IVAR =
            GlossaryEntry.of("p:Ивар", PROJECT, "Ивар", "Івар", TermType.CHARACTER, Gender.FEMALE, false);
    private static final String CHARACTER_SOURCE = "Ивар услышала крик и, раздираемая страхом, спряталась.";
    private static final String CHARACTER_CURRENT = "Івар почув крик і, роздертий страхом, сховався.";

    @Test
    void narratorFix_changesFlaggedVerbAndGenderEndings_keptAndDeferralSettled() {
        final String rewrite = "Я почув крик і, роздертий страхом, сховався, мов справжній боягуз.";

        final WindowVerdicts.Decided decided = decideNarrator(NARRATOR_CURRENT, rewrite);

        assertThat(decided.records().getFirst().machineTarget()).isEqualTo(rewrite);
        assertThat(decided.resolved()).containsExactly("d-narrator");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // one word more
                "Я почув гучний крик і, роздертий страхом, сховався, мов справжній боягуз.",
                // one word less
                "Я почув крик і, роздертий страхом, сховався, мов боягуз."
            })
    void narratorFix_changesWordCount_refused(final String rewrite) {
        assertRefused(decideNarrator(NARRATOR_CURRENT, rewrite), NARRATOR_CURRENT, "words became");
    }

    @Test
    void narratorFix_changesAnotherStem_refused() {
        final String current = "Я почула крик, і їхня тиша злякала мене.";

        final WindowVerdicts.Decided decided = decideNarrator(current, "Я почув крик, і його тиша злякала мене.");

        assertRefused(decided, current, "їхня → його");
    }

    @Test
    void characterFix_changesAGenderEndingOutsideTheFlaggedWords_stillRefused() {
        final String rewrite = "Івар почула крик і, роздерта страхом, сховалася.";
        final Deferral waiting =
                new Deferral("d-ivar", PROJECT, ID, DeferralReason.GENDER_CHANGED, "Ивар", null, null, null);

        final WindowVerdicts.Decided decided = decide(
                CHARACTER_SOURCE,
                CHARACTER_CURRENT,
                rewrite,
                List.of(IVAR),
                Narrator.unspecified(),
                waiting,
                "gender now known: Івар — female");

        assertRefused(decided, CHARACTER_CURRENT, "роздертий → роздерта");
    }

    private static void assertRefused(final WindowVerdicts.Decided decided, final String current, final String word) {
        final SegmentRecord record = decided.records().getFirst();
        assertThat(record.machineTarget()).isEqualTo(current);
        assertThat(record.proofread()).extracting(ProofreadVerdict::outcome).isEqualTo(ProofreadOutcome.REJECTED);
        assertThat(Objects.requireNonNull(record.proofread()).reason())
                .startsWith("gender-scope")
                .contains(word);
        assertThat(decided.resolved()).isEmpty();
    }

    private static WindowVerdicts.Decided decideNarrator(final String current, final String rewrite) {
        final Deferral waiting = new Deferral(
                "d-narrator", PROJECT, ID, DeferralReason.GENDER_UNKNOWN, DeferralRegister.NARRATOR, null, null, null);
        return decide(
                NARRATOR_SOURCE,
                current,
                rewrite,
                List.of(),
                new Narrator(NarratorPerson.FIRST, Gender.MALE),
                waiting,
                NARRATOR_REASON);
    }

    @SuppressWarnings("checkstyle:ParameterNumber")
    private static WindowVerdicts.Decided decide(
            final String source,
            final String current,
            final String rewrite,
            final List<GlossaryEntry> glossary,
            final Narrator narrator,
            final Deferral waiting,
            final String reason) {
        final Document document = ProofreadFixtures.chapter("ch02.md", source);
        final SegmentRecord record = decided(ID, SegmentStatus.ACCEPTED, current);
        final GateFunction gate =
                TypographyGate.around(GateFunction.of(TestDocuments.documents(), BookFormat.EPUB), "uk");
        final ProofreadJudge judge = new ProofreadJudge(new ProofreadJudge.Book(
                ProofreadFixtures.frame(BRIEF),
                NamePolicy.TRANSLITERATE,
                glossary,
                new FinalAudit.Book(BRIEF, document, glossary),
                gate));
        final WindowVerdicts verdicts = new WindowVerdicts(
                judge, new WindowVerdicts.Facts(PROJECT, "uk", MarkList.byTerm(glossary), narrator, List.of(waiting)));
        return verdicts.decide(
                List.of(new WindowVerdicts.Read(
                        document.units().getFirst().segments().getFirst(),
                        record,
                        Objects.requireNonNull(MarkList.maskedTarget(record)),
                        List.of(reason))),
                whole(ID, current, rewrite),
                "fingerprint");
    }
}
