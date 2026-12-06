package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.CallAttemptListener;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.pipeline.JobListener;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.StageStarted;

/**
 * Passes every call to the model and appends one {@link RecordedCall} line per call to a file, so a later run can
 * replay the answers ({@link ReplayModel}). The index of the first call made after the Proofread stage starts is
 * written beside the file as {@code recording-meta.json}. The run's calls are made one at a time (one inference gate),
 * so the order of the lines is the order of the run.
 */
@Slf4j
final class RecordingModel implements ChatModel {

    static final String META = "recording-meta.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ChatModel model;
    private final Path file;
    private final AtomicInteger calls = new AtomicInteger();
    private final ReentrantLock lock = new ReentrantLock();
    private volatile int beforeProofread = -1;

    RecordingModel(final ChatModel model, final Path file) {
        this.model = Objects.requireNonNull(model, "model");
        this.file = Objects.requireNonNull(file, "file");
        try {
            Files.writeString(file, "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        log.info("Recording model calls to {}", file);
    }

    /** The number of calls recorded so far. */
    int calls() {
        return calls.get();
    }

    /** The number of calls made before the Proofread stage started, or -1 while it has not. */
    int beforeProofread() {
        return beforeProofread;
    }

    /** Notes that the Proofread stage starts now: every later call is not replayed by a fork. */
    void proofreadStarted() {
        beforeProofread = calls.get();
        writeMeta();
        log.info("Recording: Proofread starts after {} calls", beforeProofread);
    }

    /** A listener that calls {@link #proofreadStarted()} when the Proofread stage starts. */
    JobListener proofreadListener() {
        return event -> {
            if (event instanceof StageStarted started && started.stage() == JobStage.PROOFREAD) {
                proofreadStarted();
            }
        };
    }

    @Override
    public ModelProfile profile() {
        return model.profile();
    }

    @Override
    public Result<ChatResponse> chat(final ChatRequest request) {
        return record(request, model.chat(request));
    }

    @Override
    public Result<ChatResponse> chat(final ChatRequest request, final CallAttemptListener attempts) {
        return record(request, model.chat(request, attempts));
    }

    private Result<ChatResponse> record(final ChatRequest request, final Result<ChatResponse> result) {
        lock.lock();
        try {
            final RecordedCall line = RecordedCall.of(calls.getAndIncrement(), request, result);
            Files.writeString(
                    file,
                    line.line() + "\n",
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
            log.debug("Recorded call {} kind={} ok={}", line.index(), line.kind(), result.isOk());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            lock.unlock();
        }
        return result;
    }

    private void writeMeta() {
        final ObjectNode meta = MAPPER.createObjectNode();
        meta.put("beforeProofread", beforeProofread);
        try {
            Files.writeString(file.resolveSibling(META), meta + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
