package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * A rendering must carry a word for every capitalised word of its name (15i.N6) and nothing more is judged: not the
 * letters it opens with, so a name the model sounded differently from the source is the model's to answer for.
 */
class TransliterationCheckTest {

    // IF a capitalised word of the name has no word in the rendering, THEN the word is lost; a lower-case word of the
    // rendering (a translated common word) stands for one.
    @ParameterizedTest(name = "{0} -> {1}: {2}")
    @CsvSource(
            delimiter = '|',
            nullValues = "-",
            value = {
                "Arlo Venn|Арло|LOST_WORD",
                "Varno City|Варно|LOST_WORD",
                "Varno City|місто Варно|-",
                "Arlo Venn|Арло Венн|-",
                "Mary-Anne|Мері-Енн|-",
                // accepted risk (design D8): a mis-sounded name is no longer caught
                "Arlo|Карло|-",
            })
    void problem_renderingWithAWordPerCapitalisedWord_isLostWordOnlyWhenOneIsMissing(
            final String term, final String rendering, final String expected) {
        final var found = TransliterationCheck.problem(term, rendering, Set.of());

        assertThat(found.map(Enum::name).orElse(null)).isEqualTo(expected);
    }

    // IF a leading article counted as a capitalised word of the name, THEN "The Hague" -> "Гаага" would lose a word.
    @ParameterizedTest(name = "articles {0} -> {1}")
    @CsvSource(
            delimiter = '|',
            nullValues = "-",
            value = {"the|-", "-|LOST_WORD"})
    void problem_leadingArticleOfAName_isNoWordOfItWhenTheLanguageListsIt(final String article, final String expected) {
        final var found =
                TransliterationCheck.problem("The Hague", "Гаага", article == null ? Set.of() : Set.of(article));

        assertThat(found.map(Enum::name).orElse(null)).isEqualTo(expected);
    }
}
