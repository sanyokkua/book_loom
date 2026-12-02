package ua.bookloom.pipeline.glossary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToIntFunction;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.index.Case;
import ua.bookloom.pipeline.index.Mention;
import ua.bookloom.pipeline.index.Window;
import ua.bookloom.pipeline.index.WindowPlan;

/**
 * Which glossary terms the model reads and how (15i.N4): per quality dial the terms read, the windows each gets and how
 * many windows go into one call, so the names step stays inside its time budget (Fast 5–10, Balanced 15–25, Max 30–60
 * minutes). The budget is held by the dial's thresholds and by reading terms, the most mentioned first, until the
 * dial's {@link #readCallCap(QualityDial)} is reached.
 *
 * @param dial the quality dial the plan is for
 * @param read the candidates read, most mentions first, within the dial's {@link #readCallCap(QualityDial)}
 * @param windows how many windows a term gets, how many neighbouring segments each reads and its token budget
 * @param windowsPerCall the most windows one call shows; positive
 */
@Slf4j
public record NamesPlan(QualityDial dial, List<Candidate> read, WindowPlan windows, int windowsPerCall) {

    /**
     * Fast reads only a likely character the story names this often: a character, an entry with a gender, or a name
     * gendered pronouns follow.
     */
    static final int FAST_MIN_MENTIONS = 5;

    /** Balanced and Max read any candidate the story names this often. */
    static final int MIN_MENTIONS = 3;

    private static final WindowPlan FAST_WINDOWS = new WindowPlan(4, 1, 350);
    private static final WindowPlan BALANCED_WINDOWS = new WindowPlan(6, 2, 450);
    private static final WindowPlan MAX_WINDOWS = new WindowPlan(12, 2, 450);
    private static final int FAST_PER_CALL = 4;
    private static final int PER_CALL = 6;
    private static final double MILLIS_PER_MINUTE = 60_000.0;

    // 15i.M1: the names suite on gemma4:e4b-mlx, 2026-10-15 (docs/evaluation/results-prompt-rounds.md#15i-m1), whole
    // passes of 111 to 392
    // calls took 3.7 to 7.8 seconds a call, 4.6 on the owner novel and on Tom Sawyer at Fast and Balanced. A call's
    // seconds are set so that the dial's call budget takes the dial's minutes: 120 calls 6 to 10 at Fast, 260 calls 16
    // to 25 at Balanced, 520 calls 31 to 60 at Max.
    private static final long FAST_LOW_MILLIS = 3_000L;
    private static final long FAST_HIGH_MILLIS = 4_900L;
    private static final long BALANCED_LOW_MILLIS = 3_500L;
    private static final long BALANCED_HIGH_MILLIS = 5_700L;
    private static final long MAX_LOW_MILLIS = 3_500L;
    private static final long MAX_HIGH_MILLIS = 6_900L;

    /**
     * The model calls a whole names pass may make at Fast, from the M1 measurements: 111 to 202 calls took 6.9 to 26.2
     * minutes against the 5 to 10 asked; about 4.6 seconds a call lands it at 9 minutes.
     */
    private static final int FAST_PASS_CALLS = 120;

    /** The calls of a whole pass at Balanced: 250 to 392 calls took 19.3 to 40.5 minutes against 15 to 25. */
    private static final int BALANCED_PASS_CALLS = 260;

    /** The calls of a whole pass at Max: the owner novel's pass took about 54 of the 30 to 60 minutes. */
    private static final int MAX_PASS_CALLS = 520;

    /**
     * The share of a pass's calls the names reading may take, in percent; the rest is left to the batched review of the
     * names not read, the recurring terms and the renderings, which the plan cannot count.
     */
    private static final int READING_SHARE_PERCENT = 60;

    private static final int PERCENT = 100;

    /** Copies the list and rejects a call that could show no window. */
    public NamesPlan {
        Objects.requireNonNull(dial, "dial");
        Objects.requireNonNull(windows, "windows");
        if (windowsPerCall < 1) {
            throw new IllegalArgumentException("windowsPerCall must be positive: " + windowsPerCall);
        }
        read = List.copyOf(read);
    }

