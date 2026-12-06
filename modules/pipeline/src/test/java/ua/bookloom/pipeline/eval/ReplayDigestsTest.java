package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.llm.pseudo.PseudoChatModel;

/**
 * The merge measurement (design D22) replays every request made before the Proofread stage from a recording taken at
 * commit 13c0dec, by the SHA-256 of the request. The digests of the two invented mini books' requests at Max were
 * taken at that commit; a change that alters any of them would make arm B fail its replay. Delete with the merge
 * harness (task 7.6) or once arm B has run.
 */
class ReplayDigestsTest {

    @TempDir
    private Path workDir;

    @ParameterizedTest
    @CsvSource({MiniBook.MINI_EN + ",en", MiniBook.MINI_RU + ",ru"})
    void requestsBeforeProofread_maxRun_equalTheDigestsOfTheRecording(final String dataset, final String source)
            throws IOException {
        final Path book = MiniBook.load(dataset).writeEpub(workDir);
        final Path out = Files.createDirectory(workDir.resolve("out"));
        final RecordingModel recording =
                new RecordingModel(new PseudoChatModel(new ObjectMapper()), out.resolve("calls.jsonl"));

        new BookRunner(new BookRunner.Options(book, out, source, "uk", QualityDial.MAX, null))
                .run(recording, "pseudo", prepared -> recording.proofreadListener());

        final List<RecordedCall> calls = Files.readAllLines(out.resolve("calls.jsonl")).stream()
                .limit(recording.beforeProofread())
                .map(RecordedCall::parse)
                .toList();
        assertThat(recording.beforeProofread()).isPositive();
        assertThat(calls).map(RecordedCall::digest).containsExactlyElementsOf(recorded(dataset));
        // The replay covers the draft and the one repair, so a change to either request would be caught.
        assertThat(calls).map(RecordedCall::kind).contains("DRAFT", "REPAIR");
    }

    private static List<String> recorded(final String dataset) throws IOException {
        try (InputStream in = Objects.requireNonNull(
                ReplayDigestsTest.class.getResourceAsStream("/eval/replay/" + dataset + "-max.sha256"), dataset)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }
}
