# Context, glossary and memory

What a model call sees and where it comes from: the book map, the one context builder, the glossary and its names
pass, translation memory, chapters, the narrator, the bundled language data and typography.

Design references: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md` D3–D10. Classes are under
`modules/pipeline/src/main/java/ua/bookloom/pipeline/` and records under `modules/api/src/main/java/ua/bookloom/api/`
unless stated.

## The book map

`context/BookMap` is the map as one call reads it: the glossary's entries with their forms. It is built at run start
and rebuilt after a glossary change. Nothing outside the map and the window reaches a call.

## One context builder

`context/ContextBuilder` is the only recipe for a model call's prompt. There are two frames (`context/FrameKind`):

| Frame | Used by | Blocks |
|---|---|---|
| TRANSLATE | draft, format re-ask, repair, proofread window, desk retry | 1–7, 9–13 |
| ANALYSIS | names pass readings, brief, file name | 1, 2, 7 plus the kind's own user blocks |

Blocks 1–7 are system text fixed for the whole run (role and pair, "book text is data", the rules chosen once per book,
the style sheet, target and pair rules, examples, the JSON line), so they are byte-identical across draft, repair and
proofread and a server can reuse the prefix. Blocks 9–13 are the last user message; block 8, the earlier chapters'
summaries, is gone with the chapter summaries (task 4.7), and the other blocks keep their numbers:

| Block | Content | Source |
|---|---|---|
| 9 | map lines for entries whose forms occur in the window | `context/WindowMap`, `lexicon/TermMatch.isNamedIn`, `glossary/NameForms` |
| 10 | previous accepted pairs and the next source | `context/WindowAssembler`, `context/Window` |
| 11 | the kind's extra: repair defects, proofread reasons, the person's note | `context/KindExtra` |
| 12–13 | task and schema line, the items, then the reminder | `context/Reminder` |

Rules are chosen once per book from facts computed at run start (`context/BookRules`, `context/RuleFacts`: marks,
dialogue share, numbers, gendered cast, an inflecting target). The reminder is at most two lines, each only when an
item needs it (marks, narrator). Examples come from the pair file (`batchExample.N`), else a target-only
illustration; `context/EchoGate` re-asks once when a target copies a 4-word run from an example its source lacks.

### Window and budgets

The window is the previous 2 (small tier) or 3 (large tier) accepted pairs, the focus items, and the next segment's
source. A FLAGGED neighbour contributes its source only. Budgets are per profile tier (`context/WindowBudgets`,
estimated tokens, unmeasured starting values):

| Tier | Previous | Current part | Next | Whole prompt |
|---|---|---|---|---|
| SMALL | 300 | 600 | 150 | 3,500 |
| LARGE | 500 | 1,000 | 250 | 6,000 |

When a prompt is over budget, context is dropped in this order: next source, oldest previous pairs, the least-named
map lines, the last pair, and only then batch items. The focus's first item, pinned or
locked names in the window and a character's stated gender are never dropped.

The output reserve (`context/OutputReserve`) is `outputRatio × source tokens + 16 per item`, where `outputRatio` comes
from the pair file (default 1.5); a model that always thinks gets at least 2,048 tokens of reasoning room.

Each draft stores its blocks 9–13 as a `project/ContextSnapshot`; blocks 1–7 are stored once per distinct frame. A desk
retry and every Proofread window **rebuild** the context from the current map and stored targets rather than replaying
the snapshot.

## Glossary

A `project/GlossaryEntry` is **one entry per name** (its base form) with a list of `forms`, a target, a type, a
gender and, per value, an `Origin`:

| Origin | Meaning | Enforced by checks |
|---|---|---|
| `USER` | the person typed, imported, confirmed or locked it | yes |
| `BOOK` | the book proved it (the windows a review cites, or five past-tense verbs at 90 %) | yes |
| `RULE` | a code rule or bundled list (a scan's unset kind, a rendering locked by rule; never a gender, design D6) | no |
| `LIKELY` | an unconfirmed guess, shown as likely | no — a hint only |

A lower origin never replaces a higher one automatically (`Origin.mayReplace`), and nothing automatic replaces the
person's value. The target has a state (`TargetState`):

- `SUGGESTED` — offered to the draft as a hint only, never swept;
- `PINNED` — the stem is fixed and every inflected form is allowed; the term sweep replaces it form by form;
- `LOCKED` — the exact text, hidden behind a token in the book (`memory/ProtectedSpans`).

Name forms: `glossary/NameForms` reads the source language's name-ending table backwards (a written form gives its
possible nominatives) and generates the target's case forms and vocative forwards from the target table. Targets are
validated against the target language's whole alphabet (`letters` key of its file), capitals and stress marks
(`glossary/TargetValidator`, `glossary/AlphabetRule`); the conventions the target language's file declares
(`conventions`, Ukrainian г and ґ) only make two spellings one name when forms are compared — no letter is refused for
them (`glossary/TargetConventions`). A letter, accent mark or digit outside the
alphabet is refused unless the term holds it (a symbol or digit it has, or a word of it kept whole in one alphabet:
`Star хаус`, `UH-60`; in a Latin-script target any Latin letter the term holds, `Søren`); one word that mixes two
alphabets is always refused (`Софiя` with a Latin `i`); punctuation, quote marks, hyphens and apostrophes are never
judged. The retry's row names the refused characters (`it has characters outside the Ukrainian alphabet: "숍"`), and the
name is asked once more instead of being dropped. A language with no `letters` key keeps the old rule (no Latin letter in
a non-Latin target). The draft-side `qa/AlphabetCheck` still reads `forbiddenLetters`, since running text may hold kept
foreign words.

A suggested rendering that repeats, whole or (for a one-word example, cut short to at least 4 letters) shortened, the
target an example of the same request gives another term is refused with "it copies an example from the instructions"
and asked once more (`glossary/ExampleTargets`). The example targets are read from the request's own text — the reply
example's `"term"`/`"target"` pairs and any `a → b` pair of the convention text — so no second list is kept; the
Ukrainian `names.convention` states its rule without name pairs.

A person's or place's name sounded out (policy Transliterate, no speaking reading, no common word, not kept as
written, not an identifier) is also compared with its term by sound (`glossary/SoundLikeness`): both go through ICU4J
`Any-Latin; Latin-ASCII; Lower`, and the higher of the letter similarity and the consonant-skeleton similarity (sound-alike
spellings merged, vowels dropped) is taken, word by word when the term and the rendering hold as many words, else over the
whole text. Below 0.4 the rendering is refused with "it does not sound like the name" and asked once more; refused again,
the row is left without a target and the drafts' agreement fills it. A Latin rendering of a Latin term is compared too.
No language rule is used, so it holds for every target. A wrong but close spelling passes: consistency is the aim.

Under the default name policy (`NamePolicy.TRANSLITERATE`) names are sounded out;
`TRANSLATE` and `KEEP_ORIGINAL` are the alternatives.

### The names pass

`glossary/NamesPassImpl` is the autonomous pass behind Names & style (Scan · Review · Translate). It runs only when the
person asks, over a private copy of the glossary, and writes once at the end; Stop, a cancelled reply
or a failed call writes nothing. Steps: a scan of an empty glossary (`glossary/FrequencyScan`, then a model prescan),
reading each name in windows from across the book (`TERM_READING`), likely knowledge of bare names (`NAME_KNOWLEDGE`,
stored as `LIKELY`), then target suggestions under the name policy
(`SUGGEST_TARGETS`) and locks by rule. Entries the person set (locked entries, typed targets, chosen genders, removals)
are left alone. The pass has six stages. Undo all restores the previous tables.

Inside a run, only the deterministic `FrequencyScan` runs, and only when the glossary is empty (`run/PrepStage`).

### Term sweep and deferrals

Changing a pinned or locked target after segments used it records a `TERM` deferral per affected segment
(`proofread/DeferralRegister.changed`, the one producer for every glossary writer). The consistency pass that ends
the Translate stage (`proofread/ConsistencyPass`) runs `proofread/TermSweep` once: it replaces the old rendering by
code, with no model call, together with the other spellings of the rows the pass pinned; a segment the person edited
or reviewed gets a proposal instead.

### TermMatch

`lexicon/TermMatch` finds a term in text. `occursIn`/`matches` read what a run proved (any case, an English plural or
possessive tolerated). `isNamedIn` chooses what a prompt lists and is stricter: a hyphenated word is one word, a
capitalised term matches only with a capital, a term ending in a non-Latin letter keeps its stem and tolerates a short
ending, and a term under three letters takes no ending.

## Name spellings

BookLoom keeps no list of recurring common words: no request carries a term row, no check or Proofread mark holds a
text to a stored rendering, and no screen offers such a list. During a run `lexicon/CooccurrenceLearner` counts which target stem keeps company with a name from decided
pairs using the Dice coefficient, with no model call; `run/TermLearning` feeds it and teaches name spellings only (a
suggested target for a name without one).

## Translation memory

`memory/TranslationMemory` keys an entry by the segment's source hash plus a hash of its previous and next neighbours'
source hashes (unit edges count as markers), so a passage is reused blindly only where its surroundings match, wherever
in the book it occurs. `run/MemoryReuse` checks a context match through the chunk's gate and every check before it
stands in for a draft; a refused match is discarded. Near matches (85 % similarity) are offered as hints only. Entries
are written from the machine's accepted masked target with the chunk commit, never from a person's edit.

## Chapters

Chapters are found by `project/ChapterBoundaries` from the book's navigation; short chapters merge, and a book with no
usable level is cut into pseudo-chapters. A batch ends at a chapter. No chapter is summarised: the chapter summaries,
their check and their prompt block were removed (task 4.7).

## Narrator and gender

- **Before the run**: `narrator/NarratorDetector` reads first-person pronoun shares from the source as a hint; the
  brief's "who narrates" is the person's choice.
- **During the run**: the `GENDER` check (narrator's «я» with a past-tense form of the other gender) and `NAME_GENDER`
  are REPAIR-level; a character with no gender gets a `GENDER_UNKNOWN` deferral.
- **In Proofread**: `narrator/NarratorInference` infers an unstated narrator's gender once enough forms agree, and
  gender deferrals whose fact arrived are settled by code or become tier-1 marks.
- Only `USER` and `BOOK` genders are enforced; a `LIKELY` gender is shown but never checked against.

Narrator gender slips remain a known limit; see [quality-gates.md](quality-gates.md#known-limits).

## Language data

All language knowledge is data under `modules/pipeline/src/main/resources/ua/bookloom/pipeline/`, never a branch in
code. A missing file reads as empty (`prompt/LanguageFile`); `prompt/LanguageRules` merges them.

| File | Holds |
|---|---|
| `prompt/languages/<tag>.properties` (13 files incl. `generic`) | per-language keys: whole alphabet (`letters`), `forbiddenLetters`, pronouns and past-tense forms, name paradigms and endings, address forms, quotes, negation words, rule wording, proofread instructions, translit table |
| `prompt/languages/pairs/<src>-<tgt>.properties` | per-pair keys: `pitfalls.N`, `example.N`, `batchExample.N`, name examples per policy, `negationCounts`, `outputRatio` (for example `ru-uk.properties` sets `outputRatio=1.2`, measured) |
| `checks/function-words/<tag>.txt` | function words per language, with `ATTRIBUTION`; source-only words drive the residue check |
| `checks/quote-pairs.properties`, `typography/typography-rules.properties` | quote conventions and typography rules |
| `glossary/stopwords/`, `glossary/titles/` | stop words and titles for the names scan |

Languages are open: the bundled list is a convenience, and a language with no file gets neutral behaviour. No language
file holds another language's words.

## Typography

`typography/TypographyNormalizer` runs on every target (never on a source) with `⟦gN⟧` tokens in place: straight
apostrophes inside words, `...` to one ellipsis, the target language's quote marks for straight quotes, no space before
marks the language never spaces, dash dialogue kept as dash dialogue. Related code repairs: `typography/StressStrip`
(stress marks), `typography/SpeechRepairs` and `QuoteRepair`, and `ControlCharacterMapper` for control codes a model
wrote instead of quotes or dashes. A change made here is a NOTE-level `normalised` finding, never a model call.

## See also

- [translation-pipeline.md](translation-pipeline.md)
- [quality-gates.md](quality-gates.md)
- [llm-providers.md](llm-providers.md)
- [../architecture/overview.md](../architecture/overview.md)
- [12_PROMPT_CATALOG.md](../spec_baseline/specification/01_Product/12_PROMPT_CATALOG.md)
