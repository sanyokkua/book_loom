package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Objects;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.ui.control.SearchableCombo;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.OpenedBookFixture;

/**
 * The owner's five points of task group 8, walked in the assembled window: one case for each task that delivers a
 * point, so the group is accepted where the owner saw the faults, not only in each control's own tests.
 */
class OwnerPointsAcceptanceTest extends ShellTestBase {

    private CurrentProject project() {
        return injector.getInstance(CurrentProject.class);
    }

    @SuppressWarnings("unchecked")
    private SearchableCombo<String> box(final String id) {
        return (SearchableCombo<String>) required(id);
    }

    @SuppressWarnings("unchecked")
    private static ListCell<String> row(final SearchableCombo<String> box, final String name) {
        final ListView<?> list = (ListView<?>) ((ComboBoxListViewSkin<?>) box.getSkin()).getPopupContent();
        return list.lookupAll(".list-cell").stream()
                .map(node -> (ListCell<String>) node)
                .filter(cell -> !cell.isEmpty() && name.equals(cell.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row named " + name + " in the open list"));
    }

    // Point 1 (task 8.1): the owner's path — the source box shows "Find out from the text", a click, "eng" typed and
    // the row "English" clicked — leaves the brief's source language English, not the shown name with "eng" inside.
    @Test
    void sourceBox_autoThenTypedEngThenRowClicked_isEnglish() {
        onFx(() -> OpenedBookFixture.open(project(), null, "uk"));
        onFx(() -> navigator.navigate(ViewNames.BOOK_BRIEF));
        final SearchableCombo<String> source = box("brief-source");
        assertThat(source.getEditor().getText()).isEqualTo("Find out from the text");

        clickOn(source.getEditor());
        write("eng");
        clickOn(row(source, "English"));

        final BookBrief brief = Objects.requireNonNull(project().brief().get());
        assertThat(brief.sourceLanguage()).isEqualTo("en");
    }
}
