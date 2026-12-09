# Testing

*How to run the tests: tags and local-only sets, conventions, the soak run, test speed and the focused loop. For contributors.*

## Testing

| Command | Runs |
|---|---|
| `./gradlew test` | every test except the five local-only tags (`liveLocal`, `promptEval`, `visual`, `corpus`, `soak`) |
| `./gradlew :document:test` | one module |
| `./gradlew :document:test --tests 'ua.bookloom.document.mask.*'` | one package or class (a pattern) |
| `./gradlew :document:test --tests '*Fb2WriterTest.write_lineFeedSource_keepsBareLineFeeds'` | one method |
| `./gradlew :app:archTest` | the ten ArchUnit rules (`check` runs them too) |
| `./gradlew :ui:fastTest` | one module's tests without the `slow` end-to-end classes (not part of `check`) |
| `scripts/test-focused.sh` | the inner loop: format and test what the working tree changed ([below](#test-speed-and-the-focused-loop)) |
| `python3 scripts/slowest-tests.py [module...]` | where the last run's test time went, from the XML reports |
| `python3 -I scripts/model-knowledge-check.py <research-data-dir>` | the bundled quant and language knowledge against the research CSVs (no network; exit 1 with the differing rows) |

**Headless UI.** `bookloom.test-conventions` gives every `Test` task `-Dglass.platform=Headless -Dprism.order=sw
-Djava.awt.headless=true`. This is JavaFX 26's built-in headless platform, not Monocle. No display server is needed.

**Parallel forks.** A module's `test` and `fastTest` spread their classes over `min(4, cores / 2)` JVMs. Use
`-Pbookloom.forks=N` to change it (`1` is a serial run). A test therefore shares no file, port or log with another
class outside its own `@TempDir`. WireMock takes a free port, and the test log is one file per fork. `liveLocal`,
`promptEval`, `visual`, `corpus` and `archTest` use one JVM.

**`slow` and `fastTest`.** `@Tag("slow")` marks the heavy end-to-end classes: a whole book through the engine
(`WholeBookPipelineEndToEndTest`, `TranslationEngineEndToEndTest`) and the three-mode workspace run
(`TranslationWorkspaceEndToEndTest`). Give it to any class that takes more than about 30 s in one fork. `test`, `check`,
pre-push and CI run these classes. `fastTest` leaves them out.

### Local-only sets

Each tag has a Gradle task with the same name. None is part of `check` or CI. A task with no matching test is green
(`failOnNoDiscoveredTests = false`).

```bash
BOOKLOOM_CORPUS_DIR=/path/to/books ./gradlew :document:corpus      # the sweep over the owner's books (never up to date)
BOOKLOOM_CORPUS_REPORT_DIR=/path ...                                 # optional: where the JSONL/TSV report lands
BOOKLOOM_LIVE_OLLAMA_URL=http://localhost:11434 \
  BOOKLOOM_LIVE_OLLAMA_MODEL=<model-id> ./gradlew :llm:liveLocal :app:liveLocal
BOOKLOOM_LIVE_LMSTUDIO_URL=http://localhost:1234/v1 \
  BOOKLOOM_LIVE_LMSTUDIO_MODEL=<model-id> ./gradlew :llm:liveLocal :app:liveLocal
./gradlew :pipeline:soak                                              # a night's run under faults, ~2.5 min
BOOKLOOM_EVAL_OLLAMA_URL=http://localhost:11434 \
  BOOKLOOM_EVAL_MODEL=gemma4:e4b-nvfp4 ./gradlew :pipeline:promptEval    # prompts on a real model (never up to date)
./gradlew visual                                                      # local-only set when its tests exist
```

The `liveLocal` provider tests use the variables `BOOKLOOM_LIVE_OLLAMA_URL`, `BOOKLOOM_LIVE_OLLAMA_MODEL`,
`BOOKLOOM_LIVE_LMSTUDIO_URL` and `BOOKLOOM_LIVE_LMSTUDIO_MODEL`. If a URL is not set, that provider's cases are
skipped. They are excluded from `check` and CI. Without `BOOKLOOM_CORPUS_DIR` the corpus test skips through a JUnit
assumption. A directory that is set but missing is a hard failure.

### The soak run

`@Tag("soak")` (`WholeBookSoakTest`) replays an overnight run in about a minute per book. A generated Markdown book and
a generated TXT book of 3,700 paragraphs each (`SoakBooks`: chapter headings, recurring names, emphasis and links,
paragraphs with only numbers or symbols, a few huge paragraphs) go through the real `TranslationJobImpl`, the export and
a re-open. The model is `FaultyModel`: the pseudo model behind a seeded fault injector. It produces:

- timeouts, a call that hangs until the stall watchdog ends it, bursts of 5xx, an unreachable server, one 25-minute
  outage, an unloaded model, empty replies;
- dropped, doubled or garbled `⟦gN⟧` tokens and stray brackets, refusals, a bad Proofread reply, a step that throws.

The clock is scripted, so every recovery wait and watchdog limit passes at once. The test asserts that:

- the run completes with no segment pending, and every fault class shows up as its pause, stall or flag;
- the export re-opens with every segment;
- the retained heap stays under 400 MB and grows by less than 16 KB per segment, the live threads return to the
  baseline plus 2, and the run takes under 5 minutes;
- no `ERROR` line or stack trace appears that no injected fault explains;
- the fixture book in all four formats passes `scripts/validate-translated-book.py --lang none` (FB2's `<code>` is
  treated as prose and translated, which the validator accepts for FB2).

The task logs at `INFO`. Each run's numbers are one `soak …` line in `modules/pipeline/build/test-logs/`.

The same harness runs the four fixture formats in the normal check as `FixtureBookSoakTest` (`slow`, under a second
each). `TranslatingScreenSoakTest` (`slow`) feeds 3,700 decisions and 20,000 log lines through the real run session and
the Translating screen.

### Conventions

The full rules are in `.claude/rules/testing.md`.

- A test is named `method_state_expected`, for example `translateChunk_tagMismatch_returnsValidationError`. When the
  name is not enough, one plain-language comment line above it says what it proves. There are no requirement-id markers
  and no coverage script (ADR-0032). The test is the evidence.
- Write the acceptance test first and see it fail before the code exists.
- Mock only I/O and non-determinism, never the boundary the test exists to prove. The repository does not use Mockito.
  Document tests run on real bytes in `@TempDir`. The model seam is WireMock at the HTTP level, for both the
  OpenAI-compatible and the Ollama-native dialect.
- No `if`, `for` or `while` in a test body. Use `@ParameterizedTest`. Never recompute the expected value with the
  production algorithm.
- A `:ui` test that shows a stage extends `FxTestBase`, not TestFX's `ApplicationTest`. It has the same lifecycle but
  waits for the FX thread and two real pulses instead of sleeping ([below](#test-speed-and-the-focused-loop)).

---

## Test speed and the focused loop

The cadence:

- **While coding:** `scripts/test-focused.sh`.
- **Once before each commit:** the changed module's full `check`, with `scripts/test-focused.sh --full-module`.
- **At the end of a feature or a group of steps:** the whole check, `./gradlew clean build check spotlessCheck`.

Pre-push runs the whole check on every push. CI's pull-request jobs together run exactly its tasks
([the one rule](../project/ci-and-hooks.md#the-one-rule)).

`scripts/test-focused.sh [options] [module...]` does this:

1. It reads `git diff --name-only HEAD` plus untracked files.
2. It formats the changed modules (`spotlessApply`).
3. In each changed module it runs the test classes the diff points at: a changed `*Test.java`, or `<Name>*Test` beside
   a changed `<Name>.java`. If some change maps to no test, it runs the module's `fastTest`.
4. It runs `fastTest` in every module that depends on a changed one (`api` and `util`, then `document`, `llm` and
   `persistence`, then `pipeline`, then `ui`, then `app`).

A change under `modules/build-logic`, `gradle/` or a root build script counts as every module. The script prints the
failed tests and the last 40 lines. The whole output is in `build/test-focused.log`.

| Option | Effect |
|---|---|
| `module...` | test these modules instead of the ones the diff names |
| `--tests <pattern>` | only this Gradle test pattern in the changed modules (repeatable) |
| `--fast` | `fastTest` for the changed modules instead of the classes the diff points at |
| `--full-module` | `check` (every test including `slow`, plus lint) for the changed modules |
| `--no-dependents` | skip the dependent modules |
| `--base <ref>` | diff against `<ref>` instead of `HEAD` |
| `--dry-run` | print the Gradle command only |
| `--lines <n>` | lines of output shown at the end (default 40) |

**Why `:ui` tests are fast.** TestFX's `ApplicationTest` ends each setup and cleanup step with `waitForFxEvents()`,
which means round trips to the FX thread with a 10 ms sleep after each. `FxRobot.interact` sleeps the same way after
every action. Over thousands of tests that adds up to minutes. `FxTestBase` keeps the lifecycle and `interact`, but
waits for the FX thread, the events it queued and two real pulses instead. `interactAtTestFxPace` keeps TestFX's own
timing for the one test that measures the speed of a hand's mouse wheel (`SmoothScrollTest`). Direct
`waitForFxEvents()` calls in test bodies still sleep. Replacing them is the next step if `:ui` gets slow again. The
conformance suites also reuse a shown screen across consecutive cases that only read it.

**Isolation under forks.** An "unreachable provider" test points at `ClosedPorts.endpoint(...)` (port 1, below every
temporary port range). It does not bind and release a port, which another fork's WireMock could take in between. The
test log is one file per fork. Two `:llm` WireMock tests (`GatedChatModelTest`, `OpenAiCompatibleClientProbeTest`) have
each failed once in about fifteen full runs, because a reply came from something other than their own server. This
only happens under load. Rerun the class.

`SmoothScrollTest` stays slow on purpose, because it measures a real wheel glide over animation time. If a class takes
much longer than before, run `python3 scripts/slowest-tests.py` before anything else.

---

## Parallelism and caches

Two switches stay off on purpose.

- `org.gradle.parallel` (modules side by side) was tried. The check then failed now and then with a
  `NoClassDefFoundError` from palantir-java-format in some modules' `spotlessJavaCheck`. Spotless shares cached
  formatter class loaders across modules and closes them from `clean`. The gain was seconds, not minutes, next to the
  forks.
- The configuration cache stays off for the same kind of reason (almost no gain on a fresh runner).

The Gradle build cache is on in CI only, through `--build-cache` on the CI command lines (there is no
`gradle.properties`). Locally it does nothing. Its folder is `.gradle/build-cache`, set in `settings.gradle.kts`.

**Tests are never cached.** `bookloom.test-conventions` marks every `Test` task with `outputs.doNotCacheIf`, so a test
result is never stored in or loaded from the build cache, and every pull-request commit runs every test on its fresh
runner. The reason is that the platform font, which the fit tests measure with, is an input Gradle does not see. This
does not touch Gradle's normal up-to-date check: a second local `:ui:test` with unchanged inputs and outputs still on
disk reports `UP-TO-DATE`. Compile and analysis outputs can be reused. See [Caching](../project/ci-and-hooks.md#caching).
