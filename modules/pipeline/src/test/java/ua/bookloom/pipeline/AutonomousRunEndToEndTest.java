package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.await;
import static ua.bookloom.pipeline.TranslationJobTestSupport.executor;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.SegmentStarted;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.pipeline.StepChanged;
import ua.bookloom.api.pipeline.TranslationJob;
import ua.bookloom.api.project.BriefField;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NarratorPerson;
import ua.bookloom.api.project.PrepareState;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.Register;
import ua.bookloom.pipeline.PrepareReplies.Ask;

/**
 * The group's acceptance at the HTTP seam: a new project whose brief holds only its two languages, an empty glossary
 * and one run that prepares with the model. The run suggests the brief and prepares the names in its Prepare stage,
 * then translates with what that stage stored, which the first draft request shows.
 */
class AutonomousRunEndToEndTest {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final List<CallKind> BRIEF_KINDS =
            List.of(CallKind.BOOK_KNOWLEDGE, CallKind.BRIEF_SUGGESTION, CallKind.BRIEF_SYNTHESIS);
    private static final List<CallKind> NAMES_KINDS =
            List.of(CallKind.REVIEW_TERMS, CallKind.TERM_READING, CallKind.NAME_KNOWLEDGE, CallKind.SUGGEST_TARGETS);
    private static final String CASUAL_LINE = "Register: casual and conversational";
    private static final String FIRST_PERSON_LINE = "Narrator: first person";

    @TempDir
    private Path tempDir;

    /** What the run left: its report, its events, every request body, the stored project and the glossary. */
    private record Ran(
            JobReport report,
            List<JobEvent> events,
            List<String> bodies,
            Project project,
            List<GlossaryEntry> glossaryAtFirstDraft) {

        List<CallKind> startedKinds() {
            return events.stream()
                    .filter(ModelCallStarted.class::isInstance)
                    .map(ModelCallStarted.class::cast)
                    .filter(started -> started.attempt() == 1)
                    .map(ModelCallStarted::kind)
                    .toList();
        }

        int firstIndexOf(final Predicate<JobEvent> event) {
            return IntStream.range(0, events.size())
                    .filter(index -> event.test(events.get(index)))
                    .findFirst()
                    .orElse(-1);
        }

        String firstDraftSystem() {
            return bodies.stream()
                    .filter(body -> Ask.of(PrepareReplies.lastMessage(body)) == Ask.DRAFT)
                    .map(PrepareReplies::firstMessage)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no draft request was sent"));
        }

        List<String> namesBodies() {
            return bodies.stream()
                    .filter(body -> NAMES_KINDS.contains(
                            Ask.of(PrepareReplies.lastMessage(body)).kind()))
                    .toList();
        }
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_newProjectWithDefaults_suggestsBriefAndPreparesNamesBeforeTheFirstDraft(final ProviderKind kind) {
        final Ran ran = run(kind);

        assertThat(phases(ran.startedKinds())).startsWith("brief", "names", "draft");
        assertThat(ran.project().brief().genre()).isEqualTo("Fantasy");
        // The fields no passage shows stay the model's guess and are marked likely, by the Book Brief's own Apply rule.
        assertThat(ran.project().brief().likely()).containsExactlyInAnyOrder(BriefField.VOICE_ERA, BriefField.NARRATOR);
        assertThat(ran.project().prepare()).isEqualTo(new PrepareState(true, true));
        assertThat(ran.glossaryAtFirstDraft())
                .filteredOn(entry -> entry.term().equals("Brann"))
                .singleElement()
                .satisfies(entry -> assertThat(entry.target()).isEqualTo(PrepareReplies.BRANN_TARGET));
        final int prep = ran.firstIndexOf(
                event -> event instanceof StageStarted(var stage, var progress) && stage == JobStage.PREP);
        final int firstStep = ran.firstIndexOf(StepChanged.class::isInstance);
        final int firstSegment = ran.firstIndexOf(SegmentStarted.class::isInstance);
        assertThat(prep).isNotNegative().isLessThan(firstStep);
        assertThat(firstStep).isLessThan(firstSegment);
    }

    // The brief read at Start held the neutral register and no narrator; the first draft carries what Prepare wrote.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_suggestedRegisterAndNarrator_areInTheFirstDraftRequest(final ProviderKind kind) {
        final Ran ran = run(kind);

        assertThat(ran.project().brief().register()).isEqualTo(Register.CASUAL);
        assertThat(ran.project().brief().narrator().person()).isEqualTo(NarratorPerson.FIRST);
        assertThat(ran.firstDraftSystem()).contains(CASUAL_LINE, FIRST_PERSON_LINE);
    }

    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_codeScanProposesAWordThatIsNoName_modelRemovesItBeforeTheFirstDraft(final ProviderKind kind) {
        final Ran ran = run(kind);

        assertThat(ran.namesBodies()).anyMatch(body -> body.contains("Perhaps"));
        assertThat(ran.glossaryAtFirstDraft())
                .extracting(GlossaryEntry::term)
                .contains("Brann")
                .doesNotContain("Perhaps");
    }

    private Ran run(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            final WholeBookRun.Project project = WholeBookRun.autonomousProject(
                    TestBooks.markdown(tempDir.resolve("Mill.md"), PrepareReplies.BOOK), "en", "uk");
            final GlossaryRepository glossary = project.injector().getInstance(GlossaryRepository.class);
            final AtomicReference<List<GlossaryEntry>> atFirstDraft = new AtomicReference<>();
            final PrepareReplies replies = PrepareReplies.forBook();
            provider.stubResponder(body -> {
                keepAtFirstDraft(body, () -> WholeBookRun.dataOf(glossary.all(project.id())), atFirstDraft);
                return replies.answerBody(body);
            });
            final TranslationJob job =
                    project.preparingJob(new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1));
            final List<JobEvent> events = new CopyOnWriteArrayList<>();
            job.subscribe(events::add);

            final JobReport ended = report(await(executor().submit(job::run)));

            final Project stored = WholeBookRun.dataOf(project.injector()
                            .getInstance(ProjectRepository.class)
                            .find(project.id()))
                    .orElseThrow();
            return new Ran(
                    ended,
                    List.copyOf(events),
                    provider.chatBodies(),
                    stored,
                    Objects.requireNonNullElse(atFirstDraft.get(), List.of()));
        }
    }

    // The glossary is read when the first draft request reaches the provider, which is when the draft is sent.
    private static void keepAtFirstDraft(
            final String body,
            final java.util.function.Supplier<List<GlossaryEntry>> glossary,
            final AtomicReference<List<GlossaryEntry>> atFirstDraft) {
        if (Ask.of(PrepareReplies.lastMessage(body)) == Ask.DRAFT && atFirstDraft.get() == null) {
            atFirstDraft.set(glossary.get());
        }
    }

    // The phases the calls went through in order, a run of calls of one phase counted once.
    private static List<String> phases(final List<CallKind> kinds) {
        final List<String> phases = new ArrayList<>();
        kinds.stream().map(AutonomousRunEndToEndTest::phaseOf).forEach(phase -> {
            if (phases.isEmpty() || !phases.getLast().equals(phase)) {
                phases.add(phase);
            }
        });
        return phases;
    }

    private static String phaseOf(final CallKind kind) {
        if (BRIEF_KINDS.contains(kind)) {
            return "brief";
        }
        return NAMES_KINDS.contains(kind) ? "names" : kind == CallKind.DRAFT ? "draft" : kind.name();
    }
}
