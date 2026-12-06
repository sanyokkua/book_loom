# Translation pipeline

How a book goes from import to an exported translation in the current code: the brief, the three run stages
(Prepare, Translate, Proofread), the bounds on every model call, and export.

The decision behind this shape is [ADR-0046](../spec_baseline/adr/ADR-0046-three-stages-one-repair-never-worse.md)
(three stages, one repair, the never-worse gate); the full requirements are the change
[`redesign-translation-pipeline`](../../openspec/changes/archive/2026-11-12-redesign-translation-pipeline/) (`design.md` D2, D8–D16) and
the `translation-pipeline` capability. The canonical diagrams are
[`pipeline.mermaid`](../spec_baseline/specification/diagrams/pipeline.mermaid) (whole book) and
[`chunk-translate-loop.mermaid`](../spec_baseline/specification/diagrams/chunk-translate-loop.mermaid) (one chunk);
the diagrams below are code-level companions and do not replace them.

All classes named here are under `modules/pipeline/src/main/java/ua/bookloom/pipeline/` unless another module is given.

## The flow at a glance

| Step | What happens | Model calls | Where |
|---|---|---|---|
| Import | The book is parsed by `:document` into a skeleton and ordered segments, inline markup masked to `⟦gN⟧` tokens; the content is matched against stored projects so a known book is not imported twice | none | `project/ProjectServiceImpl`, `project/ProjectOpener` |
| Book Brief | Languages, narrator, name policy, quality dial, "Also translate" switches. ✦ Suggest is person-triggered | only on Suggest (`BRIEF_SUGGESTION`, `BOOK_KNOWLEDGE`, `BRIEF_SYNTHESIS`, `FILE_NAME`) | `setup/SetupAssistantImpl`, `setup/BriefSuggester` |
| Names & style | Glossary; the person may run the names pass here before Start, and the model name scan only runs here | when the person asks (`PRESCAN`, `TERM_READING`, `NAME_KNOWLEDGE`, `SUGGEST_TARGETS`, …) | `glossary/NamesPassImpl`, `glossary/GlossaryServiceImpl` |
| Run: Prepare | A deterministic names scan when the glossary is empty; then, in a run from the window or the command line, the brief suggestion on a brief nobody filled and the names pass, each once per project; the style sheet from the brief as stored after them | `BRIEF_SUGGESTION`, `BOOK_KNOWLEDGE`, `BRIEF_SYNTHESIS`, `REVIEW_TERMS`, `TERM_READING`, `NAME_KNOWLEDGE`, `SUGGEST_TARGETS` (never `PRESCAN`) | `run/PrepStage`, `run/PrepModelSteps` |
| Run: Translate | Chunk loop: draft, code repairs, checks, at most one repair, decision, commit | `DRAFT`, `REPAIR` | `run/ChunkRunner`, `heal/*` |
| Run: Proofread | Consistency pass (pin agreed names, the one term sweep, one dialogue style), final audit, narrator inference, deferrals, mark list; then windows at Balanced/Max; the rendering report at the end | `PROOFREAD` (Balanced and Max only) | `proofread/ProofreadStage`, `proofread/ConsistencyPass` |
| Export | Validate each segment, write the book and side files | none | `export/ExportJobImpl` |

Call kinds are the `CallKind` enum in `modules/api/src/main/java/ua/bookloom/api/pipeline/CallKind.java`.

```mermaid
flowchart TD
    IMP["Import: parse, mask, match stored projects"] --> BRIEF["Book Brief: languages, narrator, names, dial"]
    BRIEF --> NAMES["Names and style: glossary<br/>names pass only on request"]
    NAMES --> START["Start translation"]
    START --> PREP["Prepare: code names scan if glossary empty,<br/>brief suggestion and names pass once per project"]
    PREP --> TR["Translate: chunk loop, one repair, commit per chunk"]
    TR --> LAST["Last draft of each segment left with no translation, one commit"]
    LAST --> PASS["Consistency pass: pin agreed names, term sweep,<br/>one dialogue style, no model call"]
    PASS --> AUDIT["Final audit closes Translate"]
    AUDIT --> CODE["Proofread code part: narrator inference,<br/>deferrals settled, mark list"]
    CODE --> DIAL{"Quality dial"}
    DIAL -- "Fast" --> DESK["Marks listed on the review desk, no model call"]
    DIAL -- "Balanced" --> W1["One minimal-edit call per marked window"]
    DIAL -- "Max" --> W2["Marked windows, then a second round over every story paragraph"]
    DESK --> REP["Rendering report counted from the stored texts"]
    W1 --> REP
    W2 --> REP
    REP --> DONE["Run COMPLETED"]
    DONE --> EXP["Export: validate, write book and side files, no model call"]
    TR -. "a stop keeps every committed chunk" .-> EXP
```

