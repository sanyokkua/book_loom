package ua.bookloom.pipeline.glossary;

import com.google.inject.Inject;
import java.util.Objects;

/**
 * The services that read a book for its names: the scan that proposes them and the one that
 * suggests their targets.
 *
 * @param preScan proposes the names of a book
 * @param suggestTargets suggests the targets of names
 */
public record NameServices(PreScan preScan, SuggestTargets suggestTargets) {

    /** Rejects a missing service. */
    @Inject
    public NameServices {
        Objects.requireNonNull(preScan, "preScan");
        Objects.requireNonNull(suggestTargets, "suggestTargets");
    }
}
