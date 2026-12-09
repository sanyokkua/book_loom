# Scripts

*Every script in `scripts/` and `tooling/hooks/`, grouped by job. For contributors.*

Run them from the repository root. The shell scripts are bash (the hooks are POSIX `sh`). On Windows use Git Bash or
WSL. Python scripts use only the standard library (Python 3.9 or newer).

| Group | Scripts |
|---|---|
| [Inner loop and tests](#inner-loop-and-tests) | `test-focused.sh`, `slowest-tests.py`, `ci-linux-ui.sh` |
| [The check and hooks](#the-check-and-hooks) | `.lefthook/pre-push/*.sh`, `tooling/hooks/*.sh` |
| [Packaging](#packaging) | `jpackage-common.sh`, `package-macos.sh`, `package-linux.sh`, `package-windows.bat`, `launch-smoke.sh`, `launch-smoke-readonly-db.sh` |
| [Evaluation](#evaluation) | `eval-matrix.sh`, `eval-models.txt`, `probe.sh`, `eval-score.py`, `gradle-lock.sh`, `model-knowledge-check.py` |
| [Fixtures and validation](#fixtures-and-validation) | `make-fixtures.py`, `validate-translated-book.py`, `e2e-fixture.sh`, `md-to-books.py` |
| [Agent config](#agent-config) | `sync-agent-files.py` |
| [Documents](#documents) | `check-docs.py` |
| [Script tests](#script-tests) | `scripts/tests/` |

## Inner loop and tests

| Script | Purpose and usage | Needs | Output |
|---|---|---|---|
| `scripts/test-focused.sh` | Formats and tests only what the working tree changed (the diff against `HEAD` plus untracked files): `spotlessApply` per changed module, the test classes the diff points at (or `fastTest` when none can be found), then `fastTest` of every module that depends on a changed one. A change under `modules/build-logic`, `gradle/` or a root `*.gradle.kts` counts as every module. `scripts/test-focused.sh [options] [module...]`; options `--tests <pattern>`, `--fast`, `--full-module` (runs `check` for the changed modules), `--no-dependents`, `--base <ref>`, `--dry-run`, `--lines <n>`. | JDK 25, git | the tail of the Gradle output; the full log in `build/test-focused.log`; the exit status is Gradle's |
| `scripts/slowest-tests.py` | Reads the JUnit XML that Gradle already wrote under `modules/<m>/build/test-results/<task>/` and prints per-module totals, the slowest classes and the slowest methods. `python3 scripts/slowest-tests.py [module...] [--task fastTest] [--top N]` | a previous test run | text on stdout |
| `scripts/ci-linux-ui.sh` | Runs the `:ui` tests that depend on the host font (by default `*FitTest` and `ProjectsScreenTest`) inside an Ubuntu container, as the CI runner would. `scripts/ci-linux-ui.sh [--tests '*SomeTest']` | a running Docker daemon (Colima works) | Gradle output; build output stays in the Docker volume `bookloom-ci-work`, the Gradle cache in `bookloom-ci-gradle` |

When to run them: `test-focused.sh` while coding, `--full-module` once before each commit, and `ci-linux-ui.sh` before
pushing a change to a screen, a dialog or a UI word. See [verification.md](verification.md).

## The check and hooks

Lefthook calls these. You do not run them by hand. Details are in [ci-and-hooks.md](ci-and-hooks.md).

| Script | Purpose | Runs at |
|---|---|---|
| `.lefthook/pre-push/quality-gate.sh` | `exec ./gradlew clean build check spotlessCheck`, the full check. CI's pull-request jobs together run exactly its tasks | pre-push |
| `.lefthook/pre-push/agent-config-sync.sh` | `exec python3 scripts/sync-agent-files.py --check` | pre-push |
| `tooling/hooks/conventional-commit.sh <msg-file>` | rejects a commit message whose first line is not `type(scope)!: description`. The allowed types are `build chore ci docs feat fix perf refactor revert style test`. Merge, revert, fixup, squash and amend headers pass | commit-msg |
| `tooling/hooks/file-size-guard.sh <files...>` | rejects staged files over 4096 KB. Change the limit for one commit with `BOOKLOOM_MAX_FILE_SIZE_KB` | pre-commit |

## Packaging

Details are in [release-and-packaging.md](release-and-packaging.md). All of them need `./gradlew :app:collectDist`
first. Each packaging script leaves exactly one archive in `build/package/` (beside the app-image folder), named
`BookLoom-<version>-<os>-<arch>.tar.gz` or `.zip`. None builds an installer.

| Script | Purpose and usage | Output |
|---|---|---|
| `scripts/jpackage-common.sh` | Shared settings, loaded by the macOS and Linux scripts (not run on its own): app name, main class, input and output folders, the icon folders, version resolution (`APP_VERSION`, else the Gradle version, else `dev`), the numeric version for jpackage (a first number of `0` is refused with a message; `dev` keeps the placeholder `1.0.0`), `arch_word` (`arm64` becomes `aarch64`), the jlink runtime, the shared jpackage arguments | none |
| `scripts/package-macos.sh [--print-icon]` | app-image, then a tarball of the `.app`. `--print-icon` prints the icon path and exits before any build, so a workflow holds no icon path. `./scripts/package-macos.sh` | `build/package/BookLoom-<version>-macos-<aarch64\|x86_64>.tar.gz` |
| `scripts/package-linux.sh` | app-image, then a tarball. `./scripts/package-linux.sh` | `build/package/BookLoom-<version>-linux-<aarch64\|x86_64>.tar.gz` |
| `scripts/package-windows.bat` | portable app-image, zipped with the `tar.exe` that ships with Windows (`%SystemRoot%\System32\tar.exe`); refuses a version whose first number is `0`. `scripts\package-windows.bat` | `build\package\BookLoom-<version>-windows-x86_64.zip` |
| `scripts/launch-smoke.sh [image]` | starts the packaged image headless in a temporary data folder under `build/tmp/` and waits for four log lines; checks that the environment is `PROD`. Timeout `SMOKE_TIMEOUT_SECONDS` (default 90) | exit status; a log excerpt on failure |
| `scripts/launch-smoke-readonly-db.sh [image]` | starts the image once, makes `bookloom.db` read-only, starts it again and expects the startup-failure message line, not a window | exit status |

## Evaluation

Prompt and pipeline evaluation against a real local model. None of this runs in CI or `check`. How to read the
results: [evaluation/eval-suites.md](../evaluation/eval-suites.md).

| Script | Purpose and usage | Needs |
|---|---|---|
| `scripts/eval-matrix.sh` | Runs the `:pipeline` `promptEval` over the first model in `scripts/eval-models.txt`, or `--all-models`, or `--models "<provider>:<model> ..."`. One model is loaded and one Gradle runs at a time. Then it prints a comparison table from `build/reports/promptEval/*.json`. Options include `--suite <batch\|realrun\|sequence\|prescan\|terms\|setup\|retry\|replay\|recall\|stability\|gold\|names\|coref\|mini\|article\|book\|panel\|cal\|bare-names\|proofread-judge>`, `--quick`, `--only`, `--table-only`, `--book-file`, `--out-dir`, `--langs`, `--repeats`, `--pair`, `--panel panel-en-uk\|panel-ru-uk` (the `panel` suite also needs `BOOKLOOM_PANEL_DIR` and an `--out-dir` under `.temporary_context/`). Run `head -60 scripts/eval-matrix.sh` for the full list | Ollama or LM Studio serving the models (`lms` for LM Studio loads), `scripts/gradle-lock.sh` |
| `scripts/eval-models.txt` | The default model list for the matrix, one per line: `<provider>:<model> [context-length or -] [label]` | read by `eval-matrix.sh` |
| `scripts/probe.sh` | The fast loop: one eval case, one direct call through the production prompt builders. `scripts/probe.sh --case <id> [--repeat N] [--dry] [--provider ollama\|lmstudio\|pseudo] [--url U] [--model M] [--window N]`, or `--list [prompt\|defects\|realrun]` | builds the `:pipeline` test classes once; a model for real calls |
| `scripts/eval-score.py` | Compares eval runs kept in `.temporary_context/eval-history/`: `list`, `diff A B`, `diff --paired`, `calibrate`, `show`, `blind` (`--complete @ids` for a whole sample), `panel` (score read sheets), `baseline`, `selftest` | the eval history folder |
| `scripts/gradle-lock.sh <command...>` | Queues commands that use Gradle, so only one runs at a time across worktrees and eval batches. It is not re-entrant: never wrap `eval-matrix.sh` or `probe.sh` in it, because they take the lock themselves. The lock folder defaults to `.temporary_context/gradle-lock` in the main checkout (shared by every worktree). `BOOKLOOM_GRADLE_LOCK_DIR` changes it | bash |
| `scripts/model-knowledge-check.py <research-data-dir>` | Compares the bundled quant and declared-language CSVs in `modules/llm/src/main/resources/ua/bookloom/llm/knowledge/` with the research data they came from. Exit 0 means they agree, 1 means differences, 2 means a usage error | the research CSVs |

## Fixtures and validation

| Script | Purpose and usage | Output |
|---|---|---|
| `scripts/make-fixtures.py [--out DIR]` | Generates the invented "Earth Gravity" fixture book in TXT, Markdown, FB2 and EPUB, with images, a dummy font and `manifest.json`, from one source inside the script. It is deterministic: two runs give identical files | by default `modules/app/src/test/resources/fixtures/earth-gravity/` |
| `scripts/validate-translated-book.py <txt\|md\|fb2\|epub> <source_fixture> <translated_file> [--lang uk]` or `--self-test` | Checks a translated export against the fixture. Structure: container, block inventory, inline markup, images and fonts byte-identical, no leftover placeholders. Language: target-script letters, glossary names rendered one way, declared language. `--self-test` also proves the committed fixtures have not drifted from `make-fixtures.py`. Exit 0 is PASS, 1 is FAIL, 2 is a usage error | one line per check, then PASS or FAIL |
| `scripts/e2e-fixture.sh <epub\|fb2\|md\|txt\|all> [options]` | The headless end-to-end proof: translates the fixture through the command line (`:app:translate`) with a served local model, then runs the validator. Options: `--provider ollama\|lmstudio`, `--model`, `--quality fast\|balanced\|max`, `--names translate\|transliterate\|keep`, `--code-prepare` (no model calls for the brief and names; by default the run prepares with the model), `--out <dir>`, and `-- <args>` passed to the translate command. Exit 0 when every format validates | `<out>/<fmt>/earth-gravity.uk.<fmt>`, `report.json`, `console.txt`, `validator.txt`; the default `<out>` is `build/e2e` |
| `scripts/md-to-books.py SRC.md --lang uk --title T --author A --out-dir DIR [--formats epub,fb2] [--date D]` | Converts one GitHub-flavoured Markdown article into an EPUB 3 and an FB2 file, the same way every time, with no network | `DIR/<stem>.epub`, `DIR/<stem>.fb2` |

## Agent config

| Script | Purpose and usage |
|---|---|
| `scripts/sync-agent-files.py` | Keeps every agent harness reading the same bytes. `python3 scripts/sync-agent-files.py` only reports. `--apply` creates links and regenerates the Codex mirrors. `--check` exits 1 on drift (pre-push and the `static` CI job). `--migrate` is a one-time move of `.claude/skills` to `.agents/skills`. `--root` changes the repository root. Options come from `.agentsync.json`. See [ai-agent-setup.md](ai-agent-setup.md) |

## Documents

| Script | Purpose and usage |
|---|---|
| `scripts/check-docs.py` | Checks that the documents are true to the repository. It reports four kinds of finding. **dead-prefix:** a tracked file (other than under `openspec/changes/`, and the script's own source and tests) names the retired specification folder. **missing-link** and **missing-heading:** a relative Markdown link in `README.md`, `AGENTS.md`, `docs/`, `.claude/` or `.agents/` points at a file or heading that does not exist. **unknown-adr:** a decision id such as `ADR-0043` has no entry in `docs/architecture/decisions.md`. **missing-path:** a backticked path that starts with `docs/`, `scripts/`, `modules/`, `config/`, `tooling/` or `.github/`, in `AGENTS.md`, `.claude/rules/*.md` or `docs/project/*.md`, does not exist. `python3 scripts/check-docs.py` prints one line per finding and exits 1 if there is any; `--root DIR` checks another checkout. It needs git, because it reads the list of tracked files. |

## Script tests

`scripts/tests/` holds Python `unittest` modules for some of the scripts: `test_eval_score.py`, `test_md_to_books.py`,
`test_packaging_common.py`, `test_sync_agent_files.py` and `test_check_docs.py`. `test_packaging_common.py` loads
`scripts/jpackage-common.sh` in bash and checks the pre-release numeric version, the refusal of a version whose first
number is `0`, and `arch_word`. Gradle and the local check do not run these tests. The `static` job of CI runs them
with `python3 -m unittest discover -s scripts/tests`, and it will run `python3 scripts/check-docs.py` too. Run them by
hand with the same commands.
