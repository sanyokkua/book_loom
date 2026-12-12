package ua.bookloom.ui.control;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.Region;
import lombok.extern.slf4j.Slf4j;

/**
 * The one width function of the results list. The headings and every row place their columns by it, so a heading stands
 * over its column at any width: a {@code ListCell} cannot share a {@code GridPane} with the headings above the list.
 * The After column has one width on every row, so the field and the kind words after it line up.
 */
@Slf4j
final class ResultColumns {

    /** The room left and right of a row's first and last column. */
    static final double PAD = 8;

    private static final double GAP = 8;
    // A text column gives up to half its width in a narrow window (the 944 px dialog fits the row with Why); its
    // whole text is its tooltip.
    private static final double MIN_SHARE = 0.5;

    /** The columns, left to right; a fixed one keeps its width, a text one shares the room left. */
    private enum Column {
        TERM(150, true),
        CHANGE(100, false),
        BEFORE(200, true),
        AFTER(190, false),
        TAG(120, true),
        WHY(170, true),
        ACTION(100, false);

        private final double width;
        private final boolean flexible;

        Column(final double width, final boolean flexible) {
            this.width = width;
            this.flexible = flexible;
        }
    }

    private final List<Column> columns;
    private final double fixed;
    private final double weights;

    ResultColumns(final boolean hasReasons) {
        this.columns = Arrays.stream(Column.values())
                .filter(column -> hasReasons || column != Column.WHY)
                .toList();
        this.fixed = columns.stream()
                        .filter(column -> !column.flexible)
                        .mapToDouble(column -> column.width)
                        .sum()
                + GAP * (columns.size() - 1);
        this.weights = columns.stream()
                .filter(column -> column.flexible)
                .mapToDouble(column -> column.width)
                .sum();
    }

    /** How many columns a row holds: Term, Change, Before, After, the kind words, Why when present, and the action. */
    int count() {
        return columns.size();
    }

    /**
     * The width of each column, left to right, inside {@code inner} pixels. Below the least width the text columns
     * stop shrinking and the row is clipped on the right rather than its columns overlapping.
     */
    double[] widths(final double inner) {
        final double share = Math.max(MIN_SHARE, (inner - fixed) / weights);
        return columns.stream()
                .mapToDouble(column -> column.flexible ? column.width * share : column.width)
                .toArray();
    }

    /**
     * Keeps the headings over the rows: their row is as wide as the list, while the rows lose the list's insets and,
     * while it shows, the vertical scroll bar.
     */
    static void followList(final ListView<?> list, final Region heads) {
        if (list.getSkin() != null) {
            watch(list, heads);
        } else {
            list.skinProperty().addListener((observed, was, skin) -> {
                if (skin != null && was == null) {
                    watch(list, heads);
                }
            });
        }
    }

    private static void watch(final ListView<?> list, final Region heads) {
        final ScrollBar bar = list.lookupAll(".scroll-bar").stream()
                .filter(ScrollBar.class::isInstance)
                .map(ScrollBar.class::cast)
                .filter(found -> found.getOrientation() == Orientation.VERTICAL)
                .findFirst()
                .orElse(null);
        log.debug("results headings follow the list: scroll bar found {}", bar != null);
        // The bar shows and sizes while the list lays out, after the headings above it were laid out; padding set then
        // asks for a layout JavaFX drops, so the headings kept the old padding. A new padding is set after the pass.
        final Runnable sync = () -> {
            final Insets edge = list.getInsets();
            final double barWidth = bar != null && bar.isVisible() ? bar.getWidth() : 0;
            final Insets padding = new Insets(0, PAD + edge.getRight() + barWidth, 0, PAD + edge.getLeft());
            if (!padding.equals(heads.getPadding())) {
                Platform.runLater(() -> heads.setPadding(padding));
            }
        };
        list.insetsProperty().addListener((observed, was, now) -> sync.run());
        if (bar != null) {
            bar.visibleProperty().addListener((observed, was, now) -> sync.run());
            bar.widthProperty().addListener((observed, was, now) -> sync.run());
        }
        sync.run();
    }

    /** A line laid out in the columns: one child per column, each centred on the line's height. */
    static final class ColumnRow extends Region {

        private final ResultColumns columns;

        ColumnRow(final ResultColumns columns, final Node... cells) {
            this.columns = Objects.requireNonNull(columns, "columns");
            getChildren().addAll(cells);
            setPadding(new Insets(0, PAD, 0, PAD));
        }

        @Override
        protected double computeMinWidth(final double height) {
            return snappedLeftInset() + snappedRightInset() + columns.fixed + columns.weights * MIN_SHARE;
        }

        // A row asks for no more than its least width and fills the width it is given: asking for more made each list
        // cell wider than the list, so its right columns ran out of sight.
        @Override
        protected double computePrefWidth(final double height) {
            return computeMinWidth(height);
        }

        @Override
        protected double computePrefHeight(final double width) {
            final double tallest = getChildren().stream()
                    .mapToDouble(child -> child.prefHeight(-1))
                    .max()
                    .orElse(0);
            return snappedTopInset() + snappedBottomInset() + tallest;
        }

        @Override
        protected void layoutChildren() {
            final double top = snappedTopInset();
            final double height = getHeight() - top - snappedBottomInset();
            final double[] widths = columns.widths(getWidth() - snappedLeftInset() - snappedRightInset());
            double x = snappedLeftInset();
            for (int index = 0; index < widths.length; index++) {
                layoutInArea(
                        getChildren().get(index),
                        x,
                        top,
                        widths[index],
                        height,
                        0,
                        Insets.EMPTY,
                        true,
                        false,
                        HPos.LEFT,
                        VPos.CENTER);
                x += widths[index] + GAP;
            }
        }
    }
}
