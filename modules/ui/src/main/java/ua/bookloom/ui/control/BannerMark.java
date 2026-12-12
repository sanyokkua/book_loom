package ua.bookloom.ui.control;

import java.util.Objects;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.scene.control.Labeled;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.javafx.FontIcon;
import ua.bookloom.ui.notify.Severity;
import ua.bookloom.ui.state.Tone;

/**
 * A banner's mark: the icon of its tone, from the icon set the navigation uses, in a box as high as the first line of
 * the words it marks, so the icon stands centred on that line however many lines follow.
 */
@Slf4j
public final class BannerMark extends StackPane {

    private final FontIcon icon = new FontIcon();
    // One line of the followed label's font, measured the way its skin draws its first line.
    private final Text ruler = ruler();
    private final InvalidationListener measure = observed -> measure();
    private @Nullable Labeled followed;

    /**
     * Builds the mark of a tone.
     *
     * @param tone the banner's tone
     */
    public BannerMark(final Tone tone) {
        getStyleClass().add("banner-mark");
        icon.getStyleClass().add("banner-icon");
        // The words wrap; the mark never gives way to them (squeezed, it showed as "…" in a narrow dialog).
        setMinWidth(Region.USE_PREF_SIZE);
        getChildren().add(icon);
        setTone(tone);
    }

    /**
     * Shows the icon of another tone.
     *
     * @param tone the new tone
     */
    public void setTone(final Tone tone) {
        icon.setIconCode(Severity.of(Objects.requireNonNull(tone, "tone")).icon());
    }

    /**
     * Makes the mark as high as the first line of {@code first}, measured again when its font or padding changes; the
     * label is expected to stand level with the mark's top, its words at its top.
     *
     * @param first the label whose first line the mark stands beside; following another one drops the previous one
     */
    public void follow(final Labeled first) {
        Objects.requireNonNull(first, "first");
        final Labeled previous = followed;
        if (first.equals(previous)) {
            return;
        }
        if (previous != null) {
            previous.fontProperty().removeListener(measure);
            previous.insetsProperty().removeListener(measure);
        }
        log.debug("banner mark follows {}", first.getId());
        followed = first;
        first.fontProperty().addListener(measure);
        first.insetsProperty().addListener(measure);
        measure();
    }

    // A label's skin draws its words with these bounds, which are taller than a plain text's.
    private static Text ruler() {
        final Text ruler = new Text("X");
        ruler.setBoundsType(TextBoundsType.LOGICAL_VERTICAL_CENTER);
        return ruler;
    }

    // The label's top padding above the box and one line's height in it: the icon, centred in the box, is centred on
    // the line. Nothing is logged here: this runs whenever the label is styled.
    private void measure() {
        // Only the listener calls this, and it is added after a label is followed.
        final Labeled line = Objects.requireNonNull(followed, "followed");
        ruler.setFont(line.getFont());
        final double top = line.getInsets().getTop();
        final double height = top + ruler.getLayoutBounds().getHeight();
        setPadding(new Insets(top, 0, 0, 0));
        setMinHeight(height);
        setPrefHeight(height);
        setMaxHeight(height);
    }
}
