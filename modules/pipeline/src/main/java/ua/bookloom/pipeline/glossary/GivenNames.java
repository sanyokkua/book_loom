package ua.bookloom.pipeline.glossary;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.Gender;
import ua.bookloom.util.lang.LanguageTags;

/**
 * The bundled, deliberately small first-name lists ({@code given-names-<language>.txt}, not exhaustive). They tell a
 * first name from other words — {@link NameClusters} joins {@code Mrs Venn} to a full name, {@link StopWords} keeps a
 * listed name out of the common words, and the narrator evidence reads them — and never set a glossary entry's gender,
 * since a name proves no gender (design D6). A name that either gender uses is not listed; a language with no list
 * answers nothing, and nothing is fetched.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GivenNames {

    private static final String PREFIX = "given-names-";
    private static final String SUFFIX = ".txt";
    private static final String MALE_LINE = "male:";
    private static final String FEMALE_LINE = "female:";
    private static final int MAX_NAME_WORDS = 3;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Map<String, Map<String, Gender>> LOADED = new ConcurrentHashMap<>();

    /**
     * The gender a language's list holds for a term's first word.
     *
     * @param term the non-null glossary term, of at most three words, whose first word starts with a capital
     * @param languageTag the source language's tag, or null when it is not known
     * @return the listed gender, or empty when the term is not a listed first name or the language has no list
     */
    public static Optional<Gender> genderOf(final String term, @Nullable final String languageTag) {
        Objects.requireNonNull(term, "term");
        final Optional<String> language = LanguageTags.normalize(languageTag)
                .map(tag -> Locale.forLanguageTag(tag).getLanguage())
                .filter(tag -> !tag.isEmpty());
        final List<String> words = WHITESPACE.splitAsStream(term.strip()).toList();
        if (language.isEmpty()
                || words.size() > MAX_NAME_WORDS
                || !Character.isUpperCase(words.getFirst().codePointAt(0))) {
            return Optional.empty();
        }
        final Gender gender = LOADED.computeIfAbsent(language.get(), GivenNames::load)
                .get(words.getFirst().toLowerCase(Locale.ROOT));
        log.trace("Given-name lookup first word of '{}' language={} gender={}", term, language.get(), gender);
        return Optional.ofNullable(gender).filter(listed -> listed != Gender.UNKNOWN);
    }

    private static Map<String, Gender> load(final String language) {
        final String resource = PREFIX + language + SUFFIX;
        try (InputStream stream = GivenNames.class.getResourceAsStream(resource)) {
            if (stream == null) {
                log.debug("No given-name list {}", resource);
                return Map.of();
            }
            final Map<String, Gender> names =
                    read(new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)));
            log.debug("Loaded given-name list {} with {} names", resource, names.size());
            return Map.copyOf(names);
        } catch (IOException cause) {
            throw new UncheckedIOException(resource + " could not be read", cause);
        }
    }

    private static Map<String, Gender> read(final BufferedReader reader) {
        final Map<String, Gender> names = new HashMap<>();
        for (final String line : reader.lines().map(String::strip).toList()) {
            if (line.startsWith(MALE_LINE)) {
                add(names, line.substring(MALE_LINE.length()), Gender.MALE);
            } else if (line.startsWith(FEMALE_LINE)) {
                add(names, line.substring(FEMALE_LINE.length()), Gender.FEMALE);
            }
        }
        return names;
    }

    private static void add(final Map<String, Gender> names, final String list, final Gender gender) {
        WHITESPACE
                .splitAsStream(list.strip())
                .map(name -> name.toLowerCase(Locale.ROOT))
                .forEach(name -> names.merge(name, gender, (was, now) -> was == now ? now : Gender.UNKNOWN));
    }
}
