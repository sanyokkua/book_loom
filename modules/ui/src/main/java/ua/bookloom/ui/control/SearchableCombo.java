package ua.bookloom.ui.control;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.control.ComboMode.Source;
import ua.bookloom.ui.theme.StyleClasses;

/**
 * An editable choice box that narrows a fixed list to the entries whose displayed name contains the typed text
 * anywhere, ignoring case and accents, and settles the typed text when focus leaves it.
 *
 * <p>The mode is fixed by the factory that built the box, so no caller can pair a mode with the wrong function:
 * STRICT keeps the previous value when the text names no entry, FREE_TEXT keeps the typed text, PARSED hands the text
 * to a caller's parser that may recognise a value the list does not hold. The committed value is read-only; the text
 * the box last refused is {@link #invalidTextProperty()} until the next commit.
 *
 * <p>Focus selects the shown name, arrows move a highlight, a click or Enter chooses, Escape cancels. A choice comes
 * from the gesture, never from the list's selection, whose index goes stale when the list narrows.
 *
 * @param <T> the entry type
 */
@Slf4j
public final class SearchableCombo<T> extends ComboBox<T> {

    private final ComboMode mode;
    private final ChoiceRows<T> rows;
    private final Function<String, Optional<T>> typed;
    private final ReadOnlyObjectWrapper<@Nullable T> committed = new ReadOnlyObjectWrapper<>(this, "committed");
    private final ReadOnlyStringWrapper invalidText = new ReadOnlyStringWrapper(this, "invalidText");
    private final ComboKeys keys;
    private final ChoicePopup<T> popup;
    private boolean updating;

    /**
     * @param mode how typed text settles, for the log
     * @param rows the choices
     * @param typed the value the typed text names by the box's mode, the same on focus loss and on Enter
     */
    private SearchableCombo(final ComboMode mode, final ChoiceRows<T> rows, final Function<String, Optional<T>> typed) {
        this.mode = mode;
        this.rows = rows;
        this.typed = typed;
        setEditable(true);
        getStyleClass().add(StyleClasses.SEARCHABLE_COMBO);
        setItems(rows.shown());
        setConverter(new StringConverter<>() {
            @Override
            public String toString(final @Nullable T value) {
                return rows.displayName(value);
            }

            @Override
            public @Nullable T fromString(final @Nullable String text) {
                return committed.get();
            }
        });
        keys = new ComboKeys(this, mode, this::openWhole, this::moveHighlight, this::enter, this::escape);
        popup = new ChoicePopup<>(rows::displayName, item -> commit(item, Source.CLICK), keys::key);
        setCellFactory(popup.cellFactory());
        listen();
    }

    private void listen() {
        rows.shown().addListener((ListChangeListener<T>) change -> rowsChanged());
        getEditor().textProperty().addListener((obs, was, now) -> narrow(now));
        getEditor().focusedProperty().addListener((obs, was, now) -> settle(now));
        focusedProperty().addListener((obs, was, now) -> focusGained(now));
        keys.install();
        // Only a choice made from code through the selection model arrives this way; gestures commit directly.
        valueProperty().addListener((obs, was, now) -> {
            if (!updating && now != null) {
                commit(now, Source.LIST);
            }
        });
    }

    /** A box that keeps the previous value when the typed text names no entry. */
    public static <T> SearchableCombo<T> strict(final List<T> items, final Function<T, String> name) {
        final ChoiceRows<T> rows = new ChoiceRows<>(items, name, name);
        return new SearchableCombo<>(ComboMode.STRICT, rows, rows::exactName);
    }

    /** A box that keeps whatever text was typed, turned into a value by {@code fromText}. */
    public static <T> SearchableCombo<T> freeText(
            final List<T> items, final Function<T, String> name, final Function<String, T> fromText) {
        Objects.requireNonNull(fromText, "fromText");
        return new SearchableCombo<>(
                ComboMode.FREE_TEXT, new ChoiceRows<>(items, name, name), text -> Optional.of(fromText.apply(text)));
    }

    /** A box whose typed text goes to {@code parse}, which may recognise a value the list does not hold. */
    public static <T> SearchableCombo<T> parsed(
            final List<T> items, final Function<T, String> name, final Function<String, Optional<T>> parse) {
        return parsed(items, name, name, parse);
    }

    /**
     * A box whose typed text goes to {@code parse} and narrows the list by {@code searchText}, which may hold more
     * than the shown name (a language's English name and tag beside its Ukrainian name).
     */
    public static <T> SearchableCombo<T> parsed(
            final List<T> items,
            final Function<T, String> name,
            final Function<T, String> searchText,
            final Function<String, Optional<T>> parse) {
        Objects.requireNonNull(parse, "parse");
        return new SearchableCombo<>(ComboMode.PARSED, new ChoiceRows<>(items, name, searchText), parse);
    }

    /** The committed value; null until something is chosen. */
    public ReadOnlyObjectProperty<@Nullable T> committedProperty() {
        return committed.getReadOnlyProperty();
    }

    /** The text the box last refused, or null once a commit cleared it. */
    public ReadOnlyStringProperty invalidTextProperty() {
        return invalidText.getReadOnlyProperty();
    }

    /** The committed value, or null. */
    public @Nullable T getCommitted() {
        return committed.get();
    }

    /** The refused text, or null. */
    public @Nullable String getInvalidText() {
        return invalidText.get();
    }

    /** Commits {@code value} from code (a preselection); a null value empties the box. */
    public void select(final @Nullable T value) {
        commit(value, Source.PROGRAM);
    }

