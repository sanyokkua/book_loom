# Verification

*How BookLoom is checked, what counts as done, and how to read a red check. For contributors.*

The rules are in [`AGENTS.md`](../../AGENTS.md) and `.claude/rules/testing.md`. The commands and tags are in
[development/testing.md](../development/testing.md). The CI side is in [ci-and-hooks.md](ci-and-hooks.md).

## Kinds of test

All tests use JUnit 5 and AssertJ, with real collaborators or hand-written fakes. Mockito is on the classpath and is
not used. Test names follow `method_state_expected`. A test method has no `if`, `for` or `while`; use parameterised
tests. A test proves our code, not Ollama or LM Studio.

| Kind | What it proves | Where | In `check` and CI |
|---|---|---|---|
| Unit | the logic of one class | `modules/*/src/test` | yes |
| Persistence contract | one abstract `RepositoryContractTest` runs against the in-memory adapters and the SQLite adapters (a real temp file, schema applied) | `modules/persistence/src/test/java/ua/bookloom/persistence/{contract,memory,sqlite}/` | yes |
| Provider tests at the HTTP seam | request shaping, response parsing, retry, `Retry-After`, and the mapping of HTTP errors to `ErrorCode`, for both the OpenAI-compatible (`/v1/*`) and the Ollama-native (`/api/*`) dialect, using WireMock. Engine detection runs on recorded reply bodies in `modules/llm/src/test/resources/ua/bookloom/llm/engine/`, including look-alike servers | `modules/llm/src/test`, plus WireMock tests in `:pipeline` | yes |
| Document golden round trip | a no-op reassembly equals the source, compared in canonical form (re-parsed or canonical XML; EPUB entry order with `mimetype` first and stored; TXT exact bytes), per format. Unmask and the placeholder check are covered too | `modules/document/src/test/java/ua/bookloom/document/golden/` and the unmask tests beside it | yes |
| Pipeline end to end | a small whole book through the engine against a stub or WireMock provider: accepted and flagged outcomes, same-format export, restart and continue | `modules/pipeline/src/test` (`WholeBookPipelineEndToEndTest`, `TranslationEngineEndToEndTest`, `RestartContinueE2eTest`, `OneRepairE2eTest`), `modules/app/src/test` (`AllCallsEndToEndTest`) | yes; the heavy ones are tagged `slow` |
| UI widget and screen/state | control state and every listed screen state, run with TestFX on JavaFX 26's built-in headless platform (`glass.platform=Headless`, ADR-0019). "Wired" is checked by behaviour: drive the view model and check the node, fire the control and check the command through a recording fake | `modules/ui/src/test` | yes |
| Screen conformance | structure and theme-token checks per screen, and a checklist of screens and states | `ScreenConformanceTest`, `ScreenConformanceCoverageTest` and the `*ConformanceCases` classes in `modules/ui/src/test/java/ua/bookloom/ui/` | yes |
| Layout fit | text fit, measured with the platform font | `LayoutFitTest` and the `*FitTest` classes; run on Ubuntu with `scripts/ci-linux-ui.sh` | yes (and it fails on Ubuntu first) |
| i18n | the English and Ukrainian bundles have identical keys, valid ICU patterns and Ukrainian plural forms; every registered key is defined; the first-launch language choice; the saved language switch | `modules/ui/src/test/java/ua/bookloom/ui/i18n/` | yes |
| Architecture (ArchUnit) | module dependencies, a core free of JavaFX, interfaces and not concrete classes, no HTTP outside `:llm`, no SQL outside `:persistence`, `:api` free of frameworks, records first, no static logger on the bootstrap path, no inline style in `:ui`, export makes no model call | `modules/app/src/archTest/`, task `:app:archTest` | yes (`check` depends on it) |
| Boot smoke | the app boots (injector and two-phase init against a temp SQLite file) | `modules/app/src/test/java/ua/bookloom/app/AppBootSmokeTest.java` | yes |
| Packaged-image smoke | the jpackage image starts on the module path | `scripts/launch-smoke.sh` | in the `package` job of `verify.yml` (pull requests, macOS and Linux), not in `check` and not in a release |
| `slow` | heavy end-to-end classes | everywhere | in `test`, `check` and CI; left out of `fastTest` |

### Local-only sets

Each has a Gradle task with the same name as its tag. None is part of `check` or CI, none counts towards coverage, and
a task with no matching test is green.

| Tag and task | Needs | Use |
|---|---|---|
| `liveLocal` | a real Ollama, LM Studio, llama-server or Unsloth endpoint. Each test reads its URL from `BOOKLOOM_LIVE_*_URL` and skips when it is unset | the engine detection matrix and the real request and response shapes (a wrong engine there proves ADR-0047 wrong) |
| `promptEval` | a served local model | prompt evaluation; see [evaluation/eval-suites.md](../evaluation/eval-suites.md); never up to date |
| `visual` | a pinned rendering environment | snapshot diffs; the task exists, and no class carries the tag yet |
| `corpus` | `BOOKLOOM_CORPUS_DIR` pointing at the owner's books. Unset skips; set but missing fails; never up to date | `./gradlew :document:corpus`, the round-trip sweep over the local books |
| `soak` | nothing external | `./gradlew :pipeline:soak`, a whole generated book under injected faults on a scripted clock |

