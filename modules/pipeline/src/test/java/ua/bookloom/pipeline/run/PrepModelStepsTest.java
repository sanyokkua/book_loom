package ua.bookloom.pipeline.run;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.BriefField;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.PrepareState;
import ua.bookloom.api.project.Project;
import ua.bookloom.pipeline.PrepareReplies;
import ua.bookloom.pipeline.PrepareReplies.Ask;
import ua.bookloom.pipeline.RecordingCheckpoint;
import ua.bookloom.pipeline.SequenceJobs;
import ua.bookloom.pipeline.TestBooks;

/**
 * The Prepare stage's two model steps over the real setup assistant and names pass and the in-memory stores: what each
 * outcome writes, what it marks, and when the run goes on (design D20).
 */
class PrepModelStepsTest {

    private static final JobProgress PROGRESS = new JobProgress(JobStage.PREP, 1, 1, 0, 0, 6);
    private static final RunEnd STOPPED = new RunEnd(JobState.CANCELLED, null, null);

    @TempDir
    private Path tempDir;

    private SequenceJobs.Prepared prepared;
    private final AskingModel model = new AskingModel();
    private final RecordingBoundaries boundaries = new RecordingBoundaries();
    private final List<JobEvent> events = new CopyOnWriteArrayList<>();

    @BeforeEach
    void importBook() {
        prepared = SequenceJobs.importBook(
                TestBooks.markdown(tempDir.resolve("Mill.md"), PrepareReplies.BOOK),
                BookBrief.defaults("en").withLanguages("en", "uk"));
    }

    @Test
    void brief_untouchedBrief_isSuggestedAndMarked() {
        markStored(new PrepareState(false, true));

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(model.asks()).contains(Ask.BRIEF_SUGGESTION, Ask.BRIEF_SYNTHESIS);
        assertThat(stored().brief().genre()).isEqualTo("Fantasy");
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
    }

    @Test
    void brief_genreChosenByThePerson_makesNoCall() {
        markStored(new PrepareState(false, true));
        SequenceJobs.saveBrief(prepared, SequenceJobs.storedBrief(prepared).withGenre("Memoir"));

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(model.asks()).isEmpty();
        assertThat(stored().brief().genre()).isEqualTo("Memoir");
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
    }

    // The Book Brief preselects the person the narration was read as and marks it likely; nobody chose it.
    @Test
    void brief_onlyANarratorReadFromTheNarration_isSuggested() {
        markStored(new PrepareState(false, true));
        SequenceJobs.saveBrief(
                prepared,
                SequenceJobs.storedBrief(prepared)
                        .withNarrator(new Narrator(NarratorPerson.FIRST, Gender.UNKNOWN))
                        .withLikely(Set.of(BriefField.NARRATOR)));

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(model.asks()).contains(Ask.BRIEF_SUGGESTION);
        assertThat(stored().brief().genre()).isEqualTo("Fantasy");
        assertThat(stored().brief().narrator().person()).isEqualTo(NarratorPerson.FIRST);
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
    }

    @Test
    void brief_narratorChosenByThePerson_makesNoCall() {
        markStored(new PrepareState(false, true));
        SequenceJobs.saveBrief(
                prepared,
                SequenceJobs.storedBrief(prepared).withNarrator(new Narrator(NarratorPerson.FIRST, Gender.UNKNOWN)));

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(model.asks()).isEmpty();
        assertThat(stored().brief().genre()).isNull();
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
    }

    @Test
    void names_passFinishedBefore_makesNoCall() {
        markStored(new PrepareState(true, true));

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(model.asks()).isEmpty();
    }

