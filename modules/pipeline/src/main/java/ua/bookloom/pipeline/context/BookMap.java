package ua.bookloom.pipeline.context;

import java.util.List;
import java.util.Objects;
import ua.bookloom.api.project.GlossaryEntry;

/**
 * The book map as one call reads it (design D8): the glossary's lemma entries with their forms. Built at run start and
 * again after a glossary change; the window's map lines (task 11.3) are chosen from it.
 *
 * @param entries the glossary's lemma entries; copied
 */
public record BookMap(List<GlossaryEntry> entries) {

    /** Copies the entries. */
    public BookMap {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }
}
