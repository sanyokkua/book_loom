package ua.bookloom.pipeline.glossary;

import com.ibm.icu.text.Transliterator;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * How near a name spelled by sound is to its term, with no language rule: both are turned into plain Latin letters by
 * ICU4J and compared loosely, so a model's confident but invented spelling ({@code Гард} for a name read
 * {@code arvelle}) is told from a fair one in any target. Only a far one is refused; a wrong but close spelling passes,
 * since consistency, not correctness, is the aim (design D47).
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SoundLikeness {

    /**
     * Set on the name survey's accepted one-word answers of three local models: the known invented spellings score
     * 0.25 to 0.36 and every fair name 0.44 or more; the ten below it were translated common nouns.
     */
    static final double THRESHOLD = 0.4;

    // A Transliterator holds no per-call state, so one instance serves every thread.
    private static final Transliterator TO_LATIN = Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower");
    private static final Pattern WORD_PARTS = Pattern.compile("[\\s\\-‐‑–]+");
    private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z]");
    private static final Pattern HISSES = Pattern.compile("tch|dzh|dz|zh|sh|ch|sz|cz|j");
    private static final Pattern VOWELS = Pattern.compile("[aeiouy]");

    /**
     * The similarity, from 0 (nothing alike) to 1 (the same letters), of the higher of the letter comparison and the
     * consonant-skeleton comparison, word by word when the term and the rendering hold as many words, else over the
     * whole text.
     */
    static double score(final String term, final String rendering) {
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(rendering, "rendering");
        final String[] termWords = latinWords(term);
        final String[] renderingWords = latinWords(rendering);
        if (termWords.length == renderingWords.length && termWords.length > 1) {
            double lowest = 1.0;
            for (int i = 0; i < termWords.length; i++) {
                lowest = Math.min(lowest, wordScore(termWords[i], renderingWords[i]));
            }
            return lowest;
        }
        return wordScore(String.join("", termWords), String.join("", renderingWords));
    }

    static boolean isFar(final String term, final String rendering) {
        final double score = score(term, rendering);
        log.debug("Sound of a rendering against its term: score={} threshold={}", score, THRESHOLD);
        log.trace("Sound of '{}' against '{}': {}", rendering, term, score);
        return score < THRESHOLD;
    }

    private static String[] latinWords(final String text) {
        return Arrays.stream(WORD_PARTS.split(text.strip()))
                .map(word -> NOT_LETTERS
                        .matcher(TO_LATIN.transliterate(word).toLowerCase(Locale.ROOT))
                        .replaceAll(""))
                .filter(word -> !word.isEmpty())
                .toArray(String[]::new);
    }

    private static double wordScore(final String a, final String b) {
        return Math.max(similarity(a, b), similarity(skeleton(a), skeleton(b)));
    }

    // Consonants only, with the spellings that sound alike merged (ph/f, th/t, ck/k, c/k, w/v, g/h, z/s, and every
    // hissing or affricate spelling to one: Jack and Джек are dzhek).
    private static String skeleton(final String word) {
        final String merged = HISSES.matcher(word)
                .replaceAll("j")
                .replace("ph", "f")
                .replace("th", "t")
                .replace("ck", "k")
                .replace("kh", "h")
                .replace("w", "v")
                .replace("c", "k")
                .replace("q", "k")
                .replace("x", "ks")
                .replace("g", "h")
                .replace("z", "s");
        return VOWELS.matcher(merged).replaceAll("");
    }

    private static double similarity(final String a, final String b) {
        final int total = a.length() + b.length();
        return total == 0 ? 1.0 : 2.0 * matches(a, b) / total;
    }

    // Ratcliff-Obershelp: the longest common run, then the same on what lies left and right of it.
    private static int matches(final String a, final String b) {
        int best = 0;
        int endA = 0;
        int endB = 0;
        for (int i = 0; i < a.length(); i++) {
            for (int j = 0; j < b.length(); j++) {
                int k = 0;
                while (i + k < a.length() && j + k < b.length() && a.charAt(i + k) == b.charAt(j + k)) {
                    k++;
                }
                if (k > best) {
                    best = k;
                    endA = i + k;
                    endB = j + k;
                }
            }
        }
        if (best == 0) {
            return 0;
        }
        return best
                + matches(a.substring(0, endA - best), b.substring(0, endB - best))
                + matches(a.substring(endA), b.substring(endB));
    }
}
