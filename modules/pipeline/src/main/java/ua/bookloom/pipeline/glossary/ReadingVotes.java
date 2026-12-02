package ua.bookloom.pipeline.glossary;

import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.Origin;
import ua.bookloom.pipeline.glossary.ReadingVerdict.Facts;
import ua.bookloom.pipeline.glossary.ReadingVerdict.ReadCall;

/**
 * How a person's gender follows from the readings' verified votes alone (design D6). No model's votes passed the
 * coreference probe (15i.N4: 26b 10 %, e4b 20 % wrong votes against 5 %), so the votes give a suggestion only, never a
 * verified gender. The code's pronoun tally takes no part: it reads the first pronoun after a name, which is often a
 * neighbour's, and marked a man female (review F5).
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ReadingVotes {

    /** A gender is verified from this many verified votes making {@link #VERIFIED_SHARE} of them. */
    static final int MIN_VERIFIED_VOTES = 2;

    static final double VERIFIED_SHARE = 0.75;

    /** Under Auto the code reads no pronoun of its own, so a verified gender needs more votes and a larger share. */
    static final int MIN_VERIFIED_VOTES_AUTO = 3;

    static final double VERIFIED_SHARE_AUTO = 0.8;

    /** Below the thresholds, this many verified votes, all one gender's, still suggest it. */
    static final int MIN_ONE_SIDED = 2;

    /**
     * A gender decision: the gender and where it came from.
     *
     * @param gender the gender; {@link Gender#UNKNOWN} when none
     * @param origin verified or suggested; null exactly when the gender is unknown
     * @param noEvidence whether the book gave this person no evidence at all: no verified vote and no gendered verb
     *     after the name (pronouns are not evidence); only for an unknown gender
     */
    record GenderCall(Gender gender, @Nullable Origin origin, boolean noEvidence) {

        static final GenderCall NONE = new GenderCall(Gender.UNKNOWN, null, false);

        static final GenderCall NO_EVIDENCE = new GenderCall(Gender.UNKNOWN, null, true);

        static GenderCall of(final Gender gender, final Origin origin) {
            return new GenderCall(gender, origin, false);
        }
    }

    /**
     * The gender of a person from its cluster's verified votes.
     *
     * @param facts the readings and what the code knows; the entry is a person whose gender the person did not set
     * @return the gender call; never null
     */
    static GenderCall genderOf(final Facts facts) {
        final List<ReadCall> cluster = facts.clusterCalls();
        final int male = ReadingCounts.votes(cluster, Gender.MALE);
        final int female = ReadingCounts.votes(cluster, Gender.FEMALE);
        final PronounGender.Evidence evidence = facts.evidence().pronouns();
        final int verbs = evidence.femaleVerbs().size() + evidence.maleVerbs().size();
        log.debug(
                "Reading votes for entry {}: male={} female={} verbs={}",
                facts.entry().id(),
                male,
                female,
                verbs);
        final Gender majority = male == female ? Gender.UNKNOWN : leader(male, female);
        final boolean enough = isEnough(Math.max(male, female), male + female, facts.analysisLanguage() == null);
        return byVotes(majority, enough, male, female, verbs);
    }

    private static boolean isEnough(final int count, final int votes, final boolean auto) {
        final boolean enough = votes > 0
                && count >= (auto ? MIN_VERIFIED_VOTES_AUTO : MIN_VERIFIED_VOTES)
                && (double) count / votes >= (auto ? VERIFIED_SHARE_AUTO : VERIFIED_SHARE);
        log.debug("Reading votes: {} of {} votes (auto {}) reach the thresholds: {}", count, votes, auto, enough);
        return enough;
    }

    private static GenderCall byVotes(
            final Gender majority, final boolean enough, final int male, final int female, final int verbs) {
        if (majority != Gender.UNKNOWN && enough) {
            log.debug("Reading votes: {} by the verified votes, suggested", majority);
            return GenderCall.of(majority, Origin.LIKELY);
        }
        final Gender oneSided = oneSided(male, female);
        log.debug("Reading votes: too few votes for a majority; the verified votes alone point to {}", oneSided);
        if (oneSided != Gender.UNKNOWN) {
            return GenderCall.of(oneSided, Origin.LIKELY);
        }
        final boolean nothing = male + female + verbs == 0;
        log.debug("Reading votes: no gender decided, the book gave no evidence at all: {}", nothing);
        return nothing ? GenderCall.NO_EVIDENCE : GenderCall.NONE;
    }

    // Two or more verified votes, all one gender's: a hint the person may confirm, never more.
    private static Gender oneSided(final int male, final int female) {
        if (male >= MIN_ONE_SIDED && female == 0) {
            return Gender.MALE;
        }
        return female >= MIN_ONE_SIDED && male == 0 ? Gender.FEMALE : Gender.UNKNOWN;
    }

    private static Gender leader(final int male, final int female) {
        return male > female ? Gender.MALE : Gender.FEMALE;
    }
}
