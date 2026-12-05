# The blind panel

The suites of [eval-suites.md](eval-suites.md) score protocol and consistency. They cannot say whether a translation
reads well, and a consistently wrong term scores 100 %. The panel measures that: the same sampled paragraphs of a real
book are translated twice by one model, shown to readers in a shuffled, unlabelled sheet, and scored in pairs.

## What the panel is

- **Two slices**, `panel-en-uk` and `panel-ru-uk`, one pinned slice of an owner book each.
- **100 sampled paragraphs per slice.** Body paragraphs of at least 12 words, 50 with direct speech and 50 without,
  drawn once with seed `20261114`. The ids are frozen in `sample.json`; the draw is never repeated, except by the
  one-off `BOOKLOOM_PANEL_DRAW=1` run that makes it (task 1.6 of the change).
- **Two arms, one model.**
  - `app`: the production chain over the whole slice. The paragraph is taken from the export.
  - `plain`: one bare ask per paragraph ("Translate the following text from X into Y. Reply with the translation
    only."), no rules and no context, at the draft's temperature.
- Both arms are written as ordinary eval-history runs, `panel-app` and `panel-plain`, with the panel id as label.

## Where the data lives

| What | Where |
|---|---|
| The slice and the sample (owner data, never committed) | `.temporary_context/eval-artifacts/panel/<id>/book.<ext>` and `sample.json` (`{"seed", "segmentIds": [...]}`) |
| The manifests (committed) | `modules/pipeline/src/test/resources/eval/datasets/<id>/manifest.json`, `ownerData: true`, with the SHA-256 of both files. A changed hash stops the run |
| Sheets, keys, scores | `.temporary_context/eval-artifacts/panel/`; one scores file per reader at `scores/<sheet>-<reader>.json` |

`BOOKLOOM_PANEL_DIR` points at `.temporary_context/eval-artifacts/panel`. The text of a tested book never goes into
the repository, a prompt, a fixture or a results page.

## The reader's rubric

You are shown a source paragraph and two translations, X and Y. Score each from 1 to 5 as a translation a publisher
would print. Judge the Ukrainian text against the source: meaning, names and terms, register and voice, grammar,
and whether it reads like Ukrainian prose and not like a translation.

| Score | Meaning |
|---|---|
| 5 | publishable as it is |
| 4 | publishable after a light touch: one word or one comma |
| 3 | understandable and mostly right, but a person would rewrite part of it |
| 2 | needs rework: a wrong meaning, a wrong name or a broken sentence |
| 1 | unusable: meaning lost, left in the source language, or garbled |

Score X and Y separately, and do not guess which one is which. If you cannot tell, give equal scores.

## How a sheet is read

- A sheet is read by two reader families: an agent session of a Claude model and an agent session of an OpenAI model.
  Each is given only this page and the sheet, never the key.
- The two families decide every gate of the change. No gate waits for a person.
- A sheet holds real-book paragraphs, and the harness never sends book text anywhere by itself. A reading session is
  started by the owner or, on the owner's word (2026-11-15), by the measuring task.
- A reader that runs on this machine starts only after the translating model is unloaded: one model resident at a time.
- Each reader writes one file, `scores/<sheet>-<reader>.json`:

```json
{"reader": "<name>", "scores": {"<caseId>": {"X": 4, "Y": 2}}}
```

- The owner reads once, at the very end: a 20-paragraph subsample of the last sheet, made with
  `eval-score.py blind … --only @subsample.txt` (not with `--complete`). It is recorded as a final confirmation and
  changes no gate.

## What is counted

- The sheet is made with `blind --complete @ids.txt`. Every required id must be in both runs with an output. A missing
  case or output stops the command with the ids named; the run is repeated, never scored short.
- A pair of identical texts is not shown to the readers. The key records it as a tie, and the scorer counts it as
  "same" with difference 0.
- `panel` refuses a scores file that lacks a score for a pair on the sheet.
- Every mean, every better / same / worse count and every "n paragraphs read" is over all required ids, ties included.
  A result page gives that n beside each figure.
- A difference between two runs counts only beyond the noise band of 0.3. Better / same / worse uses a margin of 0.25
  on the B minus A difference of one pair.
- The score of a sheet is meaningful only inside that sheet, so both arms are always on the same one.

## Run it

A is the plain arm and B the app arm, so a positive difference means the app is better. Run from the repository root.

```bash
export BOOKLOOM_PANEL_DIR=$PWD/.temporary_context/eval-artifacts/panel
# 1. Both arms, one model. Add BOOKLOOM_LOG_LEVEL=TRACE for the baseline run: the full log is kept for the replay.
BOOKLOOM_LOG_LEVEL=TRACE scripts/eval-matrix.sh --suite panel --panel panel-en-uk \
  --out-dir .temporary_context/eval-artifacts/runs/panel-en-uk-e4b
# TRACE log of the run: modules/pipeline/build/test-logs/test-<worker>.log. Move it next to the run:
mv modules/pipeline/build/test-logs/*.log .temporary_context/eval-artifacts/runs/panel-en-uk-e4b/

# 2. The required ids, one per line, from the frozen sample
python3 -c 'import json; print("\n".join(json.load(open("'$BOOKLOOM_PANEL_DIR'/panel-en-uk/sample.json"))["segmentIds"]))' \
  > $BOOKLOOM_PANEL_DIR/ids.txt

# 3. The sheet and its key. `latest:` matches the suite and the model only, so pick the panel and the model by a
# history glob. The history folder names the model with ':' and '/' written as '_' (gemma4:e4b-nvfp4 -> gemma4_e4b-nvfp4).
python3 scripts/eval-score.py blind '*-panel-plain-gemma4_e4b-nvfp4-panel-en-uk*' '*-panel-app-gemma4_e4b-nvfp4-panel-en-uk*' \
  --out $BOOKLOOM_PANEL_DIR/sheet.md --key $BOOKLOOM_PANEL_DIR/key.json --seed 1 --complete @$BOOKLOOM_PANEL_DIR/ids.txt

# 4. Give each reader the sheet and this page (never the key); each writes scores/<sheet>-<reader>.json

# 5. Score
python3 scripts/eval-score.py panel --key $BOOKLOOM_PANEL_DIR/key.json \
  --scores $BOOKLOOM_PANEL_DIR/scores/sheet-claude.json $BOOKLOOM_PANEL_DIR/scores/sheet-openai.json
```

Runs after task 6.4 of `finish-app-for-release` are prepared by the run's own Prepare stage (`preparation: run` in `book-run.json`); runs before it were prepared by the harness and have no such field. The recorded baseline stays labelled "harness preparation".

`scripts/eval-matrix.sh --suite panel` checks `BOOKLOOM_PANEL_DIR`, `--panel` and `--out-dir` before it touches a
model. The out dir holds book text, so it must be under `.temporary_context/`. The
default timeout is 24 hours; use one `--out-dir` per model and panel, so two runs never share exports; `BOOKLOOM_EVAL_MODEL` and `BOOKLOOM_EVAL_DIAL` pass through. `panel` prints, per reader
and for the readers' mean, better / same / worse, the mean difference with its 95 % bootstrap interval, and the share of
scores of 2 or less, then the rank agreement between readers.
