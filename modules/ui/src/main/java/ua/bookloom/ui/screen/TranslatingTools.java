package ua.bookloom.ui.screen;

import com.google.inject.Inject;
import java.util.Objects;
import ua.bookloom.ui.dialog.ConfirmPrompt;
import ua.bookloom.ui.state.SectionMemory;

/**
 * What the translating screen remembers and asks.
 *
 * @param sections the session's memory of which sections the person left open
 * @param confirm the question asked before the run is stopped
 */
public record TranslatingTools(SectionMemory sections, ConfirmPrompt confirm) {

    /** Rejects a missing part. */
    @Inject
    public TranslatingTools {
        Objects.requireNonNull(sections, "sections");
        Objects.requireNonNull(confirm, "confirm");
    }
}