A run is COMPLETED only after Proofread (`run/StageRunner`). A run stopped during Translate still counts the narrator's
forms over what it decided but runs no audit and no Proofread; Continue resumes whichever stage has work. Translate has
work while a segment is pending and while a flagged segment with no translation still waits for its one last draft
(`ReviewCounts.awaitingLastDraft`), so a run stopped inside the last drafts offers Continue and the next run makes only
the drafts still missing. A stopped or partial run can still be exported; untranslated segments stay in the source
language.

## Prepare

`run/PrepStage` runs first and is code only:

- **Style sheet.** `prompt/StyleSheet.of(brief)` derives the style guidance from the brief, with its SHA-256 so a run can
  tell whether it changed. Every draft and repair carries it.
- **Names scan.** When the glossary is empty, the deterministic `glossary/FrequencyScan` proposes names (capitalised
  words and runs that recur away from sentence starts), grouped by word forms. No recurring-term list is written. The model scan never runs inside a run.
- **Narrator hint.** `narrator/NarratorDetector` reads first-person pronoun shares per chapter from the source; the
  hint never changes the brief.

Then `run/PrepModelSteps` asks the model, in a run whose request sets `modelPrepare` (the window and the command line
do; the tests' short requests do not), for what the project has not finished (`Project.prepare()`):

- **Brief.** On a brief nobody filled (no genre, voice, audience; neutral register; no narrator; nothing marked
  likely) the run asks for the brief suggestion and writes it by the Book Brief's own Apply rule
  (`BriefMerge.apply`), with the step's mark in the same save. A brief the person filled is left alone and marked.
- **Names.** The names pass runs as the Names & style button runs it (the model checks the code's candidates, reads
  the frequent ones and suggests renderings), without the model name scan; its result and the mark are one write.
  The narrator's pending quotes are then checked again against the glossary.

A stop or a pause ends a step with nothing written, and the step starts again from its first call. An error the
provider's retry rule calls retryable pauses the run as a draft's does. Any other error is one WARN line; the step is
marked finished by a save of its own and the run goes on with the code scan's names. The run then reads the project
again and builds the style sheet, the frame and the settings from the brief as stored, so the first draft carries what
Prepare wrote. The run log holds `prepare brief=… names=…` (`run`, `skipped` or `failed`).

## Translate

The job (`TranslationJobImpl`, single job thread) walks the pending segments in reading order, starting at the first
pending segment of the stored project.

### Chunks and batches

- `run/ChunkPlanner` packs each unit's pending segments with `chunk/ChunkPacker`: a chunk closes when the next segment
  would exceed the **current-part budget** of the model's tier (`context/WindowBudgets`), and also **at a chapter
  boundary**, so no batch spans two chapters. A segment larger than the budget alone is split (`chunk/OversizedSplit`).
  Token counts are character-based estimates (`chunk/TokenEstimator`).
- Drafts go out as **one flat JSON batch format**, `{"items":[{"id","target"}]}` (`batch/BatchDrafter`,
  `batch/BatchPromptBuilder`, `batch/BatchReplyParser`). The starting batch size is the model profile's `batchSize`
  (`ModelProfile.DEFAULT_BATCH_SIZE` is 2 for an unknown model; the built-in Gemma rows use 2 or 4).
  `chunk/BatchSizeController` halves on a wrong, missing or merged id and grows back one item after a clean streak,
  never above the start size.
- Two or more missing ids get one format re-ask; an id never returned gets a batch of one. These do not count as the
  repair.
- A single draft whose reply was cut off by length and holds text is sent once more with seed 8191 and twice the
  output cap, never above half the window (`DraftReplies`, `SegmentTranslator.send`); a second cut flags it
  `validation`. A blank cut reply is flagged `emptyCompletion` with no retry, and batch, repair and proofread replies
  get no such retry.

### Before the model sees a segment

- **Verbatim, no call** (`heal/VerbatimRule`): a segment whose visible text is nothing (`NO_TEXT`), only a locked name
  (`LOCKED_TERM`), only digits and symbols (`SYMBOLS`), an upper-case Roman numeral, a single character, or a
  one-letter-symbol formula is kept as it is. Invisible text never becomes a segment in the first place (`:document`).
- **Translation memory** (`run/MemoryReuse`, `memory/TranslationMemory`): an entry keyed by the segment's source hash
  and its two neighbours' hashes is reused without a draft, but only after it passes the same gate and checks as a
  draft. Near matches (85 % similarity) become hints. See [context-glossary-memory.md](context-glossary-memory.md).
- **Protected spans** (`memory/ProtectedSpans`): locked glossary names and kept foreign runs are hidden behind extra
  tokens so the model cannot misspell or translate them; they are put back through a hard gate.
- **Context**: one `context/ContextBuilder` plans every call from the book map. See
  [context-glossary-memory.md](context-glossary-memory.md).

### After the reply: code repairs, then checks

1. Protected spans and placeholders are restored; `ControlCharacterMapper` maps control codes a model wrote for quote
   marks or dashes back to real marks when their place is unambiguous; lost formatting marks are put back by code.
2. `typography/TypographyNormalizer` fixes apostrophes, ellipses, the target language's quotes and spacing; stress marks
   are stripped (`typography/StressStrip`). These are code repairs, not model calls.
3. `qa/QaEvaluator` runs the hard gates, the soft checks and the deterministic text checks. Each finding has a level:
   **BLOCK**, **REPAIR** or **NOTE** (`qa/CheckLevel`, read through `qa/CheckLevels`). The catalogue is in
   [quality-gates.md](quality-gates.md).

### Acceptance, the one repair and the never-worse gate

`heal/AcceptanceRule` accepts a text when every hard gate passes, no soft check failed outright and no BLOCK finding is
left. There is no score threshold. `heal/OneRepair` decides the fixing call:

- **Balanced and Max** (`RepairMode.ONE`): any BLOCK or REPAIR finding earns exactly **one** `REPAIR` call that names
  every defect with its quoted span.
- **Fast** (`RepairMode.MARKS_ONLY`): no repair; only a text whose formatting marks the code could not restore is
  drafted once more, plainly.
- A repaired text replaces the draft only if it passes the hard gates **and** `qa/NeverWorse.judge` keeps it.

```mermaid
flowchart TD
    D["Draft restored and checked"] --> Q{"Any BLOCK or REPAIR finding?"}
    Q -- "no" --> OUT
    Q -- "yes" --> M{"Dial"}
    M -- "Balanced or Max" --> R["One REPAIR call naming every defect"]
    M -- "Fast" --> L{"Formatting marks still lost?"}
    L -- "yes" --> RD["One plain re-draft"]
    L -- "no" --> OUT
    R --> G{"Hard gates pass and NeverWorse keeps it?"}
    RD --> G
    G -- "yes" --> NEW["New text stays"]
    G -- "no" --> OLD["Draft stays"]
    NEW --> OUT{"Findings left on the text that stays"}
    OLD --> OUT
    OUT -- "a BLOCK finding" --> FL["FLAGGED: review desk, Proofread tier 1"]
    OUT -- "REPAIR findings only" --> PM["ACCEPTED with a proofread mark"]
    OUT -- "NOTE findings only" --> AM["ACCEPTED with an audit mark"]
    OUT -- "none" --> AC["ACCEPTED"]
```

A provider error answered on a repair call is routed like any other call error (below); a reply the model kept
repeating (`repeat-limit`) or a passage that does not fit the window flags the segment at once instead of pausing.

### Per-chunk loop in code

```mermaid
flowchart TD
    C["ChunkPlanner: next chunk within budget and chapter"] --> V{"VerbatimRule matches?"}
    V -- "yes" --> KEEP["Kept as is, no call"]
    V -- "no" --> TM{"MemoryReuse: context match passes checks?"}
    TM -- "yes" --> DEC
    TM -- "no" --> PLAN["ContextBuilder plans the call"]
    PLAN --> BD["BatchDrafter: one JSON batch, size from profile"]
    BD --> PARSE{"Every id back once?"}
    PARSE -- "two or more missing" --> RE["One format re-ask, then batches of one"]
    RE --> FIX
    PARSE -- "yes" --> FIX["Restore spans and marks, typography, control codes"]
    FIX --> QA["QaEvaluator: findings with levels"]
    QA --> HEAL["OneRepair and NeverWorse"]
    HEAL --> DEC["Decision per segment"]
    KEEP --> COMMIT
    DEC --> COMMIT["One transaction: records, snapshots, memory, deferrals, new names"]
    COMMIT --> C
```

### The last draft

When no segment is pending, `run/LastDrafts` makes one more single draft of each segment that ended FLAGGED with no
machine target, no edit and no review by the person, and no last draft before (`SegmentRecord.isAwaitingLastDraft`),
in reading order and before the final audit, so a paragraph the checks refused is not written in the source language
when the model can translate it. Each draft is the run's own single draft planned over the window, names and memory
that paragraph would see now, sent with the seed `ChatRequests.LAST_DRAFT_SEED` (16381, not the retry seed 8191, which
the cut-off retry and the example-copy re-ask may already have used on the same request), decided by the checks and the
acceptance rule with no repair call, and stored with the path `LAST_DRAFT` whatever the outcome. An accepted draft makes
the segment ACCEPTED. One the checks refuse stays FLAGGED and keeps its text as the machine target when it restores and
none of `language-identity`, `refusal`, `locked-term`, `kept-run`, `protocol-leak`, `echo`, `script` and `repetition`
failed (`heal/MachineTarget.ofLastDraft`); a lost sentence, length, number or name finding leaves a text a reader can
read, which is written and listed on the review desk. A draft that leaves no machine target keeps whichever refused
reply export would write (`export/RefusedReplies`, the one rule export reads): the earlier one when the new one would not
be written, so a last draft never adds a paragraph to the untranslated count. The record is built on the segment's
record as the store holds it once the draft is decided (`run/LastDraftRecords`): the run may pause while the call is
out, and a segment the person edited, reviewed or skipped meanwhile keeps what the person made of it and gets no last
draft. The run's totals count a last draft only by moving its segment from flagged to accepted (`RunRecorder.lastDrafted`),
and the Translating screen does not count it as a new Proofread mark. The last drafts are committed in one transaction
(`PendingCommit` lets a `LAST_DRAFT` record replace the flagged one this run stored; every pause flushes before it
waits), and a stop or pause between two of them keeps what was decided: the next run drafts only the segments that
still wait. The replay that measured the step is in
[results-finish-release.md](../evaluation/results-finish-release.md#last-draft).

### What a chunk commit stores

A chunk's decisions are committed in **one transaction** (`run/PendingCommit`, `run/RunRecorder`, the `CheckpointPort`
in `:api`): the segment records with their status (`SegmentStatus`: `PENDING`, `ACCEPTED`, `FLAGGED`; `REVISED` comes later from a person's edit or a kept
Proofread rewrite), each draft's context snapshot (`ContextSnapshot`), the translation-memory entries of accepted segments, new deferrals,
new names, and the run record. A record already committed is never committed again, so an edit the person saved while
the run was paused is not overwritten. After a restart the undecided chunk is drafted again.

Also recorded during the run:

- **Deferrals** (`proofread/DeferralRegister`, `DeferralReason`): `TERM` when a pinned or locked rendering changes after
  segments used the old one; `GENDER_UNKNOWN` for a character with no gender yet; `GENDER_CHANGED` when an enforced
  gender arrives later; `PROOFREAD` for a kept rewrite that must wait as a proposal. Every glossary writer goes through
  `DeferralRegister.changed`, so no path records one kind and misses the other.
- **Name spellings** are learned from decided pairs with no model call (`lexicon/CooccurrenceLearner`, `run/TermLearning`): a name with no target gets the spelling the book used as a suggestion.

## Proofread

`proofread/ProofreadStage` runs at **every** dial once the last chunk is decided:

1. **Consistency pass** (`proofread/ConsistencyPass`, `quality-gates.md#the-consistency-pass`): with no model call, the
   rows the book agrees on are pinned, their other spellings are replaced through the one **term sweep**
   (`proofread/TermSweep`: each open `TERM` deferral's old rendering is replaced by code, whole-word for locked
   entries, form by form for pinned ones, never for suggested ones; a segment the person edited or reviewed gets a
   proposal), which
   also carries out the person's renames, and the book gets one dialogue style. A stop is honoured between its steps.
2. **Final audit** (`run/RunAudit`, `audit/FinalAudit`): the cheap checks again over every accepted segment no person
   reviewed, on the text the pass left; its doubts become audit marks. It is not rerun after Proofread.
3. **Narrator inference** (`narrator/NarratorInference`): an unstated first-person narrator's gender is inferred from the
   decided past-tense forms once enough agree.
4. **Deferrals settled by code**: no mismatch means resolved with no call.
5. **Mark list** (`proofread/MarkList`, `proofread/MarkDetectors`): tier 1 = FLAGGED segments, REPAIR findings left
   after the repair, deferrals whose fact arrived; tier 2 = NOTE findings, audit doubts and the detectors' doubts. A
   repair code already made is no mark: a LOW `normalised` note (typography) and a LOW `placeholder` note ("Markup
   auto-restored") are skipped, and a pinned title row (`Mr` → `пан`) is no missing name form when the translation
   drops it. A machine text the person already reviewed is never listed. Nothing is stored; the list is read from the
   records.

When the stage ends, after its last stored change (a proofread edit included), the stored texts are counted into the
run's rendering report (`JobReport.renderingReport`, `quality-gates.md#the-rendering-report`); it is never stored.

Then by dial (`dial/DialParameters`):

| Dial | Translate | Proofread |
|---|---|---|
| Fast | draft + free checks; no fixing call except one re-draft for lost marks | code only; the marks go to the review desk |
| Balanced | + the one repair | + one minimal-edit `PROOFREAD` call per marked window (tiers 1 and 2) |
| Max | as Balanced | + a second round over every story paragraph |

Windows (`proofread/ProofreadWindows`) merge nearby marks up to the profile's batch size, with one read-only neighbour
each side. The reply is a list of edits, `{"edits":[{"id","find","replace"}]}` (`{"edits":[]}` for none); an edit
applies only when its `find` occurs exactly once in the current text (exact, case-sensitive), and an edit of a
read-only neighbour, or a reply with no edit list, changes nothing. A segment's edits are applied one at a time in
reply order, each judged on its own by `NeverWorse` against the text the kept edits before it left
(`proofread/WindowVerdicts`), so a refused edit never discards a kept one; only the text the kept edits leave is
stored. Known limit: a later `find` copied from the original text may miss when the typography gate normalised a kept
edit before it, and that edit is then dropped. A kept rewrite on
an ACCEPTED segment makes it `REVISED` and stores the text before; a rewrite of a person's edit or of a FLAGGED segment
it does not unblock becomes a proposal. Each window stores a `ProofreadVerdict` with a fingerprint, so a resumed run
skips windows already read with the same inputs.

**Merge at Max on a large model** (`proofread/MergePass`, design D22): when the dial is Max and the model profile's
tier is `LARGE`, each marked paragraph (both tiers of the mark list) that the machine still owns and that holds no
proofread verdict yet is handled before round 1. It gets two more single-paragraph drafts (the app's own draft request,
temperatures 0.2 and 0.4, two new seeds) and one `MERGE` call with the run's system part. That call sees the source and
three numbered drafts: the stored text first, then the two new ones. A paragraph with an open deferral is left to its
window, which settles it. The merged text is kept when it passes the hard gates, is left with no BLOCK finding, and adds no BLOCK or REPAIR finding the current text lacks,
counted one for one by check, severity and note (`NeverWorse.addedDefects`); there is no score rule, and the final
audit's number and negation doubts are not applied (an accepted limit). A kept merge replaces the machine text with
its fresh findings and becomes `REVISED`. Its `ProofreadVerdict` is KEPT with the fingerprint `m:…` and
the reason "merged", and it keeps the text before, so Undo proofread restores it. A kept merge is in no window of
round 1 or round 2, and a Continue does not merge it again. A refused merge, or one whose draft or reply was unusable,
keeps the text. It stores a REJECTED verdict "merge refused: <check>", is read in its round-1 window as without the
merge, and that window's verdict then replaces the note; the refusal stays in the log (`Merge refused … veto=…`) and
in the pass's end line. At Fast, at Balanced, and at Max on a small model no merge call is made.

## Review modes and the review desk

The **quality dial** (Fast / Balanced / Max) decides only the fixing call and how far Proofread reads. The **review
mode** (`ReviewMode`: Unattended, Assisted, Manual; a setting and a launch flag) decides only when a run pauses. They
are independent.

| Review mode | Pauses |
|---|---|
| Unattended | never for review |
| Assisted | on a flagged segment and on an error |
| Manual | after every segment, on a flagged segment and on an error |

The review desk (`review/ReviewDeskImpl`, `review/SegmentActions`, `review/RetryDraft`) offers accept, edit, revert,
skip, apply a proposal, Changed by proofread, Undo proofread and Try again; Try again rebuilds the context from the
current glossary and settings. Every action is checked against the segment status machine and writes one record.

## Bounded calls, pauses and recovery

| Bound | Value / rule | Where |
|---|---|---|
| Output cap | every translate-family call states an expected length and a hard cap sized from the source and the pair's `outputRatio` | `prompt/OutputLimit`, `context/OutputReserve` |
| Timeout per kind | helper calls 2 min (longer for a model that always thinks); others `max(provider timeout, min(600 s, 0.5 s × expected tokens))` | `:llm` `http/RequestTimeouts`, `:api` `llm/CallLimits` |
| Streaming idle gap | an Ollama stream silent for 60 s (or the shorter provider timeout) counts as stalled | `CallLimits.STREAM_IDLE` |
| Retry | at most 3 requests per logical call, at most 2 timeouts; a timed-out retry gets a new seed and a lower cap | `:llm` `retry/RetryPolicy` |
| Stall watchdog | ends a call held 1.5× its timeout (15 min if it has none), or after 20 min with no decided segment and no answered Proofread call | `StallWatchdog` |
| Single flight | every model call holds one fair permit | `:llm` `gate/InferenceGate` |

When a call returns an error, `run/PauseDecider` routes it by `ErrorCode`: flag the segment and go on, end Cancelled
(the person stopped), pause (or fail when pausing on errors is off), or fail with `internal`. A step that pauses twice is
flagged and the run goes on. A paused run can **skip** the failing segment; **resume** continues at the call that
failed. For outages (unreachable, 5xx, 429, timeout) `UnattendedRecovery` probes the provider on `RecoverySchedule`
(15 s, 30 s, 1, 2, 5 min, then every 10 min, giving up waking after 12 h); a person's Retry now, Skip or Resume ends
the wait at once. An unloaded model is woken at most 6 times.

## Export

`export/ExportJobImpl` makes **no model call**. It:

- checks the destination (`export/DestinationChecks`, `ExportPreflight`) and asks before replacing a file;
- takes each segment's effective target; a FLAGGED segment with no usable target falls back to the source
  (`export/EffectiveTargets`, `export/Fallbacks`);
- reassembles through `:document`'s placeholder gate and re-opens the written book to compare each segment's markup
  (`export/SegmentVerification`);
- writes the chosen side files (`export/SideFiles`): glossary CSV, bilingual HTML (`BilingualHtml`), quality report
  (`QualityReport`), each through a temporary file and a move;
- reports the stored Proofread summary and banners for open work (Proofread stopped early, segments waiting on a fact,
  segments written in the source language, a translating, partial or empty book).

The command line (`modules/app/src/main/java/ua/bookloom/app/bootstrap/TranslateLauncher.java`) refuses an existing
destination before any model call, runs unattended with the same outage recovery, and writes what a stopped run
translated; `scripts/e2e-fixture.sh` drives it end to end.

## See also

- [context-glossary-memory.md](context-glossary-memory.md) — what each call sees
- [llm-providers.md](llm-providers.md) — how a call reaches a model
- [quality-gates.md](quality-gates.md) — the check catalogue and NeverWorse
- [../evaluation/README.md](../evaluation/README.md) — how changes to this pipeline are measured
- [../architecture/overview.md](../architecture/overview.md) — modules and layering
- [ADR-0046](../spec_baseline/adr/ADR-0046-three-stages-one-repair-never-worse.md),
  [02_TRANSLATION_WORKFLOW.md](../spec_baseline/specification/01_Product/02_TRANSLATION_WORKFLOW.md),
  [12_PROMPT_CATALOG.md](../spec_baseline/specification/01_Product/12_PROMPT_CATALOG.md)
