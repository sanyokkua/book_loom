# Owner checklist — `finish-app-for-release`

Items only the owner can settle. Work through them in this order: 1 first (settings), then merge, then 2 to 9. Task
12.4 checked the pull request and the dry run (run 48910123123 on `908e8842`: five archives and `SHA256SUMS`, nothing
published); nothing below was done for you.

## 1. The seven owner actions (from `design.md`, "Owner actions outside the repository")

Nothing in the repository can do these.

1. Repository settings → allow squash merging only (decision 10). The lookup of D33 is then the tested case.
2. A ruleset for `master`: require a pull request and the status check `verified`; no direct pushes (decision 11).
   Do not require any other check: `release.yml` is path-filtered on pull requests.
3. A ruleset for tags `v*`: only the owner may create or delete them.
4. After the merge: look at the `build` run on `master` — `build` must show as skipped (D33).
5. After the merge: `gh workflow run release.yml -f version=1.0.0-alpha1` (dry run), then push the tag
   `v1.0.0-alpha1` as the first real pre-release, and start one downloaded archive once (the release run starts
   none, D34).
6. Prune the private agent memory entries listed in the last section of this file.
7. ~~Read the 20-paragraph subsample of the last panel sheet and write its scores file (D1); the result is recorded
   on the results page as a final confirmation.~~ Done 2026-12-12 (section 2).

Items 5 and 7 are spelled out in sections 2 and 8 below.

## 2. Your own reading: 20 paragraphs

**Done 2026-12-12.** The owner scored the 19 paragraphs; the scores file is written and the result (app better / same /
worse = 7 / 7 / 6, mean difference +0.10) is on the results page after the "Autonomous path" done-when check.

This is a last human check. It changes no gate: two model readers already decided every gate.

**What you read.** 20 paragraphs of the last English panel sheet: the `app` arm of task 6.12 (the app, with the run's
own Prepare stage) against `plain` (a bare ask to the same model), model `gemma4:26b-mlx`, book slice `panel-en-uk`.
That sheet was made last, after the `e4b` one. For each paragraph you see the English source and two Ukrainian
options, X and Y. You do not know which is which; the key hides it.

**How the 20 were chosen.** The panel has 100 paragraph ids (`panel/panel-en-uk/ids.txt`, one per line). The 20 are
every fifth id: line 5, line 10, line 15, up to line 100. The list is in `subsample.txt`, so the choice can be
repeated. A paragraph where both arms wrote the same text is not shown (a tie), so you may see a few fewer than 20.

**Files** (all under `.temporary_context/eval-artifacts/panel/`, git-ignored):

| What | Path |
|---|---|
| The 20 ids | `.temporary_context/eval-artifacts/panel/subsample.txt` |
| The sheet you read | `.temporary_context/eval-artifacts/panel/sheets/owner-en-uk-26b-plain-vs-app.md` |
| Its key (do not open it before you score) | `.temporary_context/eval-artifacts/panel/sheets/owner-en-uk-26b-plain-vs-app.key.json` |
| The scores file you write | `.temporary_context/eval-artifacts/panel/scores/owner-en-uk-26b-plain-vs-app.json` |

**The sheet is made.** The run history that `eval-score.py blind … --only @subsample.txt` reads is no longer on
disk, so the sheet was cut on 2026-12-11 from the finished sheet of task 6.12, keeping the X and Y order the model
readers saw, with `python3 -I .temporary_context/eval-artifacts/panel/cut-owner-sheet.py`. It holds 19 paragraphs:
the 20th (`OEBPS/006_chapter02.html:52`) has the same text in both arms, so it is a tie and is not shown.

**Score.** For each paragraph give X and Y a number from 1 (bad) to 5 (good). Write the scores file like this:

```json
{"reader": "owner", "scores": {"OEBPS/005_chapter01.html:16": {"X": 4, "Y": 3}}}
```

One entry for each paragraph on the sheet, none for a tie. Then run:

```bash
python3 scripts/eval-score.py panel \
  --key .temporary_context/eval-artifacts/panel/sheets/owner-en-uk-26b-plain-vs-app.key.json \
  --scores .temporary_context/eval-artifacts/panel/scores/owner-en-uk-26b-plain-vs-app.json
```

It prints better / same / worse of the app against plain (a margin of 0.25 counts as the same) and the mean
difference. With only 20 paragraphs the interval is wide; read it as a sanity check, not a measurement.

