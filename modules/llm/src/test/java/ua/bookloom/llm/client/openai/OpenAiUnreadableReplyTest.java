package ua.bookloom.llm.client.openai;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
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
import ua.bookloom.llm.http.UnreadableReply;

// IF an unreadable reply said only "could not be read", THEN the person would have to guess whether the model, the
// proxy or BookLoom failed; the reason is read from the reply's shape only, and none of its text is shown or logged.
class OpenAiUnreadableReplyTest {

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
    @CsvSource(delimiter = '|', textBlock = """
            '' | EMPTY_REPLY | empty-reply | the reply was empty
            <html><body>502 Bad Gateway private-reply-marker</body></html> | NOT_JSON | not-json \
            | the reply was not JSON — often a proxy or gateway page
            {"id":"private-reply-marker","choices":[]} | NO_CHOICES | no-choices | the reply had no answer in it
            {"choices":[{"finish_reason":"stop"}]} | NO_MESSAGE | no-message | the answer had no message
            {"choices":[{"message":{"content":null,"tool_calls":[{"id":"private-reply-marker","type":"function"}]}}]} \
            | TOOL_CALL | tool-call | the model answered with a tool call instead of text
            {"choices":[{"message":{"content":null,"refusal":"private-reply-marker"}}]} | REFUSAL | refusal \
            | the model refused the request
            {"choices":[{"message":{"content":[{"type":"text","text":"private-reply-marker"}]}}]} | UNEXPECTED_FORM \
            | unexpected-form | the text came in an unexpected form
            """)
    void chat_unreadableReply_namesWhatWasWrongWithoutTheReply(
            final String body, final FailureReason reason, final String token, final String words) {
        server.stubFor(post(urlEqualTo("/v1/chat/completions"))
                .willReturn(aResponse().withStatus(200).withBody(body)));
        final Logger logger = (Logger) LoggerFactory.getLogger(UnreadableReply.class);
        final ListAppender<ILoggingEvent> appender = attached(logger);

        try {
            final AppError error = Objects.requireNonNull(
                    client().chat("model-a", request()).result().error(), "error");

            assertThat(error.code()).isEqualTo(ErrorCode.upstream);
            assertThat(error.title()).isEqualTo("The reply could not be read");
            assertThat(error.message()).isEqualTo(START + words + HINT);
            assertThat(FailureReason.in(error.details())).contains(reason);
            assertThat(error.details()).doesNotContain(SECRET_WORDS);
            assertThat(appender.list)
                    .filteredOn(event -> event.getLevel() == Level.WARN)
                    .singleElement()
                    .satisfies(event -> assertThat(event.getFormattedMessage())
                            .contains("reason=" + token)
                            .doesNotContain(SECRET_WORDS));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private static ListAppender<ILoggingEvent> attached(final Logger logger) {
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private OpenAiCompatibleClient client() {
        final ProviderConfig config = new ProviderConfig(
                "proxy",
                ProviderKind.OPENAI_COMPATIBLE,
                URI.create(server.baseUrl() + "/v1"),
                Duration.ofSeconds(2),
                Duration.ofSeconds(2));
        return new OpenAiCompatibleClient(
                config, new HttpExchange(new HttpClients()), new LlmModule().objectMapper(), System::nanoTime);
    }

    private static ChatRequest request() {
        return new ChatRequest(List.of(new ChatMessage(ChatRole.USER, "hello")));
    }
}
