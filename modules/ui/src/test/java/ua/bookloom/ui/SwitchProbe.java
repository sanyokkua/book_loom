package ua.bookloom.ui;

import javafx.scene.Node;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.controlsfx.control.ToggleSwitch;

/** Where a switch draws its thumb, so a test can tell whether a group of switches lines up. */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SwitchProbe {

    /** The x, in scene coordinates, of the left edge of the switch's thumb area; runs on the FX thread itself. */
    public static double thumbX(final ToggleSwitch toggle) {
        return ThemeTestSupport.onFx(() -> {
            final Node area = toggle.lookup(".thumb-area");
            return area.localToScene(area.getBoundsInLocal()).getMinX();
        });
    }
}
