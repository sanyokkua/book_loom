package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.LiveRowFixtures.row;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import org.controlsfx.control.ToggleSwitch;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.pipeline.CallSnapshot;
import ua.bookloom.api.pipeline.StepChanged;
import ua.bookloom.api.pipeline.StepKind;
import ua.bookloom.api.pipeline.StepResult;
import ua.bookloom.api.pipeline.StepState;
import ua.bookloom.api.pipeline.StepsPlanned;
import ua.bookloom.ui.LiveRowFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.state.LiveRow.Stage;
import ua.bookloom.ui.state.LogEntry;
import ua.bookloom.ui.state.LogKind;
import ua.bookloom.ui.state.PrepareSteps;
import ua.bookloom.ui.state.TechnicalDetails;

/** The live card as a whole: its two tabs, its Simple and Detailed choice and the log tab. */
class LiveCallPanelTest extends LiveCardTestBase {

    private void showCard() {
        showRows(List.of(row(1, Stage.ACCEPTED, "Перший."), row(2, Stage.IN_CALL, null)));
    }

    private TabPane tabs() {
        return (TabPane) required("translating-live-tabs");
    }

    // IF the card were not two tabs, THEN the log would sit below the list and push the summary off the screen.
    @Test
    void tabs_cardShown_areLiveThenActivityLogWithLiveSelected() {
        showCard();

        assertThat(ThemeTestSupport.onFx(
                        () -> tabs().getTabs().stream().map(Tab::getText).toList()))
                .containsExactly("Live", "Activity log");
        assertThat(ThemeTestSupport.onFx(() -> tabs().getSelectionModel().getSelectedIndex()))
                .isZero();
    }

    // IF the card did not exist before the run, THEN a book not yet started would show an empty box.
    @Test
    void card_noRunYet_isNotShown() {
        showTranslating();

        assertThat(isShown("translating-live-card")).isFalse();
    }

    // IF the list and detail stacked in a narrow window, THEN the detail would sit below the fold and the pair would
    // lose its point.
    @Test
    void listAndDetail_atMinimumWidth_stayNextToEachOther() {
        showCard();
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        awaitLayout();

        assertThat(boundsOf(DETAIL).getMinX())
                .isGreaterThanOrEqualTo(boundsOf(ROWS).getMaxX());
        assertThat(boundsOf(ROWS).getWidth()).isGreaterThanOrEqualTo(240);
    }

    // IF the list took the width of a window, THEN the detail would be squeezed to a sliver.
    @Test
    void list_atWideWindow_takesAtMostAThirdOfTheCard() {
        showCard();
        showAtSceneSize(1280, 800);

        assertThat(boundsOf(ROWS).getWidth())
                .isLessThanOrEqualTo(boundsOf("translating-live-card").getWidth() * 0.34 + 1);
    }

    // IF the list's width followed the card only on a later layout, THEN after the window widened it would stay narrow,
    // its ids cut, until something else moved.
    @Test
    void list_windowWidenedFromTheMinimum_takesItsThirdAtOnce() {
        showCard();
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        awaitLayout();

        showAtSceneSize(1280, 800);

        assertThat(boundsOf(ROWS).getWidth())
                .isGreaterThanOrEqualTo(boundsOf("translating-live-split").getWidth() * 0.34 - 1);
    }

    // IF the card grew with the text of each new paragraph, THEN the whole Translating page would grow and shrink
    // every few seconds while a run goes on, and what the person was reading would jump.
    @Test
    void card_longParagraphAfterAShortOne_keepsItsHeight() {
        showAtSceneSize(1280, 800);
        showRows(List.of(row(1, Stage.ACCEPTED, "Перший."), row(2, Stage.IN_CALL, null)));
        awaitLayout();
        final double before = boundsOf("translating-live-card").getHeight();

        showRows(List.of(
                row(1, Stage.ACCEPTED, "Перший."),
                row(2, Stage.ACCEPTED, "Довге речення про те, що сталося далі. ".repeat(60)),
                row(3, Stage.IN_CALL, null)));
        awaitLayout();

        assertThat(boundsOf("translating-live-card").getHeight()).isEqualTo(before);
    }

    // IF the card opened in Simple for someone who asked for technical details, THEN they would turn it on every run.
    @Test
    void mode_technicalDetailsOn_opensInDetailed() {
        onFx(() -> injector.getInstance(TechnicalDetails.class).property().set(true));

        showCard();

        assertThat(((ToggleButton) required("translating-live-mode-detailed")).isSelected())
                .isTrue();
    }

    @Test
    void mode_technicalDetailsOff_opensInSimple() {
        showCard();

        assertThat(((ToggleButton) required("translating-live-mode-simple")).isSelected())
                .isTrue();
    }

    // IF the choice were forgotten on a visit to another screen, THEN a person who wants Detailed would press it again.
    @Test
    void mode_detailedChosenThenTheScreenIsVisitedAgain_staysDetailed() {
        showCard();
        chooseMode(true);

        showTranslating();

        assertThat(((ToggleButton) required("translating-live-mode-detailed")).isSelected())
                .isTrue();
    }

