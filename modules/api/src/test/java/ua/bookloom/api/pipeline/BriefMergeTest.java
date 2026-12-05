package ua.bookloom.api.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.FieldEvidence.Basis;
import ua.bookloom.api.project.Address;
import ua.bookloom.api.project.AddressForm;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.Narrator.GenderOrigin;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.QuoteStyle;
import ua.bookloom.api.project.Register;

/** One rule writes a suggestion into the brief: the policy keys stay, the likely marks follow the suggestion. */
class BriefMergeTest {

    private static final QuoteStyle QUOTES = new QuoteStyle("«", "»", "„", "“");
    private static final Address ADDRESS = new Address(AddressForm.FORMAL, AddressForm.INFORMAL);
    private static final Map<String, String> CONVENTIONS = Map.of("hyphenSpacing", "spaced");
    private static final ua.bookloom.api.project.BriefField GENRE_MARK = ua.bookloom.api.project.BriefField.GENRE;

    private static BookBrief withKeys(final BookBrief brief, final Set<ua.bookloom.api.project.BriefField> likely) {
        return brief.withApostrophe("’")
                .withQuoteStyle(QUOTES)
                .withDefaultAddress(ADDRESS)
                .withConventions(CONVENTIONS)
                .withLikely(likely);
    }

    private static BriefSuggestion suggestion(
            @Nullable final String genre, final Register register, final Map<BriefField, FieldEvidence> evidence) {
        return new BriefSuggestion(
                genre, register, null, "adults", NarratorPerson.UNSPECIFIED, Gender.UNKNOWN, evidence);
    }

    @Test
    void apply_brief_keepsApostropheQuoteStyleAddressAndConventions() {
        final BookBrief held = withKeys(BookBrief.defaults("en"), Set.of());

        final BookBrief merged = BriefMerge.apply(held, suggestion("Gothic novel", Register.FORMAL_LITERARY, Map.of()));

        assertThat(merged.genre()).isEqualTo("Gothic novel");
        assertThat(merged.apostrophe()).isEqualTo("’");
        assertThat(merged.quoteStyle()).isEqualTo(QUOTES);
        assertThat(merged.defaultAddress()).isEqualTo(ADDRESS);
        assertThat(merged.conventions()).isEqualTo(CONVENTIONS);
    }

    // IF a likely field were not stored, THEN a guess would later read as a settled value.
    @Test
    void apply_likelyFields_areStoredAsLikely() {
        final Map<BriefField, FieldEvidence> evidence = Map.of(
                BriefField.GENRE, new FieldEvidence(Basis.LIKELY, List.of(), 1, 3),
                BriefField.AUDIENCE, new FieldEvidence(Basis.PASSAGES, List.of(), 3, 3));

        final BookBrief merged = BriefMerge.apply(
                BookBrief.defaults("en"), suggestion("Gothic novel", Register.FORMAL_LITERARY, evidence));

        assertThat(merged.likely()).containsExactly(GENRE_MARK);
    }

    // The register of a LIKELY field counts as kept: the model's best guess is applied and marked.
    @Test
    void apply_likelyRegister_isApplied() {
        final Map<BriefField, FieldEvidence> evidence =
                Map.of(BriefField.REGISTER, new FieldEvidence(Basis.LIKELY, List.of(), 1, 3));

        final BookBrief merged = BriefMerge.apply(
                BookBrief.defaults("en"), suggestion("Gothic novel", Register.FORMAL_LITERARY, evidence));

        assertThat(merged.register()).isEqualTo(Register.FORMAL_LITERARY);
        assertThat(merged.likely()).contains(ua.bookloom.api.project.BriefField.REGISTER);
    }

    // A field the model left empty (null genre) keeps what the person wrote.
    @Test
    void apply_fieldTheModelLeftEmpty_keepsTheBriefs() {
        final BookBrief held = BookBrief.defaults("en").withGenre("Fairy tale");

        final BookBrief merged = BriefMerge.apply(held, suggestion(null, Register.NEUTRAL, Map.of()));

        assertThat(merged.genre()).isEqualTo("Fairy tale");
    }

    // A narrator the person chose is never replaced by a guess.
    @Test
    void apply_narratorThePersonChose_isNeverReplaced() {
        final Narrator chosen = new Narrator(NarratorPerson.FIRST, Gender.MALE, GenderOrigin.PERSON, List.of());
        final BookBrief held = BookBrief.defaults("en").withNarrator(chosen);
        final BriefSuggestion guess =
                new BriefSuggestion(null, Register.NEUTRAL, null, null, NarratorPerson.FIRST, Gender.FEMALE, Map.of());

        final BookBrief merged = BriefMerge.apply(held, guess);

        assertThat(merged.narrator()).isEqualTo(chosen);
    }

    // An uncertain register is not a suggestion: the person's own stays.
    @Test
    void apply_uncertainRegister_keepsTheBriefs() {
        final BookBrief held = BookBrief.defaults("en");
        final Map<BriefField, FieldEvidence> evidence =
                Map.of(BriefField.REGISTER, new FieldEvidence(Basis.UNCERTAIN, List.of(), 0, 3));

        final BookBrief merged = BriefMerge.apply(held, suggestion(null, Register.FORMAL_LITERARY, evidence));

        assertThat(merged.register()).isEqualTo(Register.NEUTRAL);
    }

    // A field the suggestion rewrote is the model's now, so its old likely mark goes.
    @Test
    void apply_rewrittenField_dropsItsOldLikelyMark() {
        final BookBrief held = BookBrief.defaults("en").withGenre("Romance").withLikely(Set.of(GENRE_MARK));

        final BookBrief merged = BriefMerge.apply(held, suggestion("Gothic novel", Register.NEUTRAL, Map.of()));

        assertThat(merged.likely()).doesNotContain(GENRE_MARK);
    }
}
