package ua.bookloom.api.persistence;

import ua.bookloom.api.Result;
import ua.bookloom.api.project.ChunkCommit;
import ua.bookloom.api.project.NamesCommit;

/**
 * Applies one chunk's decided segments, translation-memory entries, glossary additions and deferrals together, so a
 * mid-chunk failure never leaves storage with a partial chunk (ADR-0034).
 */
public interface CheckpointPort {

    /**
     * Commits a chunk: its segment records, translation-memory entries and deferrals are all applied or none. A
     * glossary addition whose term already exists, ignoring case, or was removed by the person this session is
     * skipped and the existing entry is kept — it never fails the commit. A run record the commit carries is saved in
     * the same step, as {@link RunRepository#save} saves it.
     *
     * @param commit the non-null chunk to commit
     * @return the number of items applied, or {@code validation} when a segment id does not belong to the project
     */
    Result<Integer> commit(ChunkCommit commit);

    /**
     * Commits what the names step decided: the removals, changes and additions are applied as
     * {@link GlossaryRepository#remove}, {@link GlossaryRepository#update(ua.bookloom.api.project.GlossaryEntry)} and
     * {@link GlossaryRepository#add} apply them (a removal is remembered as removed by the person), the deferrals are
     * added when absent, and the project's {@code prepare.namesDone} is set. All of it is applied or none.
     *
     * @param commit the non-null names result to commit
     * @return the number of removed, changed and added entries and deferrals; {@code validation} with nothing written
     *     when the project is not stored, a changed or removed entry id is not held, or an added entry duplicates a
     *     term; {@code internal} on an unexpected failure
     */
    Result<Integer> commitNames(NamesCommit commit);
}
