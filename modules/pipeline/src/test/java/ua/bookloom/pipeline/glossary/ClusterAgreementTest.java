package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.glossary.SuggestFixtures.entry;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Suggestion;

/** The word-by-word agreement of a person's spellings (15i.N6), below the call that uses it. */
class ClusterAgreementTest {

    private static final GlossaryEntry FULL = entry("Arlo Venn", TermType.CHARACTER, Gender.MALE, "Арло Венн");
    private static final GlossaryEntry SURNAME = entry("Venn", TermType.CHARACTER, Gender.MALE, null);
    private static final GlossaryEntry ADDRESS = entry("Mr Venn", TermType.CHARACTER, Gender.MALE, null);

    private static ClusterAgreement over(final GlossaryEntry... asked) {
        final List<GlossaryEntry> held = List.of(FULL, SURNAME, ADDRESS);
        return ClusterAgreement.over(NameClusters.of(held, null, "en"), held, List.of(asked));
    }

    @Test
    void statementFor_surnameOfAHeldFullName_namesTheWordItTakes() {
        assertThat(over(SURNAME).statementFor(SURNAME)).hasValue("Arlo Venn → Арло Венн, so Venn → Венн");
    }

    @Test
    void statementFor_formOfAddressWithAWordTheFullNameLacks_statesOnlyTheFullName() {
        assertThat(over(ADDRESS).statementFor(ADDRESS))
                .hasValueSatisfying(line ->
                        assertThat(line).isEqualTo("Arlo Venn → Арло Венн").doesNotContain("so"));
    }

    @Test
    void statementFor_fullNameItself_isEmpty() {
        assertThat(over(FULL).statementFor(FULL)).isEmpty();
    }

    @Test
    void align_fullNameRenderedWithAHyphen_keepsTheFullNamesWholeWord() {
        final List<GlossaryEntry> held = List.of(FULL.withTarget("Арло-Венн"), SURNAME);
        final ClusterAgreement agreement =
                ClusterAgreement.over(NameClusters.of(held, null, "en"), held, List.of(SURNAME));

        assertThat(agreement.align(List.of(new Suggestion(SURNAME, "Вен"))))
                .extracting(Suggestion::target)
                .containsExactly("Венн");
    }

    @Test
    void align_renderingWithAnotherNumberOfWordsThanItsName_isLeftAlone() {
        final List<GlossaryEntry> held = List.of(FULL.withTarget("Арло Венн Третій"), SURNAME);
        final ClusterAgreement agreement =
                ClusterAgreement.over(NameClusters.of(held, null, "en"), held, List.of(SURNAME));

        assertThat(agreement.align(List.of(new Suggestion(SURNAME, "Вен"))))
                .extracting(Suggestion::target)
                .containsExactly("Вен");
    }

    // Two places that share a word are two names: each keeps the rendering the model gave it.
    @Test
    void align_twoPlacesSharingAWord_keepTheirOwnRenderings() {
        final GlossaryEntry marrow = entry("Marrow Bridge", TermType.PLACE, Gender.UNKNOWN, null);
        final GlossaryEntry row = entry("Bridge Row", TermType.PLACE, Gender.UNKNOWN, null);
        final List<GlossaryEntry> held = List.of(marrow, row);
        final ClusterAgreement agreement = ClusterAgreement.over(NameClusters.of(held, null, "en"), held, held);

        assertThat(agreement.align(List.of(new Suggestion(marrow, "Міст Марроу"), new Suggestion(row, "Брідж-роу"))))
                .extracting(Suggestion::target)
                .containsExactly("Міст Марроу", "Брідж-роу");
    }

    // Only the person's rendering binds the other spellings (15i review): an earlier suggestion nobody confirmed is not
    // the cluster's rendering, so a spelling asked now keeps the call's own answer.
    @Test
    void align_fullNameWithOnlyASuggestedRendering_bindsNothing() {
        final List<GlossaryEntry> held = List.of(FULL.withTarget(null).withSuggestedTarget("Арло Вен"), SURNAME);
        final ClusterAgreement agreement =
                ClusterAgreement.over(NameClusters.of(held, null, "en"), held, List.of(SURNAME));

        assertThat(agreement.align(List.of(new Suggestion(SURNAME, "Венн"))))
                .extracting(Suggestion::target)
                .containsExactly("Венн");
        assertThat(agreement.statementFor(SURNAME)).isEmpty();
    }
}