    // IF the follow switch were forgotten on a visit, THEN a person who turned it off would be followed again.
    @Test
    void followSwitch_turnedOffThenTheScreenIsVisitedAgain_staysOff() {
        showCard();
        onFx(() -> ((ToggleSwitch) required("translating-live-follow")).setSelected(false));

        showTranslating();

        assertThat(((ToggleSwitch) required("translating-live-follow")).isSelected())
                .isFalse();
    }

    // IF the log tab listed every line with no way to see only the trouble, THEN one failure would hide among them.
    @Test
    void problemsOnly_chosen_listsOnlyFailedCallsRetriesAndSegmentsToReview() {
        showCard();
        final List<LogEntry> lines = IntStream.range(0, 40)
                .mapToObj(i -> i < 3
                        ? new LogEntry(LogKind.SEGMENT_ERROR, List.of("ch7 · p" + i))
                        : new LogEntry(LogKind.ACCEPTED, List.of("ch7 · p" + i)))
                .toList();
        mirror().publishLogEntries(lines);
        WaitForAsyncUtils.waitForFxEvents();
        openActivityLog();
        assertThat(logCells()).hasSizeGreaterThan(3);

        onFx(((ToggleButton) required("translating-log-problems"))::fire);

        assertThat(logCells()).hasSize(3);
        assertThat(TooltipProbe.tipText(required("translating-log-problems")))
                .isEqualTo("Shows only failed calls, retries and segments to review.");
        onFx(((ToggleButton) required("translating-log-all"))::fire);
        assertThat(logList().getItems()).hasSize(40);
    }

    private static final String PREPARE = "translating-live-prepare";

    private static StepChanged step(
            final StepKind kind, final String label, final int index, final @Nullable StepResult ended) {
        return new StepChanged(kind, label, index, ended == null ? StepState.STARTED : StepState.ENDED, null, ended);
    }

    // The brief done with two requests, then the names pass on its second stage with one request under way.
    private static PrepareSteps briefThenNames() {
        return List.of(
                        new StepsPlanned(StepKind.REQUEST, 2, false),
                        step(StepKind.REQUEST, "sample-1", 0, StepResult.DONE),
                        step(StepKind.REQUEST, "synthesis", 1, StepResult.DONE),
                        new StepsPlanned(StepKind.STAGE, 6, false),
                        step(StepKind.STAGE, "scan", 0, StepResult.NO_CALL),
                        step(StepKind.STAGE, "names", 1, null),
                        step(StepKind.REQUEST, "names", 0, null))
                .stream()
                .reduce(PrepareSteps.EMPTY, PrepareSteps::apply, (one, two) -> two);
    }

    private void showPrepare() {
        showLive(LiveRowFixtures.calls((CallSnapshot) null, List.of()));
        mirror().live().publishPrepareSteps(briefThenNames());
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** The name and the result line of each step the prepare list drew, in order. */
    private List<String> prepareLines() {
        WaitForAsyncUtils.waitForFxEvents();
        return ThemeTestSupport.onFx(() -> required(PREPARE).lookupAll(".progress-step").stream()
                .filter(Node::isVisible)
                .map(row -> ((Labeled) row.lookup(".progress-step-name")).getText() + " | "
                        + ((Labeled) row.lookup(".progress-step-result")).getText())
                .toList());
    }

    // IF the left box said "No model call yet" while the brief and the names were asked of the model, THEN the person
    // would think the run had not started; it lists the two steps, the names pass's stages and their requests.
    @Test
    void leftBox_runInPrepare_showsTheBriefAndNamesStepsWithRequestCounts() {
        showPrepare();

        assertThat(isShown(PREPARE)).isTrue();
        assertThat(isShown(ROWS)).isFalse();
        assertThat(prepareLines())
                .startsWith(
                        "Fill in the Book Brief | 2 requests",
                        "Prepare the names | 1 request so far",
                        "Find candidates in the book | no request",
                        "Check which candidates are names | 1 request so far");
    }

    // IF the prepare list stayed once paragraphs were sent, THEN the rows of the translation would be hidden.
    @Test
    void leftBox_firstSegmentStarted_showsTheRowsAgain() {
        showPrepare();

        publishRows(List.of(row(1, Stage.IN_CALL, null)));

        assertThat(isShown(ROWS)).isTrue();
        assertThat(isShown(PREPARE)).isFalse();
    }

    // IF the steps were named in English only, THEN a Ukrainian window would mix the two languages.
    @Test
    void leftBox_runInPrepareInUkrainian_namesTheStepsInUkrainian() {
        useLocale(Locale.forLanguageTag("uk"));
        showPrepare();

        assertThat(prepareLines())
                .extracting(line -> line.substring(0, line.indexOf(" | ")))
                .startsWith(
                        "Заповнити опис книги",
                        "Підготувати імена",
                        "Знайти кандидатів у книжці",
                        "Перевірити, які кандидати є іменами");
    }
}
