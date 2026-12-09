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
