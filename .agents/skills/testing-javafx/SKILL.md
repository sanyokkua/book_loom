---
name: testing-javafx
description: >-
  Use when writing tests for BookLoom — choosing the test tier (unit, persistence,
  provider-WireMock both dialects, golden round-trip, pipeline e2e, UI widget/screen/state,
  UI-matches-mockup conformance, i18n, smoke, and the local-only liveLocal / promptEval /
  visual / corpus / soak tagged sets), using JUnit 5
  + AssertJ, WireMock for the LLM HTTP seam, TestFX on JavaFX 26's built-in headless platform for UI, the
  test-naming convention, coverage targets, and running `./gradlew test`. Covers what to test where and keeping the offline
  invariant.
allowed-tools: Read, Write, Bash, Glob, Grep
---

# Testing (JavaFX + core)

Tests prove requirements and hold the architecture invariants. Every requirement in an
OpenSpec change's `specs/**/spec.md` has a passing test whose name and one-line comment say
what it proves; the test was observed red before the implementation (ADR-0032).

## When to use

- Writing unit, integration, UI, or ArchUnit tests for a change's requirements.
- Mocking the LLM HTTP seam with WireMock.
- Writing a headless TestFX control-state or screenshot assertion.
- Running `./gradlew test` and the whole-project gate.

## When NOT to use

- Do NOT hit a real network or a real model in the automated suite — the LLM seam is WireMock only
  (`.claude/rules/testing.md`) and the offline invariant holds (`.claude/rules/offline-and-privacy.md`). The
  one exception is the local-only tagged sets, which are env-gated, manual, and excluded from CI/`check`.
- Do NOT use Testcontainers — SQLite is embedded; use a temp DB file or `:memory:`.
- Do NOT put JavaFX/TestFX in a core-module test — only `:ui` (and `:app`) touch FX.
- Do NOT assert on private internals when the requirement is a public contract (P3) —
  assert the `Result` envelope and `ErrorCode`.
- Do NOT mock the boundary a test exists to prove; mock only I/O and non-determinism. Do NOT
  add `// Covers: FR-*` or `Proves:` markers — both are retired (ADR-0032).

## Test tiers

| Tier | Scope | Tools |
|---|---|---|
| Unit | one class, ports faked | JUnit 5, AssertJ, hand-written fakes (Mockito is bundled and unused by policy; see `.claude/rules/testing.md`) |
| Persistence integration | repository ports + in-memory adapters (ADR-0034) and SQLite adapters (ADR-0043); real DB with the schema applied | JUnit 5, temp SQLite / `:memory:` |
| Provider integration | provider + HTTP, both dialects | JUnit 5, WireMock (LLM) |
| Pipeline e2e | small whole book through the engine | JUnit 5, stub/WireMock provider |
| ArchUnit | module boundaries, FX-free core, ports-not-concretes, cycles | ArchUnit (`archTest` source set) |
| Golden | per-format document round-trip canonical equality (DD-43; TXT exact bytes) | JUnit 5 over fixtures |
| UI widget | one control's state + bindings | TestFX, built-in headless platform |
| UI screen/state | each screen's enumerated states/dialogs | TestFX, built-in headless platform |
| UI conformance | matches the mockup: structure, palette tokens, coverage checklist (P6) | TestFX, built-in headless platform |
| i18n | EN default + UK bundle completeness, locale selection, planned DB switch | JUnit 5 over resource bundles |
| Smoke | app boots (injector + two-phase init, temp SQLite with the schema applied); jpackage image launches | JUnit 5 (boot), packaging matrix |
| Live-local (`liveLocal`) | real prompt/request/response vs real servers | JUnit 5, real Ollama + LM Studio (env-gated, NOT CI) |
| Prompt eval (`promptEval`) | production prompt builder vs real local model | JUnit 5, real local model (env-gated, NOT CI) |
| Visual (`visual`) | pinned-env snapshot + tolerant diff of key screens × themes | TestFX snapshot (nightly/on-demand, NOT the merge gate) |

Full taxonomy and CI-vs-local split: `docs/spec_baseline/specification/04_Build_and_Release/06_TESTING_STRATEGY.md`.

## Workflow

