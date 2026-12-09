# BookLoom architecture overview

*How BookLoom is built: its eight modules, how they call each other, how the app starts, and the rules the code keeps
about errors, threads, storage, logs and the network. For developers, and for the owner to recall why it is built so.*

## What BookLoom is

BookLoom is a desktop app that translates whole books. It reads EPUB, FB2, Markdown and TXT files. The translating is
done by a language model that runs on the same computer (Ollama, LM Studio, llama-server and similar) or by any
service that speaks the OpenAI-compatible protocol.

The translated book keeps everything except the words: chapters, ids, links, images and fonts stay as they were. If
nothing is translated, the written book is equal to the source when both are compared in a normalised form (see
[document engine](document-engine.md)).

The same translation code runs from the window and from a command line without a window
(`./gradlew -q :app:translate`, see [running](../development/running.md)). Work is kept in a project, so a stopped
run continues where it stopped. Export is a separate action and never calls the model.

## Goals and constraints

| Goal | What it means in code |
|---|---|
| Works offline | Opening, translating with a local model and exporting need no network. Only `:llm` holds HTTP code. |
| Private when used with local models | With a local model the book stays on this computer. With a provider on another computer, the text being translated goes to that provider's host; that is the person's choice, and there is no consent step for it. |
| The book keeps its structure | The parsed book is never rebuilt; only text and a short list of attribute values change. |
| One model call at a time | A local model serves one request well; all calls wait in one queue (`InferenceGate`). |
| Failures are values | Operations between modules return a `Result`; no exception crosses a module edge. |
| No stored secrets | A provider's key is stored as the *name* of an environment variable, never as the key itself. |

## Module layering

BookLoom is eight Gradle modules. Each lives in `modules/<name>` (ADR-0021). A module may only call the modules
below it, so the graph has no cycles:

```mermaid
flowchart TD
    app[":app — start, wiring, command line"]
    ui[":ui — JavaFX screens"]
    pipeline[":pipeline — translation engine"]
    document[":document — read and write books"]
    llm[":llm — talk to the model"]
    persistence[":persistence — storage"]
    util[":util — paths, hashing, languages"]
    api[":api — interfaces and records"]
    app --> ui
    app --> pipeline
    ui --> pipeline
    pipeline --> document
    pipeline --> llm
    pipeline --> persistence
    document --> util
    llm --> util
    persistence --> util
    util --> api
```

The picture leaves out some arrows to stay readable: all other modules can use `:api`, the modules above `:util` can
use `:util`, and `:app` may use every module. The `:api` module depends on no other BookLoom module. The exact list of
allowed edges is `ModuleGraph.ALLOWED_EDGES` in
`modules/app/src/archTest/java/ua/bookloom/archtest/ModuleGraph.java`, and a test fails the build on any other edge.
Only `:ui` and `:app` may use JavaFX.

**`:api` — the contracts.** Interfaces, records and enums that every other module shares, with no framework in them:
the book model (`Document`, `Segment`), the error types (`Result`, `AppError`, `ErrorCode`) and the interfaces each
module offers. Example: `DocumentPort.open(Path)` is declared here; `:pipeline` calls it and `:document` answers it.

**`:util` — small shared helpers.** Data and log folders per operating system (`AppPathsResolver`), hashing
(`HashUtil`), the list of 34 languages offered in the window (`Languages`), and safe file writes (`FileWrites`).
Example: `Launcher` calls `AppPathsResolver.resolve()` to learn where `bookloom.db` lives.

**`:document` — books in and out.** Opens the four formats, splits them into paragraphs, hides inline markup behind
placeholders, puts the markup back, and writes the book. Example: `DocumentPort.unmask(format, segment, text)` turns
`the ⟦g0⟧old⟦g1⟧ door` back into `the *old* door`. Details: [document engine](document-engine.md).

