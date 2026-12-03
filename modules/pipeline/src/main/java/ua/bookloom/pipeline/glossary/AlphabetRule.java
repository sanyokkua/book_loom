package ua.bookloom.pipeline.glossary;

import java.lang.Character.UnicodeScript;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

/**
 * Judges a rendering against a target language's whole alphabet (design D47): code proves only what it can, so the
 * spelling itself stays the model's. Letters, accent marks and digits are judged; punctuation, quote marks, hyphens,
 * spaces, symbols and every apostrophe are not. What the term already holds is the author's choice and stays.
 */
@Slf4j
final class AlphabetRule {

    /** The modifier letter apostrophe: a letter by category, an apostrophe by use, so it is never judged. */
    private static final int MODIFIER_APOSTROPHE = 0x02BC;

    /** Combining grave and acute: the stress-mark rule judges them, not this one. */
    private static final int COMBINING_GRAVE = 0x0300;

    private static final int COMBINING_ACUTE = 0x0301;

    /** The most characters one refusal names. */
    private static final int MAX_NAMED = 8;

    private final String letters;
    private final UnicodeScript script;

    AlphabetRule(final String letters) {
        this.letters = letters;
        this.script = UnicodeScript.of(letters.codePointAt(0));
    }

    /**
     * The characters of a rendering that the alphabet does not allow.
     *
     * @param term the term the rendering is for
     * @param rendering the suggested rendering
     * @return the distinct refused characters in order of appearance, at most {@value #MAX_NAMED}; empty when none
     */
    String outside(final String term, final String rendering) {
        final String held = Normalizer.normalize(term, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        final Set<String> keptWords = singleScriptWords(held);
        final Set<Integer> heldPoints = new HashSet<>();
        held.codePoints().forEach(heldPoints::add);
        final Set<String> refused = new LinkedHashSet<>();
        for (final String word : words(Normalizer.normalize(rendering, Normalizer.Form.NFC))) {
            final boolean isKept = isOneScript(word) && keptWords.contains(word.toLowerCase(Locale.ROOT));
            if (!isKept) {
                word.codePoints()
                        .filter(point -> isOutside(point, heldPoints))
                        .forEach(point -> refused.add(Character.toString(point)));
            }
        }
        final String named = String.join(", ", refused.stream().limit(MAX_NAMED).toList());
        log.debug("Alphabet rule refused={} of {} characters", refused.size(), rendering.length());
        log.trace("Alphabet rule on '{}' for '{}': refused '{}'", rendering, term, named);
        return named;
    }

    private boolean isOutside(final int point, final Set<Integer> heldPoints) {
        final int lower = Character.toLowerCase(point);
        if (letters.indexOf(lower) >= 0) {
            return false;
        }
        final boolean isHeld = heldPoints.contains(lower);
        if (!Character.isLetter(point)) {
            return !isHeld;
        }
        return !(isHeld && script == UnicodeScript.LATIN && UnicodeScript.of(point) == UnicodeScript.LATIN);
    }

    private static boolean isJudged(final int point) {
        if (point == MODIFIER_APOSTROPHE || point == COMBINING_GRAVE || point == COMBINING_ACUTE) {
            return false;
        }
        return Character.isLetterOrDigit(point) || isMark(point);
    }

    private static boolean isMark(final int point) {
        final int type = Character.getType(point);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static Set<String> words(final String text) {
        final Set<String> words = new LinkedHashSet<>();
        final StringBuilder word = new StringBuilder();
        text.codePoints().forEach(point -> {
            if (isJudged(point)) {
                word.appendCodePoint(point);
            } else if (!word.isEmpty()) {
                words.add(word.toString());
                word.setLength(0);
            }
        });
        if (!word.isEmpty()) {
            words.add(word.toString());
        }
        return words;
    }

    private static Set<String> singleScriptWords(final String text) {
        final Set<String> kept = new HashSet<>();
        for (final String word : words(text)) {
            if (isOneScript(word)) {
                kept.add(word);
            }
        }
        return kept;
    }

    private static boolean isOneScript(final String word) {
        return word.codePoints()
                        .filter(Character::isLetter)
                        .mapToObj(UnicodeScript::of)
                        .distinct()
                        .count()
                <= 1;
    }
}