1. **Pick the tier from the scenario pattern.** P1 Given/When/Then and P2 state transition ->
   unit/integration; P3 contract -> assert the `Result`/`ErrorCode` shape; P4 rendering ->
   TestFX control-state; P5 guard/negative -> pair with an `EC-` id; P6 visual reference ->
   TestFX screenshot matching the mockup screen/state/theme.
2. **Name the test and say what it proves.** `method_state_expected`, plus — when the name is
   not enough — one plain-language comment line above the method:
   `// IF the placeholder multiset of the target differs from the source, THEN the chunk`
   `// fails as a validation error with no repair attempt.` One outcome per test. Write it
   first and see it fail.
3. **Unit test against real collaborators.** Inject real `:api` implementations or hand-written
   fakes via constructor; assert with AssertJ. ViewModels are unit-testable without a scene graph (they hold no FX nodes).
4. **Mock the LLM with WireMock — BOTH dialects.** Stub the OpenAI-compatible endpoints
   (`/v1/chat/completions`, `/v1/models`) AND the Ollama-native endpoints (`/api/chat`,
   `/api/tags`, `/api/show`) to exercise: request shape per dialect (nullable-param omission,
   `num_ctx` on the Ollama `options` block, the reasoning field per the model profile); response handling
   (`<think>`-stripping and code-fence/preamble sanitization, tolerant parse with unknown
   fields ignored + missing defaulted, the single repair retry, the plain-text fallback);
   the three-stage verification; discovery fallback to manual model-ID entry; retry on typed
   retryable errors (`timeout`/`rateLimited`/`unreachable`/`upstream`), Retry-After handling,
   per-attempt timeout, and each HTTP -> `ErrorCode` mapping. This is the ONLY network seam in
   the automated suite.
5. **Test persistence against the repository contract.** Today, persistence integration means
   the abstract `RepositoryContractTest` (and its siblings,
   `modules/persistence/src/test/java/ua/bookloom/persistence/contract/`) exercised against the
   in-memory adapters (`ua.bookloom.persistence.memory`, ADR-0034) and SQLite adapters (ADR-0043).
   A temp SQLite file or `:memory:` with the schema applied (no migrations before the first
   release), asserting settings KV round-trips including the `ui.language` key and the
   per-project provider/model snapshot. No Testcontainers.
6. **Test documents with golden fixtures.** Parse -> reassemble without changing target
   text -> assert **canonical equality** with the fixture (DD-43): compare canonicalized
   forms — re-parse-equal / canonical-XML equal; EPUB by decompressed canonical content +
   preserved entry order + mimetype-first/STORED, unchanged binaries by decompressed bytes;
   **TXT exact bytes** — minus intentional language metadata. Never raw-byte-diff the
   structured formats.
7. **Drive a pipeline e2e.** Run a small whole book through `:pipeline` against a
   deterministic stub/WireMock provider; assert the accepted/flagged outcome distribution
   (both branches exercised deterministically), a flagged residual reaching Review,
   checkpoint/resume restoring mid-run state (re-entering at the **first PENDING** segment;
   FLAGGED is terminal-for-run), and same-original-format export, canonical-equal.
8. **Test UI headless — widget, screen/state, and conformance.** TestFX on the built-in headless platform.
   - **Widget:** assert one control's state and its viewmodel binding (P4); assert long work
     marshals state via the mirror's `Platform.runLater` wrapping.
   - **Screen/state:** drive the viewmodel/navigator into each enumerated state from
     `01_Product/08_UI_SCREENS_AND_STATES.md` (Import ×4, Translating ×3, Projects/Review
     populated-vs-empty, each dialog in the modal host) and assert the expected controls,
     banners, and empty states.
   - **Conformance (P6):** back a **screen/state coverage checklist** (one entry per screen +
     enumerated state/dialog/toast/banner/empty-state) with a proving test each, plus a
     **mockup-vs-checklist diff meta-test** (a surface in the mockup but not the checklist
     fails, and vice versa). Use **structural** look-ups (control present, mapped JavaFX
     type) with "**wired**" asserted **behaviourally**, not by inspecting bindings:
     property → node (drive the viewmodel property / `publish*` and assert the node
     updates) and node → command (fire the control with TestFX and assert the viewmodel
     command/port was invoked via a hand-written recording fake, e.g.
     `modules/ui/src/test/java/ua/bookloom/ui/state/RecordingJob.java`). Add
     **looked-up-colour** assertions that
     `.root` tokens resolve to the full token catalogue (`09_THEMING.md#token-catalog`:
     Charcoal `#3a4a52`, Slate `#b2babd`, Sand Dollar `#e7d6c0`, Cognac `#a58075`
     + desaturated status colours, per-role light AND dark values) in both value blocks.
     Prefer structural + palette-token assertions over pixel diffing (pixel snapshots live
     in the non-CI `visual` set). Accessibility checks (contrast, keyboard reach, names,
     target size) are **advisory/best-effort — never a merge gate**
     (`03_NonFunctional/04_ACCESSIBILITY.md`).
