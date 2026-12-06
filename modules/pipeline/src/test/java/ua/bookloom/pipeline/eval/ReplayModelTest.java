package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.ChatRole;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.llm.TokenUsage;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.llm.pseudo.PseudoChatModel;

/** The replayed fork: arm a's recorded replies come back for the calls before Proofread, then the live model answers. */
class ReplayModelTest {

    @TempDir
    private Path workDir;

    @Test
    void replay_sameBookImportedTwice_sendsEqualRequestsThenGoesLiveAtProofread() throws IOException {
        final Path book = MiniBook.load(MiniBook.MINI_EN).writeEpub(workDir);
        final Path recorded = Files.createDirectory(workDir.resolve("a"));
        final Path forked = Files.createDirectory(workDir.resolve("b"));
        final RecordingModel recording =
                new RecordingModel(new PseudoChatModel(new ObjectMapper()), recorded.resolve("calls.jsonl"));
        runner(book, recorded).run(recording, "pseudo", prepared -> recording.proofreadListener());

        final ReplayModel replay = ReplayModel.over(new PseudoChatModel(new ObjectMapper()), recorded);
        runner(book, forked).run(replay, "pseudo");

        assertThat(replay.mismatches()).isEmpty();
        assertThat(replay.replayCount()).isPositive().isEqualTo(recording.beforeProofread());
        assertThat(replay.replayed()).isEqualTo(replay.replayCount());
        assertThat(replay.wentLive()).isTrue();
        assertThat(recording.calls()).isGreaterThan(recording.beforeProofread());
    }

    @Test
    void replay_requestDigestDiffers_failsTheCall() throws IOException {
        final Path calls = workDir.resolve("calls.jsonl");
        final ChatModel scripted =
                request -> Result.ok(new ChatResponse("reply", FinishReason.STOP, new TokenUsage(3, 4, null)));
        final RecordingModel recording = new RecordingModel(scripted, calls);
        recording.chat(request("same", CallKind.DRAFT));
        recording.proofreadStarted();

        final ReplayModel replay = ReplayModel.over(scripted, workDir);
        final Result<ChatResponse> answered = replay.chat(request("different", CallKind.DRAFT));

        assertThat(answered.isErr()).isTrue();
        assertThat(answered.error().code()).isEqualTo(ErrorCode.validation);
        assertThat(answered.error().message()).contains("replay mismatch", "0", "DRAFT");
        assertThat(replay.mismatches()).hasSize(1);
        assertThat(replay.wentLive()).isFalse();
    }

    @Test
    void replay_recordedReply_comesBackEqualWithItsUsage() throws IOException {
        final ChatResponse reply = new ChatResponse("text", FinishReason.LENGTH, new TokenUsage(3, 4, null));
        final RecordingModel recording =
                new RecordingModel(request -> Result.ok(reply), workDir.resolve("calls.jsonl"));
        recording.chat(request("same", CallKind.DRAFT));
        recording.proofreadStarted();

        final Result<ChatResponse> answered =
                ReplayModel.over(request -> Result.ok(reply), workDir).chat(request("same", CallKind.DRAFT));

        assertThat(answered.data().content()).isEqualTo("text");
        assertThat(answered.data().finishReason()).isEqualTo(FinishReason.LENGTH);
        assertThat(answered.data().usage()).isEqualTo(new TokenUsage(3, 4, null));
    }

    private static ChatRequest request(final String text, final CallKind kind) {
        return new ChatRequest(
                List.of(new ChatMessage(ChatRole.USER, text)), 0.2, null, null, null, null, null, 7, kind);
    }

    private static BookRunner runner(final Path book, final Path out) {
        return new BookRunner(new BookRunner.Options(book, out, "en", "uk", QualityDial.BALANCED, null));
    }
}
