package ua.bookloom.ui;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Reads the footer rule of the dialogs (one filled main button, rightmost; the button that leaves without acting
 * outlined; red only for what discards): the footer buttons of every drawn dialog, left to right as they are laid out,
 * and the look each one is given.
 */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class FooterRule {

    static final String PRIMARY = "btn-primary";
    static final String SECONDARY = "btn-secondary";
    static final String DANGER = "btn-danger-outline";

    // The keep-things-as-they-are answers a footer places as OTHER, not CANCEL_CLOSE, because Escape is not theirs.
    private static final Set<String> KEEP_IDS = Set.of("leave-keep", "test-close-keep", "model-pick-not-now");

    /**
     * The buttons of every drawn dialog footer under {@code root}, disabled ones included, ordered by their left edge
     * in the scene. FX thread only.
     *
     * @return never null; empty when no dialog is drawn
     */
    static List<Button> footer(final Node root) {
        return root.lookupAll(".dialog-card").stream()
                .filter(FooterRule::drawn)
                .flatMap(card -> card.lookupAll(".button-bar").stream())
                .flatMap(bar -> ((ButtonBar) bar).getButtons().stream())
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .filter(FooterRule::drawn)
                .sorted(Comparator.comparingDouble(
                        button -> button.localToScene(button.getBoundsInLocal()).getMinX()))
                .toList();
    }

    /**
     * The footer buttons that leave without acting: Cancel, Close and the keep answers.
     *
     * @return never null; empty when the footer has none
     */
    static List<Button> leaving(final List<Button> footer) {
        return footer.stream()
                .filter(button -> ButtonBar.getButtonData(button) == ButtonBar.ButtonData.CANCEL_CLOSE
                        || KEEP_IDS.contains(button.getId()))
                .toList();
    }

    /** The button's look: its {@code btn-*} style classes, joined, such as {@code btn-secondary}. */
    static String look(final Button button) {
        return button.getStyleClass().stream()
                .filter(styleClass -> styleClass.startsWith("btn-"))
                .collect(Collectors.joining(" "));
    }

    static boolean isPrimary(final Button button) {
        return button.getStyleClass().contains(PRIMARY);
    }

    private static boolean drawn(final Node node) {
        return Stream.iterate(node, Objects::nonNull, Node::getParent).allMatch(Node::isVisible);
    }
}
