# AGENTS.md — BookLoom

Operating manual, binding for every agent (Claude Code, Codex, anything else). `CLAUDE.md` imports this file and adds
nothing; never duplicate a rule there. Humans start at `docs/README.md`.

## What this is

A local-first, offline desktop app that translates whole books (EPUB, FB2, Markdown, TXT) with a locally-run LLM
(Ollama / LM Studio) or any OpenAI-compatible endpoint, preserving structure, IDs, images and fonts through a
canonical-equal round trip. Java 25 + JavaFX 26, Gradle Kotlin DSL + Guice, JUnit 5 + AssertJ + TestFX; SQLite/JDBI
(Flyway from the first release, ADR-0043). Full inventory: `gradle/libs.versions.toml`.

## How to implement — binding

DRY, KISS, YAGNI and SOLID hold for every task; each rule below is written once, here.

- **Smallest complete change.** Before writing code ask, in this order: does this need to exist (if not, skip it and
  say so in one line); is it already in this code base (use it the way the surrounding code does); does the JDK,
  JavaFX or an installed library do it; can it be one line. Only then write the minimum that works. No new dependency
  for a few lines.
- **Lazy about the solution, never about the change.** A task finishes every caller, test, fixture, message key,
  config and document its change touches; `grep` the callers before editing.
- **No speculative abstraction:** no interface, wrapper, option, setting, flag, fallback or "for later" code without a
  caller in this change. Deleting beats adding. Extend or replace the class a task names; never add a second class
  beside it for the same job. Small cohesive types, narrow interfaces in `:api`, constructor injection.
- **One implementation for each job.** DRY is about knowledge, not lines that look alike; one home per rule — link to
  it, never copy it. Code that is moved or merged keeps its validation and its error handling.
- **Never cut:** validation at a boundary, error handling that prevents data loss, security, accessibility, model
  calibration real hardware needs, anything the owner asked for.
- **Tests:** one focused test for each non-trivial piece of new logic; no test of trivial code, of a mock, or of what
  an external program does.
- **A shortcut with a known limit** gets a one-line comment: `// shortcut: <limit>, <when to upgrade>`. A comment says
  why, in one line. Dead code is deleted by the task that makes it dead.
- **Evidence over assumption.** Read the code, its callers, tests and spec before designing; fix a root cause once, in
  the shared code. State as fact only what a file or command showed; mark unknowns "TODO: confirm". Book-neutral
  sources: no names or text of a tested book in code, tests, prompts or fixtures.
- **Which source wins:** the owner's instruction in chat, then `openspec/config.yaml` and `.claude/rules/`, then the
  active change under `openspec/changes/`, then this file. Running code and passing tests show what is true now; a
  spec that disagrees is reported, and fixed in the same change when the code is right.
- **Docs move with the code.** A change that alters behaviour updates its spec clause, the page under `docs/` that
  describes it, and "Where it stands" below in the same change.

## Where it stands — keep this section current

- **The app.** A desktop window and a command line translate a whole book (EPUB, FB2, Markdown, TXT) on a stored
  project (SQLite `bookloom.db`): Import, Book Brief, Names & style, Translate, the review desk, Export. A run does
  the Prepare steps the person left undone, so Start asks nothing; Import can start a run at once (Translate
  automatically). A run has three stages — Prepare, Translate, Proofread — at one of three quality levels (Fast,
  Balanced, Max); Export makes no model call.
- **The modules today:** `docs/architecture/overview.md#what-is-built`; the pipeline: `docs/pipeline/`; what users
  see: `docs/guide/`; measured results: `docs/evaluation/results-finish-release.md`; open limits:
  `docs/known-limits.md`.
- **Open measurements:** the proofread edit-size target was missed (66.9 and 36.4 tokens per item against ≤ 19.7 and
  ≤ 7.7, `docs/evaluation/results-finish-release.md#task-59--the-edit-asks-for-only-the-changed-words`); the owner has the figures. Merging
  windows at Max was built, measured and reverted (no gain on the blind panel).
- **CI:** four workflows (`build.yml`, `verify.yml`, `package.yml`, `release.yml`); their pull-request jobs are the
  gate command split in three (`docs/project/ci-and-hooks.md`).
