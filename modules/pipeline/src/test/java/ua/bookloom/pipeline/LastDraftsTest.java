package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.ChunkRunFixtures.DRAFT;
import static ua.bookloom.pipeline.ChunkRunFixtures.S0;
import static ua.bookloom.pipeline.ChunkRunFixtures.S1;
import static ua.bookloom.pipeline.ChunkRunFixtures.S2;
import static ua.bookloom.pipeline.ChunkRunFixtures.T0;
import static ua.bookloom.pipeline.ChunkRunFixtures.T1;
import static ua.bookloom.pipeline.ChunkRunFixtures.T2;
import static ua.bookloom.pipeline.ChunkRunFixtures.formats;
import static ua.bookloom.pipeline.ChunkRunFixtures.shown;
import static ua.bookloom.pipeline.ChunkRunFixtures.userMessage;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.replies;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.RunRecord;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.export.RefusedReplies;
import ua.bookloom.pipeline.prompt.ChatRequests;

/** The last draft of a segment that ended FLAGGED with no translation, seen through a whole run at the Fast dial. */
class LastDraftsTest {

    private static final String REFUSAL = "I'm sorry, but I can't translate this text.";
    private static final String TWO_SENTENCES = "She closed the window. Then she sat down.";
    private static final String ONE_SENTENCE_LOST = "Вона зачинила вікно і сіла.";
    private static final String OLD_REFUSED_REPLY = "Стара відмова.";
    private static final String BOOK = "Book.md";
    private static final String FIRST = "Book.md:0";
    private static final String PERSONS_EDIT = "Моя правка.";

    @TempDir
    private Path tempDir;

    private TestProject threeParagraphs() {
        return project(ChunkRunFixtures.threeParagraphs(tempDir), brief("en", "uk"));
    }

