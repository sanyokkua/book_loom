package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.CallSnapshot;
import ua.bookloom.ui.LiveCallFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;
import ua.bookloom.ui.state.LogEntry;
import ua.bookloom.ui.state.LogKind;

/**
 * The tall screens inside the shell at the smallest content area and at a roomy window: a screen is never squeezed
 * below its own height — the shell scrolls it instead — so the glossary table, the activity log and the review list
 * keep a usable height; and the shell keeps its scroll position while a run refreshes the screen. An opened context
 * section is measured in {@link ContextSectionLayoutTest}.
 * The roomy size is 1000 by 900 because JavaFX's headless screen is 1000 pixels square: a wider window cannot be drawn.
 */
class ShellLayoutScreenTest extends TranslatingScreenTestBase {

    private static final double TABLE_MIN = 400;
    private static final double LIVE_CARD_MIN = 460;
    private static final String TEXT = "She had lost her mother, and the poor girl wept as she followed the coffin. ";

    // The headless screen is 1000 pixels square and draws nothing outside it, so the window starts at its corner.
    private void sizeTo(final double width, final double height) {
        interact(() -> {
            scene.getWindow().setX(0);
            scene.getWindow().setY(0);
        });
        resizeScene(width, height);
    }

    private ScrollPane shellScroll() {
        return (ScrollPane) required("shell-content-scroll");
    }

    private boolean shellScrolls() {
        final ScrollPane pane = shellScroll();
        return ThemeTestSupport.onFx(() -> pane.getContent().getLayoutBounds().getHeight()
                > pane.getViewportBounds().getHeight());
    }

    private double heightOf(final String id) {
        final Node node = required(id);
        return ThemeTestSupport.onFx(() -> node.getLayoutBounds().getHeight());
    }

    private double offset() {
        final ScrollPane pane = shellScroll();
        return ThemeTestSupport.onFx(() -> pane.getVvalue()
                * (pane.getContent().getLayoutBounds().getHeight()
                        - pane.getViewportBounds().getHeight()));
    }

    private void running() {
        mirror().publishRunStarted("project-1", "Frankenstein.epub", null);
        publishCalls(true);
        mirror().publishLogEntries(List.of(new LogEntry(LogKind.RETRIED, List.of("format", "ch7 · p42"))));
        WaitForAsyncUtils.waitForFxEvents();
        showTranslating();
    }

    private void publishCalls(final boolean withCurrent) {
        final CallSnapshot older =
                LiveCallFixtures.answered(LiveCallFixtures.waiting(1, 3, TEXT, LiveCallFixtures.smallPrompt()), TEXT);
        mirror().live()
                .publishCalls(LiveCallFixtures.calls(
                        withCurrent ? LiveCallFixtures.waiting(2, 3, TEXT, LiveCallFixtures.smallPrompt()) : older,
                        withCurrent ? older : null));
        WaitForAsyncUtils.waitForFxEvents();
    }

    // IF fitting the window's height squeezed the screen to its minimum, THEN the glossary table would shrink to a few
    // rows and the shell would never scroll; the table keeps its height and the shell scrolls, as the screen's other
    // parts do not fit beside a table of that height in a small window. In the roomy 1000 by 900 window the one card
    // fits: observed table 400, content 816, viewport 816, so the shell does not scroll there.
    @ParameterizedTest
    @CsvSource({CONTENT_AT_MINIMUM_WIDTH + ", " + CONTENT_AT_MINIMUM_HEIGHT + ", true", "1000, 900, false"})
    void namesStyle_withABook_keepsTheTableTallAndScrollsTheShell(
            final double width, final double height, final boolean scrolls) throws TimeoutException {
        readyToStart();
        glossary.willAnswer(Result.ok(List.of()));
        glossary.willAnswer(Result.ok(List.of()));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));

        sizeTo(width, height);

        assertThat(heightOf("names-style-table")).isGreaterThanOrEqualTo(TABLE_MIN);
        assertThat(shellScrolls()).isEqualTo(scrolls);
    }

    // IF the dashboard were squeezed into the window, THEN the live card would be a strip of a few rows; the card keeps
    // at least 460 pixels, and the shell scrolls where the strip and the card do not fit (the heading is hidden while
    // a run exists, so a 900 pixel window holds them).
    @ParameterizedTest
    @CsvSource({
        "960, 640, true",
        CONTENT_AT_MINIMUM_WIDTH + ", " + CONTENT_AT_MINIMUM_HEIGHT + ", true",
        "1000, 900, false"
    })
    void translating_running_keepsTheLiveCardTallAndScrollsTheShellWhenItMust(
            final double width, final double height, final boolean scrolls) {
        running();

        sizeTo(width, height);

        assertThat(heightOf("translating-live-card")).isGreaterThanOrEqualTo(LIVE_CARD_MIN);
        assertThat(shellScrolls()).isEqualTo(scrolls);
    }

    // IF the shell lost its place whenever the screen briefly grew shorter (a live row hidden between two segments),
    // THEN the page would jump while the person reads the live card; the run's updates leave the place unchanged.
    @Test
    void translating_scrolledDown_runUpdatesLeaveThePlaceUnchanged() {
        running();
        sizeTo(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        onFx(() -> shellScroll().setVvalue(shellScroll().getVmax()));
        final double before = offset();

        publishCalls(false);
        publishCalls(true);
        publishLog(new LogEntry(LogKind.ACCEPTED, List.of("ch7 · p43")));
        publishProgress(80, 0, 20);
        onFx(() -> {});

        assertThat(before).isPositive();
        assertThat(offset()).isCloseTo(before, within(1.0));
    }
}
