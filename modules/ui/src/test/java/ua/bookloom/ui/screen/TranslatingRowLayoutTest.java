package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import javafx.scene.control.ListCell;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.ui.LiveRowFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.state.LiveRow.Stage;
import ua.bookloom.ui.state.RunState;

/** What is below the strip in each state of the run: the ready card before a run, the live card from its start on. */
class TranslatingRowLayoutTest extends LiveCardTestBase {

    // IF a state showed the wrong card, THEN a book not yet started would show an empty live card, or a run in progress
    // would offer to start.
    @ParameterizedTest
    @CsvSource({
        "IDLE, true",
        "RUNNING, false",
        "PAUSING, false",
        "PAUSED, false",
        "STOPPING, false",
        "STOPPED, false",
        "COMPLETED, false",
        "FAILED, false"
    })
    void belowTheStrip_eachRunState_isTheReadyCardOrTheLiveCard(final RunState state, final boolean ready) {
        chooseModel();
        showTranslating();
        mirror().publishRunStarted("Frankenstein.epub", null);

        publish(state);

        assertThat(isShown("translating-strip")).isTrue();
        assertThat(isShown("translating-ready-card")).isEqualTo(ready);
        assertThat(isShown("translating-live-card")).isEqualTo(!ready);
    }

    // IF a paused or stopped run still read "translating..." on the segments that were in its last call, THEN the card
    // would claim work that is not going on.
    @ParameterizedTest
    @EnumSource(
            value = RunState.class,
            names = {"PAUSED", "STOPPED", "FAILED"})
    void rows_runNotWorking_readWaitingWhereTheyWereInACall(final RunState state) {
        showRows(LiveRowFixtures.rows(2, Stage.IN_CALL));
        assertThat(markerWords()).containsExactly("translating...", "translating...");

        publish(state);

        assertThat(markerWords()).containsExactly("waiting", "waiting");
    }

    // IF a pending pause already stopped the marker, THEN the segments still in the model would look idle.
    @ParameterizedTest
    @EnumSource(
            value = RunState.class,
            names = {"PAUSING", "STOPPING"})
    void rows_pauseOrStopPending_keepTranslating(final RunState state) {
        showRows(LiveRowFixtures.rows(2, Stage.IN_CALL));

        publish(state);

        assertThat(markerWords()).isEqualTo(List.of("translating...", "translating..."));
    }

    // IF the finished banner (and the scroll bar it brings) narrowed the list, THEN the rows would jump sideways when
    // the run ends.
    @ParameterizedTest
    @CsvSource({"en", "uk"})
    void liveList_runningAndFinished_hasOneWidth(final String tag) {
        useLocale(Locale.forLanguageTag(tag));
        showRows(LiveRowFixtures.rows(3, Stage.ACCEPTED));
        final double running = ThemeTestSupport.onFx(() -> rowList().getWidth());

        mirror().publishOutcome(RunState.COMPLETED, completedReport(), null);
        publish(RunState.COMPLETED);
        final double finished = ThemeTestSupport.onFx(() -> rowList().getWidth());

        assertThat(running).isGreaterThan(0);
        assertThat(finished).isCloseTo(running, org.assertj.core.data.Offset.offset(0.5));
    }

    // IF empty cells drew their divider, THEN a short list would show lines under nothing.
    @org.junit.jupiter.api.Test
    void liveList_fewRows_emptyCellsDrawNoDivider() {
        showRows(LiveRowFixtures.rows(2, Stage.ACCEPTED));

        final List<ListCell<?>> all = ThemeTestSupport.onFx(() -> rowList().lookupAll(".list-cell").stream()
                .<ListCell<?>>map(node -> (ListCell<?>) node)
                .toList());
        final List<ListCell<?>> empty = all.stream().filter(ListCell::isEmpty).toList();
        final List<ListCell<?>> filled =
                all.stream().filter(cell -> !cell.isEmpty()).toList();

        assertThat(empty).isNotEmpty();
        assertThat(filled).hasSize(2);
        assertThat(empty)
                .allSatisfy(cell -> assertThat(cell.getBorder() == null
                                || cell.getBorder().getStrokes().isEmpty())
                        .isTrue());
        assertThat(filled)
                .allSatisfy(cell -> assertThat(cell.getBorder()
                                .getStrokes()
                                .getFirst()
                                .getWidths()
                                .getBottom())
                        .isEqualTo(1.0));
    }
}