    // The pass writes once or not at all, so the code scan's rows are what the run translates with.
    @Test
    void names_validationError_keepsGlossaryMarksDoneAndGoesOn() {
        markStored(new PrepareState(true, false));
        final List<GlossaryEntry> scanned = codeScan();
        model.failFirst(Ask.TERM_READING, ErrorCode.validation);

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).isEmpty();
        assertThat(boundaries.routed()).isEmpty();
        assertThat(glossary()).isEqualTo(scanned);
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
    }

    // The refused write stores nothing; the separate save then records the failed step so a continue skips it.
    @Test
    void names_commitRefused_storesNothingThenMarksTheStepDoneBySeparateSaveAndGoesOn() {
        markStored(new PrepareState(true, false));
        final List<GlossaryEntry> scanned = codeScan();
        final RunStores refusing = withCheckpoint(
                RecordingCheckpoint.refusingNames(prepared.stores().checkpoint()));

        final Optional<RunEnd> end = run(refusing);
        final int asked = model.asks().size();
        run(refusing);

        assertThat(end).isEmpty();
        assertThat(asked).isPositive();
        assertThat(glossary()).isEqualTo(scanned);
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, true));
        assertThat(model.asks()).hasSize(asked);
    }

    @Test
    void brief_unreachable_isNotMarkedAndPausesTheRun() {
        markStored(new PrepareState(false, true));
        model.failEvery(ErrorCode.unreachable);
        boundaries.endOnRoutedError(STOPPED);

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).contains(STOPPED);
        assertThat(boundaries.routed()).containsExactly(ErrorCode.unreachable);
        assertThat(stored().prepare()).isEqualTo(new PrepareState(false, true));
        assertThat(stored().brief().genre()).isNull();
    }

    @Test
    void names_stopDuringTheStep_writesNothing() {
        markStored(new PrepareState(true, false));
        final List<GlossaryEntry> scanned = codeScan();
        model.failFirst(Ask.TERM_READING, ErrorCode.cancelled);
        boundaries.endOnAbortedCall(STOPPED);

        final Optional<RunEnd> end = run(prepared.stores());

        assertThat(end).contains(STOPPED);
        assertThat(glossary()).isEqualTo(scanned);
        assertThat(stored().prepare()).isEqualTo(new PrepareState(true, false));
    }

    @Test
    void names_run_sendsNoPrescanCall() {
        markStored(new PrepareState(true, false));
        codeScan();

        run(prepared.stores());

        assertThat(model.asks()).contains(Ask.TERM_READING).doesNotContain(Ask.PRESCAN);
    }

    private Optional<RunEnd> run(final RunStores stores) {
        final PrepPorts ports = SequenceJobs.prepPorts(prepared, stores);
        final Consumer<JobEvent> emit = events::add;
        return new PrepModelSteps(ports, stores.projects(), boundaries, emit)
                .run(
                        new RunRequest(prepared.projectId(), ReviewMode.UNATTENDED, null, null, null, true),
                        model,
                        () -> PROGRESS);
    }

    // The deterministic scan the run's PrepStage makes before the model steps, as it does on an empty glossary.
    private List<GlossaryEntry> codeScan() {
        final RunStores stores = prepared.stores();
        final Result<PrepStage.Prepared> scanned = PrepStage.prepare(
                stores.glossary(), prepared.projectId(), stored().brief(), prepared.document(), prepared.index());
        assertThat(Objects.requireNonNull(scanned.data(), "scan").proposed()).isPositive();
        return glossary();
    }

    private RunStores withCheckpoint(final ua.bookloom.api.persistence.CheckpointPort checkpoint) {
        final RunStores stores = prepared.stores();
        return new RunStores(
                stores.projects(),
                stores.segments(),
                checkpoint,
                stores.openProjects(),
                stores.runs(),
                stores.glossary(),
                stores.tm(),
                stores.promptFrames(),
                stores.settings());
    }

    private void markStored(final PrepareState state) {
        prepared.stores().projects().save(stored().withPrepare(state));
    }

    private Project stored() {
        return Objects.requireNonNull(
                        prepared.stores().projects().find(prepared.projectId()).data(), "stored project")
                .orElseThrow();
    }

    private List<GlossaryEntry> glossary() {
        return Objects.requireNonNull(
                prepared.stores().glossary().all(prepared.projectId()).data(), "glossary");
    }

    /** Answers as {@link PrepareReplies} does, keeps what each request asked, and fails as a test scripts it. */
    private static final class AskingModel implements ChatModel {

        private final PrepareReplies replies = PrepareReplies.forBook();
        private final List<Ask> asks = new CopyOnWriteArrayList<>();
        private @Nullable Ask failing;
        private @Nullable ErrorCode failure;
        private boolean failsEvery;

        void failFirst(final Ask ask, final ErrorCode code) {
            failing = ask;
            failure = code;
        }

        void failEvery(final ErrorCode code) {
            failsEvery = true;
            failure = code;
        }

        List<Ask> asks() {
            return List.copyOf(asks);
        }

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            final String user = request.messages().getLast().content();
            final Ask ask = Ask.of(user);
            asks.add(ask);
            if (failsEvery || ask == failing) {
                failing = null;
                return Result.err(AppError.of(
                        Objects.requireNonNull(failure, "failure"), "Scripted failure", "The scripted call failed."));
            }
            return Result.ok(new ChatResponse(replies.answer(user), FinishReason.STOP));
        }
    }

    /** Records the errors routed to it and ends the run where a test says so; otherwise the run goes on. */
    private static final class RecordingBoundaries implements RunBoundaries {

        private final List<ErrorCode> routed = new CopyOnWriteArrayList<>();
        private @Nullable RunEnd onRoutedError;
        private @Nullable RunEnd onAbortedCall;

        void endOnRoutedError(final RunEnd end) {
            onRoutedError = end;
        }

        void endOnAbortedCall(final RunEnd end) {
            onAbortedCall = end;
        }

        List<ErrorCode> routed() {
            return List.copyOf(routed);
        }

        @Override
        public Optional<RunEnd> afterDecision(final Decision decision, final JobProgress progress) {
            return Optional.empty();
        }

        @Override
        public Optional<RunEnd> afterAbortedCall(final JobProgress progress) {
            return Optional.ofNullable(onAbortedCall);
        }

        @Override
        public Optional<RunEnd> afterRoutedError(
                final AppError error, final JobProgress progress, final FailingStep step) {
            routed.add(error.code());
            return Optional.ofNullable(onRoutedError);
        }

        @Override
        public boolean takeSkipRequest() {
            return false;
        }

        @Override
        public boolean isStopRequested() {
            return false;
        }

        @Override
        public void callAnswered() {
            // No outage is tracked here.
        }
    }
}
