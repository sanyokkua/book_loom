package ua.bookloom.ui.control;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionModel;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Callback;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * The popup list's part of {@link SearchableCombo}: a click chooses the clicked cell's item and a key the box handles
 * never reaches the list's own behaviour, so nothing is chosen from a selection index, which goes stale when the list
 * narrows (research A.3). The highlight the arrows move is the list's focus model, which a screen reader announces;
 * JavaFX moves that focus by itself when rows change or a row is selected, so every such move is put back.
 *
 * <p>Everything is a no-op until the combo's skin has asked the cell factory for its first cell.
 *
 * @param <T> the entry type
 */
@Slf4j
final class ChoicePopup<T> {

    /** The most rows the open list shows at once, and so the step of Page Up and Page Down. */
    static final int MAX_ROWS = 10;

    private final Consumer<T> chosen;
    private final Predicate<KeyEvent> key;
    private Supplier<ListCell<T>> rowFactory;
    private @Nullable ListView<T> list;
    private int highlight = -1;

    /**
     * @param name the shown name of an entry, for the default row
     * @param chosen called with the item of a row clicked with the primary button
     * @param key the box's key handler; it returns {@code true} for a key it handled, which is then consumed
     */
    ChoicePopup(final Function<T, String> name, final Consumer<T> chosen, final Predicate<KeyEvent> key) {
        Objects.requireNonNull(name, "name");
        this.chosen = Objects.requireNonNull(chosen, "chosen");
        this.key = Objects.requireNonNull(key, "key");
        this.rowFactory = () -> new NameCell<>(name);
    }

    /** The factory to hand to {@code ComboBox.setCellFactory}; its argument is the popup list. */
    Callback<ListView<T>, ListCell<T>> cellFactory() {
        return view -> {
            install(view);
            return decorate(rowFactory.get());
        };
    }

    /** Replaces the default row (the entry's name) with the caller's cell; the click handling is added to it. */
    void setRowFactory(final Supplier<ListCell<T>> factory) {
        this.rowFactory = Objects.requireNonNull(factory, "factory");
    }

    /** Moves the highlight by {@code delta} rows; with none, Down starts at the first row and Up at the last. */
    void moveHighlight(final int delta) {
        if (highlight >= 0) {
            highlightRow((long) highlight + delta);
        } else {
            highlightRow(delta > 0 ? 0 : Integer.MAX_VALUE);
        }
    }

    /** Highlights {@code row}, held to the rows there are. */
    private void highlightRow(final long row) {
        final ListView<T> view = list;
        if (view == null || view.getItems().isEmpty()) {
            return;
        }
        final int last = view.getItems().size() - 1;
        highlight = Math.clamp(row, 0, last);
        log.debug("choice list highlight on row {} of {}", highlight, last + 1);
        view.getFocusModel().focus(highlight);
        view.scrollTo(highlight);
    }

    /** The highlighted row's entry, or empty when no row is highlighted. */
    Optional<T> highlighted() {
        final ListView<T> view = list;
        if (view == null || highlight < 0 || highlight >= view.getItems().size()) {
            return Optional.empty();
        }
        return Optional.ofNullable(view.getItems().get(highlight));
    }

    void resetHighlight() {
        highlight = -1;
        if (list != null) {
            list.getFocusModel().focus(-1);
        }
    }

    /** Selects {@code row} in the popup list, then in the combo's model, or clears both for a negative row. */
    void select(final int row, final SelectionModel<T> combo) {
        if (list != null) {
            selectIn(list.getSelectionModel(), row);
        }
        selectIn(combo, row);
    }

    private static void selectIn(final SelectionModel<?> model, final int row) {
        if (row < 0) {
            model.clearSelection();
        } else {
            model.clearAndSelect(row);
        }
    }

    void scrollTo(final int row) {
        if (list != null && row >= 0) {
            list.scrollTo(row);
        }
    }

    private void install(final ListView<T> view) {
        if (view.equals(list)) {
            return;
        }
        log.debug("choice list handlers installed on the popup list");
        list = view;
        view.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
        view.getFocusModel().focusedIndexProperty().addListener((obs, was, now) -> {
            if (now.intValue() != highlight) {
                view.getFocusModel().focus(highlight);
            }
        });
    }

    // The list's own keys would select a row, and a selected row is a choice: Space "activates" the focused row (the
    // space itself arrives as a typed key and goes to the text), Home, End and the page keys select. So they are
    // consumed here, and the paging keys move the highlight instead.
    private void keyPressed(final KeyEvent event) {
        final KeyCode code = event.getCode();
        switch (code) {
            case SPACE -> log.debug("space pressed in the open choice list; left to the text");
            case HOME -> highlightRow(0);
            case END -> highlightRow(Integer.MAX_VALUE);
            case PAGE_UP -> moveHighlight(-MAX_ROWS);
            case PAGE_DOWN -> moveHighlight(MAX_ROWS);
            default -> {
                if (!key.test(event)) {
                    return;
                }
            }
        }
        event.consume();
    }

    private ListCell<T> decorate(final ListCell<T> cell) {
        cell.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                event.consume();
            }
        });
        cell.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> released(cell, event));
        return cell;
    }

    private void released(final ListCell<T> cell, final MouseEvent event) {
        final T item = cell.getItem();
        if (event.getButton() != MouseButton.PRIMARY || cell.isEmpty() || item == null) {
            return;
        }
        event.consume();
        log.debug("row {} of the choice list clicked (synthesized {})", cell.getIndex(), event.isSynthesized());
        chosen.accept(item);
    }

    /** The default row: the entry's shown name. */
    private static final class NameCell<T> extends ListCell<T> {

        private final Function<T, String> name;

        NameCell(final Function<T, String> name) {
            this.name = name;
        }

        @Override
        protected void updateItem(final @Nullable T item, final boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : name.apply(item));
        }
    }
}
