package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.AutoNamesFixture.HALE;
import static ua.bookloom.ui.AutoNamesFixture.MID;
import static ua.bookloom.ui.AutoNamesFixture.WELL;
import static ua.bookloom.ui.AutoNamesFixture.WELL_TYPED;

import java.util.List;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.NamesPassReport;
import ua.bookloom.ui.AutoNamesFixture;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * The results card of "Prepare names automatically" (15i.U6): one card with a Names section, each row reverted alone,
 * Undo all and "Show changed rows" on the glossary.
 */
class NamesStyleAutoResultsScreenTest extends NamesStyleAutoScreenTestBase {

    // IF the results lost their Names section, THEN Undo all could not put the pass back in one press.
    @Test
    void results_passSucceeds_opensOneCardWithANamesSection() throws Exception {
        showScreen();

        runToTheResults();

        final List<String> texts = textsUnder(required("results-card"));
        assertThat(texts).contains("Prepare names automatically — results", "Names (3)", "Mid", "Hale", "Well");
        assertThat(labelText("progress-subtitle")).startsWith("1 added · 1 removed · 1 changed");
        assertThat(texts.indexOf("Names (3)")).isLessThan(texts.indexOf("Mid"));
    }

    @Test
    void results_passSucceeds_theGlossaryShowsTheResult() throws Exception {
        showScreen();

        runToTheResults();

        assertThat(glossaryTerms()).containsExactlyInAnyOrder("Well", "Mid");
    }

    // IF Revert on a name row did not reach the glossary, THEN the button would be decoration.
    @Test
    void revert_namesRowPressedInTheCard_putsThatNameBackInTheGlossary() throws Exception {
        showScreen();
        runToTheResults();
        glossary.willAnswer(Result.ok(true));

        onFx(() -> revertButtonFor("Mid").fire());

        awaitFx(() -> !glossaryTerms().contains("Mid"));
        assertThat(glossary.calls()).contains("remove(p1, e3)");
    }

    // IF Undo all handled one row only, THEN the pass would stay half applied.
    @Test
    void undoAll_pressedInTheCard_theGlossaryIsAsItWasBeforeThePass() throws Exception {
        showScreen();
        runToTheResults();
        glossary.willAnswer(Result.ok(true));
        glossary.willAnswer(Result.ok(HALE));
        glossary.willAnswer(Result.ok(WELL));

        onFx(() -> button("results-undo-all").fire());

        awaitFx(() -> button("results-undo-all").isDisabled());
        assertThat(glossaryTerms()).containsExactlyInAnyOrder("Well", "Hale");
    }

    // IF Show changed rows did not reach the glossary, THEN the person would still scan the whole table.
    @Test
    void showChangedRows_pressedAfterThePass_filtersTheGlossaryToItsChangedRows() throws Exception {
        showScreen();
        runToTheResults();

        onFx(() -> button("results-show-changed").fire());

        assertThat(ThemeTestSupport.onFx(((ToggleButton) required("names-style-changed-filter"))::isSelected))
                .isTrue();
        assertThat(glossaryTerms()).containsExactlyInAnyOrder("Well", "Mid");
    }

    // IF a target typed in the card were kept in the card, THEN the glossary would still lack it when the card closed.
    @Test
    void edit_targetTypedOnANameRow_isStoredThroughTheGlossaryEditTheTableUses() throws Exception {
        showScreen();
        runToTheResults();
        glossary.willAnswer(Result.ok(MID));

        typeInRow("Mid", "Мід");

        awaitFx(() -> glossary.calls().contains("update(Mid)"));
        assertThat(glossary.calls()).contains("update(Mid)");
    }

    // IF the pass named its untargeted terms but the card listed none, THEN they would be found only by scanning the
    // table.
    @Test
    void results_passLeavesANameWithoutATarget_listsItAsARowToTypeIn() throws Exception {
        showScreen();
        final NamesPassReport base = AutoNamesFixture.report();
        namesPass.willAnswer(Result.ok(
                new NamesPassReport(base.names(), base.terms(), base.calls(), base.elapsed(), List.of(WELL.term()))));
        glossary.willAnswer(Result.ok(List.of(WELL_TYPED, MID)));
        pressAuto();
        awaitFx(() -> isCardShown("results-card"));

        final List<String> texts = textsUnder(required("results-card"));
        final long fields = ThemeTestSupport.onFx(() -> required("results-list").lookupAll("#results-target").stream()
                .filter(Node::isVisible)
                .count());

        assertThat(texts).contains("Still without a target (1)");
        assertThat(fields).isEqualTo(3);
    }

    private void typeInRow(final String term, final String text) {
        onFx(() -> {
            final TextField field = required("results-list").lookupAll(".list-cell").stream()
                    .filter(cell -> textsUnder(cell).contains(term))
                    .flatMap(cell -> cell.lookupAll("#results-target").stream())
                    .map(TextField.class::cast)
                    .findFirst()
                    .orElseThrow();
            field.setText(text);
            field.fireEvent(new ActionEvent());
        });
    }
}
