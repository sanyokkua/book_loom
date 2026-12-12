package ua.bookloom.pipeline.project;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.pipeline.ProjectChange;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.NameOrigin;
import ua.bookloom.pipeline.TestBooks;

/** Saving a brief keeps the project's automatic name. */
class ProjectServiceUpdateBriefTest {

    @TempDir
    private Path tempDir;

    @Test
    void updateBrief_genreChanged_savesAndKeepsTheAutomaticName() {
        final ProjectWorld world = new ProjectWorld();
        final String id = world.create(
                TestBooks.markdown(tempDir.resolve("Book.md"), "Mum bought mint at the market.\n\nShe went home."));
        world.service.updateBrief(id, BookBrief.defaults("en").withLanguages("en", "uk"));
        final BookBrief changed = world.stored(id).brief().withGenre("Fantasy");

        final ProjectChange change = ProjectWorld.changeOf(world.service.updateBrief(id, changed));

        assertThat(change).isInstanceOf(ProjectChange.Saved.class);
        assertThat(world.stored(id).nameOrigin()).isEqualTo(NameOrigin.AUTO);
    }
}
