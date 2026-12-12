package ua.bookloom.pipeline.lexicon;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What {@link CooccurrenceLearner} counts for one tracked title or name: the form that names it, how many decided
 * segments named it, and the target stems met beside it. It is confined to the learner's thread, which is why its
 * counters are plain fields.
 */
final class TrackedTerm {

    final List<String> forms;
    final boolean name;
    final Map<String, Integer> withStem = new HashMap<>();
    int occurrences;

    TrackedTerm(final String term, final boolean name) {
        this.forms = List.of(term);
        this.name = name;
    }
}
