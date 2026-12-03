package ua.bookloom.pipeline.lexicon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.pipeline.lexicon.CooccurrenceLearner.Learned;

/**
 * The ranking {@link CooccurrenceLearner#established} gates and {@link CooccurrenceLearner#candidates} lists whole, so
 * the leader the gate judges is always the first of the list the consistency pass counts.
 */
@Slf4j
@RequiredArgsConstructor
final class LearnedCandidates {

    /**
     * A name's spelling must be written mostly where the name is: a title that goes before many surnames ({@code Міс})
     * keeps company with each of them but is written in segments of their own too.
     */
    private static final double MIN_NAME_PRECISION = 0.75;

    /** A stem's support under a term and its score. */
    record Scored(String stem, int support, double dice) {}

    private final Vocabulary words;
    private final Vocabulary names;
    private final List<String> obliqueEndings;

    /**
     * Every candidate of a term with at least one supporting segment, best first.
     *
     * @param counts the term's counts
     * @return the candidates with their base forms; never null, empty when none has a base form
     */
    List<Learned> all(final TrackedTerm counts) {
        final List<Learned> all = new ArrayList<>();
        rank(counts, Set.of(), 1)
                .forEach(scored -> baseForm(counts, scored.stem())
                        .ifPresent(base ->
                                all.add(new Learned(base, scored.support(), counts.occurrences, scored.dice()))));
        return List.copyOf(all);
    }

    /**
     * The stems of a term that pass the support floor and the name precision, best association first.
     *
     * @param counts the term's counts
     * @param excluded stems that cannot be a rendering
     * @param minSupport the fewest supporting segments a stem needs
     * @return never null
     */
    List<Scored> rank(final TrackedTerm counts, final Set<String> excluded, final int minSupport) {
        final List<Scored> ranked = new ArrayList<>();
        counts.withStem.forEach((stem, support) -> {
            if (support >= minSupport && !excluded.contains(stem) && isPrecise(counts, stem, support)) {
                ranked.add(new Scored(stem, support, dice(counts, stem, support)));
            }
        });
        ranked.sort(Comparator.comparingDouble(Scored::dice)
                .reversed()
                .thenComparing(Comparator.comparingInt(Scored::support).reversed())
                .thenComparing(Scored::stem));
        return ranked;
    }

    // A name's competitors are the segments that carry the stem in any case: a sentence-start word is counted with the
    // words, a name away from a sentence start with the names, so a common word at a sentence start (Він) stays common.
    double dice(final TrackedTerm counts, final String stem, final int support) {
        return 2.0 * support / (counts.occurrences + carrying(stem, counts.capitals, support));
    }

    // With language data, a form that ends like an oblique case form (землі) loses to one that does not (земля).
    // The base form is the surface form the other forms extend by one letter (господар for господаря,
    // господарю); a form only longer forms extend by two letters or more is the cut-off of a longer word
    // (облич of обличчя) and is no rendering. Among forms nothing extends, the shortest of the common
    // ones is the nearest to the dictionary form (консоль, not консолей), then the most used.
    Optional<String> baseForm(final TrackedTerm counts, final String stem) {
        final Map<String, Integer> forms = new HashMap<>(words.formsOf(stem));
        if (counts.capitals) {
            names.formsOf(stem).forEach((form, uses) -> forms.merge(form, uses, Integer::sum));
        }
        final Optional<String> base = BaseForms.of(forms, obliqueEndings);
        if (base.isEmpty()) {
            log.debug("Learner refuses a cut-off rendering among {} forms of one stem", forms.size());
        }
        return counts.name ? base.map(LearnedCandidates::capitalised) : base;
    }

    private boolean isPrecise(final TrackedTerm counts, final String stem, final int support) {
        return !counts.name || support >= MIN_NAME_PRECISION * carrying(stem, true, support);
    }

    private int carrying(final String stem, final boolean capitals, final int support) {
        final int found = words.segmentsWith(stem) + (capitals ? names.segmentsWith(stem) : 0);
        return Math.max(support, found);
    }

    private static String capitalised(final String word) {
        return word.isEmpty()
                ? word
                : word.substring(0, word.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT)
                        + word.substring(word.offsetByCodePoints(0, 1));
    }
}
