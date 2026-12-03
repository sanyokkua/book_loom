package ua.bookloom.ui.screen;

import java.util.Objects;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.WeakListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.VirtualFlow;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.ui.control.ScrollHost;
import ua.bookloom.ui.state.ChangeMarks;
import ua.bookloom.ui.state.NamesStyleViewModel;

/**
 * Selects the glossary row another screen asked for (a row of Export's renderings fold) once the table lists it: the
 * request is made before this screen is built and its rows are loaded, so it waits in the view model. A row hidden by
 * the "changed only" filter turns the filter off; a term the glossary does not hold drops the request. The view model
 * outlives the screen, so the listeners are weak and their strong references are held by the screen's node.
 */
@Slf4j
final class RequestedRowSelector {

    private static final String KEY = "names-style-requested-row-listener";

    private final NamesStyleViewModel names;
    private final TableView<GlossaryEntry> table;
    // Held here, because the view model hands out a new read-only view of its rows on each call.
    private final ObservableList<GlossaryEntry> rows;

    RequestedRowSelector(final NamesStyleViewModel names, final TableView<GlossaryEntry> table) {
        this.names = Objects.requireNonNull(names, "names");
        this.table = Objects.requireNonNull(table, "table");
        this.rows = names.rows();
    }

    /** Starts listening for the screen's lifetime and selects a row already asked for. */
    void attach(final Node screen) {
        final ChangeListener<@Nullable String> onRequest = (observed, was, now) -> select();
        final ListChangeListener<GlossaryEntry> onRows = change -> select();
        screen.getProperties().put(KEY, new Object[] {this, onRequest, onRows});
        names.requestedRow().addListener(new WeakChangeListener<>(onRequest));
        rows.addListener(new WeakListChangeListener<>(onRows));
        select();
    }

    private void select() {
        final String term = names.requestedRow().get();
        if (term == null) {
            return;
        }
        if (rows.isEmpty()) {
            log.debug("a requested row waits: the glossary rows are not loaded yet");
            return;
        }
        if (selectShown(term) || showAllAndSelect(term)) {
            log.debug("the requested glossary row is selected");
        } else {
            log.debug("the requested row is not in the glossary; the request is dropped");
            log.trace("the dropped requested row is {}", term);
        }
        names.requestedRow().set(null);
    }

    // The table may hide the row behind "changed only"; the person asked for this row, so the filter gives way.
    private boolean showAllAndSelect(final String term) {
        final ChangeMarks.Side marks = names.marks().glossary();
        final boolean held = rows.stream().anyMatch(entry -> entry.term().equals(term));
        if (!held || !marks.onlyChanged().get()) {
            return false;
        }
        log.debug("the requested row is hidden by the changed-only filter; showing every row");
        marks.onlyChanged().set(false);
        return selectShown(term);
    }

    private boolean selectShown(final String term) {
        final ObservableList<GlossaryEntry> shown = table.getItems();
        final int at = IntStream.range(0, shown.size())
                .filter(index -> shown.get(index).term().equals(term))
                .findFirst()
                .orElse(-1);
        if (at < 0) {
            return false;
        }
        table.getSelectionModel().clearAndSelect(at);
        table.requestFocus();
        // Once the rows just loaded are laid out, the table scrolls the row into its own view and the page brings the
        // table into the window's; before that the table has no height to scroll in.
        Platform.runLater(() -> {
            table.scrollTo(at);
            // The table's own scroll puts a last row under its horizontal bar; the flow's makes the whole row show.
            if (table.lookup(".virtual-flow") instanceof VirtualFlow<?> flow) {
                flow.scrollTo(at);
            }
            ScrollHost.around(table).ifPresent(page -> page.reveal(table));
        });
        return true;
    }
}
