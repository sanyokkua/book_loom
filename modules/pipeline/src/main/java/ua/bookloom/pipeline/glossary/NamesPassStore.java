package ua.bookloom.pipeline.glossary;

import static ua.bookloom.util.contract.ArgNames.ERROR;

import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.project.OpenProjects;
import ua.bookloom.pipeline.proofread.DeferralRegister;

/**
 * Writes what the names pass decided into the stored glossary (15i.N8, 15i review): its removals, changes and
 * additions, as one step. A rendering the pass changes on an entry it leaves locked, over segments
 * already decided, leaves the deferrals the person's own edit does ({@link DeferralRegister#changed}), so the
 * Proofread stage finds them. A write that fails half-way puts the glossary back as it was before the step and returns its
 * error; the in-memory stores make that restore exact.
 */
@Slf4j
@RequiredArgsConstructor
final class NamesPassStore {

    private final GlossaryRepository glossary;
    private final SegmentRepository segments;
    private final DeferralRepository deferrals;
    private final OpenProjects openProjects;
    private final @Nullable String targetLanguage;

    /**
     * Writes the glossary's changes, or none of them.
     *
     * @param projectId the project; never null
     * @param names the glossary's changes against its stored state; never null
     * @return {@code true} once written; or the first failed write's or read's error, the glossary restored
     */
    Result<Boolean> store(final String projectId, final EntryChanges<GlossaryEntry> names) {
        Objects.requireNonNull(projectId, "projectId");
        final Result<List<GlossaryEntry>> namesBefore = glossary.all(projectId);
        final Result<List<SegmentRecord>> decided = segments.all(projectId);
        for (final Result<?> read : List.of(namesBefore, decided)) {
            if (read.isErr()) {
                return Result.err(Objects.requireNonNull(read.error(), ERROR));
            }
        }
        log.debug(
                "Names pass store project={} names changed={}",
                projectId,
                names.changed().size());
        final Result<Boolean> stored = storeNames(projectId, names, Objects.requireNonNull(decided.data(), "decided"));
        if (stored.isErr()) {
            log.warn("Names pass store project={} failed half-way: the glossary restored", projectId);
            final List<GlossaryEntry> before = Objects.requireNonNull(namesBefore.data());
            GlossaryRestore.restore(glossary, projectId, before);
            log.debug("Names pass store project={} restored {} names", projectId, before.size());
        }
        return stored;
    }

    private Result<Boolean> storeNames(
            final String projectId, final EntryChanges<GlossaryEntry> names, final List<SegmentRecord> decided) {
        for (final EntryChanges.Removal<GlossaryEntry> removal : names.removed()) {
            final Result<Boolean> done =
                    glossary.remove(projectId, removal.entry().id());
            if (done.isErr()) {
                return done;
            }
        }
        for (final EntryChanges.Change<GlossaryEntry> change : names.changed()) {
            final Result<Boolean> done =
                    glossary.update(change.after()).flatMap(stored -> deferred(change.before(), stored, decided));
            if (done.isErr()) {
                return done;
            }
        }
        for (final GlossaryEntry added : names.added()) {
            final Result<GlossaryEntry> done = glossary.add(added);
            if (done.isErr()) {
                return Result.err(Objects.requireNonNull(done.error(), ERROR));
            }
        }
        return Result.ok(true);
    }

    // The same deferrals the glossary service records for the person's edit.
    private Result<Boolean> deferred(
            final GlossaryEntry before, final GlossaryEntry after, final List<SegmentRecord> decided) {
        return TermChanges.defer(deferrals, openProjects, before, after, decided, targetLanguage)
                .map(added -> true);
    }
}
