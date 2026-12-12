package ua.bookloom.persistence.memory;

import com.google.inject.Singleton;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.ExportRecord;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.PromptFrame;
import ua.bookloom.api.project.RunRecord;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TmEntry;
import ua.bookloom.persistence.GlossaryIndex;
import ua.bookloom.util.text.GlossaryKeys;

/**
 * The shared, per-injector state every in-memory adapter reads and writes — one project map and one segment table
 * per project id, plus the single lock that keeps a chunk commit from ever being half-visible to a multi-record
 * read ({@code design.md} D2, ADR-0034).
 *
 * <p>A single-key operation ({@link ProjectSegments#byId()}'s {@code ConcurrentHashMap.compute}) needs no lock of
 * its own; only a multi-record read (first-pending, counts, flagged, by-unit, all) and a multi-record write
 * (loading a project's segments, committing a chunk) take this lock, for reading and writing respectively.
 *
 * <p>{@code @Singleton} is declared on the class itself, rather than bound in {@code InMemoryPersistenceModule}, because
 * this class is package-private to {@code .memory} and so cannot be named from the {@code ua.bookloom.persistence}
 * package the module lives in; Guice's implicit (JIT) binding still honours a class-level scope annotation.
 */
@Singleton
final class InMemoryStore {

    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final Map<String, Project> projects = new ConcurrentHashMap<>();
    private final Map<String, ProjectSegments> segmentsByProject = new ConcurrentHashMap<>();
    private final Map<String, ProjectGlossary> glossaryByProject = new ConcurrentHashMap<>();
    private final Map<String, Map<String, TmEntry>> tmByProject = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Deferral>> deferralsByProject = new ConcurrentHashMap<>();
    private final Map<String, ExportRecord> exportByProject = new ConcurrentHashMap<>();
    private final Map<String, RunRecord> latestRunByProject = new ConcurrentHashMap<>();
    private final Map<String, Map<String, PromptFrame>> framesByProject = new ConcurrentHashMap<>();

    ReadWriteLock lock() {
        return lock;
    }

    Map<String, ExportRecord> exports() {
        return exportByProject;
    }

    Map<String, Project> projects() {
        return projects;
    }

    /**
     * Returns the segment table for a project, creating an empty one on first use so a read against an unknown
     * project answers empty rather than failing.
     */
    ProjectSegments segments(final String projectId) {
        return segmentsByProject.computeIfAbsent(projectId, id -> new ProjectSegments());
    }

    /**
     * Returns the glossary table for a project, creating an empty one on first use.
     */
    ProjectGlossary glossary(final String projectId) {
        return glossaryByProject.computeIfAbsent(projectId, id -> new ProjectGlossary());
    }

    /** Replaces a project's glossary with another; the caller holds the write lock. */
    void replaceGlossary(final String projectId, final ProjectGlossary glossary) {
        glossaryByProject.put(projectId, glossary);
    }

    /**
     * Returns the translation-memory table for a project, keyed {@code sourceHash + '\0' + contextKey}, creating an
     * empty one on first use.
     */
    Map<String, TmEntry> tm(final String projectId) {
        return tmByProject.computeIfAbsent(projectId, id -> new ConcurrentHashMap<>());
    }

    /**
     * Returns the deferral table for a project, keyed {@code segmentId + '\0' + reason}, creating an empty one on
     * first use.
     */
    Map<String, Deferral> deferrals(final String projectId) {
        return deferralsByProject.computeIfAbsent(projectId, id -> new ConcurrentHashMap<>());
    }

    /**
     * Keeps a project's run started last, by the SQLite adapter's rule: the offered record replaces the held one when
     * it is the same run or was started no earlier, and is otherwise dropped.
     *
     * @return the record held afterwards
     */
    RunRecord keepRun(final RunRecord run) {
        return latestRunByProject.merge(
                run.projectId(),
                run,
                (held, offered) -> held.runId().equals(offered.runId())
                                || !offered.startedAt().isBefore(held.startedAt())
                        ? offered
                        : held);
    }

    /** The project's run started last, or {@code null} when it has none. */
    @Nullable
    RunRecord latestRun(final String projectId) {
        return latestRunByProject.get(projectId);
    }

    /** Returns a project's prompt frames keyed by hash, creating an empty table on first use. */
    Map<String, PromptFrame> frames(final String projectId) {
        return framesByProject.computeIfAbsent(projectId, id -> new ConcurrentHashMap<>());
    }

    /**
     * Forgets everything kept under a project id, as the SQLite schema's cascade does when a project is deleted. The
     * caller holds the write lock.
     */
    void forget(final String projectId) {
        segmentsByProject.remove(projectId);
        glossaryByProject.remove(projectId);
        tmByProject.remove(projectId);
        deferralsByProject.remove(projectId);
        exportByProject.remove(projectId);
        latestRunByProject.remove(projectId);
        framesByProject.remove(projectId);
    }

    /**
     * The translation-memory key one project's source hash and context key are stored under.
     */
    static String tmKey(final String sourceHash, final String contextKey) {
        return sourceHash + '\u0000' + contextKey;
    }

