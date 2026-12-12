package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static ua.bookloom.pipeline.ChunkRunFixtures.DOOR_ECHO;
import static ua.bookloom.pipeline.ChunkRunFixtures.DOOR_TARGET;
import static ua.bookloom.pipeline.ChunkRunFixtures.DRAFT;
import static ua.bookloom.pipeline.ChunkRunFixtures.PROOFREAD;
import static ua.bookloom.pipeline.ChunkRunFixtures.REPAIR;
import static ua.bookloom.pipeline.ChunkRunFixtures.formats;
import static ua.bookloom.pipeline.ChunkRunFixtures.shown;
import static ua.bookloom.pipeline.ChunkRunFixtures.userMessage;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.replies;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.llm.FinishReason;
import ua.bookloom.api.pipeline.FlaggedSegment;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.project.AlsoTranslate;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.FootnotePolicy;
import ua.bookloom.api.project.ForeignPassagePolicy;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.Register;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.Severity;
import ua.bookloom.api.project.UnitPolicy;
import ua.bookloom.llm.pseudo.PseudoChatModel;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;

/** The reply precedence of design D3 and the acceptance rule of D8, seen through a whole run. */
class TranslationJobQualityTest {

    // Both tokens missing and one word left: the pair cannot hold it and leave text outside, so no repair passes.
    private static final String MISSING_TOKEN = "ВІДЧИНИВ";

    @TempDir
    private Path tempDir;

    @Test
    void run_missingTokenFast_flagsAfterTwoCalls() {
        final ScriptedChatModel model = replies(MISSING_TOKEN, MISSING_TOKEN, "Вона пішла.", MISSING_TOKEN);
        final TestProject project = project(
                TestBooks.markdown(tempDir.resolve("Book.md"), "He opened the *old* door.\n\nShe left."),
                brief("en", "uk"));

        report(job(project, model).run());

        // Fast's one retry of lost marks is the plain draft again, naming no defect; the last draft makes none.
        assertThat(formats(model)).containsExactly(DRAFT, DRAFT, DRAFT, DRAFT);
        assertThat(userMessage(model.requests().get(1)))
                .contains("<s id=\"1\">He opened the ⟦g0⟧old⟦g1⟧ door.</s>")
                .doesNotContain("[Defects to fix");
        assertThat(userMessage(model.requests().get(2))).contains(shown("She left."));
        assertFlaggedWithMarkup(stored(project, "Book.md:0"));
        assertThat(stored(project, "Book.md:0").rejectedTarget()).isEqualTo(MISSING_TOKEN);
    }

    @Test
    void run_placeholderFailureBalanced_getsTheOneRepair() {
        // one word cannot hold the pair and keep text outside it, so no deterministic repair passes either
        final String reply = "Відчинив";
        final ScriptedChatModel model = replies(reply, reply, reply);
        final TestProject project = project(
                TestBooks.markdown(tempDir.resolve("Book.md"), "He opened the *old* door."),
                brief("en", "uk", QualityDial.BALANCED));

        report(job(project, model).run());

        // the last draft of the segment left with no translation is made with no repair
        assertThat(formats(model)).containsExactly(DRAFT, REPAIR, DRAFT);
        assertThat(userMessage(model.requests().get(1))).contains("[Defects to fix]\n- markup");
        assertFlaggedWithMarkup(stored(project, "Book.md:0"));
    }