    /**
     * A glossary entry and how often the story writes it.
     *
     * @param entry the entry
     * @param mentions its case-sensitive mentions in the story
     * @param pronouns the gendered pronouns and past-tense verbs counted after it, pooled over one person's spellings
     *     ({@link PronounGender.Evidence#total()}); zero where they were not counted: at Balanced and Max, for a
     *     character or an entry with a gender, or under {@link NamesPlan#FAST_MIN_MENTIONS} mentions
     */
    public record Candidate(GlossaryEntry entry, int mentions, int pronouns) {}

    /**
     * The plan of a dial over some candidates.
     *
     * @param dial the quality dial; never null
     * @param candidates the candidates, in glossary order; never null
     * @return the plan; never null
     */
    public static NamesPlan of(final QualityDial dial, final List<Candidate> candidates) {
        Objects.requireNonNull(dial, "dial");
        Objects.requireNonNull(candidates, "candidates");
        final int minimum = dial == QualityDial.FAST ? FAST_MIN_MENTIONS : MIN_MENTIONS;
        final List<Candidate> eligible = candidates.stream()
                .filter(candidate -> candidate.mentions() >= minimum)
                .filter(candidate -> dial != QualityDial.FAST || isLikelyCharacter(candidate))
                .sorted(Comparator.comparingInt(Candidate::mentions).reversed())
                .toList();
        final List<Candidate> read = withinCap(dial, eligible);
        final NamesPlan plan = new NamesPlan(dial, read, windowsOf(dial), perCallOf(dial));
        log.debug(
                "Names plan {}: {} of {} candidates read ({} eligible, at least {} mentions), {} calls estimated, cap {}",
                dial,
                read.size(),
                candidates.size(),
                eligible.size(),
                minimum,
                plan.estimatedCalls(),
                readCallCap(dial));
        return plan;
    }

    /**
     * The most reading calls a plan makes at a dial: the share of the dial's whole-pass budget that goes to reading
     * terms in context, so a book with many candidates is read for the most mentioned and the pass still fits its
     * minutes.
     *
     * @param dial the quality dial; never null
     * @return the calls; positive
     */
    public static int readCallCap(final QualityDial dial) {
        return passCallBudget(Objects.requireNonNull(dial, "dial")) * READING_SHARE_PERCENT / PERCENT;
    }

    /**
     * The model calls a whole names pass should stay within at a dial, which {@link #minutesFor} times at the dial's
     * minutes (Fast 5–10, Balanced 15–25, Max 30–60).
     *
     * @param dial the quality dial; never null
     * @return the calls; positive
     */
    public static int passCallBudget(final QualityDial dial) {
        return switch (Objects.requireNonNull(dial, "dial")) {
            case FAST -> FAST_PASS_CALLS;
            case BALANCED -> BALANCED_PASS_CALLS;
            case MAX -> MAX_PASS_CALLS;
        };
    }

    // The most mentioned first, stopping at the first term whose calls would pass the cap, so priority is never
    // skipped.
    private static List<Candidate> withinCap(final QualityDial dial, final List<Candidate> eligible) {
        final NamesPlan shape = new NamesPlan(dial, List.of(), windowsOf(dial), perCallOf(dial));
        final int cap = readCallCap(dial);
        final List<Candidate> read = new ArrayList<>();
        int calls = 0;
        for (final Candidate candidate : eligible) {
            calls += shape.callsOf(candidate);
            if (calls > cap) {
                log.debug("Names plan {}: cap of {} calls reached after {} terms", dial, cap, read.size());
                break;
            }
            read.add(candidate);
        }
        return read;
    }

    private static WindowPlan windowsOf(final QualityDial dial) {
        return switch (dial) {
            case FAST -> FAST_WINDOWS;
            case BALANCED -> BALANCED_WINDOWS;
            case MAX -> MAX_WINDOWS;
        };
    }

    private static int perCallOf(final QualityDial dial) {
        return dial == QualityDial.FAST ? FAST_PER_CALL : PER_CALL;
    }

    private int callsOf(final Candidate candidate) {
        return Math.ceilDiv(Math.min(windows.count(), candidate.mentions()), windowsPerCall);
    }

    // A character, an entry with a gender, or a name gendered pronouns follow (owner decision of task 3.3): the
    // pronouns choose what Fast reads and set no gender — the reading decides that (design D6).
    private static boolean isLikelyCharacter(final Candidate candidate) {
        return isPerson(candidate.entry()) || candidate.pronouns() >= CharacterGuard.MIN_PRONOUNS;
    }

