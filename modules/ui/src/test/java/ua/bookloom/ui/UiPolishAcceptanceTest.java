package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import javafx.geometry.Bounds;
import javafx.scene.control.Button;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.ui.control.HowCountedPane;
import ua.bookloom.ui.dialog.LeaveDialog;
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

    // IF the leave guard had no filled button, THEN Save would look no different from Keep editing and the hand would
    // not know where the confirming answer is.
    @Test
    void footer_leaveGuard_hasOnePrimaryAndItIsRightmost() {
        onFx(() -> injector.getInstance(LeaveDialog.class).askUnsaved(() -> {}, () -> {}));

        final List<Button> footer = ThemeTestSupport.onFx(() -> FooterRule.footer(scene.getRoot()));

        assertThat(footer).extracting(Button::getText).containsExactly("Keep editing", "Discard", "Save");
        assertThat(footer)
                .extracting(FooterRule::look)
                .containsExactly("btn-secondary", "btn-danger-outline", "btn-primary");
    }

    private void selectSettingsTab(final String id) {
        onFx(() -> shell.activate(ViewNames.SETTINGS));
        final TabPane tabs = (TabPane) required("settings-tabs");
        final Tab tab = tabs.getTabs().stream()
                .filter(each -> id.equals(each.getId()))
                .findFirst()
                .orElseThrow();
        onFx(() -> tabs.getSelectionModel().select(tab));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private double rightEdgeOn(final String tab, final String node) {
        selectSettingsTab(tab);
        return sceneBounds(node).getMaxX();
    }

    // IF a segmented control drew nothing as chosen until the first click, THEN a fresh installation would show
    // Automation with no sign of what is in force (S-01).
    @Test
    void segments_automationOnFreshData_showTheirChosenSegments() {
        selectSettingsTab("settings-tab-automation");

        assertThat(((ToggleButton) required("automation-review-unattended")).isSelected())
                .isTrue();
        assertThat(((ToggleButton) required("automation-quality-by-model")).isSelected())
                .isTrue();
    }

    // IF each single-card tab kept its own cap, THEN the cards of the tabs would end at 640, 760 and 860 px (S-05).
    @Test
    void settings_singleCardTabs_shareOneRightEdge() {
        resizeScene(1440, 700);

        final double appearance = rightEdgeOn("settings-tab-appearance", "settings-appearance-card");
        final double automation = rightEdgeOn("settings-tab-automation", "settings-automation-card");
        final double models = rightEdgeOn("settings-tab-models", "models-card");

        assertThat(List.of(appearance, automation))
                .allSatisfy(edge -> assertThat(edge).isCloseTo(models, within(0.5)));
    }

    // IF the two-card tabs had no limit of their own, THEN they would run past where Providers ends on a wide window.
    @Test
    void settings_twoCardTabs_endWhereProvidersEnds() {
        resizeScene(1920, 700);

        final double providers = rightEdgeOn("settings-tab-providers", "settings-form-card");
        final double generation = rightEdgeOn("settings-tab-generation", "generation-columns");
        final double storage = rightEdgeOn("settings-tab-storage", "storage-two-columns");

        assertThat(List.of(generation, storage))
                .allSatisfy(edge -> assertThat(edge).isCloseTo(providers, within(0.5)));
    }
}
