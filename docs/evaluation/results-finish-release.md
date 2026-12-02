# Results: finish-app-for-release

*The figures of `finish-app-for-release`, numbers only. Every later claim of the change ("no loss", "a third faster")
is measured against the baseline below with the same tools; each panel is compared with its own baseline commit
(en-uk: `d4b2234`; ru-uk: `0d4a5af`, see Method).*

## Baseline {#baseline}

**Harness preparation** (design D1, "Preparation path"): the `app` arm prepares each book as `BookRunner` does before
task 6.4 — it asks for the brief, accepts it, runs the names pass and rechecks the narrator, then starts the job.

**Method.**

- *Taken at.* The en-uk baseline is commit `d4b2234` (`feature/finish-app-for-release` after task 1.6), 2026-12-01. The
  ru-uk baseline is re-taken at commit `0d4a5af` (the pipeline code of `9f16d7b`), on the owner's word of 2026-12-01
  (see "Why the ru-uk baseline is re-taken" below); the ru-uk figures taken at `d4b2234` stay on this page as history.
  All runs are on the owner's Mac with nothing else running but the reading sessions (which call remote models).
- *Models.* `gemma4:e4b-nvfp4` (the model the design and older pages call `gemma4:e4b-mlx`) and `gemma4:26b-mlx`, on
  Ollama, one model resident at a time; Balanced; window 16,384; `BOOKLOOM_LOG_LEVEL=TRACE`.
