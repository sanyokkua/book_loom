package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Locale;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.ui.ReviewDeskFixtures;
import ua.bookloom.ui.ReviewFixtures;
import ua.bookloom.ui.control.ScrollHost;

/**
 * The desk fits the smallest window in both languages: its footer buttons stay inside the card, the source and
 * translation boxes stand side by side at one top and one height, and the readable view shows whole lines only.
 */
class ReviewDeskLayoutTest extends ReviewDeskTestBase {

    private Bounds drawnBounds(final String id) {
        return fx(() -> {
            final Node node = required(id);
            return node.localToScene(node.getBoundsInLocal());
        });
    }

    // IF a longer Ukrainian word pushed the footer out of the card at 960 by 640, THEN the person could not reach
    // Accept; Close, More and the main button all stay inside it.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void footer_smallestWindow_keepsCloseMoreAndMainInsideTheCard(final String language) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(960, 640);

        openDeskWith(ReviewDeskFixtures.sixToReview(), List.of());

        final Bounds card = drawnBounds("review-desk");
        assertThat(List.of("review-close", "review-more", "review-main")).allSatisfy(id -> {
            final Bounds bounds = drawnBounds(id);
            assertThat(bounds.getMaxX()).as(id).isLessThanOrEqualTo(card.getMaxX());
            assertThat(bounds.getMaxY()).as(id).isLessThanOrEqualTo(card.getMaxY());
            assertThat(bounds.getMinX()).as(id).isGreaterThanOrEqualTo(card.getMinX());
        });
    }

    // IF the strip pushed the translation editor out of the card at 960 by 640, THEN the person could not see what
    // they type or which mark is missing; both sit inside the card with a marked segment open.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void editorAndMarkStrip_smallestWindowMarkedSegment_bothStayInsideTheCard(final String language) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(960, 640);

        openDeskWith(ReviewDeskFixtures.sixToReview(), List.of());

        final Bounds card = drawnBounds("review-desk");
        assertThat(List.of("review-target", "review-mark-strip")).allSatisfy(id -> {
            final Bounds bounds = drawnBounds(id);
            assertThat(bounds.getHeight()).as(id).isGreaterThan(0);
            assertThat(bounds.getMaxY()).as(id).isLessThanOrEqualTo(card.getMaxY());
            assertThat(bounds.getMaxX()).as(id).isLessThanOrEqualTo(card.getMaxX());
        });
        assertThat(isShown("review-mark-strip")).isTrue();
        assertThat(drawnBounds("review-target").getHeight()).isGreaterThanOrEqualTo(60);
    }

    // IF the strip kept one line, THEN a long wording ended in an ellipsis and the person could not read which mark
    // is missing; its height holds every wrapped line.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void markStrip_longWordingSmallestWindow_showsEveryLine(final String language) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(960, 640);
        openDeskWith(ReviewDeskFixtures.sixToReview(), List.of());

        final double[] heights = fx(() -> {
            final javafx.scene.control.Label strip = (javafx.scene.control.Label) required("review-mark-strip");
            return new double[] {strip.getHeight(), strip.prefHeight(strip.getWidth())};
        });

        assertThat(heights[0]).isGreaterThanOrEqualTo(heights[1]);
        assertThat(heights[1]).isGreaterThan(20);
    }

    // IF the "editable" chip made the translation's label row taller and the hint stood under the translation only,
    // THEN the two boxes would start and end at different heights (W-18); both share one top and one height and the
    // hint sits under the pair.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void compare_englishAndUkrainianInterface_boxesShareTopAndHeight(final String language) throws Exception {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(960, 640);

        openDeskWith(ReviewDeskFixtures.sixToReview(), List.of());

        final Bounds source = drawnBounds("review-source");
        final Bounds target = drawnBounds("review-target");
        assertThat(source.getMinY()).as("top").isCloseTo(target.getMinY(), within(0.5));
        assertThat(source.getHeight()).as("height").isCloseTo(target.getHeight(), within(0.5));
        final Bounds strip = drawnBounds("review-mark-strip");
        assertThat(strip.getMinY()).as("hint below the pair").isGreaterThanOrEqualTo(target.getMaxY());
        assertThat(strip.getMinX()).as("hint from the source's edge").isCloseTo(source.getMinX(), within(0.5));
        assertThat(strip.getMaxX()).as("hint to the target's edge").isCloseTo(target.getMaxX(), within(0.5));
    }

    // IF the readable view kept a fixed pixel height, THEN it showed the clipped top of a third line (W-19); its
    // height is a whole number of lines.
    @Test
    void readable_threeLinesOfText_showsWholeLinesOnly() throws Exception {
        openDeskWith(List.of(ReviewFixtures.ofLines(3)), List.of());

        assertShowsLines("review-source-preview", 3);
        assertShowsLines("review-target-preview", 3);
    }

    // A longer text grows the view to four whole lines and scrolls the rest.
    @Test
    void readable_sixLinesOfText_showsFourWholeLines() throws Exception {
        openDeskWith(List.of(ReviewFixtures.ofLines(6)), List.of());

        assertShowsLines("review-source-preview", 4);
        assertShowsLines("review-target-preview", 4);
    }

    // IF the editors shared what the readable view gives up or takes, THEN they would jump from one segment to the
    // next.
    @Test
    void editors_shortThenLongSegment_keepTheirHeight() throws Exception {
        resizeScene(1100, 860);
        openDeskWith(List.of(ReviewFixtures.ofLines(1), ReviewFixtures.ofLines(6)), List.of());
        final double shortHeight = drawnBounds("review-target").getHeight();

        selectRow(1, "ch9 · p06");

        assertThat(drawnBounds("review-target").getHeight()).isCloseTo(shortHeight, within(0.5));
    }

    // IF a chip or a marked word stood taller than the text line, THEN its line would be taller than the others and a
    // height counted in lines would cut the last one; every line of the flow has the font's line height.
    @Test
    void readable_evidenceMarkAndChips_everyLineHasTheFontLineHeight() throws Exception {
        openDeskWith(List.of(ReviewFixtures.withEvidence()), List.of());

        final double[] measured = fx(() -> {
            final TextFlow flow = (TextFlow) required("review-target-preview");
            return new double[] {flow.prefHeight(flow.getWidth()), lineHeight(flow)};
        });
        final double lines = Math.rint(measured[0] / measured[1]);
        assertThat(lines).isGreaterThanOrEqualTo(1);
        assertThat(measured[0]).isCloseTo(lines * measured[1], within(0.5));
    }

    private void assertShowsLines(final String flowId, final int lines) {
        final double[] measured = fx(() -> {
            final TextFlow flow = (TextFlow) required(flowId);
            final ScrollHost host = ScrollHost.around(flow).orElseThrow();
            return new double[] {host.getViewportBounds().getHeight(), lineHeight(flow)};
        });
        assertThat(measured[0]).as(flowId).isCloseTo(lines * measured[1], within(1.0));
    }

    private static double lineHeight(final TextFlow flow) {
        final Text probe = new Text("Ag");
        probe.setFont(((Text) flow.lookup(".flow-text")).getFont());
        return probe.getLayoutBounds().getHeight();
    }

    // IF the readable view, the tab and the prompt each scrolled beside the desk's own bar, THEN three bars stood in a
    // row at the right edge (W-20); with an ordinary segment open and the note panel closed only the desk's bar shows.
    @Test
    void desk_ordinarySegmentSmallestWindow_showsOneVerticalBar() throws Exception {
        resizeScene(960, 640);

        openDeskWith(ReviewDeskFixtures.sixToReview(), List.of());

        final long bars = fx(() -> required(DESK).lookupAll(".scroll-bar").stream()
                .map(ScrollBar.class::cast)
                .filter(bar -> bar.getOrientation() == Orientation.VERTICAL)
                .filter(ReviewDeskLayoutTest::isDrawn)
                .count());
        assertThat(bars).isLessThanOrEqualTo(1);
    }

    private static boolean isDrawn(final Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return true;
    }
}
