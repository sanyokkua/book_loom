---
name: project-navigator
description: >-
  Use when orienting in the BookLoom repo (`book_loom`) at the start of a
  task — finding which module owns a concern, where the specification, OpenSpec changes,
  ADRs, and reference phase plans live, the build/test commands, and the read order for a
  new task. Covers the module map, the docs layout, and `./gradlew` entry points.
allowed-tools: Read, Write, Bash, Glob, Grep
---

# Project Navigator

BookLoom is a local-first, offline desktop app (Java 25 + JavaFX 26, Gradle
Kotlin DSL, Guice DI, multi-module JPMS) that translates whole books (EPUB/FB2/MD/TXT) with
a locally-run LLM. Use this skill to find the right place fast and load the right context.

## When to use

- Starting any task and needing to know which module/doc owns the concern.
- Locating a requirement, an OpenSpec change, an ADR, or a reference phase file.
- Recalling the build/test commands or the invariants that gate every change.

## When NOT to use

- Do NOT use this to author a change — `/opsx:propose` and the
  `openspec-change-authoring` skill own that.
- Do NOT rewrite `docs/` wholesale — fix the page or clause the code outgrew, in the same change.

## Module map (dependencies point inward; only `:ui`/`:app` require javafx.*)

| Module | Owns | Package |
|---|---|---|
| `:api` | ports/interfaces, records/DTOs, enums, `Result<T>`, `AppError`, `ErrorCode` — the dependency floor, framework-free, FX-free; also `api.project` (project/segment/glossary/TM/run records) and `api.persistence` (the storage repository ports) | `ua.bookloom.api` |
| `:util` | text/io/hash helpers, and the language catalogue `util.lang` (`Language`, `Languages`, `LanguageTags`, `Script`) | `ua.bookloom.util` |
| `:document` | EPUB/FB2/MD/TXT parse -> skeleton+segments, masking, reassembly, round-trip; impl `DocumentPort` | `ua.bookloom.document` |
| `:llm` | `ChatModel`+`ChatModelFactory`, `ProviderConfig`+`ProviderKind` (`:api`, `ua.bookloom.api.llm`); the internal per-dialect `ProviderClient`+`ProviderClientFactory` seam (Ollama-native, OpenAI-compatible), model discovery (`ModelCatalog`), inference, `InferenceGate`, retry, HTTP->`AppError`, verification (`ProviderVerifier`) | `ua.bookloom.llm` |
| `:pipeline` | translation engine in three stages (Prepare, Translate, Proofread; `docs/architecture/overview.md#what-is-built`). Packages: `context` (one context builder), `prompt`, `chunk`, `dial`, `checks` + `qa` (code checks, levels BLOCK/REPAIR/NOTE, `NeverWorse`), `heal` (`AcceptanceRule`, `ChunkDecider`: one repair), `proofread`, `review`, `run`, `setup`, `glossary`, `memory`, `narrator`, `audit`, `export`, `project`; impl `TranslationEngine` | `ua.bookloom.pipeline` |
| `:persistence` | in-memory repository adapters (`ua.bookloom.persistence.memory`, ADR-0034) behind the `:api` storage ports (project/segment/glossary/TM/summary/deferral/run/checkpoint) for the command line and tests; the window binds SQLite adapters (ADR-0043: JDBI, WAL + per-connection pragmas, single-writer, JSON documents, settings KV, env-var-name secret refs; Flyway only from the first release) | `ua.bookloom.persistence` |
| `:ui` | JavaFX FXML views + controllers, viewmodels, state mirror, theming, i18n | `ua.bookloom.ui` |
| `:app` | `Launcher` (paths-first bootstrap + single-instance `bookloom.lock`, acquired pre-injector with `:util`; second launch = "already running" dialog + exit), `Application`, Guice composition root, two-phase init | `ua.bookloom.app` |

Allowed edges: `:app -> everything`; `:ui -> :pipeline :api :util (+javafx)`;
`:pipeline -> :document :llm :persistence :api :util`; `:document`/`:llm`/`:persistence ->
:api :util`; `:util -> :api`; `:api -> nothing internal`. Cross-module calls target `:api`
ports, never concrete `..Impl`/`..Dao`/`..Service` in another module.

## Docs layout

