# Repository map

*Where things live in the repository. For anyone looking for a file. Paths are relative to the repository root.*

## Top-level tree

```text
AGENTS.md              operating manual for every agent and contributor (single source of truth)
CLAUDE.md              imports AGENTS.md, holds no rules of its own
README.md              project overview and local setup
LICENSE                MIT
build.gradle.kts       thin root build: Sonar properties, version, licence-report task (no allprojects block)
settings.gradle.kts    the eight subprojects, repointed to modules/<name>; build-logic included build; the build cache folder
gradle/                version catalog, Sonar coverage script, dependency verification, wrapper
gradle.lockfile, settings-gradle.lockfile   dependency lock state (also one per module)
lombok.config          Lombok settings
lefthook.yml           git hooks (see ci-and-hooks.md)
.lefthook/pre-push/    the pre-push scripts
tooling/hooks/         helpers the hooks call (commit-message check, file-size guard)
.github/workflows/     build.yml, verify.yml, package.yml, release.yml (see ci-and-hooks.md); .github/release-notes.md
config/                checkstyle/, spotbugs/, license/ (allowed-licenses.json and the rule behind it)
scripts/               build, packaging, eval, fixture, document-check and agent-config scripts (see scripts.md)
modules/               all the code (ADR-0021): eight application modules plus build-logic
docs/                  documentation (this folder)
openspec/              OpenSpec config, specs of what is built, open and archived changes
.claude/               Claude Code config: rules/, agents/, commands/opsx/, skills (symlink)
.agents/skills/        the skills, one copy, read by Codex directly and by Claude through the symlink
.codex/agents/         generated Codex mirrors of the .claude/agents files
.agentsync.json        options for scripts/sync-agent-files.py
.editorconfig, .gitattributes, .gitignore
```

