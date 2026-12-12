package ua.bookloom.ui.control;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.ToggleButton;
import org.controlsfx.control.SegmentedButton;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.FxTestBase;
import ua.bookloom.ui.ThemeTestSupport;

/** The shown segment of a segmented control follows the value even before the control's skin exists. */
@SuppressWarnings("NullAway.Init")
class EnumSegmentsTest extends FxTestBase {

    private enum Pick {
        A,
        B
    }

    @Override
    public void start(final javafx.stage.Stage stage) {
        // Built off-screen: no scene, so no skin.
    }

    private record Built(ToggleButton a, ToggleButton b, ObjectProperty<Pick> value) {}

    private static Built build(final Pick initial) {
        final ToggleButton a = new ToggleButton("a");
        final ToggleButton b = new ToggleButton("b");
        final SegmentedButton segments = new SegmentedButton(a, b);
        final ObjectProperty<Pick> value = new SimpleObjectProperty<>(initial);
        new EnumSegments<>(segments.getToggleGroup(), Map.of(Pick.A, a, Pick.B, b), value, v -> {});
        return new Built(a, b, value);
    }

    // IF the segment were chosen through the group before the skin put its toggles there, THEN nothing is selected
    // and the control is drawn with no chosen segment until the first click.
    @Test
    void show_beforeTheSkinIsBuilt_selectsTheSegment() {
        final Built built = ThemeTestSupport.onFx(() -> build(Pick.B));

        assertThat(built.b().isSelected()).isTrue();
        assertThat(built.a().isSelected()).isFalse();
    }

    @Test
    void show_valueChangedLater_selectsTheNewSegment() {
        final Built built = ThemeTestSupport.onFx(() -> build(Pick.B));

        ThemeTestSupport.onFx(() -> {
            built.value().set(Pick.A);
            return null;
        });

        assertThat(built.a().isSelected()).isTrue();
        assertThat(built.b().isSelected()).isFalse();
    }
}
