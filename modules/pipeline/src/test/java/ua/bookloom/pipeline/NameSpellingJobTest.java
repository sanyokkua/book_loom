package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.BatchedJobs.batchedJob;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.pipeline.ReviewMode;
import ua.bookloom.api.pipeline.RunRequest;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;

/**
 * A glossary name with no target gets the spelling the book used for it, as a suggestion. The model here never reports
 * anything, writes «Зерубін» for {@code Zerubin} three times and then drifts to «Зерубин» unless its prompt names
 * the spelling; each chapter is one chunk, so the third chapter's pairs are learned before the fourth is read.
 */
class NameSpellingJobTest {

    private static final String SPELLING_LINE = "Zerubin → Зерубін";
    private static final String P4 = "Zerubin sat in the dark.";
    private static final List<List<String>> CHAPTERS = List.of(
            List.of("Zerubin walked to the harbour.", "The boats rested in the harbour."),
            List.of("Zerubin opened the old door.", "The lamp burned all night."),
            List.of("Zerubin smiled at the sea.", "The wind rose over the hills."),
            List.of(P4, "The bell rang twice."));
    private static final Map<String, String> TARGETS = Map.of(
            "Zerubin walked to the harbour.",
            "%s пішов до гавані.",
            "The boats rested in the harbour.",
            "Човни спокійно стояли біля причалу.",
            "Zerubin opened the old door.",
            "%s відчинив старі двері.",
            "The lamp burned all night.",
            "Лампа горіла цілу ніч.",
            "Zerubin smiled at the sea.",
            "%s посміхнувся морю.",
            "The wind rose over the hills.",
            "Вітер здійнявся над пагорбами.",
            P4,
            "%s сів у темряві.",
            "The bell rang twice.",
            "Двічі продзвенів дзвін.");

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    /** Never reports terms; drifts to «Зерубин» in the fourth chapter unless its prompt names «Зерубін». */
    private static MappedModel driftingModel() {
        // The next source after a batch may be the fourth chapter's paragraph; only translating it can drift.
        return new MappedModel((user, source) -> TARGETS.getOrDefault(source, source)
                .formatted(user.contains(">" + P4 + "</s>") && !user.contains(SPELLING_LINE) ? "Зерубин" : "Зерубін"));
    }

    private TestProject book(final boolean locked, @Nullable final String target) {
        final TestProject project =
                project(TestBooks.epub(tempDir.resolve("Book.epub"), CHAPTERS, "en"), brief("en", "uk"));
        project.stores()
                .glossary()
                .add(GlossaryEntry.of("g1", project.id(), "Zerubin", target, TermType.CHARACTER, Gender.MALE, locked));
        return project;
    }

    private static GlossaryEntry zerubin(final TestProject project) {
        return Objects.requireNonNull(
                        project.stores().glossary().all(project.id()).data())
                .getFirst();
    }

    private static List<String> storedTargets(final TestProject project) {
        return Objects.requireNonNull(
                        project.stores().segments().all(project.id()).data())
                .stream()
                .map(SegmentRecord::machineTarget)
                .filter(Objects::nonNull)
                .toList();
    }

    @Test
    void run_nameWithNoTarget_theFourthChapterIsShownTheSpellingTheBookUsed() {
        final MappedModel model = driftingModel();
        final TestProject project = book(false, null);

        report(batchedJob(project, model, new RunRequest(project.id(), ReviewMode.UNATTENDED))
                .run());

        assertThat(zerubin(project).target()).isEqualTo("Зерубін");
        assertThat(zerubin(project).isSuggested()).isTrue();
        assertThat(storedTargets(project)).noneMatch(target -> target.contains("Зерубин"));
    }

    @Test
    void run_nameWithTheMansOwnTarget_isNeverReplacedByWhatTheBookUsed() {
        final MappedModel model = driftingModel();
        final TestProject project = book(false, "Зерубин");

        report(batchedJob(project, model, new RunRequest(project.id(), ReviewMode.UNATTENDED))
                .run());

        assertThat(zerubin(project).target()).isEqualTo("Зерубин");
        assertThat(zerubin(project).isSuggested()).isFalse();
    }
}
