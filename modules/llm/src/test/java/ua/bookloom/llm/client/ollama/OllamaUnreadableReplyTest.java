package ua.bookloom.llm.client.ollama;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.FailureReason;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatRole;
import ua.bookloom.api.llm.ProviderConfig;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.llm.LlmModule;
import ua.bookloom.llm.http.HttpClients;
import ua.bookloom.llm.http.HttpExchange;

// IF Ollama's unreadable reply said only "could not be read", THEN the person would have to guess what went wrong;
// the reason is read from the reply's shape, the same words as the OpenAI dialect's (Ollama has no refusal field).
class OllamaUnreadableReplyTest {

    private static final String SECRET_WORDS = "private-reply-marker";
    private static final String START = "The AI program answered, but its reply could not be read: ";
    private static final String HINT = ". Try again, or choose another model in Settings › Providers.";

    private final WireMockServer server =
            new WireMockServer(WireMockConfiguration.options().dynamicPort().bindAddress("127.0.0.1"));

    @BeforeEach
    void startServer() {
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop();
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("replies")
    void chat_unreadableReply_namesWhatWasWrongWithoutTheReply(
            final String body, final FailureReason reason, final String words) {
        server.stubFor(post(urlEqualTo("/api/chat"))
                .willReturn(aResponse().withStatus(200).withBody(body)));

        final AppError error = Objects.requireNonNull(
                client().chat("gemma4:e4b", request()).result().error(), "error");

        assertThat(error.code()).isEqualTo(ErrorCode.upstream);
        assertThat(error.message()).isEqualTo(START + words + HINT);
        assertThat(FailureReason.in(error.details())).contains(reason);
        assertThat(error.details()).doesNotContain(SECRET_WORDS);
    }

    private static Stream<Arguments> replies() {
        return Stream.of(
                arguments("", FailureReason.EMPTY_REPLY, "the reply was empty"),
                arguments(
                        "<html><body>502 Bad Gateway " + SECRET_WORDS + "</body></html>",
                        FailureReason.NOT_JSON,
                        "the reply was not JSON — often a proxy or gateway page"),
                arguments(
                        "{\"model\":\"" + SECRET_WORDS + "\",\"done\":true,\"done_reason\":\"stop\"}",
                        FailureReason.NO_CHOICES,
                        "the reply had no answer in it"),
                arguments(
                        "{\"model\":\"gemma4:e4b\",\"message\":{\"role\":\"assistant\"},\"done\":true}",
                        FailureReason.NO_MESSAGE,
                        "the answer had no message"),
                arguments(
                        "{\"model\":\"gemma4:e4b\",\"message\":{\"role\":\"assistant\",\"tool_calls\":[{\"function\":"
                                + "{\"name\":\"" + SECRET_WORDS + "\",\"arguments\":{}}}]},\"done\":true}",
                        FailureReason.TOOL_CALL,
                        "the model answered with a tool call instead of text"),
                arguments(
                        "{\"model\":\"gemma4:e4b\",\"message\":{\"role\":\"assistant\",\"content\":[\"" + SECRET_WORDS
                                + "\"]},\"done\":true}",
                        FailureReason.UNEXPECTED_FORM,
                        "the text came in an unexpected form"));
    }

    private OllamaClient client() {
        final ProviderConfig config = new ProviderConfig(
                "ollama",
                ProviderKind.OLLAMA,
                URI.create(server.baseUrl()),
                Duration.ofSeconds(2),
                Duration.ofSeconds(2));
        return new OllamaClient(config, new HttpExchange(new HttpClients()), new LlmModule().objectMapper());
    }

    private static ChatRequest request() {
        return new ChatRequest(List.of(new ChatMessage(ChatRole.USER, "hello"))).withoutReasoning();
    }
}