### Test setup

`bookloom.test-conventions` sets:

- `test` and `fastTest` fork over `min(4, cores / 2)` JVMs (`-Pbookloom.forks=N` changes it);
- headless JavaFX with the software renderer (`prism.order=sw`);
- `bookloom.reduceMotion=true`;
- storage access on the FX thread throws in tests (`bookloom.storage.failOnFxThread`);
- every `Test` task is marked never cacheable, so the CI build cache never serves a test result.

A test shares no file, port or log with another class outside its own `@TempDir`.

## Coverage

JaCoCo branch coverage must be at least 0.80 per module for `:api`, `:util`, `:document`, `:llm`, `:pipeline` and
`:persistence`. `jacocoTestCoverageVerification` is part of `check`. `:ui` and `:app` do not use the coverage plugin and
are covered through behaviour. Reports are in `modules/<m>/build/reports/jacoco/test/html/index.html`. Local-only tags
are left out.

## Definition of Done

From [`AGENTS.md`](../../AGENTS.md#definition-of-done):

1. The check is green **and** the change was exercised in the running app, or by the one test that reproduces what the
   user sees. The evidence is the tail of the check output, not "it passed".
2. The rhythm: while coding run `scripts/test-focused.sh`. Once before each commit run
   `scripts/test-focused.sh --full-module`. At the end of a feature or a group of steps run
   `./gradlew clean build check spotlessCheck`. Pre-push runs the full check on every push, and CI's pull-request jobs
   together run exactly its tasks.
3. A red check anywhere is fixed before the work is called done.
4. After the full check at the end of a piece of work, `./gradlew sonar -PsonarLocal` must show 0 open issues and a
   passing quality gate (opt-in, needs the local server).
5. A run much longer than the last baseline is hung. Stop it and find out why. Never run two full checks at once.
6. Before pushing a change to a screen, dialog or UI word, run `scripts/ci-linux-ui.sh`.

A change is small: a brief, an acceptance test seen failing before the code, then passing, then the app run by hand.
See [ai-agent-setup.md](ai-agent-setup.md#openspec-workflow).

## Headless proof from the command line

`scripts/e2e-fixture.sh <epub|fb2|md|txt|all>` translates the generated fixture book through
`./gradlew :app:translate` exactly as a window run would (brief, names review, outage recovery). Then it runs
`scripts/validate-translated-book.py` on each output and prints one summary line per format. It needs a local model
that is already served, and it makes real model calls. It is the proof tool for a change that touches the pipeline end
to end when no window is available. Details: [development/running.md](../development/running.md). The fixtures are
regenerated with `scripts/make-fixtures.py`, and `validate-translated-book.py --self-test` proves the committed fixtures
match it.

## Reading a red check

Run the failing module on its own first: `./gradlew :<module>:check`, or `scripts/test-focused.sh --tests '<Class>'`.

| Symptom | Where to look |
|---|---|
| Spotless failure | `./gradlew spotlessApply`, then run again |
| Checkstyle, SpotBugs | `modules/<m>/build/reports/checkstyle/` and `.../spotbugs/` (HTML and XML) |
| Compile error from Error Prone, NullAway or `-Xlint ... -Werror` | the javac output names the check. Every package is `@NullMarked` |
| Test failure | `modules/<m>/build/reports/tests/test/index.html` and `build/test-results/`. The console shows the full stack trace for failures only. In CI the same folders are uploaded as `test-core-reports-<run id>` or `test-ui-reports-<run id>` on failure |
| Branch coverage below 0.80 | `./gradlew :<m>:jacocoTestReport`, then open the module's HTML report |
| ArchUnit failure | `./gradlew :app:archTest`. The message names the rule and the class. The rules are in `ArchitectureRules.java` |
| A UI fit test fails only on CI | `scripts/ci-linux-ui.sh`. Fix with `Wrapped.wholeLines`, `USE_PREF_SIZE` or `FlowPane` |
| Lock error | `verifyLocks` failed. Regenerate with `./gradlew resolveAndLockAll --write-locks`. For `modules/build-logic` use `./gradlew -p modules/build-logic resolveAndLockAll --write-locks` |
| A pin in `gradle/libs.versions.toml` seems to do nothing | a pin that no `constraints {}` block or `libs.` accessor uses has no effect |
| A slow or hung run | `python3 scripts/slowest-tests.py` shows where the time went |
| The same cause is red twice | stop and report it (the project rule). Do not retry blindly |
| Licence check failure (CI) | `build/reports/dependency-license/` holds the report. The allowlist is `config/license/allowed-licenses.json`, and the rule behind it is in `config/license/README.md` |