**Where the result goes.** `docs/evaluation/results-finish-release.md` has no line for it yet. Suggested: add this
sentence after line 836 (the "Done-when check" paragraph of "Autonomous path", whose last words are "Not done:
`panel-ru-uk`."), filling in the figures:

> **Owner's reading (final confirmation, changed no gate).** The owner read 20 of the 100 paragraphs of
> `autonomous-en-uk-26b-plain-vs-app` (every fifth id), n = 20 read, ties not shown: app better / same / worse
> = X / Y / Z, mean difference +0.00.

## 3. Sections of the results page to read

All in `docs/evaluation/results-finish-release.md`:

- The lean run: [`#lean-run`](../../../docs/evaluation/results-finish-release.md#lean-run) — what the slimmed pipeline
  measured.
- The autonomous path:
  [`#autonomous-path--the-runs-own-prepare-stage-on-the-panel`](../../../docs/evaluation/results-finish-release.md#autonomous-path--the-runs-own-prepare-stage-on-the-panel)
  — the first measurement of the path a person gets, where the run does its own Prepare steps.
- Merge at Max:
  [`#merge-at-max--tried-and-rejected`](../../../docs/evaluation/results-finish-release.md#merge-at-max--tried-and-rejected)
  — built, measured, found no gain and removed.

## 4. Start one downloaded archive of the first pre-release

The release run builds and publishes the five archives but starts none of them (D34). After the tag is published,
download the archive for the computer you have, check it against `SHA256SUMS`, unpack it, and start BookLoom once.
It should open its window. One start is enough.

## 5. The icon, once, where a file check cannot reach

A file check proves the icon files exist, not that the system shows them. Look once at:

- the window's icon on a Linux machine or a Windows machine (title bar or task bar);
- the Explorer icon of `BookLoom.exe` (Windows);
- the Finder icon of `BookLoom.app` (macOS).

## 6. The three real-mouse gestures of task 8.2, once more

On macOS with a real mouse (the test robot cannot press the mouse for real), in the packaged app, on the Book Brief's
"Translate from" box. They are the three checks of research tests 1, 3 and 9:

1. Click into the box that shows a language (for example English) and type `en`: the box holds `en` and the list
   narrows to the languages that match.
2. Press Down twice: the second match is highlighted, the box still holds `en`, nothing is chosen; Escape gives the
   language back.
3. Type `fre` and click the French row: French is chosen, the list closes and the project name changes (for example
   `EN → UK` becomes `FR → UK`).

## 7. Scenario titles to rename after archive

OpenSpec refuses a change that drops or renames a scenario of the main spec, so these titles were kept although their
text changed. After this change is archived, rename each in `openspec/specs/` so the title says what it now tests
(list copied from `design.md`, "Scenario titles left stale by the validator"):

- `app-shell` — "Keep list and detail side by side and stack cards where they do not fit": scenario "Names & style is side by side when wide"
- `app-shell` — "Keep list and detail side by side and stack cards where they do not fit": scenario "Names & style stacks below wide"
- `app-shell` — "Pin the run's banners above the content on every screen": scenario "A missing target language leads to the Book Brief"
- `app-shell` — "Show all model work in one progress dialog": scenario "Chapter summaries and proofread windows are steps"
- `app-shell` — "Show the live card's Live and Activity log tabs": scenario "Proofread and summary entries are in the Activity log"
- `app-shell` — "Translate a book into another language without importing it again": scenario "Recurring terms are copied with empty translations"
- `book-brief` — "Carry every brief choice into the run": scenario "A policy key reaches the model"
- `book-brief` — "Check the narrator's pending quotes again after the names": scenario "A book Start would not ask about is not re-checked"
- `book-brief` — "Check the narrator's pending quotes again after the names": scenario "A failed or empty re-check asks as before"
- `book-brief` — "Choose the quality dial and show what it turns on": scenario "Balanced is the default and says what it does"
- `book-brief` — "Judge the narration when the run starts when the import could not": scenario "A first-person Markdown book is asked about"
- `book-brief` — "Judge the narration when the run starts when the import could not": scenario "A first-person Markdown book with an Auto source is asked about"
- `book-brief` — "Show what the suggestion decides with its agreement and verified quote": scenario "The story shape shows its two quotes"
- `glossary` — "Check a suggested target against the target language's rules": scenario "A declared convention is followed"
- `inference` — "The pseudo model answers every call kind with the text in capitals": scenario "A chapter summary is the text in capitals"
- `local-storage` — "Keep the application's work across a restart": scenario "The translation memory and the summary survive a restart"
- `local-storage` — "Remove a project's saved work and nothing else": scenario "Chapter summaries and verdicts go with the project"
- `local-storage` — "Store each distinct fixed part of a run's prompts once per project": scenario "A segment with no chapter summary stores no key"
- `quality-gates` — "Normalise apostrophes, ellipses and spacing": scenario "The person chose the straight apostrophe"
- `quality-gates` — "Write quote marks in the target language's convention": scenario "The person chose another pair"
- `review-queue` — "Retry a segment with a context rebuilt from the current glossary and settings": scenario "A retry uses the current recurring-term rendering"
- `settings` — "Recommend a model by the computer's memory where models are chosen": scenario "A 48 GB computer"
- `settings` — "Show the licence note of a model with a restricted licence": scenario "The note on the Models tab"
- `settings` — "Show the thinking hint for a download that cannot turn thinking off": scenario "The hint on the Models tab"
- `translation-pipeline` — "Draft consecutive segments in token-budgeted batches": scenario "A learned rendering belongs to one term"
- `translation-pipeline` — "Draft consecutive segments in token-budgeted batches": scenario "A stored chunk teaches the lexicon"
- `translation-pipeline` — "Draft consecutive segments in token-budgeted batches": scenario "Reported terms are verified before they count"
- `translation-pipeline` — "Draft consecutive segments in token-budgeted batches": scenario "The dictionary form and the common word"
- `translation-pipeline` — "Draft consecutive segments in token-budgeted batches": scenario "The first decision wins and a name gets its spelling"
- `translation-pipeline` — "End every translate-family call with a short reminder": scenario "Marks and dialogue in the batch"
- `translation-pipeline` — "Map the quality dial to the run's mechanics": scenario "Every model gets the same dial"
- `translation-pipeline` — "Write each injected map item as one line of its target, type and settled gender": scenario "A name the person chose to gloss carries its meaning at its first use"
- `translation-pipeline` — "Write each injected map item as one line of its target, type and settled gender": scenario "A rule's gender is sent but not enforced"

## 8. The dry run and the first pre-release tag

The release workflow takes one input, `version` (no leading `v`). A dry run builds the five archives and
`SHA256SUMS` and publishes nothing.

Before the merge (done by task 12.4; repeat if you like):

```bash
gh workflow run release.yml --ref feature/finish-app-for-release -f version=1.0.0-alpha1
```

After the merge, on `master`, run the dry run once more, and when it is green push the tag. The tag starts the real
run, which creates the release as a draft and makes it public only after the six files are uploaded:

```bash
gh workflow run release.yml --ref master -f version=1.0.0-alpha1
git checkout master && git pull
git tag v1.0.0-alpha1
git -c core.sshCommand="ssh -o ServerAliveInterval=30" push origin v1.0.0-alpha1
```

A bad tag is deleted by you together with its draft. The tag ruleset of action 3 decides who may create or delete it.

## 9. Private memory entries to prune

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

## 10. Test-only methods — deleted on 2026-12-12

The owner decided on 2026-12-12 to delete all code only tests use. Deleted, with the tests that only tested them (the
others now go through the production path):

- `DraftReplyParser` (`parse`, `parseRepair`) and the `example.N` lines of the language files only it read; the
  eval harness reads the single-`target` replies of its recorded corpora and older logs with its own test-side
  reader.
- The `track` modes of `CooccurrenceLearner` (only `trackTitle` and `trackName` remain).
- `SearchableCombo.strict` and `getInvalidText`.
- `StyleSuggestion.apply`, `pending` and `adoptNarrator`; `BookBriefViewModel.setFirstPersonNarrator`.
- `Activity.eta`, `Handle.progress` (three arguments) and `StepTimer`.
- `ExportViewModel.refresh`.
- `ProgressLedger.rebuilt`; `AppliedEdit` and its review-desk row; the `PauseNotice` chain; `SafeDetails.attempt`;
  the one-argument `BookExporter` constructor; `AcceptReport.acceptedCount`/`rejectedCount`;
  `ModelIdentityParser.parseBaseModelName`; the pause counts of the `Paused` event (only the deleted `PauseNotice` read them).
- The prompt-eval seams (`PromptRequests.draftRequest`, `formatReaskRequest`, `repairRequest` ×2, `batchRequest`;
  `DraftRequests.draft`, `formatReask`, `repair`, `repairOfLostMarks`; `BatchDrafter.request`): the eval harness
  and the equivalence and golden tests now drive the run's own draft step, batch drafter and quality loop.
- The `ProviderConfig` withers `withDisplayName`, `withAuth`, `withCredentialRef`, `withModelsPath`, `withChatPath`;
  tests copy a config through a small test-side helper.

Kept: the `// test seam:` probes of held state (memory bounds and layout states no node shows).

## 11. One decision raised by the Ukrainian hand run

When the run learned the narrator's gender after drafting, the Proofread stage could change only the words the gender
check flagged. Ukrainian also marks gender on adjectives and participles ("справжня" → "справжній"), so a correct fix
that changes them too was refused, and the segment stayed in "Worth a second look" (4 of 14 in run 2).

**Decided 2026-12-12: option A, built.** For the narrator's gender only, a fix may also change a word's gender ending
(the word keeps its first three or more letters and changes at most its last four), at the same word count; a fix for
a character's gender keeps the strict rule (`GenderScope`, `WindowVerdictsGenderEndingTest`). Risk: rarely, a
woman's first-person line inside quoted dialogue could be changed. Option B (keep the rule) and C (teach the gender
check adjectives) were not taken.
