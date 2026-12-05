package ua.bookloom.ui.screen;

import com.google.inject.Inject;
import java.util.Objects;
import ua.bookloom.ui.ModalHost;
import ua.bookloom.ui.dialog.NoTargetDialog;

/**
 * What Names &amp; style asks the person.
 *
 * @param modalHost where the Add term card is shown
 * @param noTargetDialog the question asked before starting with entries that have no target
 */
public record NamesDialogs(ModalHost modalHost, NoTargetDialog noTargetDialog) {

    /** Rejects a missing part. */
    @Inject
    public NamesDialogs {
        Objects.requireNonNull(modalHost, "modalHost");
        Objects.requireNonNull(noTargetDialog, "noTargetDialog");
    }
}
