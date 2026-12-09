# CI, hooks and the quality gate

*How the local check, the git hooks and the four GitHub workflows fit together, with measured timings. For contributors.*

Everything here is read from `.github/workflows/{build,verify,package,release}.yml`, `.github/release-notes.md`,
`lefthook.yml`, `.lefthook/pre-push/`, `tooling/hooks/`, `build.gradle.kts`, `settings.gradle.kts` and the convention
plugins in `modules/build-logic/`. For the shorter how-to see
[development/quality-and-ci.md](../development/quality-and-ci.md).

## The one rule

The local check is one command:

```bash
./gradlew clean build check spotlessCheck
```

`.lefthook/pre-push/quality-gate.sh` runs it on every push. CI does not run that line. The pull-request jobs together
run exactly the tasks of that command, split so they run in parallel. Each command is written once, as one line of the
workflow that runs it:

| Job | Workflow | Command |
|---|---|---|
| `build` | `build.yml` | `./gradlew assemble testClasses :app:archTestClasses --build-cache` |
| `static` | `verify.yml` | `./gradlew build check spotlessCheck -x test -x jacocoTestCoverageVerification --build-cache` |
| `test-core` | `verify.yml` | `./gradlew test jacocoTestCoverageVerification -x :ui:test --build-cache` |
| `test-ui` | `verify.yml` | `./gradlew :ui:test --build-cache -Pbookloom.forks=3` |

The three `verify.yml` commands add up to the whole check by the way they are written. `static` is the check minus two
named tasks. `test-core` and `test-ui` are exactly those two tasks (`:ui:test` is the one test task `test-core` leaves
out). A task that later joins `check` runs in `static` with no edit. An `-x` added to one of these lines would make
the removed task run nowhere, so the header of `verify.yml` says not to. `clean` is dropped because each job starts on
a fresh runner. `jacocoTestCoverageVerification` must travel with `test`, because it depends on `test` and fails a
module at 0 % coverage when no execution data exists. The `build` command is not part of the sum. It only compiles.

