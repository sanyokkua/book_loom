package ua.bookloom.persistence.sqlite;

import static ua.bookloom.util.contract.ArgNames.PROJECT_ID;

import com.google.inject.Inject;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jdbi.v3.core.Handle;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.util.text.GlossaryKeys;

/**
 * Stores a project's glossary as one {@link GlossaryDocument} in {@code project_docs}. Every change reads, changes
 * and writes the document inside one write transaction on the single writer, so a person's edit and a run's addition
 * made at the same moment both survive ({@code design.md} D9). Terms are matched by their {@link GlossaryKeys} key
 * against every lemma and form ({@link ua.bookloom.persistence.GlossaryIndex}), and removed terms are kept with the
 * document, so they are still remembered after a restart.
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_ = {@Inject})
public final class SqliteGlossaryRepository implements GlossaryRepository {

    private final SqliteDatabase db;
    private final JsonCodec codec;

    @Override
    public Result<GlossaryEntry> add(final GlossaryEntry entry) {
        Objects.requireNonNull(entry, "entry");
        return db.write("glossary add", h -> addIn(h, entry)).flatMap(Function.identity());
    }

    private Result<GlossaryEntry> addIn(final Handle h, final GlossaryEntry entry) {
        final Result<GlossaryDocument> next = adding(load(h, codec, entry.projectId()), entry);
        if (next.isErr()) {
            log.debug(
                    "Glossary add refused as duplicate projectId={} termLength={}",
                    entry.projectId(),
                    entry.term().length());
            return Result.err(Objects.requireNonNull(next.error(), "error"));
        }
        store(h, codec, entry.projectId(), Objects.requireNonNull(next.data(), "data"));
        log.debug("Glossary term added projectId={} entryId={}", entry.projectId(), entry.id());
        return Result.ok(entry);
    }

    @Override
    public Result<GlossaryEntry> update(final GlossaryEntry entry) {
        Objects.requireNonNull(entry, "entry");
        return db.write("glossary update", h -> replaceIn(h, entry)).flatMap(Function.identity());
    }

    private Result<GlossaryEntry> replaceIn(final Handle h, final GlossaryEntry entry) {
        final Result<GlossaryDocument> next = replacing(load(h, codec, entry.projectId()), entry);
        if (next.isErr()) {
            log.debug("Glossary update refused as unknown projectId={} entryId={}", entry.projectId(), entry.id());
            return Result.err(Objects.requireNonNull(next.error(), "error"));
        }
        store(h, codec, entry.projectId(), Objects.requireNonNull(next.data(), "data"));
        log.debug("Glossary term replaced projectId={} entryId={}", entry.projectId(), entry.id());
        return Result.ok(entry);
    }

    // One read-modify-write of the document for all of them; a refused entry leaves the document as it was.
    @Override
    public Result<List<GlossaryEntry>> putAll(final String projectId, final List<GlossaryEntry> entries) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(entries, "entries");
        return db.write("glossary putAll", h -> {
                    final Optional<GlossaryDocument> next =
                            load(h, codec, projectId).putAll(entries);
                    if (next.isEmpty()) {
                        log.debug("Glossary putAll refused projectId={}: a term is held under another id", projectId);
                        return Result.<List<GlossaryEntry>>err(duplicateTerm());
                    }
                    store(h, codec, projectId, next.get());
                    log.debug("Glossary putAll projectId={} entries={}", projectId, entries.size());
                    return Result.ok(List.copyOf(entries));
                })
                .flatMap(Function.identity());
    }

    @Override
    public Result<Optional<GlossaryEntry>> update(
            final String projectId, final String term, final UnaryOperator<GlossaryEntry> change) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(change, "change");
        return db.write("glossary updateByTerm", h -> {
            final GlossaryDocument doc = load(h, codec, projectId);
            final Optional<GlossaryEntry> changed =
                    doc.findByKey(GlossaryKeys.of(term)).map(change);
            changed.ifPresent(entry -> store(h, codec, projectId, doc.replaced(entry)));
            log.debug("Glossary atomic update projectId={} present={}", projectId, changed.isPresent());
            return changed;
        });
    }

    @Override
    public Result<Boolean> remove(final String projectId, final String entryId) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(entryId, "entryId");
        return db.write("glossary remove", h -> {
            final GlossaryDocument doc = load(h, codec, projectId);
            final Optional<GlossaryEntry> removed = doc.findById(entryId);
            removed.ifPresent(entry -> store(h, codec, projectId, doc.without(entry)));
            log.debug("Glossary remove projectId={} entryId={} removed={}", projectId, entryId, removed.isPresent());
            return removed.isPresent();
        });
    }

    @Override
    public Result<GlossaryEntry> fold(final String projectId, final String foldedId, final GlossaryEntry kept) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(foldedId, "foldedId");
        Objects.requireNonNull(kept, "kept");
        return db.write("glossary fold", h -> {
                    final GlossaryDocument doc = load(h, codec, projectId);
                    if (doc.findById(foldedId).isEmpty()
                            || doc.findById(kept.id()).isEmpty()) {
                        log.debug("Glossary fold refused projectId={}: an entry is not held", projectId);
                        return Result.<GlossaryEntry>err(AppError.of(
                                ErrorCode.validation,
                                "Unknown glossary entry",
                                "No such glossary entry exists in project '" + projectId + "'."));
                    }
                    store(h, codec, projectId, doc.folded(foldedId, kept));
                    log.debug("Glossary fold projectId={} foldedId={} keptId={}", projectId, foldedId, kept.id());
                    return Result.ok(kept);
                })
                .flatMap(Function.identity());
    }

    @Override
    public Result<List<GlossaryEntry>> all(final String projectId) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        return db.read("glossary all", h -> {
            final List<GlossaryEntry> entries = load(h, codec, projectId).entries();
            log.debug("Glossary all projectId={} count={}", projectId, entries.size());
            return entries;
        });
    }

    @Override
    public Result<Optional<GlossaryEntry>> findByTerm(final String projectId, final String term) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(term, "term");
        log.debug("Glossary findByTerm projectId={} termLength={}", projectId, term.length());
        return db.read("glossary findByTerm", h -> load(h, codec, projectId).findByKey(GlossaryKeys.of(term)));
    }

    @Override
    public Result<Boolean> wasRemoved(final String projectId, final String term) {
        Objects.requireNonNull(projectId, PROJECT_ID);
        Objects.requireNonNull(term, "term");
        log.debug("Glossary wasRemoved projectId={} termLength={}", projectId, term.length());
        return db.read("glossary wasRemoved", h -> load(h, codec, projectId).wasRemoved(GlossaryKeys.of(term)));
    }

    /** The document with the entry added, or {@code validation} when its term or a form is held; the checkpoint shares it. */
    static Result<GlossaryDocument> adding(final GlossaryDocument doc, final GlossaryEntry entry) {
        return doc.holderOf(entry).isPresent() ? Result.err(duplicateTerm()) : Result.ok(doc.added(entry));
    }

    /** The document with the entry replaced, or {@code validation} when its id is not held; the checkpoint shares it. */
    static Result<GlossaryDocument> replacing(final GlossaryDocument doc, final GlossaryEntry entry) {
        return doc.findById(entry.id()).isEmpty()
                ? Result.err(unknownEntry(entry.projectId(), entry.id()))
                : Result.ok(doc.replaced(entry));
    }

    /** The document without the entry, its term remembered as removed, or {@code validation} when its id is not held. */
    static Result<GlossaryDocument> removing(final GlossaryDocument doc, final String projectId, final String entryId) {
        return doc.findById(entryId)
                .map(found -> Result.ok(doc.without(found)))
                .orElseGet(() -> Result.<GlossaryDocument>err(unknownEntry(projectId, entryId)));
    }

    private static AppError duplicateTerm() {
        return AppError.of(
                ErrorCode.validation,
                "Duplicate glossary term",
                "That term already exists in this project's glossary, ignoring case.");
    }

    private static AppError unknownEntry(final String projectId, final String entryId) {
        return AppError.of(
                ErrorCode.validation,
                "Unknown glossary entry",
                "No glossary entry '" + entryId + "' exists in project '" + projectId + "'.");
    }

    /** Reads a project's glossary, empty when it has none; the checkpoint shares it. */
    static GlossaryDocument load(final Handle h, final JsonCodec codec, final String projectId) {
        return ProjectDocs.read(h, codec, projectId, DocKind.GLOSSARY, GlossaryDocument.class)
                .orElseGet(GlossaryDocument::empty);
    }

    /** Writes a project's glossary; the checkpoint shares it. */
    static void store(final Handle h, final JsonCodec codec, final String projectId, final GlossaryDocument doc) {
        ProjectDocs.write(h, codec, projectId, DocKind.GLOSSARY, doc);
    }
}
