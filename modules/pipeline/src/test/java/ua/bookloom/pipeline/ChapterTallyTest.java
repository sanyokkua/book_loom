package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.ChapterBooks.CHAPTER_SEGMENTS;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.ChapterTally;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.project.ProjectServiceImpl;

/**
 * How many of an open project's chapters are finished: a chapter is finished when none of its segments is still to be
 * decided. Chapter summaries are gone, so no chapter is ever counted as to be summarised or written.
 */
class ChapterTallyTest {

    @TempDir
    private Path tempDir;

    private final Injector injector = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule());

    private TestProject book(final int chapters) {
        return TranslationJobTestSupport.project(
                injector,
                UnaryOperator.identity(),
                TestBooks.markdown(tempDir.resolve("Book.md"), ChapterBooks.markdown(chapters)),
                brief("en", "uk"));
    }

    private ProjectServiceImpl service(final TestProject project) {
        return ProjectServices.service(
                injector,
                injector.getInstance(DocumentPort.class),
                project.stores().projects(),
                project.stores().segments(),
                project.stores().openProjects());
    }

    private static void decideChapters(final TestProject project, final int chapters) {
        final List<SegmentRecord> records = Objects.requireNonNull(
                project.stores().segments().all(project.id()).data(), "records");
        records.stream()
                .limit((long) chapters * CHAPTER_SEGMENTS)
                .forEach(record -> project.stores()
                        .segments()
                        .update(project.id(), record.segmentId(), stored -> stored.withStatus(SegmentStatus.ACCEPTED)));
    }

    private ChapterTally tally(final TestProject project) {
        final Result<ChapterTally> tally = service(project).chapterTally(project.id());
        return Objects.requireNonNull(tally.data(), () -> "tally: " + tally.error());
    }

    @Test
    void tally_twelveFinished_countsTwelve() {
        final TestProject project = book(13);
        decideChapters(project, 12);

        assertThat(tally(project)).isEqualTo(new ChapterTally(13, 12, 0, 0));
    }

    @Test
    void tally_nothingFinished_none() {
        final TestProject project = book(4);

        assertThat(tally(project)).isEqualTo(new ChapterTally(4, 0, 0, 0));
    }

    @Test
    void tally_unknownProject_isAnError() {
        final TestProject project = book(2);

        assertThat(service(project).chapterTally("no such project").isErr()).isTrue();
    }
}