    private static boolean isPerson(final GlossaryEntry entry) {
        return entry.type() == TermType.CHARACTER || entry.gender() != Gender.UNKNOWN;
    }

    /**
     * Counts each entry's case-sensitive mentions in a slice of the book, by the book index's one matching rule, and at
     * Fast the pronouns after an entry Fast may read only for them.
     *
     * @param dial the quality dial the plan is for; only Fast reads the pronouns; never null
     * @param entries the entries; never null
     * @param story the slice whose segments count; never null
     * @param pronouns the gendered pronouns and verbs after an entry, pooled over the spellings of one person as the
     *     review pools them ({@link #pooledPronouns}); asked only at Fast, for an entry that is not yet a person and is
     *     written {@link #FAST_MIN_MENTIONS} times or more; never null
     * @return one candidate per entry, in the order given; never null
     */
    public static List<Candidate> candidates(
            final QualityDial dial,
            final List<GlossaryEntry> entries,
            final BookSlice story,
            final ToIntFunction<GlossaryEntry> pronouns) {
        Objects.requireNonNull(dial, "dial");
        Objects.requireNonNull(entries, "entries");
        Objects.requireNonNull(story, "story");
        Objects.requireNonNull(pronouns, "pronouns");
        final Set<Integer> slice = new HashSet<>(story.ordinals());
        final List<Candidate> found = entries.stream()
                .map(entry ->
                        candidate(dial, entry, mentionsOf(entry, story, slice).size(), pronouns))
                .toList();
        log.debug(
                "Names plan candidates at {}: {} entries counted over {} segments", dial, entries.size(), slice.size());
        return found;
    }

    /**
     * The pronouns after each entry, pooled over the spellings of one person ({@link NameClusters}), for a caller that
     * holds no pooled evidence of its own.
     *
     * @param dial the quality dial; only Fast reads by pronouns, so no other dial builds the clusters
     * @param glossary the entries whose clusters pool the pronouns; never null
     * @param story the slice whose text is read; never null
     * @param languageTag the language the book is read in, or null under Auto (no pronoun table, no pronouns)
     * @return the count of an entry, 0 for every entry below Fast; never null
     */
    public static ToIntFunction<GlossaryEntry> pooledPronouns(
            final QualityDial dial,
            final List<GlossaryEntry> glossary,
            final BookSlice story,
            @Nullable final String languageTag) {
        Objects.requireNonNull(dial, "dial");
        Objects.requireNonNull(story, "story");
        if (dial != QualityDial.FAST) {
            log.debug("Names plan pronouns: not counted at {}", dial);
            return entry -> 0;
        }
        final NameClusters clusters = NameClusters.of(glossary, story.index(), languageTag);
        return entry -> clusters.pronounsOf(entry, story.ordinals()).total();
    }

    // Only Fast reads by pronouns, and only an entry that is not already a person and is written often enough, so the
    // pronouns are counted for no other entry or dial.
    private static Candidate candidate(
            final QualityDial dial,
            final GlossaryEntry entry,
            final int mentions,
            final ToIntFunction<GlossaryEntry> pronouns) {
        final boolean counts = dial == QualityDial.FAST && mentions >= FAST_MIN_MENTIONS && !isPerson(entry);
        final int counted = counts ? pronouns.applyAsInt(entry) : 0;
        log.debug(
                "Names plan candidate {}: {} mentions, pronouns counted {}: {}", entry.id(), mentions, counts, counted);
        return new Candidate(entry, mentions, counted);
    }

    /**
     * Cuts the windows of one entry the plan reads: its case-sensitive mentions in the slice, narration preferred.
     *
     * @param entry the entry; never null
     * @param story the slice whose segments count; never null
     * @return the windows in reading order, at most {@code windows().count()}; never null, empty when the story never
     *     writes the entry
     */
    public List<Window> windowsOf(final GlossaryEntry entry, final BookSlice story) {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(story, "story");
        final List<Mention> mentions = mentionsOf(entry, story, new HashSet<>(story.ordinals()));
        log.debug("Names plan windows of entry {}: {} mentions, plan {}", entry.id(), mentions.size(), windows);
        log.trace("Names plan windows of {}", entry.term());
        return story.index().windows(mentions, windows);
    }

