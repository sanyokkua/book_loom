package ua.bookloom.ui.state;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Whether the import page's "About this book" fold is open. The page is rebuilt on every visit, so the flag lives
 * here, outside the view: a fold the person closed stays closed on return, until a book is published to Import
 * again. It is not stored.
 *
 * <p>It listens for invalidation, not change: {@link OpenedBook} is a record, so reopening an equal book sets an equal
 * value, which a change listener would never see.
 */
@Slf4j
@Singleton
public final class AboutFoldState {

    private final BooleanProperty open = new SimpleBooleanProperty(true);

    /**
     * Starts open and opens again on every book published to the current project.
     *
     * @param current the open book, whose publication opens the fold
     */
    @Inject
    public AboutFoldState(final CurrentProject current) {
        Objects.requireNonNull(current, "current");
        // Reading the value re-arms the invalidation listener for the next publication.
        current.book().addListener(observed -> {
            current.book().get();
            log.debug("a book was published; the About this book fold opens");
            open.set(true);
        });
    }

    /**
     * The fold's flag, written by the open fold when the person toggles it.
     *
     * @return the property; FX thread only
     */
    public BooleanProperty open() {
        return open;
    }
}
