package ua.bookloom.pipeline.glossary;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.util.text.Edges;

/** Whether a name's rendering ends like an oblique or a vocative form, read from the target language's file. */
final class CaseForms {

    private final String targetLanguage;
    private final Map<String, List<String>> table;
    private final List<String> caseEndings;
    private final String openFinals;

    CaseForms(final String targetLanguage, @Nullable final String analysisLanguage) {
        final LanguageRules rules = LanguageRules.bundled();
        this.targetLanguage = targetLanguage;
        this.table = rules.translit(targetLanguage);
        this.caseEndings = rules.wordsOf(targetLanguage, "nonNominativeEndings");
        this.openFinals =
                analysisLanguage == null ? "" : String.join("", rules.wordsOf(analysisLanguage, "openNameFinals"));
    }

    boolean isObliqueLooking(final String term, final String candidate) {
        return isCaseForm(term, candidate) || NameForms.looksVocative(lastWord(candidate), targetLanguage);
    }

    // A name that ends in a consonant sound stays so in the dictionary form: the rendering is a case form only when it
    // is the source's own transliteration plus an oblique ending (Korvel, not Корвелом) - the letter before the ending
    // stands for the source's last letter (language file translit) and the stem is no shorter than the source. A name
    // that merely ends like one (Том, Львів) or is no transliteration of the source is kept; a lower-case last word is
    // a translated common word (річка); a language that lists no open final letters judges nothing.
    boolean isCaseForm(final String term, final String rendering) {
        final String name = lastWord(term).toLowerCase(Locale.ROOT);
        final String word = lastWord(rendering);
        if (openFinals.isEmpty() || name.isEmpty() || word.isEmpty() || !Character.isUpperCase(word.codePointAt(0))) {
            return false;
        }
        final String finalLetter = name.substring(name.length() - 1);
        final List<String> letters = table.getOrDefault(finalLetter, List.of());
        final String lower = word.toLowerCase(Locale.ROOT);
        return Character.isLetter(finalLetter.charAt(0))
                && !openFinals.contains(finalLetter)
                && caseEndings.stream().anyMatch(ending -> isStemPlus(lower, ending, name.length(), letters));
    }

    private static boolean isStemPlus(
            final String word, final String ending, final int sourceLength, final List<String> letters) {
        final int stemLength = word.length() - ending.length();
        return word.endsWith(ending)
                && stemLength >= sourceLength
                && letters.contains(word.substring(stemLength - 1, stemLength));
    }

    private static String lastWord(final String name) {
        return Edges.trailingRun(name.strip(), c -> !Character.isWhitespace(c) && c != '-');
    }
}
