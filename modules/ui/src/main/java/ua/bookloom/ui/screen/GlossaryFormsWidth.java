package ua.bookloom.ui.screen;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.project.GlossaryEntry;

/**
 * Makes the Forms column as wide as its header while no row has a form, and gives it its usual room as soon as one
 * does, so an empty column does not hold back room the Target column needs. The listener logs nothing: the list changes
 * with every row edit.
 */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class GlossaryFormsWidth {

    static void follow(
            final TableColumn<GlossaryEntry, GlossaryEntry> forms,
            final ObservableList<GlossaryEntry> items,
            final double fullMin,
            final double fullStart) {
        final Label caption = (Label) forms.getGraphic();
        final BooleanProperty any = new SimpleBooleanProperty(anyForms(items));
        // The column's own minimum was bound to its header by TermTableCard.column; this one adds the forms floor.
        forms.minWidthProperty().unbind();
        forms.minWidthProperty()
                .bind(Bindings.createDoubleBinding(
                        () -> any.get()
                                ? Math.max(fullMin, TermTableCard.headerMin(caption))
                                : TermTableCard.headerMin(caption),
                        any,
                        caption.textProperty(),
                        caption.fontProperty(),
                        caption.paddingProperty(),
                        caption.skinProperty()));
        TermTables.startWidth(forms, any.get() ? fullStart : 0);
        items.addListener((javafx.collections.ListChangeListener<GlossaryEntry>) change -> {
            any.set(anyForms(items));
            TermTables.startWidth(forms, any.get() ? fullStart : 0);
        });
    }

    private static boolean anyForms(final ObservableList<GlossaryEntry> items) {
        return items.stream().anyMatch(entry -> !entry.forms().isEmpty());
    }
}
