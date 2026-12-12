package ua.bookloom.pipeline.checks;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.pipeline.glossary.StopWords;
import ua.bookloom.pipeline.lexicon.AlternationGuard;

/**
 * Whether a glossary name the source calls out — set off by a comma at the start or end of a sentence, {@code Dane, you
 * never listen} / {@code you never listen, Dane?} — is still in the target. A name in that position is the easiest to
 * lose: the sentence reads whole without it, so no length check notices. The name may be declined, so the target is
 * held to the stem match of {@link ua.bookloom.pipeline.lexicon.TermMatch}. Blocking.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VocativeCheck {

    private static final String ARROW = " → ";
    private static final String CLOSERS = "[\\s.!?…»”\"’)]*";
    // The mark that closes a quoted word before the name (Lads,' Danny), the one that closes the speech after it,
    // and the short dialogue tag that may follow it (I said).
    private static final String BEFORE_NAME = "[,;][’'”\"]*\\s+";
    private static final String SPEECH_END = "[,.!?…]*[»”\"’')]+";
    private static final String TAG = "(?:[\\s,]+\\p{L}+){1,6}[\\s.!?…]*$";

    static List<CheckFinding> find(
            final String source,
            final String target,
            final List<String> glossaryPairs,
            final List<String> alternations,
            @Nullable final String sourceLanguage) {
        final List<CheckFinding> found = new ArrayList<>();
        final AlternationGuard guard = AlternationGuard.over(target, renderingsOf(glossaryPairs));
        for (final String pair : glossaryPairs) {
            final int at = pair.indexOf(ARROW);
            final String term = at <= 0 ? "" : pair.substring(0, at).strip();
            final String rendering =
                    at <= 0 ? "" : pair.substring(at + ARROW.length()).strip();
            if (isCalledOutName(term, rendering, source, sourceLanguage)
                    && !guard.holds(term, rendering, source, alternations)) {
                log.debug("Vocative check: a called-out name is missing from the target");
                found.add(new CheckFinding(
                        FindingKind.VOCATIVE_MISSING,
                        new TextSpan(0, 0, ""),
                        "The source addresses \"" + term + "\" by name and the translation does not: put \"" + rendering
                                + "\" back, in the form the sentence needs.",
                        true));
            }
        }
        return found;
    }

    // A pair with no arrow gives an empty term, which is no name.
    private static boolean isCalledOutName(
            final String term, final String rendering, final String source, @Nullable final String sourceLanguage) {
        return isName(term)
                && !StopWords.isTitle(term, sourceLanguage)
                && !rendering.isEmpty()
                && isCalledOut(source, term);
    }

    private static List<String> renderingsOf(final List<String> glossaryPairs) {
        return glossaryPairs.stream()
                .filter(pair -> pair.indexOf(ARROW) >= 1)
                .map(pair ->
                        pair.substring(pair.indexOf(ARROW) + ARROW.length()).strip())
                .toList();
    }

    // Only a capitalised term is a name: a title or a common word (master, sir) is no glossary name, and its drift is
    // not
    // a loss.
    private static boolean isName(final String term) {
        return !term.isEmpty() && Character.isUpperCase(term.codePointAt(0));
    }

    private static boolean isCalledOut(final String source, final String term) {
        final String name = Pattern.quote(term);
        final Pattern atEnd = Pattern.compile("[,;]\\s+" + name + CLOSERS + "$");
        final Pattern beforeTag = Pattern.compile(BEFORE_NAME + name + SPEECH_END + TAG);
        final Pattern atStart = Pattern.compile("^[“\"«—–-]?\\s*" + name + "\\s*,");
        return Sentences.split(source).stream()
                .anyMatch(sentence -> atEnd.matcher(sentence).find()
                        || beforeTag.matcher(sentence).find()
                        || atStart.matcher(sentence).find());
    }
}
