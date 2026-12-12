package ua.bookloom.pipeline.glossary;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/**
 * The targets the request's own examples give (the reply example's {@code "term"}/{@code "target"} pairs and the
 * {@code a → b} pairs of a convention text), read from the prompt text itself so no second list is kept. A small model
 * copies an example whole or cut short for a name that sounds nothing like it; such a rendering is refused for any term
 * but the example's own.
 */
@Slf4j
final class ExampleTargets {

    static final String REASON = "it copies an example from the instructions";

    /** The shortest cut-short of an example target that still counts as a copy. */
    private static final int MIN_PREFIX_LETTERS = 4;

    private static final Pattern REPLY_PAIR =
            Pattern.compile("\"term\"\\s*:\\s*\"([^\"]*)\"\\s*,\\s*\"target\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern ARROW_PAIR = Pattern.compile("([\\p{L}\\p{M}'’\\-]+)\\s*→\\s*([\\p{L}\\p{M}'’\\-]+)");

    private record Pair(String term, String target) {}

    private final List<Pair> pairs;

    private ExampleTargets(final List<Pair> pairs) {
        this.pairs = pairs;
    }

    static ExampleTargets of(final String instructions) {
        Objects.requireNonNull(instructions, "instructions");
        final List<Pair> pairs = new ArrayList<>();
        collect(REPLY_PAIR, instructions, pairs);
        collect(ARROW_PAIR, instructions, pairs);
        log.debug("Example targets read: {} pairs", pairs.size());
        return new ExampleTargets(List.copyOf(pairs));
    }

    private static void collect(final Pattern pattern, final String text, final List<Pair> pairs) {
        final Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            final String term = lower(matcher.group(1));
            final String target = lower(matcher.group(2));
            if (!target.isEmpty() && !target.equals(term)) {
                pairs.add(new Pair(term, target));
            }
        }
    }

    /**
     * Whether a rendering repeats an example's target for a term other than the example's own. A cut-short counts
     * only for a one-word target: the first word of a multi-word example is a different, legitimate rendering of a
     * shorter term.
     */
    boolean copies(final String term, final String rendering) {
        final String name = lower(term);
        final String cut = lower(rendering);
        final boolean isCopy = pairs.stream()
                .filter(pair -> !pair.term().equals(name))
                .anyMatch(pair -> pair.target().equals(cut) || isCutShort(cut, pair.target()));
        log.debug("Rendering copies an example target: {}", isCopy);
        return isCopy;
    }

    private static boolean isCutShort(final String cut, final String target) {
        return target.indexOf(' ') < 0
                && target.startsWith(cut)
                && cut.codePoints().filter(Character::isLetter).count() >= MIN_PREFIX_LETTERS;
    }

    private static String lower(final String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
