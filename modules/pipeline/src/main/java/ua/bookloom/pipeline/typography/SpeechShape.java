package ua.bookloom.pipeline.typography;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import ua.bookloom.pipeline.checks.QuotePair;

/**
 * One speech paragraph cut into the parts its dash form and its quote form share. The speech parts are held in the
 * dash form, where a quotation inside the speech takes the primary pair; the quote form writes it in the nested pair
 * (Ukrainian orthography §164: the nesting level moves with the outer quotes). Only three shapes parse — one speech,
 * a speech and its attribution, a speech split by its attribution — and the whole text must be the shape: anything
 * around the speech, another dash or an upper-case attribution leaves it unparsed, since guessing would touch words.
 *
 * @param first the speech, or its first part
 * @param firstMark the mark that ends it: empty, {@code ,}, {@code .} or an end mark such as {@code ?!} or {@code …}
 * @param remark the attribution, with its own end mark when nothing follows it; null for one speech
 * @param remarkMark the {@code .} or {@code ,} between the attribution and the second part; empty when there is none
 * @param last the second part of a split speech; null otherwise
 * @param lastMark the mark that ends the second part; empty when there is none
 */
record SpeechShape(
        String first,
        String firstMark,
        @Nullable String remark,
        String remarkMark,
        @Nullable String last,
        String lastMark) {

    private static final String SPACE = "[ \\u00A0]";
    private static final String GAP = SPACE + "—" + SPACE;
    private static final String END = "[?!…]+(?:\\.\\.)?|\\.{3}";
    private static final String STOP = ".";
    private static final String COMMA = ",";

    static Optional<SpeechShape> parseDash(final String text, final QuotePair primary, final QuotePair nested) {
        final String speech = speech(primary, primary, nested);
        final String remark = remark(primary, nested);
        final Matcher one = match("^—" + SPACE + "(" + speech + ")((?:" + END + "|\\.)?)$", text);
        if (one.matches()) {
            return Optional.of(new SpeechShape(one.group(1), one.group(2), null, "", null, ""));
        }
        final Matcher attributed =
                match("^—" + SPACE + "(" + speech + ")(,|" + END + ")" + GAP + "(" + remark + ")$", text);
        if (attributed.matches()) {
            return Optional.of(
                    new SpeechShape(attributed.group(1), attributed.group(2), attributed.group(3), "", null, ""));
        }
        final Matcher split = match(
                "^—" + SPACE + "(" + speech + ")(,|" + END + ")" + GAP + "(" + remark + ")([.,])" + GAP + "(" + speech
                        + ")((?:" + END + "|\\.)?)$",
                text);
        return split.matches()
                ? Optional.of(new SpeechShape(
                        split.group(1), split.group(2), split.group(3), split.group(4), split.group(5), split.group(6)))
                : Optional.empty();
    }

    static Optional<SpeechShape> parseQuoted(final String text, final QuotePair primary, final QuotePair nested) {
        final Optional<SpeechShape> hybrid = parseHybrid(text, primary, nested);
        if (hybrid.isPresent()) {
            return hybrid;
        }
        final String open = mark(primary.open());
        final String close = mark(primary.close());
        final String speech = speech(nested, primary, nested);
        final Matcher one = match("^" + open + "(" + speech + ")((?:" + END + "|\\.)?)" + close + "(\\.?)$", text);
        if (one.matches()) {
            return onlyOne(one.group(2), one.group(3))
                    .map(mark -> new SpeechShape(up(one.group(1), primary, nested), mark, null, "", null, ""));
        }
        return parseQuotedAttributed(text, primary, nested);
    }

    private static Optional<SpeechShape> parseQuotedAttributed(
            final String text, final QuotePair primary, final QuotePair nested) {
        final String open = mark(primary.open());
        final String close = mark(primary.close());
        final String speech = speech(nested, primary, nested);
        final String remark = remark(primary, nested);
        final Matcher attributed = match(
                "^" + open + "(" + speech + ")((?:,|" + END + ")?)" + close + "(,?)" + GAP + "(" + remark + ")$", text);
        if (attributed.matches()) {
            return onlyOne(attributed.group(2), attributed.group(3))
                    .filter(mark -> !mark.isEmpty())
                    .map(mark -> new SpeechShape(
                            up(attributed.group(1), primary, nested), mark, attributed.group(4), "", null, ""));
        }
        final Matcher split = match(
                "^" + open + "(" + speech + ")(,|" + END + ")" + GAP + "(" + remark + ")([.,])" + GAP + "(" + speech
                        + ")((?:" + END + "|\\.)?)" + close + "(\\.?)$",
                text);
        if (!split.matches()) {
            return Optional.empty();
        }
        return onlyOne(split.group(6), split.group(7))
                .map(mark -> new SpeechShape(
                        up(split.group(1), primary, nested),
                        split.group(2),
                        split.group(3),
                        split.group(4),
                        up(split.group(5), primary, nested),
                        mark));
    }

    // «— …»: a dash written inside the quotes; it parses when what is inside, as a dash line, is one of the shapes.
    private static Optional<SpeechShape> parseHybrid(
            final String text, final QuotePair primary, final QuotePair nested) {
        final String open = mark(primary.open());
        final String close = mark(primary.close());
        final String notPrimary = "[^" + open + close + "]";
        final Matcher hybrid = match("^" + open + "(—" + SPACE + notPrimary + "+?)" + close + "(\\.?)$", text);
        return hybrid.matches()
                ? parseDash(up(hybrid.group(1), primary, nested) + hybrid.group(2), primary, nested)
                : Optional.empty();
    }

    String dash() {
        final StringBuilder out = new StringBuilder("— ").append(first).append(firstMark);
        if (remark != null) {
            out.append(" — ").append(remark).append(remarkMark);
        }
        if (last != null) {
            out.append(" — ").append(last).append(lastMark);
        }
        return out.toString();
    }

    String quoted(final QuotePair primary, final QuotePair nested) {
        final String speech = down(first, primary, nested);
        if (remark == null) {
            return primary.open() + speech + inside(firstMark) + primary.close() + outside(firstMark);
        }
        if (last == null) {
            return COMMA.equals(firstMark)
                    ? primary.open() + speech + primary.close() + ", — " + remark
                    : primary.open() + speech + firstMark + primary.close() + " — " + remark;
        }
        return primary.open() + speech + firstMark + " — " + remark + remarkMark + " — " + down(last, primary, nested)
                + inside(lastMark) + primary.close() + outside(lastMark);
    }

    // A statement's full stop goes after the closing quote; ? ! … stay inside (Ukrainian orthography §167).
    private static String inside(final String mark) {
        return STOP.equals(mark) ? "" : mark;
    }

    private static String outside(final String mark) {
        return STOP.equals(mark) ? STOP : "";
    }

    // A mark may stand inside or outside the closing quote, never both.
    private static Optional<String> onlyOne(final String inside, final String outside) {
        if (!inside.isEmpty() && !outside.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(inside.isEmpty() ? outside : inside);
    }

    /**
     * A speech part: no dash and no quote mark of either pair, except whole quotations in the {@code inner} pair; it
     * starts and ends with a non-space character.
     */
    private static String speech(final QuotePair inner, final QuotePair primary, final QuotePair nested) {
        final String none =
                "[^—" + mark(primary.open()) + mark(primary.close()) + mark(nested.open()) + mark(nested.close()) + "]";
        final String unit = "(?:" + none + "|" + mark(inner.open()) + none + "*" + mark(inner.close()) + ")";
        return "(?=\\S)" + unit + "+?(?<=\\S)";
    }

    // An attribution starts with a lower-case letter and holds no dash and no quote mark.
    private static String remark(final QuotePair primary, final QuotePair nested) {
        return "\\p{Ll}[^—" + mark(primary.open()) + mark(primary.close()) + mark(nested.open()) + mark(nested.close())
                + "]*";
    }

    private static String up(final String speech, final QuotePair primary, final QuotePair nested) {
        return speech.replace(nested.open(), primary.open()).replace(nested.close(), primary.close());
    }

    private static String down(final String speech, final QuotePair primary, final QuotePair nested) {
        return speech.replace(primary.open(), nested.open()).replace(primary.close(), nested.close());
    }

    private static String mark(final char mark) {
        return String.format("\\x{%x}", (int) mark);
    }

    private static Matcher match(final String regex, final String text) {
        return Pattern.compile(regex).matcher(text);
    }
}
