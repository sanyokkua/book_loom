package ua.bookloom.pipeline.lexicon;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.pipeline.glossary.IdentityRule;
import ua.bookloom.pipeline.glossary.IdentityRule.Kept;

/**
 * Learns which target word keeps company with a key term, from decided segment pairs and with no model call. A word's
 * stem is its first {@value TargetWords#STEM_LENGTH} letters, which merges its inflections without any language rule.
 * For a term the association of a stem {@code w} is the Dice coefficient {@code 2·c(term,w) / (n(term) + c(w))}: the
 * segments naming the term that carry the stem, over the segments naming the term plus the segments carrying the
 * stem. A word that is everywhere ({@code і}, {@code він}) scores low because {@code c(w)} is large; pointwise mutual
 * information and log-likelihood were measured on a real book and were no better.
 *
 * <p>A rendering is only established when the evidence is plain: enough segments, a high score and a score at least
 * twice that of any rival stem. A title that is followed by changing surnames, a word with two meanings and a term the
 * book renders several ways therefore stay unestablished — saying nothing is the safe answer, because an established
 * rendering is shown to the model on every later call.
 *
 * <p>A rendering that was established stays while its score is at least {@value #KEEP_DICE} and no unrelated word
 * has clearly overtaken it ({@link #retained}): a term the model renders two ways would otherwise lose its rendering
 * the moment the second way is used three times, and the book would be left with a hint that came and went. A glossary
 * name whose target is empty is tracked with {@link #trackName}; its candidates are the capitalised target words, and
 * the spellings that share a stem ({@code Зерубін}, {@code Зерубин}) count as one.
 *
 * <p>Only vocabulary counts are kept, so memory grows with the book's vocabulary, never with its length. Not
 * thread-safe: used from the job thread only, and deterministic for a given sequence of calls.
 */
@Slf4j
public final class CooccurrenceLearner {

    private static final int MIN_SUPPORT = 3;
    private static final double MIN_DICE = 0.6;

    /** An established rendering is kept while its association with the term stays at least this high... */
    static final double KEEP_DICE = 0.4;

    /** ...and at least this share of the best unrelated rival's, so a word that overtook it replaces it. */
    private static final double KEEP_SHARE = 0.75;

    private static final double RIVAL_MARGIN = 2.0;

    /**
     * A rendering the evidence supports.
     *
     * @param rendering the base form of the winning stem: the form the others extend, else the shortest common one
     * @param support how many decided segments naming the term carry the stem
     * @param occurrences how many decided segments name the term
     * @param dice the association score of the stem with the term
     */
    public record Learned(String rendering, int support, int occurrences, double dice) {}

    private final Vocabulary words = new Vocabulary();
    private final Vocabulary names = new Vocabulary();
    private final Map<String, TrackedTerm> tracked = new LinkedHashMap<>();
    private final @Nullable String sourceTag;
    private final @Nullable String targetTag;
    private final LearnedCandidates ranking;

    /**
     * A learner that prefers, among the forms of a stem, one that does not end like an oblique case form, and refuses
     * the term's own spelling across scripts as its rendering (15i.N6's identity rule).
     *
     * @param obliqueEndings the non-null endings of the target language's oblique forms; empty for no preference
     * @param sourceTag the source language tag; {@code null} when not known, which allows the copy
     * @param targetTag the target language tag; {@code null} when not known, which allows the copy
     */
    public CooccurrenceLearner(
            final List<String> obliqueEndings, @Nullable final String sourceTag, @Nullable final String targetTag) {
        this.ranking = new LearnedCandidates(
                words, names, List.copyOf(Objects.requireNonNull(obliqueEndings, "obliqueEndings")));
        this.sourceTag = sourceTag;
        this.targetTag = targetTag;
    }

