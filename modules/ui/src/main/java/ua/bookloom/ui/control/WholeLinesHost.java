package ua.bookloom.ui.control;

import java.util.Objects;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * A scroll host for one text flow that is as tall as the flow's lines, up to a number of lines, and scrolls the rest;
 * its height is always a whole number of lines, so it never shows the clipped top of the next one.
 *
 * <p>The line height is the font's, read from the flow's first plain text. It holds only while no inline node stands
 * taller than a text line, which is why the readable view's chips and marks carry no vertical border. Measuring logs
 * nothing, as it runs on every layout pass.
 */
public final class WholeLinesHost extends ScrollHost {

    private final TextFlow flow;
    private final int maxLines;

    /**
     * A host for {@code flow}.
     *
     * @param flow the text it scrolls
     * @param maxLines how many lines it grows to before it scrolls; at least 1
     */
    public WholeLinesHost(final TextFlow flow, final int maxLines) {
        super(Objects.requireNonNull(flow, "flow"));
        if (maxLines < 1) {
            throw new IllegalArgumentException("maxLines must be at least 1: " + maxLines);
        }
        this.flow = flow;
        this.maxLines = maxLines;
        setMinHeight(Region.USE_PREF_SIZE);
        setMaxHeight(Region.USE_PREF_SIZE);
        setFocusTraversable(false);
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefHeight(final double width) {
        final double sides = snappedLeftInset() + snappedRightInset();
        final double inner = width < 0 ? -1 : Math.max(0, width - sides);
        final double line = lineHeight();
        final long lines = Math.clamp(Math.round(flow.prefHeight(inner) / line), 1, maxLines);
        return lines * line + snappedTopInset() + snappedBottomInset();
    }

    private double lineHeight() {
        final Text probe = new Text("Ag");
        probe.setFont(fontOfFlow());
        return probe.getLayoutBounds().getHeight();
    }

    private Font fontOfFlow() {
        for (final Node child : flow.getChildren()) {
            if (child instanceof Text text) {
                return text.getFont();
            }
        }
        return Font.getDefault();
    }
}
