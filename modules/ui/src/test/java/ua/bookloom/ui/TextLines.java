package ua.bookloom.ui;

import javafx.scene.control.Labeled;
import javafx.scene.text.Text;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** How many lines a label draws its words on, read from the skin's text node; for fit tests. */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TextLines {

    /** The drawn height of the label's text over the height of one line in the same font; runs on the FX thread itself. */
    public static int of(final Labeled label) {
        return ThemeTestSupport.onFx(() -> {
            final Text drawn = (Text) label.lookup(".text");
            final Text oneLine = new Text("Xg");
            oneLine.setFont(drawn.getFont());
            return (int) Math.round(drawn.getLayoutBounds().getHeight()
                    / oneLine.getLayoutBounds().getHeight());
        });
    }
}
