package ua.bookloom.ui.control;

import java.util.Objects;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/**
 * The review panel's two panes side by side: the source, which cannot be changed, and the target, which can, with an
 * optional hint under the pair.
 *
 * <p>The two boxes start at one top and share one height: the source's label row holds an invisible twin of the
 * target's chip, so the chip never makes one row taller, and the hint stands under both boxes, never under one.
 *
 * <p>Both show the segment's formatting marks as typed {@code ⟦N⟧} characters, so an edit keeps the bold and the links
 * where they were. No masking or restoring happens here; the caller sets the texts and
 * reads the target back as the person left it.
 */
public final class ComparePanes extends VBox {

    private static final double SPACING = 12;
    private static final double PANE_SPACING = 6;
    private static final int ROWS = 5;

    private final TextArea source = area("review-source", false);
    private final TextArea target = area("review-target", true);

    /**
     * Builds the two panes.
     *
     * @param sourceName the heading of the source pane, already translated
     * @param targetName the heading of the target pane, already translated
     * @param messages the catalogue the mark on the target pane is worded from
     */
    public ComparePanes(
            final ObservableValue<String> sourceName,
            final ObservableValue<String> targetName,
            final Messages messages) {
        Objects.requireNonNull(sourceName, "sourceName");
        Objects.requireNonNull(targetName, "targetName");
        Objects.requireNonNull(messages, "messages");
        super(SPACING);
        final Label mark = new Label();
        mark.setId("review-editable-mark");
        mark.getStyleClass().add("chip");
        // The mark follows whether the target can be typed into, so it never promises an edit a run is locking out.
        target.editableProperty().addListener((observed, was, now) -> showMark(mark, now, messages));
        showMark(mark, target.isEditable(), messages);
        final HBox pair = new HBox(
                SPACING,
                pane("review-source-head", sourceName, twinOf(mark), source),
                pane("review-target-head", targetName, mark, target));
        VBox.setVgrow(pair, Priority.ALWAYS);
        getChildren().add(pair);
    }

    /**
     * The source pane.
     *
     * @return the read-only text area holding the segment's masked source
     */
    public TextArea source() {
        return source;
    }

    /**
     * The target pane.
     *
     * @return the editable text area holding the masked target
     */
    public TextArea target() {
        return target;
    }

    /**
     * Puts a node under both panes, so a hint as tall as its wording never makes one box shorter than the other.
     *
     * @param hint the node to show under the pair
     */
    public void hint(final Node hint) {
        getChildren().add(Objects.requireNonNull(hint, "hint"));
    }

    // Takes the chip's height in the source's label row, gives up its width first, and is never seen, read or focused.
    private static Label twinOf(final Label mark) {
        final Label twin = new Label();
        twin.setMinWidth(0);
        twin.setId("review-source-head-pad");
        // The border is drawn only with a colour, so the twin takes one too, or its row stands two pixels lower.
        twin.getStyleClass().addAll("chip", "chip-neutral");
        twin.textProperty().bind(mark.textProperty());
        twin.setVisible(false);
        twin.setMouseTransparent(true);
        twin.setFocusTraversable(false);
        return twin;
    }

    private static void showMark(final Label mark, final boolean editable, final Messages messages) {
        mark.setText(messages.get(editable ? MessageKey.REVIEW_EDITABLE : MessageKey.REVIEW_READ_ONLY));
        mark.getStyleClass().removeAll("chip-ok", "chip-neutral");
        mark.getStyleClass().add(editable ? "chip-ok" : "chip-neutral");
    }

    private static TextArea area(final String id, final boolean editable) {
        final TextArea area = TabMovesFocus.install(new TextArea());
        area.setId(id);
        area.setEditable(editable);
        area.setWrapText(true);
        area.setPrefRowCount(ROWS);
        area.setMinWidth(0);
        area.getStyleClass().add("brief-input");
        VBox.setVgrow(area, Priority.ALWAYS);
        return area;
    }

    private static VBox pane(
            final String headId, final ObservableValue<String> heading, final Label mark, final TextArea body) {
        final Label head = new Label();
        head.setId(headId);
        head.getStyleClass().add("stat-caption");
        head.textProperty().bind(heading);
        final Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        final HBox header = new HBox(PANE_SPACING, head, spacer, mark);
        final VBox pane = new VBox(PANE_SPACING, header, body);
        pane.setPrefWidth(0);
        pane.setMinWidth(0);
        HBox.setHgrow(pane, Priority.ALWAYS);
        return pane;
    }
}
