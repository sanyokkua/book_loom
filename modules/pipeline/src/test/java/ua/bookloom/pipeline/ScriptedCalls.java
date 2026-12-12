package ua.bookloom.pipeline;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.pipeline.prompt.CallDescriptor;
import ua.bookloom.pipeline.prompt.ModelCalls;

/**
 * A call seam in front of production code that answers its first calls with scripted replies, passes a set number of
 * the calls after them to another seam (a real model in an eval), and answers every later call {@code cancelled}, so
 * a test or an eval drives a run's own draft, repair and batch code and reads back what was sent and answered.
 */
public final class ScriptedCalls implements ModelCalls {

    private final Deque<Result<ChatResponse>> scripted;
    private final @Nullable ModelCalls through;
    private final List<ChatRequest> requests = new ArrayList<>();
    private final List<Result<ChatResponse>> forwarded = new ArrayList<>();
    private int forwardLeft;

    private ScriptedCalls(final List<String> scripted, final @Nullable ModelCalls through, final int forwardLeft) {
        this.scripted = new ArrayDeque<>(scripted.stream()
                .map(content -> Result.ok(new ChatResponse(content, FinishReason.STOP)))
                .toList());
        this.through = through;
        this.forwardLeft = forwardLeft;
    }

    /** A seam that answers its calls with these replies in turn and every later call {@code cancelled}. */
    public static ScriptedCalls answering(final String... replies) {
        return new ScriptedCalls(List.of(replies), null, 0);
    }

    /** A seam that answers with {@code scripted} first, then passes {@code forward} calls to {@code through}. */
    public static ScriptedCalls before(final ModelCalls through, final int forward, final String... scripted) {
        return new ScriptedCalls(List.of(scripted), Objects.requireNonNull(through, "through"), forward);
    }

    @Override
    public Result<ChatResponse> call(final CallKind kind, final @Nullable String segmentId, final ChatRequest request) {
        return answer(request, () -> Objects.requireNonNull(through).call(kind, segmentId, request));
    }

    @Override
    public Result<ChatResponse> callAbout(
            final CallKind kind, final List<String> segmentIds, final ChatRequest request) {
        return answer(request, () -> Objects.requireNonNull(through).callAbout(kind, segmentIds, request));
    }

    @Override
    public Result<ChatResponse> callAbout(
            final CallKind kind,
            final List<String> segmentIds,
            final ChatRequest request,
            final CallDescriptor descriptor) {
        return answer(request, () -> Objects.requireNonNull(through).callAbout(kind, segmentIds, request, descriptor));
    }

    private Result<ChatResponse> answer(final ChatRequest request, final Supplier<Result<ChatResponse>> pass) {
        requests.add(request);
        if (!scripted.isEmpty()) {
            return scripted.poll();
        }
        if (through != null && forwardLeft > 0) {
            forwardLeft--;
            final Result<ChatResponse> reply = pass.get();
            forwarded.add(reply);
            return reply;
        }
        return Result.err(AppError.of(ErrorCode.cancelled, "Stopped", "the scripted calls are used up"));
    }

    /** Every request the code sent, in order, scripted and passed on alike. */
    public List<ChatRequest> requests() {
        return List.copyOf(requests);
    }

    /** The replies of the calls passed on, in order. */
    public List<Result<ChatResponse>> forwarded() {
        return List.copyOf(forwarded);
    }
}
