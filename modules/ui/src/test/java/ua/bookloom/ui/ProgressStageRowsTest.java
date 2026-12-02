package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.ui.state.ActivityKind;

/**
 * The names pass in the progress dialog lists its six stages, not its requests: each row has the stage's own name and
 * a count of the requests it sent, and a stage not started says so. No stage knows its total up front, so a count
 * never reads "of N".
 */
class ProgressStageRowsTest extends ProgressWorkTestBase {

    private static final List<String> EN_NAMES = List.of(
            "Find candidates in the book",
            "Check which candidates are names",
            "Ask what the model knows about the names",
            "Suggest translations for names",
            "Check the suggestions",
            "Write the results");

    private static final List<String> UK_NAMES = List.of(
            "Знайти кандидатів у книжці",
            "Перевірити, які кандидати є іменами",
            "Запитати, що модель знає про імена",
            "Запропонувати переклади імен",
            "Перевірити пропозиції",
            "Записати результати");

    private void passAtStage(final int[] requests, final int running) throws TimeoutException {
        final var names = begin(ActivityKind.NAMES_PASS);
        feed(names, PassEvents.upTo(requests, running, 49));
        await(this::isDialogShown);
        await(() -> drawnRows() == 6);
    }

    private List<String> names() {
        return IntStream.range(0, 6).mapToObj(this::stepName).toList();
    }

    private List<String> results() {
        return IntStream.range(0, 6).mapToObj(this::stepResult).toList();
    }

    // IF the list showed one row per request, THEN a 40-request pass would bury its six steps.
    @Test
    void stageRows_namesPassAtFourthStep_showsSixRowsAndCounts() throws TimeoutException {
        passAtStage(new int[] {0, 6, 2, 3}, 3);

        assertThat(names()).containsExactlyElementsOf(EN_NAMES);
        assertThat(results())
                .containsExactly(
                        "no request", "6 requests", "2 requests", "3 requests so far", "Not started", "Not started");
    }

    // IF the dialog hid the check, THEN the person could not see that the suggestions were tested before the write.
    @Test
    void namesPassDialog_listsSixSteps() throws TimeoutException {
        passAtStage(new int[] {0, 6, 2, 4, 0}, 4);

        assertThat(names()).containsExactlyElementsOf(EN_NAMES).hasSize(6);
        assertThat(stepResult(3)).isEqualTo("4 requests");
        assertThat(stepResult(5)).isEqualTo("Not started");
        assertThat(stepName(4)).isEqualTo("Check the suggestions");
    }

    // IF a stage that sent nothing read "0 requests", THEN a skipped stage would look like a failed one.
    @Test
    void stageRows_finishedStageWithNoCall_readsNoRequest() throws TimeoutException {
        passAtStage(new int[] {0, 1, 4}, 2);

        assertThat(stepResult(0)).isEqualTo("no request");
        assertThat(stepResult(1)).isEqualTo("1 request");
        assertThat(stepResult(2)).isEqualTo("4 requests so far");
    }

    // IF the count were worded by hand, THEN Ukrainian would read "5 запити".
    @Test
    void stageRows_ukrainianInterface_countsWithTheRightPluralForm() throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));

        passAtStage(new int[] {1, 3, 5, 22}, 3);

        assertThat(names()).containsExactlyElementsOf(UK_NAMES);
        assertThat(results().subList(0, 4)).containsExactly("1 запит", "3 запити", "5 запитів", "22 запити досі");
    }

    // IF a count read "25 of 30", THEN it would promise a total the pass never knew.
    @Test
    void stageRows_requestsCounted_neverNameATotal() throws TimeoutException {
        passAtStage(new int[] {0, 6, 2, 3}, 3);

        assertThat(results()).noneMatch(line -> line.contains(" of "));
    }

    // IF Escape cancelled the pass from the new rows, THEN minutes of work would be lost to one key.
    @Test
    void stageRows_escapePressed_hidesTheDialogAndTheWorkRuns() throws TimeoutException {
        passAtStage(new int[] {0, 6}, 1);

        escape();

        await(() -> !isDialogShown());
        assertThat(cancelled).isEmpty();
    }

    // IF a long Ukrainian step name or count were cut at a standard size, THEN the person could not read the step.
    @ParameterizedTest(name = "uk at {0} x {1}")
    @CsvSource({"944, 600", "1024, 700", "1280, 800", "1440, 900", "1920, 700"})
    void namesPassDialog_ukrainianAtStandardSizes_fitsEveryStep(final double width, final double height)
            throws TimeoutException {
        useLocale(Locale.forLanguageTag("uk"));
        final var names = begin(ActivityKind.NAMES_PASS);
        feed(names, PassEvents.upTo(new int[] {0, 6, 2, 4, 0}, 4, 49));
        await(this::isDialogShown);
        resizeScene(width, height);

        FitMatrix.assertFits(scene, new double[] {width, height});
    }

    @Test
    void stageRows_namesPass_offersContinueInBackground() throws TimeoutException {
        passAtStage(new int[] {0, 6}, 1);

        assertThat(((Button) required("progress-background")).getText()).isEqualTo("Continue in background");
    }
}