- *Runs.* `scripts/eval-matrix.sh --suite panel --panel <id>` per model and panel: four runs, each writing the
  `panel-app` and `panel-plain` history runs (100 cases each) and the app arm's `book-run.json`. The baseline figures
  are that `book-run.json`: the panel's app arm is a `BookRunner` run on the same slice with the same settings, so no
  separate `--suite book` run was made (owner's decision of 2026-12-01; design D2). The ru-uk re-take is the same four-run
  set for the two ru-uk runs (e4b and 26b).
- *Panels.* `panel-en-uk`: an English novel slice of 385 body paragraphs (four chapters; the review's traced slice was
  not on this machine, so this slice is new and its figures are not comparable with the review's). `panel-ru-uk`: a
  Russian novel slice of 360 body paragraphs (first chapter). Both pinned by their manifests
  (`modules/pipeline/src/test/resources/eval/datasets/panel-*/manifest.json`); 100 sampled ids each, 50 with direct
  speech and 50 without.
- *Readers* (design D1, "Readers"): `claude-opus` (an agent session of a Claude Opus model) and `openai-gpt-6.2-sol`
  (a Codex session of `gpt-6.2-sol`), each given only `docs/evaluation/panel.md` and the sheet. Scores files:
  `.temporary_context/eval-artifacts/panel/scores/<sheet>-claude.json` and `<sheet>-openai.json`.
- *Why the ru-uk baseline is re-taken.* At `d4b2234` the speech finder (`QuotedSpans`) missed dash dialogue whose dash
  is followed by a no-break space, the usual form in the Russian slice; the checks that read narration only saw such
  lines as narration. Commit `9f16d7b` fixed that, so a later ru→uk run differs from the `d4b2234` run in those checks.
  A comparison with the old figures would measure that fix, not the later change, so the owner decided on 2026-12-01 to
  take the ru-uk baseline again at `0d4a5af`. Each later measurement compares a panel with that panel's baseline
  commit: en-uk with `d4b2234`, ru-uk with `0d4a5af`.
- *Where things live.* Run outputs, `book-run.json` (with the ids of the segments written in the source language) and
  the TRACE logs: `.temporary_context/eval-artifacts/runs/finish-baseline-<e4b|26b>/<panel>/` and
  `<panel>.trace.log` for the `d4b2234` runs, and
  `.temporary_context/eval-artifacts/runs/finish-baseline-<e4b|26b>-0d4a5af/` for the ru-uk re-take. Sheets and keys:
  `.temporary_context/eval-artifacts/panel/sheets/`.

### Book runs {#baseline-book-runs}

The ru-uk rows are history (`d4b2234`); the figures at `0d4a5af` are in [the ru-uk baseline](#baseline-ru-uk).

| Run | Minutes | Calls | Call seconds | Segments | Flagged | Written in the source language |
|---|---|---|---|---|---|---|
| e4b, en-uk | 19.5 | 284 | 1,161 | 414 | 6 | 2 |
| e4b, ru-uk (history, d4b2234) | 28.0 | 310 | 1,664 | 386 | 5 | 3 |
| 26b, en-uk | 25.4 | 239 | 1,513 | 414 | 2 | 4 |
| 26b, ru-uk (history, d4b2234) | 31.4 | 201 | 1,871 | 386 | 2 | 2 |

"Written in the source language" is the equality proxy of `book-run.json` (the exported text equals the source and
holds a letter); task 2.6 replaces it with the export's own decision.

**Calls and seconds per call kind** (`byKind`; calls / seconds; the ru-uk columns are history, `d4b2234`):

| Call kind | e4b en-uk | e4b ru-uk (history, d4b2234) | 26b en-uk | 26b ru-uk (history, d4b2234) |
|---|---|---|---|---|
| BRIEF_SUGGESTION | 4 / 34 | 4 / 37 | 4 / 50 | 4 / 56 |
| BRIEF_SYNTHESIS | 1 / 8 | 1 / 8 | 1 / 10 | 1 / 10 |
| BOOK_KNOWLEDGE | 1 / 3 | 1 / 2 | 1 / 4 | 1 / 3 |
| NAME_KNOWLEDGE | 1 / 2 | 1 / 5 | 1 / 3 | 1 / 5 |
| TERM_READING | 54 / 151 | 81 / 338 | 51 / 218 | 55 / 336 |
| TERM_CHOICE | 2 / 3 | 17 / 31 | 2 / 3 | 15 / 47 |
| SUGGEST_TARGETS | 3 / 19 | 3 / 22 | 2 / 23 | 1 / 19 |
| CHAPTER_SUMMARY | 7 / 41 | — | 6 / 70 | — |
| DRAFT | 127 / 580 | 128 / 855 | 114 / 872 | 67 / 1,084 |
| REPAIR | 15 / 43 | 9 / 22 | 14 / 63 | 2 / 4 |
| PROOFREAD | 69 / 277 | 65 / 345 | 43 / 195 | 54 / 305 |

Prompt and output tokens per kind are in each `book-run.json`.

**Proofread marks left after the run, per reason** (`proofreadReasons`; marked segments; the ru-uk columns are history,
`d4b2234`):

| Reason | e4b en-uk | e4b ru-uk (history, d4b2234) | 26b en-uk | 26b ru-uk (history, d4b2234) |
|---|---|---|---|---|
| name form missing | 74 | — | 33 | — |
| recurring term off its rendering | 32 | 59 | 8 | 13 |
| normalised | 21 | 60 | 24 | 76 |
| flagged | 5 | 3 | 1 | 1 |
| placeholder | 5 | — | 2 | — |
| echo | — | 4 | 1 | 4 |
| audit negation | — | 2 | — | 1 |
| audit number | — | — | 1 | — |
| proofread mark | — | — | 1 | — |
| spacing | 1 | — | — | — |

### Panel {#baseline-panel}

Each sheet was made with `eval-score.py blind --complete` over the 100 ids of the panel's `sample.json` (seed
`20261114`) and scored with `eval-score.py panel`. A is the first run, B the second; the difference is B − A; every
figure is over all 100 ids, ties (identical texts, not shown to the readers) counted as "same". Better / same / worse
use a 0.25 margin; the noise band is 0.3. The ru-uk sheets below are history (`d4b2234`).

| Sheet (A vs B) | n (read, ties) | Reader | Better / same / worse | Mean B − A [95 %] | Kendall τ |
|---|---|---|---|---|---|
| en-uk e4b: plain vs app | 100 (97, 3) | claude-opus | 51 / 37 / 12 | +0.59 [+0.39, +0.78] | 0.509 |
| | | openai-gpt-6.2-sol | 39 / 53 / 8 | +0.38 [+0.23, +0.53] | |
| | | mean | 60 / 24 / 16 | +0.48 [+0.33, +0.64] | |
| en-uk 26b: plain vs app | 100 (96, 4) | claude-opus | 30 / 39 / 31 | +0.04 [−0.18, +0.26] | 0.634 |
| | | openai-gpt-6.2-sol | 26 / 50 / 24 | +0.05 [−0.16, +0.26] | |
| | | mean | 34 / 30 / 36 | +0.04 [−0.15, +0.24] | |
| ru-uk e4b (history, d4b2234): plain vs app | 100 (100, 0) | claude-opus | 31 / 45 / 24 | +0.10 [−0.10, +0.29] | 0.589 |
| | | openai-gpt-6.2-sol | 22 / 59 / 19 | +0.02 [−0.14, +0.18] | |
| | | mean | 34 / 36 / 30 | +0.06 [−0.10, +0.22] | |
| ru-uk 26b (history, d4b2234): plain vs app | 100 (97, 3) | claude-opus | 28 / 52 / 20 | +0.08 [−0.09, +0.26] | 0.581 |
| | | openai-gpt-6.2-sol | 27 / 58 / 15 | +0.14 [−0.04, +0.32] | |
| | | mean | 32 / 46 / 22 | +0.11 [−0.04, +0.27] | |
| en-uk app: e4b vs 26b | 100 (100, 0) | claude-opus | 62 / 24 / 14 | +0.70 [+0.50, +0.90] | 0.493 |
| | | openai-gpt-6.2-sol | 54 / 31 / 15 | +0.54 [+0.32, +0.75] | |
| | | mean | 65 / 20 / 15 | +0.62 [+0.43, +0.80] | |

**Share scored 2 or less** (of the read pairs; A / B):

| Sheet | claude-opus | openai-gpt-6.2-sol | mean of readers |
|---|---|---|---|
| en-uk e4b: plain vs app | 30.9 % / 9.3 % | 63.9 % / 39.2 % | 30.9 % / 9.3 % |
| en-uk 26b: plain vs app | 11.5 % / 13.5 % | 37.5 % / 28.1 % | 11.5 % / 12.5 % |
| ru-uk e4b (history, d4b2234): plain vs app | 12.0 % / 10.0 % | 52.0 % / 46.0 % | 12.0 % / 10.0 % |
| ru-uk 26b (history, d4b2234): plain vs app | 1.0 % / 1.0 % | 15.5 % / 16.5 % | 1.0 % / 0.0 % |
| en-uk app: e4b vs 26b | 21.0 % / 6.0 % | 57.0 % / 28.0 % | 21.0 % / 5.0 % |

**Validity gate (design D1): met.** The `app` arm of gemma4:26b against that of gemma4:e4b on `panel-en-uk` differs by
+0.62 (mean of readers, interval [+0.43, +0.80]), above the 0.3 noise band, and both readers rank 26b higher (+0.70
and +0.54). The panel separates a known-better arm from a known-worse one.

**What the baseline says.** Over the plain ask by the same model, the app's chain is better only for e4b on the
English slice (+0.48); on the Russian slice with e4b (at `d4b2234`) and on both slices with 26b the difference is inside
the noise band (+0.04 to +0.11). The OpenAI reader scores lower throughout (its share scored 2 or less is about three
times the Claude reader's), so shares compare only within one reader; the readers agree on the order (τ 0.49–0.63).

### ru-uk baseline at 0d4a5af {#baseline-ru-uk}

The ru-uk baseline every later ru-uk measurement compares with. Runs of 2026-12-01 at `0d4a5af`, same method, settings
and sample as above; history runs `20261201-222045-*` (e4b) and `20261201-230001-*` (26b).

| Run | Minutes | Calls | Call seconds | Segments | Flagged | Written in the source language |
|---|---|---|---|---|---|---|
| e4b, ru-uk (0d4a5af) | 30.1 | 311 | 1,789 | 386 | 4 | 3 |
| 26b, ru-uk (0d4a5af) | 30.9 | 199 | 1,840 | 386 | 2 | 2 |

**Calls and seconds per call kind** (calls / seconds):

| Call kind | e4b ru-uk (0d4a5af) | 26b ru-uk (0d4a5af) |
|---|---|---|
| BRIEF_SUGGESTION | 4 / 33 | 4 / 53 |
| BRIEF_SYNTHESIS | 1 / 7 | 1 / 10 |
| BOOK_KNOWLEDGE | 1 / 2 | 1 / 3 |
| NAME_KNOWLEDGE | 1 / 3 | 1 / 5 |
| TERM_READING | 76 / 281 | 54 / 310 |
| TERM_CHOICE | 21 / 32 | 15 / 49 |
| SUGGEST_TARGETS | 3 / 18 | 1 / 19 |
| DRAFT | 129 / 1,028 | 66 / 1,053 |
| REPAIR | 10 / 36 | 4 / 29 |
| PROOFREAD | 65 / 349 | 52 / 309 |

**Proofread marks left after the run, per reason** (marked segments):

| Reason | e4b ru-uk (0d4a5af) | 26b ru-uk (0d4a5af) |
|---|---|---|
| recurring term off its rendering | 49 | 13 |
| normalised | 56 | 76 |
| flagged | 2 | 1 |
| echo | 4 | 4 |
| audit negation | 2 | 1 |

**Panel** (same sample, seed and scoring as [the panel above](#baseline-panel)):

| Sheet (A vs B) | n (read, ties) | Reader | Better / same / worse | Mean B − A [95 %] | Kendall τ |
|---|---|---|---|---|---|
| ru-uk e4b (0d4a5af): plain vs app | 100 (99, 1) | claude-opus | 36 / 43 / 21 | +0.27 [+0.08, +0.47] | 0.604 |
| | | openai-gpt-6.2-sol | 21 / 62 / 17 | +0.08 [−0.07, +0.25] | |
| | | mean | 39 / 34 / 27 | +0.17 [+0.02, +0.34] | |
| ru-uk 26b (0d4a5af): plain vs app | 100 (97, 3) | claude-opus | 27 / 54 / 19 | +0.10 [−0.09, +0.29] | 0.568 |
| | | openai-gpt-6.2-sol | 22 / 59 / 19 | +0.05 [−0.15, +0.24] | |
| | | mean | 32 / 44 / 24 | +0.07 [−0.11, +0.25] | |

**Share scored 2 or less** (of the read pairs; A / B):

| Sheet | claude-opus | openai-gpt-6.2-sol | mean of readers |
|---|---|---|---|
| ru-uk e4b (0d4a5af): plain vs app | 21.2 % / 16.2 % | 52.5 % / 46.5 % | 21.2 % / 16.2 % |
| ru-uk 26b (0d4a5af): plain vs app | 3.1 % / 2.1 % | 17.5 % / 19.6 % | 3.1 % / 2.1 % |

**What it says.** At `0d4a5af` the app's chain over the plain ask is still inside the 0.3 noise band on the Russian slice
for both models (e4b +0.17, 26b +0.07, mean of readers); only the Claude reader's e4b interval clears zero. The written
in the source language counts match the history runs (3 and 2; the same ids `index_split_000.xhtml:7` and `:11`, plus
`:197` for e4b).

## Last draft {#last-draft}

Task 2.2, design D4: does one more single draft with the seed 16381 recover the paragraphs a run ends with no machine
target? Replayed 2026-12-02 at `d5e5656` with `scripts/eval-matrix.sh --suite last-draft` (the `LastDraftReplayEvalTest` arm, removed once the step was built),
each case on the model it came from, Ollama, window 16,384, Balanced. History runs `20261202-032132-last-draft-*` (e4b)
and `20261202-032210-last-draft-*` (26b).

**Cases** — every segment of an export line's `noTarget` or `candidates` list (flagged with no machine target):

| Source run | Model | Cases | Written by export already | Replayed as a batch of one cut from a batch |
|---|---|---|---|---|
| `finish-baseline-e4b` (en-uk, `d4b2234`) | e4b | 1 | 0 | 0 |
| `finish-baseline-26b` (en-uk, `d4b2234`) | 26b | 1 | 0 | 0 |
| `finish-baseline-e4b-0d4a5af` (ru-uk) | e4b | 1 | 0 | 1 |
| `lastdraft-cases-e4b-sad-cypress-9bbda38` (a whole English novel, 4,382 segments, 177 minutes) | e4b | 15 | 11 | 13 |
| **All** | | **18** | **11** | **14** |

The ru-uk `26b` runs (both commits) ended with no such case. The ru-uk `d4b2234` e4b case is the same segment as the
`0d4a5af` one and is not counted twice.

**Outcome:**

| Model | Cases | Accepted | Kept as a translation | Not recovered |
|---|---|---|---|---|
| e4b | 17 | 13 | 3 | 1 |
| 26b | 1 | 0 | 1 | 0 |
| **All** | **18** | **13** | **4** | **1** |

Of the 7 cases export writes in the source language today (no target and no fit refused reply), 6 are recovered.

**PASS** — 17 of 18 cases recovered (accepted or kept as a translation), above the half the gate asks; tasks 2.3–2.5
are built.

**Limits of the measure.** 14 cases had no logged single draft (they were only ever sent inside a batch); for them the
replay sent the logged batch request cut down to that one item, renumbered `1` — the batch of one the last draft sends,
with the batch's own system part, window and name rows. The project the replay rebuilds from a log has no glossary, so
the locked-term and name checks cannot refuse a reply; "kept" may be a little generous. One run, one seed per case.

## Prepare rules {#prepare-rules}

Task 3.10 measures group 3 (design D6, the gender rule; design D8, the removal of the letter rule) on the names gate.

**Method.** Three states of the code: before = commit `124e53e`; after = `bb409f2` (tasks 3.1-3.8; 3.9 is UI only);
final = the working state that adds the two 3.10 changes (the prompt clause and the mini expectations, below). Models:
`gemma4:e4b-nvfp4` and `gemma4:26b-mlx`, one at a time, dial BALANCED, window 16384, names=transliterate,
`BOOKLOOM_LOG_LEVEL=TRACE`. Command per cell: `scripts/eval-matrix.sh --suite {names|bare-names|coref|mini} --models
"ollama:<model>"`. Before and after: all four suites on both models, one run each. Final: `names` on e4b once; `names`
on 26b twice (repeats, to see the month row stay out); `mini` on both; `bare-names` and `coref` were not re-run (neither
reads the prompts the final changes touch, and no code on their path changed). Gender is judged against the gold of the
10 committed invented names books (22 to 23 rows each model). Row renderings are judged by the reading procedure of
`panel.md`: Haldane as Холдейн/Голдейн/Халдейн/Галдейн are all acceptable Ukrainian renderings of H; a month typed as a
character is wrong.

**gemma4:e4b-nvfp4**

| | before | after | final |
|---|---|---|---|
| characters, enforced gender (wrong) | 17 (0) | 0 | 0 |
| characters, likely gender (wrong) | 1 (0) | 18 (0) | 18 (0) |
| rows with a wrong rendering | 0 | 0 | 0 |
| names calls (names suite) | 59 | 65 | 64 |
| names seconds | 144 | 179 | 155 |
| PRESCAN / TERM_READING / SUGGEST_TARGETS / REVIEW_TERMS / NAME_KNOWLEDGE | 10 / 21 / 24 / 3 / 1 | 10 / 21 / 21 / 3 / 10 | 10 / 21 / 21 / 2 / 10 |
| mini met | 54/58 | 52/58 | 54/58 |
| bare-names (confident wrong) | PASS (0 %) | PASS (0 %) | not re-run |
| coref wrong-vote rate | 12.5 % | 12.5 % | not re-run |

**gemma4:26b-mlx** (final: run 1 / run 2)

| | before | after | final |
|---|---|---|---|
| characters, enforced gender (wrong) | 18 (0) | 0 | 0 / 0 |
| characters, likely gender (wrong) | 0 | 19 (0) | 18 (0) / 18 (0) |
| rows with a wrong rendering | 0 | 1 (a month typed as a character) | 1 / 0 |
| names calls (names suite) | 55 | 67 | 64 / 64 |
| names seconds | 284 | 341 | 291 / 299 |
| PRESCAN / TERM_READING / SUGGEST_TARGETS / REVIEW_TERMS / NAME_KNOWLEDGE | 10 / 20 / 23 / 2 / 0 | 10 / 21 / 22 / 4 / 10 | 10 / 21 / 21 / 2 / 10 (both runs) |
| mini met | 55/58 | 53/58 | 55/58 |
| bare-names (confident wrong) | PASS (0 %) | PASS (0 %) | not re-run |
| coref wrong-vote rate | 38.5 % | 27.3 % | not re-run |

Notes. (1) The 26b `after` wrong row is the month "June" proposed as a character by the PRESCAN reply (same request
before and after; no seed, temperature 0.2, so model noise, not group 3); it is the reason for the prompt clause below.
In both final runs it is absent. (2) The one final 26b run-1 row with a wrong rendering is a two-word invented name whose
double consonant came out as a "j"-like letter (run 2 and the before run render it correctly); noise, one run. (3) Mini
misses after the final changes equal the before misses (dialogue-quote-form, injection-not-obeyed, glossary-brindle, and
on e4b address-same); the two glossary-ilsabet and glossary-dorrin misses of `after` were expectation defects, fixed
below. Mini names calls: 6 (e4b) and 6 (26b), before 6 and 5.

**Pass rule, line by line.**

- 0 wrong enforced genders on the mini book and on both evals: **met**, with a plain note: no gender is enforced any
  more. Every character gender is LIKELY (e4b: BOOK 17 to 0; 26b: 18 to 0), and every one is still correct against
  gold. English has no gendered past-tense verbs, so under D6 nothing is enforced on an English book; this is the
  risk D6 names, realised fully. The rule can only enforce on a source language with gendered verbs (not measured here).
- No more rows with a wrong rendering than before: before 0 and 0; final e4b 0; final 26b 1 and 0 in two runs (the one
  row is a single-run rendering slip, not a rule effect; the month row is gone). **Met on e4b; met on 26b in one of two
  runs**, so read it as met within the model's run-to-run noise.
- Names calls dropped by the count of the removed term calls: **missed**. The removed recurring-term kinds
  (TERM_CHOICE, lexicon reading) were already 0 calls on these fixtures, so the expected drop is 0; total names calls
  rose (59 to 64 on e4b, 55 to 64 on 26b). Cause: NAME_KNOWLEDGE rose 1 to 10 (e4b) and 0 to 10 (26b), by design: a
  person with no evidence stays unspecified and the entry goes to the model for its most probable value. SUGGEST_TARGETS
  fell 24 to 21 (e4b) and 23 to 21 (26b). Seconds: e4b 144 to 155, 26b 284 to 291-299.

**What changed in 3.10.**

- `mini-en/expectations.json`: `glossary-ilsabet` and `glossary-dorrin` now say `"verified": false` (gender and type
  kept). Under D6 pronouns give a likely gender, not a verified one; the genders are right. `manifest.json` hashes were
  recomputed by the dataset recipe; `DatasetManifestCheckTest` passes. `eval-suites.md` says the same.
- `prescan.user.prompt` and `review-terms.user.prompt` gain "a month or a day of the week used as a date ("in June", "on
  Monday")" in their not-a-name lists (worded so a person named June is still proposed); `12_PROMPT_CATALOG.md` matches.

## Lean run {#lean-run}

Group 4 removes model calls that change nothing in the exported book; design D15 measures it in two steps.

### Step 1 — mark list {#lean-run-step1}

**Method.** Code at commit `a31543f` (tasks 4.1 and 4.2, plus the eval figures of task 4.3), run 2026-12-02. Same slice,
machine, dial and command as the baseline: `scripts/eval-matrix.sh --suite panel --models "ollama:<model>"` for
`panel-en-uk` and `panel-ru-uk`, one run at a time, `BOOKLOOM_LOG_LEVEL=TRACE`. Figures from the app arm's
`book-run.json`; outputs under `.temporary_context/eval-artifacts/runs/finish-lean-step1-<model>/`. Baseline columns:
en-uk at `d4b2234`, ru-uk at `0d4a5af`. The baseline `book-run.json` has no proofread block, so its windows, kept and
refused counts are "not recorded"; its proofread calls equal the windows it read.

**gemma4:e4b-nvfp4**

| | en-uk baseline | en-uk step 1 | ru-uk baseline | ru-uk step 1 |
|---|---|---|---|---|
| items listed by reason | name form missing 74, recurring term 32, normalised 21, flagged 5, placeholder 5, spacing 1 | flagged 3, spacing 1 | normalised 56, recurring term 49, echo 4, audit negation 2, flagged 2 | echo 4, audit negation 1, flagged 1, proofread mark 1 |
| windows read (lost at the cap) | not recorded | 5 (0) | not recorded | 7 (0) |
| proofread calls | 69 | 5 | 65 | 7 |
| proofread seconds | 277.4 | 16.4 | 348.6 | 13.4 |
| proofread output tokens | 9 564 | 492 | 13 919 | 270 |
| changes kept / refused | not recorded | 1 / 2 (no-gain, new-block script-purity) | not recorded | 0 / 1 (no-gain) |
| run minutes | 19.5 | 16.3 | 30.1 | 18.2 |

**gemma4:26b-mlx**

| | en-uk baseline | en-uk step 1 | ru-uk baseline | ru-uk step 1 |
|---|---|---|---|---|
| items listed by reason | name form missing 33, normalised 24, recurring term 8, placeholder 2, audit number 1, echo 1, flagged 1, proofread mark 1 | flagged 4, proofread mark 3, audit number 2, audit function-word-residue 1 | normalised 76, recurring term 13, echo 4, audit negation 1, flagged 1 | echo 4, audit negation 1, flagged 1 |
| windows read (lost at the cap) | not recorded | 6 (1) | not recorded | 6 (0) |
| proofread calls | 43 | 7 | 52 | 6 |
| proofread seconds | 195.2 | 31.8 | 309.4 | 14.3 |
| proofread output tokens | 3 024 | 442 | 4 427 | 114 |
| changes kept / refused | not recorded | 2 / 1 (new-block latin-run) | not recorded | 0 / 0 |
| run minutes | 25.4 | 23.6 | 30.9 | 22.2 |

Notes. (1) "items listed by reason" is `proofreadReasons` of `book-run.json`. (2) The 26b en-uk window lost at the cap
was a cut reply (the reply form changes in task 4.4). (3) Run minutes include the names pass, which group 3 also
shortened; they are not a step-1 effect alone.

**Done-when check.** 0 items listed for `normalised`, an auto-restored placeholder or a recurring term, in all four
runs: **met**. Proofread calls fell from 43–69 to 5–7 per book.
