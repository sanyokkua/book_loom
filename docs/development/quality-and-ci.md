# Quality checks and CI

*What `./gradlew check` enforces, coverage, the dependency and licence rules, git hooks and the CI workflows. For contributors.*

## Coverage

```bash
./gradlew :document:jacocoTestReport               # HTML + XML report for one module
./gradlew :document:jacocoTestCoverageVerification # the check for one module (`check` runs it too)
```

Reports land in `modules/<module>/build/reports/jacoco/test/html/index.html`, with `jacocoTestReport.xml` beside it.

The rule is **branch coverage of at least 0.80 per module**. It applies to `:api`, `:util`, `:document`, `:llm`,
`:pipeline` and `:persistence`. `:ui` and `:app` are tested through the running screens and are exempt. A module whose
only sources are `module-info.java` and `package-info.java` skips the check. A module with sources and no tests fails
at 0 %.

### Local SonarQube scan

Needs the local SonarQube server and a token in the environment. Run it from the repository root:

```bash
export SONAR_HOST_URL=http://localhost:9000
export SONAR_TOKEN='your-token'
./gradlew sonar -PsonarLocal
```

The scanner compiles the eight application modules, runs their normal offline tests and imports the JaCoCo coverage.
Coverage also covers `:ui` and `:app`, without a branch threshold for them. Local-only tests (model, corpus, visual,
soak) are not part of this run. The `modules/build-logic` build is outside the analysis. The server's analyzers and
quality profile decide which issues are reported.

The project key is `local:bookloom`. To export the findings and the quality-gate result with the separately installed
`sonar-local` helper:

```bash
SONAR_PROJECT_KEY=local:bookloom sonar-local report
```

Keep the token out of repository files. Run the Gradle scanner, not `sonar-local scan`, which uses a generic scanner.
The scan is opt-in: `build`, `check`, the hooks and CI never run it and never need the server.

The goal is 0 open issues and a passing quality gate. Run the scan after the full gate, at the end of a piece of work,
and fix what it reports before calling the work done.

---

## Quality gate

`./gradlew check` runs:

- Spotless (`spotlessCheck`), the formatting check;
- Checkstyle (`config/checkstyle/`, zero warnings allowed);
- Error Prone and NullAway as compiler plugins (every package is `@NullMarked`, so a missing null check is a compile
  error);
- SpotBugs with FindSecBugs (`config/spotbugs/`);
- ArchUnit (`:app:archTest`), which checks the module rules;
- the tests;
- the JaCoCo coverage check.

`./gradlew spotlessApply` fixes formatting. `spotlessCheck` only reports it.

**Error Prone and Lombok.** Lombok is the only annotation processor. Error Prone runs after it, with the compiler
option `-XDcompilePolicy=simple`, so it checks the members Lombok generates (constructors, getters) and not only the
code you wrote. Without that option Error Prone refuses to run. The build treats every compiler warning as an error
(`-Xlint:all -Werror`).

The fit tests measure text with the platform's font, so a test can pass on macOS and fail on the Ubuntu CI runner. Run
them on Ubuntu before pushing a UI change. This needs a Docker daemon (for example `colima start --cpu 2 --memory 4`).
The first run builds a small image and compiles. Later runs reuse both.

```bash
scripts/ci-linux-ui.sh     # the fit tests on Ubuntu; add --tests '*SomeTest' to choose others in :ui
```

