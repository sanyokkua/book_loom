package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Opening another book while a project is open opens it as a new project at once, without a question, and never
 * removes the open project; no run is going here.
 */
class ImportGuardTest extends ImportGuardTestBase {

    @BeforeEach
    void openFirst() {
        openFirstBook();
    }

    // IF the new book replaced the open project, THEN a stored translation would be gone without a word.
    @Test
    void requestImport_projectOpen_opensTheBookOnceAndNeverRemovesTheOpenProject() {
        requestImport(DRACULA);

        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA);
        assertThat(projects.removedProjects()).isEmpty();
        assertThat(shown())
                .isInstanceOfSatisfying(
                        ImportState.Detected.class,
                        detected -> assertThat(detected.card().fileName()).isEqualTo("Dracula.epub"));
    }

    // IF only the first drop went through, THEN a third book could never be opened beside the second.
    @Test
    void requestImport_twoBooksInTurn_opensEachAsANewProject() {
        requestImport(DRACULA);

        requestImport(FRANKENSTEIN);

        assertThat(projects.imports()).containsExactly(FRANKENSTEIN, DRACULA, FRANKENSTEIN);
        assertThat(projects.removedProjects()).isEmpty();
    }
}
