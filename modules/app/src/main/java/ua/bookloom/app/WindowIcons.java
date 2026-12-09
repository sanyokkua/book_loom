package ua.bookloom.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Puts the BookLoom icon on a window, so the title bar and task bar on Linux and Windows show it instead of the
 * default Java picture. macOS takes the Dock icon from the app bundle and ignores these.
 *
 * <p>No logger: the start-failure window calls this before logging is set up.
 */
// Checkstyle reads the source before Lombok adds the private constructor.
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WindowIcons {

    /** The sizes the systems pick from; the 512 file is only for Linux packaging. */
    private static final List<Integer> SIZES = List.of(16, 32, 48, 64, 128, 256);

    /**
     * Replaces the stage's icons with the six BookLoom sizes.
     *
     * @param stage the window; called on the FX Application Thread
     */
    public static void apply(final Stage stage) {
        Objects.requireNonNull(stage, "stage");
        stage.getIcons().setAll(SIZES.stream().map(WindowIcons::load).toList());
    }

    private static Image load(final int size) {
        final String name = "icon/bookloom-" + size + ".png";
        try (InputStream in = WindowIcons.class.getResourceAsStream(name)) {
            return new Image(Objects.requireNonNull(in, () -> "missing resource " + name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