    /**
     * The key a rendering is claimed under: the stem of its first word.
     *
     * @param rendering the non-null rendering
     * @return its lower-cased stem; empty when it holds no word
     */
    public static String stemOf(final String rendering) {
        return TargetWords.wordsOf(Objects.requireNonNull(rendering, "rendering")).stream()
                .findFirst()
                .map(TargetWords.Word::stem)
                .orElse("");
    }

    /**
     * Starts counting a title ({@code Mr}, {@code Ms}), whose rendering a model writes with a capital in mid-sentence
     * ({@code Міс}) as often as without, so the capitalised words are candidates for it as they are for a name.
     *
     * @param title the non-blank source title
     */
    public void trackTitle(final String title) {
        Objects.requireNonNull(title, "title");
        trackAs(title, new TrackedTerm(title, false));
    }

    /**
     * Starts counting a glossary name whose target is empty: the rendering it learns is the capitalised target word
     * that keeps company with it.
     *
     * @param name the non-blank source name
     */
    public void trackName(final String name) {
        Objects.requireNonNull(name, "name");
        trackAs(name, new TrackedTerm(name, true));
    }

    private void trackAs(final String term, final TrackedTerm counts) {
        if (tracked.putIfAbsent(TermMatch.keyOf(term), counts) == null) {
            log.debug("Learner tracks a term; {} terms tracked", tracked.size());
            log.trace("Learner tracks term {}", term);
        }
    }