Local folders that git ignores and that you will see in a working copy: `build/`, `.gradle/`, `.idea/`,
`.sonar-reports/`, `.temporary_context/` (see [What is git-ignored](#what-is-git-ignored)).

## Modules

There are eight Gradle subprojects. Each is also a Java module `ua.bookloom.<name>`, in `modules/<name>/`. The Gradle
project paths stay `:api` to `:app`. Dependencies point downward only.

| Module | Holds | Look here first |
|---|---|---|
| `:api` | contracts: `Result`, `AppError`, `ErrorCode`, the document model, interfaces, records | `modules/api/src/main/java/ua/bookloom/api/` |
| `:util` | paths, hashing, the language catalogue | `ua/bookloom/util/` (`paths` is on the bootstrap path, before logging starts) |
| `:document` | parse, mask, unmask, reassemble for EPUB, FB2, Markdown, TXT; golden round-trip tests | `ua/bookloom/document/`, tests in `.../document/golden/` |
| `:llm` | the chat-model contract, Ollama-native and OpenAI-compatible clients, the pseudo model, engine detection, model profiles, bundled knowledge CSVs | `ua/bookloom/llm/`, recorded engine replies in `src/test/resources/ua/bookloom/llm/engine/` |
| `:persistence` | in-memory adapters and SQLite (JDBI) adapters for the `:api` storage interfaces | `.../persistence/memory/`, `.../persistence/sqlite/`, contract tests in `.../persistence/contract/` |
| `:pipeline` | the translation engine: prompts, context builder, chunking, checks, repair, Proofread, export, the job | `ua/bookloom/pipeline/`, eval code under `.../pipeline/eval/` (test sources) |
| `:ui` | JavaFX views, state mirror, theme, English and Ukrainian bundles | `ua/bookloom/ui/`, screen tests in `src/test/java/ua/bookloom/ui/` (`ScreenConformanceTest`) |
| `:app` | launcher, boot, logging bootstrap, Guice composition root, window, command line, the `archTest` suite | `ua/bookloom/app/bootstrap/` (`Launcher`, `TranslateLauncher`), `src/archTest/` |
| `build-logic` | Gradle convention plugins (an included build with its own lock state) | `modules/build-logic/src/main/kotlin/` |

The convention plugins in `build-logic`:

- `bookloom.java-conventions`: Java 25 toolchain, Error Prone and NullAway, Checkstyle, SpotBugs and FindSecBugs,
  dependency locking, `verifyLocks`;
- `bookloom.javafx-conventions`;
- `bookloom.spotless-conventions`: Palantir Java Format;
- `bookloom.test-conventions`: JUnit 5, WireMock, headless JavaFX, `fastTest`, the local-only tagged tasks;
- `bookloom.coverage-conventions`: JaCoCo, 0.80 branch minimum.

The module graph and the allowed dependencies: [`AGENTS.md`](../../AGENTS.md#modules) and
[`openspec/config.yaml`](../../openspec/config.yaml). What each module does in detail:
[architecture overview](../architecture/overview.md).

## Where things live

| What | Where |
|---|---|
| Operating manual, Definition of Done, git protocol | [`AGENTS.md`](../../AGENTS.md) |
| Specs of what is built (17 capabilities) | `openspec/specs/<capability>/spec.md` |
| Finished changes | `openspec/changes/archive/<date>-<name>/` |
| How the app is built | [`docs/architecture/`](../architecture/overview.md) |
| Decisions that are costly to reverse | [`docs/architecture/decisions.md`](../architecture/decisions.md) |
| Coding and design rules for agents, scoped by path | `.claude/rules/*.md` (14 files) |
| Skills | `.agents/skills/`; `.claude/skills` is a symlink to it |
| Sub-agent definitions | `.claude/agents/*.md`; Codex mirrors in `.codex/agents/*.toml` |
| OpenSpec slash commands | `.claude/commands/opsx/` |
| Scripts | `scripts/`, `tooling/hooks/` ([scripts.md](scripts.md)) |
| Static analysis config | `config/checkstyle/`, `config/spotbugs/exclude.xml` |
| Licence allowlist and the rule behind it | `config/license/allowed-licenses.json`, `config/license/README.md` |
| Dependency versions | `gradle/libs.versions.toml` (exact pins; locks in `gradle.lockfile` files) |
| Fixture book (four formats, generated) | `modules/app/src/test/resources/fixtures/earth-gravity/` |
| Eval cases and prompts | in `:pipeline` resources and test resources; run with `scripts/eval-matrix.sh` ([evaluation](../evaluation/eval-suites.md)) |
| App icons | `modules/app/src/packaging/icon/` and `modules/app/src/main/resources/ua/bookloom/app/icon/` ([Icons](release-and-packaging.md#icons)) |
| UI mockup (a historical drawing, not a reference) | `modules/ui/src/test/mockup/ui-mockup.html` |
| Packaging output | `build/package/` (generated) |

## What is git-ignored

From `.gitignore`:

| Pattern | Why |
|---|---|
| `build/`, `out/`, `bin/`, `dist/`, `.gradle/`, `.kotlin/` | build output, including the CI build cache `.gradle/build-cache` |
| `.temporary_context/` | the owner's local-only data: sample books, the corpus, eval inputs, outputs and history. Never committed, never kept in the home folder. It has its own `README.md` describing the kept folders |
| `.sonar-reports/`, `.scannerwork/` | local SonarQube output |
| `.worktrees/`, `.serena/` | local agent worktrees and tool state |
| `.idea/`, `*.iml`, `.vscode/`, `.settings/`, `.classpath`, `.project` | IDE files |
| `*.log`, `logs/`, `hs_err_pid*`, `replay_pid*`, `__pycache__/` | logs, crash dumps, Python caches |
| installer and package file types (the list is in `.gitignore`), `jpackage/` | packaged artifacts |

Tests and docs never depend on `.temporary_context/`. The corpus sweep (`BOOKLOOM_CORPUS_DIR`) and the prompt evals read
it only when you point them at it, and skip otherwise.
