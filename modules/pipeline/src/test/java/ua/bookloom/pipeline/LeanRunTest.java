package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.TranslationJobTestSupport.await;
import static ua.bookloom.pipeline.TranslationJobTestSupport.executor;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.SegmentView;
import ua.bookloom.api.pipeline.TranslationJob;

/**
 * The acceptance cases of the group "lean-run": no call that changes nothing in the book. The invented book holds
 * dialogue and one name (Aldren), and a paragraph whose draft needs an apostrophe normalised; later tasks of the group
 * grow it and add their cases here.
 */
// `slow`: a whole run over the real HTTP seam; `test` and the gate run it, the `fastTest` inner loop leaves it out.
@Tag("slow")
class LeanRunTest {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final String ITEMS = "<Items>";
    private static final int BATCH_SIZE = 8;
    private static final String LANTERN = "Aldren's lantern burned low on the table.";
    private static final String LANTERN_TARGET = "Ліхтар Алдрена тьмяно горів на столі.";
    private static final String KNOCK = "\"Who is there?\" asked Aldren.";
    private static final String KNOCK_TARGET = "«Хто там?» — запитав Алдрен.";

    // The consistency pass gives a book of one speech the Ukrainian default, dash speech, when the Translate stage
    // ends.
    private static final String KNOCK_STORED = "— Хто там? — запитав Алдрен.";
    private static final String BOOK = String.join("\n\n", LANTERN, KNOCK);
    private static final String NEST = "The nest was lined with down.";
    private static final String NEST_DRAFT = "Гніздо було встелене пір'ям.";
    private static final String NEST_TARGET = "Гніздо було встелене пір’ям.";
    private static final String PROOFREAD_MARKER = "When no item needs a change";
    private static final String NORMALISED = "normalised";
    private static final String RUNAWAY_TAIL = "\n".repeat(70);
    private static final String MARE = "The mare stood in the yard.";
    // A Russian letter keeps the draft and its repair FLAGGED, so the paragraph is a proofread focus.
    private static final String MARE_FLAGGED = "Кобыла стояла у дворі.";
    private static final String RIVER_BOOK = String.join(
            "\n\n",
            "The river rose slowly through the night.",
            "A cold wind came down from the hills.",
            "\"Who is there?\" asked the old keeper.",
            "The keeper lit a second lamp and waited.",
            "By morning the water had reached the gate.",
            "Nobody spoke of it at breakfast.");
    private static final String RIVER_TARGET = "Тиха ніч минула без жодних новин.";
    private static final List<String> LEFT_OUT = List.of(
            "[Recently present",
            "Scene so far:",
            "Recently present, not in this passage",
            "Dialogue lines start with",
            "Keep each dialogue line",
            "[Established renderings");
    private static final String SUMMARY_PROMPT = "Summarise the chapter";
    private static final String SUMMARY_FORMAT = "chapter_summary";
    private static final String EARLIER_CHAPTERS = "[Earlier chapters]";
    private static final String BOAT_DRAFT = "Човни чекали біля берега, поки річка повільно текла повз старий млин.";
    private static final String BOAT_SUMMARY = "{\"summary\":\"Човни чекали біля берега річки.\"}";

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    // The batch reply runs away after item 2's closing quote: the last entry is read without its brackets, so
    // there is no single draft for it.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_runawayBatchReply_keepsItsLastItemWithNoSingleDraft(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubSequence(List.of(provider.replyCut("{\"items\":[{\"id\":\"1\",\"target\":\"" + LANTERN_TARGET
                    + "\"},{\"id\":\"2\",\"target\":\"" + KNOCK_TARGET + "}]}\"" + RUNAWAY_TAIL)));
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("Book.md"), BOOK), QualityDial.FAST);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED,
                    new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), BATCH_SIZE));

            final JobReport ended = report(await(executor().submit(job::run)));

            final SegmentView second = WholeBookRun.dataOf(project.desk().segment(project.id(), "Book.md:1"));
            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(second.maskedMachineTarget()).isEqualTo(KNOCK_STORED);
            assertThat(provider.chatBodies().stream().filter(body -> body.contains(ITEMS)))
                    .hasSize(1);
        }
    }

    // The typography gate turned ' into ’ in code, and left a note about it: that note alone is no reason to read the
    // paragraph again, so the Proofread stage sends nothing.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_typographyOnlyParagraph_isNotAProofreadFocus(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubSequence(
                    List.of(provider.replyCut("{\"items\":[{\"id\":\"1\",\"target\":\"" + NEST_DRAFT + "\"}]}")));
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("Nest.md"), NEST), QualityDial.BALANCED);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED,
                    new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), BATCH_SIZE));

            final JobReport ended = report(await(executor().submit(job::run)));

            final SegmentView nest = WholeBookRun.dataOf(project.desk().segment(project.id(), "Nest.md:0"));
            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(nest.maskedMachineTarget()).isEqualTo(NEST_TARGET);
            assertThat(nest.findings()).anyMatch(finding -> NORMALISED.equals(finding.raisedBy()));
            assertThat(provider.chatBodies().stream().filter(body -> body.contains(PROOFREAD_MARKER)))
                    .isEmpty();
        }
    }

    // The proofread reply names the words to replace: only those words change, the rest of the paragraph stays.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_proofreadEdit_replacesTheWordsOnce(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> body.contains(PROOFREAD_MARKER)
                    ? TestReplies.proofreadEdits("Mare.md:0", "Кобыла", "Кобила")
                    : TestReplies.targetReply(MARE_FLAGGED));
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("Mare.md"), MARE), QualityDial.BALANCED);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED,
                    new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), BATCH_SIZE));

            final JobReport ended = report(await(executor().submit(job::run)));

            final SegmentView mare = WholeBookRun.dataOf(project.desk().segment(project.id(), "Mare.md:0"));
            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(mare.maskedMachineTarget()).isEqualTo("Кобила стояла у дворі.");
            assertThat(mare.status()).isEqualTo(SegmentStatus.REVISED);
            assertThat(provider.chatBodies().stream().filter(body -> body.contains(PROOFREAD_MARKER)))
                    .hasSize(1);
        }
    }

    // Each paragraph is its own call; none carries the recently-present card, a term row or the dialogue reminder.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_drafts_carryNoRecentlyPresentNoTermRowsNoDialogueReminder(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(body -> TestReplies.targetReply(RIVER_TARGET));
            final WholeBookRun.Project project =
                    WholeBookRun.project(TestBooks.markdown(tempDir.resolve("River.md"), RIVER_BOOK), QualityDial.FAST);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED, new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1));

            final JobReport ended = report(await(executor().submit(job::run)));

            final List<String> drafts = provider.chatBodies().stream()
                    .filter(body -> body.contains(ITEMS))
                    .toList();
            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            assertThat(drafts).hasSizeGreaterThanOrEqualTo(5).anyMatch(body -> body.contains("[Previous pairs"));
            assertThat(drafts).noneMatch(body -> LEFT_OUT.stream().anyMatch(body::contains));
        }
    }

    // Two chapters, each over the chapter minimum: the run asks the model for no summary of either.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_twoChapters_makesNoChapterSummaryCall(final ProviderKind kind) {
        assertThat(twoChapterBodies(kind))
                .noneMatch(body -> body.contains(SUMMARY_PROMPT) || body.contains(SUMMARY_FORMAT));
    }

    // A draft of the second chapter carries no block of the earlier chapters' summaries.
    @ParameterizedTest
    @EnumSource(ProviderKind.class)
    void run_drafts_carryNoEarlierChaptersBlock(final ProviderKind kind) {
        final List<String> drafts = twoChapterBodies(kind).stream()
                .filter(body -> body.contains(ITEMS))
                .toList();

        assertThat(drafts)
                .hasSize(2 * ChapterBooks.CHAPTER_SEGMENTS)
                .noneMatch(body -> body.contains(EARLIER_CHAPTERS));
    }

    private List<String> twoChapterBodies(final ProviderKind kind) {
        try (WireMockProvider provider = new WireMockProvider(kind)) {
            provider.stubResponder(
                    body -> body.contains(SUMMARY_PROMPT) ? BOAT_SUMMARY : TestReplies.targetReply(BOAT_DRAFT));
            final WholeBookRun.Project project = WholeBookRun.project(
                    TestBooks.markdown(tempDir.resolve("Chapters.md"), ChapterBooks.markdown(2)), QualityDial.FAST);
            final TranslationJob job = project.job(
                    ReviewMode.UNATTENDED, new ProfiledChatModel(provider.model(REQUEST_TIMEOUT, ignored -> {}), 1));

            final JobReport ended = report(await(executor().submit(job::run)));

            assertThat(ended.end()).isEqualTo(JobState.COMPLETED);
            return provider.chatBodies();
        }
    }
}