- **In progress:** `finish-app-for-release` (`openspec/changes/finish-app-for-release/`, work list `tasks.md`). Next:
  its final group — the gate, Sonar, the hand run from an empty folder and the release dry run. The pull request
  stays open until then.

## Local environment (owner's Mac, 2026-11-16)

- Models: Ollama `gemma4:e4b-nvfp4` (the default in scripts and local-only tests; older reports call it
  `gemma4:e4b-mlx`), `gemma4:12b-nvfp4`, `gemma4:26b-mlx`. LM Studio is installed with no chat model, so its
  `liveLocal` cases skip. Check `ollama ls` before trusting this list.
- Test books and research: git-ignored `.temporary_context/`, inventory in its `README.md`. Never commit them.
- **All work output stays inside the repository:** `build/` (temp files, e2e and eval output) or `.temporary_context/`
  (dev app data via `BOOKLOOM_DATA_DIR`, eval history, the gradle lock). Never write to the home folder or system temp.

## Commands

```bash
scripts/test-focused.sh                           # THE INNER LOOP — format + the tests the diff points at + fastTest of dependents
scripts/test-focused.sh --full-module             # the changed module's full check — once before each commit
./gradlew build                                   # compile + lint + test
./gradlew clean build check spotlessCheck         # THE GATE — the pre-push gate; CI's pull-request jobs together run exactly its tasks (≈20 min from clean; 17m 45s–20m 17s measured)
./gradlew :ui:fastTest                            # a module's tests minus the `slow`-tagged end-to-end classes
python3 scripts/slowest-tests.py                  # where the last run's test time went
./gradlew :document:test --tests 'ua.bookloom.document.golden.*'   # one class or package
./gradlew :app:run                                # launch the app (data in .temporary_context/dev-data)
./gradlew spotlessApply                           # fix formatting
BOOKLOOM_CORPUS_DIR=/path ./gradlew :document:corpus   # the owner's corpus sweep, local only
./gradlew liveLocal | promptEval | visual         # local-only tagged sets, never in check
./gradlew sonar -PsonarLocal                      # local SonarQube analysis (opt-in; after the gate)
scripts/ci-linux-ui.sh                            # the UI fit tests on Ubuntu in Docker, before pushing a screen change
scripts/package-macos.sh && scripts/launch-smoke.sh   # the packaged image and its launch check
scripts/e2e-fixture.sh epub                       # headless end-to-end proof on the invented fixture (needs a model)
scripts/eval-matrix.sh --suite mini               # prompt evals (local models, never in CI)
python3 scripts/sync-agent-files.py --check       # agent-file mirrors in sync (CI and pre-push run it)
```

On macOS with several JDKs, set `JAVA_HOME=$(/usr/libexec/java_home -v 25)` first. Every script, with its flags and prerequisites:
`docs/project/scripts.md`. CI and hooks: `docs/project/ci-and-hooks.md`. A wrong command here is fixed in the same change.

## Definition of Done