9. **Test i18n (ICU-aware, DD-48).** Assert `messages_en` (default) and `messages_uk` have
   identical key sets with no missing keys; ICU MessageFormat patterns are valid and UK
   plural keys cover **one/few/many/other**; every key referenced via the typed message-key
   registry is defined (and no dead keys); first-start OS-locale selection through the
   **injectable `Locale` provider** (Ukrainian OS -> `uk`, else English). These are hard gates
   today; the Settings -> Appearance switch persisting to a `ui.language` KV key is planned,
   not yet built — there is no settings store today.
10. **Smoke the boot + package.** A boot test builds the injector, runs two-phase init, and
    reaches ready headlessly — against a temp SQLite file with the schema applied (ADR-0043); the jpackage-image launch check runs in the
    packaging matrix (`03_PACKAGING_JPACKAGE.md#verification`).
11. **Add `liveLocal` per provider feature (NOT CI).** For any client/prompt/response-handling
    change, add a `liveLocal`-tagged test against a real local Ollama + LM Studio; env-gate it
    (`assumeTrue` / `@EnabledIfEnvironmentVariable` on e.g. `BOOKLOOM_LIVE_OLLAMA_URL`,
    `BOOKLOOM_LIVE_LMSTUDIO_URL`) so it skips when unconfigured. Wire it via JUnit tags: the
    default `Test` task excludes the five local-only tags (`liveLocal`, `promptEval`, `visual`, `corpus`,
    `soak`; `modules/build-logic/src/main/kotlin/bookloom.test-conventions.gradle.kts`); a separate task per tag
    (`./gradlew liveLocal` etc.) `includeTags(...)` its own tag and is NOT in `check`. Prompt evals
    (`promptEval`) run the production prompt builder against a real local model; no embedding model is involved.
12. **Guard boundaries with ArchUnit:** `fx-free-core`, `dependency-direction`,
    `ports-not-concretes`, `no-http-in-core-except-llm`, `no-sql-in-core-except-persistence`,
    `api-is-framework-free`, `records-first`, `bootstrap-no-static-logger`,
    `no-inline-style-in-ui`. A failing
    ArchUnit test fails the build.
13. **Run the gate.** `./gradlew test` green, then the whole-project clean gate
    `./gradlew clean build check spotlessCheck` with no pre-existing-failure exemption, then
    run the app and exercise the change by hand.

## TestFX headless setup

- UI tests only touch FX in `:ui` (and `:app`); core-module tests stay FX-free.
- Headless (no display server) is JavaFX 26's built-in glass platform, not Monocle (which has no build past
  21.0.2 — ADR-0019): `-Dglass.platform=Headless -Dprism.order=sw -Djava.awt.headless=true`, set by
  `bookloom.test-conventions` on every `Test` task so CI and local runs match. Do not set `testfx.headless`;
  it makes TestFX try to install Monocle.
- Start the FX toolkit once per suite (a TestFX `ApplicationTest` or a shared `@BeforeAll`
  toolkit init); construct controllers through the Guice controller factory so viewmodels/
  ports are injected as in production.
- **Widget** tests mount one control/component; **screen/state** tests load a full screen and
  drive it into each enumerated state; **conformance** tests look up controls by id/type and
  read `.root` looked-up colours for the palette-token assertions. Marshal any off-thread state
  through the mirror's `Platform.runLater` wrapping and pump the FX queue before asserting.

## Coverage targets

