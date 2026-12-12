package ua.bookloom.api.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Contract tests for provider descriptions and their copy-with methods. */
class ProviderConfigTest {

    @Test
    void defaultTimeouts_areTenAndOneHundredEightySeconds() {
        assertThat(ProviderConfig.DEFAULT_CONNECT_TIMEOUT.toSeconds()).isEqualTo(10);
        assertThat(ProviderConfig.DEFAULT_REQUEST_TIMEOUT.toMinutes()).isEqualTo(3);
    }

    @Test
    void withBaseUrl_changesOnlyTheBaseUrl() {
        final ProviderConfig config = providerConfig();
        final URI replacement = URI.create("http://127.0.0.1:11434");

        assertThat(config.withBaseUrl(replacement))
                .isEqualTo(new ProviderConfig(
                        "local", ProviderKind.OLLAMA, replacement, Duration.ofSeconds(3), Duration.ofSeconds(40)));
    }

    @Test
    void withRequestTimeout_changesOnlyTheRequestTimeout() {
        final ProviderConfig config = providerConfig();
        final Duration replacement = Duration.ofSeconds(90);

        assertThat(config.withRequestTimeout(replacement))
                .isEqualTo(new ProviderConfig(
                        "local",
                        ProviderKind.OLLAMA,
                        URI.create("http://localhost:11434"),
                        Duration.ofSeconds(3),
                        replacement));
    }

    @Test
    void fiveArgConstructor_leavesTheNewFieldsAtTheirDefaults() {
        final ProviderConfig config = providerConfig();

        assertThat(config.displayName()).isNull();
        assertThat(config.auth()).isEqualTo(ProviderAuth.NONE);
        assertThat(config.apiKeyHeader()).isNull();
        assertThat(config.credentialRef()).isNull();
        assertThat(config.modelsPath()).isNull();
        assertThat(config.chatPath()).isNull();
        assertThat(config.headers()).isEmpty();
        assertThat(config.customModels()).isEmpty();
    }

    @Test
    void withers_carryEveryOtherField() {
        final ProviderConfig full = fullConfig()
                .withApiKeyHeader("X-Api-Key")
                .withHeaders(Map.of("Accept", "x"))
                .withCustomModels(List.of("a", "b"));

        final ProviderConfig moved =
                full.withBaseUrl(URI.create("http://other")).withRequestTimeout(Duration.ofSeconds(5));

        assertThat(moved.displayName()).isEqualTo("Mine");
        assertThat(moved.auth()).isEqualTo(ProviderAuth.API_KEY);
        assertThat(moved.apiKeyHeader()).isEqualTo("X-Api-Key");
        assertThat(moved.credentialRef()).isEqualTo("MY_KEY");
        assertThat(moved.modelsPath()).isEqualTo("/m");
        assertThat(moved.chatPath()).isEqualTo("/c");
        assertThat(moved.headers()).containsEntry("Accept", "x");
        assertThat(moved.customModels()).containsExactly("a", "b");
    }

    @Test
    void headersAndCustomModels_areDefensivelyCopied() {
        final java.util.ArrayList<String> models = new java.util.ArrayList<>(List.of("a"));
        final ProviderConfig config = providerConfig().withCustomModels(models);
        models.add("b");

        assertThat(config.customModels()).containsExactly("a");
    }

    @Test
    void effectiveEngine_choiceSet_winsOverDetected() {
        final ProviderConfig detected = providerConfig();

        assertThat(detected.effectiveEngine()).isEqualTo(ServerEngine.OLLAMA);
        assertThat(new ProviderConfig(
                                "local",
                                ProviderKind.OPENAI_COMPATIBLE,
                                URI.create("http://localhost:1234/v1"),
                                Duration.ofSeconds(3),
                                Duration.ofSeconds(40),
                                null,
                                ProviderAuth.NONE,
                                null,
                                null,
                                null,
                                null,
                                Map.of(),
                                List.of(),
                                ServerEngine.OLLAMA,
                                ServerEngine.LLAMA_CPP,
                                "1.0",
                                false)
                        .effectiveEngine())
                .isEqualTo(ServerEngine.LLAMA_CPP);
    }

