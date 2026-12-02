package ua.bookloom.ui.state;

import com.google.inject.Inject;
import java.util.Objects;
import ua.bookloom.api.pipeline.GlossaryService;
import ua.bookloom.api.pipeline.NamesPass;

/**
 * The services behind Names &amp; style: the glossary and the autonomous names pass.
 *
 * @param glossary the glossary service
 * @param namesPass the autonomous names pass over the glossary
 */
public record NamesServices(GlossaryService glossary, NamesPass namesPass) {

    /** Rejects a missing service. */
    @Inject
    public NamesServices {
        Objects.requireNonNull(glossary, "glossary");
        Objects.requireNonNull(namesPass, "namesPass");
    }
}