One check runs in CI only, because it needs the network to read dependency metadata: the licence check
(`./gradlew checkLicense`, see [Licence gate](#licence-gate)).

---

## Dependency policy

The rules for adding, pinning and locking libraries. The goals are a build that gives the same result on every machine
and a small set of dependencies.

- **Exact versions.** Every dependency has one exact version. There are no ranges and no `latest`. Versions are written
  only in `gradle/libs.versions.toml`. Build scripts use the `libs.<alias>` names and never carry an inline
  `group:artifact:version`.
- **A catalog pin alone changes nothing for a transitive library.** To raise the version of a library that arrives
  through another one, add a `constraints {}` block in `bookloom.java-conventions`. Guava is the worked example: Guice
  7.0.0 brings an old Guava with a known security problem, so a constraint sets a floor. Check that a pin is used with
  `grep -rn 'libs\.<alias>' --include='*.kts' .`. No hit means the pin does nothing.
- **Locked resolution.** Gradle dependency locking is on and the lockfiles are committed, so an unexpected change in a
  transitive library fails the build until someone regenerates the lock on purpose and reviews it. The commands are in
  [Getting started](getting-started.md#build-configuration). `gradle/verification-metadata.xml` also holds a checksum
  for every artifact.
- **Narrowest scope.** A dependency is declared in the one module that uses it and in the narrowest configuration:
  `testImplementation` for test libraries, `implementation` and not `api` unless a type is part of the module's public
  surface, `compileOnly` for annotation-only libraries. This keeps the module requirements small, stops a library
  leaking into modules downstream and keeps the packaged runtime small. Nothing goes into the shared build config "for
  convenience".
- **No vulnerability scan.** An OWASP dependency check was tried and dropped. Its database sync took more than 30
  minutes on each CI run, and BookLoom is a single-user offline app. Known-bad versions are raised with `constraints {}`
  as above.

To **add a dependency**:

1. Check that its licence passes the [licence gate](#licence-gate).
2. Add it to `gradle/libs.versions.toml` with an exact version. Add a `constraints {}` entry if it arrives through
   another library and must be raised.
3. Declare it in the one module that needs it, at the narrowest scope.
4. Regenerate the lockfiles and commit them. An `:app` dependency leaves no lockfile diff by design, so check its
   version in the catalog.

Before step 1, ask whether the JDK or a library already in the build can do the job, and whether the candidate is still
maintained.

---

## Licence gate

BookLoom is under the MIT licence (the `LICENSE` file in the repository root). That is only true if everything that
reaches a user is permissive, so the build checks it.

- **The rule.** Allowed are Apache-2.0, MIT and the BSD family. GPL, LGPL, AGPL and SSPL are banned. A few named
  exceptions are limited to one dependency each: Logback (EPL-1.0), ICU4J (ICU licence), JDOM2 (JDOM licence), the
  JavaFX runtime (GPL with Classpath Exception, the terms of the JDK itself) and `aopalliance` (public domain). Each
  exception and the reason for it is in [`config/license/README.md`](../../config/license/README.md).
- **How it is checked.** `./gradlew checkLicense` uses the `com.github.jk1.dependency-license-report` plugin and the
  allowlist `config/license/allowed-licenses.json`. It fails the build on any dependency whose licence is not on the
  list. CI runs it in the `static` job.
- **What it reads.** Only the `runtimeClasspath` of the eight subprojects, which is what ships in the app. Build tools
  and test libraries are outside it. This is why Checkstyle and SpotBugs (LGPL) and JUnit (EPL-2.0) do not need
  allowlist entries. The rule bans licences in code that reaches users, not in tools a developer runs.
- **Notices.** The same task writes `THIRD-PARTY-NOTICES`, a text list of every bundled dependency and its licence,
  and an HTML inventory, into `build/reports/dependency-license/`. They are generated and not committed, so they
  always match the real dependency graph.
- **If a runtime dependency fails the gate,** replace the dependency. Do not widen the allowlist.

---

## Git hooks

Hooks use Lefthook and do nothing until installed once per clone:

```bash
brew install lefthook gitleaks      # or scoop install … on Windows
lefthook install                    # writes .git/hooks
lefthook validate                   # optional: does lefthook.yml parse
```

| Stage | Runs |
|---|---|
| `pre-commit` | `spotlessApply` on staged Java files (and stages the result), `gitleaks` on the staged diff, a 4 MB file-size guard (`BOOKLOOM_MAX_FILE_SIZE_KB` changes the limit) |
| `commit-msg` | Conventional Commits check |
| `pre-push` | `.lefthook/pre-push/quality-gate.sh`, the full gate, and `agent-config-sync.sh`, which runs `scripts/sync-agent-files.py --check` |

Pre-push runs `./gradlew clean build check spotlessCheck`. CI's pull-request jobs together run exactly the same tasks,
split over parallel jobs. A green push therefore means green pull-request jobs, except for what only CI can run: the
licence check, the Linux runner's fonts and the packaging jobs. The escape hatches (`git push --no-verify`,
`LEFTHOOK=0`) exist. Use them as a decision, never as a habit. Agents may not use them.

**OpenSpec agent files** are the `openspec-*` skills in `.agents/skills/` and the `/opsx:*` commands in
`.claude/commands/opsx/`. The OpenSpec command line generates them, so never edit them by hand. Claude and Codex share
one copy of each skill: Codex reads `.agents/skills/` directly, and Claude reads it through the `.claude/skills`
symlink.

```bash
OPENSPEC_TELEMETRY=0 openspec config profile core           # once per machine: propose, explore, apply, update, sync, archive
OPENSPEC_TELEMETRY=0 openspec update                        # after upgrading the CLI: npm install -g @fission-ai/openspec@latest
OPENSPEC_TELEMETRY=0 openspec init --tools claude,codex     # first set-up; codex comes last so its rendering is the one kept
```

---

## Continuous integration

CI has four workflow files in `.github/workflows/`. The full description, with commands and timings, is in
[ci-and-hooks.md](../project/ci-and-hooks.md).

| Workflow | Starts on | What it does |
|---|---|---|
| `build.yml` | a push to any branch | compiles the application and the tests, unless a pull request already covers the commit; runs no test |
| `verify.yml` | a pull request to `master` | four parallel jobs: `static` (the gate without the tests and the coverage check, the agent-file check, the script tests, the licence check), `test-core`, `test-ui` and `package` (five packaging jobs with a launch smoke); the job `verified` is the required check |
| `package.yml` | called by `verify.yml` and `release.yml` | the five packaging jobs, written once |
| `release.yml` | a tag `vX.Y.Z`, `vX.Y.Z-alpha<n>`, `-beta<n>` or `-RC<n>` on `master` | builds the five archives and publishes them with `SHA256SUMS`; runs no test and starts no image |

The `static` job will also run `python3 scripts/check-docs.py`, which checks the documents (see
[scripts.md](../project/scripts.md#documents)).

A direct commit to `master` is compiled, not tested. The Gradle build cache is on in CI only, through `--build-cache`.
Tests are never cached ([testing.md](testing.md#parallelism-and-caches)). For packaging see
[Packaging](getting-started.md#packaging) and [release-and-packaging.md](../project/release-and-packaging.md).
