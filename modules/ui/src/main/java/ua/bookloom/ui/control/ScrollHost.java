package ua.bookloom.ui.control;

import java.util.Objects;
import java.util.Optional;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;

/**
 * The one scroll pane of the interface: every screen, Settings tab, dialog body and detail pane that can hold more
 * than its viewport scrolls through it, in code ({@code new ScrollHost(content)}) and in FXML ({@code <ScrollHost>}).
 *
 * <p>It scrolls down, never across: its content is fitted to its width, so wrapped text wraps instead of running out
 * of sight, and the vertical bar shows whenever the content is taller than the viewport. A place that must fill the
 * height it is given (a form with a pinned footer, a split) also fits to the height; it still scrolls as soon as its
 * content's minimum is taller. The wheel and the trackpad move it through {@link SmoothScroll}, installed once on the
 * shell.
 *
 * <p>A pane that is not one of these — a tab's content laid out straight into the tab — is clipped by the tab and
 * cannot be scrolled at all, which is why a Settings tab holds its content in one, and the source guard checks that no
 * other class builds a scroll pane of its own.
 */
public class ScrollHost extends ScrollPane {

    /** An empty host, for FXML, which sets the content afterwards. */
    public ScrollHost() {
        configure();
    }

    /**
     * A host for {@code content}.
     *
     * @param content what scrolls; its width follows the host's
     */
    public ScrollHost(final Node content) {
        super(content);
        configure();
    }

    private void configure() {
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
    }

    /**
     * The host that scrolls {@code node}.
     *
     * @param node a node inside a screen, a tab or a dialog body
     * @return the nearest host around it if found, or empty if none holds it
     */
    public static Optional<ScrollHost> around(final Node node) {
        Parent at = Objects.requireNonNull(node, "node").getParent();
        while (at != null && !(at instanceof ScrollHost)) {
            at = at.getParent();
        }
        return Optional.ofNullable((ScrollHost) at);
    }

    /**
     * Scrolls so that {@code target} starts at the top of the viewport, or as near as the content allows, once the
     * pending layout has placed it; nothing moves while all the content fits.
     *
     * @param target a node inside this host's content
     */
    public void reveal(final Node target) {
        Objects.requireNonNull(target, "target");
        Platform.runLater(() -> {
            final Node content = getContent();
            final double height = content.getBoundsInLocal().getHeight();
            final double view = getViewportBounds().getHeight();
            if (height > view) {
                final double top = target.localToScene(target.getBoundsInLocal())
                                .getMinY()
                        - content.localToScene(content.getBoundsInLocal()).getMinY();
                setVvalue(Math.clamp(top / (height - view), 0, 1));
            }
        });
    }
}
