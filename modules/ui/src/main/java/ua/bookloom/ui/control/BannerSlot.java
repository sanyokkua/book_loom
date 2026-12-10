package ua.bookloom.ui.control;

import java.util.Objects;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import ua.bookloom.ui.state.ShellBanners;

/**
 * The strip between the toolbar and the scrolling content that shows the banners {@link ShellBanners} holds.
 *
 * <p>It has no height while it is empty: its padding belongs to the {@code filled} style class, which it carries only
 * while a banner is shown. Nothing is logged here; the holder logs what is published, and the width follow below runs
 * on every layout pass.
 *
 * <p>The slot ends where the cards below it end: the content's scroll bar takes room from the cards only, so the slot
 * gives the same width up as a right margin. While it is filled the content's own top padding is cut by the slot's
 * bottom padding, so the first card stays as far under the banner as it is under the toolbar at rest.
 */
public final class BannerSlot extends VBox {

    private static final String FILLED = "filled";
    private static final String BANNER_ABOVE = "banner-above";

    /**
     * Builds the slot and keeps its children equal to the holder's banners.
     *
     * @param banners what is pinned; the slot follows it for as long as it lives
     * @param content the scrolling page below the slot, whose scroll bar width the slot leaves out; it has no padding
     *     of its own, so the width less the viewport's is the bar's
     */
    public BannerSlot(final ShellBanners banners, final ScrollPane content) {
        Objects.requireNonNull(banners, "banners");
        Objects.requireNonNull(content, "content");
        setId("shell-banners");
        getStyleClass().add("shell-banners");
        // The content below gives way, never the banners: a squeezed slot cut a long line to one row.
        setMinHeight(USE_PREF_SIZE);
        final ListChangeListener<Node> follow = change -> {
            getChildren().setAll(banners.banners());
            markFilled(!getChildren().isEmpty());
            markBannerAbove(content, !getChildren().isEmpty());
        };
        banners.banners().addListener(follow);
        follow.onChanged(null);
        content.widthProperty().addListener(observable -> leaveBarWidthOut(content));
        content.viewportBoundsProperty().addListener(observable -> leaveBarWidthOut(content));
        leaveBarWidthOut(content);
    }

    // The scroll pane's width and viewport change while the column lays it out, and a margin set then asks the column
    // for a layout JavaFX drops: the column stayed marked dirty under a clean window, so later requests from inside
    // the page found it dirty, stopped there, and the page drew half-updated. A new margin is set after the pass.
    private void leaveBarWidthOut(final ScrollPane content) {
        final double bar =
                Math.max(0, content.getWidth() - content.getViewportBounds().getWidth());
        final Insets now = VBox.getMargin(this);
        if (now != null && now.getRight() == bar) {
            return;
        }
        Platform.runLater(() -> VBox.setMargin(this, new Insets(0, bar, 0, 0)));
    }

    private static void markBannerAbove(final ScrollPane content, final boolean above) {
        if (above != content.getStyleClass().contains(BANNER_ABOVE)) {
            if (above) {
                content.getStyleClass().add(BANNER_ABOVE);
            } else {
                content.getStyleClass().remove(BANNER_ABOVE);
            }
        }
    }

    private void markFilled(final boolean filled) {
        if (filled != getStyleClass().contains(FILLED)) {
            if (filled) {
                getStyleClass().add(FILLED);
            } else {
                getStyleClass().remove(FILLED);
            }
        }
    }
}