    /**
     * Counts one decided pair: the stems of the target words, and for each tracked term the source names, the same
     * stems under that term.
     *
     * @param source the non-null source text, placeholder tokens removed
     * @param target the non-null target text, placeholder tokens removed
     */
    public void observe(final String source, final String target) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        final Set<String> stems = words.count(TargetWords.wordsOf(target));
        names.count(TargetWords.namesAwayFromSentenceStart(target));
        final Set<String> nameStems = TargetWords.stemsOf(TargetWords.namesOf(target));
        tracked.values().forEach(counts -> {
            if (namesTerm(counts, source)) {
                counts.occurrences++;
                candidates(counts, stems, nameStems).forEach(stem -> counts.withStem.merge(stem, 1, Integer::sum));
            }
        });
        log.trace("Learner observed {} stems, {} terms tracked", stems.size() + nameStems.size(), tracked.size());
    }

    private static Set<String> candidates(
            final TrackedTerm counts, final Set<String> stems, final Set<String> nameStems) {
        if (counts.name) {
            return nameStems;
        }
        final Set<String> both = new LinkedHashSet<>(stems);
        both.addAll(nameStems);
        return both;
    }

    // A segment counts when it names any form of the term. Mr matches Mrs through the plural ending, but a match
    // another tracked term owns (Mrs) is that term's, so the
    // two titles never count the same segment.
    private boolean namesTerm(final TrackedTerm counts, final String source) {
        final Set<String> own = counts.forms.stream().map(TermMatch::keyOf).collect(Collectors.toSet());
        return TermMatch.matches(counts.forms, source).stream()
                .map(TermMatch::keyOf)
                .anyMatch(match -> own.contains(match) || !tracked.containsKey(match));
    }

    /**
     * The rendering the decided pairs establish for a term, or nothing when they do not.
     *
     * @param term the source term; need not be tracked
     * @param excludedWords words that cannot be a rendering, such as the glossary's names; compared by stem
     * @return the learned rendering, or empty when the term is not tracked or the gate is not passed
     */
    public Optional<Learned> established(final String term, final Collection<String> excludedWords) {
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(excludedWords, "excludedWords");
        final TrackedTerm counts = tracked.get(TermMatch.keyOf(term));
        if (counts == null || counts.occurrences < MIN_SUPPORT) {
            return Optional.empty();
        }
        final List<LearnedCandidates.Scored> ranked = ranking.rank(counts, excludedStems(excludedWords), MIN_SUPPORT);
        final Optional<Learned> found = gate(counts, ranked).filter(learned -> isNoCopy(term, learned));
        log.debug(
                "Learner term check: occurrences={} candidates={} established={}",
                counts.occurrences,
                ranked.size(),
                found.isPresent());
        return found;
    }

    /**
     * Every rendering the decided pairs propose for a term, with its support, best association first; the consistency
     * pass counts their paragraphs, and {@link #established} gates the first of them.
     *
     * @param term the source term; need not be tracked
     * @return never null; empty when the term is not tracked
     */
    public List<Learned> candidates(final String term) {
        Objects.requireNonNull(term, "term");
        final TrackedTerm counts = tracked.get(TermMatch.keyOf(term));
        final List<Learned> all = counts == null ? List.of() : ranking.all(counts);
        log.debug("Learner candidates tracked={} count={}", counts != null, all.size());
        return all;
    }

    /**
     * Keeps an established rendering while the decided pairs still support it, so a term the model renders two ways
     * keeps the rendering it was shown first.
     *
     * @param term the source term; need not be tracked
     * @param rendering the rendering established earlier
     * @param excludedWords words that cannot be a rendering, compared by stem
     * @return the rendering with its present support, or empty when the term is not tracked or the evidence fell
     */
    public Optional<Learned> retained(
            final String term, final String rendering, final Collection<String> excludedWords) {
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(rendering, "rendering");
        Objects.requireNonNull(excludedWords, "excludedWords");
        final TrackedTerm counts = tracked.get(TermMatch.keyOf(term));
        final String stem = stemOf(rendering);
        if (counts == null || excludedStems(excludedWords).contains(stem)) {
            return Optional.empty();
        }
        final int support = counts.withStem.getOrDefault(stem, 0);
        final double dice = ranking.dice(counts, stem, support);
        final double rival = ranking.rank(counts, excludedStems(excludedWords), MIN_SUPPORT).stream()
                .filter(other -> !related(stem, other.stem()))
                .mapToDouble(LearnedCandidates.Scored::dice)
                .max()
                .orElse(0);
        final boolean kept = support >= MIN_SUPPORT && dice >= KEEP_DICE && dice >= KEEP_SHARE * rival;
        log.debug("Learner retention check: support={} dice={} bestRival={} kept={}", support, dice, rival, kept);
        return kept
                ? ranking.baseForm(counts, stem).map(base -> new Learned(base, support, counts.occurrences, dice))
                : Optional.empty();
    }

    private boolean isNoCopy(final String term, final Learned learned) {
        return !IdentityRule.refuses(term, learned.rendering(), sourceTag, targetTag, Kept.NOT_KEPT);
    }

    private Set<String> excludedStems(final Collection<String> excludedWords) {
        final Set<String> excluded = new HashSet<>();
        excludedWords.forEach(word -> {
            TargetWords.wordsOf(word).forEach(found -> excluded.add(found.stem()));
            TargetWords.namesOf(word).forEach(found -> excluded.add(found.stem()));
        });
        return excluded;
    }

    // The rivals are the other stems that are not the winner's own inflection (one a prefix of the other).
    private Optional<Learned> gate(final TrackedTerm counts, final List<LearnedCandidates.Scored> ranked) {
        if (ranked.isEmpty()) {
            return Optional.empty();
        }
        final LearnedCandidates.Scored winner = ranked.getFirst();
        final double rival = ranked.stream()
                .skip(1)
                .filter(other -> !related(winner.stem(), other.stem()))
                .mapToDouble(LearnedCandidates.Scored::dice)
                .max()
                .orElse(0);
        if (winner.dice() < MIN_DICE || winner.dice() < RIVAL_MARGIN * rival) {
            log.debug("Learner gate not passed: dice={} bestRival={}", winner.dice(), rival);
            return Optional.empty();
        }
        return ranking.baseForm(counts, winner.stem())
                .map(base -> new Learned(base, winner.support(), counts.occurrences, winner.dice()));
    }

    private static boolean related(final String one, final String other) {
        return one.startsWith(other) || other.startsWith(one);
    }
}
