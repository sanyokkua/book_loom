package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.counts;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.replies;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.llm.ModelProfile;
import ua.bookloom.api.persistence.SettingsRepository;
import ua.bookloom.api.pipeline.FlaggedSegment;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentCounts;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.Severity;
import ua.bookloom.api.settings.AppSetting;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.run.RunStores;

/** Covers where a run starts, what it refuses before any model call, and what it stores. */
class TranslationJobStartTest {

    private static final int PARAGRAPHS = 12;
    private static final int DECIDED_BEFORE_STOP = 5;

    @TempDir
    private Path tempDir;

    // Starting again at the first paragraph would repeat the five decisions the stopped run already stored.
    @Test
    void run_secondRunAfterStop_startsAtFirstPending() {
        final TestProject project = project(twelveParagraphs(), brief("en", "uk"));
        stopAfterFiveDecisions(project);
        final ScriptedChatModel second = replies(upperCased(DECIDED_BEFORE_STOP, PARAGRAPHS));

        job(project, second).run();

        assertThat(second.requests()).hasSize(PARAGRAPHS - DECIDED_BEFORE_STOP);
        assertThat(promptOf(second.requests().getFirst())).contains("<s id=\"1\">Para 5.</s>");
        assertThat(second.requests())
                .extracting(TranslationJobStartTest::promptOf)
                .noneMatch(prompt -> IntStream.range(0, DECIDED_BEFORE_STOP)
                        .anyMatch(index -> prompt.contains(">Para " + index + ".</s>")));
    }

    // Counting only this run's decisions would report 7 of the 12 segments after the second run.
    @Test
    void run_secondRunOverTwelveSegments_reportsTheWholeProject() {
        final TestProject project = project(twelveParagraphs(), brief("en", "uk"));
        stopAfterFiveDecisions(project);

        final JobReport completed = report(job(project, replies(upperCased(DECIDED_BEFORE_STOP, PARAGRAPHS)))
                .run());

        assertThat(completed)
                .extracting(JobReport::end, JobReport::segments, JobReport::accepted, JobReport::flagged)
                .containsExactly(JobState.COMPLETED, PARAGRAPHS, PARAGRAPHS, 0);
        assertThat(counts(project)).isEqualTo(new SegmentCounts(0, PARAGRAPHS, 0, 0, 0));
    }

    // Picking a flagged segment up again would send it to the model a second time and overwrite its flag.
    @Test
    void run_flaggedSegment_notPickedUpBySecondRun() {
        final Path source = TestBooks.markdown(tempDir.resolve("Book.md"), "One.\n\nTwo.");
        final TestProject project = project(source, brief("en", "uk"));
        final TranslationJobImpl first = job(
                project,
                new ScriptedChatModel()
                        .answer(TranslationJobTestSupport.cutOffReply())
                        .answer(TranslationJobTestSupport.cutOffReply()));
        first.subscribe(event -> cancelAfterFirstDecision(first, event));
        first.run();
        // the pending paragraph is drafted, then the flagged one gets its last draft, cut off the same way
        final ScriptedChatModel second = replies("TWO.")
                .answer(TranslationJobTestSupport.cutOffReply())
                .answer(TranslationJobTestSupport.cutOffReply());

        final JobReport completed = report(job(project, second).run());

        assertThat(second.requests()).hasSize(3);
        assertThat(promptOf(second.requests().getFirst())).contains("<s id=\"1\">Two.</s>");
        assertThat(stored(project, "Book.md:0").status()).isEqualTo(SegmentStatus.FLAGGED);
        assertThat(completed)
                .extracting(JobReport::segments, JobReport::accepted, JobReport::flagged)
                .containsExactly(2, 1, 1);
        assertThat(completed.flaggedSegments()).containsExactly(new FlaggedSegment("Book.md:0", ErrorCode.validation));
    }

    // The next new book offers this target, so the person who always translates into one language is not asked.
    @Test
    void run_start_storesTheTargetAsLastUsed() {
        final TestProject project = project(markdown("One."), brief("en", "uk"));

        job(project, replies("ONE.")).run();

        assertThat(project.stores()
                        .settings()
                        .get(AppSetting.LAST_TARGET_LANGUAGE)
                        .data())
                .isEqualTo(Optional.of("uk"));
    }

    // A preference that cannot be written must not cost the person a book run.
    @Test
    void run_lastTargetWriteFails_warnsAndStillStarts() {
        final TestProject base = project(markdown("One."), brief("en", "uk"));
        final RunStores s = base.stores();
        final TestProject project = new TestProject(
                base.id(),
                new RunStores(
                        s.projects(),
                        s.segments(),
                        s.checkpoint(),
                        s.openProjects(),
                        s.runs(),
                        s.glossary(),
                        s.tm(),
                        s.promptFrames(),
                        new UnwritableSettings()),
                base.documents(),
                base.deferrals());

        final JobReport completed = report(job(project, replies("ONE.")).run());

        assertThat(completed.end()).isEqualTo(JobState.COMPLETED);
    }

