# Getting started

*How to set up a machine, build and run BookLoom, give it a provider key, and package, clean and fix problems. For new contributors.*

## Prerequisites

**JDK 25, installed by you.** The build asks for a language version, not a vendor, and has no toolchain download
repository, so Gradle cannot fetch a JDK for you.

| OS | Install |
|---|---|
| macOS | `brew install --cask temurin@25`, or `sdk install java 25-tem` (SDKMAN) |
| Linux | `sdk install java 25-tem`, or your distribution's Temurin package |
| Windows | `winget install EclipseAdoptium.Temurin.25.JDK`, or <https://adoptium.net> |

```bash
./gradlew -q javaToolchains    # what Gradle can see; this is the check that counts, `java -version` is not
export JAVA_HOME=$(/usr/libexec/java_home -v 25)   # macOS with several JDKs: pick 25 for the wrapper (any vendor)
```

**Gradle** comes from the committed wrapper (9.6.1, with a pinned checksum). Always use `./gradlew`, never a system
`gradle`. On Windows use `gradlew.bat` from `cmd` or PowerShell, or `./gradlew` from Git Bash.

**Windows also needs a POSIX shell and Python 3.** The git hooks run with `runner: sh`, the packaging and smoke scripts
are bash, and `scripts/sync-agent-files.py` is Python. Install Git Bash (it comes with Git for Windows) or WSL. Line
endings are handled by `.gitattributes`. Do not change `core.autocrlf` to get around a formatting failure.

**Git hooks, once per clone.** Agents never bypass them (`AGENTS.md`).

```bash
brew install lefthook gitleaks    # Windows: scoop install lefthook gitleaks
lefthook install                  # writes .git/hooks; nothing runs until this is done
```

Optional:

| Tool | Needed for | Install |
|---|---|---|
| Liberica 25 "Full" (`jdk+fx`) | packaging on **Windows** only. A plain JDK there lacks the JavaFX jmods that `jpackage` needs. Never use it on macOS or Linux, where the module-path image refuses a JavaFX-linked `java.base`. | <https://bell-sw.com/pages/downloads/> |

