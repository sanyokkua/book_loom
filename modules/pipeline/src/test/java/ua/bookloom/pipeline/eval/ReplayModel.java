package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.CallAttempt;
import ua.bookloom.api.llm.CallAttemptListener;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.ModelProfile;

/**
 * Answers the first calls of a run from a {@link RecordingModel}'s file and every later call from the live model: a
 * fork of the recorded run. Each replayed request must carry the digest the recording holds; a request that differs
 * gets a validation error instead of the recorded reply, and is kept in {@link #mismatches()}, so the run cannot pass
 * as a replay of something it was not.
 */
@Slf4j
final class ReplayModel implements ChatModel {

    private final ChatModel live;
    private final List<RecordedCall> recorded;
    private final int replayCount;
    private final AtomicInteger next = new AtomicInteger();
    private final AtomicInteger replayed = new AtomicInteger();
    private final List<String> mismatches = new CopyOnWriteArrayList<>();

    private ReplayModel(final ChatModel live, final List<RecordedCall> recorded, final int replayCount) {
        this.live = Objects.requireNonNull(live, "live");
        this.recorded = List.copyOf(recorded);
        this.replayCount = replayCount;
    }

    /**
     * Reads a recording and builds the fork over it.
     *
     * @param live the model that answers every call from the Proofread stage on
     * @param dir the folder holding {@code calls.jsonl} and {@code recording-meta.json}
     * @return the fork, which replays the calls before the Proofread stage
     */
    static ReplayModel over(final ChatModel live, final Path dir) {
        try {
            final List<RecordedCall> lines =
                    Files.readAllLines(dir.resolve("calls.jsonl"), StandardCharsets.UTF_8).stream()
                            .map(RecordedCall::parse)
                            .toList();
            final int before = new ObjectMapper()
                    .readTree(Files.readString(dir.resolve(RecordingModel.META)))
                    .get("beforeProofread")
                    .asInt();
            if (before < 0 || before > lines.size()) {
                throw new IllegalStateException(
                        "recording in " + dir + " has " + lines.size() + " calls and a Proofread start at " + before);
            }
            log.info("Replay over {}: {} calls recorded, {} replayed", dir, lines.size(), before);
            return new ReplayModel(live, lines, before);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The number of calls the recording gives back: those made before its Proofread stage. */
    int replayCount() {
        return replayCount;
    }

    /** The number of calls answered from the recording so far, a mismatched one not counted. */
    int replayed() {
        return replayed.get();
    }

    /** Whether a call was passed to the live model. */
    boolean wentLive() {
        return next.get() > replayCount;
    }

    /** What each mismatched request was, in order; empty when every replayed request equalled the recorded one. */
    List<String> mismatches() {
        return List.copyOf(mismatches);
    }

    @Override
    public ModelProfile profile() {
        return live.profile();
    }

    @Override
    public Result<ChatResponse> chat(final ChatRequest request) {
        return replay(request).orElseGet(() -> live.chat(request));
    }

    @Override
    public Result<ChatResponse> chat(final ChatRequest request, final CallAttemptListener attempts) {
        final Optional<Result<ChatResponse>> answer = replay(request);
        if (answer.isEmpty()) {
            return live.chat(request, attempts);
        }
        final CallAttempt only = new CallAttempt(1, 1, null, request.maxOutputTokens());
        attempts.started(only);
        final AppError error = answer.get().error();
        if (error != null) {
            attempts.failed(only, error.code());
        }
        return answer.get();
    }

    // Empty means the call is live.
    private Optional<Result<ChatResponse>> replay(final ChatRequest request) {
        final int index = next.getAndIncrement();
        if (index >= replayCount) {
            log.debug("Replay: call {} goes to the live model", index);
            return Optional.empty();
        }
        final RecordedCall call = recorded.get(index);
        final String digest = RecordedCall.digest(request);
        if (!call.digest().equals(digest)) {
            return Optional.of(mismatch(index, call, request));
        }
        replayed.incrementAndGet();
        log.debug("Replay: call {} kind={} answered from the recording", index, call.kind());
        return Optional.of(call.result());
    }

    private Result<ChatResponse> mismatch(final int index, final RecordedCall call, final ChatRequest request) {
        final String text = "replay mismatch at call " + index + ": recorded kind " + call.kind() + ", sent kind "
                + request.callKind();
        mismatches.add(text);
        log.warn("{}", text);
        return Result.err(new AppError(ErrorCode.validation, "Replay mismatch", text, null, false, null));
    }
}
