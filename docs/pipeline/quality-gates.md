# Quality checks

*Every check a model's reply passes, what each one catches with an example of a reply that fails it, how the
never-worse rule decides whether a changed text may stay, and the consistency pass. For anyone who wants to know why a
paragraph was accepted, repaired or flagged.*

Classes are under `modules/pipeline/src/main/java/ua/bookloom/pipeline/` unless stated. No check calls a model: there
is no judge model. The checks are code, so they are fast, free and give the same answer every time.

The examples below translate one invented English paragraph into Ukrainian:

> Mara opened the *old* door. "Who is there?" she whispered.

A good reply: `Мара відчинила ⟦g0⟧старі⟦g1⟧ двері. «Хто там?» — прошепотіла вона.`

## Order of work on a reply

1. **Token check** (`:document` `mask/PlaceholderGate`, read through `heal/DocumentGate`): the `⟦gN⟧` tokens must be
   the same set as in the source, open before they close, and nest. The check reports and never repairs.
2. **Protected names** (`memory/ProtectedGate`): each locked name's token and each kept foreign passage's token must
   come back exactly once.
3. **Code repairs before any check counts**: lost formatting marks restored, control codes mapped, typography and
   stress marks fixed. These cost no call.
4. **Checks** (`qa/QaEvaluator`): the hard checks, five weighted soft checks, and the text checks.
5. **Decision**, the one repair and the never-worse rule
   ([translation-pipeline.md](translation-pipeline.md#acceptance-the-one-repair-and-the-never-worse-gate)).

## Levels

Each finding has a level, worked out each time it is read and never stored (`qa/CheckLevels`), so the run, the audit,
export and the review desk agree on what blocks:

| Level | Effect on the paragraph |
|---|---|
| **BLOCK** | cannot be accepted while it stays; earns the one repair; FLAGGED if it survives |
| **REPAIR** | may be accepted; earns the one repair; if it stays, the paragraph gets a proofread mark |
| **NOTE** | accepted with an audit mark; earns no call |

A high-severity finding has its check's level (the tables below). A medium-severity finding is REPAIR, except that a
soft check that fails outright blocks. A low-severity finding is a NOTE. The soft-check weights blend into a confidence
figure (`qa/Confidence`) that only orders paragraphs for review; acceptance uses no score and no threshold. Why no
threshold: a score near the line says nothing a person can act on, while a named defect can be repaired.

## The checks

All checks are listed in `qa/CheckName`, the one table of levels. The name in backticks is the name stored on a
finding.

**Hard checks**

| Check | Level | Catches | A reply that fails it |
|---|---|---|---|
| `refusal` | BLOCK | an empty reply, or one that opens with a refusal | `I'm sorry, I can't translate this.` |
| `placeholder` | BLOCK | tokens lost, added, out of order or badly nested | `Мара відчинила старі двері. …` (the italics tokens are gone) |
| `locked-term` | BLOCK | a locked name's token not back exactly once | the token standing for a locked name is missing |
| `kept-run` | BLOCK | a kept foreign passage's token not back exactly once | the token of a Latin motto the brief keeps is missing |

**Soft checks** (weighted into confidence; an outright failure blocks)

| Check | Weight | Catches | A reply that fails it |
|---|---|---|---|
| `script` | 0.20 | letters not in the target language's script | `Mara vidchynyla stari dveri.` |
| `echo` | 0.15 | the source copied back | `Mara opened the ⟦g0⟧old⟦g1⟧ door. …` |
| `repetition` | 0.10 | a reply stuck in a loop | `Мара відчинила двері двері двері двері двері …` |
| `length` | 0.25 | a length outside the language pair's expected range | `Мара.` |
| `glossary` | 0.30 | a locked glossary name not written as entered | `Марія відчинила …` when `Mara → Мара` is locked |

**Text checks**

| Check | Level | Catches | A reply that fails it |
|---|---|---|---|
| `script-purity` | BLOCK | one word mixing two alphabets, or letters and a digit | `Мaра` (a Latin `a`) |
| `alphabet` | BLOCK | a letter outside the target alphabet (for Ukrainian: ы ъ э ё) | `Мара открыла …` |
| `latin-run` | BLOCK | a run of source words left in a target of another script | `Мара opened the door. …` |
| `language-identity` | BLOCK | a paragraph of at least 12 words still in the source language | the whole paragraph left in English |
| `sentence-count` | BLOCK | a source sentence with no counterpart | `Мара відчинила ⟦g0⟧старі⟦g1⟧ двері.` (the question is lost) |
| `quote-balance` | BLOCK | a quote pair the source closed, left open, stray or crossed | `… «Хто там? — прошепотіла вона.` |
| `protocol-leak` | BLOCK | reply structure left in the text, or — outside running prose (a title, heading, label) — a label of one to three words and a colon opening the target when the source has no colon | `{"target": "Мара відчинила …` |
| `identifier` | BLOCK | a web address, e-mail, ISBN, UUID or hex string changed or lost | `www.example.com` written as `www.приклад.com` |
| `number` | BLOCK for a replaced leading number; REPAIR for a lost one; NOTE for an added one | a number in digits changed or lost | `23 steps` written as `32 сходинки` |
| `name-swap` | BLOCK | a glossary name replaced by another glossary name | `Лена відчинила …` when the source says Mara |
| `vocative` | BLOCK | a name the source calls out, lost | `"Mara, wait!"` written as `«Зачекай!»` |
| `name-spelling` | BLOCK for a pinned name; NOTE for a suggested one | a glossary name spelled another way | `Марра відчинила …` |
| `name-missing` | REPAIR | a glossary name lost | `Вона відчинила …` |
| `function-word-residue` | REPAIR | function words only the source language has | `что` left in a Ukrainian text translated from Russian |
| `gender` | REPAIR | the narrator's «я» with a past-tense form of the wrong gender | `я відчинив` when the narrator is a woman |
| `name-gender` | REPAIR | a woman's name with a masculine verb or ending | `Мара відчинив …` |
| `address-mix` | REPAIR | one speech mixing informal and formal address for one listener | `Ти прийшов? Ви втомилися?` to one person |
| `address-parity` | REPAIR | a speech whose address changed between informal and formal | Russian `Вы пришли?` written as `Ти прийшов?` |
| `terminal-mark` | REPAIR | a paragraph ending in another kind of mark than its source | the source ends with `?`, the reply with `.` |
| `duplicate-word` | NOTE | the same word twice in a row | `старі старі двері` |
| `spacing` | NOTE | a doubled or misplaced space | `двері .` |
| `normalised` | NOTE | typography changed the text (a record, not a fault) | `"Хто там?"` turned into `«Хто там?»` |

The checks are the same for every language pair: alphabets, forbidden letters, function words, pronouns and quote
marks come from the bundled language files
([context-glossary-memory.md](context-glossary-memory.md#language-data)). Text checks are skipped for a kept foreign
passage. Only glossary values the person set or the book proved are enforced; a likely value is never checked against.

## Never-worse gate

`qa/NeverWorse` decides every text the program changes after its draft: the one repair and every proofread edit. It
answers keep or reject, with a reason.

**Vetoes** (`qa/NeverWorseVetoes`, in a fixed order; the first one broken names the rejection):

1. the token check fails;
2. a new BLOCK finding appears;
3. a text veto: a forbidden letter, more source-only function words, a name form outside a pinned or locked
   rendering, a glossary name dropped, fewer sentences, a lost negation, a lost number, fewer quotes, dashes or clause
   marks, a new run of Latin words, a stress mark, a doubled word, a lower-case sentence start, a new capital in
   mid-sentence;
4. more findings of `alphabet`, `language-identity`, `function-word-residue`, `script-purity`, `number`,
   `terminal-mark`, `address-parity` or `sentence-count`.

Counted vetoes compare with the current text **and the source**: they fire only when the change loses what the source
has. So a repair that removes a wrong number or a doubled sentence is not refused for it.

**Score**: 5 per BLOCK finding, 1 per REPAIR or NOTE finding, 1 per audit doubt no finding names. With no veto, the
change is kept when its score is not higher and it either clears the finding that asked for it or scores strictly
lower. A proofread edit is also kept at an equal score when it is small: at most 35 % of the words changed
(`qa/TextGuards`). Example: the repair of `Мара открыла двері` to `Мара відчинила двері` clears the `alphabet` finding
and adds none, so it is kept. The weights and the 35 % are unmeasured starting values.

## What a flagged paragraph keeps as its text

A paragraph that ends FLAGGED keeps, as its translation, the last candidate that passed the token check and failed no
hard check except `quote-balance`, `script-purity` or `alphabet` (`heal/MachineTarget`). Why these three: a reader can
still read a text with an open quote or one wrong letter, and the review desk shows the defect. A draft that fails any
other check keeps no text until its last draft. The last draft is kept by a wider rule
([translation-pipeline.md](translation-pipeline.md#the-last-draft)): it must pass the token check and fail none of
`language-identity`, `refusal`, `locked-term`, `kept-run`, `protocol-leak`, `echo`, `script` and `repetition`.

## The consistency pass

`proofread/ConsistencyPass` runs when Translate ends, at every quality, with no model call, before the final audit (so
the audit reads the text it left). It honours a stop between its four steps:

1. **Tally** (`proofread/RenderingTally`): for each glossary row, the decided paragraphs whose source names it and the
   spellings their translations use. A base spelling with its case forms counts as one (`Мара`, `Мари`, `Марою`); a
   shared stem alone does not (`Ізабела` and `Ізабель` stay two).
2. **Pin** (`proofread/RenderingAgreement`): a suggested one-word name named in at least 5 paragraphs, with one
   spelling in at least 80 % of them, is pinned as proved by the book. A row with no rendering named in at least 10
   paragraphs gets the leading spelling as a suggestion. Rows the person pinned or locked are never changed.
3. **Term sweep** (`proofread/CodeSweep`): every other spelling of a pinned row is replaced form by form, with the
   person's own renames. A paragraph the person edited or reviewed gets a proposal instead, since a person's text is
   never changed silently. The token check may refuse a swap. A spelling with no matching case form of the pinned
   rendering is left alone, so the case is never broken.
4. **Dialogue style** (`proofread/DialogueSweep`): the style most speech paragraphs use (dashes or quotes) wins, with
   the language's default on a tie or under 10 speech paragraphs. The other paragraphs are rewritten when only
   punctuation changes.

Example: `Mara` is written `Мара` in 18 paragraphs and `Марра` in 2. 18 of 20 is 90 %, so `Мара` is pinned and the 2
paragraphs are swept. Why by code: the evidence is the book itself, and code changes exactly the words it should.

A storage error fails the run. A stop ends it Cancelled before the audit; a continued run runs the pass again.

## The rendering report

When the Proofread stage ends, the stored texts are counted again into the run's rendering report
(`api/pipeline/RenderingReport`, never stored). It lists every row named in at least 3 decided paragraphs with its
spellings and a state: `AGREED` with one spelling, `SPLIT` with more, `NONE` with none. It also counts the dash and the
quoted speech paragraphs, and the paragraphs the sweep fixed and did not fix. One INFO line carries the counts:
`renderings agreed=… split=… none=… dash=… quotes=… fixed=… notFixed=… project=…`.

The command line prints the report at its end and writes it into `--report`. The Export screen counts the stored
texts afresh each time it reads them (`ExportService.openWork`), so an edit made after the run shows. Its fold "Names
and dialogue in the book" lists the split rows and the rows without a rendering, each a link to Names & style.

## The final audit

`audit/FinalAudit` runs the cheap checks once more when the consistency pass has stored its changes, over every
accepted paragraph no person reviewed: a paragraph left in the source language, mixed alphabets, an open quote pair, a
doubled word, a token left in the text, the narrator's gender, a lost glossary name. Its doubts become audit marks for
the Proofread mark list. It is not run again after Proofread.

## Export validation

Export makes no model call and adds no new judgement. It:

- copies each decided translation onto a freshly opened source; a FLAGGED paragraph with no usable text is written in
  the source language, and the Finished state and the Export screen say how many before the file is written;
- puts the book back together through the token check, then opens the written book again and compares each
  paragraph's markup with what was written (`export/SegmentVerification`);
- writes a quality report side file (`export/QualityReport`) with the Proofread summary.

## Checks and the review desk

The checks decide by themselves; the review desk is where their results reach the person:

- FLAGGED paragraphs (a BLOCK left after the one repair) are listed first.
- At Fast, the Proofread mark list goes to the desk instead of to model calls.
- Proofread edits that were kept are listed as "Changed by proofread", with the text before and Undo proofread; edits
  of a person's own text wait as proposals.
- The review mode decides only whether a flag pauses the run.

## Known limits

The review desk and the audit's marks are the guard for these. Measurements:
[results-redesign-closing-run.md](../evaluation/results-redesign-closing-run.md).

- **Narrator gender slips.** Past-tense verbs of a first-person narrator can take the wrong gender. `gender` is a
  REPAIR-level check and Proofread reads marked windows, but slips remain.
- **Source-language words in Russian to Ukrainian output.** A word that differs only slightly between the two
  languages can stay Russian. No check reads single words: `language-identity` works on a whole paragraph and
  `alphabet` only sees letters Ukrainian lacks.
- **Possessives and case forms as separate glossary rows.** The names pass can store a possessive or case form as its
  own row with its own rendering. Such a row can be read as another character and raise a false `name-swap` block,
  and a name can end up with two spellings.

## What the pipeline does not do, and why

Figures from a traced run (the small e4b model, Balanced, 353 calls, 2,018 s) and a replay of real requests; see
[docs/evaluation](../evaluation/README.md).

- **No chapter summaries are written or sent, and no check reads one.** About 7 % of the traced run's time (137 s)
  for no measurable effect. Instead: the checks read the paragraph and its source ([the checks](#the-checks)).
- **No list of recurring common words is kept, and no check holds a text to one.** Its model calls were a tenth of
  the run, and 58 of 60 answered nothing. Instead: names only are held to one spelling
  ([the consistency pass](#the-consistency-pass)).
- **The earlier-chapters block, the recently-present card and the dialogue reminder are not sent.** The replay showed
  no effect; the dialogue reminder was relevant to 0 of 405 paragraphs. Instead: the book gets one dialogue style by
  code ([the consistency pass](#the-consistency-pass)).
- **No gender comes from a pronoun tally, a declension guess or a first-name list.** A wrong gender would be enforced
  on every paragraph. Instead: only a gender the person set or the book proved is checked
  ([context-glossary-memory.md](context-glossary-memory.md#narrator-and-gender)).
- **The model name scan is not part of a run.** Instead: the code scan and the names pass
  ([context-glossary-memory.md](context-glossary-memory.md#the-names-pass)).
- **No model gets a check, prompt or format of its own.** The same checks hold every model's reply. Instead:
  [the checks](#the-checks).

## See also

- [translation-pipeline.md](translation-pipeline.md)
- [context-glossary-memory.md](context-glossary-memory.md)
- [llm-providers.md](llm-providers.md)
- [../evaluation/README.md](../evaluation/README.md)
- [../architecture/overview.md](../architecture/overview.md)
