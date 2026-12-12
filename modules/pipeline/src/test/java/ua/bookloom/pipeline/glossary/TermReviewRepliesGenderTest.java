package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static ua.bookloom.pipeline.glossary.ReadingFixtures.NO_TALLY;
import static ua.bookloom.pipeline.glossary.ReadingFixtures.tally;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.NameWindows.Evidence;
import ua.bookloom.pipeline.glossary.NameWindows.Window;
import ua.bookloom.pipeline.glossary.TermReviewReplies.Verdict;

/**
 * A model's gender is verified only when the book agrees (15i.N1): most of the windows it cites hold a pronoun of that
 * gender. A book-wide pronoun count never overrules it (design D6). Otherwise the gender is the model's, as a
 * suggestion. The windows are written as a string, one letter each: F a window whose pronoun the code gave the name as
 * feminine, M masculine, - none.
 */
class TermReviewRepliesGenderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PROJECT = "p1";
    private static final String TERM = "Corin";

    // Most cited windows, not any one: "most" is strictly more than half of the distinct windows the verdict cites that
    // exist, and at least two of them (or the one window a term with a single window has) hold the gender's pronoun.
    // IF one matching window among many verified a gender, THEN a name followed by another person's "she" would end
    // with a woman's gender nothing marks as a guess (the owner's run).
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                // shown windows | cited | expected verified
                "FFFF|[1,2,3,4]|true",
                "FFMF|[1,2,3]|true",
                "-FF-|[1,2,3]|true",
                "FMFF|[1,2]|false",
                "FFMM|[1,2,3,4]|false",
                "FMMM|[1,2,3,4]|false",
                "FFFF|[1]|false",
                "FFFF|[1,1,1]|false",
                "FFFF|[1,2,9]|true",
                "FFFF|[0,5]|false",
                "FFFF|[]|false",
                "MMMM|[1,2,3,4]|false",
                "F|[1]|true",
                "FF|[1,2]|true",
                "FM|[1]|false",
                "FM|[1,2]|false"
            })
    void read_citedWindows_verifyOnlyWhenMostOfThemShowTheGender(
            final String shown, final String cited, final boolean expectedVerified) {
        final Verdict verdict = read("female", cited, windows(shown), NO_TALLY);

        assertThat(verdict.genderVerified()).isEqualTo(expectedVerified);
        assertThat(verdict.gender()).isEqualTo(Gender.FEMALE);
    }

    // A cited window that shows too little is a suggestion that keeps the model's gender.
    @Test
    void read_oneCitedWindowOfFour_isASuggestionOfTheModelsGender() {
        final Verdict verdict = read("female", "[1]", windows("FFFF"), NO_TALLY);

        assertThat(verdict).extracting(Verdict::gender, Verdict::genderVerified).containsExactly(Gender.FEMALE, false);
    }

    // IF "unknown" were swapped for the windows' gender, THEN the code would invent a verdict the model never gave.
    @Test
    void read_unknownGender_staysUnknownAndUnverified() {
        final Verdict verdict = read("unknown", "[1,2]", windows("MM"), NO_TALLY);

        assertThat(verdict.gender()).isEqualTo(Gender.UNKNOWN);
        assertThat(verdict.genderVerified()).isFalse();
    }

    // Two of three cited windows are a verified gender on an entry with no gender yet.
    @Test
    void guessed_twoOfThreeCitedWindows_writesFemaleVerified() {
        final Verdict verdict = read("female", "[1,2,3]", windows("FFM-"), NO_TALLY);

        final GlossaryEntry after = ReviewCommit.guessed(entry(), verdict);

        assertThat(after)
                .extracting(GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactly(Gender.FEMALE, Origin.BOOK);
    }

    // A person's male gender also survives a verified female verdict.
    @Test
    void guessed_verifiedFemaleVerdictOnAPersonsMaleGender_leavesThePersonsGender() {
        final GlossaryEntry persons = entry().withGender(Gender.MALE);
        final Verdict verdict = read("female", "[1,2]", windows("FF"), NO_TALLY);

        assertThat(verdict.genderVerified()).isTrue();
        assertThat(ReviewCommit.guessed(persons, verdict))
                .extracting(GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactly(Gender.MALE, Origin.USER);
    }

    // Every verdict of a batch is judged on its own term's windows.
    @Test
    void read_twoTermsInOneBatch_eachIsJudgedOnItsOwnWindows() {
        final GlossaryEntry corin = entry();
        final GlossaryEntry mara =
                GlossaryEntry.of("e2", PROJECT, "Mara", null, TermType.CHARACTER, Gender.UNKNOWN, false);
        final String reply = "{\"verdicts\":["
                + "{\"term\":\"Corin\",\"verdict\":\"name\",\"type\":\"person\",\"gender\":\"female\",\"windows\":[1,2]},"
                + "{\"term\":\"Mara\",\"verdict\":\"name\",\"type\":\"person\",\"gender\":\"female\",\"windows\":[1,2]}"
                + "]}";

        final List<Verdict> verdicts = TermReviewReplies.read(
                MAPPER,
                reply,
                Map.of("corin", corin, "mara", mara),
                Map.of(
                        "Corin", new Evidence(9, windows("MM"), NO_TALLY),
                        "Mara", new Evidence(9, windows("FF"), NO_TALLY)));

        assertThat(verdicts)
                .extracting(verdict -> verdict.entry().term(), Verdict::gender, Verdict::genderVerified)
                .containsExactly(tuple("Corin", Gender.FEMALE, false), tuple("Mara", Gender.FEMALE, true));
    }

    // The windows the model cites show its claim; a whole-book count the other way no longer overrules it (design D6).
    @Test
    void genderCall_citedWindowsShowClaim_tallyOpposes_staysVerified() {
        final Verdict verdict = read("male", "[1,2]", windows("MM"), tally(3, 0));

        assertThat(verdict).extracting(Verdict::gender, Verdict::genderVerified).containsExactly(Gender.MALE, true);
    }

    private static GlossaryEntry entry() {
        return GlossaryEntry.of("e1", PROJECT, TERM, null, TermType.CHARACTER, Gender.UNKNOWN, false);
    }

    private static Verdict read(
            final String gender, final String cited, final List<Window> shown, final PronounGender.Evidence tally) {
        final String reply = "{\"verdicts\":[{\"term\":\"" + TERM + "\",\"verdict\":\"name\",\"type\":\"person\","
                + "\"gender\":\"" + gender + "\",\"windows\":" + cited + "}]}";
        final List<Verdict> verdicts = TermReviewReplies.read(
                MAPPER, reply, Map.of("corin", entry()), Map.of(TERM, new Evidence(shown.size() + 5, shown, tally)));
        assertThat(verdicts).hasSize(1);
        return verdicts.getFirst();
    }

    private static List<Window> windows(final String pronouns) {
        return pronouns.chars()
                .mapToObj(letter -> new Window("A sentence about " + TERM + ".", pronounOf((char) letter)))
                .toList();
    }

    private static @Nullable Gender pronounOf(final char letter) {
        return switch (letter) {
            case 'F' -> Gender.FEMALE;
            case 'M' -> Gender.MALE;
            default -> null;
        };
    }
}