**`:llm` — talking to the model.** Two clients (Ollama's own protocol and the OpenAI-compatible one), the one-at-a-time
queue, retries, engine detection, per-model settings and provider checks. Example: `ChatModelFactory.create(selection)`
returns a `ChatModel`, and `ChatModel.chat(request)` sends one request. Details:
[LLM providers](../pipeline/llm-providers.md).

**`:persistence` — storage.** Two sets of storage classes behind the same interfaces: SQLite for the window, in memory
for the command line and tests. Example: `CheckpointPort.commit(chunkCommit)` saves a finished piece of the book in
one transaction.

**`:pipeline` — the translation engine.** Prompts, the context of each call, the checks, the one repair, Proofread,
the glossary, the translation memory, projects and export. Example: `TranslationEngine.newJob(request, model)` returns a
`TranslationJob` whose `run()` translates the stored project. Details:
[translation pipeline](../pipeline/translation-pipeline.md).

**`:ui` — the window.** JavaFX screens, the state mirror, themes and the two interface languages. Example:
`TranslationRunner` calls `TranslationJob.run()` on a background thread and shows its events. Details: [UI](ui.md).

**`:app` — start and wiring.** The process entry point, logging setup, the single-instance lock, the Guice setup that
connects interfaces to implementations, the command line and the architecture tests. Example: `Launcher.main` takes
the lock, configures logging, then starts `BookLoomApplication`.

`modules/build-logic` holds the shared Gradle settings; it is not part of the app.

## Interfaces and who implements them

A module that needs another module's work holds an `:api` interface, never the other module's class. This keeps the
arrows pointing down and lets a test hand in a small fake. Guice, the wiring library, decides at startup which class
answers each interface.

| Interface (`ua.bookloom.api…`) | Implemented by | Module |
|---|---|---|
| `document.DocumentPort`, `document.BookInspector`, `document.SentenceSplitter` | `DocumentService`, `BookInspectorService`, `IcuSentenceSplitter` | `:document` |
| `llm.ChatModelFactory`, `llm.ProviderVerifier`, `llm.ModelCatalog` | `ChatModelFactoryImpl`, `ProviderVerifierImpl`, `ModelCatalogService` | `:llm` |
| `llm.ProviderConfigs` and the storage interfaces in `persistence` (`SettingsRepository`, `ModelSettingsRepository`, `ProjectRepository`, `SegmentRepository`, `GlossaryRepository`, `TmRepository`, `DeferralRepository`, `RunRepository`, `PromptFrameRepository`, `StorageInfo`, `CheckpointPort`) | one `Sqlite…` and one `InMemory…` class each | `:persistence` |
| `pipeline.TranslationEngine` | `TranslationEngineImpl` | `:pipeline` |
| `pipeline.ProjectService`, `ExportService`, `GlossaryService`, `NamesPass`, `ReviewDesk`, `SetupAssistant` | `ProjectServiceImpl`, `ExportServiceImpl`, `GlossaryServiceImpl`, `NamesPassImpl`, `ReviewDeskImpl`, `SetupAssistantImpl` | `:pipeline` |

The engine never picks a provider. It is handed a `ChatModel` that is already bound to one (ADR-0033). Per-model
details such as the reasoning switch or the sampling values are looked up inside `:llm` on every call (ADR-0047).

## Startup and the composition root

The "composition root" is the one place where all modules are connected. In BookLoom it is `:app`.

**Before the window.** `Launcher.main` runs these steps in order, before JavaFX and before any logging exists:

1. Decide the environment: `BOOKLOOM_ENV`, else the `-Dbookloom.env` stamp of a packaged build, else the packaged
   launcher's own property, else a development run.
2. Decide the data and log folders (`AppPathsResolver`). A development run uses its own folder, for example
   `BookLoom-Dev` instead of `BookLoom` on macOS, so test work never mixes with real projects. `BOOKLOOM_DATA_DIR`
   replaces the folder when it is an absolute path; a blank or relative value is ignored.
3. Create those folders.
4. Take the single-instance lock (below).
5. Configure logging, then start JavaFX. A failure before the window shows `StartupFailureDialog` and exits with
   code 1.

The resolver reads environment variables and system properties through two functions passed to it, not by calling
`System.getenv` itself. That lets a test check the Windows, macOS and Linux layouts on one machine. The folders for
each system are listed in [running](../development/running.md).

**The single-instance lock.** `SingleInstanceLock` locks the file `bookloom.lock` in the data folder without waiting
(`FileChannel.tryLock`). A second copy of the app cannot get it: it shows "BookLoom is already running" and exits with
code 0, because doing nothing is the right result there (`ErrorCode.busy`, ADR-0022). The lock exists so that two
copies never write one database. The operating system frees it if the app crashes, so a crash never leaves the app
unable to start.

**Building the window.** `BookLoomApplication.init` builds the Guice injector from `CoreModules` (wiring shared with
the command line), `DesktopModule` and `UiModule`. Then `AppLifecycle` runs two phases:

- Phase 1 records that the service graph is built.
- Phase 2 makes sure the database is open and loads the bundled model-knowledge files. A damaged file or a database
  that cannot be opened stops the start with a message.
- The first screen is built only after phase 2. `AppLifecycle` throws if a later step runs before an earlier one, so a
  future change cannot reorder them by accident.

The database is in fact opened while Guice builds the graph, because one service that is created at once reads the
stored providers. After phase 2, `init` reads the stored interface language and theme once, before any screen exists,
so a screen never shows half in one language.

`CoreModules(startup, persistence)` installs `AppModule` (paths, environment, the two thread pools), `DocumentModule`,
`LlmModule`, the storage module it is given, and `PipelineModule`. The window gives it `SqlitePersistenceModule`; the
command line (`TranslateLauncher`, which repeats the launcher steps without JavaFX) and most tests give it
`InMemoryPersistenceModule`. Both paths therefore build the same services and differ only in storage.

Services get what they need through their constructor, never by looking it up. A Guice-built service uses
`@RequiredArgsConstructor(onConstructor_ = {@Inject})`.

**Closing.** Closing the window while work is under way asks first (`ExitGuard`). `BookLoomApplication.stop` keeps the
window's place for a restart and closes the database (`AppLifecycle.close`). The launcher then releases the lock.

**Restart.** "Restart now" (offered, for example, after the interface language changes) leaves the next command in
`PendingRestart`. The launcher starts the new copy only after this one has closed the database and released the lock,
so the new copy never meets files that are still held. The window's size and place go with it.

**Safe file writes.** A file BookLoom writes, such as a glossary CSV or an exported book, is first written to a new
hidden file beside the target. BookLoom then replaces the target in one operation where the file system supports it
(`ATOMIC_MOVE` with replace), so a reader never sees a half-written file. If the file system has no atomic move, it
falls back to an ordinary replacement. `FileWrites` does this for text files and `Publication` for exported books.

## Data flow: import to export

```mermaid
flowchart TD
    file["Book file"] --> inspect["Inspect: readable? language? chapters?"]
    inspect --> open["Open: skeleton plus ordered paragraphs, markup hidden"]
    open --> store["Store the project, brief and paragraphs"]
    store --> prepare["Prepare: style sheet, brief suggestion, names"]
    prepare --> translate["Translate: chunks, drafts, checks, one repair"]
    translate --> unmask["Put the markup back, behind the placeholder check"]
    unmask --> save["Save each piece of the book in one transaction"]
    save --> proofread["Proofread: consistency by code, then marked windows"]
    proofread --> review["Review: accept, edit, revert, skip"]
    review --> export["Export: write the book and the chosen side files"]
```

1. **Inspect and open.** `:document` says what the file is (readable, protected by DRM, damaged, not supported), then
   opens it into a `Document`: ordered units (chapters and similar) holding segments (paragraphs, headings, captions).
2. **Store.** `ProjectService` compares a hash of the book file's bytes with the stored projects, so the same book is
   never imported twice, and stores the project, its Book Brief and its segments.
3. **Run.** `TranslationEngine.newJob` returns a `TranslationJob` that can pause and resume. It runs three stages over
   the stored project, starting at the first segment not yet translated:
   - **Prepare** settles the style sheet from the brief, fills a brief nobody touched with a suggestion, and prepares
     the names of the book.
   - **Translate** sends the book in chunks and checks each answer. A draft that fails a check gets one repair call, and
     the repaired text is kept only if it is not worse (ADR-0046). The chunk's decisions and the run record are saved in
     one transaction.
   - **Proofread** first makes the book consistent by code, then, depending on the quality setting, lets the model
     re-read marked windows.

   The full algorithm: [translation pipeline](../pipeline/translation-pipeline.md).
4. **Review.** The review mode (Unattended, Assisted, Manual) decides only when the run pauses for the person. The
   quality setting (Fast, Balanced, Max) decides how the fixing call works and how far Proofread reads.
5. **Export.** A separate action (ADR-0035). `ExportServiceImpl` checks each segment, writes the book in its own
   format, and writes the side files the person chose (glossary CSV, a two-language HTML copy, a quality report). It
   asks before replacing a file and makes no model call, which a test enforces. A stopped run can be exported; text
   not yet translated stays in the source language.

## Error envelope

Operations such as opening a book or running a translation return `Result<T>`: a small box that holds either the
answer or an error, never both. Job controls such as `TranslationJob.pause()` return `void`. The caller asks `isOk()`
or `isErr()` and does not need a `try`/`catch`.

```java
Result<Document> opened = documents.open(Path.of("book.epub"));
if (opened.isErr()) {
    show(opened.error());          // an AppError with code, title and message
}
```

The error is always one record, `AppError(code, title, message, details, retryable, cause)`. There is no
per-module error type, so the window can show any failure the same way.

- `ErrorCode` has 15 values: `auth`, `timeout`, `rateLimited`, `unreachable`, `modelNotFound`, `discoveryFailed`,
  `modelUnavailable`, `upstream`, `missingCredential`, `contextWindow`, `emptyCompletion`, `cancelled`, `validation`,
  `internal`, `busy`. Five are worth trying again (`retryable`): `timeout`, `rateLimited`, `unreachable`,
  `discoveryFailed`, `upstream`.
- A failure gets its code where it is first understood: an HTTP failure in `:llm`, a SQL failure in `:persistence`, a
  broken book or a failed placeholder check in `:document` (both `validation`).
- `details` can only be built through `SafeDetails`, which accepts a short list of harmless facts (HTTP status,
  endpoint host, model name, timeout, attempt count, check names). An exception message, a request body or a secret
  cannot get in. `cause` goes to the log and is never shown.
- Every public interface method that returns a `Result` catches any unexpected `Exception` at its edge and returns it
  as `internal`. An `Error` (such as out of memory) is never swallowed.
- A failure is logged once, where the `AppError` is made.
- Long work returns what it finished. A run that loses its provider halfway still keeps every translated segment, and
  export stays available. A normal Stop is not an error: the run returns `Result.ok` with a report whose end is
  `CANCELLED` and which keeps the counts.

## Threading

| Rule | How |
|---|---|
| The JavaFX thread only draws | No waiting, file work or translation on it. See [UI](ui.md#the-state-mirror-and-the-fx-thread-rule). |
| Background work runs on two injected pools | `@BackgroundExecutor`: a fixed pool of daemon threads for runs and similar work. `@IoExecutor`: one virtual thread per task, for many small waits such as checking providers. Both are made in `AppModule`. Model calls never use virtual threads. |
| One model call at a time | `InferenceGate` is a semaphore with one permit; every client call passes through it (`GatedChatModel`). A caller waits its turn; the gate never refuses (ADR-0008). |
| Pause and Stop act at once | `JobControl` interrupts the job's thread inside `CancellableChatModel`; the client returns `cancelled` and the permit is freed. |
| A stuck call ends | Each call has an output limit and a timeout. A retryable failure allows up to three attempts in total, with at most two attempts ending in a timeout (`RetryPolicy`). `StallWatchdog` ends a call held 1.5 times its timeout, and a run with no decision for 20 minutes. |
| No `synchronized` in new code | Immutable data, one owning thread, `java.util.concurrent`, or the gate instead. |
| Resume | A chunk's decisions are saved in one transaction, so after a pause or a crash the run continues at the first open segment without redoing accepted work. |

## Persistence

Storage has two sets of classes behind the same `:api` interfaces:

- **SQLite, for the window.** `SqlitePersistenceModule` keeps everything in one file, `bookloom.db`, in the data
  folder (ADR-0009, ADR-0043).
- **In memory, for the command line and tests.** `InMemoryPersistenceModule` never creates `bookloom.db` (ADR-0034).

`RepositoryContractTest` runs the same checks against both sets, so they behave alike.

How the SQLite file is used:

- SQLite keeps recent writes in a separate log (WAL mode), so reads can continue while a save is in progress. The code
  uses `sqlite-jdbc` and JDBI with plain SQL and no ORM. Every connection sets `journal_mode=WAL`, `foreign_keys=ON`,
  `synchronous=NORMAL` and a busy timeout.
- Reads use their own connections. Every write goes through one writer thread (`WriteExecutor`). A caller that is
  interrupted while waiting keeps waiting until the write has committed or rolled back, so a saved write is never
  reported as lost.
- Data is kept as JSON documents in a few tables (`meta`, `settings`, `providers`, `model_settings`, `books`,
  `projects`, `project_docs`, `segments`, `tm_entries`, `deferrals`). Real columns exist only where an index, a unique
  rule or a cascade needs one. Preferences are rows of a typed key-value `settings` table. Why JSON documents: a record
  can gain a field without a schema change.
- A chunk's decisions, memory entries, deferrals and new names are one transaction (`CheckpointPort.commit`). This
  survives a crash of the app. After a power cut, at most the last save in progress is lost, never earlier work.
- A backup (Settings › Storage & logs) runs `VACUUM INTO` on the writer thread, so it never interleaves with a write.
- **No migrations before the first release.** `modules/persistence/src/main/resources/db/schema.sql` creates the
  tables, and its number is kept in `PRAGMA user_version`. On start the file must pass SQLite's `quick_check`, carry
  that number and match the stored record shapes of this build (`StoredShapes`). A file that does not is renamed
  `bookloom.db.old-<yyyyMMdd-HHmmss>` and a fresh one is made, with one WARN line. From the first release, schema
  changes become Flyway migrations.
- Secrets are never stored: a provider keeps the name of an environment variable.

## Logging

Logging uses SLF4J with Logback, set up in code by `LoggingBootstrap`, the only class allowed to touch Logback.

The level of BookLoom's own lines is set by `BOOKLOOM_LOG_LEVEL` (or `-Dbookloom.log.level`), for example
`BOOKLOOM_LOG_LEVEL=DEBUG`. The default is `INFO` for an installed app and `TRACE` for a development run; other
libraries stay at `WARN`. INFO marks start and end of work, DEBUG each method's inputs and each decision, TRACE the
values and the book text. Book text, prompts and replies appear only at TRACE; secrets never.

| File (in the log folder) | What it holds |
|---|---|
| `bookloom.log` | The ordinary rolling log at the chosen level. |
| `bookloom-trace.log` | The detailed log: every BookLoom line down to TRACE, rotated into gzip archives. On in a development run; in an installed app only with `BOOKLOOM_TRACE_FILE=1` or the Settings switch. |
| `bookloom-trace-evidence.log` | With the detailed log on: the full TRACE of every flagged or repaired segment, kept outside the rolling limit. |
| `bookloom-trace-run-<launch time>.log` | One small file per launch, always on: INFO and above, never book text. The last 10 are kept. |

How to find and share them: [running](../development/running.md).

## Offline and privacy

- Apart from the first-launch check below, BookLoom makes no network call by itself: no update check, no statistics, no
  crash reports.
- The expected calls go to the provider the person configured, and only when they act: a translation, a model list, a
  check, or engine detection on Save, Test or Detect again (ADR-0010, ADR-0047).
- **One exception (ADR-0044).** On the very first launch only, after the window appears, BookLoom checks this computer
  for Ollama and LM Studio. It asks `http://127.0.0.1:11434` (Ollama, `/api/tags`) and `http://127.0.0.1:1234/v1`
  (LM Studio, `/models`) for their model lists, to offer a model. Both addresses are on this computer; no book text is
  sent; no answer is not an error; it never repeats by itself. The code is `LocalModelProbe` in `:ui`, and the stored
  setting `firstLaunch.probed` records that it ran.
- Opening a book never fetches anything: an XML DOCTYPE is answered from a bundled list. Fonts, icons and styles are
  packaged.
- Model advice comes from the computer's memory size, read locally. A suggested `ollama pull` command is shown as
  text and never run.
- The wording everywhere is "private when used with local models".

## ArchUnit rules

ArchUnit is a library that checks the compiled classes against rules. The rules are in
`modules/app/src/archTest/java/ua/bookloom/archtest/ArchitectureRules.java` and run in `BoundaryRulesTest`.
`RuleViolationFixtureTest` shows each rule fails on a deliberate mistake, and `RuleSuiteCompletenessTest` makes sure
no rule is dropped.

| Rule | What it prevents |
|---|---|
| `FX_FREE_CORE` | JavaFX in any of the six modules below `:ui`, so the engine runs without a window. |
| `DEPENDENCY_DIRECTION` | A module calling a module it may not (any edge outside `ModuleGraph.ALLOWED_EDGES`). |
| `PORTS_NOT_CONCRETES` | `:ui` or `:pipeline` holding another module's class instead of its interface. |
| `NO_HTTP_IN_CORE_EXCEPT_LLM` | Network code (`java.net.http`) outside `:llm`. |
| `NO_SQL_IN_CORE_EXCEPT_PERSISTENCE` | SQL, JDBI or Flyway outside `:persistence`. |
| `API_IS_FRAMEWORK_FREE` | Guice, Lombok or JavaFX inside `:api`. |
| `RECORDS_FIRST` | A data class that is not a record. |
| `BOOTSTRAP_NO_STATIC_LOGGER` | A logger created before logging is configured (in `ua.bookloom.app.bootstrap` and `ua.bookloom.util.paths`). |
| `NO_INLINE_STYLE_IN_UI` | A `setStyle` call in `:ui`; colours come from the theme. |
| `EXPORT_MAKES_NO_MODEL_CALL` | Export code reaching `ChatModel`, `ChatModelFactory` or `InferenceGate`. |

Two more tests in the same folder, `NoReasoningVariableTest` and `NoSamplingVariableTest`, keep retired environment
variables out of the code. Rules without a test (one model call at a time, keys as references, drawing only on the
JavaFX thread, logging at every level) are checked in review; see `AGENTS.md`.

## What is built

What each part does today. Accepted limits are in [known limits](../known-limits.md).

| Part | What it does today |
|---|---|
| Document engine (`:document`) | The four formats in and out, markup hidden behind `⟦gN⟧` placeholders, the placeholder check, book inspection, sentence splitting, the extra unit for titles, tables of contents and image text. |
| Model layer (`:llm`) | Ollama-native and OpenAI-compatible clients, engine detection, per-model settings, bundled knowledge about model sizes and languages, provider checks and model lists. Every call has an output limit and a timeout. A retryable failure allows up to three attempts in total, with at most two attempts ending in a timeout (`RetryPolicy`). Every call passes the one-at-a-time gate. |
| Pipeline (`:pipeline`) | Three stages: Prepare, Translate (chunks, checks, one repair kept only if not worse, translation memory), Proofread. A run is complete only after Proofread. Export is separate and calls no model. |
| Window (`:ui`, `:app`) | Five steps (Import, Book Brief, Names & style, Translating, Export), Settings, a Projects screen, English and Ukrainian, light and dark themes, a tooltip on every control. |
| Command line | `:app:translate` and `scripts/e2e-fixture.sh` run a whole book without a window. |
| Storage | Projects in `bookloom.db`; each chunk saved in one transaction; an outdated file set aside until the first release (ADR-0043). |

Figures from the closing run of the redesign: [closing run](../evaluation/results-redesign-closing-run.md).

## See also

- [Document engine](document-engine.md), [UI](ui.md), [Decisions](decisions.md)
- [Getting started](../development/getting-started.md), [Running](../development/running.md),
  [Testing](../development/testing.md), [Quality and CI](../development/quality-and-ci.md)
- [Translation pipeline](../pipeline/translation-pipeline.md), [LLM providers](../pipeline/llm-providers.md),
  [Known limits](../known-limits.md), [Repository map](../project/repository-map.md)