| Location | Contents |
|---|---|
| `modules/ui/src/test/mockup/ui-mockup.html` | The first UI mockup: a historical reference, not binding |
| `docs/architecture/`, `docs/pipeline/`, `docs/development/`, `docs/project/` (incl. `repository-map.md`, the module map), `docs/guide/`, `docs/known-limits.md` | Design and current behaviour; how translation works; how to build, run, test, package |
| `openspec/changes/<name>/` | THE UNIT OF WORK: `proposal.md`, `design.md`, `specs/<capability>/spec.md`, `tasks.md` |
| `openspec/specs/<capability>/` | The ledger of what is actually BUILT, one folder per shipped capability, grown by `openspec archive` |
| `openspec/config.yaml` | Project context + the R1-R4 rules that steer artifact generation |
| `docs/architecture/decisions.md` | The decisions: `### ADR-00NN` sections (permanent numbers), the retired ones, the DD table; a decision costly to reverse is added here with what would prove it wrong. `docs/README.md#retired-specification-ids` explains old FR/NFR/DD/EC ids |

## Commands

- Build/format: `./gradlew build`, `./gradlew spotlessApply`, `./gradlew spotlessCheck`.
- Test: `./gradlew test` (full, incl. headless TestFX on JavaFX 26's built-in platform; the `liveLocal`/`promptEval`/`visual` tagged sets are local-only, excluded from CI/`check`).
- OpenSpec: `openspec list`, `openspec validate <change> --strict`, `openspec status --change <name>`, `openspec show <item>`.

The real `./gradlew` entry points (`AGENTS.md`'s Commands block): the gate
`./gradlew clean build check spotlessCheck` (exactly what pre-push and CI run); `./gradlew build`
(compile + lint + test); `./gradlew :app:run` (launch the app) and `./gradlew :app:translate`
(the command-line entry point that runs a book through the whole pipeline); `./gradlew spotlessApply`
(fix formatting); `BOOKLOOM_CORPUS_DIR=/path ./gradlew :document:corpus` (the owner's local corpus
sweep); and `./gradlew liveLocal | promptEval | visual` (local-only tagged sets, never in `check`).

## Read order for a new task

1. `AGENTS.md` — invariants, how work is tracked, the `/opsx:*` loop. (`CLAUDE.md` just imports it.)
2. `docs/README.md` — the page index, and `#retired-specification-ids` for old `FR-*`/`DD-*` citations.
3. The change under `openspec/changes/` (or propose one) — proposal, requirements, tasks.
4. The cited requirements in `openspec/specs/` + the `DD-NN`/`ADR-00NN` entries in `docs/architecture/decisions.md`.
5. `docs/architecture/overview.md` and `docs/project/repository-map.md` — the owning module +
   ArchUnit rules.
6. The applicable `.claude/skills/*` and `.claude/rules/*`.

## Golden invariants (always true)

FX-free core (only `:ui`/`:app` touch JavaFX) · skeleton never semantically regenerated —
translate text nodes only; round-trip is structure-and-text-preserving canonical-equal, not
canonical-equal round trip (DD-43) · offline (user-triggered provider calls only, plus the one ADR-0044 first-launch listing; see
`.claude/rules/offline-and-privacy.md`) ·
credentials-as-reference (never store the secret) · single-flight `InferenceGate` ·
records-first · token-only theming · `Result`/`AppError` envelope everywhere · every
requirement has a covering test whose name and comment say what it proves ·
the whole-project clean gate (`./gradlew clean build check spotlessCheck` green, no
pre-existing-failure exemption).

## Reference index

- In-repo authorities: `AGENTS.md` (the single operating manual; `CLAUDE.md` imports it),
  `docs/README.md`, `docs/architecture/overview.md`, `docs/architecture/decisions.md`,
  `docs/project/repository-map.md`.

## Mandatory validation checklist

- [ ] The concern is mapped to the correct owning module before editing.
- [ ] Old clause citations resolved through `docs/README.md#retired-specification-ids`.
- [ ] The relevant OpenSpec change + `DD-NN`/ADR + skills/rules loaded before work.
- [ ] The golden invariants are not violated by the intended change.
- [ ] Build/test commands known before starting.

## Gotchas

- `docs/` is editable — when the code legitimately differs, fix the page in the same change.
- A cross-module call to a concrete impl (not the `:api` port) fails ArchUnit
  `ports-not-concretes`.
- New modules require updating `docs/project/repository-map.md` and the ArchUnit setup.
- `openspec/specs/**` is written by `openspec archive` — never hand-edit it.
- Retired ID-tracking machinery must not return (`.claude/rules/spec-authoring.md`).
