# Owner checklist — `finish-app-for-release`

Items only the owner can settle. The final group completes this file.

## Private memory entries to prune

The agent's private memory lives outside the repository
(`~/.claude/projects/-Users-ok-Development-GitHub-book-loom/memory/`). These entries were read on 2026-12-09; for
each, remove it or confirm it:

| Entry | What it says | Suggested |
|---|---|---|
| `no-merge-until-group-12.md` | pull requests stay open until the final group of this change is done | remove once the final group is merged |
| `app-hand-run-computer-use.md` | the hand run uses the packaged `.app`, because `:app:run` cannot be driven | keep (still true) |
| `names-goal-consistency.md` | names aim for consistency: trust the model, generic alphabet checks and a retry, no language rules | keep, or remove if `docs/pipeline/context-glossary-memory.md` now says enough |
| `temporary-context-and-local-models.md` | what `.temporary_context/` holds and which local models are installed | keep; check the model list against `ollama ls` |
| `explain-plainly.md` | plain words, examples, no bare internal ids | keep |

## Test-only methods left for a decision

Task 11.22 judged each method that only tests call. These nine were neither deleted nor marked as a test seam,
because the right answer changes behaviour or a test's meaning; each needs the owner's choice (delete, or keep as a
seam):

- `DraftReplyParser.parse` and `parseRepair` — they read the retired single-`target` reply; the language-file examples
  still use that shape.
- The `track` modes of `CooccurrenceLearner`.
- `SearchableCombo.strict` and `getInvalidText`.
- `StyleSuggestion.apply`.
- `Activity.eta` and `Handle.progress` (three arguments).
- `ExportViewModel.refresh`.

Also raised by that task: `ProgressLedger.rebuilt` has no production caller, so a reopened run does not rebuild its
progress ledger from stored counts; `AppliedEdit` read-back, the `PauseNotice` chain, `SafeDetails.attempt` and the
one-argument `BookExporter` constructor are test-only too and kept as seams.
