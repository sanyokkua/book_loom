# BookLoom documentation

*The index of every page under `docs/`, grouped by who reads it: people who use the app, people who want to know how it
works, and people who work on the code.*

BookLoom is a local-first, offline desktop app that translates whole books (EPUB, FB2, Markdown, TXT) with a model that
runs on your computer, or with any OpenAI-compatible endpoint. The project overview is the root
[`README.md`](../README.md). The operating manual for contributors and agents is [`AGENTS.md`](../AGENTS.md).

## Using the app

| Page | Covers |
|---|---|
| [guide/using-bookloom.md](guide/using-bookloom.md) | a walk through the window, from an empty Projects list to an exported book |
| [guide/settings.md](guide/settings.md) | every setting on the six Settings tabs, its default and what it changes, and the environment variables |
| [guide/how-translation-works.md](guide/how-translation-works.md) | what happens between Start and the exported file: the stages, the quality levels, the checks, the review desk, where your text goes |
| [known-limits.md](known-limits.md) | what BookLoom does not do well yet, or does not do on purpose |

## How it works

### Architecture

| Page | Covers |
|---|---|
| [architecture/overview.md](architecture/overview.md) | the eight modules, layering, startup, data flow from import to export, errors, threading, persistence, logging, offline rules |
| [architecture/document-engine.md](architecture/document-engine.md) | opening a book, masking inline markup, the round trip, formats, character encodings, what is never changed |
| [architecture/ui.md](architecture/ui.md) | the JavaFX window: screens, the state mirror and the FX thread rule, themes, translations of the interface, accessibility |
| [architecture/decisions.md](architecture/decisions.md) | every decision that would be costly to reverse, with its reason and what would show it wrong |

### Pipeline

| Page | Covers |
|---|---|
| [pipeline/translation-pipeline.md](pipeline/translation-pipeline.md) | the run stages Prepare, Translate and Proofread, the quality levels, review modes, pauses and recovery, export |
| [pipeline/context-glossary-memory.md](pipeline/context-glossary-memory.md) | what a model call sees: the glossary and the names pass, translation memory, narrator and gender, language data, typography |
| [pipeline/llm-providers.md](pipeline/llm-providers.md) | how a call leaves BookLoom and comes back: the two clients, server engines, model profiles, errors and retries, credentials, network rules |
| [pipeline/quality-gates.md](pipeline/quality-gates.md) | every check a reply passes, the never-worse rule, the consistency pass, the final audit, export validation |

### Evaluation

Measurements and how they were taken. These pages keep the history; the pages above describe only what is built.

| Page | Covers |
|---|---|
| [evaluation/README.md](evaluation/README.md) | why measurements live outside the build, the test sets outside `check`, baseline and statistics, a map of this folder |
| [evaluation/eval-suites.md](evaluation/eval-suites.md) | how each prompt-eval suite is run and read |
| [evaluation/panel.md](evaluation/panel.md) | the blind panel: the reader's rubric, how a sheet is read and scored, how to run it |
| [evaluation/corpus-verification.md](evaluation/corpus-verification.md) | the round-trip sweeps over a private book collection and what they found |
| [evaluation/results-finish-release.md](evaluation/results-finish-release.md) | the figures of the release work: baseline, Prepare rules, lean run, name survey, consistency pass, autonomous path, merge at Max |
| [evaluation/results-prompt-rounds.md](evaluation/results-prompt-rounds.md) | the prompt rounds on two local models: baselines, brief prediction, translation rounds, narrator gender, dial budgets |
| [evaluation/results-quality-rounds.md](evaluation/results-quality-rounds.md) | the quality rounds before the redesign: where the time goes, before and after tables, time to first token |
| [evaluation/results-redesign-arms.md](evaluation/results-redesign-arms.md) | the variants measured while the redesign was built |
| [evaluation/results-redesign-closing-run.md](evaluation/results-redesign-closing-run.md) | the closing run of the redesign against the baseline, and the accepted limits |
| [evaluation/results-redesign-status.md](evaluation/results-redesign-status.md) | the final audit, language data and live checks of the redesign |

## Working on the code

### Development

| Page | Covers |
|---|---|
| [development/getting-started.md](development/getting-started.md) | prerequisites, first build, layout, build configuration, IDE, packaging, cleanup, troubleshooting |
| [development/running.md](development/running.md) | running the window and the command line, logs, the headless end-to-end proof, leaving a run overnight |
| [development/testing.md](development/testing.md) | test tags and local-only sets, test speed, the focused loop, parallelism and caches |
| [development/quality-and-ci.md](development/quality-and-ci.md) | coverage, the quality gate, dependency and licence rules, git hooks, continuous integration |
| [development/provider-keys.md](development/provider-keys.md) | giving a provider an API key through an environment variable, without typing or storing it |

### Project

| Page | Covers |
|---|---|
| [project/repository-map.md](project/repository-map.md) | the top-level tree, the modules, where things live, what is git-ignored |
| [project/scripts.md](project/scripts.md) | every script in `scripts/` and `tooling/hooks/`, grouped by job |
| [project/ci-and-hooks.md](project/ci-and-hooks.md) | the four CI workflows, git hooks, the Linux UI check, SonarQube, licence and secret checks, timings |
| [project/verification.md](project/verification.md) | kinds of test, coverage, the Definition of Done, reading a red check |
| [project/release-and-packaging.md](project/release-and-packaging.md) | packaging scripts and outputs, icons, launch smoke tests, releasing |
| [project/ai-agent-setup.md](project/ai-agent-setup.md) | how Claude Code, Codex and other agents read the same rules, and the OpenSpec workflow |

## Specifications and changes

Decisions live in [architecture/decisions.md](architecture/decisions.md), behaviour in
[`openspec/specs/`](../openspec/specs/) and limits in [known-limits.md](known-limits.md). The old specification tree was
removed; it is in git history: `git log --grep "remove the retired specification tree"` finds the commit that
removed it, and the commit before it holds the tree. To follow an old id, see [Retired specification ids](#retired-specification-ids).

| Folder | Holds |
|---|---|
| [../openspec/specs/](../openspec/specs/) | the capability specs: what the app does today, one folder per capability |
| [../openspec/changes/](../openspec/changes/) | the open change `finish-app-for-release`; `archive/` holds the finished ones |

## Retired specification ids

The app was first written against a long specification. That specification is retired: what is still true of it now
lives in these pages and in the capability specs under [`openspec/specs/`](../openspec/specs/).

Its ids still appear as small labels in the specs and in code comments, so a reader can follow an old thread:

- `ADR-0012` or `DD-30` names a decision. Each one has a heading or a row in
  [architecture/decisions.md](architecture/decisions.md).
- `FR-EXPORT-04`, `NFR-PRIV-04` or `EC-MD-3` named a requirement, a non-functional rule or an edge case of the old
  specification. The label has no page of its own any more. To see what it covers today, search
  `openspec/specs/` for the id: the requirement that carries it says the rule in plain words.

## How these docs are written

- Short sentences, plain words, one idea per paragraph. The pages describe the app as it is built today.
- Each idea has a small example: an invented sentence, a setting value and what it changes, a file name.
- An id such as `ADR-0010` is a small label after the plain sentence, never the content.
- Reference pages carry no history. Measurements and how a result was reached stay in `docs/evaluation/`.
- Every page starts with a one- or two-line italic summary of what it covers and who it is for.
