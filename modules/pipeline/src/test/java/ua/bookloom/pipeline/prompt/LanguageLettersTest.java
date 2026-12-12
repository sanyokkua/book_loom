package ua.bookloom.pipeline.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Each target language's {@code letters} key holds every letter of an ordinary sample of its words (invented). */
class LanguageLettersTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "uk|Їжак щебече: гей, ґанок, єдність, юність, яблуко, жовтий цвях, шість",
                "ru|Объём ёлки, ещё жёлтый, съёмка, чудесный эхо, юный ящик, ъ ы э",
                "en|The quick brown fox jumps over a lazy dog",
                "pl|Zażółć gęślą jaźń, ćma, łódź, Quebec, Vaduz, Xavier",
                "de|Übergrößenträger, Mädchen, Köln, Straße",
                "es|El pingüino Wenceslao hizo kilómetros bajo exhaustión: ¿qué más? ñandú, café",
                "fr|Où est l'œuf? Noël, très, forêt, garçon, naïve, ça, âge, ÿ, cæcum, hôte, bûche, jeûne, quel",
                "pt|Avó, coração, não, à, você, café, ônibus, pôr, maçã, ímpar, só, útil, kiwi, wi, yoga",
                "sk|Ďateľ ťahá žiaľ: ľad, ĺžeš, ŕba, ôsmy, äpel, čaj, šál, ňuch, úžas, ýč, dážď, éra, íry, óda, w, x, q",
                "sl|Čšž, črešnja, šola, žaba, kruh, w, x, y, q",
                "hr|Čovjek, ćup, đak, šuma, žena, dž, w, x, y, q",
                "cs|Příliš žluťoučký kůň úpěl ďábelské ódy, ňuch, ťuk, ěř, ů, ú, é, í, ý, w, x, q",
            })
    void letters_everyLetterOfTheSample_isInTheLanguagesAlphabet(final String tag, final String sample) {
        final String letters = LanguageRules.bundled().letters(tag);

        assertThat(letters).as("letters of %s", tag).isNotBlank();
        final String stray = sample.toLowerCase(Locale.ROOT)
                .codePoints()
                .filter(Character::isLetter)
                .filter(point -> letters.indexOf(point) < 0)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        assertThat(stray).as("letters of %s missing", tag).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"uk", "ru", "en", "pl", "de", "es", "fr", "pt", "sk", "sl", "hr", "cs"})
    void letters_aLatinScriptLanguage_holdsAllTwentySixBasicLetters(final String tag) {
        final String letters = LanguageRules.bundled().letters(tag);

        assertThat(letters.codePoints()
                        .filter(point -> point >= 'a' && point <= 'z')
                        .count())
                .isEqualTo(tag.equals("uk") || tag.equals("ru") ? 0 : 26);
    }
}