    // The first and the third paragraph are refused; the second one is translated and gets no second draft.
    @Test
    void run_twoCandidates_draftsEachOnceInReadingOrder() {
        final ScriptedChatModel model = replies(REFUSAL, T1, REFUSAL, T0, T2);
        final TestProject project = threeParagraphs();

        final JobReport ended = report(job(project, model).run());

        assertThat(formats(model)).containsExactly(DRAFT, DRAFT, DRAFT, DRAFT, DRAFT);
        assertThat(userMessage(model.requests().get(3))).contains(shown(S0));
        assertThat(userMessage(model.requests().get(4))).contains(shown(S2));
        assertThat(ended.flagged()).isZero();
        assertThat(stored(project, "Book.md:0"))
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget, SegmentRecord::path)
                .containsExactly(SegmentStatus.ACCEPTED, T0, SegmentPath.LAST_DRAFT);
        assertThat(stored(project, "Book.md:1").path()).isEqualTo(SegmentPath.DRAFT);
        assertThat(stored(project, "Book.md:2").path()).isEqualTo(SegmentPath.LAST_DRAFT);
    }

    // The retry seed was already used on the same request by the cut-off retry and the example-copy re-ask.
    @Test
    void run_candidate_isSentWithTheLastDraftSeedAndNotTheRetrySeed() {
        final ScriptedChatModel model = replies(REFUSAL, T0);
        final TestProject project = project(TestBooks.markdown(tempDir.resolve("One.md"), S0), brief("en", "uk"));

        report(job(project, model).run());

        final List<Integer> seeds =
                model.requests().stream().map(ChatRequest::seed).toList();
        assertThat(seeds.get(1)).isEqualTo(ChatRequests.LAST_DRAFT_SEED).isNotEqualTo(ChatRequests.RETRY_SEED);
        assertThat((Object) seeds.get(0)).isNotEqualTo(ChatRequests.LAST_DRAFT_SEED);
    }

    // The person's own text for a segment is never replaced by a draft.
    @Test
    void run_editedSegment_isNotDrafted() {
        final ScriptedChatModel model = replies(T1);
        final TestProject project = threeParagraphs();
        flagWithNoTranslation(project, "Book.md:0");
        flagWithNoTranslation(project, "Book.md:1");
        flagWithNoTranslation(project, "Book.md:2");
        project.stores()
                .segments()
                .update(project.id(), "Book.md:0", record -> record.withUserTarget("Моя правка.", "Моя правка."));
        project.stores().segments().update(project.id(), "Book.md:2", record -> record.withReviewed(true));

        report(job(project, model).run());

        assertThat(model.requests()).hasSize(1);
        assertThat(userMessage(model.requests().getFirst())).contains(shown(S1));
        assertThat(stored(project, "Book.md:0").path()).isEqualTo(SegmentPath.DRAFT);
        assertThat(stored(project, "Book.md:2").path()).isEqualTo(SegmentPath.DRAFT);
    }

    // A stop between two last drafts stores the first and leaves the second as a candidate for the next run.
    @Test
    void run_stopAfterFirst_keepsTheSecondAsCandidate() {
        final ScriptedChatModel firstRun = replies(T0);
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve(BOOK), S0 + "\n\n" + S1), brief("en", "uk"));
        flagWithNoTranslation(project, "Book.md:0");
        flagWithNoTranslation(project, "Book.md:1");
        final TranslationJobImpl stopping = job(project, firstRun);
        stopping.subscribe(event -> {
            if (event instanceof SegmentDecided decided
                    && decided.detail() != null
                    && Objects.requireNonNull(decided.detail()).path() == SegmentPath.LAST_DRAFT) {
                stopping.cancel();
            }
        });

        final JobReport stopped = report(stopping.run());

        assertThat(stopped.end()).isEqualTo(JobState.CANCELLED);
        assertThat(firstRun.requests()).hasSize(1);
        assertThat(stored(project, "Book.md:0").path()).isEqualTo(SegmentPath.LAST_DRAFT);
        assertThat(stored(project, "Book.md:1"))
                .extracting(SegmentRecord::status, SegmentRecord::path)
                .containsExactly(SegmentStatus.FLAGGED, SegmentPath.DRAFT);
        final ScriptedChatModel secondRun = replies(T1);

        report(job(project, secondRun).run());

        assertThat(secondRun.requests()).hasSize(1);
        assertThat(userMessage(secondRun.requests().getFirst())).contains(shown(S1));
        assertThat(stored(project, "Book.md:1").path()).isEqualTo(SegmentPath.LAST_DRAFT);
    }

    // A draft that lost a sentence is still a translation, so it is kept and the segment stays flagged for review.
    @Test
    void run_refusedDraftThatIsATranslation_keepsItAsMachineTargetAndStaysFlagged() {
        final ScriptedChatModel model = replies("Вона зачинила вікно.", ONE_SENTENCE_LOST);
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve(BOOK), TWO_SENTENCES), brief("en", "uk"));

        final JobReport ended = report(job(project, model).run());

        assertThat(ended.flagged()).isEqualTo(1);
        final SegmentRecord record = stored(project, "Book.md:0");
        assertThat(record)
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget, SegmentRecord::path)
                .containsExactly(SegmentStatus.FLAGGED, ONE_SENTENCE_LOST, SegmentPath.LAST_DRAFT);
        assertThat(record.findings()).extracting(QaFinding::raisedBy).contains("sentence-count");
    }

    // A last draft that gives nothing readable must not take away the refused reply an earlier decision kept.
    @Test
    void run_lastDraftWithNoReadableReply_keepsTheEarlierRefusedReply() {
        final ScriptedChatModel model = replies("", "  ");
        final TestProject project = project(TestBooks.markdown(tempDir.resolve(BOOK), S0), brief("en", "uk"));
        flagWithNoTranslation(project, "Book.md:0");
        project.stores()
                .segments()
                .update(project.id(), "Book.md:0", record -> record.withRejectedTarget(OLD_REFUSED_REPLY));

        report(job(project, model).run());

        final SegmentRecord record = stored(project, "Book.md:0");
        assertThat(record.path()).isEqualTo(SegmentPath.LAST_DRAFT);
        assertThat(record.machineTarget()).isNull();
        assertThat(record.rejectedTarget()).isEqualTo(OLD_REFUSED_REPLY);
    }

    // IF the last draft were stored over the record read before its call, THEN an edit the person saved while the run
    // waited on that call would be lost.
    @Test
    void run_personEditsWhileTheLastDraftIsOut_keepsThePersonsText() {
        final TestProject project = project(TestBooks.markdown(tempDir.resolve(BOOK), S0), brief("en", "uk"));
        final ScriptedChatModel model = replies(REFUSAL).answerAfter(() -> edit(project), ChunkRunFixtures.target(T0));

        report(job(project, model).run());

        assertThat(model.requests()).hasSize(2);
        assertThat(stored(project, FIRST))
                .extracting(SegmentRecord::userTarget, SegmentRecord::machineTarget, SegmentRecord::path)
                .containsExactly(PERSONS_EDIT, null, SegmentPath.DRAFT);
    }

    // IF a last draft that is no translation replaced a refused reply export writes, THEN the paragraph would be
    // exported in the source language.
    @Test
    void run_lastDraftEchoesTheSource_keepsTheEarlierRefusedReplyExportWrites() {
        final ScriptedChatModel model = replies(S0, S0);
        final TestProject project = project(TestBooks.markdown(tempDir.resolve(BOOK), S0), brief("en", "uk"));
        flagWithNoTranslation(project, FIRST);
        project.stores().segments().update(project.id(), FIRST, record -> record.withRejectedTarget(T0));

        report(job(project, model).run());

        final SegmentRecord record = stored(project, FIRST);
        assertThat(record)
                .extracting(SegmentRecord::path, SegmentRecord::machineTarget, SegmentRecord::rejectedTarget)
                .containsExactly(SegmentPath.LAST_DRAFT, null, T0);
        assertThat(writtenByExport(project, record)).isPresent();
    }

    // IF the last draft were counted as a decision of its own, THEN the run's accepted and flagged would add up to
    // more segments than the book has.
    @Test
    void run_twoCandidatesOneAccepted_countsEachSegmentOnce() {
        final ScriptedChatModel model = replies(REFUSAL, T1, REFUSAL, T0, REFUSAL);
        final TestProject project = threeParagraphs();

        report(job(project, model).run());

        final Optional<RunRecord> run = Objects.requireNonNull(
                project.stores().runs().latest(project.id()).data(), "run");
        assertThat(run)
                .get()
                .extracting(RunRecord::accepted, RunRecord::flagged)
                .containsExactly(2, 1);
    }

    private static void edit(final TestProject project) {
        project.stores()
                .segments()
                .update(project.id(), FIRST, record -> record.withUserTarget(PERSONS_EDIT, PERSONS_EDIT));
    }

    private static Optional<String> writtenByExport(final TestProject project, final SegmentRecord record) {
        final Document opened =
                Objects.requireNonNull(project.stores().openProjects().get(project.id()), "opened");
        final Segment segment = opened.units().getFirst().segments().getFirst();
        return RefusedReplies.written(
                segment,
                record.rejectedTarget(),
                (shown, masked) -> project.documents().unmask(opened.format(), shown, masked),
                "en",
                "uk");
    }

    private static void flagWithNoTranslation(final TestProject project, final String segmentId) {
        project.stores().segments().update(project.id(), segmentId, record -> record.withStatus(SegmentStatus.FLAGGED));
    }
}
