package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** How far a sounded-out rendering is from its term, on invented names only. */
class SoundLikenessTest {

    @ParameterizedTest(name = "{0} -> {1} is far")
    @CsvSource({"Arvelle,Гард", "Brynn,Гвардійо"})
    void isFar_renderingThatSoundsNothingLikeTheTerm_isTrue(final String term, final String rendering) {
        assertThat(SoundLikeness.isFar(term, rendering)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} is near")
    @CsvSource({
        "Arvelle,Арвель",
        "Jack,Джек",
        "Korvel,Корвел",
        "Varno City,Варно Сіті",
        "Mara Thorne,Мара Торн",
        "Brynn,Brynne"
    })
    void isFar_renderingThatSoundsLikeTheTerm_isFalse(final String term, final String rendering) {
        assertThat(SoundLikeness.isFar(term, rendering)).isFalse();
    }

    @Test
    void score_identicalLetters_isOne() {
        assertThat(SoundLikeness.score("Brynn", "brynn")).isEqualTo(1.0);
    }

    @Test
    void score_wordsOfEqualCount_aredJudgedOneByOne() {
        assertThat(SoundLikeness.score("Mara Thorne", "Гард Торн"))
                .isLessThan(SoundLikeness.score("Mara Thorne", "Мара Торн"));
    }
}
