package ua.bookloom.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

/** The title bar and task bar on Linux and Windows show the BookLoom icon, not the default Java picture. */
class WindowIconsTest {

    @Test
    void apply_newStage_carriesSixSizes() throws Exception {
        FxToolkit.registerPrimaryStage();

        final List<Double> widths = onFx(() -> {
            final Stage stage = new Stage();
            WindowIcons.apply(stage);
            return stage.getIcons().stream().map(Image::getWidth).toList();
        });

        assertThat(widths).containsExactly(16.0, 32.0, 48.0, 64.0, 128.0, 256.0);
    }

    @Test
    void apply_stageWithIcons_replacesThem() throws Exception {
        FxToolkit.registerPrimaryStage();

        final int count = onFx(() -> {
            final Stage stage = new Stage();
            WindowIcons.apply(stage);
            WindowIcons.apply(stage);
            return stage.getIcons().size();
        });

        assertThat(count).isEqualTo(6);
    }

    private static <T> T onFx(final java.util.concurrent.Callable<T> action) throws Exception {
        return WaitForAsyncUtils.asyncFx(action).get();
    }
}
