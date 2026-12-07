package ua.bookloom.ui.control;

import java.util.Objects;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.state.Tone;

/**
 * A message strip: the icon of its role, a title and a text, in one of four roles, with room for extra detail and
 * actions.
 *
 * <p>The role is never the only carrier of meaning, because every banner also has its icon and its words. The setters
 * replace the words and the role in place, so a live banner changes without moving anything on screen. The title and
 * text nodes are addressable as {@code <id>-title} and {@code <id>-text}. The title is bold only over a text: a title
 * that stands alone is a whole sentence and is set in the regular weight.
 */
@Slf4j
public final class Banner extends HBox {

    private static final double TEXT_SPACING = 4;
    private static final String FAMILY = "banner";
    private static final PseudoClass ALONE = PseudoClass.getPseudoClass("alone");

    private final BannerMark mark;
    private final Label title = Wrapped.label("", "banner-title");
    private final Label text = Wrapped.label("", "banner-text");
    private final VBox column = new VBox(TEXT_SPACING, title, text);
    private Tone role;

    /**
     * Builds the banner.
     *
     * @param id the node id
     * @param role the look, and with it the icon
     * @param title the first line, bold when a text follows; empty for none
     * @param text the second line; empty for none
     */
    public Banner(final String id, final Tone role, final String title, final String text) {
        Objects.requireNonNull(id, "id");
        this.role = Objects.requireNonNull(role, "role");
        mark = new BannerMark(role);
        setId(id);
        this.title.setId(id + "-title");
        this.text.setId(id + "-text");
        // The words stand at the top of their labels, where the mark measures their first line.
        this.title.setAlignment(Pos.TOP_LEFT);
        this.text.setAlignment(Pos.TOP_LEFT);
        setAlignment(Pos.TOP_LEFT);
        getStyleClass().addAll(FAMILY, role.styleClass(FAMILY));
        // The words take the width the banner has and wrap in it, so a long line grows the banner instead of being cut.
        HBox.setHgrow(column, Priority.ALWAYS);
        column.setMinWidth(0);
        getChildren().addAll(mark, column);
        final InvalidationListener arrange = observed -> arrange();
        this.title.textProperty().addListener(arrange);
        this.text.textProperty().addListener(arrange);
        setTitle(title);
        setText(text);
        arrange();
        // A banner that appears on a screen already shown eases in, so the eye is drawn to it without a jump.
        visibleProperty().addListener((observed, was, now) -> {
            if (now && getScene() != null) {
                Motion.fadeIn(this, Motion.STANDARD);
            }
        });
    }

    /**
     * Replaces the look and the icon.
     *
     * @param newRole the role to paint
     */
    public void setRole(final Tone newRole) {
        Objects.requireNonNull(newRole, "newRole");
        final boolean changed = newRole != role;
        getStyleClass().remove(role.styleClass(FAMILY));
        getStyleClass().add(newRole.styleClass(FAMILY));
        mark.setTone(newRole);
        if (changed) {
            log.debug("banner {} turns from {} to {}", getId(), role, newRole);
        }
        role = newRole;
        if (changed && getScene() != null && isVisible()) {
            Motion.settle(this);
        }
    }

    /**
     * Replaces the first line; a blank one takes no room.
     *
     * @param value the new title
     */
    public void setTitle(final String value) {
        title.setText(Objects.requireNonNull(value, "value"));
    }

    /**
     * Replaces the second line; a blank one takes no room.
     *
     * @param value the new text
     */
    public void setText(final String value) {
        text.setText(Objects.requireNonNull(value, "value"));
    }

    /**
     * Makes the second line follow a value, for a text that changes with the state it tells about.
     *
     * @param value the words; a {@code null} or blank value takes no room
     */
    public void bindText(final ObservableValue<@Nullable String> value) {
        Objects.requireNonNull(value, "value");
        log.debug("banner {} text follows a value", getId());
        text.textProperty().bind(value);
    }

    /**
     * Adds a further node under the text, such as a code chip.
     *
     * @param detail the node to add
     */
    public void addDetail(final Node detail) {
        column.getChildren().add(Objects.requireNonNull(detail, "detail"));
    }

    /**
     * Adds an action button under the text.
     *
     * @param id the button's node id
     * @param label the visible, already translated text
     * @param action what pressing it does
     * @return the button, shown; the caller may hide it with {@link Visibility#show(javafx.scene.Node, boolean)}
     */
    public Button addAction(final String id, final String label, final Runnable action) {
        final Button button = button(id, label, action);
        column.getChildren().add(button);
        return button;
    }

    /**
     * Adds an action button at the banner's right edge, level with its first line.
     *
     * @param id the button's node id
     * @param label the visible, already translated text
     * @param action what pressing it does
     * @return the button, shown
     */
    public Button addTrailingAction(final String id, final String label, final Runnable action) {
        final Button button = button(id, label, action);
        addTrailing(button);
        return button;
    }

    /**
     * Adds a node at the banner's right edge, after the words, which keeps its own width.
     *
     * @param node the node, such as a close button
     */
    public void addTrailing(final Node node) {
        Objects.requireNonNull(node, "node");
        if (node instanceof Region region) {
            region.setMinWidth(Region.USE_PREF_SIZE);
        }
        getChildren().add(node);
    }

    private static Button button(final String id, final String label, final Runnable action) {
        Objects.requireNonNull(action, "action");
        final Button button = new Button(Objects.requireNonNull(label, "label"));
        button.setId(Objects.requireNonNull(id, "id"));
        button.getStyleClass().add("btn-secondary");
        button.setOnAction(event -> action.run());
        return button;
    }

    // Each line shows only with words; the mark stands beside the first line shown; a title alone is not bold.
    private void arrange() {
        final boolean hasTitle = hasWords(title);
        final boolean hasText = hasWords(text);
        Visibility.show(title, hasTitle);
        Visibility.show(text, hasText);
        mark.follow(hasTitle ? title : text);
        title.pseudoClassStateChanged(ALONE, hasTitle && !hasText);
    }

    private static boolean hasWords(final Label label) {
        final String words = label.getText();
        return words != null && !words.isBlank();
    }
}
