# CI, hooks and the quality gate

Everything here is read from `.github/workflows/{build,verify,package,release}.yml`, `.github/release-notes.md`,
`lefthook.yml`, `.lefthook/pre-push/`, `tooling/hooks/`, `build.gradle.kts`, `settings.gradle.kts` and the convention
plugins in `modules/build-logic/`. For the shorter how-to see
[development/quality-and-ci.md](../development/quality-and-ci.md).

## The one rule

The local gate is one command:

```bash
./gradlew clean build check spotlessCheck
```

`.lefthook/pre-push/quality-gate.sh` runs it on every push. CI does not run that line. The pull-request jobs together
run exactly the tasks of the gate command, split so they run in parallel. Each command is written once, as one line of
the workflow that runs it:

| Job | Workflow | Command |
|---|---|---|
| `build` | `build.yml` | `./gradlew assemble testClasses :app:archTestClasses --build-cache` |
| `static` | `verify.yml` | `./gradlew build check spotlessCheck -x test -x jacocoTestCoverageVerification --build-cache` |
| `test-core` | `verify.yml` | `./gradlew test jacocoTestCoverageVerification -x :ui:test --build-cache` |
| `test-ui` | `verify.yml` | `./gradlew :ui:test --build-cache -Pbookloom.forks=3` |

The three `verify.yml` commands add up to the gate by how they are written: `static` is the gate command minus two named
tasks, and `test-core` plus `test-ui` are exactly those two tasks (`:ui:test` is the one test task that `test-core`
leaves out). A task that later joins `check` runs in `static` with no edit. An `-x` added to one of these lines would
make the removed task run nowhere, so the header of `verify.yml` says not to. `clean` is dropped because each job starts
on a fresh runner. `jacocoTestCoverageVerification` must travel with `test`: it depends on `test` and fails a module at
0 % coverage when no execution data exists. The `build` command is not part of the sum; it only compiles.

