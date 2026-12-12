# Translation pipeline

*How a book goes from import to an exported translation: the three run stages (Prepare, Translate, Proofread), the
quality setting, review, pausing, and export. For anyone who wants to know what happens to their book, and why.*

The shape is "three stages, one repair, never worse" (ADR-0046). Classes named here are under
`modules/pipeline/src/main/java/ua/bookloom/pipeline/` unless another module is given.

## The run at a glance

| Step | What happens | Model calls |
|---|---|---|
| Import | The book is read into a fixed skeleton and an ordered list of paragraphs (segments). Inline markup such as italics is hidden behind tokens like `⟦g0⟧`. A book already stored is recognised and not imported twice. | none |
| Book Brief, Names & style | Optional, by hand: languages, narrator, name policy, quality, and the glossary of names. | only when the person asks |
| Prepare | Whatever the person left undone: a code scan for names, the brief suggestion, the names pass. | the brief and names steps each run to completion once per project; either can make several model requests |
| Translate | Paragraphs go to the model in small batches; code checks every reply; at most one repair call per paragraph. Saved chunk by chunk. | drafts and repairs |
| Proofread | A consistency pass by code, then, at Balanced and Max, the model re-reads the paragraphs that were marked. | proofread calls (Balanced, Max) |
| Export | The book is put back together in its own format. | none |

```mermaid
flowchart TD
    IMP["Import: read the book, hide inline markup behind tokens"] --> BRIEF["Book Brief and Names and style: optional, by hand"]
    BRIEF --> START["Start, or Translate automatically from Import"]
    START --> PREP["Prepare: code name scan if the glossary is empty,<br/>brief suggestion and names pass if not done yet"]
    PREP --> TR["Translate: chunk by chunk, one repair, saved per chunk"]
    TR --> LAST["Last draft of each refused paragraph left without a translation"]
    LAST --> PASS["Consistency pass: pin agreed names, term sweep,<br/>one dialogue style, no model call"]
    PASS --> AUDIT["Final audit: cheap checks once more"]
    AUDIT --> CODE["Narrator inference, deferrals settled, mark list"]
    CODE --> DIAL{"Quality"}
    DIAL -- "Fast" --> DESK["Marks listed on the review desk, no model call"]
    DIAL -- "Balanced" --> W1["One small-edit call per marked window"]
    DIAL -- "Max" --> W2["Marked windows, then a second round over every story paragraph"]
    DESK --> REP["Rendering report counted from the stored texts"]
    W1 --> REP
    W2 --> REP
    REP --> DONE["Run completed"]
    DONE --> EXP["Export: check, write the book and side files, no model call"]
    TR -. "a stop keeps every saved chunk" .-> EXP
```

## One paragraph through the run

An invented English paragraph, translated into Ukrainian:

> Mara opened the *old* door. "Who is there?" she whispered.

1. **Import.** The italics become tokens: `Mara opened the ⟦g0⟧old⟦g1⟧ door. "Who is there?" she whispered.`
2. **Prepare.** The code scan finds `Mara`: a capitalised word that recurs away from sentence starts. The names pass
   asks the model to read a few passages with `Mara`; it answers that Mara is a woman, and suggests `Мара`.
3. **Translate.** The draft request carries the glossary row `Mara → Мара (character, female)`, the paragraph before
   with its translation, and the next paragraph. The model answers
   `{"items":[{"id":"1","target":"Мара відчинила ⟦g0⟧старі⟦g1⟧ двері. \"Хто там?\" — прошепотіла вона."}]}`.
4. **Code repairs and checks.** Typography turns the straight quotes into `«Хто там?»`. Every check passes: the tokens
   came back, the letters are Ukrainian, the name is spelled as in the glossary. The paragraph is ACCEPTED with no
   repair call. Had the model written `Мара открыла`, the alphabet check would have found `ы` and the paragraph would
   get its one repair.
