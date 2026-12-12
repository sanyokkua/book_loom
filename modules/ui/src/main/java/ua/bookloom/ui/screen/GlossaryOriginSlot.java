package ua.bookloom.ui.screen;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;

/**
 * The room of a target's origin chip and its accept tick, as wide as the longest chip ("ймовірно") plus the tick, so
 * the translation field has one width in every row, whether or not its row shows a chip.
 */
final class GlossaryOriginSlot extends HBox {

    // Measured in the Ukrainian locale: the "ймовірно" chip (63.4 px), a 4 px gap and the tick button (31.3 px) take
    // 98.7 px.
    static final double WIDTH = 100;

    private static final double GAP = 4;

    GlossaryOriginSlot(final Node origin, final Node accept) {
        super(GAP, origin, accept);
        setAlignment(Pos.CENTER_LEFT);
        setMinWidth(WIDTH);
        setPrefWidth(WIDTH);
        setMaxWidth(WIDTH);
    }
}