CI adds checks the gate does not hold: the licence gate (it needs the network), the agent-config check, the script
tests and the packaging legs. A green push therefore means green `static`, `test-core` and `test-ui` jobs for the same
tree, apart from what depends on the Linux runner (fonts, see [Linux UI check](#linux-ui-check)). A clean local run
took 17m 45s to 20m 17s in the measurements recorded in [`AGENTS.md`](../../AGENTS.md); a run much longer than the last
baseline is treated as hung.

## What exists in `.github/`

Four workflows and one notes file. The old single workflow (named CI) is gone; its jobs live in the files below.

| File | Starts on | Jobs (timeout) | Permissions | Concurrency |
|---|---|---|---|---|
| `build.yml` | a push to any branch (not a tag) | `detect` (5 min), `build` (15 min) | `contents: read`; `detect` adds `pull-requests: read` | group `<workflow>-<ref>`, `cancel-in-progress: true` |
| `verify.yml` | a pull request to `master` | `static` (20 min), `test-core` (30), `test-ui` (30), `package` (45 per leg), `verified` (5) | `contents: read` | group `<workflow>-<ref>`, `cancel-in-progress: true` |
| `package.yml` | `workflow_call` from `verify.yml` and `release.yml` | one `package` job, five legs (45 min each) | `contents: read` | none of its own |
| `release.yml` | a tag on `master` of one of four forms; `workflow_dispatch`; a pull request touching packaging files (both are dry runs) | `check-tag` (5), `package`, `publish` (15) | `contents: read`; only `publish` has `contents: write` | a tag run never cancels; a newer dry run of the same ref replaces the older one |
| `release-notes.md` | read by `release.yml` | the notes the release page opens with: first-launch steps for each OS, the privacy sentence | | |

No workflow uses a secret. Every action is pinned to a full commit SHA with its tag in a comment. Branch protection is
a setting on GitHub, not a repository file; `AGENTS.md` states that `master` is protected and merged by the owner. The
required check is the job named "Verified" (`verified` in `verify.yml`).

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
`gh api` call and sets `covered`: on `master` it counts the merged pull requests of the commit, on any other branch the
open pull requests to `master` whose head is the branch. `build` runs only when `covered` is not `true`; a failed call
counts as "not covered", so the push is built. Because `verify.yml` builds and verifies a covered commit, nothing is
built twice.

- A direct commit to `master` is compiled, not tested.
- After a merged pull request, and for a push to a branch with an open pull request, the `build` run shows a skipped
  job: a run still appears, `detect` takes about 10 seconds, and `build` is skipped. "No additional build" is true; "no
  run" is not possible.
- The first push of a branch, made before its pull request exists, is built; later pushes are skipped while the pull
  request is open, and built again once it is closed without a merge.
- GitHub starts no `pull_request` run for a pull request with a merge conflict, so such a push is neither built nor
  verified until the conflict is solved; the pull request then has no `verified` check and cannot be merged.

### `verify.yml`

Everything a pull request to `master` must pass, in parallel jobs; none waits for another except `verified`.

| Job (name) | Steps |
|---|---|
| `static` ("Static analysis") | strict lock check of the root build and of `modules/build-logic` (`verifyLocks`, which also fails a configuration with no lock state); the `static` command of the table above; `python3 scripts/sync-agent-files.py --check`; `python3 -m unittest discover -s scripts/tests`; `./gradlew checkLicense` |
| `test-core` ("Core tests") | Xvfb on `:99`, then the `test-core` command |
| `test-ui` ("Window tests") | Xvfb on `:99`, then the `test-ui` command |
| `package` | `package.yml` with version `dev`, `smoke: true`, artifact retention 14 days |
| `verified` ("Verified") | `needs` the four jobs, runs `if: always()`, and fails unless each result is `success` (a skipped or cancelled job is not a pass) |

The TestFX suites need no display (JavaFX 26 headless platform); Xvfb only absorbs incidental AWT or toolkit use. On
failure each job uploads its reports for 14 days: `static-reports-<run id>` (Checkstyle and SpotBugs),
`dependency-reports-<run id>` (licence gate), `test-core-reports-<run id>` and `test-ui-reports-<run id>`. The checks
the `static` job runs on top of the gate command:

| Check | Where it is defined |
|---|---|
| Spotless (Palantir Java Format, unused imports, trailing whitespace) | `bookloom.spotless-conventions` |
| Checkstyle, zero warnings | `bookloom.java-conventions`, `config/checkstyle/` |
| Error Prone with NullAway as errors, `-Xlint:all -Werror` | `bookloom.java-conventions` |
| SpotBugs with FindSecBugs, effort max, report level high | `bookloom.java-conventions`, `config/spotbugs/exclude.xml` |
| ArchUnit boundary suite `:app:archTest` | `modules/app/build.gradle.kts` |
| Tests (in `test-core` and `test-ui`): every tag except `liveLocal`, `promptEval`, `visual`, `corpus`, `soak`; forked in parallel (half the cores, at most four) | `bookloom.test-conventions` |
| JaCoCo branch coverage 0.80 per module (in `test-core`) | `bookloom.coverage-conventions` |
| Licence allowlist: every runtime dependency's licence must be in `config/license/allowed-licenses.json`; needs the network to resolve POM metadata, so it is CI-only | root `build.gradle.kts` |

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

Steps per leg: check out, set up the JDK, `./gradlew :app:collectDist -PappVersion=<version>`, the script, then, only
when `smoke` is true and the leg is not Windows, Xvfb (Linux) and `scripts/launch-smoke.sh` and
`scripts/launch-smoke-readonly-db.sh`. Checks that look inside the archive and start nothing run in every call:

- Windows: the zip lists `BookLoom/BookLoom.exe` (listed with `tar.exe`, no expansion).
- Linux: the tarball lists `BookLoom/lib/BookLoom.png`.
- macOS: `BookLoom.app/Contents/Resources/BookLoom.icns` exists and its bytes equal the path that
  `scripts/package-macos.sh --print-icon` prints (the workflow holds no icon path); `codesign -dv` is printed, never
  failed on.

Each leg uploads `build/package/*.tar.gz` and `*.zip` as the artifact `bookloom-<target>`; a leg that produced neither
fails. The packaging legs do not use the build cache. The archive names and the scripts are in
[release-and-packaging.md](release-and-packaging.md).

### `release.yml`

Starts on a push of a tag `vX.Y.Z`, `vX.Y.Z-alpha<n>`, `vX.Y.Z-beta<n>` or `vX.Y.Z-RC<n>`.

1. `check-tag` repeats the form check with one regular expression (a first number of `0` is refused), sets the
   `full` version (the tag without `v`) and `prerelease` (true when the tag holds `-`), and requires the tagged commit to
   be an ancestor of `origin/master`.
2. `package` calls `package.yml` with the full version, `smoke: false` and retention 1 day.
3. `publish` downloads the five archives, checks that exactly the five expected names are present, writes
   `SHA256SUMS`, creates a draft release with `gh release create --draft --verify-tag --generate-notes --notes-file
   .github/release-notes.md` (plus `--prerelease` for a pre-release tag), uploads the six files, then makes it public.

A release runs no test and starts no image; the launch smoke runs on pull requests. The archives of a release were built
by the release run, not started by it, and `.github/release-notes.md` says so to the reader. What a release does not
prove is that the images of the tagged build start; every commit that reached `master` through a pull request had its
five archives built by the same scripts and its four POSIX images started in `verify.yml`.

**Dry run.** `workflow_dispatch` (input `version`, default `1.0.0-RC0`) and a pull request to `master` that touches
`.github/workflows/release.yml`, `.github/workflows/package.yml`, `scripts/package-*`, `scripts/jpackage-common.sh` or
`.github/release-notes.md` run the same jobs and publish nothing: the ancestor check is skipped, `publish` checks the
names, writes `SHA256SUMS`, uploads the six files as the workflow artifact `release-dry-run` (7 days) and prints the
`gh release create` line it would run. This is not a required check.

### Caching

Every job uses `gradle/actions/setup-gradle` with `cache-provider: basic` and `cache-read-only: false` for the
dependencies and the wrapper (the action only reads the cache off the default branch unless told otherwise; with
nothing written, every job downloaded the whole graph and Maven Central answered `429 Too Many Requests`). That
entry is written once per state of the build files and never updated, so compile outputs live in a second entry.

- The Gradle build cache is on in CI only, through `--build-cache` on the four commands above (there is no
  `gradle.properties`). Its folder is `.gradle/build-cache`, set in `settings.gradle.kts`; without the flag the setting
  does nothing, so local builds are unchanged.
- `build`, `static`, `test-core` and `test-ui` save and restore that folder with `actions/cache` under the key
  `build-cache-<job>-<sha>`; a job restores its own newest entry first (`build-cache-<job>-`), else any job's (`build-cache-`). The packaging legs do not use it.
- Tests are never cached. `bookloom.test-conventions` marks every `Test` task with `outputs.doNotCacheIf`, so a test
  result is never stored in or loaded from the build cache and each pull-request commit runs every test. The reason is
  the platform font that the fit tests measure with: it is an input Gradle does not see. Gradle's ordinary up-to-date
  check is untouched, so a second local run with unchanged inputs still reports `UP-TO-DATE`.
- What a job can load: compile outputs from an earlier job of the same pull request (or of `master`), and analysis
  outputs from an earlier `static` job. The entry a branch push's `build` job wrote is not visible to the pull request
  (GitHub's cache scope), so the first run of a pull request compiles once per job; measured in [Timings](#timings).

### What CI does not run

`liveLocal`, `promptEval`, `visual`, `corpus` and `soak` (excluded from `check` by the task graph; they need a real
model, a pinned display or the owner's books), Sonar, and `scripts/ci-linux-ui.sh`. The secret scan (gitleaks) is a
local pre-commit hook only; CI has no secret-scan step.

## Git hooks (Lefthook)

Hooks are not active until `lefthook install` is run once per clone; `gitleaks` must be on the `PATH`.

| Stage | Jobs | Budget |
|---|---|---|
| `pre-commit` (sequential) | `format`: `./gradlew spotlessApply` when a `*.java` file is staged, then re-stages those files. `secrets`: `gitleaks git --pre-commit --staged --redact --no-banner`. `file-size`: `sh tooling/hooks/file-size-guard.sh {staged_files}` (4096 KB, override `BOOKLOOM_MAX_FILE_SIZE_KB`) | under 10 s, no tests |
| `commit-msg` | `conventional-commit`: `sh tooling/hooks/conventional-commit.sh {1}` | instant |
| `pre-push` | two `scripts:` entries: `quality-gate.sh` (the full gate) and `agent-config-sync.sh` | the full gate |

Pre-push uses `scripts:` and not `jobs:` because Lefthook skips pre-push jobs whose `{push_files}` list is empty,
which happens on ordinary pushes; scripts are not filtered. Keep it that way. Escape hatches:
`git commit --no-verify`, `git push --no-verify`, `LEFTHOOK=0 git <cmd>`. They are a decision, not a habit, and
`AGENTS.md` forbids agents from using `--no-verify`.

Git opens the SSH connection before the pre-push gate runs, and GitHub drops it while the gate takes its ~20 minutes:
the hook passes but the branch is not updated (the remote still shows the old commit). Push with keepalives:
`GIT_SSH_COMMAND="ssh -o ServerAliveInterval=30 -o ServerAliveCountMax=120" git push`, or set them once for
`github.com` in `~/.ssh/config`.

## Linux UI check

Window text is measured with the platform font, so a fit test that passes on macOS can fail on the Ubuntu runner
(run 40489525598 had 199 failures). Before pushing a change to a screen, dialog or UI word run
`scripts/ci-linux-ui.sh` (Docker, for example Colima). Layout rules that hold on both: `Wrapped.wholeLines` for
wrapping labels, `setMinWidth(Region.USE_PREF_SIZE)` for buttons and chips that must stay whole, `FlowPane` for a row
that can run out of room. Push after each step group rather than many commits at once.

## SonarQube (local, opt-in)

```bash
SONAR_HOST_URL=http://localhost:9000 SONAR_TOKEN=... ./gradlew sonar -PsonarLocal
```

Needs the owner's local SonarQube server; project key `local:bookloom`. `gradle/sonar-coverage.gradle.kts` builds a
combined JaCoCo XML report (`sonarCoverageReport`, which requires `-PsonarLocal`) and `:app:compileArchTestJava` is a
dependency of the `sonar` task. `build`, `check`, hooks and CI never run it. The Definition of Done asks for it after
the gate at the end of each change group, with 0 open issues and the quality gate OK. Keep the token out of files.

## Licence and secret checks

| Check | Where | Notes |
|---|---|---|
| Licence allowlist | `./gradlew checkLicense`, CI only (`static` job) | scoped to each subproject's `runtimeClasspath`, so build tooling and test libraries are outside it; policy and the reason for each entry in `config/license/README.md`; reports `THIRD-PARTY-NOTICES` and an HTML inventory under `build/reports/dependency-license/` |
| Vulnerability scan | none | an OWASP dependency check was dropped on 2026-09-11 (comment in the old single workflow and in `build.gradle.kts`) |
| Secret scan | gitleaks in the pre-commit hook | staged diff only |
| Dependency integrity | `gradle/verification-metadata.xml`, lockfiles, `verifyLocks` | |

## Timings

Measured on 2026-12-09, before and after the workflows were split (group 10 of `finish-app-for-release`), so the
split's speed-up is a measured number.

**Before — the last pull-request run of the old single workflow (CI)**, run 43389463240 (2026-11-13, commit `9bf17a0`),
read with `gh run view`: 40 min 53 s wall clock.

| Job | Time |
|---|---|
| Quality gate | 32 min 36 s |
| Package (linux-x86_64) | 3 min 19 s |
| Package (linux-aarch64) | 4 min 10 s |
| Package (macos-aarch64) | 4 min 44 s |
| Package (windows-x86_64) | 4 min 53 s |
| Package (macos-x86_64) | 8 min 11 s |

The packaging legs waited for the quality gate, so the wall clock is the gate plus the slowest leg.

**The local gate**, `./gradlew clean build check spotlessCheck --profile` on the owner's Mac: 20 min 11 s. The ten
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

**After — `verify.yml` on pull request 5.** The wall clock is the slowest job, because every job starts at once.

| Job | First run 48295144204 (`26f5dc8`, two test forks) | Fix-up push 48315527032 (`3954be3`, three test forks) |
|---|---|---|
| Static analysis | 8 min 58 s | 10 min 4 s |
| Core tests | 4 min 36 s (red: a click race, fixed in this pull request; the rerun took 6 min 6 s) | 5 min 24 s |
| Window tests | 25 min 14 s | 17 min 31 s, 17 min 31 s, 14 min 42 s (three runs) |
| Package (linux-x86_64) | 3 min 47 s | 3 min 21 s |
| Package (linux-aarch64) | 3 min 43 s | 3 min 48 s |
| Package (macos-aarch64) | 5 min 5 s | 5 min 23 s |
| Package (windows-x86_64) | 3 min 24 s | 5 min 26 s |
| Package (macos-x86_64) | 10 min 46 s | 8 min 21 s |
| **Wall clock** | 25 min 25 s | about 18 min (the window tests) |

The last run before the merge, 48339466708 (`0163b93`, three forks, the build cache keyed by job): 15 min 30 s wall
clock — static analysis 2 min 5 s (its analysis tasks loaded from the previous `static` entry), core tests 5 min 16 s,
window tests 15 min 21 s, packaging legs 2 min 36 s to 9 min 59 s (macos-x86_64). Against the 40 min 53 s before the
split, a pull request now waits about 15 to 18 minutes.

Three test forks on the 4-CPU runner (`-Pbookloom.forks=3` in the `test-ui` line) were tried on three runs: all green,
`:ui:test` 17 min 12 s, 17 min 12 s and 14 min 23 s against 24 min 51 s with the default two, so they stay. The first
window-test attempt of the fix-up push failed in 48 s on a `429 Too Many Requests` from Maven Central while resolving
the build-logic plugins, and passed when rerun. The next push hit the same answer on a release packaging leg: setup-gradle had saved no dependency cache, because it only reads the cache off the default branch unless `cache-read-only: false` is set, so every job downloaded the whole graph. Every job now sets it; the push that first set it saved one entry per platform (`setup-java-<OS>-<arch>-gradle-…`, 174–425 MB), and the rerun of its release leg read "Cache hit" and passed. A `build.yml` run that builds took 4 min 50 s; one skipped because a
pull request covered the commit took about 10 s. The `release.yml` dry run took 8 min 35 s.

**What the cache did.**

- The first pull-request run restored nothing ("Cache not found" in `static`, `test-core` and `test-ui`): GitHub lets a
  pull-request run read only the caches of its own merge ref and of the base branch, so the entry the branch push saved
  (`build-cache-…-build`) is not visible to it. The first run of a pull request therefore compiles once per job; later
  pushes and reruns reuse it.
- Inside the pull request the entries are reused. The rerun of `test-core` restored the `test-ui` entry of the same
  run and loaded 13 compile tasks `FROM-CACHE`; on the fix-up push `static` loaded 14 (`compileJava` and
  `compileTestJava` of the seven modules) and `test-core` 20. No `Test` task read `FROM-CACHE` in any run.
- With the restore key `build-cache-` alone, `static` restored the newest entry of whichever job saved last, so its
  analysis tasks (Checkstyle, SpotBugs) ran again. The key is now `build-cache-<job>-<sha>` and a job restores its own
  newest entry first, so `static` reads the analysis outputs of the previous `static` run.
