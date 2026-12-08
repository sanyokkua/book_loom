package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.ui.SwitchProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.control.LayoutClass;
import ua.bookloom.ui.control.TwoColumns;

/**
 * How the Book Brief arranges its cards (15i.U4): what the person decides and the model never touches on the left —
 * Languages, Translation policies, Also translate, Quality vs speed — and the predicted Tone &amp; style with its
 * Suggest button on the right; side by side on a wide window, the left cards above the right one on a narrow window.
 */
class BookBriefLayoutTest extends BookBriefScreenTestBase {

    private static final String COLUMNS = "brief-columns";
    private static final String LEFT = "brief-column-left";
    private static final String RIGHT = "brief-column-right";
    private static final double SAME_ROW = 1.0;
    private static final List<String> LEFT_CARDS =
            List.of("brief-languages-card", "brief-policies-card", "brief-aux-card", "brief-quality-card");
    private static final List<String> PREDICTED_FIELDS = List.of(
            "brief-tone-genre",
            "brief-tone-register",
            "brief-tone-voice",
            "brief-tone-audience",
            "brief-tone-narrator",
            "brief-tone-narrator-gender");

    // IF the cards sat in a plain box, THEN the screen could not give way to a narrow window or use a wide one.
    @Test
    void columns_bookOpened_areATwoColumnsControlSideBySideFromTheRegularClass() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(required(COLUMNS)).isInstanceOf(TwoColumns.class);
        assertThat(ThemeTestSupport.onFx(((TwoColumns) required(COLUMNS))::sideBySideFrom))
                .isEqualTo(LayoutClass.Width.REGULAR);
    }

    // IF a decision the model never touches sat among the predicted fields, THEN a person could not tell which cards
    // the Suggest button may fill.
    @ParameterizedTest
    @ValueSource(strings = {"brief-languages-card", "brief-policies-card", "brief-aux-card", "brief-quality-card"})
    void leftColumn_bookOpened_holdsEachDecisionCardAndNeitherTheToneCardNorSuggest(final String cardId)
            throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(isInside(cardId, LEFT)).isTrue();
        assertThat(isInside(cardId, RIGHT)).isFalse();
    }

    // IF a decision card sat on the right, THEN the right column would no longer be only what the model predicts.
    @Test
    void rightColumn_bookOpened_holdsTheToneCardWithItsSuggestButtonAndNoDecisionCard() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(isInside("brief-tone-card", RIGHT)).isTrue();
        assertThat(isInside("brief-suggest-style", RIGHT)).isTrue();
        assertThat(isInside("brief-tone-card", LEFT)).isFalse();
        assertThat(List.copyOf(LEFT_CARDS)).noneMatch(id -> isInside(id, RIGHT));
    }

    // IF the left column's cards came in another order, THEN the languages would not come first and the quality dial
    // would not come last.
    @Test
    void leftColumn_bookOpened_readsLanguagesPoliciesAlsoTranslateThenQuality() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(LEFT_CARDS.stream().map(id -> boundsOf(id).getMinY()).toList())
                .isSorted();
    }

    // IF the fields came in another order, THEN the card would not read as the Brief's own list of predictions.
    @Test
    void rightColumn_bookOpened_readsSuggestThenGenreRegisterVoiceAudienceNarratorAndItsGender()
            throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(boundsOf("brief-suggest-style").getMaxY())
                .isLessThanOrEqualTo(boundsOf("brief-tone-genre").getMinY());
        assertThat(PREDICTED_FIELDS.stream().map(id -> boundsOf(id).getMinY()).toList())
                .isSorted();
    }

    // IF the cards sat side by side on a window too narrow for both, THEN each would be squeezed until its text was
    // cut.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"944, 600", "960, 640"})
    void columns_narrowWindow_stackWithTheDecisionCardsAboveTheTone(final double width, final double height)
            throws TimeoutException {
        openFrankensteinThenShowBrief();

        showAtSceneSize(width, height);

        final Bounds tone = boundsOf("brief-tone-card");
        assertThat(isStacked(COLUMNS)).isTrue();
        assertThat(tone.getMinY())
                .isGreaterThanOrEqualTo(boundsOf("brief-quality-card").getMaxY());
        assertThat(tone.getMinX()).isCloseTo(boundsOf("brief-languages-card").getMinX(), within(SAME_ROW));
    }

    // IF a wide window kept the cards stacked, THEN the person would scroll past what could sit beside it.
    @Test
    void columns_wideWindow_sitSideBySideOnOneRowWithTheDecisionsFirst() throws TimeoutException {
        openFrankensteinThenShowBrief();

        showAtSceneSize(1440, 900);

        final Bounds languages = boundsOf("brief-languages-card");
        final Bounds tone = boundsOf("brief-tone-card");
        assertThat(isStacked(COLUMNS)).isFalse();
        assertThat(tone.getMinX()).isGreaterThanOrEqualTo(boundsOf(LEFT).getMaxX());
        assertThat(tone.getMinY()).isCloseTo(languages.getMinY(), within(SAME_ROW));
        assertThat(boundsOf("brief-quality-card").getMinX()).isCloseTo(languages.getMinX(), within(SAME_ROW));
    }

    // IF a card dropped out at one size, THEN a choice the run reads could not be made there.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"960, 640", "1440, 900"})
    void cards_bookOpened_areAllShownAtBothSizes(final double width, final double height) throws TimeoutException {
        openFrankensteinThenShowBrief();

        showAtSceneSize(width, height);

        assertThat(List.copyOf(LEFT_CARDS))
                .allSatisfy(id -> assertThat(isShown(id)).as(id).isTrue());
        assertThat(isShown("brief-tone-card")).isTrue();
    }

    // IF the way on sat beside a column, THEN it would not read as the step's last thing; in the shell the actions
    // live in the window toolbar, outside both scrolling columns, and the subtitle leads the columns.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"944, 600", "1440, 900"})
    void footer_bookOpened_actionsLiveInTheToolbarAndTheSubtitleLeadsTheColumns(final double width, final double height)
            throws TimeoutException {
        openFrankensteinThenShowBrief();

        showAtSceneSize(width, height);

        assertThat(boundsOf("brief-subtitle").getMaxY())
                .isLessThanOrEqualTo(boundsOf(COLUMNS).getMinY());
        assertThat(isInside("brief-continue", "shell-actions")).isTrue();
        assertThat(isInside("brief-back", "shell-actions")).isTrue();
        assertThat(isInside("brief-continue", COLUMNS)).isFalse();
    }

    // IF a wide card pushed the content past the viewport, THEN a horizontal scroll bar would hide the right column.
    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"944, 600", "1440, 900"})
    void screen_bookOpened_neverOverflowsTheViewportWidth(final double width, final double height)
            throws TimeoutException {
        openFrankensteinThenShowBrief();

        showAtSceneSize(width, height);

        final ScrollPane scroll = (ScrollPane) required("brief-screen");
        final double content = ThemeTestSupport.onFx(
                () -> scroll.getContent().getLayoutBounds().getWidth());
        final double viewport =
                ThemeTestSupport.onFx(() -> scroll.getViewportBounds().getWidth());
        assertThat(content).isLessThanOrEqualTo(viewport);
    }

    private static final List<String> SWITCHES =
            List.of("brief-aux-nav", "brief-aux-alt", "brief-aux-metadata", "brief-aux-frontmatter");

    // IF each switch carried its own text, THEN its thumb would follow that text's length and the four would not line
    // up (W-27).
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void alsoTranslate_everySwitch_startsAtOneX(final String language) throws TimeoutException {
        useLocale(Locale.of(language));
        openFrankensteinThenShowBrief();
        showAtSceneSize(1440, 900);

        assertThat(SWITCHES.stream().map(id -> SwitchProbe.thumbX(toggle(id))).toList())
                .allSatisfy(x -> assertThat(x).isCloseTo(SwitchProbe.thumbX(toggle(SWITCHES.get(0))), within(0.5)));
        assertThat(SWITCHES.stream()
                        .map(id -> boundsOf(id + "-label").getMinX())
                        .toList())
                .allSatisfy(x ->
                        assertThat(x).isCloseTo(boundsOf("brief-aux-nav-label").getMinX(), within(0.5)));
        assertThat(SWITCHES)
                .allSatisfy(id -> assertThat(boundsOf(id + "-label").getMaxX())
                        .isLessThanOrEqualTo(boundsOf(id).getMinX()));
    }

    // IF the words stayed on the switch, THEN the label column would be empty and the thumbs would follow the words;
    // the label names the switch for a screen reader and both carry the tip.
    @Test
    void alsoTranslate_everySwitch_isNamedByItsLabelNotItsOwnText() throws TimeoutException {
        openFrankensteinThenShowBrief();

        assertThat(SWITCHES).allSatisfy(id -> {
            final Label label = ThemeTestSupport.onFx(() -> (Label) required(id + "-label"));
            ThemeTestSupport.onFx(() -> {
                assertThat(toggle(id).getText()).isNullOrEmpty();
                assertThat(toggle(id).getAccessibleText()).isEqualTo(label.getText());
                assertThat(label.getTooltip()).isNotNull();
                assertThat(toggle(id).getTooltip()).isNotNull();
                return null;
            });
        });
    }

    // IF the label sat at the top of the row that holds the switch and its hint, THEN it would stand above the switch.
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void alsoTranslate_frontmatterLabel_isCentredOnItsSwitch(final String language) throws TimeoutException {
        useLocale(Locale.of(language));
        openFrankensteinThenShowBrief();
        showAtSceneSize(1440, 900);

        assertThat(boundsOf("brief-aux-frontmatter-label").getCenterY())
                .isCloseTo(boundsOf("brief-aux-frontmatter").getCenterY(), within(2.0));
    }

    // IF the hint started where the switch's box starts rather than where its track is drawn, THEN it would stand out
    // to the left of the switch column (seen in the packaged app, 2026-12-08).
    @ParameterizedTest
    @ValueSource(strings = {"en", "uk"})
    void alsoTranslate_frontmatterHint_startsAtItsSwitchTrack(final String language) throws TimeoutException {
        useLocale(Locale.of(language));
        openFrankensteinThenShowBrief();
        showAtSceneSize(1440, 900);

        final double wordsStart = ThemeTestSupport.onFx(() -> {
            final Node words = required("brief-aux-frontmatter-hint").lookup(".text");
            return words.localToScene(words.getBoundsInLocal()).getMinX();
        });
        assertThat(wordsStart).isCloseTo(SwitchProbe.thumbX(toggle("brief-aux-frontmatter")), within(1.0));
    }
}