- JaCoCo branch ~80% on core modules (`:api`, `:util`, `:document`, `:llm`, `:pipeline`,
  `:persistence`). `:ui` is excluded from the coverage threshold (covered behaviourally by the
  TestFX widget/screen/conformance tests). The `liveLocal` set is excluded from coverage.
- Optional PIT mutation testing on `:document` / `:pipeline`.

## Running

- `./gradlew test` — full automated suite including headless TestFX (CI runs the same);
  excludes the five local-only tags (`liveLocal`, `promptEval`, `visual`, `corpus`, `soak`).
- pre-push runs the full mechanical gate (`./gradlew clean build check spotlessCheck`),
  identical to CI's quality job — not a faster subset (`lefthook.yml`).
- `./gradlew liveLocal` — the local-only live-provider set against a real Ollama + LM Studio;
  env-gated, skips when unconfigured, NOT part of `check`/CI.

## Reference index

- In-repo authorities: `docs/spec_baseline/specification/04_Build_and_Release/06_TESTING_STRATEGY.md` (the
  full test taxonomy + CI-vs-local split), `docs/spec_baseline/specification/04_Build_and_Release/02_QUALITY_GATES.md`,
  `docs/spec_baseline/specification/01_Product/08_UI_SCREENS_AND_STATES.md` (screens/states/dialogs for the
  conformance checklist), `docs/spec_baseline/specification/02_Architecture/04_LLM_INTEGRATION.md` (both client
  dialects + response handling), `docs/spec_baseline/specification/02_Architecture/02_MODULES_AND_LAYERING.md`
  (ArchUnit rules), `docs/spec_baseline/specification/02_Architecture/09_ERROR_HANDLING.md`.

## Mandatory validation checklist

- [ ] Every requirement has a passing test whose name and comment say what it proves, and
      that test was red before the implementation.
- [ ] Every edge case the change touches has a test.
- [ ] The correct tier is used for each scenario pattern (P1..P6).
- [ ] LLM interactions follow `.claude/rules/testing.md` (WireMock, both dialects); no real network in the
      automated suite.
- [ ] Persistence uses the repository contract tests over the in-memory adapters (ADR-0034)
      and the SQLite adapters (ADR-0043, temp file / `:memory:` with the schema applied; Flyway
      only from the first release); no Testcontainers.
- [ ] Document golden round-trip (per format, canonical-equal; TXT exact bytes) and a
      pipeline e2e (accepted/flagged + first-PENDING resume + same-format export) exist.
- [ ] Core-module tests are FX-free; UI widget, screen/state, and mockup-conformance tests are
      TestFX headless, with palette-token/looked-up-colour and coverage-checklist
      assertions.
- [ ] i18n: `messages_en` + `messages_uk` key sets identical, OS-locale first-start selection;
      the `ui.language` DB switch is planned, not yet built.
- [ ] Smoke: app boots (injector + two-phase init, temp SQLite with the schema applied) and jpackage image
      launches headlessly.
- [ ] Local-only tagged tests (if added) are env-gated, skip when
      unconfigured, and excluded from `check`/CI; a11y checks are advisory, not gating.
- [ ] ArchUnit boundary tests are green.
- [ ] JaCoCo branch ~80% on core met; `:ui` and `liveLocal` excluded.
- [ ] `./gradlew test` green and `./gradlew clean build check spotlessCheck` green
      project-wide, with no pre-existing-failure exemption.

## Gotchas

- A test that passed on its first run proved nothing: observe it red first.
- Headless UI tests need `-Dglass.platform=Headless -Dprism.order=sw -Djava.awt.headless=true`, which
  `bookloom.test-conventions` sets on every `Test` task; a hand-rolled test task without them wants a display.
- Assert typed errors by `ErrorCode`, not by message text — messages are not contract.
- Retry tests must assert NON-retryable codes (`auth`, `modelNotFound`, `contextWindow`,
  `validation`, `emptyCompletion`) are NOT retried, and retryable ones are.
- The round-trip golden asserts CANONICAL equality, not bytes (DD-43): entity/quote/
  whitespace normalization by jsoup/CommonMark/zip is allowed, but any structural, ID,
  encoding, or text drift fails. Only TXT is compared byte-for-byte.
