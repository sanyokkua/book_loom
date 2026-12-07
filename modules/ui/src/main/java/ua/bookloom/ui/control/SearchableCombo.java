package ua.bookloom.ui.control;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ComboBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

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

    private enum Mode {
        STRICT(Source.LIST),
        FREE_TEXT(Source.FREE_TEXT),
        PARSED(Source.PARSER);

        private final Source typed;

        Mode(final Source typed) {
            this.typed = typed;
        }
    }

    private enum Source {
        LIST,
        CLICK,
        KEY,
        FREE_TEXT,
        PARSER,
        PROGRAM
    }

    private final Mode mode;
    private final List<T> allItems;
    private final Function<T, String> name;
    private final Function<T, String> searchText;
    private final @Nullable Function<String, T> fromText;
    private final @Nullable Function<String, Optional<T>> parse;
    private final FilteredList<T> filtered;
    private final ReadOnlyObjectWrapper<@Nullable T> committed = new ReadOnlyObjectWrapper<>(this, "committed");
    private final ReadOnlyStringWrapper invalidText = new ReadOnlyStringWrapper(this, "invalidText");
    private final ChoicePopup<T> popup;
    private boolean updating;
    private @Nullable KeyCode handledPress;

    private SearchableCombo(
            final Mode mode,
            final List<T> items,
            final Function<T, String> name,
            final Function<T, String> searchText,
            final @Nullable Function<String, T> fromText,
            final @Nullable Function<String, Optional<T>> parse) {
        this.mode = mode;
        this.allItems = List.copyOf(items);
        this.name = Objects.requireNonNull(name, "name");
        this.searchText = Objects.requireNonNull(searchText, "searchText");
        this.fromText = fromText;
        this.parse = parse;
        this.filtered = new FilteredList<>(FXCollections.observableArrayList(allItems));
        setEditable(true);
        setItems(filtered);
        setConverter(new StringConverter<>() {
            @Override
            public String toString(final @Nullable T value) {
                return displayName(value);
            }

            @Override
            public @Nullable T fromString(final @Nullable String text) {
                return committed.get();
            }
        });
        popup = new ChoicePopup<>(this::displayName, item -> commit(item, Source.CLICK), this::key);
        setCellFactory(popup.cellFactory());
        listen();
    }

    private void listen() {
        filtered.addListener((ListChangeListener<T>) change -> rowsChanged());
        getEditor().textProperty().addListener((obs, was, now) -> narrow(now));
        getEditor().focusedProperty().addListener((obs, was, now) -> settle(now));
        focusedProperty().addListener((obs, was, now) -> focusGained(now));
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (isOwnCopy(event) && key(event)) {
                event.consume();
            }
        });
        addEventFilter(KeyEvent.KEY_RELEASED, this::released);
        // Only a choice made from code through the selection model arrives this way; gestures commit directly.
        valueProperty().addListener((obs, was, now) -> {
            if (!updating && now != null) {
                commit(now, Source.LIST);
            }
        });
    }

    /** A box that keeps the previous value when the typed text names no entry. */
    public static <T> SearchableCombo<T> strict(final List<T> items, final Function<T, String> name) {
        return new SearchableCombo<>(Mode.STRICT, items, name, name, null, null);
    }

    /** A box that keeps whatever text was typed, turned into a value by {@code fromText}. */
    public static <T> SearchableCombo<T> freeText(
            final List<T> items, final Function<T, String> name, final Function<String, T> fromText) {
        return new SearchableCombo<>(
                Mode.FREE_TEXT, items, name, name, Objects.requireNonNull(fromText, "fromText"), null);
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
        return new SearchableCombo<>(
                Mode.PARSED, items, name, searchText, null, Objects.requireNonNull(parse, "parse"));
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

    private String displayName(final @Nullable T value) {
        return value == null ? "" : name.apply(value);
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
        setVisibleRowCount(Math.clamp(filtered.size(), 1, ChoicePopup.MAX_ROWS));
        popup.resetHighlight();
    }

    private void narrow(final @Nullable String text) {
        if (updating) {
            return;
        }
        final String typed = text == null ? "" : text;
        final String needle = TextMatch.normalize(typed);
        log.trace("search combo {} narrowed by '{}'", mode, typed);
        // The popup keeps the height it was first shown at, so it is closed here and opened again at the new size.
        hide();
        updating = true;
        try {
            filtered.setPredicate(item -> needle.isEmpty()
                    || TextMatch.normalize(searchText.apply(item)).contains(needle));
            syncSelection();
            getEditor().setText(typed);
            getEditor().positionCaret(typed.length());
        } finally {
            updating = false;
        }
        log.debug("search combo {} lists {} rows for {} typed characters", mode, filtered.size(), typed.length());
        if ((isFocused() || getEditor().isFocused()) && !needle.isEmpty() && !filtered.isEmpty() && !isShowing()) {
            show();
        }
    }

    // A refilter leaves both selection models at their old index over a different row (research A.3); point them at
    // the committed entry again, or at nothing. Call while updating: both writes can rewrite the editor.
    private void syncSelection() {
        final T value = committed.get();
        final int row = value == null ? -1 : filtered.indexOf(value);
        popup.select(row, getSelectionModel());
        if (!Objects.equals(getValue(), value)) {
            setValue(value);
        }
    }

    /** Puts the whole list back with the committed entry marked and shows {@code text} in the editor. */
    private void showWhole(final String text) {
        updating = true;
        try {
            filtered.setPredicate(null);
            syncSelection();
            getEditor().setText(text);
        } finally {
            updating = false;
        }
    }

    // The skin's filter re-fires every key but Enter and Escape at the editor, whatever this filter did with the
    // original, so those keys are handled on the editor's copy only: never twice, never on a popup opened in between.
    private boolean isOwnCopy(final KeyEvent event) {
        final KeyCode code = event.getCode();
        return getEditor().equals(event.getTarget()) || code == KeyCode.ENTER || code == KeyCode.ESCAPE;
    }

    private boolean key(final KeyEvent event) {
        final KeyCode code = event.getCode();
        final boolean handled =
                switch (code) {
                    case DOWN -> down(event.isAltDown());
                    case UP -> up();
                    case ENTER -> enter();
                    case ESCAPE -> escape();
                    default -> false;
                };
        if (handled) {
            log.debug("search combo {} handled {} (list open {})", mode, code, isShowing());
            handledPress = code;
        }
        return handled;
    }

    // The skin would act on the release of a key handled on its press: Enter's release rewrites the editor.
    private void released(final KeyEvent event) {
        if (event.getCode() == handledPress) {
            handledPress = null;
            event.consume();
        }
    }

    private boolean down(final boolean alt) {
        if (!isShowing()) {
            return openWhole();
        }
        if (!alt) {
            popup.moveHighlight(1);
        }
        return true;
    }

    private boolean up() {
        if (!isShowing()) {
            return false;
        }
        popup.moveHighlight(-1);
        return true;
    }

    private boolean openWhole() {
        final String text = editorText();
        if (text.isEmpty() || text.equals(displayName(committed.get()))) {
            showWhole(text);
        }
        log.debug("search combo {} opens its list with {} rows", mode, filtered.size());
        if (!filtered.isEmpty()) {
            show();
            popup.scrollTo(filtered.indexOf(committed.get()));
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
        if (text.equals(displayName(committed.get()))) {
            log.debug("search combo {} Enter with the committed name shown; nothing to decide", mode);
            return false;
        }
        final Optional<T> typed = typedValue(text);
        if (typed.isPresent()) {
            commit(typed.get(), Source.KEY);
        } else if (filtered.size() == 1) {
            commit(filtered.getFirst(), Source.KEY);
        } else {
            log.debug("search combo {} Enter with {} rows and none highlighted; nothing chosen", mode, filtered.size());
        }
        return true;
    }

    /** Whether Escape would cancel something here: the list is open or the text differs from the committed name. */
    public boolean hasEditToCancel() {
        return isShowing() || !editorText().equals(displayName(committed.get()));
    }

    private boolean escape() {
        if (!hasEditToCancel()) {
            return false;
        }
        log.debug("search combo {} edit cancelled; the committed name is shown again", mode);
        hide();
        showWhole(displayName(committed.get()));
        return true;
    }

    private void settle(final boolean focused) {
        if (focused) {
            return;
        }
        final String text = editorText();
        if (text.equals(displayName(committed.get()))) {
            showWhole(text);
            return;
        }
        typedValue(text).ifPresentOrElse(value -> commit(value, mode.typed), () -> restore(text));
    }

    /** The value the typed text names by the box's mode, the same on focus loss and on Enter. */
    private Optional<T> typedValue(final String text) {
        return switch (mode) {
            case STRICT -> exactName(text);
            case FREE_TEXT -> Optional.of(Objects.requireNonNull(fromText).apply(text));
            case PARSED -> Objects.requireNonNull(parse).apply(text);
        };
    }

    private Optional<T> exactName(final String text) {
        final String needle = TextMatch.normalize(text.strip());
        return allItems.stream()
                .filter(item -> TextMatch.normalize(displayName(item)).equals(needle))
                .findFirst();
    }

    private void restore(final String refused) {
        log.debug("search combo {} restored the previous value, refusing the typed text", mode);
        showWhole(displayName(committed.get()));
        invalidText.set(refused.isBlank() ? null : refused);
    }

    private void commit(final @Nullable T value, final Source source) {
        log.debug("search combo {} committed a value from {}", mode, source);
        hide();
        updating = true;
        try {
            committed.set(value);
            filtered.setPredicate(null);
            syncSelection();
            getEditor().setText(displayName(value));
        } finally {
            updating = false;
        }
        invalidText.set(null);
    }
}