Gate green **and** the change exercised in the running app (or by the one test that reproduces the user-visible
behaviour). Paste the gate's tail as evidence — "it passed" is not a result, and a run that executed zero tests is not
a pass. The cadence: while coding run `scripts/test-focused.sh`; run the changed module's full `check` once before a
commit (`--full-module`); run the whole gate at the end of a feature or step group (pre-push still runs it on every
push, and CI's pull-request jobs run its tasks). A red check anywhere is fixed before the work is called done, never carried forward. At the end of each
change group, after the gate, also run `./gradlew sonar -PsonarLocal` (opt-in, needs the local SonarQube server;
`docs/development/quality-and-ci.md#coverage`): the project stays at 0 open issues and the quality gate OK, so new findings are fixed in the same group, not left for a
later sweep. A run
materially longer than the last baseline is hung: kill it and diagnose; never run two gates at once.

Every behaviour change has a test seen red first (docs, config and pure renames are exempt). Every reply that finishes
work ends with `Skipped / not checked: <items or "none">. Risk: <items or "none">.` — inside the client's own closing
recap when it has one.

## Modules

`:api` contracts, records, `Result`/`AppError`/`ErrorCode`, ports (framework-free) · `:util` paths, hashing, language
catalogue · `:document` parse / mask / unmask / reassemble per format · `:llm` Ollama-native and OpenAI-compatible
clients · `:persistence` in-memory adapters (command line, tests; ADR-0034) and SQLite + JDBI adapters (window;
ADR-0043) behind the `:api` storage ports · `:pipeline` the translation engine (prompts, context builder, checks, one repair, Proofread stage) · `:ui` JavaFX views, theming · `:app`
launcher, composition root, the `archTest` suite.

Edges point downward only; `:pipeline` sees the three services, services see only `:api`/`:util`. Physical layout is
`modules/<name>` (ADR-0021); Gradle names are unchanged. The module map: `docs/project/repository-map.md`.

## Non-negotiables

| Rule | Enforced by |
|---|---|
| FX-free core — only `:ui`/`:app` see JavaFX | ArchUnit `fx-free-core` |
| Skeleton never regenerated; only text nodes and the attribute values DD-47 lists (image alt text) change — plus, in the EPUB package, the language rewrite and the sort keys of a changed title or creator (a title's `opf:file-as`, `calibre:title_sort` and file-as refine are removed; a creator's `file-as` is rewritten from the translated name when it has two words or more in an alphabetic script and the source key was surname-first, else removed) | per-format golden round-trip test |
| Records for data, Lombok only on services | ArchUnit `records-first` |
| Offline: opening a book never needs the network; provider calls are user-triggered; the one exception is the first-launch local model listing of ADR-0044 — full rule in `.claude/rules/offline-and-privacy.md` | ArchUnit `no-http-in-core-except-llm` |
| `Result<T>` + typed `AppError` at every port; no exception crosses a module edge | advisory |
| Credentials are a reference (env-var name; keychain not built), never a persisted secret | advisory |
| Single-flight inference through one `InferenceGate` | advisory |
| Scene graph touched only on the FX Application Thread | advisory |
| Diagnostic logging at every level — INFO lifecycle, DEBUG each working method's parameters and each branch taken, TRACE values and book text; `BOOKLOOM_LOG_LEVEL` raises it; never a secret (`.claude/rules/logging.md`) | advisory |
| Never mock the boundary a test exists to prove; mock only I/O and non-determinism (hand-written fakes; Mockito is bundled and unused) | advisory |

## How work is planned

- A change is small: a brief of at most one page (an OpenSpec proposal under `openspec/` when the owner wants one —
  `/opsx:*` is available, not required), about 10 tasks per group in dependency order (a change the owner keeps whole is split into numbered groups, each a mergeable unit, the last being the gate and the hand run), each naming the files to read, the
  failing test, the verify command and its expected result. The acceptance test is seen **red** before the
  implementation, then green, then the app run by hand. A checkbox is a claim; the test is the evidence. No task
  ledger is maintained after a change ships.
- `docs/` and `openspec/specs/` describe what is built and are **editable**: when the code legitimately differs, fix
  the page or clause in the same change. A decision that is costly to reverse is written in the change's `design.md`
  and, in the same change, added to `docs/architecture/decisions.md` as the next `ADR-00NN` section with what would
  prove it wrong.
- Sub-agents in `.claude/agents/` (Codex mirrors in `.codex/agents/`) take independent read-heavy work: mapping,
  searching, diagnosing a red gate. Brief them with the goal, files, limits, expected output and verify command; two
  agents never edit the same files. Model by task: Haiku for search and mechanical edits, Sonnet by default, Opus for
  root-cause hunts and critical review. The decision about the next step is never delegated.
- A large change gets an independent review against its requirements before it is called done; fix Blocking and
  Important findings, leave Minor ones.

## UI work — design skills on every edit

While the app is being polished for release, every change that touches a screen, dialog, widget, stylesheet, icon,
animation or UI wording uses the design skills in `.agents/skills/` and applies what they find in the same change:

- **Before editing:** `javafx-ui-designer`, then each skill the edit touches — `better-layout`, `better-typography`,
  `better-colors`, `better-ui`, `better-accessibility`, `better-writing`, `better-motion` with `motion-design`;
  `build-design` when building from the mockup or an image.
- **Before calling it done:** `better-interface` on every changed screen. Fix each `HIGH` and `MEDIUM` finding on the
  screens the change touches; list `LOW` ones and findings on other screens in the reply. The owner may also run
  `/interface-review` on the branch.
- The skills target the web: carry their intent into JavaFX (theme tokens, `accessibleText`, `javafx.animation`).
  `javafx-ui.md`, `theming-tokens.md` and the mockup win on conflict; advice JavaFX cannot follow is named in the reply.

## Stop and ask

Ask one question at a time, with the options and a recommended default, and keep working on what does not depend on
the answer, when:

- a spec is ambiguous or contradicts the code or another requirement;
- the gate is red twice for the same cause, or one fix attempt did not cure a failure;
- the work would grow beyond what was asked, or a requirement would be dropped;
- the change needs a new dependency, a schema or stored-data change, or would weaken a test or check;
- a secret or credential is involved;
- the step is irreversible — merge to `master`, tag, publish, delete outside the repo.

## Git

`master` is protected: never develop on or merge into it — final review and merge belong to the owner. Work on
`feature/<slug>`; each task on `feature/<slug>--<task>` (the `--` avoids Git's file/directory ref conflict), committed
there after marking it complete in `tasks.md`, then squash-merged into `feature/<slug>` and deleted — a task is complete
only after that merge (skip it when no task branch was made). Stage files by name; leave changes you did not make alone. Conventional Commits (hook-checked).
Never `--no-verify`, never force-push; a wrong hook is fixed and reported. Once per clone: `lefthook install` with
`gitleaks` on the path (`docs/development/getting-started.md`).

## What will bite you

- Text is measured with the platform's font, so a fit test green on macOS can fail on the Ubuntu runner (run
  40489525598: 199 failures). Wrapping labels get `Wrapped.wholeLines`, whole buttons/chips
  `setMinWidth(Region.USE_PREF_SIZE)`, crowded rows a `FlowPane`. Run `scripts/ci-linux-ui.sh` before pushing a screen,
  dialog or UI-word change, and push after each step group, never 100+ commits at once.
- A `gradle/libs.versions.toml` pin that no `constraints {}` block references does nothing — grep for the `libs.`
  accessor; no hit means decoration.
- `:app` runtime deps produce no lockfile diff — correct, not broken (JavaFX per-OS classifier carve-out). Verify an
  `:app` dependency's version in the catalog.
- `modules/build-logic` is an included build with its own lock state: after changing its dependencies run
  `./gradlew -p modules/build-logic resolveAndLockAll --write-locks`.
- lefthook silently skips pre-push *jobs* when the push-file list is empty; the gate is a `scripts:` entry for that
  reason. Keep it so.
- `git push` opens the SSH connection before the pre-push gate runs; after ~18 minutes GitHub has dropped the idle
  connection and the push dies with exit 141 after a green gate. Push with a keepalive:
  `git -c core.sshCommand="ssh -o ServerAliveInterval=30" push`.
- A packaged app run from `build/package` breaks when a gate's `clean` deletes it under the running process (ICU then
  fails to load its data): copy the `.app` out of `build/` before a hand walk.

## Where things live

| What | Where |
|---|---|
| Documentation index; architecture and what is built; pipeline; build/run/test; evals; scripts, CI, hooks, agent setup; known limits | `docs/README.md`; `docs/architecture/`; `docs/pipeline/`; `docs/development/`; `docs/evaluation/`; `docs/project/`; `docs/guide/`; `docs/known-limits.md` |
| Decisions (ADRs, retired decisions, the DD table); new ADRs go here | `docs/architecture/decisions.md` |
| Built behaviour (ledger), changes, durable rules every change must satisfy | `openspec/specs/`, `openspec/changes/`, `openspec/config.yaml` |
| Rules scoped by `paths:` — Claude loads them itself; **any other agent reads the matching file before editing those paths** | `.claude/rules/` |
| Skills (canonical) | `.agents/skills/` (Claude: `.claude/skills` symlink, kept by `python3 scripts/sync-agent-files.py --apply`) |
| Local-only test books and research (git-ignored) | `.temporary_context/` (`README.md`) |

The `openspec-*` skills and `/opsx:*` commands are OpenSpec output: refresh with `OPENSPEC_TELEMETRY=0 openspec update`,
never hand-edit them (`docs/development/quality-and-ci.md#quality-gate`).
