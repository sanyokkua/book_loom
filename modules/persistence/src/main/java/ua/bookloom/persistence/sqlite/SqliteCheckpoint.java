package ua.bookloom.persistence.sqlite;

import com.google.inject.Inject;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jdbi.v3.core.Handle;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.project.ChunkCommit;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamesCommit;
import ua.bookloom.api.project.RunRecord;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TmEntry;
import ua.bookloom.persistence.GlossaryIndex;

/**
 * Writes one chunk's segment decisions, translation-memory entries, deferrals, glossary additions and run record in one write
 * transaction, so a failure anywhere rolls the whole chunk back and a reader never sees half of it (ADR-0034's
 * commit rule, {@code design.md} D9). The glossary additions are a read-modify-write of the stored glossary inside
 * the same transaction, so they never overwrite a person's edit.
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_ = {@Inject})
public final class SqliteCheckpoint implements CheckpointPort {

    private final SqliteDatabase db;
    private final JsonCodec codec;

    @Override
    public Result<Integer> commit(final ChunkCommit commit) {
        Objects.requireNonNull(commit, "commit");
        log.debug(
                "Commit projectId={} segments={} verdicts={} tmEntries={} deferrals={} resolvedDeferrals={} "
                        + "glossaryAdditions={}",
                commit.projectId(),
                commit.segments().size(),
                commit.verdictCount(),
                commit.tmEntries().size(),
                commit.deferrals().size(),
                commit.resolvedDeferralIds().size(),
                commit.glossaryAdditions().size());
        return db.write("checkpoint commit", h -> commitIn(h, commit)).flatMap(Function.identity());
    }

    private Result<Integer> commitIn(final Handle h, final ChunkCommit commit) {
        final String projectId = commit.projectId();
        final Optional<String> unknown = firstUnknownSegment(h, commit);
        if (unknown.isPresent()) {
            log.debug(
                    "Commit refused projectId={} unknownSegmentId={} code={}",
                    projectId,
                    unknown.get(),
                    ErrorCode.validation);
            return Result.err(SqliteSegmentRepository.unknownSegment(projectId, unknown.get()));
        }
        writeRows(h, commit);
        final int glossaryApplied = applyGlossaryAdditions(h, commit);
        log.debug(
                "Commit applied projectId={} glossaryApplied={} glossarySkipped={}",
                projectId,
                glossaryApplied,
                commit.glossaryAdditions().size() - glossaryApplied);
        return Result.ok(commit.segments().size()
                + commit.tmEntries().size()
                + commit.deferrals().size()
                + glossaryApplied);
    }

    private void writeRows(final Handle h, final ChunkCommit commit) {
        final String projectId = commit.projectId();
        for (final SegmentRecord segment : commit.segments()) {
            SqliteSegmentRepository.writeRow(h, codec, projectId, segment.segmentId(), segment);
        }
        for (final TmEntry entry : commit.tmEntries()) {
            SqliteTmRepository.upsert(h, codec, projectId, entry);
        }
        // Resolved first: a new proposal shares the key of the earlier one it supersedes.
        for (final String deferralId : commit.resolvedDeferralIds()) {
            SqliteDeferralRepository.resolveIn(h, projectId, deferralId);
        }
        for (final Deferral deferral : commit.deferrals()) {
            SqliteDeferralRepository.insertIfAbsent(h, codec, projectId, deferral);
        }
        final RunRecord run = commit.run();
        if (run != null) {
            SqliteRunRepository.saveIn(h, codec, run);
        }
    }

    private static Optional<String> firstUnknownSegment(final Handle h, final ChunkCommit commit) {
        if (commit.segments().isEmpty()) {
            return Optional.empty();
        }
        final Set<String> stored =
                new HashSet<>(h.createQuery("SELECT segment_id FROM segments WHERE project_id = :project")
                        .bind("project", commit.projectId())
                        .mapTo(String.class)
                        .list());
        return commit.segments().stream()
                .map(SegmentRecord::segmentId)
                .filter(id -> !stored.contains(id))
                .findFirst();
    }

    /**
     * Adds each new term; one whose lemma or a form is held as a lemma or a form, ignoring case, or was removed by the
     * person is skipped.
     */
    private int applyGlossaryAdditions(final Handle h, final ChunkCommit commit) {
        if (commit.glossaryAdditions().isEmpty()) {
            return 0;
        }
        GlossaryDocument doc = SqliteGlossaryRepository.load(h, codec, commit.projectId());
        final GlossaryIndex index = GlossaryIndex.of(doc.entries());
        int applied = 0;
        for (final GlossaryEntry entry : commit.glossaryAdditions()) {
            if (index.holderOf(entry).isPresent()
                    || GlossaryIndex.keysOf(entry).stream().anyMatch(doc::wasRemoved)) {
                log.trace("Glossary addition skipped projectId={} term={}", commit.projectId(), entry.term());
                continue;
            }
            doc = doc.added(entry);
            index.add(entry);
            applied++;
        }
        if (applied > 0) {
            SqliteGlossaryRepository.store(h, codec, commit.projectId(), doc);
        }
        return applied;
    }

    @Override
    public Result<Integer> commitNames(final NamesCommit commit) {
        Objects.requireNonNull(commit, "commit");
        log.debug(
                "Names commit projectId={} removed={} changed={} added={} deferrals={}",
                commit.projectId(),
                commit.removedEntryIds().size(),
                commit.changed().size(),
                commit.added().size(),
                commit.deferrals().size());
        return db.write("checkpoint names", h -> namesIn(h, commit)).flatMap(Function.identity());
    }

    // Nothing is stored before the whole glossary has been folded, so a refusal leaves the transaction empty.
    private Result<Integer> namesIn(final Handle h, final NamesCommit commit) {
        final String projectId = commit.projectId();
        final int projects = h.createQuery("SELECT count(*) FROM projects WHERE id = :id")
                .bind("id", projectId)
                .mapTo(Integer.class)
                .one();
        if (projects == 0) {
            log.debug("Names commit refused projectId={} code={}: no such project", projectId, ErrorCode.validation);
            return Result.err(unknownProject(projectId));
        }
        final Result<GlossaryDocument> folded = foldNames(SqliteGlossaryRepository.load(h, codec, projectId), commit);
        if (folded.isErr()) {
            log.debug("Names commit refused projectId={} code={}", projectId, ErrorCode.validation);
            return Result.err(Objects.requireNonNull(folded.error(), "error"));
        }
        SqliteGlossaryRepository.store(h, codec, projectId, Objects.requireNonNull(folded.data(), "data"));
        for (final Deferral deferral : commit.deferrals()) {
            SqliteDeferralRepository.insertIfAbsent(h, codec, projectId, deferral);
        }
        SqliteProjectRepository.storePrepare(
                h,
                codec,
                projectId,
                SqliteProjectRepository.prepareOf(h, codec, projectId).withNamesDone());
        log.debug("Names commit applied projectId={}", projectId);
        return Result.ok(commit.removedEntryIds().size()
                + commit.changed().size()
                + commit.added().size()
                + commit.deferrals().size());
    }

    private static Result<GlossaryDocument> foldNames(final GlossaryDocument start, final NamesCommit commit) {
        final String projectId = commit.projectId();
        Result<GlossaryDocument> doc = Result.ok(start);
        for (final String removedId : commit.removedEntryIds()) {
            doc = doc.flatMap(held -> SqliteGlossaryRepository.removing(held, projectId, removedId));
        }
        for (final GlossaryEntry entry : commit.changed()) {
            doc = doc.flatMap(held -> SqliteGlossaryRepository.replacing(held, entry));
        }
        for (final GlossaryEntry entry : commit.added()) {
            doc = doc.flatMap(held -> SqliteGlossaryRepository.adding(held, entry));
        }
        return doc;
    }

    private static AppError unknownProject(final String projectId) {
        return AppError.of(ErrorCode.validation, "Unknown project", "No project '" + projectId + "' is stored.");
    }
}
