package ua.bookloom.pipeline.typography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.pipeline.typography.DialogueStyle.Style;

/** The dialogue-style classifier and its conversions between dash and quoted speech, on invented sentences. */
class DialogueStyleTest {

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "uk|«Де ключ?»|— Де ключ?",
                "uk|«Іди».|— Іди.",
                "uk|«Іди.»|— Іди.",
                "uk|«Ну…»|— Ну…",
                "uk|«Стривай»|— Стривай",
            })
    void toDash_wholeSpeech_opensWithADash(final String language, final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, language)).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Залишайся», — сказав він.|— Залишайся, — сказав він.",
                "«Залишайся,» — сказав він.|— Залишайся, — сказав він.",
                "«Де ключ?» — спитав він.|— Де ключ? — спитав він.",
                "«Ну…» — зітхнула вона|— Ну… — зітхнула вона",
            })
    void toDash_speechAndAttribution_keepsTheAttributionAfterADash(final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Іди, — сказала вона. — Уже пізно».|— Іди, — сказала вона. — Уже пізно.",
                "«Іди, — сказала вона, — бо вже пізно!»|— Іди, — сказала вона, — бо вже пізно!",
                "«Хто там? — спитав він. — Відчиніть»|— Хто там? — спитав він. — Відчиніть",
            })
    void toDash_speechSplitByAttribution_dropsTheQuotes(final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«— Де ключ?»|— Де ключ?",
                "«— Іди».|— Іди.",
                "«— Іди, — сказала вона».|— Іди, — сказала вона.",
            })
    void toDash_hybrid_keepsOnlyTheDash(final String hybrid, final String expected) {
        assertThat(DialogueStyle.toDash(hybrid, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Де ключ?|«Де ключ?»",
                "— Іди.|«Іди».",
                "— Ну…|«Ну…»",
                "— Стривай|«Стривай»",
            })
    void toQuotes_wholeSpeech_takesThePrimaryPair(final String dash, final String expected) {
        assertThat(DialogueStyle.toQuotes(dash, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Залишайся, — сказав він.|«Залишайся», — сказав він.",
                "— Залишайся, — сказав він.|«Залишайся», — сказав він.",
                "— Де ключ? — спитав він.|«Де ключ?» — спитав він.",
            })
    void toQuotes_speechAndAttribution_putsTheCommaOutside(final String dash, final String expected) {
        assertThat(DialogueStyle.toQuotes(dash, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Іди, — сказала вона. — Уже пізно.|«Іди, — сказала вона. — Уже пізно».",
                "— Хто там? — спитав він. — Відчиніть!|«Хто там? — спитав він. — Відчиніть!»",
            })
    void toQuotes_speechSplitByAttribution_wrapsTheWholeSpeech(final String dash, final String expected) {
        assertThat(DialogueStyle.toQuotes(dash, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«— Де ключ?»|«Де ключ?»",
                "«— Іди, — сказала вона».|«Іди», — сказала вона.",
            })
    void toQuotes_hybrid_dropsTheDash(final String hybrid, final String expected) {
        assertThat(DialogueStyle.toQuotes(hybrid, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Він озирнувся й тихо спитав: «Де ключ?» Ніхто не відповів.",
                "«Він — лікар».",
                "⟦g0⟧«Де ключ?»⟦g1⟧",
                "«Де ключ?",
                "«Де ключ?» Він мовчав.",
                "«Іди.» — сказав він.",
                "«Іди.».",
                "«Так» — сказав він.",
                "«Хто там? — Спитав він.»",
            })
    void toDash_narrationAroundSpeech_isEmpty(final String quoted) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Він — лікар.",
                "— Ні, — Петро похитав головою.",
                "— Іди, — сказала вона. — Уже пізно, — додала вона. — Іди.",
                "Він сказав: — Іди.",
                "—Іди.",
                "— Іди, — сказала вона „тихо“.",
            })
    void toQuotes_ambiguousDash_isEmpty(final String dash) {
        assertThat(DialogueStyle.toQuotes(dash, "uk")).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Де ⟦g0⟧ключ⟦g1⟧?»|— Де ⟦g0⟧ключ⟦g1⟧?",
                "«⟦g2⟧Іди⟦g3⟧», — сказав ⟦g4⟧Петро⟦g5⟧.|— ⟦g2⟧Іди⟦g3⟧, — сказав ⟦g4⟧Петро⟦g5⟧.",
            })
    void toDash_tokenInsideSpeech_keepsTheToken(final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Він сказав „ні“ і пішов», — мовила вона.|— Він сказав «ні» і пішов, — мовила вона.",
                "«Читай „Кобзар“».|— Читай «Кобзар».",
            })
    void toDash_nestedQuote_movesUpALevel(final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Він сказав «ні» і пішов, — мовила вона.|«Він сказав „ні“ і пішов», — мовила вона.",
                "— Читай «Кобзар».|«Читай „Кобзар“».",
            })
    void toQuotes_quoteInsideSpeech_movesDownALevel(final String dash, final String expected) {
        assertThat(DialogueStyle.toQuotes(dash, "uk")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Він сказав „ні“ і пішов», — мовила вона.|— Він сказав «ні» і пішов, — мовила вона.",
                "«Де ⟦g0⟧ключ⟦g1⟧?»|— Де ⟦g0⟧ключ⟦g1⟧?",
                "«Їх було 12».|— Їх було 12.",
            })
    void sameWords_nestedQuoteKept_isTrue(final String before, final String after) {
        assertThat(DialogueStyle.sameWords(before, after)).isTrue();
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Де ключ?»|— Де ж ключ?",
                "«Де ключ?»|— де ключ?",
                "«Їх було 12».|— Їх було 13.",
                "«Де ⟦g0⟧ключ⟦g1⟧?»|— Де ⟦g1⟧ключ⟦g0⟧?",
                "«Де ⟦g0⟧ключ⟦g1⟧?»|— Де ключ⟦g1⟧?",
            })
    void sameWords_wordOrTokenChanged_isFalse(final String before, final String after) {
        assertThat(DialogueStyle.sameWords(before, after)).isFalse();
    }

    @ParameterizedTest(name = "{3} {0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "— Де ключ?|\"Where is the key?\"|uk|DASH",
                "– Де ключ?|\"Where is the key?\"|uk|DASH",
                "«Де ключ?»|\"Where is the key?\"|uk|QUOTES",
                "«Де ключ?»|— Where is the key?|uk|QUOTES",
                "«— Де ключ?»|\"Where is the key?\"|uk|QUOTES",
                "Він читав «Кобзар».|He read the book.|uk|NONE",
                "Він мовчав.|He was silent.|uk|NONE",
                "“Where?” he asked.|\"Where?\" he asked.|en|QUOTES",
                "«Où?»|\"Where?\"|xx|NONE",
                "— Де?|— Where?|xx|DASH",
            })
    void styleOf_paragraph_isClassified(
            final String target, final String source, final String language, final Style expected) {
        assertThat(DialogueStyle.styleOf(target, source, language)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Где ключ?» — спросил он.|— Где ключ? — спросил он.",
                "«Иди, — сказала она. — Уже поздно».|— Иди, — сказала она. — Уже поздно.",
            })
    void toDash_russian_converts(final String quoted, final String expected) {
        assertThat(DialogueStyle.toDash(quoted, "ru")).contains(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {"“Where?” he asked.|en", "«Où?»|fr", "«Где?»|be"})
    void toDash_english_isEmpty(final String quoted, final String language) {
        assertThat(DialogueStyle.toDash(quoted, language)).isEmpty();
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(
            delimiter = '|',
            value = {"«Де ключ?»|xx", "— Де ключ?|ja"})
    void toDash_languageWithoutOwnLine_isEmpty(final String text, final String language) {
        assertThat(DialogueStyle.toDash(text, language)).isEmpty();
        assertThat(DialogueStyle.toQuotes(text, language)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "«Де ключ?»|— Де ключ?",
                "«Іди».|— Іди.",
                "«Залишайся», — сказав він.|— Залишайся, — сказав він.",
                "«Де ключ?» — спитав він.|— Де ключ? — спитав він.",
                "«Іди, — сказала вона. — Уже пізно».|— Іди, — сказала вона. — Уже пізно.",
                "«Він сказав „ні“ і пішов», — мовила вона.|— Він сказав «ні» і пішов, — мовила вона.",
            })
    void convertTwice_changesNothing(final String quoted, final String dash) {
        assertThat(DialogueStyle.toDash(quoted, "uk")).contains(dash);
        assertThat(DialogueStyle.toQuotes(dash, "uk")).contains(quoted);
        assertThat(DialogueStyle.toDash(dash, "uk")).isEmpty();
        assertThat(DialogueStyle.toQuotes(quoted, "uk")).isEmpty();
    }

    // A <br/> line keeps its newline at the start of the segment; the dash after it still opens speech.
    @Test
    void styleOf_dashAfterALeadingLineBreak_isDash() {
        assertThat(DialogueStyle.styleOf("\n— Де ключ? — спитала вона.", "\n— Where is the key? she asked.", "uk"))
                .isEqualTo(Style.DASH);
    }

    @Test
    void styleOf_dashLineAfterALineBreakTokenInsideTheSegment_isDash() {
        assertThat(DialogueStyle.styleOf(
                        "Він мовчав.⟦g0⟧\n— Де ключ?", "He was silent.⟦g0⟧\n— Where is the key?", "uk"))
                .isEqualTo(Style.DASH);
    }

    // Dash lines decide the segment even when another of its lines quotes a word.
    @Test
    void styleOf_dashLinesAndAQuotedWord_isDash() {
        assertThat(DialogueStyle.styleOf(
                        "Він читав «Вісті».⟦g0⟧\n— Де ключ?", "He read \"News\".⟦g0⟧\n— Where is the key?", "uk"))
                .isEqualTo(Style.DASH);
    }

    // Counting reads every line; a rewrite still never touches a segment of several lines.
    @Test
    void toQuotes_segmentOfSeveralLines_isNotRewritten() {
        assertThat(DialogueStyle.toQuotes("Він мовчав.⟦g0⟧\n— Де ключ?", "uk")).isEmpty();
    }

    // The source's narration after its last closing quote must stay outside the quotes of the rewrite.
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "\"Not now.\" I opened the door.|«Не зараз. Я відчинив двері.»|false",
                "\"Not now.\" ⟦g1⟧I left.⟦g2⟧|«Не зараз. Я пішов.»⟦g1⟧|false",
                "“Not now,” I said.|«Не зараз», — сказав я.|true",
                "\"Not now.\"|«Не зараз».|true",
                "“Not now.”⟦g0⟧ |«Не зараз».⟦g0⟧|true",
                "— Not now. I left.|«Не зараз. Я пішов.»|true",
            })
    void keepsNarrationEnd_sourceAndRewrite_comparesWhatFollowsTheLastClosingQuote(
            final String source, final String converted, final boolean expected) {
        assertThat(DialogueStyle.keepsNarrationEnd(source, converted, "uk")).isEqualTo(expected);
    }
}
