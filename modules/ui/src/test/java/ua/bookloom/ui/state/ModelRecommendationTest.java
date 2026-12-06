package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.llm.ServerEngine;

class ModelRecommendationTest {

    private static final long GB = 1L << 30;

    @Test
    void of_thirtyTwoGb_suggestsGemma26b() {
        final ModelRecommendation rec = ModelRecommendation.of(32 * GB).orElseThrow();
        assertThat(rec.name()).isEqualTo("gemma4:26b");
        assertThat(rec.recommended()).isEqualTo("gemma4:26b-a4b");
        assertThat(rec.isLarge()).isTrue();
    }

    @Test
    void of_fortyEightGb_suggestsNothingLarger() {
        final ModelRecommendation rec = ModelRecommendation.of(48 * GB).orElseThrow();
        assertThat(rec.name()).isEqualTo("gemma4:26b");
        assertThat(rec.recommended()).doesNotContain("31b");
    }

    @ParameterizedTest
    @CsvSource({"8", "16", "23"})
    void of_sixteenGb_suggestsE4b(final long gb) {
        final ModelRecommendation rec = ModelRecommendation.of(gb * GB).orElseThrow();
        assertThat(rec.name()).isEqualTo("gemma4:e4b");
        assertThat(rec.recommended()).isEqualTo("gemma4:e4b");
        assertThat(rec.isLarge()).isFalse();
    }

    @Test
    void of_reportedJustBelowAWholeGigabyte_roundsToTheNearest() {
        final ModelRecommendation rec =
                ModelRecommendation.of(16 * GB - 300_000_000L).orElseThrow();
        assertThat(rec.gb()).isEqualTo(16);
    }

    @ParameterizedTest
    @CsvSource({"0", "-1"})
    void of_unknownMemory_isEmpty(final long bytes) {
        assertThat(ModelRecommendation.of(bytes)).isEmpty();
    }

    @Test
    void pullCommand_tag_isTextOnly() {
        assertThat(ModelRecommendation.pullCommand("gemma4:e4b")).isEqualTo("ollama pull gemma4:e4b");
    }

    // The advice is Ollama's: shown for Ollama's connection or an Ollama server, never for another engine.
    @ParameterizedTest
    @CsvSource({
        "OLLAMA, OLLAMA, true",
        "OPENAI_COMPATIBLE, OLLAMA, true",
        "OPENAI_COMPATIBLE, LM_STUDIO, false",
        "OPENAI_COMPATIBLE, GENERIC, false"
    })
    void isOllamaServer_kindAndEngine_decidesTheAdvice(
            final ProviderKind kind, final ServerEngine engine, final boolean expected) {
        assertThat(ModelRecommendation.isOllamaServer(kind, engine)).isEqualTo(expected);
    }
}
