package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import javafx.geometry.Bounds;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.ui.control.HowCountedPane;
import ua.bookloom.ui.state.ShellBanners;

/**
 * The acceptance class of group 9 (ui-polish): one assertion per cause shared by the audit's defects, so the polish is
 * not judged by eye only. Each task that closes a cause adds its case here.
 */
class UiPolishAcceptanceTest extends ShellTestBase {

    // IF the progress fold lacked the shared fold class, THEN Modena's grey title gradient shows on it alone.
    @Test
    void fold_howProgressIsCounted_hasTheFlatFoldClass() {
        final HowCountedPane fold =
                ThemeTestSupport.onFx(() -> new HowCountedPane("how-counted", EnglishMessages.create()));

        assertThat(fold.getStyleClass()).contains("import-fold");
    }

    // IF the banner slot ignored the content's scroll bar, THEN the banner would end 8 to 20 pixels right of the
    // cards below it (the screen is as wide as its cards and has none with no project);
    // at both widths the two right edges are the same x. The window is short so the bar shows.
    @ParameterizedTest
    @ValueSource(doubles = {1440, 1000})
    void bannerSlot_namesAndStyleAt1440And1000_endsWhereTheFirstCardEnds(final double width) {
        resizeScene(width, 160);
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));
        final Region banner = new Region();
        banner.setId("probe-banner");
        banner.setMinHeight(30);
        banner.setPrefHeight(30);
        onFx(() -> injector.getInstance(ShellBanners.class).publish("probe", banner));
        WaitForAsyncUtils.waitForFxEvents();

        final Bounds bannerBounds = sceneBounds("probe-banner");
        final Bounds card = sceneBounds("names-style-screen");

        assertThat(bannerBounds.getMaxX()).isEqualTo(card.getMaxX());
    }
}