    /** Settings that read nothing and refuse every write. */
    private static final class UnwritableSettings implements SettingsRepository {

        private static final AppError BROKEN = AppError.of(ErrorCode.internal, "Storage failure", "unwritable");

        @Override
        public <T> Result<Optional<T>> get(final AppSetting<T> setting) {
            return Result.ok(Optional.empty());
        }

        @Override
        public <T> Result<T> put(final AppSetting<T> setting, final T value) {
            return Result.err(BROKEN);
        }

        @Override
        public Result<Map<String, String>> all() {
            return Result.ok(Map.of());
        }

        @Override
        public Result<Boolean> remove(final AppSetting<?> setting) {
            return Result.ok(false);
        }
    }

    // Reading a target language that is not a language code into a file name would let ../x leave the folder.
    @Test
    void run_pathLikeTarget_refusedWithoutCall() {
        final ScriptedChatModel model = replies("ONE.");
        final TranslationJobImpl translation = job(project(markdown("One."), brief("en", "../x")), model);

        final Result<JobReport> result = translation.run();

        assertThat(result.error()).extracting(AppError::code).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isEmpty();
    }

    // Loosening the language grammar would let one of these shapes into the output file name.
    @ParameterizedTest
    @ValueSource(strings = {"e", "engl", "en-", "en_US"})
    void run_malformedTargetLanguage_refusedWithoutCall(final String target) {
        final ScriptedChatModel model = replies("ONE.");
        final TranslationJobImpl translation = job(project(markdown("One."), brief("en", target)), model);

        final Result<JobReport> result = translation.run();

        assertThat(result.error()).extracting(AppError::code).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isEmpty();
    }

    // A brief with no target language would name the output after nothing.
    @Test
    void run_nullTargetLanguage_refusedWithoutCall() {
        final ScriptedChatModel model = replies("ONE.");

        final Result<JobReport> result =
                job(project(markdown("One."), brief("en", null)), model).run();

        assertThat(result.error()).extracting(AppError::code).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isEmpty();
    }

    // A source language the brief sets is checked like the target language.
    @Test
    void run_malformedSourceLanguage_refusedWithoutCall() {
        final ScriptedChatModel model = replies("ONE.");

        final Result<JobReport> result =
                job(project(markdown("One."), brief("../en", "uk")), model).run();

        assertThat(result.error()).extracting(AppError::code).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isEmpty();
    }

    // Starting a run for an id nothing stored would translate a book nobody imported.
    @Test
    void run_unknownProject_refusedWithoutCall() {
        final ScriptedChatModel model = replies("ONE.");
        final TestProject project = project(markdown("One."), brief("en", "uk"));

        final Result<JobReport> result = job(project, "missing", model).run();

        assertThat(result.error()).extracting(AppError::code).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isEmpty();
    }

    // Leaving the auxiliary unit out of the work and the counts keeps the run at the book's own paragraphs.
    @Test
    void run_epubWithAuxiliaryUnit_leavesItOutOfWorkAndCounts() {
        final Path source =
                TestBooks.epub(tempDir.resolve("Book.epub"), List.of(List.of("One.", "Two."), List.of("Three.")), "en");
        final TestProject project = project(source, TranslationJobTestSupport.epubBrief());
        final ScriptedChatModel model = replies("ONE.", "TWO.", "THREE.");

        final JobReport completed = report(job(project, model).run());

        assertThat(model.requests()).hasSize(3);
        assertThat(completed)
                .extracting(JobReport::end, JobReport::segments, JobReport::accepted, JobReport::flagged)
                .containsExactly(JobState.COMPLETED, 3, 3, 0);
        assertThat(stored(project, "aux:title").status()).isEqualTo(SegmentStatus.PENDING);
        assertThat(counts(project).sourceKept()).isPositive();
    }

    // Storing no reason would leave a segment flagged at once with nothing to show the reviewer or the report.
    @Test
    void run_flaggedAtOnce_storesItsReasonAsAReplyFinding() {
        final Path source = TestBooks.txt(tempDir.resolve("Book.txt"), "One.");
        final TestProject project = project(source, brief("en", "uk"));
        final ScriptedChatModel model = new ScriptedChatModel()
                .answer(Result.ok(new ChatResponse("HE OPENED", FinishReason.STOP)))
                .answer(Result.ok(new ChatResponse("HE OPENED", FinishReason.STOP)));

        final JobReport completed = report(job(project, model).run());

        final SegmentRecord record = stored(project, "Book.txt:0");
        assertThat(record.status()).isEqualTo(SegmentStatus.FLAGGED);
        assertThat(record.findings())
                .singleElement()
                .extracting(QaFinding::kind, QaFinding::severity, QaFinding::raisedBy)
                .containsExactly("validation", Severity.HIGH, "reply");
        assertThat(completed.flaggedSegments()).containsExactly(new FlaggedSegment("Book.txt:0", ErrorCode.validation));
    }