    /**
     * Replaces the choices, as when a list arrives after the box was shown. The committed value and the text in the
     * editor, typed or settled, stay as they are; the typed text and the extra filter go on narrowing the new rows.
     */
    public void setChoices(final List<T> items) {
        Objects.requireNonNull(items, "items");
        final List<T> copy = List.copyOf(items);
        // A list that arrives again unchanged (a provider listed anew after a Test) must not close the open list.
        if (rows.holds(copy)) {
            log.debug("search combo {} offered the same {} choices; the list stays as it is", mode, copy.size());
            return;
        }
        log.debug("search combo {} offered {} choices", mode, copy.size());
        hide();
        reshape(() -> rows.setChoices(copy), editorText());
    }

    /**
     * Narrows the rows by the owner's own filter beside the typed text (a filter field above the box). It only changes
     * which rows are listed: the committed value and the editor's text stay.
     *
     * @param filter the rows to keep; null keeps every row
     */
    public void setExtraFilter(final @Nullable Predicate<T> filter) {
        log.debug("search combo {} extra filter {}", mode, filter == null ? "removed" : "set");
        hide();
        reshape(() -> rows.setExtra(filter), editorText());
    }

    /** Replaces the default row, the entry's shown name; call before the list is first shown. */
    public void setRowFactory(final Supplier<ListCell<T>> factory) {
        popup.setRowFactory(factory);
    }

    /** Whether Escape would cancel something here: the list is open or the text differs from the committed name. */
    public boolean hasEditToCancel() {
        return isShowing() || !editorText().equals(committedName());
    }

    private String committedName() {
        return rows.displayName(committed.get());
    }

    private String editorText() {
        final String text = getEditor().getText();
        return text == null ? "" : text;
    }

    // The skin collapses the selection while focus arrives and a click then places the caret, so select-all waits.
    private void focusGained(final boolean focused) {
        if (!focused || editorText().isEmpty()) {
            return;
        }
        log.debug("search combo {} gained focus; the shown name is selected", mode);
        Platform.runLater(getEditor()::selectAll);
    }

    // Every change of the rows drops the highlight (rule 6) and sizes the popup to the rows.
    private void rowsChanged() {
        setVisibleRowCount(Math.clamp(rows.size(), 1, ChoicePopup.MAX_ROWS));
        popup.resetHighlight();
    }

    private void moveHighlight(final int delta) {
        popup.moveHighlight(delta);
    }

    private void narrow(final @Nullable String text) {
        if (updating) {
            return;
        }
        final String shown = text == null ? "" : text;
        log.trace("search combo {} narrowed by '{}'", mode, shown);
        // The popup keeps the height it was first shown at, so it is closed here and opened again at the new size.
        hide();
        reshape(() -> rows.narrow(shown), shown);
        getEditor().positionCaret(shown.length());
        log.debug("search combo {} lists {} rows for {} typed characters", mode, rows.size(), shown.length());
        if ((isFocused() || getEditor().isFocused()) && !shown.isEmpty() && !rows.isEmpty() && !isShowing()) {
            show();
        }
    }

    // Changes the rows, then points both selection models at the committed entry again, or at nothing: a refilter
    // leaves them at their old index over a different row (research A.3). Both writes can rewrite the editor, so it
    // is given {@code text} last, all while updating.
    private void reshape(final Runnable change, final String text) {
        reshape(change, committed.get(), text);
    }

    private void reshape(final Runnable change, final @Nullable T value, final String text) {
        updating = true;
        try {
            change.run();
            popup.select(rows.indexOf(value), getSelectionModel());
            if (!Objects.equals(getValue(), value)) {
                setValue(value);
            }
            getEditor().setText(text);
        } finally {
            updating = false;
        }
    }

    private boolean openWhole() {
        final String text = editorText();
        if (text.isEmpty() || text.equals(committedName())) {
            reshape(rows::whole, text);
        }
        log.debug("search combo {} opens its list with {} rows", mode, rows.size());
        if (!rows.isEmpty()) {
            show();
            popup.scrollTo(rows.indexOf(committed.get()));
        }
        return true;
    }

    private boolean enter() {
        final Optional<T> highlighted = popup.highlighted();
        if (highlighted.isPresent()) {
            commit(highlighted.get(), Source.KEY);
            return true;
        }
        final String text = editorText();
        if (text.equals(committedName())) {
            log.debug("search combo {} Enter with the committed name shown; nothing to decide", mode);
            return false;
        }
        final Optional<T> named = typed.apply(text);
        if (named.isPresent()) {
            commit(named.get(), Source.KEY);
        } else if (rows.size() == 1) {
            commit(rows.first(), Source.KEY);
        } else {
            log.debug("search combo {} Enter with {} rows and none highlighted; nothing chosen", mode, rows.size());
        }
        return true;
    }

    private boolean escape() {
        if (!hasEditToCancel()) {
            return false;
        }
        log.debug("search combo {} edit cancelled; the committed name is shown again", mode);
        hide();
        reshape(rows::whole, committedName());
        return true;
    }

    private void settle(final boolean focused) {
        if (focused) {
            return;
        }
        final String text = editorText();
        if (text.equals(committedName())) {
            reshape(rows::whole, text);
            return;
        }
        typed.apply(text).ifPresentOrElse(value -> commit(value, mode.typed()), () -> restore(text));
    }

    private void restore(final String refused) {
        log.debug("search combo {} restored the previous value, refusing the typed text", mode);
        reshape(rows::whole, committedName());
        invalidText.set(refused.isBlank() ? null : refused);
    }

    private void commit(final @Nullable T value, final Source source) {
        log.debug("search combo {} committed a value from {}", mode, source);
        hide();
        // The editor shows the value before anyone hears of it, so a listener reads the box as settled.
        reshape(rows::whole, value, rows.displayName(value));
        committed.set(value);
        invalidText.set(null);
    }
}