    private static List<Mention> mentionsOf(
            final GlossaryEntry entry, final BookSlice story, final Set<Integer> slice) {
        return story.index().mentions(entry.names(), Case.SENSITIVE).stream()
                .filter(mention -> slice.contains(mention.ordinal()))
                .toList();
    }

    /**
     * Estimates the calls the plan makes before the first one.
     *
     * @return the calls, one per group of at most {@link #windowsPerCall()} windows of each term read; a term gets at
     *     most as many windows as it has mentions
     */
    public int estimatedCalls() {
        return read.stream().mapToInt(this::callsOf).sum();
    }

    /**
     * How long the plan's calls take, as a range in whole minutes.
     *
     * @param low the fewest minutes, rounded up
     * @param high the most minutes, rounded up; at least {@code low}
     */
    public record Minutes(int low, int high) {}

    /**
     * Estimates how long the plan's calls take. The dial's time budget (Fast 5–10, Balanced 15–25, Max 30–60 minutes)
     * is what the plan with the most calls it can make takes, spread over those calls, so a smaller book is told a
     * shorter time instead of the whole budget.
     *
     * @return the fewest and the most whole minutes, each rounded up; zero for a plan that reads nothing
     */
    public Minutes estimatedMinutes() {
        return minutesFor(dial, estimatedCalls());
    }

    /**
     * How long a number of calls takes at a dial, at the per-call time of its names reading.
     *
     * @param dial the quality dial; never null
     * @param calls the calls; not negative
     * @return the fewest and the most whole minutes, each rounded up; zero for no call
     */
    public static Minutes minutesFor(final QualityDial dial, final int calls) {
        return minutesFor(dial, calls, 1.0);
    }

    /**
     * How long a number of calls takes at a dial on a model slower or faster than the one the per-call times were
     * measured on.
     *
     * @param dial the quality dial; never null
     * @param calls the calls; not negative
     * @param scale the model's measured seconds per segment over the reference model's; positive, 1 for none
     * @return the fewest and the most whole minutes, each rounded up; zero for no call
     */
    public static Minutes minutesFor(final QualityDial dial, final int calls, final double scale) {
        Objects.requireNonNull(dial, "dial");
        final Minutes minutes =
                new Minutes((int) Math.ceil(calls * lowMillisPerCall(dial) * scale / MILLIS_PER_MINUTE), (int)
                        Math.ceil(calls * highMillisPerCall(dial) * scale / MILLIS_PER_MINUTE));
        log.debug("Names plan {}: {} calls at scale {} take {}", dial, calls, scale, minutes);
        return minutes;
    }

    private static long lowMillisPerCall(final QualityDial dial) {
        return switch (dial) {
            case FAST -> FAST_LOW_MILLIS;
            case BALANCED -> BALANCED_LOW_MILLIS;
            case MAX -> MAX_LOW_MILLIS;
        };
    }

    private static long highMillisPerCall(final QualityDial dial) {
        return switch (dial) {
            case FAST -> FAST_HIGH_MILLIS;
            case BALANCED -> BALANCED_HIGH_MILLIS;
            case MAX -> MAX_HIGH_MILLIS;
        };
    }

    /**
     * Cuts one term's windows into the groups its calls show, as even as they can be, so a seventh window is not read
     * alone.
     *
     * @param termWindows the term's windows in reading order; never null
     * @return the groups in reading order; never null, empty when there are no windows
     */
    public List<List<Window>> calls(final List<Window> termWindows) {
        Objects.requireNonNull(termWindows, "termWindows");
        final int total = termWindows.size();
        final int groups = Math.ceilDiv(total, windowsPerCall);
        final List<List<Window>> calls = new ArrayList<>();
        int from = 0;
        for (int group = 0; group < groups; group++) {
            final int size = total / groups + (group < total % groups ? 1 : 0);
            calls.add(List.copyOf(termWindows.subList(from, from + size)));
            from += size;
        }
        log.debug("Names plan calls: {} windows in {} calls of at most {}", total, groups, windowsPerCall);
        return List.copyOf(calls);
    }
}