CI adds checks the local command does not have: the licence check (it needs the network), the agent-file check, the
script tests, the document check and the packaging jobs. A green push therefore means green `static`, `test-core` and
`test-ui` jobs for the same tree, except for what depends on the Linux runner (fonts, see
[Linux UI check](#linux-ui-check)). A clean local run took 17m 45s to 20m 17s when measured. A run much longer than the
last baseline is treated as hung.

## What exists in `.github/`

Four workflows and one notes file.

| File | Starts on | Jobs (timeout in minutes) | Permissions | Concurrency |
|---|---|---|---|---|
| `build.yml` | a push to any branch (not a tag) | `detect` (5), `build` (15) | `contents: read`; `detect` adds `pull-requests: read` | group `<workflow>-<ref>`, `cancel-in-progress: true` |
| `verify.yml` | a pull request to `master` | `static` (20), `test-core` (30), `test-ui` (30), `package` (45 per job), `verified` (5) | `contents: read` | group `<workflow>-<ref>`, `cancel-in-progress: true` |
| `package.yml` | `workflow_call` from `verify.yml` and `release.yml` | one `package` job, five legs (45 each) | `contents: read` | none of its own |
| `release.yml` | a tag on `master` of one of four forms; `workflow_dispatch`; a pull request touching packaging files (both are dry runs) | `check-tag` (5), `package`, `publish` (15) | `contents: read`; only `publish` has `contents: write` | a tag run never cancels; a newer dry run of the same ref replaces the older one |
| `release-notes.md` | read by `release.yml` | the notes the release page opens with: first-launch steps for each OS, the privacy sentence | | |

No workflow uses a stored secret. The one token is GitHub's built-in `github.token`, which `publish` hands to the `gh`
command as `GH_TOKEN`. Every action is pinned to a full commit SHA with its tag in a comment. Branch protection is a
setting on GitHub, not a file in the repository. `AGENTS.md` says that `master` is protected and merged by the owner.
The required check is the job named "Verified" (`verified` in `verify.yml`).

```mermaid
flowchart TD
    B["push to a branch"] --> D["build.yml: detect"]
    D -->|"no pull request covers the commit"| BB["build: assemble, compile tests"]
    D -->|"covered"| SK["build skipped"]
    PR["pull request to master"] --> S["static"]
    PR --> TC["test-core"]
    PR --> TU["test-ui"]
    PR --> PK["package: five legs, launch smoke"]
    S --> V["verified"]
    TC --> V
    TU --> V
    PK --> V
    T["tag on master"] --> CT["release.yml: check-tag"]
    CT --> RP["package: five legs, no smoke"]
    RP --> PU["publish: SHA256SUMS and the release"]
```

### `build.yml`

A push to any branch starts it. It compiles the application and the test sources and runs no test. `detect` makes one
`gh api` call and sets `covered`. On `master` it counts the merged pull requests of the commit. On any other branch it
counts the open pull requests to `master` whose head is the branch. `build` runs only when `covered` is not `true`. A
failed call counts as "not covered", so the push is built. Because `verify.yml` builds and verifies a covered commit,
nothing is built twice.

- A direct commit to `master` is compiled, not tested.
- After a merged pull request, and for a push to a branch with an open pull request, the `build` run shows a skipped
  job. A run still appears, `detect` takes about 10 seconds, and `build` is skipped. "No additional build" is true. "No
  run" is not possible.
- The first push of a branch, made before its pull request exists, is built. Later pushes are skipped while the pull
  request is open, and built again once it is closed without a merge.
- GitHub starts no `pull_request` run for a pull request with a merge conflict. Such a push is neither built nor
  verified until the conflict is solved. The pull request then has no `verified` check and cannot be merged.

### `verify.yml`

Everything a pull request to `master` must pass, in parallel jobs. None waits for another except `verified`.

| Job (name) | Steps |
|---|---|
| `static` ("Static analysis") | the strict lock check of the root build and of `modules/build-logic` (`verifyLocks`, which also fails a configuration with no lock state); the `static` command of the table above; `python3 scripts/sync-agent-files.py --check`; `python3 -m unittest discover -s scripts/tests`; `./gradlew checkLicense`. The job will also run `python3 scripts/check-docs.py` |
| `test-core` ("Core tests") | Xvfb on `:99`, then the `test-core` command |
| `test-ui` ("Window tests") | Xvfb on `:99`, then the `test-ui` command |
| `package` | `package.yml` with version `dev`, `smoke: true`, artifacts kept 14 days |
| `verified` ("Verified") | needs the four jobs, runs `if: always()`, and fails unless each result is `success` (a skipped or cancelled job is not a pass) |

The TestFX tests need no display (JavaFX 26 has a headless platform). Xvfb only absorbs incidental AWT or toolkit use.
On failure each job uploads its reports for 14 days: `static-reports-<run id>` (Checkstyle and SpotBugs),
`dependency-reports-<run id>` (licence check), `test-core-reports-<run id>` and `test-ui-reports-<run id>`. The checks
the `static` job runs on top of the check command:

| Check | Where it is defined |
|---|---|
| Spotless (Palantir Java Format, unused imports, trailing whitespace) | `bookloom.spotless-conventions` |
| Checkstyle, zero warnings | `bookloom.java-conventions`, `config/checkstyle/` |
| Error Prone with NullAway as errors, `-Xlint:all -Werror` | `bookloom.java-conventions` |
| SpotBugs with FindSecBugs, effort max, report level high | `bookloom.java-conventions`, `config/spotbugs/exclude.xml` |
| ArchUnit module rules, `:app:archTest` | `modules/app/build.gradle.kts` |
| Tests (in `test-core` and `test-ui`): every tag except `liveLocal`, `promptEval`, `visual`, `corpus`, `soak`; forked in parallel (half the cores, at most four) | `bookloom.test-conventions` |
| JaCoCo branch coverage 0.80 per module (in `test-core`) | `bookloom.coverage-conventions` |
| Licence allowlist: every runtime dependency's licence must be in `config/license/allowed-licenses.json`. It needs the network to read POM metadata, so it is CI-only | root `build.gradle.kts` |

### `package.yml`

The five packaging legs, written once. It takes `version` (default `dev`), `retention-days` (default 14) and `smoke`
(default true). `fail-fast` is off, so one red leg does not cancel the others.

| Leg | Runner | JDK | Script |
|---|---|---|---|
| macos-aarch64 | `macos-15` | Temurin | `./scripts/package-macos.sh` |
| macos-x86_64 | `macos-15-intel` | Temurin | `./scripts/package-macos.sh` |
| linux-x86_64 | `ubuntu-24.04` | Temurin | `./scripts/package-linux.sh` |
| linux-aarch64 | `ubuntu-24.04-arm` | Temurin | `./scripts/package-linux.sh` |
| windows-x86_64 | `windows-2025` | Liberica (jdk+fx) | `scripts\package-windows.bat` |

Steps per leg: check out, set up the JDK, `./gradlew :app:collectDist -PappVersion=<version>`, the script. Then, only
when `smoke` is true and the leg is not Windows: Xvfb (Linux), `scripts/launch-smoke.sh` and
`scripts/launch-smoke-readonly-db.sh`. Checks that look inside the archive and start nothing run on every call:

- Windows: the zip lists `BookLoom/BookLoom.exe` (listed with `tar.exe`, without unpacking).
- Linux: the tarball lists `BookLoom/lib/BookLoom.png`.
- macOS: `BookLoom.app/Contents/Resources/BookLoom.icns` exists and its bytes equal the path that
  `scripts/package-macos.sh --print-icon` prints (the workflow holds no icon path). `codesign -dv` is printed and never
  fails the leg.

Each leg uploads `build/package/*.tar.gz` and `*.zip` as the artifact `bookloom-<target>`. A leg that produced neither
fails. The packaging legs do not use the build cache. The archive names and the scripts are in
[release-and-packaging.md](release-and-packaging.md).

### `release.yml`

Starts on a push of a tag `vX.Y.Z`, `vX.Y.Z-alpha<n>`, `vX.Y.Z-beta<n>` or `vX.Y.Z-RC<n>`.

1. `check-tag` repeats the form check with one regular expression (a first number of `0` is refused). It sets the
   `full` version (the tag without `v`) and `prerelease` (true when the tag holds `-`). It requires the tagged commit
   to be an ancestor of `origin/master`.
2. `package` calls `package.yml` with the full version, `smoke: false` and artifacts kept 1 day.
3. `publish` downloads the five archives and checks that exactly the five expected names are present. It writes
   `SHA256SUMS`, creates a draft release with `gh release create --draft --verify-tag --generate-notes --notes-file
   .github/release-notes.md` (plus `--prerelease` for a pre-release tag), uploads the six files, then makes it public.

Publishing uses GitHub's built-in token, and only the `publish` job has `contents: write`. The other jobs can only read.

A release runs no test and starts no image. The launch smoke runs on pull requests. The archives of a release were
built by the release run, not started by it, and `.github/release-notes.md` tells the reader so. What a release does
not prove is that the images of the tagged build start. Every commit that reached `master` through a pull request had
its five archives built by the same scripts and its four macOS and Linux images started in `verify.yml`.

**Dry run.** `workflow_dispatch` (input `version`, default `1.0.0-RC0`) and a pull request to `master` that touches
`.github/workflows/release.yml`, `.github/workflows/package.yml`, `scripts/package-*`, `scripts/jpackage-common.sh` or
`.github/release-notes.md` run the same jobs and publish nothing. The ancestor check is skipped. `publish` checks the
names, writes `SHA256SUMS`, uploads the six files as the workflow artifact `release-dry-run` (7 days) and prints the
`gh release create` line it would run. This is not a required check.

### Caching

Every job uses `gradle/actions/setup-gradle` with `cache-provider: basic` and `cache-read-only: false`, for the
dependencies and the wrapper. Without `cache-read-only: false` the action only reads the cache off the default branch.
With nothing written, every job downloaded the whole dependency graph and Maven Central answered `429 Too Many
Requests`. That entry is written once per state of the build files and never updated, so compile outputs live in a
second entry.

- The Gradle build cache is on in CI only, through `--build-cache` on the four commands above (there is no
  `gradle.properties`). Its folder is `.gradle/build-cache`, set in `settings.gradle.kts`. Without the flag the setting
  does nothing, so local builds are unchanged.
- `build`, `static`, `test-core` and `test-ui` save and restore that folder with `actions/cache` under the key
  `build-cache-<job>-<sha>`. A job restores its own newest entry first (`build-cache-<job>-`), else any job's
  (`build-cache-`). The packaging legs do not use it.
- Tests are never cached. `bookloom.test-conventions` marks every `Test` task with `outputs.doNotCacheIf`, so a test
  result is never stored in or loaded from the build cache and each pull-request commit runs every test. The reason
  is the platform font that the fit tests measure with: it is an input Gradle does not see. Gradle's normal
  up-to-date check is untouched, so a second local run with unchanged inputs still reports `UP-TO-DATE`.
- A job can load compile outputs from an earlier job of the same pull request (or of `master`), and analysis outputs
  from an earlier `static` job. The entry a branch push's `build` job wrote is not visible to the pull request
  (GitHub's cache scope), so the first run of a pull request compiles once per job. See [Timings](#timings).

### What CI does not run

- `liveLocal`, `promptEval`, `visual`, `corpus` and `soak`. The task graph keeps them out of `check`. They need a real
  model, a pinned display or the owner's books.
- Sonar, and `scripts/ci-linux-ui.sh`.
- A secret scan. gitleaks is a local pre-commit hook only.

## Git hooks (Lefthook)

Hooks are not active until `lefthook install` is run once per clone. `gitleaks` must be on the `PATH`.

| Stage | Jobs | Budget |
|---|---|---|
| `pre-commit` (one after the other) | `format`: `./gradlew spotlessApply` when a `*.java` file is staged, then stages those files again. `secrets`: `gitleaks git --pre-commit --staged --redact --no-banner`. `file-size`: `sh tooling/hooks/file-size-guard.sh {staged_files}` (4096 KB, change with `BOOKLOOM_MAX_FILE_SIZE_KB`) | under 10 s, no tests |
| `commit-msg` | `conventional-commit`: `sh tooling/hooks/conventional-commit.sh {1}` | instant |
| `pre-push` | two `scripts:` entries: `quality-gate.sh` (the full check) and `agent-config-sync.sh` | the full check |

Pre-push uses `scripts:` and not `jobs:`. Lefthook skips pre-push jobs whose `{push_files}` list is empty, which
happens on ordinary pushes, but it does not filter scripts. Keep it that way. The escape hatches are `git commit
--no-verify`, `git push --no-verify` and `LEFTHOOK=0 git <cmd>`. They are a decision, not a habit, and `AGENTS.md`
forbids agents from using `--no-verify`.

Git opens the SSH connection before the pre-push check runs, and GitHub drops it while the check takes its ~20 minutes.
The hook passes but the branch is not updated (the remote still shows the old commit). Push with keepalives:
`GIT_SSH_COMMAND="ssh -o ServerAliveInterval=30 -o ServerAliveCountMax=120" git push`, or set them once for
`github.com` in `~/.ssh/config`.

## Linux UI check

Window text is measured with the platform font, so a fit test that passes on macOS can fail on the Ubuntu runner (one
run had 199 failures). Before pushing a change to a screen, dialog or UI word, run `scripts/ci-linux-ui.sh` (it needs
Docker, for example Colima). Layout rules that hold on both:

- `Wrapped.wholeLines` for wrapping labels;
- `setMinWidth(Region.USE_PREF_SIZE)` for buttons and chips that must stay whole;
- `FlowPane` for a row that can run out of room.

Push after each group of steps rather than many commits at once.

## SonarQube (local, opt-in)

```bash
SONAR_HOST_URL=http://localhost:9000 SONAR_TOKEN=... ./gradlew sonar -PsonarLocal
```

It needs the owner's local SonarQube server. The project key is `local:bookloom`. `gradle/sonar-coverage.gradle.kts`
builds a combined JaCoCo XML report (`sonarCoverageReport`, which needs `-PsonarLocal`), and `:app:compileArchTestJava`
is a dependency of the `sonar` task. `build`, `check`, the hooks and CI never run it. The goal is 0 open issues and a
passing quality gate, checked after the full check at the end of a piece of work. Keep the token out of files.

## Licence and secret checks

| Check | Where | Notes |
|---|---|---|
| Licence allowlist | `./gradlew checkLicense`, CI only (`static` job) | limited to each subproject's `runtimeClasspath`, so build tools and test libraries are outside it. The rule and the reason for each entry are in `config/license/README.md`. It reports `THIRD-PARTY-NOTICES` and an HTML inventory under `build/reports/dependency-license/` |
| Vulnerability scan | none | an OWASP dependency check was dropped: its database sync took more than 30 minutes per run, and BookLoom is a single-user offline app |
| Secret scan | gitleaks in the pre-commit hook | staged diff only |
| Dependency integrity | `gradle/verification-metadata.xml`, lockfiles, `verifyLocks` | |

## Timings

Measured numbers, so the speed-up from splitting the workflows is a fact and not a feeling.

**Before: the last pull-request run of the old single workflow.** It took 40 min 53 s wall clock. The packaging legs
waited for the check job, so the wall clock was the check job plus the slowest leg.

| Job | Time |
|---|---|
| Quality gate | 32 min 36 s |
| Package (linux-x86_64) | 3 min 19 s |
| Package (linux-aarch64) | 4 min 10 s |
| Package (macos-aarch64) | 4 min 44 s |
| Package (windows-x86_64) | 4 min 53 s |
| Package (macos-x86_64) | 8 min 11 s |

**The local check**, `./gradlew clean build check spotlessCheck --profile` on the owner's Mac: 20 min 11 s. The ten
slowest tasks (seconds):

| Task | Seconds |
|---|---|
| `:ui:test` | 764.2 |
| `:pipeline:test` | 71.6 |
| `:pipeline:spotbugsTest` | 42.9 |
| `:ui:spotbugsTest` | 38.0 |
| `:pipeline:compileTestJava` | 37.9 |
| `:ui:spotbugsMain` | 37.1 |
| `:pipeline:spotbugsMain` | 33.7 |
| `:ui:compileTestJava` | 33.5 |
| `:app:test` | 31.7 |
| `:api:compileJava` | 25.8 |

**After: `verify.yml` on a pull request.** The wall clock is the slowest job, because every job starts at once.

| Job | First run (two test forks) | Second run (three test forks) |
|---|---|---|
| Static analysis | 8 min 58 s | 10 min 4 s |
| Core tests | 4 min 36 s (red because of a click race, fixed; the rerun took 6 min 6 s) | 5 min 24 s |
| Window tests | 25 min 14 s | 17 min 31 s, 17 min 31 s, 14 min 42 s (three runs) |
| Package (linux-x86_64) | 3 min 47 s | 3 min 21 s |
| Package (linux-aarch64) | 3 min 43 s | 3 min 48 s |
| Package (macos-aarch64) | 5 min 5 s | 5 min 23 s |
| Package (windows-x86_64) | 3 min 24 s | 5 min 26 s |
| Package (macos-x86_64) | 10 min 46 s | 8 min 21 s |
| **Wall clock** | 25 min 25 s | about 18 min (the window tests) |

A later run, with three forks and the build cache keyed by job, took 15 min 30 s wall clock: static analysis 2 min 5 s
(its analysis tasks loaded from the previous `static` entry), core tests 5 min 16 s, window tests 15 min 21 s, and
packaging legs from 2 min 36 s to 9 min 59 s (macos-x86_64). Against 40 min 53 s before, a pull request now waits about
15 to 18 minutes.

Three test forks on the 4-CPU runner (`-Pbookloom.forks=3` in the `test-ui` line) were tried on three runs. All were
green, and `:ui:test` took 17 min 12 s, 17 min 12 s and 14 min 23 s, against 24 min 51 s with the default two. So they
stay. A `build.yml` run that builds takes about 4 min 50 s. A run skipped because a pull request covered the commit
takes about 10 s. The `release.yml` dry run takes about 8 min 35 s.

One window-test run failed in 48 s with `429 Too Many Requests` from Maven Central while resolving the build-logic
plugins, and passed when rerun. The same answer then hit a packaging leg, because `setup-gradle` had saved no dependency
cache (see [Caching](#caching)). Every job now sets `cache-read-only: false`. The first push after that saved one entry
per platform (`setup-java-<OS>-<arch>-gradle-…`, 174 to 425 MB), and the rerun of the failed leg read "Cache hit" and
passed.

**What the build cache did.**

- The first pull-request run restored nothing ("Cache not found" in `static`, `test-core` and `test-ui`). GitHub lets a
  pull-request run read only the caches of its own merge ref and of the base branch, so the entry the branch push saved
  (`build-cache-…-build`) is not visible to it. The first run of a pull request therefore compiles once per job. Later
  pushes and reruns reuse it.
- Inside the pull request the entries are reused. The rerun of `test-core` restored the `test-ui` entry of the same run
  and loaded 13 compile tasks `FROM-CACHE`. On the next push `static` loaded 14 (`compileJava` and `compileTestJava` of
  the seven modules) and `test-core` loaded 20. No `Test` task read `FROM-CACHE` in any run.
- With the restore key `build-cache-` alone, `static` restored the newest entry of whichever job saved last, so its
  analysis tasks (Checkstyle, SpotBugs) ran again. The key is now `build-cache-<job>-<sha>`, and a job restores its own
  newest entry first, so `static` reads the analysis outputs of the previous `static` run.
