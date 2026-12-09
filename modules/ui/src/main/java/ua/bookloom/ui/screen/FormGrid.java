package ua.bookloom.ui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.control.LayoutClass;

/**
 * Labelled rows in two aligned columns, where a row can be hidden as a whole without leaving a gap.
 *
 * <p>While the form is too narrow for the label column beside its widest control's minimum, every label sits above
 * its control instead, so no control is cut at the right edge of a narrow window, whatever its words in the display
 * language; the decision is {@link LayoutClass#isNarrow}, the rule every responsive part follows. Nothing is logged in
 * layout: it runs on every pass.
 *
 * <p>Beside its control a label is centred on the row's first control, not on the whole cell: a cell is often a field
 * with a hint or a note under it, and a label centred on that box would stand between the field and the hint. Neither
 * rises above its row: when a label is taller than the top half of that control, the cell moves down instead.
 */
final class FormGrid extends Region {

    private static final double LABEL_WIDTH = 190;
    private static final double GAP = 10;
    private static final double COLUMN_GAP = GAP + GAP;
    private static final double LABEL_ABOVE_GAP = 4;

    /** A row: its label and its control, shown or hidden together. */
    record Row(Label label, Node control) {

        void show(final boolean shown) {
            for (final Node node : new Node[] {label, control}) {
                node.setVisible(shown);
                node.setManaged(shown);
            }
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private boolean stacked;

    /** Adds a row under the last one. */
    Row row(final String label, final Node control) {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(control, "control");
        final Label text = new Label(label);
        text.getStyleClass().add("muted");
        text.setWrapText(true);
        getChildren().addAll(text, control);
        final Row row = new Row(text, control);
        rows.add(row);
        return row;
    }

    /**
     * Whether the last layout put each label above its control.
     *
     * @return {@code true} if the labels sat above the controls, {@code false} if they sat beside them
     */
    // test seam: the layout's stacked state, which no node or pseudo-class shows
    boolean isStacked() {
        return stacked;
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(final double height) {
        return horizontalInsets() + widestControlMinimum();
    }

    @Override
    protected double computePrefWidth(final double height) {
        final double widest = shown().stream()
                .mapToDouble(row -> row.control().prefWidth(-1))
                .max()
                .orElse(0);
        return horizontalInsets() + LABEL_WIDTH + COLUMN_GAP + widest;
    }

    @Override
    protected double computePrefHeight(final double width) {
        final double inner = (width < 0 ? computePrefWidth(-1) : width) - horizontalInsets();
        final boolean stack = isStackedAt(inner);
        double height = 0;
        for (final Row row : shown()) {
            height += rowHeight(row, inner, stack) + GAP;
        }
        final Insets insets = getInsets();
        return insets.getTop() + Math.max(0, height - GAP) + insets.getBottom();
    }

    @Override
    protected void layoutChildren() {
        final Insets insets = getInsets();
        final double inner = getWidth() - horizontalInsets();
        stacked = isStackedAt(inner);
        double y = insets.getTop();
        for (final Row row : shown()) {
            y += placeRow(row, insets.getLeft(), y, inner) + GAP;
        }
    }

    // Lays one row out at the top edge y and answers its height.
    private double placeRow(final Row row, final double x, final double y, final double inner) {
        final Label label = row.label();
        final Node control = row.control();
        if (stacked) {
            final double labelHeight = label.prefHeight(inner);
            label.resizeRelocate(x, y, inner, labelHeight);
            final double controlWidth = controlWidth(control, inner);
            final double controlY = y + labelHeight + LABEL_ABOVE_GAP;
            control.resizeRelocate(x, controlY, controlWidth, control.prefHeight(controlWidth));
            return labelHeight + LABEL_ABOVE_GAP + control.prefHeight(controlWidth);
        }
        final double controlWidth = controlWidth(control, inner - LABEL_WIDTH - COLUMN_GAP);
        final double controlHeight = control.prefHeight(controlWidth);
        control.resizeRelocate(x + LABEL_WIDTH + COLUMN_GAP, y, controlWidth, controlHeight);
        // The first control's place inside the cell is known only once the cell has laid its children out.
        if (control instanceof Parent cell) {
            cell.layout();
        }
        final double labelHeight = label.prefHeight(LABEL_WIDTH);
        final double centreGap = anchorCentre(control, controlHeight) - labelHeight / 2;
        control.relocate(control.getLayoutX(), y + Math.max(0, -centreGap));
        label.resizeRelocate(x, y + Math.max(0, centreGap), LABEL_WIDTH, labelHeight);
        return sideHeight(controlHeight, labelHeight, centreGap);
    }

    private double rowHeight(final Row row, final double inner, final boolean stack) {
        final Label label = row.label();
        final Node control = row.control();
        if (stack) {
            return label.prefHeight(inner) + LABEL_ABOVE_GAP + control.prefHeight(controlWidth(control, inner));
        }
        final double controlHeight = control.prefHeight(controlWidth(control, inner - LABEL_WIDTH - COLUMN_GAP));
        final double labelHeight = label.prefHeight(LABEL_WIDTH);
        return sideHeight(controlHeight, labelHeight, anchorCentre(control, controlHeight) - labelHeight / 2);
    }

    // A positive centre gap moves the label down to the first control's centre; a negative one (a label taller than
    // that control's top half, two lines in Ukrainian) moves the cell down instead, so the row never starts higher.
    private static double sideHeight(final double controlHeight, final double labelHeight, final double centreGap) {
        return Math.max(Math.max(0, -centreGap) + controlHeight, Math.max(0, centreGap) + labelHeight);
    }

    // The centre of the row's first control, measured from the top of its cell.
    private static double anchorCentre(final Node cell, final double cellHeight) {
        return firstControl(cell)
                .filter(anchor -> !anchor.equals(cell))
                .map(anchor -> offsetIn(cell, anchor) + heightOf(anchor) / 2)
                .orElse(cellHeight / 2);
    }

    // Depth first, the first shown control; a control is not looked into (a combo box's editor is its own).
    private static Optional<Node> firstControl(final Node node) {
        if (node instanceof Control) {
            return Optional.of(node);
        }
        if (!(node instanceof Parent parent)) {
            return Optional.empty();
        }
        return parent.getChildrenUnmodifiable().stream()
                .filter(child -> child.isVisible() && child.isManaged())
                .map(FormGrid::firstControl)
                .flatMap(Optional::stream)
                .findFirst();
    }

    // Read from the last layout; before the first one every offset is 0, the top of the cell.
    private static double offsetIn(final Node cell, final Node anchor) {
        double offset = 0;
        for (@Nullable Node at = anchor; at != null && !at.equals(cell); at = at.getParent()) {
            offset += at.getLayoutY();
        }
        return offset;
    }

    private static double heightOf(final Node anchor) {
        final double laidOut = anchor.getLayoutBounds().getHeight();
        return laidOut > 0 ? laidOut : anchor.prefHeight(-1);
    }

    // A control fills its column up to its own maximum, and never goes below its minimum.
    private static double controlWidth(final Node control, final double column) {
        final double bounded = Math.min(column, control.maxWidth(-1));
        return Math.max(control.minWidth(-1), bounded);
    }

    // Read by computePrefHeight and layoutChildren alike, without changing the held state.
    private boolean isStackedAt(final double inner) {
        final double sideBySide = LABEL_WIDTH + COLUMN_GAP + widestControlMinimum();
        return LayoutClass.isNarrow(stacked, inner, sideBySide);
    }

    private double widestControlMinimum() {
        return shown().stream()
                .mapToDouble(row -> row.control().minWidth(-1))
                .max()
                .orElse(0);
    }

    private List<Row> shown() {
        return rows.stream().filter(row -> row.control().isManaged()).toList();
    }

    private double horizontalInsets() {
        final Insets insets = getInsets();
        return insets.getLeft() + insets.getRight();
    }
}
