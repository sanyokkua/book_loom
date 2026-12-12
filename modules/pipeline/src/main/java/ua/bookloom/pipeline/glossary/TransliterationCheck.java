package ua.bookloom.pipeline.glossary;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Whether a rendering carries a word for every capitalised word of a name (15i.N6). It counts words and judges no
 * letters: a translated common word that stands lower-case ({@code місто} for {@code City}) takes the place of a
 * capitalised one, and a rendering that sounds different from its name is the model's to answer for.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TransliterationCheck {

    private static final Pattern WORD_BREAK = Pattern.compile("[\\s-]+");

    /** What is wrong with a rendering. */
    public enum Problem {
        /** A capitalised word of the name has no word in the rendering. */
        LOST_WORD
    }

    /**
     * What, if anything, is wrong with a rendering of a name.
     *
     * @param term the source name; never null
     * @param rendering the suggested rendering; never null
     * @param articles the source language's articles in lower case; a name of two words or more that opens with one
     *     (The Hague) is judged without it; never null
     * @return {@link Problem#LOST_WORD} when the rendering has fewer words than the name has capitalised words, or
     *     empty when it has none left out
     */
    public static Optional<Problem> problem(final String term, final String rendering, final Set<String> articles) {
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(rendering, "rendering");
        Objects.requireNonNull(articles, "articles");
        final long capitalised = withoutArticle(wordsOf(term), articles).stream()
                .filter(TransliterationCheck::isCapitalised)
                .count();
        final int words = wordsOf(rendering).size();
        final Optional<Problem> problem = words < capitalised ? Optional.of(Problem.LOST_WORD) : Optional.empty();
        log.debug("Word check: {} capitalised word(s), {} rendering word(s), problem {}", capitalised, words, problem);
        log.trace("Word check: '{}' against '{}'", term, rendering);
        return problem;
    }

    private static List<String> withoutArticle(final List<String> words, final Set<String> articles) {
        final boolean leads = words.size() > 1 && articles.contains(words.get(0).toLowerCase(Locale.ROOT));
        return leads ? words.subList(1, words.size()) : words;
    }

    // The words of a name, split at spaces and hyphens, each without the quotes or marks before its first letter.
    private static List<String> wordsOf(final String name) {
        return WORD_BREAK
                .splitAsStream(name.strip())
                .map(TransliterationCheck::fromFirstLetter)
                .filter(word -> !word.isEmpty())
                .toList();
    }

    private static String fromFirstLetter(final String word) {
        int start = 0;
        while (start < word.length() && !Character.isLetterOrDigit(word.codePointAt(start))) {
            start += Character.charCount(word.codePointAt(start));
        }
        return word.substring(start);
    }

    private static boolean isCapitalised(final String word) {
        final int first = word.codePointAt(0);
        return Character.isUpperCase(first) || Character.isDigit(first);
    }
}
