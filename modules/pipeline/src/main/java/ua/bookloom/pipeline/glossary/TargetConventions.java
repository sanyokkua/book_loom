package ua.bookloom.pipeline.glossary;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.pipeline.prompt.LanguageRules;

/**
 * The spelling conventions a target language declares ({@code conventions=hardG} with {@code convention.hardG.choices}
 * and {@code convention.hardG.default}), so forms that differ only by a convention's letter are read as one name. No
 * code names a letter: the letters come from the language file, so a convention belongs to the language, not to a
 * pair. Nothing is refused for its letter (design D26).
 */
@Slf4j
final class TargetConventions {

    private static final int MIN_CHOICES = 2;

    /**
     * One convention the target language declares.
     *
     * @param name the convention's key ({@code hardG})
     * @param choices the lower-case letters it chooses between
     * @param fallback the file's default letter, the unmarked spelling
     */
    private record Convention(String name, List<String> choices, String fallback) {}

    private final List<Convention> declared;

    private TargetConventions(final List<Convention> declared) {
        this.declared = List.copyOf(declared);
    }

    /**
     * The conventions of a target language. A convention that names fewer than two choices, or a default that is not
     * among them, is a mistake in the language file and is left out with a warning.
     *
     * @param targetLanguage the non-null target language tag
     * @return the conventions; none when the language declares none
     */
    static TargetConventions of(final String targetLanguage) {
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        final LanguageRules rules = LanguageRules.bundled();
        final List<Convention> declared = new ArrayList<>();
        for (final String key : rules.wordsOf(targetLanguage, "conventions")) {
            final List<String> choices = lowerCase(rules.wordsOf(targetLanguage, "convention." + key + ".choices"));
            final List<String> fallback = lowerCase(rules.wordsOf(targetLanguage, "convention." + key + ".default"));
            if (choices.size() < MIN_CHOICES || fallback.isEmpty() || !choices.contains(fallback.getFirst())) {
                log.warn("Convention {} of {} names no two choices and a default and is ignored", key, targetLanguage);
                continue;
            }
            declared.add(new Convention(key, choices, fallback.getFirst()));
        }
        log.debug(
                "Target conventions language={} declared={}",
                targetLanguage,
                declared.stream().map(Convention::name).toList());
        return new TargetConventions(declared);
    }

    /**
     * The text to compare forms by: the letters one convention chooses between are one letter ({@code Гарсія} and
     * {@code Ґарсії} are one name).
     *
     * @param text the non-null text
     * @return the text in NFC, lower case, each choice letter replaced by the file's default
     */
    String fold(final String text) {
        String folded = Normalizer.normalize(text.strip(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        for (final Convention convention : declared) {
            for (final String letter : convention.choices()) {
                folded = folded.replace(letter, convention.fallback());
            }
        }
        return folded;
    }

    private static List<String> lowerCase(final List<String> letters) {
        return letters.stream().map(letter -> letter.toLowerCase(Locale.ROOT)).toList();
    }
}
