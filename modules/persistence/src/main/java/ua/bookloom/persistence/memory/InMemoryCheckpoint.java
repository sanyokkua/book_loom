package ua.bookloom.persistence.memory;

import com.google.inject.Inject;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.Lock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.project.ChunkCommit;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamesCommit;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.RunRecord;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TmEntry;
import ua.bookloom.persistence.GlossaryIndex;
import ua.bookloom.persistence.memory.InMemoryStore.ProjectGlossary;

/**
 * Applies one chunk's decided segments, TM entries, deferrals, glossary additions and run record all together, under the
 * store's write lock, so a multi-record read can never observe half a chunk (ADR-0034, {@code design.md} D2).
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_ = {@Inject})
public final class InMemoryCheckpoint implements CheckpointPort {

    private final InMemoryStore store;

    @Override
    public Result<Integer> commit(final ChunkCommit commit) {
        Objects.requireNonNull(commit, "commit");
        final Lock writeLock = store.lock().writeLock();
        writeLock.lock();
        try {
            final Map<String, SegmentRecord> byId =
                    store.segments(commit.projectId()).byId();
            final AppError refusal = firstUnknownSegment(commit, byId);
            if (refusal != null) {
                return Result.err(refusal);
            }

            applyAll(commit, byId);
            final int glossaryApplied = applyGlossaryAdditions(commit);
            return Result.ok(logAndCount(commit, glossaryApplied));
        } catch (Exception cause) {
            return Result.err(internalError(cause));
        } finally {
            writeLock.unlock();
        }
    }

    private int logAndCount(final ChunkCommit commit, final int glossaryApplied) {
        final int applied = commit.segments().size()
                + commit.tmEntries().size()
                + commit.deferrals().size()
                + glossaryApplied;
        log.debug(
                "Commit applied projectId={} segments={} verdicts={} tmEntries={} deferrals={} resolvedDeferrals={} "
                        + "glossaryApplied={} glossarySkipped={}",
                commit.projectId(),
                commit.segments().size(),
                commit.verdictCount(),
                commit.tmEntries().size(),
                commit.deferrals().size(),
                commit.resolvedDeferralIds().size(),
                glossaryApplied,
                commit.glossaryAdditions().size() - glossaryApplied);
        return applied;
    }

    private @Nullable AppError firstUnknownSegment(final ChunkCommit commit, final Map<String, SegmentRecord> byId) {
        for (final SegmentRecord segment : commit.segments()) {
            if (!byId.containsKey(segment.segmentId())) {
                log.debug(
                        "Commit refused projectId={} unknownSegmentId={} code={}",
                        commit.projectId(),
                        segment.segmentId(),
                        ErrorCode.validation);
                return unknownSegment(commit.projectId(), segment.segmentId());
            }
        }
        return null;
    }

    private void applyAll(final ChunkCommit commit, final Map<String, SegmentRecord> byId) {
        for (final SegmentRecord segment : commit.segments()) {
            byId.put(segment.segmentId(), segment);
        }
        final Map<String, TmEntry> tm = store.tm(commit.projectId());
        for (final TmEntry entry : commit.tmEntries()) {
            tm.put(InMemoryStore.tmKey(entry.sourceHash(), entry.contextKey()), entry);
        }
        final Map<String, Deferral> deferrals = store.deferrals(commit.projectId());
        // Resolved first: a new proposal shares the key of the earlier one it supersedes.
        final Set<String> resolved = Set.copyOf(commit.resolvedDeferralIds());
        deferrals.values().removeIf(open -> resolved.contains(open.id()));
        for (final Deferral deferral : commit.deferrals()) {
            deferrals.putIfAbsent(
                    InMemoryStore.deferralKey(deferral.segmentId(), deferral.reason(), deferral.waitingOn()), deferral);
        }
        final RunRecord run = commit.run();
        if (run != null) {
            final RunRecord held = store.keepRun(run);
            log.debug(
                    "Commit run projectId={} runId={} state={} kept={}",
                    commit.projectId(),
                    run.runId(),
                    run.state(),
                    held.equals(run));
        }
    }

    private int applyGlossaryAdditions(final ChunkCommit commit) {
        final ProjectGlossary glossary = store.glossary(commit.projectId());
        final GlossaryIndex index = GlossaryIndex.of(glossary.allInInsertionOrder());
        int applied = 0;
        for (final GlossaryEntry entry : commit.glossaryAdditions()) {
            if (index.holderOf(entry).isPresent()
                    || GlossaryIndex.keysOf(entry).stream().anyMatch(glossary.removedKeys()::contains)) {
                log.trace("Glossary addition skipped projectId={} term={}", commit.projectId(), entry.term());
                continue;
            }
            glossary.put(entry);
            index.add(entry);
            applied++;
        }
        return applied;
    }

    private static AppError unknownSegment(final String projectId, final String segmentId) {
        return AppError.of(
                ErrorCode.validation,
                "Unknown segment",
                "No segment '" + segmentId + "' belongs to project '" + projectId + "'.");
    }

    private static AppError internalError(final Throwable cause) {
        final AppError error =
                AppError.of(ErrorCode.internal, "Commit failure", "The chunk could not be committed.", null, cause);
        log.error("Unexpected checkpoint failure code={}", error.code(), cause);
        return error;
    }

    @Override
    public Result<Integer> commitNames(final NamesCommit commit) {
        Objects.requireNonNull(commit, "commit");
        final String projectId = commit.projectId();
        logNames(commit);
        final Lock writeLock = store.lock().writeLock();
        writeLock.lock();
        try {
            final Project project = store.projects().get(projectId);
            if (project == null) {
                log.debug(
                        "Names commit refused projectId={} code={}: no such project", projectId, ErrorCode.validation);
                return Result.err(refusal("Unknown project", "No project '" + projectId + "' is stored."));
            }
            final ProjectGlossary next = store.glossary(projectId).copy();
            final AppError refused = applyToCopy(next, commit);
            if (refused != null) {
                log.debug("Names commit refused projectId={} code={}", projectId, refused.code());
                return Result.err(refused);
            }
            storeNames(project, next, commit);
            log.debug("Names commit applied projectId={}", projectId);
            return Result.ok(namesApplied(commit));
        } catch (Exception cause) {
            return Result.err(internalError(cause));
        } finally {
            writeLock.unlock();
        }
    }

    private static void logNames(final NamesCommit commit) {
        log.debug(
                "Names commit projectId={} removed={} changed={} added={} deferrals={}",
                commit.projectId(),
                commit.removedEntryIds().size(),
                commit.changed().size(),
                commit.added().size(),
                commit.deferrals().size());
    }

    private static int namesApplied(final NamesCommit commit) {
        return commit.removedEntryIds().size()
                + commit.changed().size()
                + commit.added().size()
                + commit.deferrals().size();
    }

    private void storeNames(final Project project, final ProjectGlossary next, final NamesCommit commit) {
        final String projectId = commit.projectId();
        store.replaceGlossary(projectId, next);
        final Map<String, Deferral> deferrals = store.deferrals(projectId);
        for (final Deferral deferral : commit.deferrals()) {
            deferrals.putIfAbsent(
                    InMemoryStore.deferralKey(deferral.segmentId(), deferral.reason(), deferral.waitingOn()), deferral);
        }
        store.projects().put(projectId, project.withPrepare(project.prepare().withNamesDone()));
    }

    private static @Nullable AppError applyToCopy(final ProjectGlossary glossary, final NamesCommit commit) {
        for (final String removedId : commit.removedEntryIds()) {
            if (!glossary.remove(removedId)) {
                return refusal(
                        "Unknown glossary entry",
                        "No glossary entry '" + removedId + "' exists in project '" + commit.projectId() + "'.");
            }
        }
        for (final GlossaryEntry entry : commit.changed()) {
            if (!glossary.replace(entry)) {
                return refusal(
                        "Unknown glossary entry",
                        "No glossary entry '" + entry.id() + "' exists in project '" + commit.projectId() + "'.");
            }
        }
        for (final GlossaryEntry entry : commit.added()) {
            if (!glossary.add(entry)) {
                return refusal(
                        "Duplicate glossary term",
                        "That term already exists in this project's glossary, ignoring case.");
            }
        }
        return null;
    }

    private static AppError refusal(final String title, final String message) {
        return AppError.of(ErrorCode.validation, title, message);
    }
}
