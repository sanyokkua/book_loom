package ua.bookloom.pipeline.typography;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.pipeline.checks.QuoteConventions;
import ua.bookloom.pipeline.checks.QuotePair;

/**
 * Tells dash speech from quoted speech in a translated paragraph and rewrites one into the other, so a book can be
 * given one dialogue style by code (design D18). Pure functions over masked text: a {@code ⟦gN⟧} token stays where it
 * is, and a paragraph whose shape is not certain is never rewritten.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DialogueStyle {

    /** How a paragraph writes its speech. */
    public enum Style {
        /** The paragraph opens speech with a dialogue dash. */
        DASH,
        /** The paragraph writes speech in the language's own primary quote pair (a {@code «— …»} hybrid included). */
        QUOTES,
        /** The paragraph holds no speech the classifier can see. */
        NONE
    }

    /**
     * A dialogue dash opening any line of the segment: its start or the start after a newline, past line-break tokens
     * and spaces. A {@code <br/>} line keeps its newline ({@code \n— Так.}), and a segment may hold several lines.
     */
    private static final Pattern LINE_DASH = Pattern.compile("(?m)^(?:⟦g\\d+⟧|\\s)*[—–―][ \\u00A0]");

    private static final Pattern SOURCE_SPEECH = Pattern.compile("[\"«»„“”‹›]|^\\s*[—–―]\\s");
    private static final Pattern WORD_UNIT = Pattern.compile("⟦g\\d+⟧|[\\p{L}\\p{N}\\p{M}]");

    /** The closing marks a source may end its speech with, in any of the source languages' quote styles. */
    private static final String SOURCE_CLOSERS = "\"”»›“";

    private static final Pattern TOKEN = Pattern.compile("⟦g\\d+⟧");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    /**
     * The speech style of a target paragraph. A dash opening any of its lines makes it a dash paragraph, whatever its
     * other lines quote. Quoted speech is counted only when the source has speech too, so a quoted title in narration
     * is not taken for dialogue.
     *
     * @param target the translated paragraph, masked
     * @param source its source paragraph, masked
     * @param languageTag the target language, a BCP 47 tag; a language with no quote line of its own has no
     *     {@link Style#QUOTES} paragraphs
     * @return the style; {@link Style#NONE} when the paragraph is neither
     */
    public static Style styleOf(final String target, final String source, final String languageTag) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(languageTag, "languageTag");
        final Style style;
        if (LINE_DASH.matcher(target).find()) {
            style = Style.DASH;
        } else {
            style = QuoteConventions.ownLine(languageTag)
                                    .filter(pairs -> holdsPair(target, pairs.getFirst()))
                                    .isPresent()
                            && SOURCE_SPEECH.matcher(source).find()
                    ? Style.QUOTES
                    : Style.NONE;
        }
        log.debug("Dialogue style language={} length={} style={}", languageTag, target.length(), style);
        return style;
    }

    /**
     * The style a book takes when its paragraphs do not decide one.
     *
     * @param languageTag the target language, a BCP 47 tag
     * @return {@link Style#DASH} where the language writes dialogue with a dash, {@link Style#QUOTES} elsewhere
     */
    public static Style languageDefault(final String languageTag) {
        Objects.requireNonNull(languageTag, "languageTag");
        return TypographyRules.forLanguage(languageTag).isDialogueDashWritten() ? Style.DASH : Style.QUOTES;
    }

    /**
     * The paragraph rewritten as dash speech.
     *
     * @param target a quoted-speech paragraph or a {@code «— …»} hybrid, masked
     * @param languageTag the target language, a BCP 47 tag
     * @return the dash form if the paragraph is one of the three speech shapes or a hybrid of one and the language
     *     writes dialogue with a dash; empty otherwise, a paragraph already in dash form included
     */
    public static Optional<String> toDash(final String target, final String languageTag) {
        return convert(
                "dash",
                target,
                languageTag,
                pairs -> SpeechShape.parseQuoted(target, pairs.getFirst(), pairs.get(1))
                        .map(SpeechShape::dash));
    }

    /**
     * The paragraph rewritten as quoted speech in the language's primary pair.
     *
     * @param target a dash-speech paragraph or a {@code «— …»} hybrid, masked
     * @param languageTag the target language, a BCP 47 tag
     * @return the quoted form if the paragraph is one of the three speech shapes or a hybrid of one and the language
     *     writes dialogue with a dash; empty otherwise, a paragraph already in plain quoted form included
     */
    public static Optional<String> toQuotes(final String target, final String languageTag) {
        return convert("quotes", target, languageTag, pairs -> {
            final QuotePair primary = pairs.getFirst();
            final QuotePair nested = pairs.get(1);
            final boolean isHybrid =
                    target.length() > 1 && target.charAt(0) == primary.open() && target.charAt(1) == '—';
            return (isHybrid
                            ? SpeechShape.parseQuoted(target, primary, nested)
                            : SpeechShape.parseDash(target, primary, nested))
                    .map(shape -> shape.quoted(primary, nested));
        });
    }

    /**
     * Whether a rewrite kept every word: the letters, digits and {@code ⟦gN⟧} tokens of both texts, in order and in
     * the same case.
     *
     * @param before the paragraph before the rewrite
     * @param after the paragraph after it
     * @return {@code true} if only punctuation and spacing differ, {@code false} otherwise
     */
    public static boolean sameWords(final String before, final String after) {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        final boolean isSame = words(before).equals(words(after));
        log.debug("Dialogue words before={} after={} same={}", before.length(), after.length(), isSame);
        return isSame;
    }

    /**
     * Whether a rewrite to quotes keeps the narration the source ends with outside the quotes. The target alone cannot
     * show where a dash line's speech ends, but the source can: when the source has a letter after its last closing
     * quote mark, the rewrite must have one after its last primary closing quote too, or the narration was swallowed.
     * {@code ⟦gN⟧} tokens and spaces are not letters.
     *
     * @param source the source paragraph, masked
     * @param converted the paragraph rewritten to quotes, masked
     * @param languageTag the target language, a BCP 47 tag
     * @return {@code false} if the source ends in narration and the rewrite ends at its closing quote, {@code true}
     *     otherwise, a source with no closing quote mark or a language with no quote pair included
     */
    public static boolean keepsNarrationEnd(final String source, final String converted, final String languageTag) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(converted, "converted");
        Objects.requireNonNull(languageTag, "languageTag");
        final List<QuotePair> pairs = TypographyRules.forLanguage(languageTag).quotes();
        final boolean isSourceNarrationEnd = hasLetterAfterLast(source, SOURCE_CLOSERS);
        final boolean isKept = !isSourceNarrationEnd
                || pairs.isEmpty()
                || hasLetterAfterLast(converted, String.valueOf(pairs.getFirst().close()));
        log.debug(
                "Dialogue narration end language={} sourceEndsInNarration={} kept={}",
                languageTag,
                isSourceNarrationEnd,
                isKept);
        return isKept;
    }

    // False when the text has none of the marks.
    private static boolean hasLetterAfterLast(final String text, final String marks) {
        int last = -1;
        for (int index = 0; index < marks.length(); index++) {
            last = Math.max(last, text.lastIndexOf(marks.charAt(index)));
        }
        return last >= 0
                && LETTER.matcher(TOKEN.matcher(text.substring(last + 1)).replaceAll(""))
                        .find();
    }

    private static Optional<String> convert(
            final String direction,
            final String target,
            final String languageTag,
            final Function<List<QuotePair>, Optional<String>> conversion) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(languageTag, "languageTag");
        final TypographyRules rules = TypographyRules.forLanguage(languageTag);
        // shortcut: uk/ru speech punctuation only; add a language's rule when a book needs it
        if (!rules.isDialogueDashWritten() || rules.quotes().size() < 2) {
            log.debug(
                    "Dialogue to {} language={} skipped: no dialogue-dash rule with two quote pairs",
                    direction,
                    languageTag);
            return Optional.empty();
        }
        final Optional<String> converted = conversion.apply(rules.quotes());
        log.debug(
                "Dialogue to {} language={} length={} converted={}",
                direction,
                languageTag,
                target.length(),
                converted.isPresent());
        if (log.isTraceEnabled()) {
            log.trace("Dialogue to {} text={} result={}", direction, target, converted.orElse(""));
        }
        return converted;
    }

    private static boolean holdsPair(final String text, final QuotePair pair) {
        final int open = text.indexOf(pair.open());
        return open >= 0 && text.indexOf(pair.close(), open + 1) > open;
    }

    private static String words(final String text) {
        final Matcher matcher = WORD_UNIT.matcher(text);
        final StringBuilder out = new StringBuilder(text.length());
        while (matcher.find()) {
            out.append(matcher.group());
        }
        return out.toString();
    }
}