5. **Consistency pass.** If one other paragraph wrote `Марра`, it is changed to `Мара` by code.
6. **Proofread.** Nothing is marked on this paragraph. Balanced skips this unmarked passage; Max can reread it in the
   second round.
7. **Export.** The tokens become italics again; the EPUB is written.

## Prepare

The Prepare stage settles what the run needs before the first draft. The code part always runs (`run/PrepStage`):

- **Style sheet.** The style guidance is derived from the brief once. Every draft and repair carries it.
- **Names scan.** When the glossary is empty, `glossary/FrequencyScan` proposes names: capitalised words and runs that
  recur away from sentence starts, grouped by word forms.
- **Narrator hint.** `narrator/NarratorDetector` reads the share of first-person pronouns per chapter. The hint is
  shown; it never changes the brief.

Then, in a run from the window or the command line, `run/PrepModelSteps` does the two model steps the person has not
done yet. Each step runs to completion once per project and can make several model requests:

- **Brief suggestion.** On a brief nobody filled, the model reads a few passages and suggests genre, voice and
  audience. They are applied by the same rule the Book Brief's Apply button uses. A brief the person filled is left
  alone; a narrator only preselected from the narration (marked likely) is not a filled brief, and the suggestion
  keeps its person.
- **Names pass.** The same pass the Names & style screen runs: decide which candidates are names, ask what the model
  knows of each, suggest renderings, check them by rule
  ([context-glossary-memory.md](context-glossary-memory.md#the-names-pass)).

Why inside the run: a person who drops a book and presses Translate should get the same quality as one who filled
every screen first. So Start asks no questions.

A stop or a pause ends a step with nothing written; the step starts again from its first call. An error the provider
may recover from pauses the run, as a draft's error does. Any other error is one WARN line, the step is marked done,
and the run goes on with the names the code scan found. The run then reads the project again, so the first draft
carries what Prepare wrote. The run log holds one line `prepare brief=… names=…` (`run`, `skipped` or `failed`).

## Translate

The job (`TranslationJobImpl`, one job thread) walks the pending paragraphs in reading order.

### Chunks and batches

- **Chunks.** `run/ChunkPlanner` packs paragraphs into chunks. A chunk closes when the next paragraph would exceed the
  model's budget for the current part (`context/WindowBudgets`) and at every chapter boundary, so no batch spans two
  chapters. A paragraph larger than the budget alone is split at sentence ends (`chunk/OversizedSplit`) and its pieces
  drafted one by one (`PieceDrafter`); a piece whose reply is still unusable after its re-ask is cut once more into
  parts of about half its size, so one unreadable reply does not leave the paragraph untranslated. Token counts are
  estimates from character counts (`chunk/TokenEstimator`).
- **Batches.** Drafts go out as one JSON batch (`batch/BatchDrafter`, `batch/BatchReplyParser`). The batch size comes
  from the model's profile; an unknown model gets 2. `chunk/BatchSizeController` halves the batch after a wrong,
  missing or merged id and grows it back one item after a clean streak, never above the start size. Why small
  batches: a model that loses an item then loses little. A reply looks like this:

  ```json
  {"items":[{"id":"1","target":"Мара відчинила двері."}]}
  ```

  The `id` ties each translated item back to its source paragraph, so a reply with a lost or swapped item is
  detected.
- **Missing items.** Two or more missing ids get one format re-ask; an id still missing gets a batch of one. These do
  not count as the repair.
- **Cut replies.** A single draft cut off by the length cap is sent once more with another seed and twice the cap,
  never above half the window. A second cut flags it. A blank reply is flagged with no retry.

### Before the model sees a paragraph

- **Kept as it is, no call** (`heal/VerbatimRule`): a paragraph with no visible text, only a locked name, only digits
  and symbols, a Roman numeral, a single character, or a short formula.
- **Translation memory** (`run/MemoryReuse`): the same source with the same two neighbours reuses its stored
  translation, but only after it passes the same checks as a draft.
- **Protected spans** (`memory/ProtectedSpans`): locked names and kept foreign passages are hidden behind tokens so the
  model cannot misspell them; code puts them back.
- **Context**: `context/ContextBuilder` plans every call
  ([context-glossary-memory.md](context-glossary-memory.md)).

### After the reply: code repairs, then checks

1. Tokens are put back; control codes a model wrote instead of quotes or dashes are mapped to real marks
   (`ControlCharacterMapper`); lost formatting marks are restored when their place is clear.
2. Typography is fixed by code: apostrophes, ellipses, the target language's quotes, spacing; stress marks are removed
   (`typography/TypographyNormalizer`).
3. `qa/QaEvaluator` runs the checks. Each finding has a level: **BLOCK**, **REPAIR** or **NOTE**
   ([quality-gates.md](quality-gates.md)).

### Acceptance, the one repair and the never-worse gate

A text is accepted when every hard check passes and no BLOCK finding is left (`heal/AcceptanceRule`). There is no
score threshold. `heal/OneRepair` decides the fixing call:

- **Balanced and Max:** any BLOCK or REPAIR finding earns exactly **one** repair call. It names every defect and quotes
  the words.
- **Fast:** no repair. Only a text whose formatting marks code could not restore is drafted once more.
- **Never worse:** the repaired text replaces the draft only if it passes the hard checks and `qa/NeverWorse` keeps
  it. Why one repair and not a loop: almost nothing improves a poor first draft, and each extra call costs time
  (measurements in [results-finish-release.md](../evaluation/results-finish-release.md)).

```mermaid
flowchart TD
    D["Draft restored and checked"] --> Q{"Any BLOCK or REPAIR finding?"}
    Q -- "no" --> OUT
    Q -- "yes" --> M{"Quality"}
    M -- "Balanced or Max" --> R["One repair call naming every defect"]
    M -- "Fast" --> L{"Formatting marks still lost?"}
    L -- "yes" --> RD["One plain re-draft"]
    L -- "no" --> OUT
    R --> G{"Hard checks pass and NeverWorse keeps it?"}
    RD --> G
    G -- "yes" --> NEW["New text stays"]
    G -- "no" --> OLD["Draft stays"]
    NEW --> OUT{"Findings left on the text that stays"}
    OLD --> OUT
    OUT -- "a BLOCK finding" --> FL["FLAGGED: review desk, first in the mark list"]
    OUT -- "REPAIR findings only" --> PM["ACCEPTED with a proofread mark"]
    OUT -- "NOTE findings only" --> AM["ACCEPTED with an audit mark"]
    OUT -- "none" --> AC["ACCEPTED"]
```

A reply the model kept repeating, or a passage that does not fit the window, flags the paragraph at once instead of
pausing the run.

### Per-chunk loop in code

```mermaid
flowchart TD
    C["ChunkPlanner: next chunk within budget and chapter"] --> V{"VerbatimRule matches?"}
    V -- "yes" --> KEEP["Kept as is, no call"]
    V -- "no" --> TM{"MemoryReuse: a match that passes the checks?"}
    TM -- "yes" --> DEC
    TM -- "no" --> PLAN["ContextBuilder plans the call"]
    PLAN --> BD["BatchDrafter: one JSON batch, size from the profile"]
    BD --> PARSE{"Every id back once?"}
    PARSE -- "two or more missing" --> RE["One format re-ask, then batches of one"]
    RE --> FIX
    PARSE -- "yes" --> FIX["Restore spans and marks, typography, control codes"]
    FIX --> QA["QaEvaluator: findings with levels"]
    QA --> HEAL["OneRepair and NeverWorse"]
    HEAL --> DEC["Decision per paragraph"]
    KEEP --> COMMIT
    DEC --> COMMIT["One transaction: records, snapshots, memory, deferrals, new names"]
    COMMIT --> C
```

### The last draft

When no paragraph is pending, `run/LastDrafts` drafts once more, alone, each paragraph that ended FLAGGED with no
usable translation and no edit or review by the person. Why: a paragraph the checks refused would otherwise be
exported in the source language, even when the model can translate it.

- The draft uses the context that paragraph would see now and its own seed, and gets no repair call.
- If the checks accept it, the paragraph becomes ACCEPTED.
- If they refuse it, the text is still kept as the paragraph's translation when it is a real translation
  (`heal/MachineTarget`): BookLoom can keep a draft for review if it restored the formatting and the checks found none
  of these problems: the wrong language (`language-identity`), a refusal (`refusal`), a changed locked name
  (`locked-term`, `kept-run`), copied instructions (`protocol-leak`), the source copied back (`echo`), letters of the
  wrong alphabet (`script`) or a repeated passage (`repetition`). A lost sentence or a length finding leaves text a
  reader can read; it stays FLAGGED and listed on the review desk.
- A paragraph the person edited, reviewed or skipped while the call was out keeps what the person made of it.
- The last drafts are saved in one transaction. A stop between two of them keeps what was decided, and the next run
  drafts only what still waits.

### What a chunk commit stores

A chunk's decisions are saved in **one transaction** (`run/PendingCommit`, `run/RunRecorder`): each paragraph's record
and status (`PENDING`, `ACCEPTED`, `FLAGGED`; `REVISED` comes later from a person's edit or a kept proofread edit),
each draft's context snapshot, translation-memory entries of accepted paragraphs, new deferrals, new names, and the
run record. A record already saved is never saved again, so an edit made while the run was paused is not overwritten.
After a crash, only the undecided chunk is drafted again.

Also recorded during the run:

- **Deferrals** (`proofread/DeferralRegister`): a glossary change that touches paragraphs already translated waits as a
  deferral — a renamed pinned or locked name (`TERM`), a character with no gender yet (`GENDER_UNKNOWN`), a gender set
  later (`GENDER_CHANGED`), a proofread edit that must wait as a proposal (`PROOFREAD`).
- **Name spellings** are learned from decided paragraphs with no model call (`lexicon/CooccurrenceLearner`): a name
  with no rendering gets the spelling the book used as a suggestion.

## Proofread

`proofread/ProofreadStage` runs at **every** quality once the last chunk is decided:

1. **Consistency pass** (`proofread/ConsistencyPass`), with no model call: names the book agrees on are pinned, their
   other spellings are replaced by code, and the book gets one dialogue style
   ([quality-gates.md](quality-gates.md#the-consistency-pass)).
2. **Final audit** (`audit/FinalAudit`): the cheap checks once more over every accepted paragraph no person reviewed,
   on the text the pass left. Its doubts become audit marks.
3. **Narrator inference** (`narrator/NarratorInference`): an unstated first-person narrator's gender is read from the
   decided past-tense forms after «я» (`я відчинила` is female), once 20 first-person paragraphs are decided and at
   least 8 such forms agree at 80 %.
4. **Deferrals settled by code** where nothing changed.
5. **Mark list** (`proofread/MarkList`): first the FLAGGED paragraphs, REPAIR findings left after the repair, and
   deferrals whose fact arrived; then NOTE findings and audit doubts. A fix code already made (a typography change,
   markup put back) is no mark. A paragraph the person reviewed is never listed.

### Proofread windows

At Balanced and Max the model reads the marks in windows (`proofread/ProofreadWindows`): nearby marks share a window up
to the profile's batch size, with one read-only neighbour each side. The model answers with small edits, not whole
paragraphs:

```json
{"edits":[{"id":"2","find":"відкрила","replace":"відчинила"}]}
```

`{"edits":[]}` means nothing to change. An edit applies only when its `find` occurs exactly once in the current text.
Each edit is judged on its own by `NeverWorse` (`proofread/WindowVerdicts`), so a refused edit never undoes a kept one.
A fix for a mark that only a gender now known stands behind is first held to its reach (`proofread/GenderScope`):
the same word count, and no word changed but those the gender check found wrong, else it is refused as `gender-scope`.
A fix for the narrator's gender alone may also change a word's gender ending — the word keeps its first three or more
letters and changes at most its last four (`роздерта` → `роздертий`, `сховалася` → `сховався`) — since the narrator's
adjectives and participles agree with the fixed verb; a fix for a character's gender may not, because a character's
adjective may describe someone else.
Why edits: a model that rewrites a whole paragraph writes many tokens to change one word, and may change what was
right. A kept edit makes an ACCEPTED paragraph `REVISED` and keeps the text before it; an edit of a person's own text
waits as a proposal. Each window stores its verdict, so a resumed run skips windows already read. A
window a kept rewrite answered drops out when the round is planned again, but it still counts among the round's windows,
as read (`proofread/RoundCount`), so the log and every screen give one count.

When the stage ends, the stored texts are counted into the run's rendering report
([quality-gates.md](quality-gates.md#the-rendering-report)).

## Quality: Fast, Balanced, Max

The quality setting (the "dial", `dial/DialParameters`) decides only the fixing call and how far Proofread reads:

| Quality | Translate | Proofread |
|---|---|---|
| Fast | draft and code checks; no fixing call except one re-draft for lost marks | code only; the marks go to the review desk |
| Balanced | + the one repair | + one small-edit call per marked window |
| Max | as Balanced | + a second round over every story paragraph |

**By the AI model** is the default for a new book (Settings › Automation). The first run before any paragraph is
decided picks Fast on a small model and Balanced on a large one, and stores the choice in the brief
(`QualityDial.forTier`). Why: on a small model Proofread costs about a quarter of the run for about 1 % of changed
text. The person's own choice in the Book Brief always wins.

## Review modes and the review desk

The **review mode** (`ReviewMode`) decides only when a run pauses; it is independent of the quality. It is the
Settings › Automation choice "When to stop and ask you", read when each run starts; `BOOKLOOM_REVIEW_MODE` or
`-Dbookloom.review.mode` overrides it at launch.

| Review mode | Pauses |
|---|---|
| Unattended (default) | never for review |
| Assisted | on a flagged paragraph and on an error |
| Manual | after every paragraph, on a flagged paragraph and on an error |

The review desk (`review/ReviewDeskImpl`) lets the person accept, edit, revert, accept a proposal, undo a proofread
edit, and Try again. Try again builds the context again from the current glossary and settings. Every action is checked
against the paragraph's status and writes one record.

## Bounded calls, pauses and recovery

Every model call is bounded, so a run never hangs:

| Bound | Value | Where |
|---|---|---|
| Output cap | each translate call states an expected length and a hard cap, sized from the source and the language pair's output ratio | `prompt/OutputLimit`, `context/OutputReserve` |
| Timeout | helper calls 2 min; others the larger of the provider timeout and 0.5 s per expected token (that part at most 10 min) | `:llm` `http/RequestTimeouts` |
| Silent stream | an Ollama reply that sends nothing for 60 s is a stall | `:api` `llm/CallLimits` |
| Retry | at most 3 requests per call, at most 2 of them timeouts | `:llm` `retry/RetryPolicy` |
| Stall watchdog | ends a call held 1.5 times its timeout (15 min with none), or after 20 min with no decided paragraph | `StallWatchdog` |
| One call at a time | every model call holds the one permit | `:llm` `gate/InferenceGate` |

When a call fails, `run/PauseDecider` routes it by its error code: flag the paragraph and go on, end Cancelled (the
person stopped), pause, or fail. A step that pauses twice is flagged and the run goes on. A paused run can skip the
failing paragraph or resume at the call that failed. Progress steps keep their numbers when retried
(`prompt/StepAnnouncer`), so a step started again after a pause is not counted twice.

For an outage (server unreachable, 5xx, 429, timeout) `UnattendedRecovery` asks the provider again after 15 s, 30 s,
1, 2 and 5 min, then every 10 min, and gives up after 12 hours. Retry now, Skip or Resume ends the wait at once. Why:
an overnight run should survive a model server restart without the person.

A run is completed only after Proofread. A run stopped during Translate offers Continue, which resumes whichever stage
has work. A stopped or partial run can still be exported; paragraphs not yet translated stay in the source language.

## Export

`export/ExportJobImpl` makes **no model call** (ArchUnit `export-makes-no-model-call`). It:

- checks the destination and asks before replacing a file;
- takes each paragraph's translation; a FLAGGED paragraph with no usable text is written in the source language, and
  the Export screen says how many;
- puts the book back together through the token check, then opens the written book again and compares each
  paragraph's markup (`export/SegmentVerification`);
- writes the chosen side files (`export/SideFiles`): glossary CSV, a bilingual HTML page, a quality report.

The command line (`modules/app/src/main/java/ua/bookloom/app/bootstrap/TranslateLauncher.java`) refuses an existing
destination before any model call, runs unattended with the same outage recovery, and writes what a stopped run
translated; `scripts/e2e-fixture.sh` drives it end to end.

## What the pipeline does not do, and why

Each line was measured on a traced run (the small e4b model, Balanced, 353 calls, 2,018 s) or on a replay of real
requests; the method and figures are in [docs/evaluation](../evaluation/README.md).

- **No chapter summaries are written or sent.** They took about 7 % of the traced run's time (27 calls, 137 s), and
  replies overlapped the summary no more than a random other reply did (7.2 % against 7.0 % of words). Instead: the
  previous paragraphs and the glossary rows ([context-glossary-memory.md](context-glossary-memory.md#what-a-draft-call-sees)).
- **No list of recurring common words is kept.** Its model calls were a tenth of the run (204 s), and 58 of 60 reading
  calls answered nothing. Instead: names only, learned and pinned by code ([Proofread](#proofread)).
- **No earlier-chapters block, recently-present card or dialogue reminder is sent.** In a replay of real requests
  with and without them, readers found no clear improvement when these reminders were included; the dialogue reminder
  was relevant to 0 of 405 paragraphs. The scores and their scale are in
  [results-finish-release.md](../evaluation/results-finish-release.md). Instead: the glossary rows, the only block
  with a proven effect ([context-glossary-memory.md](context-glossary-memory.md#what-a-draft-call-sees)).
- **No gender comes from a pronoun tally, a declension guess or a first-name list.** A pronoun after a name is often a
  neighbour's, and a first name proves no gender. Instead: the person's choice, the model's reading of cited passages,
  or past-tense verbs right after the name ([context-glossary-memory.md](context-glossary-memory.md#narrator-and-gender)).
- **The model's own name scan is not part of a run.** It is a separate action on the Names & style screen. In a run,
  BookLoom scans the whole book by code for possible names; during Prepare the model then reviews those candidates and
  says which are names, and suggests their renderings. Instead of a model scan: the code scan, then the names pass
  ([Prepare](#prepare)).
- **No model gets a prompt or reply format of its own.** The app's fixed rules and reply format are not what makes a
  text bad (4.54 against 4.54 on the strong model), and the format changed reliability and speed, not quality.
  Instead: one prompt for every model; a model's profile only sets how requests are switched and sized
  ([llm-providers.md](llm-providers.md#model-profiles)).

## See also

- [context-glossary-memory.md](context-glossary-memory.md) — what each call sees
- [quality-gates.md](quality-gates.md) — the checks and the never-worse rule
- [llm-providers.md](llm-providers.md) — how a call reaches a model
- [../evaluation/README.md](../evaluation/README.md) — how changes to this pipeline are measured
- [../architecture/overview.md](../architecture/overview.md) — modules and layering
