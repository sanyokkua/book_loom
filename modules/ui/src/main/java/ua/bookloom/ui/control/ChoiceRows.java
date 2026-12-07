package ua.bookloom.ui.control;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * The rows of a {@link SearchableCombo}: every choice, narrowed by the typed text and by the owner's extra filter.
 * While neither narrows, the list carries no predicate at all: a filtered list with a live predicate misreports a
 * replacement of its source.
 *
 * @param <T> the entry type
 */
@Slf4j
final class ChoiceRows<T> {

    private final ObservableList<T> all;
    private final FilteredList<T> shown;
    private final Function<T, String> name;
    private final Function<T, String> searchText;
    private @Nullable Predicate<T> extra;
    private String needle = "";

    /**
     * @param items the first choices
     * @param name the shown name of an entry
     * @param searchText the text the typed text is looked for in, which may hold more than the shown name
     */
    ChoiceRows(final List<T> items, final Function<T, String> name, final Function<T, String> searchText) {
        this.all = FXCollections.observableArrayList(List.copyOf(items));
        this.shown = new FilteredList<>(all);
        this.name = Objects.requireNonNull(name, "name");
        this.searchText = Objects.requireNonNull(searchText, "searchText");
    }

    /** The rows shown, a live view the combo lists. */
    FilteredList<T> shown() {
        return shown;
    }

    /** Replaces every choice; the typed text and the extra filter go on narrowing the new ones. */
    void setChoices(final List<T> items) {
        log.debug("choice rows replaced by {} entries", items.size());
        shown.setPredicate(null);
        all.setAll(items);
        apply();
    }

    /** Whether the choices are exactly {@code items}, in the same order. */
    boolean holds(final List<T> items) {
        return all.equals(items);
    }

    /** Narrows the rows further by {@code filter}; null lists every row the typed text leaves. */
    void setExtra(final @Nullable Predicate<T> filter) {
        extra = filter;
        apply();
    }

    /** Leaves the rows whose search text contains {@code typed} anywhere, ignoring case and accents. */
    void narrow(final String typed) {
        needle = TextMatch.normalize(typed);
        apply();
    }

    /** Lists every row the extra filter leaves, whatever was typed. */
    void whole() {
        needle = "";
        apply();
    }

    private void apply() {
        final String typed = needle;
        final Predicate<T> filter = extra;
        if (typed.isEmpty() && filter == null) {
            shown.setPredicate(null);
            return;
        }
        shown.setPredicate(item -> (filter == null || filter.test(item))
                && (typed.isEmpty()
                        || TextMatch.normalize(searchText.apply(item)).contains(typed)));
    }

    String displayName(final @Nullable T value) {
        return value == null ? "" : name.apply(value);
    }

    /** The choice, shown or hidden, whose shown name is {@code text}, or empty if none is. */
    Optional<T> exactName(final String text) {
        final String wanted = TextMatch.normalize(text.strip());
        return all.stream()
                .filter(item -> TextMatch.normalize(displayName(item)).equals(wanted))
                .findFirst();
    }

    /** The shown row of {@code value}, or -1 when it is hidden, not a choice, or null. */
    int indexOf(final @Nullable T value) {
        return value == null ? -1 : shown.indexOf(value);
    }

    int size() {
        return shown.size();
    }

    boolean isEmpty() {
        return shown.isEmpty();
    }

    T first() {
        return shown.getFirst();
    }
}
