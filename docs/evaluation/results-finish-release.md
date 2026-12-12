# Results: finish-app-for-release

*The figures of `finish-app-for-release`, numbers only. Every later claim of the change ("no loss", "a third faster")
is measured against the baseline below with the same tools; each panel is compared with its own baseline commit
(en-uk: `d4b2234`; ru-uk: `0d4a5af`, see Method).*

## Baseline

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

### Book runs

The ru-uk rows are history (`d4b2234`); the figures at `0d4a5af` are in [the ru-uk baseline](#ru-uk-baseline-at-0d4a5af).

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

### Panel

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

### ru-uk baseline at 0d4a5af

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

**Panel** (same sample, seed and scoring as [the panel above](#panel)):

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

## Last draft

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

## Prepare rules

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

## Lean run

Group 4 removes model calls that change nothing in the exported book; design D15 measures it in two steps.

### Step 1 — mark list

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

### Step 2 — whole lean run

**Method.** Code at commit `5991105` (task 4.8; `gitDirty false`), run 2026-12-03. Same slice, machine, dial
(Balanced), window 16,384 and command as the baseline and step 1: `scripts/eval-matrix.sh --suite panel` per model and
panel, `BOOKLOOM_LOG_LEVEL=TRACE`. Figures from the app arm's `book-run.json`; outputs and TRACE logs under
`.temporary_context/eval-artifacts/runs/finish-lean-step2-<e4b|26b>/<panel>/`. Baseline columns: en-uk at `d4b2234`,
ru-uk at `0d4a5af`; step 1 at `a31543f`. "Model seconds" is the sum of `byKind[*].seconds` (the baseline's "Call
seconds"). "Items read" is the sum of `proofread.outcomes`, one outcome per item in a read window. "Marks left" is
`proofreadReasons`; "items listed" is `listedReasons`; the step-1 table above shows the first under the name "items
listed by reason".

**Panel method.** Each sheet was made with `eval-score.py blind --complete` over the same 100 ids as the baseline
(seed `20261114`, as every baseline key records) and scored with `eval-score.py panel`, with the same readers as the
baseline. Sheet "app baseline vs step 2": A is the baseline app arm, B the step-2 app arm, so B − A is step 2 minus
baseline. Sheet "plain vs app": A is the step-2 plain arm, B the step-2 app arm. The equal-score sheet holds the 3
equal-score edits (A = text before the proofread, B = after the edits). Sheets:
`lean-step2-<slice>-<model>-app-baseline-vs-step2`, `lean-step2-<slice>-<model>-plain-vs-app` (`<slice>-<model>` is
`en-uk-e4b`, `en-uk-26b`, `ru-uk-e4b` or `ru-uk-26b`) and `lean-step2-equal-score-before-vs-after`, in
`.temporary_context/eval-artifacts/panel/sheets/`; scores in
`.temporary_context/eval-artifacts/panel/scores/<sheet>-claude.json` and `<sheet>-openai.json`.

**gemma4:e4b-nvfp4**

| | en-uk baseline | en-uk step 1 | en-uk step 2 | ru-uk baseline | ru-uk step 1 | ru-uk step 2 |
|---|---|---|---|---|---|---|
| model seconds (calls) | 1,161.5 (284) | 966.8 (182) | 829.7 (169) | 1,788.8 (311) | 1,076.5 (178) | 1,197.3 (177) |
| change vs baseline | — | −16.8 % | −28.6 % | — | −39.8 % | −33.1 % |
| chapter-summary calls | 7 | 10 | 0 | 0 | 0 | 0 |
| items listed by reason | not recorded | audit terminal-mark 1, flagged 3, proofread mark 1, spacing 1 | flagged 4, spacing 1 | not recorded | audit negation 1, echo 4, flagged 1, proofread mark 1 | audit negation 2, echo 4, flagged 4 |
| marks left by reason | name form missing 74, recurring term 32, normalised 21, flagged 5, placeholder 5, spacing 1 | flagged 3, spacing 1 | flagged 3, spacing 1 | normalised 56, recurring term 49, echo 4, audit negation 2, flagged 2 | echo 4, audit negation 1, flagged 1, proofread mark 1 | echo 4, flagged 3, audit negation 1 |
| windows read (lost at the cap) | not recorded | 5 (0) | 5 (0) | not recorded | 7 (0) | 10 (0) |
| proofread calls | 69 | 5 | 5 | 65 | 7 | 10 |
| proofread seconds | 277.4 | 16.4 | 15.5 | 348.6 | 13.4 | 23.3 |
| proofread output tokens | 9 564 | 492 | 457 | 13 919 | 270 | 445 |
| output tokens per item read | — | 98.4 | 91.4 | — | 38.6 | 44.5 |
| outcomes | — | kept 1, refused 2, unchanged 2 | kept 1, proposed 1, refused 1, unchanged 2 | — | refused 1, unchanged 6 | kept 2, refused 2, unchanged 6 |
| refused by | — | no-gain 1, new-block script-purity 1 | new-block script-purity 1 | — | no-gain 1 | no-gain 2 |
| last drafts / FLAGGED with no translation / of those never given a last draft | — | 1 / 0 / 0 | 1 / 0 / 0 | — | 1 / 0 / 0 | 1 / 0 / 0 |
| `length` finishes (ended as a flag) | — | 0 | 0 (0) | — | 0 | 0 (0) |
| flagged segments | 6 | 3 | 3 | 4 | 2 | 4 |
| run minutes | 19.5 | 16.3 | 14.0 | 30.1 | 18.2 | 20.1 |

**gemma4:26b-mlx**

| | en-uk baseline | en-uk step 1 | en-uk step 2 | ru-uk baseline | ru-uk step 1 | ru-uk step 2 |
|---|---|---|---|---|---|---|
| model seconds (calls) | 1,512.5 (239) | 1,403.7 (186) | 1,076.6 (130) | 1,839.9 (199) | 1,321.6 (101) | 1,520.9 (100) |
| change vs baseline | — | −7.2 % | −28.8 % | — | −28.2 % | −17.3 % |
| chapter-summary calls | 6 | 6 | 0 | 0 | 0 | 0 |
| items listed by reason | not recorded | audit number 3, flagged 5, proofread mark 3, unmarked 1 | audit number 3, audit terminal-mark 1, flagged 2, proofread mark 4, unmarked 1 | not recorded | audit negation 1, echo 4, flagged 1 | audit negation 1, echo 4, flagged 1 |
| marks left by reason | name form missing 33, normalised 24, recurring term 8, placeholder 2, audit number 1, echo 1, flagged 1, proofread mark 1 | flagged 4, proofread mark 3, audit number 2, audit function-word-residue 1 | proofread mark 3, audit number 2, audit terminal-mark 1, flagged 1 | normalised 76, recurring term 13, echo 4, audit negation 1, flagged 1 | echo 4, audit negation 1, flagged 1 | echo 4, flagged 1 |
| windows read (lost at the cap) | not recorded | 6 (1) | 5 (0) | not recorded | 6 (0) | 6 (0) |
| proofread calls | 43 | 7 | 5 | 52 | 6 | 6 |
| proofread seconds | 195.2 | 31.8 | 21.0 | 309.4 | 14.3 | 12.0 |
| proofread output tokens | 3 024 | 442 | 311 | 4 427 | 114 | 69 |
| output tokens per item read | — | 49.1 | 44.4 | — | 19.0 | 11.5 |
| outcomes | — | kept 2, refused 1, unchanged 6 | kept 2, proposed 1, unchanged 4 | — | unchanged 6 | kept 1 (equal score), unchanged 5 |
| refused by | — | new-block latin-run 1 | none | — | none | none |
| last drafts / FLAGGED with no translation / of those never given a last draft | — | 2 / 0 / 0 | 2 / 0 / 0 | — | 0 / 0 / 0 | 0 / 0 / 0 |
| `length` finishes (ended as a flag) | — | 1, runaway recovered (0) | 2 (0): one runaway recovered, one cut retried and answered | — | 0 | 0 (0) |
| flagged segments | 2 | 4 | 1 | 2 | 2 | 2 |
| run minutes | 25.4 | 23.6 | 18.1 | 30.9 | 22.2 | 25.5 |

Model seconds per model, both slices summed: e4b 2,950.2 → 2,027.0 s (−31.3 %); 26b 3,352.4 → 2,597.5 s (−22.5 %).

**Kept changes on the items both steps listed** (items in the read windows of the first round of both steps):

| Run | Items both steps read | Step 1 kept on them | Step 2 kept on them |
|---|---|---|---|
| e4b en-uk | 4 | 0 | 1 (plus 1 proposed) |
| e4b ru-uk | 6 | 0 | 0 |
| 26b en-uk | 6 | 1 | 2 (plus 1 proposed) |
| 26b ru-uk | 6 | 0 | 1 (equal score) |
| **All** | | **1** | **4** |

The step-1 26b en-uk window lost at the cap is left out.

**Panel** (same sample, seed and scoring as [the baseline panel](#panel); better / same / worse use the 0.25
margin):

| Sheet (A vs B) | n (read, ties) | Reader | Better / same / worse | Mean B − A [95 %] | Kendall τ |
|---|---|---|---|---|---|
| en-uk e4b: baseline app vs step-2 app | 100 (85, 15) | claude-opus | 9 / 60 / 31 | −0.43 [−0.62, −0.25] | 0.636 |
| | | openai-gpt-6.2-sol | 7 / 69 / 24 | −0.21 [−0.34, −0.09] | |
| | | mean | 14 / 52 / 34 | −0.32 [−0.47, −0.17] | |
| en-uk 26b: baseline app vs step-2 app | 100 (84, 16) | claude-opus | 17 / 63 / 20 | −0.06 [−0.21, +0.09] | 0.515 |
| | | openai-gpt-6.2-sol | 13 / 71 / 16 | −0.02 [−0.14, +0.10] | |
| | | mean | 24 / 52 / 24 | −0.04 [−0.16, +0.09] | |
| ru-uk e4b: baseline app vs step-2 app | 100 (76, 24) | claude-opus | 23 / 61 / 16 | +0.09 [−0.06, +0.25] | 0.544 |
| | | openai-gpt-6.2-sol | 15 / 74 / 11 | +0.04 [−0.10, +0.18] | |
| | | mean | 25 / 56 / 19 | +0.07 [−0.07, +0.20] | |
| ru-uk 26b: baseline app vs step-2 app | 100 (48, 52) | claude-opus | 12 / 83 / 5 | +0.10 [+0.00, +0.20] | 0.394 |
| | | openai-gpt-6.2-sol | 9 / 89 / 2 | +0.10 [+0.02, +0.19] | |
| | | mean | 16 / 78 / 6 | +0.10 [+0.03, +0.18] | |
| en-uk e4b: step-2 plain vs app | 100 (98, 2) | claude-opus | 28 / 43 / 29 | −0.05 [−0.26, +0.15] | 0.650 |
| | | openai-gpt-6.2-sol | 25 / 62 / 13 | +0.15 [+0.01, +0.29] | |
| | | mean | 33 / 38 / 29 | +0.05 [−0.12, +0.21] | |
| en-uk 26b: step-2 plain vs app | 100 (94, 6) | claude-opus | 34 / 41 / 25 | +0.08 [−0.14, +0.31] | 0.605 |
| | | openai-gpt-6.2-sol | 27 / 55 / 18 | +0.18 [+0.00, +0.38] | |
| | | mean | 36 / 37 / 27 | +0.13 [−0.06, +0.32] | |
| ru-uk e4b: step-2 plain vs app | 100 (99, 1) | claude-opus | 33 / 48 / 19 | +0.27 [+0.07, +0.46] | 0.561 |
| | | openai-gpt-6.2-sol | 18 / 72 / 10 | +0.08 [−0.06, +0.20] | |
| | | mean | 38 / 42 / 20 | +0.17 [+0.03, +0.32] | |
| ru-uk 26b: step-2 plain vs app | 100 (97, 3) | claude-opus | 28 / 52 / 20 | +0.10 [−0.08, +0.28] | 0.553 |
| | | openai-gpt-6.2-sol | 25 / 65 / 10 | +0.23 [+0.05, +0.40] | |
| | | mean | 34 / 45 / 21 | +0.17 [+0.01, +0.32] | |

**Share scored 2 or less** (of the read pairs; A / B):

| Sheet | claude-opus | openai-gpt-6.2-sol | mean of readers |
|---|---|---|---|
| en-uk e4b: baseline app vs step-2 app | 21.2 % / 43.5 % | 45.9 % / 60.0 % | 21.2 % / 43.5 % |
| en-uk 26b: baseline app vs step-2 app | 11.9 % / 8.3 % | 31.0 % / 29.8 % | 11.9 % / 7.1 % |
| ru-uk e4b: baseline app vs step-2 app | 17.1 % / 18.4 % | 44.7 % / 43.4 % | 15.8 % / 18.4 % |
| ru-uk 26b: baseline app vs step-2 app | 10.4 % / 4.2 % | 33.3 % / 18.8 % | 10.4 % / 2.1 % |

**App over plain, baseline against step 2** (mean of readers, B − A):

| Slice | Baseline (plain vs app) | Step 2 (plain vs app) |
|---|---|---|
| en-uk e4b | +0.48 | +0.05 |
| en-uk 26b | +0.04 | +0.13 |
| ru-uk e4b | +0.17 | +0.17 |
| ru-uk 26b | +0.07 | +0.17 |

The plain arm is not repeatable between runs: the step-2 plain text equals the baseline plain text for only 37 (en-uk
e4b), 56 (en-uk 26b), 38 (ru-uk e4b) and 70 (ru-uk 26b) of 100 ids. The run-to-run variance is large; this is context
for the figures above, not a reason to set a miss aside.

**Equal-score edits** (`equalScoreKeptIds`). Sheet `lean-step2-equal-score-before-vs-after`, 3 edits: 1 exported
(KEPT) and 2 PROPOSED, held for the person and not exported.

| Edit | Outcome | Change |
|---|---|---|
| 26b ru-uk `index_split_000.xhtml:319` | KEPT, exported | a comma added: `будьте ласка мовчіть` → `будьте ласка, мовчіть` |
| e4b en-uk `OEBPS/006_chapter02.html:11` | PROPOSED, held | 4 edits |
| 26b en-uk `OEBPS/006_chapter02.html:11` | PROPOSED, held | 1 edit |

| Reader | Better / same / worse | Mean B − A [95 %] |
|---|---|---|
| claude-opus | 0 / 3 / 0 | +0.00 [+0.00, +0.00] |
| openai-gpt-6.2-sol | 1 / 2 / 0 | +0.33 [+0.00, +1.00] |
| mean | 1 / 2 / 0 | +0.17 [+0.00, +0.50] |

The two proposed edits were kept by the gate at an equal score, but the segment stayed blocked (`still blocked:
sentence-count`), so the text is a proposal and is not in `equalScoreKeptIds`. The one reader "better" is the exported
comma edit.

Notes. (1) The 26b ru-uk shortfall is not more work: step 2 sent the same 66 drafts with fewer prompt tokens (107,346
against 113,277 baseline and 110,700 step 1) and the same output (27,160 against 27,152 and 27,150), but DRAFT took
1,238 s against 1,053 and 1,035. The decode rate in the TRACE log (all calls of the panel run, plain arm included) was
26.4 tok/s against 30.7 (baseline) and 32.3 (step 1); e4b ru-uk shows the same dip (33.4 against 36.1 and 38.6). The two
ru-uk step-2 runs went back to back from 02:56 to about 05:16. Cause of the slower rate: TODO: confirm (thermal or
another load). Not tuned around; the measured value stands. (2) The edit reply did not shrink output per item: many
edits echo a whole sentence or the whole paragraph as `find`, and 9 of 23 edits in the four runs were "no change"
(`find` = `replace`; dropped, logged `Proofread edit not applied: no change`): e4b en-uk 2 of 8, e4b ru-uk 5 of 9, 26b
en-uk 2 of 5, 26b ru-uk 0 of 1. The e4b en-uk proposal held 4 edits, one a 100-character `find`. (3) `PROPOSED` is new
in step 2: in both en-uk runs `OEBPS/006_chapter02.html:11` got edits the gate kept at an equal score, but they were
held as a proposal. (4) Two `length` finishes, both in 26b en-uk and neither flagged: `OEBPS/006_chapter02.html:65`
(`branch=runaway-recovered`) and `OEBPS/008_chapter04.html:11` (`branch=cut-retry`; the second ask finished STOP and was
drafted). No other step-2 run had a `finish=LENGTH`. (5) Refused edits counted from the TRACE logs: e4b en-uk 1
(`006_chapter02.html:37`, script-purity), e4b ru-uk 2 (`index_split_000.xhtml:4` and `:14`, no-gain), 26b 0 and 0. Each
was the only edit of its segment, so no edit was refused inside a segment that was otherwise kept; the `refusedBy`
counts above are complete.

**Pass rule of D15, line by line.**

- Model seconds at least 20 % below baseline on both models: **missed on one panel**. Per panel: e4b en-uk −28.6 %,
  e4b ru-uk −33.1 %, 26b en-uk −28.8 %, 26b ru-uk −17.3 % (missed). Summed per model: e4b −31.3 %, 26b −22.5 %. The
  measured value stands (not tuned); the cause (slower decode rate, 26.4 against 30.7 tok/s) is TODO: confirm.
- 0 chapter-summary calls: **met**.
- 0 `length` finishes ending as a flag: **met**.
- No window lost at the cap: **met** (0 in all four; step 1 lost 1).
- Kept changes not fewer than step 1 on the items both steps listed: **met** (4 against 1).
- 0 FLAGGED with no translation that never had a last draft: **met** (last drafts made 1, 1, 2, 0).
- 0 items for `normalised`, an auto-restored placeholder or a recurring term: **met**.
- Proofread output tokens per item at least 5× below step 1: **missed** in all four runs (1.08×, 0.87×, 1.11×, 1.65×).
  Reported to the owner before group 5. Cause: whole sentences echoed as `find`; 9 of 23 edits had `find` = `replace`
  (note 2).
- Panel app within 0.15 of baseline app on both slices: **missed on en-uk e4b**: step 2 against baseline −0.32
  [−0.47, −0.17] (both readers agree: −0.43 and −0.21), and app over plain fell from +0.48 to +0.05. en-uk 26b met
  (−0.04); ru-uk e4b met (+0.07); ru-uk 26b met (+0.10). Per D15 the miss is reported to the owner, and a follow-up
  change puts the removed blocks back one at a time on the panel.
- Equal-score rule (better must outnumber worse): **met, the rule is kept**. Readers mean better 1 / same 2 / worse 0
  (claude-opus 0/3/0, openai 1/2/0). The evidence is thin: one exported edit.

**Done-when check.** Every D15 figure above has "met" or its measured miss. 0 chapter-summary calls and 0 items for
`normalised`, an auto-restored placeholder or a recurring term are confirmed from `book-run.json` of the four runs. The
equal-score rule is kept (1 better / 2 same / 0 worse). Misses reported to the owner: the en-uk e4b panel, the edit-reply
output size, and the 26b ru-uk model seconds.

**Owner's decisions (2026-12-03).** The 26b ru-uk model seconds are accepted: the saving holds per model (e4b −31.3 %,
26b −22.5 %). The edit-reply output size moves to group 5 as task 5.9 (ask for only the changed words in `find`, never a
no-change edit; measured again on the panel). The en-uk e4b panel miss is fixed by the name checks
(`#name-survey`, −0.05).

### Task 5.9 — the edit asks for only the changed words

**Method.** Code at `b966a6b` (task 5.9: the proofread prompt's edit line asks for the shortest run of words that
changes and says an edit whose `replace` equals `find` is never sent). Run 2026-12-04 with the same slices, dial,
window and command as step 2, on `gemma4:e4b-nvfp4` only. Outputs and TRACE logs are under
`.temporary_context/eval-artifacts/runs/finish-5.9-e4b/<panel>/`. Edits are counted from the TRACE `Proofread reply`
lines.

| | en-uk step 1 | en-uk step 2 | en-uk 5.9 | ru-uk step 1 | ru-uk step 2 | ru-uk 5.9 |
|---|---|---|---|---|---|---|
| proofread calls | 5 | 5 | 7 | 7 | 10 | 13 |
| proofread output tokens | 492 | 457 | 468 | 270 | 445 | 473 |
| items read (outcomes) | 5 | 5 | 7 | 7 | 10 | 13 |
| output tokens per item read | 98.4 | 91.4 | **66.9** | 38.6 | 44.5 | **36.4** |
| target (5× below step 1) | — | — | ≤ 19.7 | — | — | ≤ 7.7 |
| edits sent / `find` = `replace` | — | — | 8 / **2** | — | — | 12 / **5** |
| mean `find` length | whole sentences | whole sentences | 3.6 words | — | — | 2.4 words |
| outcomes | kept 1, refused 2, unchanged 2 | kept 1, proposed 1, refused 1, unchanged 2 | kept 1, proposed 1, refused 2, unchanged 3 | refused 1, unchanged 6 | kept 2, refused 2, unchanged 6 | kept 2, refused 5, unchanged 6 |

**Result: both targets missed.**
- The `find` text is now a few words instead of a sentence.
- Output per item fell 32 % on en-uk and 6 % on ru-uk, not 5×.
- 7 of 20 edits still changed nothing (group 4: 9 of 23). The code drops them, as before.

**Why 5× cannot be reached by wording.** The reply is the JSON edit list, so each edit costs its segment id (about
15 tokens, for example `OEBPS/005_chapter01.html:54`) plus the keys, before any word of `find` or `replace`. An item
with no edit still costs the empty list. At about one edit per item, that floor alone is above the ru-uk target of
7.7 tokens. Reported to the owner with these values.

### Why en-uk e4b fell — the removed blocks are cleared

**Method.** No new model run. Two more blind sheets over the same 100 ids and seed `20261114`, read by the same two
readers: `bisect-en-uk-e4b-baseline-vs-step1` (app arm at `d4b2234` against `a31543f`; 81 read, 19 ties) and
`bisect-en-uk-e4b-step1-vs-step2` (`a31543f` against `5991105`; 69 read, 31 ties). Step 1 still sent the
recently-present card, the dialogue reminder and the earlier-chapter summaries (the baseline TRACE log holds 897 card
lines, 533 summary headings and 432 dialogue reminders; step 2 holds none), so the second sheet isolates their removal.
A noise sheet, `bisect-en-uk-e4b-plain-baseline-vs-step2`, holds the plain arm of the baseline and step 2: the same
prompt (40 of 40 calls checked) gave the same reply in only 13 of 40 calls, so Ollama does not repeat a reply run to run.

| Sheet (A vs B) | claude-opus | openai-gpt-6.2-sol | mean of readers |
|---|---|---|---|
| baseline app vs step-1 app | −0.39 [−0.57, −0.22] | −0.22 [−0.35, −0.10] | −0.30 [−0.45, −0.17] |
| step-1 app vs step-2 app (the three blocks removed) | −0.04 [−0.16, +0.08] | +0.02 [−0.05, +0.09] | −0.01 [−0.10, +0.08] |
| baseline plain vs step-2 plain (noise, same prompt) | +0.09 [+0.01, +0.16] | not read | +0.09 |

**Cause.** The whole drop is in paragraphs that name the book's main character. Of the 100 ids, 21 hold that name;
B − A on baseline against step 2 is −1.71 (claude-opus) and −0.86 (openai) on those 21, and −0.09 and −0.04 on the other
79. From step 1 on, the glossary renders the name as «Гарро», a copy of the names prompt's own example (`Harrow →
Гарроу`), not the sound of the name. The baseline model gave the same reply, but the opening-letter refusal answered it
(`it does not begin the way the name sounds`), the name was left without a target, and the draft wrote the correct
form. Task 3.1 (commit `9433208`, design D8) removed that refusal so a translated nickname is kept; nothing else now
catches a target that shares no sound with its name. 26b gave the correct form in step 2 and is unaffected.

**Verdict.** The recently-present card, the dialogue reminder and the chapter summaries cost no measurable quality on
en-uk e4b (−0.01, inside the noise); they stay removed. The miss is a names regression from group 3, not from group 4.

## Name survey — real name shapes and how the local models spell them

Why: the en-uk e4b miss came from a copied prompt example (`#lean-run-en-uk-e4b-cause`). Before changing the name
checks (design D47), the owner's library was surveyed so the rules rest on real names, not guesses. Raw lists stay in
`.temporary_context/name-survey/` (git-ignored); every example below is invented or generic.

**Step 1 — shapes.** `NameSurveyTest` ran the app's own name scan over 557 books (555 read, 2 refused on import):
96,984 candidate lines, about 36,600 distinct terms.

| Shape | Distinct terms | What they are |
|---|---|---|
| hyphenated | ~1,200 | `X-on-the-Y` places, double surnames |
| three words or more | ~1,260 | `Sir X Y`, `Tower of X`, nicknames |
| apostrophe (`'`, `’`, `ʼ`) | ~330 | `O’X` surnames, invented names |
| accented Latin | ~280 | invented-world names (`ë`, `û`), French and Czech names |
| two alphabets | ~110 | mostly a Latin `i` typed for Cyrillic `і` in Ukrainian books; a few on purpose (Roman numerals, a Latin model code after a Cyrillic word) |
| symbols or digits | ~20 | `&` in company names, digits in nicknames and model codes, combining marks |

Found on the way: drop-cap artefacts (`C APTAIN`, `E VIDENCE`) are listed as names; and about 150 books whose package
says `uk` or `ru` get `en` preselected, because a generated title page is the only document that declares a language
(the evidence rule counts only declaring documents) — reported to the owner.

**Step 2 — the models.** `NameSpellingSurveyTest` sent a stratified sample (234 English, 147 Ukrainian, 87 Russian
terms) through the production suggestion call. Every term is asked as a person with no book context, so the
word-count and copy refusals below are higher than in a run (a place or thing with ordinary words is exempt there).

| Model | Pairs | Answers | Faults of another script | Copied example |
|---|---|---|---|---|
| e4b | en→uk, en→pl, en→de, uk→en, uk→pl, ru→uk | 1,083 | 3 (`Малcolm`, `Бі숍`, `Слэм`) | 0 |
| 12b | en→uk, en→pl, ru→uk | 555 | 0 | 0 |
| 26b | en→uk, en→pl, ru→uk | 555 | 3 (`Етеन्स`, `S웜`, `Hợp`) | 0 |

Two of the six were dropped by today's reader without a retry; the whole-alphabet check of D47 catches all six, and
punctuation must stay free (`«…»` was flagged by a first draft of the check).

**Step 3 — the retry.** The six faults were asked again, three times each, with today's reason and with the
characters named. e4b fixed 10 of 18 with today's words and 14 of 18 with the characters named (quoting no broken
rendering: 11 of 18); 26b fixed 18 of 18 either way. A name still refused stays empty and the drafts' agreement
fills it.

**Decision.** D47: a whole-alphabet check with what the term holds kept, a retry that names the characters, and a
refusal of copied examples; spelling is left to the model.

**Correction — the cause was not a copied example.** The en-uk e4b run with D47's alphabet check (eval history
`20261203-151012-panel-app-gemma4_e4b-nvfp4-panel-en-uk`) gave the hero `Гард`. Replaying its name request on e4b:
as sent `Гард` 4 of 4; without the examples `Гервуард`/`Гард`; without the spelling rule `Гард`; the hero's row alone
`Гарро` 3 of 3; the row alone with thinking on `Пуаро` 3 of 3; the full list with thinking on `Пуаро`, `Гвардійо`,
`Пואро` at 37 s per call against 6 s. So the small model invents the name in a list, with or without an example; the
alphabet check did catch `Еркуль Пuаро`, `Пואро` and `Мефістопelian` in the same run. The owner chose a loose sound
check (D47): on the survey's one-word answers a crude back-transliteration score passes `Пуаро` (0.80) and `Еркюль`
(0.86), fails `Гард` (0.33), `Гарро` (0.36), `Гвардійо` (0.29), and flags 4–7 of about 135 correct answers per model,
mostly translated ordinary words, which the check skips.

**Result with the sound check (task 4.13).** en-uk e4b app arm at `b72bac5` (eval history
`20261203-162431-panel-app-gemma4_e4b-nvfp4-panel-en-uk`) against the baseline app arm at `d4b2234`, sheet
`names-sound-en-uk-e4b-app-baseline-vs-sound` (seed `20261114`, 100 ids, 81 read, 19 ties):

| Reader | Better | Same | Worse | Mean B−A [95 %] |
|---|---|---|---|---|
| claude-opus | 17 | 65 | 18 | −0.01 [−0.15, +0.13] |
| openai-gpt-6.2-sol | 8 | 75 | 17 | −0.09 [−0.18, +0.01] |
| readers mean | 19 | 60 | 21 | **−0.05** [−0.15, +0.06] |

The model still answered `Гард` first; the sound check refused it twice, the row was left empty and the drafts'
agreement wrote `Пуаро` into the glossary. The step-2 miss of −0.32 is gone: −0.05 is within D15's 0.15.

## Consistency pass on whole books

Task 5.8. Two whole local books on `gemma4:e4b-nvfp4`, one English and one Russian source, and the English book again
on `gemma4:26b-mlx`. All three translate into Ukrainian with `--quality balanced --names transliterate --review-names`
on the command line, from a frozen class path (logs and books stay in `.temporary_context/`, git-ignored). The
"before" figures are the INFO line `Consistency before …`, counted after Translate and before the pass. The "after"
figures are the run's rendering report (`renderings agreed=…`), counted when the Proofread stage ends.

| Book · model · seconds | Agreed | Split | Empty | Empty with ≥ 10 uses | 2nd spellings of the top name | Dash · quotes | Fixed · not fixed |
|---|---|---|---|---|---|---|---|
| English · e4b · 11,301 — before | 116 | 5 | 11 | 3 | 0 of 642 | 1 · 1,906 | — |
| English · e4b — after | 118 | 5 | 9 | — | — | 1 · 1,906 | 0 · 6 |
| Russian · e4b · 4,047 — before | 40 | 0 | 1 | 0 | 0 of 284 | 797 · 67 | — |
| Russian · e4b — after | 40 | 0 | 1 | — | — | 797 · 67 | 0 · 0 |
| English · 26b · 15,833 — before | 112 | 7 | 12 | 3 | 0 of 642 | 67 · 1,809 | — |
| English · 26b — after | 114 | 5 | 12 | — | — | 26 · 1,850 | 1 · 8 |

The English e4b row is the run on `0f1b84b`. The Russian run is on `e8188e8`. The English 26b run is on `0f1b84b`:
its dialogue figures come from code before `78b7542`, which only adds lines with a dash after a line break, and none
of that book's quoted paragraphs is such a line. **Fixed** counts paragraphs whose minority spelling was replaced.
**Not fixed** counts minority paragraphs the pass left alone: the person's own text, a locked row, or a case form it
could not pair.

**What the runs changed in the code** (each step seen red first, in `feature/finish-app-for-release`):

1. The first English e4b run swept 114 paragraphs, and most swaps put the dictionary form where the sentence needed
   another case. Now:
   - a swap happens only when the case form pairs;
   - a case form counts with its base spelling;
   - a row is pinned only to a written form that reads as a dictionary form (`e0e3d9d`, `0f1b84b`).
2. The Russian book's dialogue was counted as 0 dash paragraphs, because its dash lines follow a line break inside a
   paragraph. Now a dash opening any line counts (`78b7542`).
3. On the 26b book, one dash line ran from speech straight into narration with no closing dash, and the rewrite put
   the narration inside the quotes. A rewrite to quotes is now refused when the source ends in narration after its
   last closing quote and the rewrite would not (`e8188e8`).

**Readings.**

- **Pinned rows.** The three books pinned 6 rows, not 20:
  - English e4b pinned 4. All 4 were read and are right: each is now held to the spelling the book uses most.
  - English 26b pinned 2. Those were not read row by row: the DEBUG log does not name a pinned row, and the TRACE file
    had rotated past the pass.
  - The Russian book pinned 0.
- **Converted dialogue paragraphs.** 41, all on the 26b book, from dash to the book's quotes:
  - 40 are right, with every word kept (the pass's own word check). 2 of those 40 were first misread by the reading
    script, which counts paragraphs rather than segment ids; checking their lengths proved them right.
  - 1 put narration inside the quotes, which step 3 now refuses.
  - The Russian book is a dash book and converted none of its 67 quoted paragraphs. All 67 are narration that quotes
    a word, a thought or a note, so leaving them is right. The English e4b book had 1 dash paragraph and left it.

**Thresholds.** 80 %, 5 paragraphs and 10 uses are kept. Every split row left after the pass is a real split, not a
missed agreement:
- a stutter;
- a hyphenated case form;
- a spelling variant;
- a title mistranslated as another case (`пана` for Mrs);
- a title key that also matches an ordinary adjective (`general`).

None of these would be fixed by a different constant. The pass is a no-op on a book the model already spells
consistently (the Russian run). The "quotes" count of a dash book includes narration that quotes a word, so it is an
upper bound on quoted speech, not a count of dialogue lines.

## Autonomous path — the run's own Prepare stage on the panel

Task 6.12 (design D1, "Preparation path"). Every figure before this section was taken with **harness preparation**:
the harness asked for the brief, accepted it, ran the names pass and rechecked the narrator before it started the job.
Since task 6.4 the harness starts the job on a new project with defaults and **the run's own Prepare stage** does that
work, as in the window and on the command line. This is the first measurement of that path.

**Method.** Code at commit `37820c4` (`gitDirty false`), run 2026-12-06, on `panel-en-uk` only (the baseline slice of
design D2; `panel-ru-uk` was not run). Same machine, dial (Balanced), window 16,384 and command as the lean run:
`BOOKLOOM_LOG_LEVEL=TRACE scripts/eval-matrix.sh --suite panel --panel panel-en-uk --models "ollama:<model>"`, one run
at a time. Both `book-run.json` files read `preparation: run`; the lean run's have no such field (harness
preparation). Outputs and TRACE logs are under `.temporary_context/eval-artifacts/runs/finish-autonomous-<e4b|26b>/panel-en-uk/`.
The first 26b attempt was lost when the machine ran out of memory (other JVM work beside the 18 GB model); it was
deleted and run again alone. The lean-run columns are step 2 at `5991105` (`#lean-run-step2`). The two runs differ in
more than preparation: groups 5 and 6 (name checks, consistency pass, the edit-only proofread request, the quality and
model defaults) also lie between them, so no quality claim rests on this section alone.

**byKind** (`book-run.json`, calls / seconds). The brief kinds are `BRIEF_SUGGESTION` and `BRIEF_SYNTHESIS`; the names
kinds are `BOOK_KNOWLEDGE`, `NAME_KNOWLEDGE`, `TERM_READING`, `SUGGEST_TARGETS` and `REVIEW_TERMS`. In the run's own
Prepare stage they are calls inside the run.

| Kind | e4b lean run (harness) | e4b run's Prepare | 26b lean run (harness) | 26b run's Prepare |
|---|---|---|---|---|
| BRIEF_SUGGESTION | 4 / 29.0 | 4 / 36.5 | 4 / 49.9 | 4 / 60.9 |
| BRIEF_SYNTHESIS | 1 / 5.0 | 1 / 5.6 | 1 / 8.0 | 1 / 9.7 |
| BOOK_KNOWLEDGE | 1 / 3.5 | 1 / 3.4 | 1 / 4.5 | 1 / 4.7 |
| NAME_KNOWLEDGE | 1 / 4.0 | 1 / 4.4 | 1 / 8.7 | 1 / 8.5 |
| TERM_READING | 18 / 79.6 | 19 / 103.2 | 18 / 141.6 | 19 / 164.1 |
| SUGGEST_TARGETS | 2 / 13.2 | 3 / 14.3 | 1 / 16.5 | 2 / 21.9 |
| REVIEW_TERMS | — | 1 / 3.8 | — | 1 / 5.2 |
| **brief + names** | **27 / 134.3** | **30 / 171.2** | **26 / 229.2** | **29 / 275.0** |
| DRAFT | 127 / 650.2 | 126 / 572.3 | 86 / 773.5 | 82 / 798.4 |
| REPAIR | 10 / 29.7 | 9 / 28.2 | 13 / 53.0 | 14 / 67.4 |
| PROOFREAD | 5 / 15.5 | 7 / 17.7 | 5 / 21.0 | 8 / 41.7 |
| **total model seconds (calls)** | **829.7 (169)** | **789.3 (172)** | **1,076.6 (130)** | **1,182.6 (133)** |
| run minutes | 13.98 | 13.28 | 18.09 | 19.84 |
| flagged segments / written in the source language | 3 / 1 | 2 / 1 | 1 / 1 | 2 / 1 |

The `calls` block of `book-run.json` reads briefSuggestion 6, names 21 → 24 (e4b) and 20 → 23 (26b), translation
unchanged (142 and 104). The Prepare stage makes 3 more names calls than the harness did, one of them `REVIEW_TERMS`,
which the harness never sent. Both briefs came out the same as the lean run's for each model.

**Export report counts** (`book.uk.report.md`, "Counts"):

| | e4b lean | e4b Prepare | 26b lean | 26b Prepare |
|---|---|---|---|---|
| written with a translation | 414 | 414 | 414 | 414 |
| pending, written in the source language | 0 | 0 | 0 | 0 |
| kept as is, nothing to translate | 1 | 1 | 1 | 1 |
| flagged, written with the machine translation | 3 | 2 | 1 | 2 |
| accepted without review | 403 | 402 | 402 | 399 |
| body segments re-opened and verified | 396 | 396 | 396 | 396 |

**Rendering report** (the INFO `renderings agreed=…` line after the Proofread stage; the lean run predates the
consistency pass of group 5 and wrote none):

| Run | Agreed | Split | Empty | Empty with ≥ 10 uses | 2nd spellings of the top name | Dash · quotes | Fixed · not fixed |
|---|---|---|---|---|---|---|---|
| e4b, run's Prepare | 20 | 2 | 3 | 1 | 0 of 70 | 0 · 221 | 0 · 2 |
| 26b, run's Prepare | 22 | 2 | 1 | 0 | 0 of 70 | 0 · 220 | 0 · 1 |

**Panel.** Each sheet was made with `eval-score.py blind --complete` over the same 100 ids as the lean run
(`.temporary_context/eval-artifacts/panel/panel-en-uk/ids.txt`, seed `20261114`) and scored with `eval-score.py panel`.
Readers: `claude-opus` (an agent session of a Claude model) and `openai-gpt-6.2-sol` (`codex exec`, read-only), each
given only `panel.md` and the sheet. Sheets in `.temporary_context/eval-artifacts/panel/sheets/`, scores in
`.temporary_context/eval-artifacts/panel/scores/<sheet>-claude.json` and `<sheet>-openai.json`. Arms and preparation:

| Sheet | A (preparation) | B (preparation) |
|---|---|---|
| `autonomous-en-uk-e4b-app-lean-vs-run` | lean-run app, `5991105` (harness) | app, `37820c4` (run's Prepare) |
| `autonomous-en-uk-e4b-plain-vs-app` | plain, `37820c4` (none: a bare ask) | app, `37820c4` (run's Prepare) |
| `autonomous-en-uk-26b-app-lean-vs-run` | lean-run app, `5991105` (harness) | app, `37820c4` (run's Prepare) |
| `autonomous-en-uk-26b-plain-vs-app` | plain, `37820c4` (none: a bare ask) | app, `37820c4` (run's Prepare) |

Every figure is over 100 paragraphs, ties included; better / same / worse use the 0.25 margin.

| Sheet (A vs B) | n (read, ties) | Reader | Better / same / worse | Mean B − A [95 %] | Kendall τ |
|---|---|---|---|---|---|
| e4b: lean app vs Prepare app | 100 (81, 19) | claude-opus | 33 / 63 / 4 | +0.42 [+0.27, +0.57] | 0.592 |
| | | openai-gpt-6.2-sol | 19 / 78 / 3 | +0.18 [+0.08, +0.28] | |
| | | mean | 34 / 59 / 7 | +0.30 [+0.18, +0.41] | |
| e4b: plain vs Prepare app | 100 (96, 4) | claude-opus | 40 / 51 / 9 | +0.38 [+0.20, +0.56] | 0.488 |
| | | openai-gpt-6.2-sol | 35 / 56 / 9 | +0.34 [+0.19, +0.49] | |
| | | mean | 50 / 38 / 12 | +0.36 [+0.22, +0.51] | |
| 26b: lean app vs Prepare app | 100 (82, 18) | claude-opus | 22 / 62 / 16 | +0.10 [−0.06, +0.27] | 0.607 |
| | | openai-gpt-6.2-sol | 18 / 67 / 15 | +0.02 [−0.12, +0.16] | |
| | | mean | 26 / 55 / 19 | +0.06 [−0.08, +0.20] | |
| 26b: plain vs Prepare app | 100 (95, 5) | claude-opus | 30 / 44 / 26 | +0.09 [−0.11, +0.31] | 0.566 |
| | | openai-gpt-6.2-sol | 29 / 54 / 17 | +0.17 [−0.01, +0.35] | |
| | | mean | 35 / 37 / 28 | +0.13 [−0.04, +0.31] | |

**App over plain, lean run against the run's Prepare** (mean of readers, B − A): e4b +0.05 → +0.36; 26b +0.13 → +0.13.

**Reading.**
- No `app` arm prepared by the run's own Prepare stage is below the lean run's: e4b +0.30 (both readers above 0), 26b
  +0.06 (inside the 0.3 noise band). The "more than 0.15 below" check of the task is **not triggered**.
- The e4b gain is mostly the main character's name. The lean run wrote it as a copy of a prompt example
  (`#lean-run-en-uk-e4b-cause`); this run writes the right form in all 70 paragraphs that hold it (0 second
  spellings), after the name checks of group 5. It is a group-5 effect, not a preparation effect.
- The Prepare stage costs more model time than the harness's preparation: brief and names +36.9 s on e4b and +45.8 s
  on 26b, 3 more calls each. Total model seconds: e4b −40.4 s (fewer DRAFT seconds), 26b +106.0 s (+9.8 %; PROOFREAD
  and REPAIR also rose).

**Done-when check.** The section holds the figures, the commit `37820c4` and the date 2026-12-06; both `book-run.json`
files read `preparation: run`; each sheet was read by both reader families; no `app` arm is more than 0.15 below the
lean run's. Not done: `panel-ru-uk`.

**Owner's reading (final confirmation, changed no gate).** On 2026-12-12 the owner read 20 of the 100 paragraphs of
`autonomous-en-uk-26b-plain-vs-app` (every fifth id), blind, scoring each option from 1 to 5: 19 read, 1 tie not
shown. App better / same / worse = 7 / 7 / 6, mean difference +0.10 (interval −0.30 to +0.50); neither option scored
2 or lower. A sanity check, not a measurement: it agrees with the model readers that the app is not worse than a plain
ask.

## Merge at Max — tried and rejected

Task 7.1 (design D22). The question: at Max on a large model, do two more drafts of a marked paragraph plus one merge
call beat today's proofread windows? **Result: FAIL by rule (b), no gain.** The pass was built (tasks 7.2, 7.3),
measured and reverted (task 7.6). The numbers stay here as tried and rejected.

**Method.** A replayed fork of one run:
- Arm A ran at commit R `13c0dec` (the harness only, no merge code) and recorded every model call.
- Arm B ran at `a8c656d` (the merge pass built as production code, the whole gate green). It made one warm-up call
  before its clock started, then replayed arm A's replies until the Proofread stage started, so both arms share the
  same Translate. Arm B was the production pass, so there is no second run (task 7.5).
- Run 2026-12-06 on one idle machine with `gemma4:26b-mlx` at Max, window 16,384, TRACE logging:
  `BOOKLOOM_MERGE_ARM=a|b scripts/eval-matrix.sh --suite merge --models "ollama:gemma4:26b-mlx"`.
- The two merge slices (git-ignored) were cut from the same owner books as the panel slices, starting where each
  panel slice starts and running about four times as long: en-uk 1,513 story paragraphs, ru-uk 1,465.
- Replay check: arm B replayed every call before Proofread with no digest mismatch. Its pre-Proofread kinds have the
  same calls and tokens as arm A's at about 0 s each (`book-run.json`). The digest tripwire `ReplayDigestsTest` was
  green at both commits.
- Outputs: `.temporary_context/eval-artifacts/runs/merge-26b-a/` and `merge-26b-b/` (with arm B's TRACE log
  `arm-b-test.log`); history runs `20261206-181732-merge-a-…` and `20261206-205836-merge-b-…`.

**Marked paragraphs** (the mark list after Translate, both tiers; rule (a) needs 60):

| Slice | Marked | Doubtful | All marks | Story paragraphs | Share |
|---|---|---|---|---|---|
| en-uk | 20 | 17 | 37 | 1,513 | 2.4 % |
| ru-uk | 11 | 20 | 31 | 1,465 | 2.1 % |
| **both** | **31** | **37** | **68** | **2,978** | **2.3 %** |

**Merges in arm B:**
- 68 merge calls: 136 extra drafts and 68 merges.
- 48 merges kept (en 26, ru 22).
- 20 refused, which then went to their proofread windows. 19 were refused as "still blocked" (the merged text still
  failed acceptance) and 1 as `name-missing`.
- No draft or reply was unusable, and no write was stale.

**Panel.** One sheet over the 68 marked paragraphs, built with
`eval-score.py blind <merge-a> <merge-b> --complete @merge-ids.txt --seed 1` and scored with `eval-score.py panel`:
68 required, 41 read, 27 identical pairs counted as ties. Two readers, each given only `panel.md` and the sheet:
`claude-opus` (an agent session) and `openai-gpt-6.2-sol` (`codex exec`, read-only). Sheet:
`.temporary_context/eval-artifacts/panel/sheets/merge-at-max.md` (key `merge-at-max.key.json`). Scores:
`.temporary_context/eval-artifacts/panel/scores/merge-at-max-claude.json` and `merge-at-max-openai.json`. Every
figure is over 68 paragraphs, ties included; better / same / worse use the 0.25 margin.

| Reader | Better / same / worse | Mean B − A [95 %] | Scores ≤ 2, A → B (of 41 read) |
|---|---|---|---|
| claude-opus | 16 / 37 / 15 | −0.04 [−0.29, +0.21] | 24.4 % → 17.1 % |
| openai-gpt-6.2-sol | 11 / 46 / 11 | +0.00 [−0.24, +0.25] | 36.6 % → 41.5 % |
| **mean** | **17 / 37 / 14** | **−0.02 [−0.25, +0.21]** | 24.4 % → 14.6 % |

Kendall τ between the readers: 0.632 (41 pairs). Averaged over all 2,978 paragraphs of the slices, the gain is
−0.02 × 68 / 2,978 ≈ −0.0005.

**Time** (seconds, `times.json`): T is from the job's start to the Proofread stage's start (arm A, the shared
Translate), and P is the Proofread stage.

| Slice | T | P_A | P_B | Whole A = T + P_A | Whole B = T + P_B |
|---|---|---|---|---|---|
| en-uk | 3,896.7 | 1,373.5 | 1,793.7 | 5,270.2 | 5,690.4 |
| ru-uk | 5,724.6 | 1,778.9 | 2,161.1 | 7,503.5 | 7,885.7 |
| **both** | 9,621.2 | 3,152.4 | 3,954.9 | **12,773.6** | **13,576.1** |

B / A = **1.063** (+6.3 %). The Proofread stage alone took 25.5 % longer.

**Gate (design D22):**
- (a) At least 60 marked paragraphs: 68, **met**.
- (b) Mean gain at least +0.3, with better at least twice worse: −0.02 with 17 / 14, **missed**. Neither reader family
  saw a gain.
- (c) B / A at most 1.15: 1.063, **met**.

**FAIL — rule (b) missed.** The merge was reverted by task 7.6. Max keeps the proofread windows alone.
