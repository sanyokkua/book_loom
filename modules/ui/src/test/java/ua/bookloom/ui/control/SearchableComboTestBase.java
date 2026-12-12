package ua.bookloom.ui.control;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.testfx.api.FxRobot;
import ua.bookloom.ui.FxTestBase;

/**
 * A searchable choice box above one other focusable button, with the contract's list of research C.1: the entry
 * {@code auto} named "Find out from the text", then seven languages by tag.
 */
@SuppressWarnings("NullAway.Init")
abstract class SearchableComboTestBase extends FxTestBase {

    static final String AUTO_NAME = "Find out from the text";

    static final List<String> TAGS = List.of("auto", "be", "cs", "en", "et", "fr", "de", "uk");

    /** A longer list, for narrowing and for paging through the open list. */
    static final List<String> LANGUAGES = List.of(
            "Belarusian",
            "Bulgarian",
            "Catalan",
            "Chinese (Simplified)",
            "Chinese (Traditional)",
            "Croatian",
            "Czech",
            "Danish",
            "Dutch",
            "English",
            "Estonian",
            "Finnish",
            "French",
            "German",
            "Greek",
            "Hungarian",
            "Irish",
            "Italian",
            "Japanese",
            "Korean",
            "Latvian",
            "Lithuanian",
            "Norwegian Bokmål",
            "Polish",
            "Portuguese",
            "Romanian",
            "Serbian",
            "Slovak",
            "Slovenian",
            "Spanish",
            "Swedish",
            "Turkish",
            "Ukrainian",
            "Vietnamese");

    private static final Map<String, String> NAMES = Map.of(
            "auto", AUTO_NAME,
            "be", "Belarusian",
            "cs", "Czech",
            "en", "English",
            "et", "Estonian",
            "fr", "French",
            "de", "German",
            "uk", "Ukrainian");

    // A three-letter code the way a language box's parser reads one, so "eng" means English to it.
    private static final Map<String, String> CODES = Map.of("eng", "en", "ukr", "uk");

    private VBox root;
    private Button elsewhere;

    /** How a row of the open list is clicked: the robot's synthesized click, or a real mouse's press and release. */
    enum Click {
        ROBOT {
            @Override
            void on(final FxRobot robot, final ListCell<String> cell) {
                robot.clickOn(cell);
            }
        },
        REAL {
            @Override
            void on(final FxRobot robot, final ListCell<String> cell) {
                robot.interact(() -> {
                    Event.fireEvent(cell, mouse(MouseEvent.MOUSE_PRESSED, true));
                    Event.fireEvent(cell, mouse(MouseEvent.MOUSE_RELEASED, false));
                });
            }
        };

        abstract void on(FxRobot robot, ListCell<String> cell);
    }

    @Override
    public void start(final Stage stage) {
        elsewhere = new Button("elsewhere");
        elsewhere.setId("elsewhere");
        root = new VBox(elsewhere);
        stage.setScene(new Scene(root, 500, 400));
        stage.show();
    }

    static String nameOf(final String tag) {
        return Objects.requireNonNull(NAMES.get(tag), tag);
    }

    /** A box over the contract's list that recognises only an entry's own name. */
    SearchableCombo<String> strictBox() {
        return show(exact(TAGS, SearchableComboTestBase::nameOf));
    }

    /** A box whose typed text names an entry only by its shown name, ignoring case; anything else is refused. */
    static <T> SearchableCombo<T> exact(final List<T> items, final Function<T, String> name) {
        return SearchableCombo.parsed(
                items,
                name,
                name,
                text -> items.stream()
                        .filter(item -> name.apply(item).equalsIgnoreCase(text.strip()))
                        .findFirst());
    }

    /** A language box: a tag, a name or a three-letter code is recognised, anything else is refused. */
    SearchableCombo<String> languageBox() {
        return show(SearchableCombo.parsed(
                TAGS,
                SearchableComboTestBase::nameOf,
                SearchableComboTestBase::nameOf,
                SearchableComboTestBase::parse));
    }

    static Optional<String> parse(final String text) {
        final String typed = text.strip().toLowerCase(Locale.ROOT);
        if (TAGS.contains(typed)) {
            return Optional.of(typed);
        }
        return Optional.ofNullable(CODES.get(typed))
                .or(() -> TAGS.stream()
                        .filter(tag -> nameOf(tag).equalsIgnoreCase(typed))
                        .findFirst());
    }

    <T> SearchableCombo<T> show(final SearchableCombo<T> combo) {
        combo.setId("combo");
        interact(() -> root.getChildren().add(0, combo));
        return combo;
    }

    /** Sets the text in one step, as the older tests did; the newer ones type with {@code write}. */
    void typeInto(final SearchableCombo<?> combo, final String text) {
        clickOn(combo.getEditor());
        interact(() -> combo.getEditor().setText(text));
    }

    void moveFocusAway() {
        clickOn(elsewhere);
    }

    Button elsewhere() {
        return elsewhere;
    }

    @SuppressWarnings("unchecked")
    static ListView<String> popupList(final SearchableCombo<String> combo) {
        return (ListView<String>) ((ComboBoxListViewSkin<?>) combo.getSkin()).getPopupContent();
    }

    /** The shown row of the open list that displays {@code name}. */
    @SuppressWarnings("unchecked")
    static ListCell<String> cell(final SearchableCombo<String> combo, final String name) {
        return popupList(combo).lookupAll(".list-cell").stream()
                .map(node -> (ListCell<String>) node)
                .filter(cell -> !cell.isEmpty() && cell.isVisible() && name.equals(cell.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row named " + name + " in the open list"));
    }

    private static MouseEvent mouse(final EventType<MouseEvent> type, final boolean primaryDown) {
        return new MouseEvent(
                type,
                4,
                4,
                4,
                4,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                primaryDown,
                false,
                false,
                false,
                false,
                true,
                null);
    }
}