    @Test
    void detectedAgain_choiceAndDeclinedOfferSet_dropsChoiceAndKeepsDeclined() {
        final ProviderConfig kept = declinedWithChoice();

        final ProviderConfig again = kept.detectedAgain(ServerEngine.OLLAMA, "0.40.11");

        assertThat(again.engine()).isEqualTo(ServerEngine.OLLAMA);
        assertThat(again.engineVersion()).isEqualTo("0.40.11");
        assertThat(again.engineChoice()).isNull();
        assertThat(again.nativeOfferDeclined()).isTrue();
        assertThat(again.effectiveEngine()).isEqualTo(ServerEngine.OLLAMA);
    }

    @Test
    void withEngine_detectedEngineOnly_keepsChoiceVersionAndDeclined() {
        final ProviderConfig kept = declinedWithChoice();

        final ProviderConfig changed = kept.withEngine(ServerEngine.LM_STUDIO);

        assertThat(changed.engine()).isEqualTo(ServerEngine.LM_STUDIO);
        assertThat(changed.engineChoice()).isEqualTo(ServerEngine.LLAMA_CPP);
        assertThat(changed.engineVersion()).isEqualTo("1.0");
        assertThat(changed.nativeOfferDeclined()).isTrue();
    }

    private static ProviderConfig declinedWithChoice() {
        return new ProviderConfig(
                "local",
                ProviderKind.OPENAI_COMPATIBLE,
                URI.create("http://localhost:11434/v1"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(40),
                null,
                ProviderAuth.NONE,
                null,
                null,
                null,
                null,
                Map.of(),
                List.of(),
                ServerEngine.GENERIC,
                ServerEngine.LLAMA_CPP,
                "1.0",
                true);
    }

    @Test
    void convenienceConstructor_kindDecidesTheDefaultEngine() {
        assertThat(providerConfig().engine()).isEqualTo(ServerEngine.OLLAMA);
        assertThat(providerConfig().withBaseUrl(URI.create("http://h/v1")).nativeOfferDeclined())
                .isFalse();
    }

    @SuppressWarnings("NullAway")
    @Test
    void nullId_isRejected() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ProviderConfig(
                        null,
                        ProviderKind.OLLAMA,
                        URI.create("http://localhost"),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(1)));
    }

    @SuppressWarnings("NullAway")
    @Test
    void nullKind_isRejected() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ProviderConfig(
                        "local", null, URI.create("http://localhost"), Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @SuppressWarnings("NullAway")
    @Test
    void nullBaseUrl_isRejected() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ProviderConfig(
                        "local", ProviderKind.OLLAMA, null, Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @SuppressWarnings("NullAway")
    @Test
    void nullConnectTimeout_isRejected() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ProviderConfig(
                        "local", ProviderKind.OLLAMA, URI.create("http://localhost"), null, Duration.ofSeconds(1)));
    }

    @SuppressWarnings("NullAway")
    @Test
    void nullRequestTimeout_isRejected() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ProviderConfig(
                        "local", ProviderKind.OLLAMA, URI.create("http://localhost"), Duration.ofSeconds(1), null));
    }

    // Every field a wither does not set, set apart from the defaults, so a wither that drops one is seen.
    private static ProviderConfig fullConfig() {
        return new ProviderConfig(
                "local",
                ProviderKind.OLLAMA,
                URI.create("http://localhost:11434"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(40),
                "Mine",
                ProviderAuth.API_KEY,
                null,
                "MY_KEY",
                "/m",
                "/c",
                Map.of(),
                List.of(),
                ServerEngine.OLLAMA,
                null,
                null,
                false);
    }

    private static ProviderConfig providerConfig() {
        return new ProviderConfig(
                "local",
                ProviderKind.OLLAMA,
                URI.create("http://localhost:11434"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(40));
    }
}