There is no `gradle.properties`. One you add is not ignored by git. `org.gradle.parallel` and the configuration cache
stay off on purpose, and the build cache is on in CI only, through `--build-cache`. Tests are never cached
([why](testing.md#parallelism-and-caches)).

---

## Quick start

```bash
git clone <repo-url> && cd book_loom
./gradlew build          # compile, lint, test
./gradlew :app:run       # opens the BookLoom window (1024x700, minimum 960x640)
```

The full check is what pre-push runs, and what CI's pull-request jobs together run task for task:

```bash
./gradlew clean build check spotlessCheck
```

It takes about 20 minutes from clean on the owner's machine (17m 45s to 20m 17s measured). While coding, use the
focused loop instead ([Test speed and the focused loop](testing.md#test-speed-and-the-focused-loop)). Note your own
baseline. A run much longer than it is probably hung.

---

## Provider keys

Step-by-step commands for each operating system are in [provider-keys.md](provider-keys.md).

A provider that needs a key (LM Studio with a key, OpenAI, a company gateway) never holds the key in BookLoom. In
Settings › Providers, the **Key variable** field takes the **name** of an environment variable, for example `LMS_KEY`.
Only that name is saved (`ProviderConfig.credentialRef` in `:api`). The form refuses a key typed where the name
belongs. A custom header whose value looks like a credential must be written as `${env:NAME}`.

When a request is sent, `RequestHeaders` in `:llm` turns the name into its value and puts it in the sign-in header
(`Authorization: Bearer <key>`, or the header you name for the API-key type). If the variable is not set, the call is
refused with a `missingCredential` error instead of being sent unsigned. The value is never logged, stored or shown.

BookLoom looks variables up in one place (`ua.bookloom.app.SystemEnvironmentVariables`). It reads its own process
environment first, then the operating system's store of your user variables. It reads again at call time (answers are
cached for two seconds), so a variable set while BookLoom runs is seen without a restart. The form shows the variable
as "set" once it can be read.

An app opened from the Dock, the Start menu, a file manager or an IDE does **not** see `export` lines in `~/.zshrc` or
`~/.bashrc`. Set the variable where the app looks:

| OS | Where | Set it with |
|---|---|---|
| macOS | the login session (`launchctl getenv`) | `launchctl setenv LMS_KEY <key>`; to survive a reboot, a LaunchAgent that runs the same command at load |
| Windows | your user variables (the registry user and machine environment) | `setx LMS_KEY <key>`, or System Properties › Advanced › Environment Variables |
| Linux | `~/.config/environment.d/*.conf` or `/etc/environment` | a `LMS_KEY=<key>` line, then log in again |

`:app:run` and `:app:translate` use the same lookup, so a Gradle daemon started before you exported a key still finds
it through the OS store.

---

## Layout and modules

```
AGENTS.md              operating manual for agents and contributors
docs/                  all documentation; start at docs/README.md
  development/         this guide (getting started, running, testing, quality and CI)
  architecture/        how the app is built
  evaluation/          eval suites and measured results
openspec/              changes/<name>/ = a unit of work; specs/ = what is built; changes/archive/ = history
modules/               all code (see below)
scripts/               packaging, launch smoke, evaluation, fixtures, agent-file sync, document check
config/                Checkstyle, SpotBugs, the licence allowlist
tooling/hooks/         helpers the git hooks call
.lefthook/pre-push/    the pre-push scripts
```

Gradle project names are `:api` to `:app`, even though the directories sit under `modules/` (ADR-0021).

| Module | Directory | Holds |
|---|---|---|
| `:api` | `modules/api` | `Result`, `AppError`, `ErrorCode`, `SafeDetails`, the document model (including book inspection), and the interfaces for the document engine, the chat model, the translation engine, projects and storage (`ua.bookloom.api.llm`, `.pipeline`, `.project`, `.persistence`) |
| `:util` | `modules/util` | per-OS paths, the dev/prod environment, hashing, the language catalogue (`util.lang`) |
| `:document` | `modules/document` | EPUB, FB2, Markdown and TXT: parse, mask, unmask, write back, close; book inspection, sentence splitting, auxiliary text units; the placeholder check (the multiset, and the order and nesting of paired placeholders, ADR-0040) |
| `:llm` | `modules/llm` | the `pseudo` model, the Ollama-native and OpenAI-compatible clients (retry, single-flight gate, three-stage verification), detected server engines, per-model profiles, model discovery |
| `:pipeline` | `modules/pipeline` | the translation engine, the pausable job (pause, resume and cancel also abort a model request in flight), checked export, prompt templates, chunking, the stored-project service, deterministic checks, the one repair, the Proofread stage, the context builder and translation memory |
| `:persistence` | `modules/persistence` | in-memory adapters for every `:api` storage interface (command line and tests, ADR-0034) and SQLite + JDBI adapters for the window (`bookloom.db`, ADR-0043; Flyway only from the first release); `RepositoryContractTest` runs against both |
| `:ui` | `modules/ui` | the shell, the workflow screens (Import, Book Brief, Names & style, Translating, Export), Projects and Settings, the state mirror and view models, the `en` and `uk` bundles, the theme |
| `:app` | `modules/app` | launcher, logging bootstrap, single-instance lock, the Guice composition root, the command-line translator, the `archTest` suite |
| `build-logic` | `modules/build-logic` | the five convention plugins; an **included build**, not a subproject |

Dependencies point downward only: `:app` and `:ui` use `:pipeline`, which uses `:document`, `:llm` and `:persistence`,
which use `:util`, which uses `:api`. Only `:ui` and `:app` may see JavaFX. ArchUnit enforces this
([Testing](testing.md#testing)).

---

## Build configuration

**Toolchain.** `bookloom.java-conventions` sets `languageVersion = 25`. The JVM that runs Gradle (from `JAVA_HOME` or
`PATH`) and the JDK that compiles BookLoom (found by version) are chosen separately, so `java -version` does not tell
you whether the build works. With no JDK 25 found, configuration succeeds and the first `compileJava` fails
([Troubleshooting](#troubleshooting)).

**Version catalog.** Every library version lives in `gradle/libs.versions.toml`, pinned exactly. No build script has an
inline `group:artifact:version`. A catalog entry that nothing uses does nothing: a transitive version is raised only by
a matching `constraints {}` block in `bookloom.java-conventions` (Guava is the example). The rules are in
[Dependency policy](quality-and-ci.md#dependency-policy). JavaFX is 26.0.2, the first release with a built-in headless
platform (ADR-0019).

**Dependency locking.** Strict mode is opted into with `-PstrictLocks`. The included build has its own lock state.

```bash
./gradlew -PstrictLocks verifyLocks                          # the check: resolve everything, write nothing
./gradlew -p modules/build-logic -PstrictLocks verifyLocks   # the included build
./gradlew resolveAndLockAll --write-locks                    # regenerate after a catalog change
./gradlew -p modules/build-logic resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 resolveAndLockAll --write-locks help   # regenerate gradle/verification-metadata.xml after a dependency change; the JavaFX jars of the other platforms (linux, linux-aarch64, win, mac) are added by hand from Maven Central, because only the host platform resolves
# The build-script classpath resolves differently per host (plugin-portal .module/.pom files a macOS cache never fetched), so after a
# regeneration also run it once on Linux against an EMPTY Gradle cache and keep the additions (same bytes from both repositories):
#   docker run --rm -v "$PWD":/src:ro -v <fresh-volume>:/root/.gradle -v "$PWD/.temporary_context/vout":/out bookloom-ci-ui bash -ec \
#     'rsync -a --exclude build --exclude .git --exclude .temporary_context /src/ /w/; cd /w; ./gradlew --no-daemon --write-verification-metadata sha256 help :ui:compileTestJava :app:compileTestJava; cp gradle/verification-metadata.xml /out/'
# then copy the file back; `scripts/ci-linux-ui.sh` with a fresh cache proves it.
```

`:app` and `:ui` produce **no lockfile diff** by design. `bookloom.javafx-conventions` turns locking off on their
compile and runtime classpaths, because a lock entry cannot record which per-OS JavaFX classifier was used. Check a new
`:app` dependency in the catalog, not in the lockfile.

**Convention plugins** (`modules/build-logic/src/main/kotlin/`):

| Plugin | Applied to | Sets |
|---|---|---|
| `bookloom.java-conventions` | all 8 | JDK 25 toolchain, `--release 25`, `-Werror` and `-Xlint:all` (minus a few exceptions), Lombok as the only annotation processor, Error Prone and NullAway, Checkstyle, SpotBugs and FindSecBugs, dependency locking, version constraints, `resolveAndLockAll` and `verifyLocks` |
| `bookloom.spotless-conventions` | all 8 | Palantir Java Format, 120 columns |
| `bookloom.test-conventions` | all 8 | JUnit 5, AssertJ, WireMock and TestFX on the test classpath, headless system properties, parallel test forks, `fastTest` (everything except `slow`), the five local-only tasks `liveLocal`, `promptEval`, `visual`, `corpus` and `soak`; no `Test` task is ever build-cached |
| `bookloom.coverage-conventions` | the six modules without JavaFX | JaCoCo branch coverage of at least 0.80 ([Coverage](quality-and-ci.md#coverage)) |
| `bookloom.javafx-conventions` | `:ui`, `:app` | JavaFX 26 with per-OS classifiers, `--enable-native-access` on test tasks, the lock exception |

The root build adds one thing: the licence check, `checkLicense` ([Licence gate](quality-and-ci.md#licence-gate)).

---

## IDE (IntelliJ IDEA)

Open the repository root and let IDEA import the Gradle build with the wrapper. Create a **Gradle** run configuration
(not an Application one) with the task `:app:run`. It runs the same `JavaExec` as the command line. To debug, run
`./gradlew :app:run --debug-jvm` and attach a **Remote JVM Debug** configuration to `localhost:5005`. The socket
listens on `127.0.0.1` only. An Application configuration may start `:app` on the module path, so prefer the Gradle
one.

If the Build panel reports `Could not resolve org.jetbrains.kotlin:kotlin-stdlib` on
`:build-logic:generateExternalPluginSpecBuilders` while `./gradlew` builds fine, IntelliJ is using a different,
locally installed Gradle than the wrapper. Switch it back to the Gradle Wrapper (Settings → Build, Execution,
Deployment → Build Tools → Gradle → Distribution).

---

## Packaging

Stage the input first, on every OS:

```bash
./gradlew :app:collectDist    # -> modules/app/build/dist/libs/app.jar + the runtime classpath jars
```

The scripts need `modules/app/build/dist/libs/app.jar` to exist. They run the plain `jpackage` command and start the app
from the module path, with `--java-options "-Dbookloom.env=prod"` and a small jlink runtime made by the script that holds
only JDK modules (jlink cannot link automatic modules, so the other jars stay on the module path). The Windows `.bat`
still starts on the classpath. `APP_VERSION` overrides the Gradle version (default `dev`). jpackage's own
`--app-version` becomes a numeric placeholder, and a version whose first number is `0` is refused. There is no
cross-compilation: build each image on its own OS. Each script ends with one portable archive and builds no installer.

| OS | Command | Needs | Produces in `build/package/` |
|---|---|---|---|
| macOS | `./scripts/package-macos.sh` | a JDK 25 with `jpackage` | `BookLoom.app`, `BookLoom-<version>-macos-<aarch64\|x86_64>.tar.gz` |
| Linux | `./scripts/package-linux.sh` | a plain JDK 25 (Temurin) with `jpackage` | `BookLoom/`, `BookLoom-<version>-linux-<aarch64\|x86_64>.tar.gz` |
| Windows | `scripts\package-windows.bat` | Liberica 25 Full (`jdk+fx`) | `BookLoom\BookLoom.exe` and `BookLoom-<version>-windows-x86_64.zip` |

**Launch smoke** (macOS and Linux only):

```bash
./scripts/launch-smoke.sh [path/to/image]     # SMOKE_TIMEOUT_SECONDS=90 by default
```

It starts the packaged image with a throwaway `BOOKLOOM_DATA_DIR` and `-J-Dbookloom.smoke.resolveAll=true`. It then
expects four lines in `<dataDir>/logs/bookloom.log`: the three startup lines from [Running](running.md#running) and
`resolve-all passed: views=<n> ports=<m>`. With that property the image builds its injector in Guice's production
stage. Once the window is shown, it loads every screen and resolves every interface in `ua.bookloom.api`. A
`resolve-all FAILED` line names the failure and ends the smoke at once.

The image runs on the **module path**, where `module-info` is enforced, so a missing `requires`, `exports` or `opens`
stops the start. The smoke also catches a resource left out of the image, a Guice binding that cannot be built in the
production stage, and a screen whose FXML or controller cannot load. `ResolveAllTest` in `:app` runs the same step in
the test JVM. On Linux the packaged app starts the real GTK toolkit, so a display is needed (CI starts Xvfb first).
The icons `jpackage` reads are committed. How to regenerate them is in
[Icons](../project/release-and-packaging.md#icons).

---

## Cleanup

```bash
./gradlew clean                          # build/ at the root and modules/*/build (reports included)
./gradlew -p modules/build-logic clean   # the included build; the root clean does not reach it
rm -rf .gradle .kotlin                   # Gradle's project cache; safe, costs one re-configure
```

To start the app with fresh state, delete the data and log folders listed in [Running](running.md#running). On macOS
that is `~/Library/Application Support/BookLoom-Dev` and `~/Library/Logs/BookLoom-Dev`. The corpus report folder is
whatever `BOOKLOOM_CORPUS_REPORT_DIR` pointed at, or a `bookloom-corpus-report-*` temp folder.

---

## Troubleshooting

**`Cannot find a Java installation … matching {languageVersion=25}`.** No JDK 25 can be found and Gradle cannot
download one. Install one ([Prerequisites](#prerequisites)) and confirm with `./gradlew -q javaToolchains`.

**`:app:run` seems to hang, then exits 0 after five minutes.** Another instance holds `bookloom.lock`, often a
forgotten IDE launch. The second launch shows a "BookLoom is already running" window and waits up to 300 s for it to be
closed, then exits 0. Close it, or find the first instance (`jps -l`) and its lock file in the data folder.

**A catalog pin changes nothing.** Only a `constraints {}` entry in `bookloom.java-conventions` makes a transitive
version apply. Run `grep -rn 'libs\.<alias>' --include='*.kts' .`. No hit means the pin does nothing.

**`:app` shows no lockfile diff after adding a dependency.** That is correct ([Build configuration](#build-configuration)).
Check the catalog.

**A full check takes much longer than your baseline.** Treat it as hung: stop it and find out why. Never run two at
once. They fight over the same daemon and output folders.

**A UI test wants a real display.** A hand-written `Test` task skipped `bookloom.test-conventions`. Let the convention
configure it. Do not add Monocle.

**`jpackage is not on PATH`, or it fails on missing JavaFX jmods.** You have a JRE instead of a JDK, or a plain JDK on
Windows. Install Liberica 25 Full there ([Prerequisites](#prerequisites)). Never copy jmods by hand.

**Packaging fails with `Specified icon file … does not exist`.** The committed icons are missing from your checkout.
Regenerate them ([Icons](../project/release-and-packaging.md#icons)).

**`scripts/*.sh` or the hooks do not run on Windows.** Run them from Git Bash or WSL, with Python 3 installed.