    // A small model's proofread costs a quarter of the run for about 1 % of changed text, so it starts at Fast; the
    // INFO line is RunStartLogTest's.
    @Test
    void run_dialByModelOnSmallTier_startsAtFast() {
        final TestProject project = project(markdown("One."), byModel());

        job(project, replies("ONE.").withTier(ModelProfile.Tier.SMALL)).run();

        assertThat(storedBrief(project))
                .extracting(BookBrief::dial, BookBrief::dialByModel)
                .containsExactly(QualityDial.FAST, true);
    }

    @Test
    void run_dialByModelOnLargeTier_startsAtBalanced() {
        final TestProject project = project(markdown("One."), byModel().withDialByModel(QualityDial.FAST));

        job(project, replies("ONE.").withTier(ModelProfile.Tier.LARGE)).run();

        assertThat(storedBrief(project).dial()).isEqualTo(QualityDial.BALANCED);
    }

    // The person's own choice always wins, whatever the model.
    @Test
    void run_dialChosenByThePerson_isKept() {
        final TestProject project = project(markdown("One."), brief("en", "uk", QualityDial.MAX));

        job(project, replies("ONE.").withTier(ModelProfile.Tier.SMALL)).run();

        assertThat(storedBrief(project))
                .extracting(BookBrief::dial, BookBrief::dialByModel)
                .containsExactly(QualityDial.MAX, false);
    }

    // Once a paragraph is decided the quality is not changed by the app, even on another model.
    @Test
    void run_continuedWithDecidedSegments_keepsItsDial() {
        final TestProject project = project(twelveParagraphs(), byModel());
        stopAfterFiveDecisions(project);
        assertThat(storedBrief(project).dial()).isEqualTo(QualityDial.FAST);

        job(project, replies(upperCased(DECIDED_BEFORE_STOP, PARAGRAPHS)).withTier(ModelProfile.Tier.LARGE))
                .run();

        assertThat(storedBrief(project).dial()).isEqualTo(QualityDial.FAST);
    }

    // The settings are built from the resolved dial: a Balanced draft would get a repair call, a Fast one gets none.
    @Test
    void run_dialByModelOnSmallTier_firstDraftRunsWithTheFastSettings() {
        final String reply = "Відчинив";
        final ScriptedChatModel model = replies(reply, reply, reply).withTier(ModelProfile.Tier.SMALL);
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("Book.md"), "He opened the *old* door."), byModel());

        job(project, model).run();

        assertThat(ChunkRunFixtures.formats(model)).containsOnly(ChunkRunFixtures.DRAFT);
    }

    private static BookBrief byModel() {
        return brief("en", "uk", QualityDial.BALANCED).withDialByModel(QualityDial.BALANCED);
    }

    private static BookBrief storedBrief(final TestProject project) {
        final Optional<Project> found = Objects.requireNonNull(
                project.stores().projects().find(project.id()).data());
        return found.orElseThrow().brief();
    }

    private void stopAfterFiveDecisions(final TestProject project) {
        final TranslationJobImpl first = job(project, replies(upperCased(0, DECIDED_BEFORE_STOP)));
        first.subscribe(event -> cancelAfterDecisions(first, event, DECIDED_BEFORE_STOP));
        assertThat(report(first.run()).end()).isEqualTo(JobState.CANCELLED);
        assertThat(counts(project)).isEqualTo(new SegmentCounts(PARAGRAPHS - DECIDED_BEFORE_STOP, 5, 0, 0, 0));
    }

    private Path twelveParagraphs() {
        final String content = IntStream.range(0, PARAGRAPHS)
                .mapToObj(index -> "Para " + index + ".")
                .collect(Collectors.joining("\n\n"));
        return markdown(content);
    }

    private Path markdown(final String content) {
        return TestBooks.markdown(tempDir.resolve("Book.md"), content);
    }

    private static String[] upperCased(final int from, final int to) {
        return IntStream.range(from, to)
                .mapToObj(index -> "PARA " + index + ".")
                .toArray(String[]::new);
    }

    private static String promptOf(final ChatRequest request) {
        return request.messages().stream().map(ChatMessage::content).collect(Collectors.joining("\n"));
    }

    private static void cancelAfterFirstDecision(final TranslationJobImpl translation, final Object event) {
        cancelAfterDecisions(translation, event, 1);
    }

    private static void cancelAfterDecisions(
            final TranslationJobImpl translation, final Object event, final int count) {
        if (event instanceof SegmentDecided decided
                && decided.progress().accepted() + decided.progress().flagged() == count) {
            translation.cancel();
        }
    }
}
