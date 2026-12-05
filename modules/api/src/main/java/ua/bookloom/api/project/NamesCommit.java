package ua.bookloom.api.project;

import java.util.List;
import java.util.Objects;

/**
 * What the names step decided for one project, stored all together with the mark that the step finished.
 *
 * @param projectId the owning project's id
 * @param removedEntryIds the ids of the glossary entries the step removes
 * @param changed the glossary entries as the step leaves them, each replacing the held entry of its id
 * @param added the glossary entries the step adds
 * @param deferrals the deferrals the changes leave on decided segments
 */
public record NamesCommit(
        String projectId,
        List<String> removedEntryIds,
        List<GlossaryEntry> changed,
        List<GlossaryEntry> added,
        List<Deferral> deferrals) {

    /** Validates the invariants a caller is entitled to assume and copies the lists. */
    public NamesCommit {
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(removedEntryIds, "removedEntryIds");
        Objects.requireNonNull(changed, "changed");
        Objects.requireNonNull(added, "added");
        Objects.requireNonNull(deferrals, "deferrals");
        removedEntryIds = List.copyOf(removedEntryIds);
        changed = List.copyOf(changed);
        added = List.copyOf(added);
        deferrals = List.copyOf(deferrals);
    }
}
