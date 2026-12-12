package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.ui.control.SearchableCombo;

/**
 * The edges that tell a control apart from the card it sits on hold 3:1 in both themes, a locked box that states a
 * fact stays readable, and the dark information banner stays a tone apart from the page.
 */
@SuppressWarnings("NullAway.Init")
class ThemeEdgeContrastTest extends FxTestBase {

    private static final double EDGE_RATIO = 3.0;
    private static final double TEXT_RATIO = 4.5;
    private static final double BANNER_RATIO = 1.15;
    private static final double PADDING = 16;

    private Scene scene;

    @Override
    public void start(final Stage stage) {
        scene = ThemeTestSupport.themedScene();
        stage.setScene(scene);
        stage.show();
    }

    // IF the red outline were the pale error-border role, THEN the button would melt into the card.
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void dangerOutlineEdge_bothThemes_reachesThreeToOne(final boolean dark) {
        final Button button = new Button("Delete");
        button.getStyleClass().add("btn-danger-outline");

        assertThat(edgeRatio(button, dark)).isGreaterThanOrEqualTo(EDGE_RATIO);
    }

    // IF a field in error kept the pale border, THEN the person could not see which field to fix.
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void errorFieldEdge_bothThemes_reachesThreeToOne(final boolean dark) {
        final TextField field = new TextField("x");
        field.getStyleClass().add("field-invalid");

        assertThat(edgeRatio(field, dark)).isGreaterThanOrEqualTo(EDGE_RATIO);
    }

    // IF the error edge were paler than an ordinary field's, THEN the broken field would look quieter than a good one.
    @Test
    void errorFieldEdge_light_isNotPalerThanANormalField() {
        final boolean dark = false;
        final TextField invalid = new TextField("x");
        invalid.getStyleClass().add("field-invalid");

        assertThat(edgeRatio(invalid, dark)).isGreaterThanOrEqualTo(edgeRatio(new TextField("x"), dark));
    }

    // IF an unselected radio ring were Modena's pale gradient, THEN the choices would not read as buttons in dark.
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void radioUnselectedEdge_bothThemes_reachesThreeToOne(final boolean dark) {
        final RadioButton radio = new RadioButton("Allow");
        final Color ring = place(radio, dark, () -> ringOf((Region) radio.lookup(".radio")));

        assertThat(Contrast.ratio(ring, surface(radio))).isGreaterThanOrEqualTo(EDGE_RATIO);
    }

    // IF the locked box kept two stacked dimmings, THEN a fact it states (the book's language) would be unreadable.
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void lockedLanguageText_bothThemes_reachesFourAndAHalfToOne(final boolean dark) {
        final SearchableCombo<String> combo = SearchableCombo.freeText(List.of("English"), id -> id, t -> t);
        final double ratio = place(combo, dark, () -> {
            combo.getEditor().setText("English");
            combo.setDisable(true);
            combo.applyCss();
            combo.layout();
            final Color fill = (Color) ((Text) combo.getEditor().lookup(".text")).getFill();
            final double opacity = combo.getOpacity() * combo.getEditor().getOpacity();
            final Color surface = Contrast.surfaceBehind(combo);
            return Contrast.ratio(surface.interpolate(fill, opacity), surface);
        });

        assertThat(ratio).isGreaterThanOrEqualTo(TEXT_RATIO);
    }

    // IF the dark banner were a hair from the page, THEN a note on a page would not look like a note.
    @Test
    void infoBanner_dark_differsFromThePageBackground() {
        ThemeTestSupport.applyTheme(scene, true);

        assertThat(Contrast.ratio(role("info-bg"), role("bg"))).isGreaterThanOrEqualTo(BANNER_RATIO);
    }

    // The tone returned to the banner must not cost its words: every text role on it keeps the AA ratio.
    @ParameterizedTest
    @CsvSource({"info-fg,4.5", "text,4.5", "text-strong,4.5", "muted,4.5", "info,3.0"})
    void infoBackground_dark_keepsEveryTextRoleReadable(final String foreground, final double minimum) {
        ThemeTestSupport.applyTheme(scene, true);

        assertThat(Contrast.ratio(role(foreground), role("info-bg"))).isGreaterThanOrEqualTo(minimum);
    }

    private Color role(final String name) {
        return (Color) Objects.requireNonNull(ThemeTestSupport.resolveRole(scene, name), name);
    }

    private double edgeRatio(final Region control, final boolean dark) {
        final Color edge = place(
                control, dark, () -> Contrast.strokeColours(control.getBorder()).get(0));
        return Contrast.ratio(edge, surface(control));
    }

    private Color surface(final Node control) {
        return ThemeTestSupport.onFx(() -> Contrast.surfaceBehind(control));
    }

    private <T> T place(final Node control, final boolean dark, final Supplier<T> read) {
        ThemeTestSupport.onFx(() -> {
            final VBox card = new VBox(control);
            card.getStyleClass().add("card");
            card.setPadding(new Insets(PADDING));
            ((StackPane) scene.getRoot()).getChildren().setAll(card);
            return null;
        });
        ThemeTestSupport.applyTheme(scene, dark);
        return ThemeTestSupport.onFx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return read.get();
        });
    }

    // Modena paints a radio ring with fills, a themed one with a border: take the border, else the outermost fill.
    private static Color ringOf(final Region radio) {
        final Optional<Color> stroke =
                Contrast.strokeColours(radio.getBorder()).stream().findFirst();
        return stroke.or(() -> firstFill(radio.getBackground())).orElse(Color.TRANSPARENT);
    }

    private static Optional<Color> firstFill(final Background background) {
        return Optional.ofNullable(background).stream()
                .flatMap(b -> b.getFills().stream())
                .map(f -> f.getFill())
                .filter(Color.class::isInstance)
                .map(Color.class::cast)
                .findFirst();
    }
}
