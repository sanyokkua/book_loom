package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * A click on a row of the open list chooses that row's entry, whatever was committed before and wherever it stood.
 * Each row-click test runs twice: once with the robot's click, which the headless platform marks synthesized, and once
 * with a fired non-synthesized press and release, the path a real mouse takes.
 */
class SearchableComboClickTest extends SearchableComboTestBase {

    /** The three ways a person chooses: a click on the row, Enter on a single match, Down twice then Enter. */
    enum Gesture {
        CLICK("eng") {
            @Override
            void choose(final SearchableComboClickTest test, final SearchableCombo<String> combo) {
                Click.ROBOT.on(test, cell(combo, "English"));
            }
        },
        ENTER("eng") {
            @Override
            void choose(final SearchableComboClickTest test, final SearchableCombo<String> combo) {
                test.type(KeyCode.ENTER);
            }
        },
        DOWN_THEN_ENTER("e") {
            @Override
            void choose(final SearchableComboClickTest test, final SearchableCombo<String> combo) {
                test.type(KeyCode.DOWN, KeyCode.DOWN, KeyCode.ENTER);
            }
        };

        private final String typed;

        Gesture(final String typed) {
            this.typed = typed;
        }

        abstract void choose(SearchableComboClickTest test, SearchableCombo<String> combo);
    }

    // IF a click on the row standing at the committed entry's index were a no-op, THEN with "Find out from the text"
    // committed the first row of every narrowed list could not be chosen (the owner's "eng" then "English").
    @ParameterizedTest
    @EnumSource(Click.class)
    void rowClick_committedEntryAtTheSameRow_choosesTheClickedRow(final Click click) {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("auto"));
        clickOn(combo.getEditor());
        write("eng");

        click.on(this, cell(combo, "English"));

        assertThat(combo.getCommitted()).isEqualTo("en");
        assertThat(combo.getEditor().getText()).isEqualTo("English");
        assertThat(combo.isShowing()).isFalse();
        assertThat(combo.getItems()).hasSize(TAGS.size());
        assertThat(combo.getInvalidText()).isNull();
    }

    // IF a click among several rows chose by index, THEN it could pick a row other than the one under the pointer.
    @ParameterizedTest
    @EnumSource(Click.class)
    void rowClick_severalRows_choosesTheClickedRow(final Click click) {
        final SearchableCombo<String> combo = strictBox();
        clickOn(combo.getEditor());
        write("e");

        click.on(this, cell(combo, "English"));

        assertThat(combo.getCommitted()).isEqualTo("en");
        assertThat(combo.getSelectionModel().getSelectedItem()).isEqualTo("en");
        assertThat(popupList(combo).getSelectionModel().getSelectedItem()).isEqualTo("en");
    }

    // IF the list changed its rows while it was still selecting one, THEN JavaFX would throw an
    // IndexOutOfBoundsException on the FX thread on a real mouse press (English committed, "e" typed, English clicked).
    @Test
    void rowClick_anyCommittedEntry_raisesNothingOnTheFxThread() {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("en"));
        clickOn(combo.getEditor());
        write("e");
        final List<Throwable> failures = new CopyOnWriteArrayList<>();
        interact(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> failures.add(error)));

        Click.REAL.on(this, cell(combo, "English"));
        interact(() -> Thread.currentThread().setUncaughtExceptionHandler(null));

        assertThat(failures).isEmpty();
        assertThat(combo.getCommitted()).isEqualTo("en");
    }

    // IF one choice fired the committed value twice, or a highlight or a narrowing fired it, THEN a caller would save
    // the brief several times for one gesture.
    @ParameterizedTest
    @EnumSource(Gesture.class)
    void commit_anyGesture_firesCommittedOnce(final Gesture gesture) {
        final SearchableCombo<String> combo = strictBox();
        interact(() -> combo.select("auto"));
        final List<String> fired = new CopyOnWriteArrayList<>();
        interact(() -> combo.committedProperty().addListener((obs, was, now) -> fired.add(String.valueOf(now))));
        clickOn(combo.getEditor());
        write(gesture.typed);

        gesture.choose(this, combo);

        assertThat(fired).hasSize(1).doesNotContain("auto", "null");
    }
}
