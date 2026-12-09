# Fold ledger of `docs/spec_baseline` (task 11.5, design D38)

One row for each of the 118 paths of `fold-manifest.txt` (the tree before any file moved). Verdicts: `moved`, `folded`, `covered`, `dropped`; a `folded` row lists the headings of the source whose still-true text its target lacks, each with a `[ ]` box that task 11.6 (ADR and DD rows) or 11.7 (the others) ticks when the text is written. Behaviour requirements are never folded: they live in `openspec/specs/`.
Set check, from this folder, must print nothing: `comm -3 <(sed -n 's/^| `\([^`]*\)`.*/\1/p' fold-ledger.md | sort) <(sort fold-manifest.txt)`.
Facts listed under "Headings to fold" were checked against the code on 2026-12-09; a heading marked "check" needs one more look at the named class when it is written.

| Path | Verdict | Target or reason | Headings to fold |
|---|---|---|---|
| `docs/spec_baseline/adr/ADR-0001-language-and-ui-toolkit.md` | folded | `docs/architecture/decisions.md#adr-0001` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0002-build-tool-gradle.md` | folded | `docs/architecture/decisions.md#adr-0002` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0003-document-skeleton-segment-model.md` | folded | `docs/architecture/decisions.md#adr-0003` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0004-formats-scope-epub-fb2-md-txt.md` | folded | `docs/architecture/decisions.md#adr-0004` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0005-provider-abstraction.md` | folded | `docs/architecture/decisions.md#adr-0005` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0006-credentials-as-reference.md` | folded | `docs/architecture/decisions.md#adr-0006` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0007-automatic-first-tiered-pipeline.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0008-inference-concurrency-gate.md` | folded | `docs/architecture/decisions.md#adr-0008` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0009-persistence-sqlite.md` | folded | `docs/architecture/decisions.md#adr-0009` | [ ] decision, reason, falsifier; merge ADR-0043 |
| `docs/spec_baseline/adr/ADR-0010-offline-network-policy.md` | folded | `docs/architecture/decisions.md#adr-0010` | [ ] decision, reason, falsifier; merge ADR-0044 and ADR-0047 |
| `docs/spec_baseline/adr/ADR-0011-app-icon-and-branding.md` | folded | `docs/architecture/decisions.md#adr-0011` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0012-per-project-provider-model-binding.md` | folded | `docs/architecture/decisions.md#adr-0012` | [ ] decision, reason, falsifier; merge ADR-0046 |
| `docs/spec_baseline/adr/ADR-0013-response-handling-contract.md` | folded | `docs/architecture/decisions.md#adr-0013` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0014-lombok-hybrid.md` | folded | `docs/architecture/decisions.md#adr-0014` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0015-app-environment-and-paths.md` | folded | `docs/architecture/decisions.md#adr-0015` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0016-openspec-delivery-tracking.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0017-infrastructure-first-delivery-order.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0018-requirement-id-canonical-form.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0019-javafx-26-for-built-in-headless-testing.md` | folded | `docs/architecture/decisions.md#adr-0019` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0020-public-domain-license-exception-for-aopalliance.md` | folded | `docs/architecture/decisions.md#adr-0020` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0021-modules-under-a-single-parent-directory.md` | folded | `docs/architecture/decisions.md#adr-0021` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0022-busy-error-code-covers-the-single-instance-lock.md` | folded | `docs/architecture/decisions.md#adr-0022` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0023-backend-complete-milestone-and-backlog-interstitials.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0024-lombok-private-noargs-constructor.md` | folded | `docs/architecture/decisions.md#adr-0024` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0025-reassembly-replaces-run-inner-content.md` | folded | `docs/architecture/decisions.md#adr-0025` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0026-drm-adjudication-by-encrypted-resource.md` | folded | `docs/architecture/decisions.md#adr-0026` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0027-structural-block-segmentation.md` | folded | `docs/architecture/decisions.md#adr-0027` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0028-xhtml-self-closed-raw-text-repair.md` | folded | `docs/architecture/decisions.md#adr-0028` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0029-transcode-to-utf8-on-unrepresentable-target-text.md` | folded | `docs/architecture/decisions.md#adr-0029` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0030-synthesize-a-missing-epub-mimetype-entry-on-write.md` | folded | `docs/architecture/decisions.md#adr-0030` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0031-masked-text-is-character-data.md` | folded | `docs/architecture/decisions.md#adr-0031` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0032-tests-are-the-evidence.md` | folded | `docs/architecture/decisions.md#adr-0032` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0033-bound-chat-model-and-pausable-translation-job.md` | folded | `docs/architecture/decisions.md#adr-0033` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0034-storage-ports-with-in-memory-adapters.md` | folded | `docs/architecture/decisions.md#adr-0034` | [ ] decision, reason, falsifier; merge ADR-0043 |
| `docs/spec_baseline/adr/ADR-0035-export-is-a-separate-action.md` | folded | `docs/architecture/decisions.md#adr-0035` | [ ] decision, reason, falsifier; merge ADR-0046 |
| `docs/spec_baseline/adr/ADR-0036-review-modes-pause-the-run.md` | folded | `docs/architecture/decisions.md#adr-0036` | [ ] decision, reason, falsifier; merge ADR-0045 |
| `docs/spec_baseline/adr/ADR-0037-language-evidence-from-metadata-only.md` | folded | `docs/architecture/decisions.md#adr-0037` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0038-judge-a-chunk-translate-a-segment.md` | folded | `docs/architecture/decisions.md#retired-decisions` | [ ] row: what it said, what replaced it |
| `docs/spec_baseline/adr/ADR-0039-import-refusal-kind-is-data.md` | folded | `docs/architecture/decisions.md#adr-0039` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0040-placeholder-pairs-keep-their-order.md` | folded | `docs/architecture/decisions.md#adr-0040` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0041-translatable-attribute-values.md` | folded | `docs/architecture/decisions.md#adr-0041` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0042-auto-source-language.md` | folded | `docs/architecture/decisions.md#adr-0042` | [ ] decision, reason, falsifier |
| `docs/spec_baseline/adr/ADR-0043-state-in-sqlite-as-json-documents.md` | folded | `docs/architecture/decisions.md#adr-0043` | [ ] short section linking ADR-0009 and ADR-0034 |
| `docs/spec_baseline/adr/ADR-0044-look-for-a-local-ai-program-at-first-launch.md` | folded | `docs/architecture/decisions.md#adr-0044` | [ ] short section linking ADR-0010 |
| `docs/spec_baseline/adr/ADR-0045-review-is-a-dialog-and-the-review-mode-a-setting.md` | folded | `docs/architecture/decisions.md#adr-0045` | [ ] short section linking ADR-0036 |
| `docs/spec_baseline/adr/ADR-0046-three-stages-one-repair-never-worse.md` | folded | `docs/architecture/decisions.md#adr-0046` | [ ] short section linking ADR-0012 and ADR-0035 |
| `docs/spec_baseline/adr/ADR-0047-server-engines-and-model-profiles.md` | folded | `docs/architecture/decisions.md#adr-0047` | [ ] short section linking ADR-0010 |
| `docs/spec_baseline/adr/README.md` | dropped | Index and process text of the ADR folder; `decisions.md` is the index now. | |
| `docs/spec_baseline/adr/template.md` | dropped | The ADR template; new decisions are sections of `decisions.md` (D39). | |
| `docs/spec_baseline/implementation_plan/01_MODULE_INVENTORY.md` | covered | `docs/project/repository-map.md#modules` and `docs/architecture/overview.md#module-layering` already hold the module and package map, layers, ports and Guice modules. Not carried over: the `:persistence` `ua.bookloom.persistence.lock` package (it does not exist in the code), the citation rules for changes. | |
| `docs/spec_baseline/implementation_plan/04_ADR_FORMAT.md` | dropped | ADR file format; no ADR files remain (D38, D39). | |
| `docs/spec_baseline/implementation_plan/07_ROADMAP.md` | dropped | Delivery history, not a fact about the code. | |
| `docs/spec_baseline/implementation_plan/CHANGE_BACKLOG.md` | folded | `docs/known-limits.md#document-engine` | [ ] open rows D4, D6, D9, D11, D13, D15, D16, D18, each in plain words: what happens, where, what would fix it (D20 to D25 are already on the page) |
| `docs/spec_baseline/implementation_plan/notes-corpus-verification.md` | moved | `docs/evaluation/corpus-verification.md` (task 11.8) | |
| `docs/spec_baseline/specification/00_Foundation/01_VISION_AND_SCOPE.md` | dropped | Vision is the root `README.md` and `docs/architecture/overview.md#what-bookloom-is`. | |
| `docs/spec_baseline/specification/00_Foundation/02_GLOSSARY.md` | dropped | Terms are defined where they are used in `docs/architecture/` and `docs/pipeline/`; requirement ids are labels (D38). | |
| `docs/spec_baseline/specification/00_Foundation/03_PERSONAS_AND_USECASES.md` | dropped | Planning text; the behaviour is in `openspec/specs/`. | |
| `docs/spec_baseline/specification/00_Foundation/04_DESIGN_DECISIONS.md` | folded | `docs/architecture/decisions.md#design-decisions-dd` | [ ] table of every DD id: id, one line, where it is described now (every `DD-NN` cited under `modules/` needs a row) |
| `docs/spec_baseline/specification/00_Foundation/05_SPEC_INDEX.md` | dropped | Index of the retired tree. | |
| `docs/spec_baseline/specification/00_Foundation/06_IMPLEMENTATION_STAGES.md` | dropped | Delivery history. | |
| `docs/spec_baseline/specification/01_Product/01_FUNCTIONAL_REQUIREMENTS.md` | covered | `openspec/specs/` (the capability specs carry each requirement and its `Source` line). | |
| `docs/spec_baseline/specification/01_Product/02_TRANSLATION_WORKFLOW.md` | covered | `docs/pipeline/translation-pipeline.md#the-flow-at-a-glance` and `openspec/specs/translation-pipeline/spec.md`. | |
| `docs/spec_baseline/specification/01_Product/03_DOCUMENT_FORMATS.md` | covered | `docs/architecture/document-engine.md#formats` (per-format table, what may change, masking, charset) and `openspec/specs/document-round-trip/spec.md`. | |
| `docs/spec_baseline/specification/01_Product/04_LLM_PROVIDERS_AND_MODELS.md` | covered | `docs/pipeline/llm-providers.md` (clients and engines, model profiles, discovery, credentials, network rules) and `openspec/specs/llm-provider/spec.md`. | |
| `docs/spec_baseline/specification/01_Product/05_TRANSLATION_ALGORITHM.md` | covered | `docs/pipeline/translation-pipeline.md`, `docs/pipeline/quality-gates.md`, `docs/pipeline/context-glossary-memory.md`. | |
| `docs/spec_baseline/specification/01_Product/06_REVIEW_AND_EDITING.md` | covered | `openspec/specs/review-queue/spec.md` and `docs/pipeline/translation-pipeline.md#review-modes-and-the-review-desk`. | |
| `docs/spec_baseline/specification/01_Product/07_SETTINGS.md` | covered | `openspec/specs/settings/spec.md`. | |
| `docs/spec_baseline/specification/01_Product/08_UI_SCREENS_AND_STATES.md` | covered | `openspec/specs/app-shell/spec.md` and `docs/architecture/ui.md#screens`. | |
| `docs/spec_baseline/specification/01_Product/09_THEMING.md` | covered | `openspec/specs/theming/spec.md` and `docs/architecture/ui.md#theming`. | |
| `docs/spec_baseline/specification/01_Product/10_I18N_AND_ACCESSIBILITY.md` | covered | `openspec/specs/localization/spec.md` and `docs/architecture/ui.md#internationalisation`. | |
| `docs/spec_baseline/specification/01_Product/11_NOTIFICATIONS_AND_ERRORS.md` | covered | `openspec/specs/notifications/spec.md` and `docs/architecture/ui.md#error-presentation`. | |
| `docs/spec_baseline/specification/01_Product/12_PROMPT_CATALOG.md` | dropped | The prompt files under `modules/pipeline/src/main/resources/ua/bookloom/pipeline/prompt/` are the truth; a copy would drift. | |
| `docs/spec_baseline/specification/02_Architecture/01_SYSTEM_ARCHITECTURE.md` | covered | `docs/architecture/overview.md#goals-and-constraints` and `#data-flow-import-to-export`. | |
| `docs/spec_baseline/specification/02_Architecture/02_MODULES_AND_LAYERING.md` | covered | `docs/architecture/overview.md#module-layering`, `#ports-and-who-implements-them` and `#archunit-rules`. | |
| `docs/spec_baseline/specification/02_Architecture/03_DOCUMENT_MODEL.md` | covered | `docs/architecture/document-engine.md#the-round-trip`, `#masking`, `#the-placeholder-gate`. | |
| `docs/spec_baseline/specification/02_Architecture/04_LLM_INTEGRATION.md` | covered | `docs/pipeline/llm-providers.md` (port, engines, reply pipeline, errors and retries, inference gate in `overview.md#threading`). | |
| `docs/spec_baseline/specification/02_Architecture/05_PIPELINE_ENGINE.md` | covered | `docs/pipeline/translation-pipeline.md`, `docs/pipeline/quality-gates.md`, `docs/pipeline/context-glossary-memory.md`. | |
| `docs/spec_baseline/specification/02_Architecture/06_DATA_MODEL_SQLITE.md` | dropped | The schema file `modules/persistence/src/main/resources/db/schema.sql` is the truth (D38); persistence in short is in `docs/architecture/overview.md#persistence`. | |
| `docs/spec_baseline/specification/02_Architecture/07_UI_ARCHITECTURE_JAVAFX.md` | covered | `docs/architecture/ui.md` (state mirror, theming, i18n, error presentation, tests). | |
| `docs/spec_baseline/specification/02_Architecture/08_THREADING_CONCURRENCY.md` | covered | `docs/architecture/overview.md#threading` and `.claude/rules/threading-concurrency.md`. | |
| `docs/spec_baseline/specification/02_Architecture/09_ERROR_HANDLING.md` | covered | `docs/architecture/overview.md#error-envelope` and `docs/architecture/ui.md#error-presentation`. | |
| `docs/spec_baseline/specification/02_Architecture/10_DI_AND_LIFECYCLE.md` | folded | `docs/architecture/overview.md#startup-and-the-composition-root` | [ ] eager-singletons (the settings service exists in phase 1 but stored values are readable only after phase 2; restart is a hand-off through `PendingRestart`); [ ] graceful-shutdown (`stop()` calls `AppLifecycle.close`; check the cancel, flush and executor steps in `AppLifecycle.close` before writing them) |
| `docs/spec_baseline/specification/02_Architecture/11_APP_ENVIRONMENT_AND_PATHS.md` | folded | `docs/architecture/overview.md#startup-and-the-composition-root` | [ ] 4. Resolution mechanism (a pure resolver in `:util` with injected `getEnv`/`getProperty` seams; `BOOKLOOM_DATA_DIR` must be absolute and non-blank); [ ] 6. Single-instance lock and atomic writes (temp file in the same directory, then `ATOMIC_MOVE` with replace, as `FileWrites` and `Publication` do). Per-OS folders are already in `docs/development/running.md`. |
| `docs/spec_baseline/specification/03_NonFunctional/01_QUALITY_ATTRIBUTES.md` | dropped | Priorities and conflict rules; behaviour is in `openspec/specs/`, limits in `docs/known-limits.md`. | |
| `docs/spec_baseline/specification/03_NonFunctional/02_PERFORMANCE.md` | dropped | Targets not measured by any gate; measured figures are in `docs/evaluation/`. | |
| `docs/spec_baseline/specification/03_NonFunctional/03_PRIVACY_AND_OFFLINE.md` | covered | `.claude/rules/offline-and-privacy.md`, `docs/architecture/overview.md#offline-and-privacy`, `docs/pipeline/llm-providers.md#network-rules-and-the-first-launch-listing`. | |
| `docs/spec_baseline/specification/03_NonFunctional/04_ACCESSIBILITY.md` | folded | `docs/architecture/ui.md#accessibility-and-affordances` | [ ] keyboard-and-focus (the ring and Tab rules are behaviour in `openspec/specs/`; fold only that `FocusTraversalTest` walks every workflow screen, after checking the test); contrast and motion are already under `#theming` |
| `docs/spec_baseline/specification/03_NonFunctional/05_RELIABILITY_AND_RESUME.md` | covered | `openspec/specs/resume/spec.md` and `docs/architecture/overview.md#threading` (resume row). | |
| `docs/spec_baseline/specification/04_Build_and_Release/01_BUILD_AND_TOOLING.md` | covered | `docs/development/getting-started.md#build-config` (catalog, constraints, locks, convention plugins). | |
| `docs/spec_baseline/specification/04_Build_and_Release/02_QUALITY_GATES.md` | covered | `docs/development/quality-and-ci.md#quality-gate` and `docs/project/ci-and-hooks.md`. | |
| `docs/spec_baseline/specification/04_Build_and_Release/03_PACKAGING_JPACKAGE.md` | covered | `docs/project/release-and-packaging.md` (jlink image, no cross-compile, unsigned archives, launch smoke). | |
| `docs/spec_baseline/specification/04_Build_and_Release/04_CI_CD.md` | dropped | Replaced by the four workflows of D30, described in `docs/project/ci-and-hooks.md`. | |
| `docs/spec_baseline/specification/04_Build_and_Release/05_ICON_AND_BRANDING.md` | folded | `docs/project/release-and-packaging.md#icons` | [ ] 3. Processing contract (what `process_icon.py` does); [ ] 4. Single master, per-OS derivation (`generate_platform_icons.py` writes the sizes, the `.icns` and the `.ico`); [ ] 5. jpackage integration (`bookloom-512.png` for Linux, `ICON_DIR` in `scripts/jpackage-common.sh`); [ ] never hand-edit generated files; the window icon is `WindowIcons` (D36), not the text of section 6 |
| `docs/spec_baseline/specification/04_Build_and_Release/06_TESTING_STRATEGY.md` | covered | `docs/development/testing.md`, `docs/project/verification.md`, `docs/evaluation/eval-suites.md`. The "ui-matches-mockup-conformance" section is stale (D37) and is not carried over. | |
| `docs/spec_baseline/specification/05_Dependencies/01_DEPENDENCIES.md` | dropped | `gradle/libs.versions.toml` is the inventory. | |
| `docs/spec_baseline/specification/05_Dependencies/02_DEPENDENCY_POLICY.md` | folded | `docs/development/quality-and-ci.md#dependency-policy` | [ ] exact-versions (no ranges; versions only in the catalog); [ ] narrowest-scope (declare in the one module, narrowest configuration); [ ] adding-a-dependency (licence gate, catalog pin plus `constraints {}`, owning module, regenerated lock). Not folded: renovate (no configuration in the repository); the dropped vulnerability scan is already in `docs/project/ci-and-hooks.md#licence-and-secret-checks`. |
| `docs/spec_baseline/specification/05_Dependencies/03_LICENSING.md` | folded | `docs/development/quality-and-ci.md#licence-gate` | [ ] app-license (MIT, `LICENSE`); [ ] permissive-only-gate (Apache-2.0, MIT, BSD; GPL, LGPL, AGPL, SSPL banned; the named exceptions are in `config/license/README.md`); [ ] build-tool-exception (the gate reads only `runtimeClasspath`); [ ] notices (`THIRD-PARTY-NOTICES` from `checkLicense`) |
| `docs/spec_baseline/specification/IMPLEMENTED_REQUIREMENTS.md` | dropped | `openspec/specs/` is the ledger of what is built. | |
| `docs/spec_baseline/specification/INDEX.md` | dropped | Index of the retired tree. | |
| `docs/spec_baseline/specification/assets/icon/BookLoom-source.png` | moved | `modules/app/src/packaging/icon/BookLoom-source.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/README.md` | moved | `modules/app/src/packaging/icon/README.md` (D36) | |
| `docs/spec_baseline/specification/assets/icon/appicon.png` | moved | `modules/app/src/packaging/icon/appicon.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/BookLoom.png` | dropped | Byte-identical to the 512 px file (same SHA-1); deleted in task 11.2. | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/128x128/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-128.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/16x16/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-16.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/256x256/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-256.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/32x32/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-32.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/48x48/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-48.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/512x512/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-512.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/linux/hicolor/64x64/apps/bookloom.png` | moved | `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-64.png` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/macos/BookLoom.icns` | moved | `modules/app/src/packaging/icon/BookLoom.icns` (D36) | |
| `docs/spec_baseline/specification/assets/icon/dist/windows/BookLoom.ico` | moved | `modules/app/src/packaging/icon/BookLoom.ico` (D36) | |
| `docs/spec_baseline/specification/assets/icon/generate_platform_icons.py` | moved | `modules/app/src/packaging/icon/generate_platform_icons.py` (D36) | |
| `docs/spec_baseline/specification/assets/icon/process_icon.py` | moved | `modules/app/src/packaging/icon/process_icon.py` (D36) | |
| `docs/spec_baseline/specification/diagrams/chunk-translate-loop.mermaid` | dropped | Every node is in the "Per-chunk loop in code" and "Acceptance, the one repair and the never-worse gate" blocks of `docs/pipeline/translation-pipeline.md` (memory reuse, batch ids and per-segment re-ask, checks with levels, one repair, never-worse, flag or accept, save). No stage is missing. | |
| `docs/spec_baseline/specification/diagrams/pipeline.mermaid` | dropped | The stages are in the "flow at a glance" block of `docs/pipeline/translation-pipeline.md`; open, structure, put back and repackage are `docs/architecture/overview.md#data-flow-import-to-export`. No stage is missing. | |
| `docs/spec_baseline/specification/mockups/README.md` | dropped | Deleted in task 11.4 (D37): its screen text is the requirements of `openspec/specs/`. | |
| `docs/spec_baseline/specification/mockups/ui-mockup.html` | moved | `modules/ui/src/test/mockup/ui-mockup.html` (D37) | |