    /**
     * The deferral key one project's segment id, reason and waiting-on are stored under, the triple a deferral add is
     * idempotent on. A missing waiting-on is empty, so two changed terms in one segment stay two deferrals.
     */
    static String deferralKey(final String segmentId, final DeferralReason reason, @Nullable final String waitingOn) {
        return segmentId + '\u0000' + reason.name() + '\u0000' + (waitingOn == null ? "" : waitingOn);
    }

    /**
     * One project's glossary: entries by id, a lookup by {@link GlossaryKeys} over lemmas and forms for the duplicate rule,
     * and the set of term keys removed this session so a re-proposed name is not silently re-added.
     */
    static final class ProjectGlossary {

        private final Map<String, GlossaryEntry> byId = new ConcurrentHashMap<>();
        private final CopyOnWriteArrayList<String> insertionOrder = new CopyOnWriteArrayList<>();
        private final Set<String> removedKeys = ConcurrentHashMap.newKeySet();

        Map<String, GlossaryEntry> byId() {
            return byId;
        }

        Set<String> removedKeys() {
            return removedKeys;
        }

        // The lemma first, else the first entry in insertion order that lists the key as a form.
        Optional<GlossaryEntry> findByKey(final String key) {
            return GlossaryIndex.of(allInInsertionOrder()).find(key);
        }

        Optional<GlossaryEntry> holderOf(final GlossaryEntry entry) {
            return GlossaryIndex.of(allInInsertionOrder()).holderOf(entry);
        }

        /** Adds an entry and forgets its removal; {@code false}, nothing changed, when its term or a form is held. */
        boolean add(final GlossaryEntry entry) {
            if (holderOf(entry).isPresent()) {
                return false;
            }
            put(entry);
            GlossaryIndex.keysOf(entry).forEach(removedKeys::remove);
            return true;
        }

        /** Replaces the entry of the same id; {@code false}, nothing changed, when no entry has that id. */
        boolean replace(final GlossaryEntry entry) {
            if (!byId.containsKey(entry.id())) {
                return false;
            }
            put(entry);
            return true;
        }

        /** Removes the entry and remembers its term and forms as removed; {@code false} when no entry has that id. */
        boolean remove(final String entryId) {
            final Optional<GlossaryEntry> removed = removeById(entryId);
            removed.ifPresent(entry -> removedKeys.addAll(GlossaryIndex.keysOf(entry)));
            return removed.isPresent();
        }

        /** A copy that shares nothing with this one, to apply a change to before it replaces the live glossary. */
        ProjectGlossary copy() {
            final ProjectGlossary copy = new ProjectGlossary();
            allInInsertionOrder().forEach(copy::put);
            copy.removedKeys.addAll(removedKeys);
            return copy;
        }

        void put(final GlossaryEntry entry) {
            if (byId.putIfAbsent(entry.id(), entry) != null) {
                byId.put(entry.id(), entry);
            } else {
                insertionOrder.add(entry.id());
            }
        }

        Optional<GlossaryEntry> update(final String key, final UnaryOperator<GlossaryEntry> change) {
            return findByKey(key).map(found -> byId.computeIfPresent(found.id(), (id, held) -> change.apply(held)));
        }

        Optional<GlossaryEntry> removeById(final String entryId) {
            final GlossaryEntry removed = byId.remove(entryId);
            if (removed != null) {
                insertionOrder.remove(entryId);
            }
            return Optional.ofNullable(removed);
        }

        List<GlossaryEntry> allInInsertionOrder() {
            final List<GlossaryEntry> result = new ArrayList<>(insertionOrder.size());
            for (final String id : insertionOrder) {
                final GlossaryEntry entry = byId.get(id);
                if (entry != null) {
                    result.add(entry);
                }
            }
            return List.copyOf(result);
        }
    }

    /**
     * One project's segment records: a concurrency-safe by-id map for atomic per-key updates, and a separately held
     * document-order id list — replaced wholesale on {@link #replaceAll}, read without locking otherwise, since the
     * order of ids never changes between one {@code saveAll}/commit and the next.
     */
    static final class ProjectSegments {

        private final AtomicReference<List<String>> orderedIds = new AtomicReference<>(List.of());
        private final Map<String, SegmentRecord> byId = new ConcurrentHashMap<>();

        List<String> orderedIds() {
            return Objects.requireNonNull(orderedIds.get(), "orderedIds");
        }

        Map<String, SegmentRecord> byId() {
            return byId;
        }

        /**
         * Replaces every record, recording the given list's order as this project's document order.
         *
         * @param records the segment records in document order
         */
        void replaceAll(final List<SegmentRecord> records) {
            byId.clear();
            final List<String> ids = new ArrayList<>(records.size());
            for (final SegmentRecord record : records) {
                byId.put(record.segmentId(), record);
                ids.add(record.segmentId());
            }
            orderedIds.set(List.copyOf(ids));
        }
    }
}
