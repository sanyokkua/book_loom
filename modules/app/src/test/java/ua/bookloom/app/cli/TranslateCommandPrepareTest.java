package ua.bookloom.app.cli;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.google.inject.Guice;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.app.CoreModules;
import ua.bookloom.app.StartupContext;
import ua.bookloom.app.bootstrap.ReviewModeResolver;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.util.paths.AppEnvironment;
import ua.bookloom.util.paths.AppPaths;

/**
 * The command's run asks the model for the brief and the names unless {@code --code-prepare} is given, and its report
 * says how many calls each step made (translation-pipeline: "Run the Prepare steps from the command line unless told
 * not to").
 */
class TranslateCommandPrepareTest {

    private static final String BOOK = String.join(
            "\n\n",
            "I met Brann at the gate of the mill. Perhaps he had waited there all night.",
            "I gave Brann the lamp and the old map. Perhaps the road was still open.",
            "We walked with Brann along the river. Perhaps the rain would stop by noon.",
            "I asked Brann about the bridge. Perhaps he knew a safer path.",
            "At dusk I left Brann by the fire. Perhaps I should have stayed with him.",
            "I heard Brann sing in the dark. Perhaps he was not afraid at all.");
    private static final List<String> PREPARE_MARKERS = List.of(
            "Read one passage of the book",
            "Read how the book uses one name",
            "Review the name list of the translation",
            "Suggest how each listed name or term of the book is written");

    private final WireMockServer server =
            new WireMockServer(WireMockConfiguration.options().dynamicPort().bindAddress("127.0.0.1"));
    private final ObjectMapper json = new ObjectMapper();

    @TempDir
    private Path tempDir;

    @BeforeEach
    void startServer() {
        server.start();
        server.stubFor(get(urlEqualTo("/v1/models"))
                .willReturn(okJson("{\"object\":\"list\",\"data\":[{\"id\":\"qwen3\",\"object\":\"model\"}]}")));
        server.stubFor(post(urlEqualTo("/v1/chat/completions"))
                .willReturn(okJson(completion("{\"target\":\"Я зустрів Бранна.\"}"))));
    }

    @AfterEach
    void stopServer() {
        server.stop();
    }

    @Test
    void run_plain_reportsBriefAndNamesCalls() throws IOException {
        final JsonNode prepare = runAndReadPrepare(false);

        assertThat(prepare.at("/brief/calls").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(prepare.at("/names/calls").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(requestBodies()).anySatisfy(body -> assertThat(body).contains(PREPARE_MARKERS.get(0)));
    }

    @Test
    void run_codePrepare_makesNoPrepareCall() throws IOException {
        final JsonNode prepare = runAndReadPrepare(true);

        assertThat(prepare.at("/brief/calls").asInt()).isZero();
        assertThat(prepare.at("/names/calls").asInt()).isZero();
        assertThat(requestBodies())
                .noneSatisfy(body -> assertThat(PREPARE_MARKERS).anyMatch(body::contains));
    }

    private JsonNode runAndReadPrepare(boolean codePrepare) throws IOException {
        final Path source = Files.writeString(tempDir.resolve("Book.md"), BOOK + "\n");
        final Path report = tempDir.resolve("report.json");
        final List<String> arguments = new ArrayList<>(List.of(
                source.toString(),
                "--to",
                "uk",
                "--from",
                "en",
                "--provider",
                "openai-compatible",
                "--base-url",
                server.baseUrl() + "/v1",
                "--model",
                "qwen3",
                "--report",
                report.toString()));
        if (codePrepare) {
            arguments.add("--code-prepare");
        }
        run(arguments);
        return json.readTree(Files.readString(report)).get("prepare");
    }

    private List<String> requestBodies() {
        return server.findAll(postRequestedFor(urlEqualTo("/v1/chat/completions"))).stream()
                .map(LoggedRequest::getBodyAsString)
                .toList();
    }

    private void run(List<String> arguments) throws IOException {
        final Path logDir = Files.createDirectories(tempDir.resolve("test-logs"));
        final StartupContext startup = new StartupContext(
                AppPaths.of(tempDir.resolve("data"), logDir),
                AppEnvironment.DEV,
                ReviewModeResolver.resolve(name -> null, name -> null));
        Guice.createInjector(new CoreModules(startup, new InMemoryPersistenceModule()))
                .getInstance(TranslateCommand.class)
                .run(arguments, new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
    }

    private static String completion(String content) {
        return "{\"model\":\"qwen3\",\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":" + quote(content)
                + "},\"finish_reason\":\"stop\"}]}";
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
