package ua.bookloom.app;

import com.google.inject.Injector;
import com.google.inject.Key;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.llm.knowledge.KnowledgeTables;
import ua.bookloom.llm.knowledge.ModelKnowledgeFiles;
import ua.bookloom.persistence.sqlite.SqliteDatabase;

/**
 * Two-phase startup, with the ordering enforced rather than described.
 *
 * <p>Phase 1 marks the services as constructed. It adds no I/O of its own, but in the window the database is already
 * open by then: an eager singleton reads the providers while the injector is built. Phase 2 opens resources — the window's database, whose
 * schema is applied on open. Its <em>position</em> is the load-bearing part: the database must be open before any job
 * handle exists, and the first scene must be built after Phase 2 so a settings read has a database behind it.
 *
 * <p>A step that nothing checks gets quietly reordered or deleted, so the order is not merely recorded here, it is <em>enforced</em>: {@link #phaseTwo} refuses to run
 * before {@link #phaseOne}, and {@link #sceneBuilt} refuses to run before {@link #phaseTwo}. A future change that
 * moves resource-opening after the first scene fails immediately and loudly, rather than working until the first
 * settings read returns a default from a database that was not open yet.
 */
@Slf4j
public final class AppLifecycle {

    /** Services constructed; this phase adds no I/O of its own. */
    public static final String PHASE_ONE = "phase-1-construct";

    /** Resources opened: the database file, its schema applied. */
    public static final String PHASE_TWO = "phase-2-open-resources";

    /** The first scene is built and shown. */
    public static final String SCENE = "scene-built";

    private final List<String> completed = new CopyOnWriteArrayList<>();

    /** The database phase 2 opened; {@code null} before, and for good when the graph has none or it failed to open. */
    private final AtomicReference<@Nullable SqliteDatabase> opened = new AtomicReference<>();

    /**
     * Phase 1: record that the graph assembled; this step itself touches no I/O.
     *
     * @param injector the built injector
     */
    public void phaseOne(Injector injector) {
        Objects.requireNonNull(injector, "injector");
        // Nothing to construct eagerly yet. The injector having assembled at all is this change's real signal:
        // a graph spanning eight JPMS modules either resolves or it does not.
        completed.add(PHASE_ONE);
    }

    /**
     * Phase 2: open resources — the database, when the graph holds one (the window's does, the command line's does
     * not), and the bundled model knowledge files, whose damage is a startup error like a database that will not open.
     *
     * @param injector the built injector
     * @throws IllegalStateException if phase 1 has not completed
     * @throws com.google.inject.ProvisionException if the database cannot be opened, which is a startup error
     * @throws IllegalStateException if a bundled knowledge file is damaged
     */
    public void phaseTwo(Injector injector) {
        Objects.requireNonNull(injector, "injector");
        require(PHASE_ONE, PHASE_TWO);
        if (injector.getExistingBinding(Key.get(SqliteDatabase.class)) != null) {
            opened.set(injector.getInstance(SqliteDatabase.class));
            log.info("phase 2: database opened");
        } else {
            log.debug("phase 2: no database in this graph");
        }
        loadModelKnowledge(injector);
        completed.add(PHASE_TWO);
    }

    private static void loadModelKnowledge(Injector injector) {
        final Result<KnowledgeTables> loaded =
                injector.getInstance(ModelKnowledgeFiles.class).load();
        final AppError error = loaded.error();
        if (error != null) {
            throw new IllegalStateException("model knowledge failed to load: " + error.message(), error.cause());
        }
        log.info("phase 2: model knowledge loaded");
    }

    /**
     * Records that the first scene has been built.
     *
     * @throws IllegalStateException if phase 2 has not completed
     */
    public void sceneBuilt() {
        require(PHASE_TWO, SCENE);
        completed.add(SCENE);
    }

    /**
     * Releases what phase 2 opened; called when the window stops. Only an instance phase 2 actually opened is closed:
     * asking the injector again after a failed phase 2 would try to open the database a second time during shutdown.
     */
    public void close() {
        final SqliteDatabase database = opened.getAndSet(null);
        if (database == null) {
            log.debug("close: no database was opened");
            return;
        }
        database.close();
        log.info("database closed");
    }

    /**
     * The steps that have completed, in the order they ran.
     *
     * @return an immutable snapshot
     */
    // test seam: lets the boot smoke assert the startup steps in order
    public List<String> completedSteps() {
        return List.copyOf(completed);
    }

    private void require(String prerequisite, String step) {
        if (!completed.contains(prerequisite)) {
            throw new IllegalStateException(
                    step + " ran before " + prerequisite + "; the startup order is a contract, not a convention");
        }
    }
}