    @Test
    void run_refusalFast_isFlaggedWithNoCall() {
        final ScriptedChatModel model =
                replies("I'm sorry, but I can't translate this text.", "I'm sorry, but I can't translate this text.");
        final TestProject project = project(ChunkRunFixtures.door(tempDir), brief("en", "uk"));

        report(job(project, model).run());

        // the refusal flags it with no further call; the second call is its last draft
        assertThat(formats(model)).containsExactly(DRAFT, DRAFT);
        assertThat(stored(project, "Book.txt:0"))
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget)
                .containsExactly(SegmentStatus.FLAGGED, null);
    }

    @Test
    void run_blankTarget_flaggedAfterTwoCalls() {
        final ScriptedChatModel model = replies("", "  ", "", "  ");
        final TestProject project = project(ChunkRunFixtures.door(tempDir), brief("en", "uk"));

        final JobReport report = report(job(project, model).run());

        // the draft and its one format re-ask, then the same two for the last draft
        assertThat(formats(model)).containsExactly(DRAFT, "structural-repair", DRAFT, "structural-repair");
        assertThat(report.flaggedSegments()).containsExactly(new FlaggedSegment("Book.txt:0", ErrorCode.validation));
        assertThat(stored(project, "Book.txt:0").findings())
                .extracting(QaFinding::kind, QaFinding::severity, QaFinding::raisedBy)
                .containsExactly(tuple("validation", Severity.HIGH, "reply"));
    }

    @Test
    void run_cutOffRepair_keepsTheDraftsTarget() {
        final ScriptedChatModel model = replies(DOOR_ECHO)
                .answer(Result.ok(new ChatResponse(TranslationJobTestSupport.targetReply("ВІН"), FinishReason.LENGTH)));
        final TestProject project = project(ChunkRunFixtures.door(tempDir), brief("en", "uk", QualityDial.BALANCED));

        final JobReport report = report(job(project, model).run());

        assertThat(formats(model)).containsExactly(DRAFT, REPAIR, PROOFREAD);
        assertThat(report.flaggedSegments()).containsExactly(new FlaggedSegment("Book.txt:0", ErrorCode.validation));
        assertThat(stored(project, "Book.txt:0"))
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget)
                .containsExactly(SegmentStatus.FLAGGED, DOOR_ECHO);
    }

    // Run as the command line runs, with no pause point: Assisted and Manual would otherwise wait on the flag.
    @ParameterizedTest
    @EnumSource(ReviewMode.class)
    void run_pseudoModel_flagsTheEchoInEveryMode(final ReviewMode mode) {
        final CountingModel model = new CountingModel(new PseudoChatModel(new ObjectMapper()));
        final TestProject project = project(ChunkRunFixtures.door(tempDir), brief("en", "uk", QualityDial.BALANCED));
        final TranslationJobImpl translation = job(project, model, mode);
        translation.pauseAt(Set.of());

        report(translation.run());

        // The pseudo model's repair returns the echo unchanged, and no second repair is tried.
        assertThat(model.formats()).containsExactly(DRAFT, REPAIR, PROOFREAD);
        assertThat(stored(project, "Book.txt:0"))
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget, SegmentRecord::path)
                .containsExactly(SegmentStatus.FLAGGED, DOOR_ECHO, SegmentPath.REPAIRED);
    }

    @Test
    void run_draft_statesItsOutputAllowanceAndCap() {
        final ScriptedChatModel model = replies(DOOR_TARGET);
        final TestProject project = project(ChunkRunFixtures.door(tempDir), brief("en", "uk", QualityDial.BALANCED));

        report(job(project, model).run());

        assertThat(model.requests())
                .extracting(ChatRequest::expectedOutputTokens, ChatRequest::maxOutputTokens)
                .containsExactly(tuple(31, 128));
    }

    @Test
    void run_styleSheet_reachesTheDraft() {
        final ScriptedChatModel model = replies(DOOR_TARGET);
        final TestProject project = project(ChunkRunFixtures.door(tempDir), seaAdventure());

        report(job(project, model).run());

        assertThat(model.requests().getFirst().messages().getFirst().content()).contains("Genre: Sea adventure");
    }

    private static void assertFlaggedWithMarkup(final SegmentRecord record) {
        assertThat(record)
                .extracting(SegmentRecord::status, SegmentRecord::machineTarget)
                .containsExactly(SegmentStatus.FLAGGED, null);
        assertThat(record.findings())
                .extracting(QaFinding::kind, QaFinding::severity)
                .contains(tuple("markup", Severity.HIGH));
    }

    private static BookBrief seaAdventure() {
        return new BookBrief(
                "en",
                "uk",
                "Sea adventure",
                Register.NEUTRAL,
                null,
                null,
                NamePolicy.TRANSLITERATE,
                ForeignPassagePolicy.KEEP,
                FootnotePolicy.TRANSLATE,
                UnitPolicy.KEEP,
                55,
                AlsoTranslate.defaults(),
                QualityDial.FAST);
    }

    /** The real pseudo model, with the response format of every request it answered kept in order. */
    private static final class CountingModel implements ChatModel {

        private final ChatModel delegate;
        private final List<String> formats = new CopyOnWriteArrayList<>();

        CountingModel(final ChatModel delegate) {
            this.delegate = delegate;
        }

        @Override
        public Result<ChatResponse> chat(final ChatRequest request) {
            formats.add(ScriptedChatModel.callName(request));
            return delegate.chat(request);
        }

        List<String> formats() {
            return List.copyOf(formats);
        }
    }
}
