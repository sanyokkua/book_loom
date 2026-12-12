package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Locale;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import org.controlsfx.control.ToggleSwitch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.ui.SwitchProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.state.ShellBanners;

/**
 * How the Providers form is laid out: its footer pinned in the card, never inside the part that scrolls; its labels
 * level with their fields; its switches in one column; its row actions outlined.
 */
class SettingsFormLayoutTest extends SettingsScreenTestBase {

    /** About as tall as the welcome banner with its two lines and its action row (S-24). */
    private static final double BANNER_HEIGHT = 162;

    private static final double CARD_MINIMUM = 420;

    private Bounds inScene(final String id) {
        return ThemeTestSupport.onFx(() -> {
            final Node node = required(id);
            return node.localToScene(node.getBoundsInLocal());
        });
    }

    // IF Save sat inside the scrolling form, THEN a long form at the smallest window would hide it below the fold.
    @Test
    void footer_newProviderAtTheSmallestWindow_saveIsInsideTheSceneAndOutsideTheScroll() {
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        openSettings();
        onFx(() -> button("settings-provider-add").fire());

        final Bounds save = inScene("settings-form-save");

        assertThat(save.getMaxY()).isLessThanOrEqualTo(scene.getHeight());
        assertThat(save.getMinX()).isGreaterThanOrEqualTo(0);
        assertThat(save.getMaxX()).isLessThanOrEqualTo(scene.getWidth());
        assertThat(isInside(button("settings-form-save"), (ScrollPane) required("settings-form-scroll")))
                .isFalse();
    }

    // IF the form grew past the card, THEN the card would push the footer out instead of scrolling its own body.
    @Test
    void scroll_newProviderAtTheSmallestWindow_theBodyScrollsWhileTheFooterStays() {
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        openSettings();
        onFx(() -> button("settings-provider-add").fire());

        final Bounds footer = inScene("settings-form-save");
        final Bounds scroll = inScene("settings-form-scroll");

        assertThat(scroll.getMaxY()).isLessThanOrEqualTo(footer.getMinY());
    }

    // IF the address shared its line with the status chip, THEN "127.0.0.1:11434" would read "127.0.0.1:114...".
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"en", "uk"})
    void providerList_smallestWindow_showsEveryAddressWhole(final String tag) throws Exception {
        useLocale(java.util.Locale.forLanguageTag(tag));
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        openSettingsSettled();

        assertThat(ThemeTestSupport.onFx(() -> scene.getRoot().lookupAll(".provider-endpoint").stream()
                        .map(javafx.scene.control.Label.class::cast)
                        .filter(address -> address.getWidth() + 0.5 < address.prefWidth(-1))
                        .map(javafx.scene.control.Label::getText)
                        .toList()))
                .as("addresses drawn narrower than their text")
                .isEmpty();
        assertThat(ThemeTestSupport.onFx(
                        () -> scene.getRoot().lookupAll(".provider-endpoint").size()))
                .isEqualTo(2);
    }

    // IF a label sat at the top of its row, THEN it would hang about 7 px above the middle of its field (S-08).
    @ParameterizedTest
    @CsvSource({
        "settings-form-name, en",
        "settings-form-kind, en",
        "settings-form-address, en",
        "settings-model-filter, en",
        "settings-form-connect-timeout, en",
        "settings-form-request-timeout, en",
        "settings-form-name, uk",
        "settings-form-kind, uk",
        "settings-form-address, uk",
        "settings-model-filter, uk",
        "settings-form-connect-timeout, uk",
        "settings-form-request-timeout, uk"
    })
    void labels_connectionDetails_areCentredOnTheirFields(final String fieldId, final String language) {
        useLocale(Locale.of(language));
        resizeScene(1440, 700);
        openSettings();
        openFold();
        WaitForAsyncUtils.waitForFxEvents();

        final Bounds field = inScene(fieldId);
        final Bounds label = ThemeTestSupport.onFx(() -> {
            final Node row = labelOf(required(fieldId));
            return row.localToScene(row.getBoundsInLocal());
        });

        assertThat(label.getCenterY()).isCloseTo(field.getCenterY(), within(2.0));
    }

    // IF each switch carried its own text before the thumb, THEN the two thumbs would stand at two x (S-06).
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void switches_extras_startAtOneX(final String language) {
        useLocale(Locale.of(language));
        resizeScene(1440, 700);
        openSettings();
        openFold();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(SwitchProbe.thumbX((ToggleSwitch) required("settings-form-models-on")))
                .isCloseTo(SwitchProbe.thumbX((ToggleSwitch) required("settings-form-headers-on")), within(0.5));
    }

    // IF the banner squeezed the card in a tall window, THEN only three rows of the form would show (S-24).
    @Test
    void formCard_underABannerInATallWindow_isAtLeast420HighAndSaveIsInView() {
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, 900);
        openSettings();
        pinBanner();
        onFx(() -> button("settings-provider-add").fire());

        assertThat(inScene("settings-form-card").getHeight()).isGreaterThanOrEqualTo(CARD_MINIMUM);
        assertThat(inScene("settings-form-save").getMaxY()).isLessThanOrEqualTo(scene.getHeight());
    }

    // IF the card kept 420 px under a banner at the smallest window, THEN Save would leave the view (the footer wins).
    @Test
    void formCard_underABannerAtTheSmallestWindow_keepsSaveInView() {
        resizeScene(CONTENT_AT_MINIMUM_WIDTH, CONTENT_AT_MINIMUM_HEIGHT);
        openSettings();
        pinBanner();
        onFx(() -> button("settings-provider-add").fire());

        assertThat(inScene("settings-form-save").getMaxY()).isLessThanOrEqualTo(scene.getHeight());
    }

    // IF a row action were bare text, THEN it would not read as a button next to a hint line (S-21).
    @ParameterizedTest
    @ValueSource(
            strings = {
                "settings-summary-change-model",
                "settings-form-use",
                "settings-model-refresh",
                "settings-engine-detect"
            })
    void rowActions_providersForm_areOutlined(final String id) {
        openSettings();
        openFold();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> scene.getRoot().lookup("#" + id).getStyleClass()))
                .contains("btn-secondary")
                .doesNotContain("btn-ghost");
    }

    private void pinBanner() {
        final Region banner = new Region();
        banner.setId("probe-banner");
        banner.setMinHeight(BANNER_HEIGHT);
        banner.setPrefHeight(BANNER_HEIGHT);
        onFx(() -> injector.getInstance(ShellBanners.class).publish("probe", banner));
        WaitForAsyncUtils.waitForFxEvents();
    }

    // The form grid holds a row's label just before the row's control, the cell that holds the field.
    private static Node labelOf(final Node field) {
        Node cell = field;
        Parent up = field.getParent();
        while (!(up instanceof FormGrid)) {
            cell = up;
            up = up.getParent();
        }
        final var children = up.getChildrenUnmodifiable();
        return children.get(children.indexOf(cell) - 1);
    }

    private static boolean isInside(final Node node, final Node ancestor) {
        return ThemeTestSupport.onFx(() -> {
            for (Node up = node; up != null; up = up.getParent()) {
                if (up.equals(ancestor)) {
                    return true;
                }
            }
            return false;
        });
    }
}
