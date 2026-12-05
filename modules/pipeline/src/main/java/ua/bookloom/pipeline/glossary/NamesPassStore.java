package ua.bookloom.pipeline.glossary;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamesCommit;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.project.OpenProjects;
import ua.bookloom.pipeline.proofread.DeferralRegister;

/**
 * Writes what the names pass decided into the stored glossary (15i.N8, 15i review): its removals, changes and
 * additions, the deferrals a rendering changed on an entry over segments already decided leaves, as the person's own
 * edit does ({@link DeferralRegister#changed}) so the Proofread stage finds them, and the mark that the step finished
 * — as one all-or-nothing commit ({@link CheckpointPort#commitNames}), so a failure or a crash never leaves half a
 * glossary behind.
 */
@Slf4j
@RequiredArgsConstructor
final class NamesPassStore {

    private final CheckpointPort checkpoint;
    private final SegmentRepository segments;
    private final OpenProjects openProjects;
    private final @Nullable String targetLanguage;

    /**
     * Writes the glossary's changes and the mark, or none of them.
     *
     * @param projectId the project; never null
     * @param names the glossary's changes against its stored state; never null
     * @return {@code true} once written; or the failed read's or commit's error, with nothing written
     */
    Result<Boolean> store(final String projectId, final EntryChanges<GlossaryEntry> names) {
        Objects.requireNonNull(projectId, "projectId");
        final Result<List<SegmentRecord>> decided = segments.all(projectId);
        if (decided.isErr()) {
            return Result.err(Objects.requireNonNull(decided.error(), "error"));
        }
        final NamesCommit commit = commitOf(projectId, names, Objects.requireNonNull(decided.data(), "decided"));
        log.debug(
                "Names pass store project={} removed={} changed={} added={} deferrals={}",
                projectId,
                commit.removedEntryIds().size(),
                commit.changed().size(),
                commit.added().size(),
                commit.deferrals().size());
        final Result<Integer> committed = checkpoint.commitNames(commit);
        if (committed.isErr()) {
            log.warn(
                    "Names pass store project={} refused code={}: nothing written",
                    projectId,
                    Objects.requireNonNull(committed.error(), "error").code());
        }
        return committed.map(written -> true);
    }

    private NamesCommit commitOf(
            final String projectId, final EntryChanges<GlossaryEntry> names, final List<SegmentRecord> decided) {
        final List<Deferral> deferrals = new ArrayList<>();
        for (final EntryChanges.Change<GlossaryEntry> change : names.changed()) {
            deferrals.addAll(
                    TermChanges.deferralsOf(openProjects, change.before(), change.after(), decided, targetLanguage));
        }
        return new NamesCommit(
                projectId,
                names.removed().stream().map(removal -> removal.entry().id()).toList(),
                names.changed().stream().map(EntryChanges.Change::after).toList(),
                names.added(),
                deferrals);
    }
}
