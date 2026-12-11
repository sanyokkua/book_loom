package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.replies;
import static ua.bookloom.pipeline.TranslationJobTestSupport.targetReply;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.CallSnapshot;
import ua.bookloom.api.pipeline.CallSnapshotUpdated;
import ua.bookloom.api.pipeline.CallState;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.project.BookBrief;

/** The job tells its listeners when a request is really sent to the model, so a screen can say the model is slow. */
class TranslationJobModelCallEventTest {

    /** What one segment drafted and accepted on its first call announces, in order. */
    private static final List<String> ONE_SEGMENT = List.of(
            "SegmentStarted",
            "StepChanged",
            "ContextAssembled",
            "ModelCallStarted",
            "CallSnapshotUpdated",
            "ModelCallFinished",
            "CallSnapshotUpdated",
            "CallSnapshotUpdated",
            "SegmentDrafted",
            "StepChanged",
            "SegmentDecided",
            "CallSnapshotUpdated");

    @TempDir
    private Path tempDir;

    // Emitting per segment instead of per call, or after the decision, would hide a slow first call.
    @Test
    void run_twoSegments_emitsOneModelCallStartedBeforeEachDecision() {
        final TranslationJobImpl translation =
                job(TestBooks.markdown(tempDir.resolve("Book.md"), "One.\n\nTwo."), replies("ONE.", "TWO."));
        final List<JobEvent> events = new ArrayList<>();
        translation.subscribe(events::add);

        translation.run();

        assertThat(events)
                .extracting(event -> event.getClass().getSimpleName())
                .containsExactlyElementsOf(Stream.of(
                                // The chunk's drafts.
                                List.of("StageStarted", "StageStarted", "StepsPlanned"),
                                ONE_SEGMENT,
                                ONE_SEGMENT,
                                // The Proofread stage, before the run finishes.
                                List.of("StageStarted", "Finished"))
                        .flatMap(List::stream)
                        .toList());
        assertThat(events)
                .filteredOn(ModelCallStarted.class::isInstance)
                .extracting(event -> ((ModelCallStarted) event).segmentId())
                .containsExactly("Book.md:0", "Book.md:1");
    }

    // The old announcement named DRAFT for a repair too, so a screen could not say what the model was doing.
    @Test
    void run_structuralRepair_announcesDraftThenStructuralRepairForTheSameSegment() {
        final ScriptedChatModel model = new ScriptedChatModel()
                .answer(Result.ok(new ChatResponse("{\"segments\":", FinishReason.STOP)))
                .answer(Result.ok(new ChatResponse(targetReply("ONE."), FinishReason.STOP)));
        final TranslationJobImpl translation = job(TestBooks.markdown(tempDir.resolve("Book.md"), "One."), model);
        final List<JobEvent> events = new ArrayList<>();
        translation.subscribe(events::add);

        translation.run();

        assertThat(events)
                .filteredOn(ModelCallStarted.class::isInstance)
                .map(event -> ((ModelCallStarted) event).segmentId() + " " + ((ModelCallStarted) event).kind())
                .containsExactly("Book.md:0 DRAFT", "Book.md:0 STRUCTURAL_REPAIR");
    }

    // IF each step numbered its calls from one, THEN the screen would hold two different "Call 6" and drop one of them.
    @Test
    void run_briefNamesThenDraft_callIdsRiseAcrossThePrepareSteps() {
        final SequenceJobs.Prepared prepared = SequenceJobs.importBook(
                TestBooks.markdown(tempDir.resolve("Mill.md"), PrepareReplies.BOOK),
                BookBrief.defaults("en").withLanguages("en", "uk"));
        final PrepareReplies replies = PrepareReplies.forBook();
        final ChatModel model = request -> Result.ok(
                new ChatResponse(replies.answer(request.messages().getLast().content()), FinishReason.STOP));
        final List<JobEvent> events = new CopyOnWriteArrayList<>();

        SequenceJobs.runPreparing(prepared, model, ReviewMode.UNATTENDED, null, events::add);

        final List<CallSnapshot> opened = events.stream()
                .filter(CallSnapshotUpdated.class::isInstance)
                .map(event -> ((CallSnapshotUpdated) event).snapshot())
                .filter(snapshot -> snapshot.state() == CallState.WAITING && snapshot.attempt() == 1)
                .toList();
        assertThat(opened)
                .extracting(CallSnapshot::kind)
                .contains(CallKind.BRIEF_SYNTHESIS, CallKind.TERM_READING, CallKind.DRAFT);
        assertThat(opened)
                .extracting(CallSnapshot::callId)
                .containsExactlyElementsOf(
                        LongStream.rangeClosed(1, opened.size()).boxed().toList());
    }
}
