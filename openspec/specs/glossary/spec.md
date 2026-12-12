# glossary Specification

## Purpose
The book's names and terms: proposed by a scan, settled by the person on the Names & style screen, carried between
books as CSV, given to the model only where they occur, and — when locked — rendered exactly as entered, so that a
character keeps one spelling from the first chapter to the last.

## Requirements

### Requirement: Propose names by a deterministic scan when the glossary is empty

WHEN the Names & style screen opens for a book whose glossary is empty, or a run prepares such a book, the
application SHALL propose, without any network call, every capitalised word and every run of two or three capitalised
words that occurs at least 3 times not at the start of a sentence, counting the forms of one name together, ordered by
how often it occurs and then by where it first occurs, each with type other, gender unknown and no target, by the rules
of the scenarios below.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d16--titles-are-glossary-rows`. In plain words: a name that recurs mid-sentence is almost certainly a proper noun, so a frequency count finds most of a book's names instantly and offline; words at the start of a sentence are ignored because every sentence starts with a capital, and the full stop after an abbreviated title does not end a sentence, so `Hale` in `Mr. Hale` still counts. A proposal has no target yet, so it is neither pinned nor locked, and the forms of one name are one proposal. A term the person removed is never proposed again. A word the book also writes in lower case a fifth of the time or more is a common word, which is a test that works in any language with capitals; the stop-word list catches the function words a book rarely writes in lower case. A title such as `Mr` is never a name; it is proposed as a title row by its own requirement.

#### Scenario: Common words, contractions and parts of longer names are not proposed

- **WHEN** the glossary is empty and the book has `He paused—Well, perhaps not.` 3 times and `well` 3 times in lower
  case, `"Don’t go."` 3 times and `don’t` 4 times, `the Words` 3 times and `words` twice, `the Seal` 3 times and `seal`
  twice, `a Shield` 3 times and `shield` once, `the road to Al-Varesh` 3 times, `Corin Ashby` 6 times mid-sentence,
  `Ashby` alone 6 times and `Corin` alone 3 times
- **THEN** `Al-Varesh`, `Corin Ashby` and `Ashby` are proposed
- **AND** `Well`, `Don’t`, `Words`, `Seal`, `Shield`, `Al`, `Varesh` and `Corin` are not

#### Scenario: A name that opens sentences is counted there too

- **WHEN** the book has `They visited Odric Fenn at his shop.` 4 times and `Odric Fenn bowed low.` 3 times
- **THEN** `Odric Fenn` is proposed with a count of 7, and neither `Odric` nor `Fenn` is proposed on its own

#### Scenario: The stop words are the book's language's

- **WHEN** the book's source language is `uk` and it has `Він сказав Так тихо.` 3 times
- **THEN** `Так` is not proposed
- **AND** with the source language `en` the same text proposes `Так`

#### Scenario: Recurring mid-sentence names are proposed

- **WHEN** the glossary is empty and the book has `Hale` 5 times mid-sentence, `Baker Street` 3 times mid-sentence
  and `Moreau` twice
- **THEN** `Hale` and then `Baker Street` are proposed with type other, gender unknown and no target
- **AND** `Moreau` is not proposed

#### Scenario: Sentence-initial capitals are ignored

- **WHEN** `The` begins 40 sentences and never occurs capitalised mid-sentence
- **THEN** `The` is not proposed

#### Scenario: A name after an honorific is not sentence-initial

- **WHEN** the glossary is empty and the book has `Mr. Hale` 3 times mid-text
- **THEN** `Hale` is proposed as a name and `Mr` is never proposed as a name

#### Scenario: The scan needs no provider

- **WHEN** no provider is reachable and Names & style opens with an empty glossary
- **THEN** the proposals appear and no network call is made

#### Scenario: A non-empty glossary is not rescanned

- **WHEN** the glossary already holds the person's entry `Hale` → `Гейл` and a run prepares
- **THEN** preparation runs no scan and leaves the glossary holding exactly that entry

#### Scenario: A sentence starts after a stop mark, a dash or a quotation mark

- **WHEN** the scan reads where sentences start
- **THEN** a sentence starts after `.`, `!`, `?` or `…`, and also after a dash (`—`) or a quotation mark
- **AND** a word that follows `Mr.`, `Mrs.`, `Ms.`, `Dr.`, `St.` or `Prof.` does not count as the start of a sentence,
  and the title itself is not proposed as a name

#### Scenario: A capitalised sentence start counts when the book capitalises it elsewhere

- **WHEN** a capitalised word starts a sentence and the book writes it with a capital mid-sentence at least 2 times
- **THEN** that start counts, and it starts a run

#### Scenario: An apostrophe or a hyphen between letters keeps one word

- **WHEN** the book writes `Don’t`, `O'Brien` or `Al-Varesh`, or a name with a trailing possessive `’s` or `'s`
- **THEN** each of the first three is one word, and the possessive is not part of the word

#### Scenario: Stop words, lower-case words and parts of longer names are not proposed

- **WHEN** a word is on the bundled stop-word list of the book's source language (English when the language has no list
  or is not known), or a single word is written in lower case at least 20% of the times it occurs, or a single word
  occurs on its own less than 40% of the times it occurs alone or inside a proposed longer run
- **THEN** it is not proposed, since it is part of that longer name in the last case
- **AND** a stop word neither starts nor joins a run

#### Scenario: Only running text is read

- **WHEN** the book holds a paragraph, a verse line, a list item, a table cell, a footnote and a caption, and also a
  heading, a title, metadata and alt text
- **THEN** only the first six are read
- **AND** a line of at most 10 words whose every word holding a letter starts with a capital, apart from `a`, `an`,
  `and`, `as`, `at`, `by`, `for`, `from`, `in`, `of`, `on`, `or`, `the`, `to` and `with`, is a title line and is not
  read, and neither is a block or an inline run that declares a language other than the source language

#### Scenario: A firm joined by "and" is one candidate

- **WHEN** a run holds the language's firm connector (`and`) and a firm tail word of the language file's `firmTails`
  list (`Son`, `Sons`, `Brothers`, `Co`, `Company`) and is written that way at least 3 times
- **THEN** it is proposed as one candidate, whatever share of its first word's uses it is
- **AND** a language with no such list proposes none

#### Scenario: A stop word opens a run only under four conditions

- **WHEN** the run `Other Shore` is written at least 3 times with the stop word capitalised away from a sentence start,
  the stop word is not one of the language file's `articles`, the run holds at least half of that stop word's such
  capitals, and the book also writes the stop word in lower case at least 20% of the times
- **THEN** the stop word opens the run and `Other Shore` is proposed
- **AND** a word the book writes only with a capital is an honorific such as `Herr` or `Don`, which never opens a name

#### Scenario: A number or a language name is not proposed alone

- **WHEN** a single word is a spelled-out number or ordinal (the bundled list of the source language, English when it
  has none) or a language's name as the JDK writes it in the source language (`Latin`, `French`)
- **THEN** it is not proposed on its own, though it may open a longer run

#### Scenario: A firm joined by "and" is one candidate (15i.N8)

- **WHEN** the book writes `Pell and Sons` 4 times and `Pell` alone 6 times
- **THEN** `Pell and Sons` is proposed
- **AND** with `Pell and Bea` in its place it is not (`Bea` is no firm tail), and with a language that lists no firm tails
  it is not

#### Scenario: A stop word written as part of a name opens it (15i.N8)

- **WHEN** the book writes `Other Shore` 3 times mid-sentence and `other` in lower case 6 times
- **THEN** `Other Shore` is proposed
- **AND** with the run written twice, or with the capitalised `Other` mostly outside the run, or with `other` never
  written in lower case, it is not

#### Scenario: Inflected forms of one name count together

- **WHEN** the source language is `ru` and the book has `Велемир` 2 times and `Велемиром` once mid-sentence
- **THEN** one entry `Велемир` is proposed, with the form `Велемиром` and a count of 3
- **AND** `Велемир` written twice and nothing else would not reach the floor of 3

#### Scenario: A language with no name-ending table counts written forms

- **WHEN** the source language is `en` and the book has `Wren` 3 times and `Wrens` 3 times mid-sentence
- **THEN** `Wren` and `Wrens` are proposed as two entries, each with its own count

### Requirement: Triage the name candidates by code before any model reads them

The deterministic scan SHALL end with a triage of its candidates, at every minimum count (the glossary scan's 3 and
the model scan's 1 alike), measured over the whole book through the book index whatever slice was scanned, and its
result SHALL be what the glossary scan proposes and the model scan is shown. A joined name SHALL still be found as one
run by the book index's mentions, so later readings of the name can use it.

**Source**: 15i.N3 (`openspec/changes/archive/2026-10-19-complete-translation-workflow/tasks.md`), FR-GLOSS-01, `docs/README.md#retired-specification-ids`. In plain words: a technical book repeats a section name in every heading and a converter credits itself on the title page; neither is a character, and the model should never be asked about them. A shop written `Orrin & Vale` is one name, and a camera printed `KESSEL OPTIK` on the label and `Kessel Optik` in the text is one name with two writings.

#### Scenario: A name that is mostly a heading is dropped

- **WHEN** `Quillon` is a heading 8 times and is written in the story's narration twice
- **THEN** it is not a candidate, at minimum count 1 or 3
- **AND** with 3 mentions in the story it is kept, however many headings repeat it; with 7 headings and 2 mentions in the
  story (78% outside) it is dropped; with 1 heading and 2 in the story (33% outside) it is kept

#### Scenario: Speech is narration

- **WHEN** `Quillon` is a heading 8 times and the story writes it 3 times, all inside quotation marks
- **THEN** it is kept

#### Scenario: A credit in the front and back matter is dropped

- **WHEN** `Jorun Falk` is written twice in the front matter and twice in the back matter and nowhere in the story
- **THEN** a scan over every segment of the book does not propose it

#### Scenario: A joined pair is one name at 80%

- **WHEN** `Orrin & Vale` is written 8 times and each of `Orrin` and `Vale` alone twice
- **THEN** `Orrin & Vale` is proposed with a count of 8 and its first joined sentence, and `Orrin` and `Vale` are not
- **AND** with 7 joined and 3 alone each (70%) `Orrin` and `Vale` are proposed and the pair is not; with `and` for `&` the
  same holds

#### Scenario: Both halves must be joined

- **WHEN** `Orrin & Vale` is written 9 times, `Orrin` alone once and `Vale` alone 11 times
- **THEN** `Orrin` and `Vale` are proposed and the pair is not

#### Scenario: Case variants are one name

- **WHEN** the book writes `KESSEL OPTIK` 5 times and `Kessel Optik` 3 times
- **THEN** `Kessel Optik` is proposed with a count of 8 and the alias `KESSEL OPTIK`
- **AND** with `McKay` 4 times and `Mckay` twice the base is `McKay`, and with `HALE` 4 times and `Hale` twice it is `Hale`

#### Scenario: A mention is in narration when it lies in the running text of a body unit

- **WHEN** a mention lies in a paragraph, a verse line, a list item, a table cell, a footnote or a caption, speech
  included, outside a title line or a printing note
- **THEN** it is in narration
- **AND** a mention in a heading, a title, a contents entry, a title-line paragraph, a printing note, front or back
  matter or the auxiliary unit is not

#### Scenario: A candidate that is mostly outside narration is dropped

- **WHEN** 70% or more of a candidate's mentions (its aliases' included, letter case kept) are not in narration and
  fewer than 3 are in narration
- **THEN** the candidate is dropped

#### Scenario: A joined pair keeps one writing, count and sentence

- **WHEN** `A & B` or `A and B` is one candidate because both halves are written joined in 80% or more of their own uses
- **THEN** its term is the first joined writing, its count the joined uses (it must itself reach the minimum count), its
  first sentence the first joined sentence, and a joined writing with the other connector its alias
- **AND** neither half is proposed on its own; below 80% the halves stay separate candidates

#### Scenario: Case variants are merged before the junk rules read them

- **WHEN** spellings differ only in letter case
- **THEN** they are one candidate: the base is the spelling not written in capitals, else the commoner one (the earlier
  on a tie), the others are its aliases, and the counts add

### Requirement: Run the model scan only when the person asks for it

WHEN the person presses the model scan button on Names & style, the application SHALL send the model the triaged
candidates, 40 per call, send every proposal the glossary does not hold and the person has not removed to the review's
verdict step, and write the kept proposals only after every call has answered. IF any call fails, THEN it SHALL write
nothing and show the provider's error in place. It SHALL NOT run on its own, when a run starts included.

**Source**: FR-GLOSS-01, DD-46, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: the model finds names a frequency count misses, and it can guess type and gender, but it costs time and uses the network, so it only runs on request — the reference's automatic scan at run start is not built. Each name travels with one sentence of context, so a small model can tell a person from a place, and in batches small enough for a local model's context. The model's vocabulary is mapped onto the table's; a failure half-way must not leave half a merge or wipe what the person already has. On the fixture book a small model kept 17 of 28 candidates, among them chapter-title words (`Gravity Formula`, `Long Night`), spelled-out numbers (`Six`, `Seven`) and language names (`Latin`, `French`), and every one became a row: candidates now come from running text only, and every proposal goes through the same verdict the review gives, which sees all the book's uses of a term rather than one sentence, before anything is written.

#### Scenario: The verdict step drops what the proposal stage kept wrongly

- **WHEN** the model scan runs on the fixture book `earth-gravity.md`, the model proposes every candidate, and the
  verdict step calls only the names a name
- **THEN** the glossary gains exactly `Eleanor Vance`, `Vance`, `Nell`, `Tomas`, `Reyes`, `Harrow Vale`,
  `Meridian Survey Institute` and `Amulet`

#### Scenario: Title words, numbers and languages are never candidates

- **WHEN** the fixture book is scanned in any of its four formats
- **THEN** no candidate is `Gravity Formula`, `Harrow Vale Expedition`, `Six`, `Seven`, `Long Night`, `Songs`,
  `Falling Things`, `Earth Gravity`, `Practical Introduction`, `Latin`, `French` or `Plumb Line`

#### Scenario: Model proposals merge without overwriting

- **WHEN** the glossary holds `Hale` → `Гейл` (character, male, locked) and the model proposes `hale` (other) and
  `Milton` (place)
- **THEN** the glossary holds `Hale` → `Гейл` unchanged and a new unlocked entry `Milton` of type place with no target

#### Scenario: Candidates travel in batches with their sentence

- **WHEN** the book holds 95 candidate names and the person presses the model scan button
- **THEN** 3 model calls are made, holding 40, 40 and 15 candidates, each candidate with the first sentence that holds
  it

#### Scenario: Proposed types and genders are mapped

- **WHEN** the model answers
  `{"terms":[{"term":"Hale","type":"person","gender":"male"},{"term":"East India Company","type":"org","gender":"unknown"},{"term":"Milton","type":"place","gender":"n/a"}]}`
- **THEN** the glossary gains `Hale` (character, male), `East India Company` (other, unknown) and `Milton` (place,
  unknown), each unlocked with no target

#### Scenario: A failed batch writes nothing

- **WHEN** the glossary holds the scanned entries `Hale` and `Baker Street`, and the second of three calls fails with
  `ErrorCode.unreachable`
- **THEN** both entries remain, nothing the first call proposed is added, and the screen shows the provider-unreachable
  message in place

#### Scenario: The model scan is a second opinion

- **WHEN** the dial is Balanced and the book has 12 names each written 3 times
- **THEN** pressing the scan makes no model call and changes nothing
- **AND** with 9 such names, or at Max with 30 or 9, it asks once (one batch of up to 40 candidates)

#### Scenario: Nothing is sent until the button is pressed

- **WHEN** Names & style opens and the person never presses the model scan button
- **THEN** no model call is made for the glossary

#### Scenario: A run never starts the model scan

- **WHEN** a run prepares a book whose glossary is empty
- **THEN** the deterministic scan proposes the names and no model scan call is made

#### Scenario: The candidates are every capitalised word and run read by the deterministic scan's rules

- **WHEN** the person presses the model scan button
- **THEN** the model is sent every capitalised word and every run of two or three capitalised words that occurs at least
  once not at the start of a sentence, read and filtered by the deterministic scan's rules (running text only, no title
  line, no foreign block or run, no stop word, no number or language name alone, no word mostly written in lower case),
  and they are the triaged ones of "Triage the name candidates by code before any model reads them"

#### Scenario: The verdict step keeps names and terms and gives them targets

- **WHEN** the proposals are sent to the verdict step, with the same prompt, evidence and batches as the review
- **THEN** only a proposal it calls a name or a term is kept, taking the verdict's type and gender where the proposal's
  were other and unknown
- **AND** each kept proposal gets a suggested target as "Suggest target renderings with the model" says

#### Scenario: The kept proposals are written by glossary key

- **WHEN** every call has answered
- **THEN** the kept proposals are written into the glossary, matching terms by their glossary key (see "Compare
  glossary terms by one key"), keeping any existing entry unchanged and adding each new term unlocked, with its
  suggested target where the model gave one

#### Scenario: Every proposed type has a mapping

- **WHEN** the model proposes a type and a gender
- **THEN** person reads as character, place as place, org as other, term as term and anything else as other
- **AND** each gender other than female, male or neuter reads as unknown

#### Scenario: The calls are announced, timed and stoppable

- **WHEN** the model scan runs
- **THEN** each call is announced, timed and attempt-counted as a run's model calls are, and the screen shows which
  request it is waiting on
- **AND** WHEN the person presses Stop, the request in flight is interrupted and nothing is written

#### Scenario: A scan that cannot add names says why

- **WHEN** the Book Brief's dial is below Max and the deterministic scan already proposes 10 names or more (the names
  written 3 times or more once the triage has dropped what is not a name)
- **THEN** the scan makes no call and answers an empty change, with one INFO line naming why
- **AND** at Max, or with fewer than 10, it runs as above

### Requirement: Lock a suggested rendering only where names do not inflect

WHEN a suggested target is accepted, the application SHALL make it locked only for an identifier, a kept original (a
name, or a brand, under Keep original), or a verified proper name that is not a common noun, with a checked rendering
and not marked speaking, in a target whose language file says `namesInflect=false`; every other accepted target SHALL be
pinned. Every path that accepts a suggestion SHALL apply the rule.

**Source**: FR-GLOSS-01, FR-GLOSS-05, DD-46, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: a name locked behind a placeholder cannot inflect, so it is locked only where the target language does not decline names; everywhere else an accepted name is pinned, which fixes its dictionary form and lets the draft use any form the target's name table generates.

#### Scenario: Which targets decline names

- **WHEN** the target is English, German, French, Spanish or Portuguese (the language file says `namesInflect=false`)
- **THEN** a verified proper name that is not a common noun, with a checked rendering and not marked speaking, is locked
- **AND** for Ukrainian, Russian, Polish, Czech, Croatian, Slovak, Slovenian and any language with no such key it is
  pinned

#### Scenario: The same name is locked after Review, Translate and the scan alike

- **WHEN** a suggestion is accepted by the tick, by Accept all or by the names pass
- **THEN** the lock rule gives the same state, locked or pinned, for the same name

#### Scenario: A brand follows the name policy exactly as a person's name does (15j.J1)

- **WHEN** an entry any of whose readings says `brand` — the trade name of a company or a product line and never a
  material, a substance, a drug, a unit or any other common noun — is rendered
- **THEN** it is written in the target's alphabet under Transliterate, rendered by the model under Translate, and its
  source and locked under Keep original (this replaces 15i.T4's lock of every brand to its source)
- **AND** under Keep original every name-like entry gets its source as target and is locked; a single unverified title
  or other word (a demoted common noun) is asked about and translated

#### Scenario: "Verified" means decided by the in-context readings

- **WHEN** a name is decided as a name by the in-context readings
- **THEN** it is verified
- **AND** a decision by the batch review alone is not

#### Scenario: Keep original locks every kept name

- **WHEN** the policy is Keep original and the open entries are a title `Weekly Courier Digest`, an organisation and a
  term `Amulet`
- **THEN** the title and the organisation read their sources, locked, once accepted by any path,
  and `Amulet` is neither copied nor locked

#### Scenario: Names are locked only where they do not inflect

- **WHEN** `Venn` is a verified proper name, not speaking, rendered `Venn` and checked
- **THEN** it is locked when the target is English and is pinned when the target is Ukrainian

#### Scenario: An accepted name in a language that declines names is pinned

- **WHEN** the target is Ukrainian and `Hale` → `Гейл` is accepted
- **THEN** the entry is pinned, so `Гейла` and `Гейлу` in a draft are accepted as its forms and no placeholder hides `Hale`

### Requirement: Show a suggested target as a hint and let the person accept it

The Names & style table SHALL show a suggested target slanted with the label `likely` and a tick that accepts it; Enter
in the field with the suggestion unchanged SHALL accept it too, and typing another target or choosing a State SHALL make
the target the person's. An `Accept all` button beside Review with model SHALL check every suggested target against the
target language's rules, accept those that pass and list the rejected ones with their reasons.

**Source**: FR-GLOSS-01, FR-GLOSS-05, DD-46, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d4--name-forms-stress-marks-and-target-validation`, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: a suggestion is only a hint until it is accepted, and the draft may inflect it; Accept all never lets a spelling through that the checks refuse, and it says which rows it left out and why.

#### Scenario: Accept all is shown only while a suggestion is

- **WHEN** no suggested target is shown, then one is
- **THEN** the `Accept all` button is not shown, then shown, so the toolbar keeps to one line at 1000 px
- **AND** it is off while a model action runs

#### Scenario: A run started with suggested targets left notes them

- **WHEN** a run is started from Names & style while suggested targets remain
- **THEN** the application starts it and notes `K suggested targets are unreviewed and will be used as hints.`

#### Scenario: CSV treats a suggested target as plain

- **WHEN** the glossary is exported to CSV, and a CSV is imported
- **THEN** the export writes a suggested target as a plain target
- **AND** the import reads every target as the person's

#### Scenario: Accepting a suggestion

- **WHEN** the person presses the tick, or Enter in the unchanged field, on `Hale` → `Гейл` suggested
- **THEN** `Hale` reads `Гейл` with the State pinned and no suggestion slant

#### Scenario: Accept all accepts the rows that pass and lists the rest

- **WHEN** the target is Ukrainian and the table holds the suggested targets `Hale` → `Гейл`, `Velk` → `Велк`, `ZX-81` → `ZX-81` and `Valdor` → `Валдором`
- **THEN** `Hale` and `Velk` become pinned, `ZX-81` becomes locked, and `Valdor` stays suggested
- **AND** the Results view lists `Valdor` with the reason "not the dictionary form"

#### Scenario: Undo all and revert per row

- **WHEN** the person presses Undo all in the Results view of that Accept all, or reverts only the row `Velk`
- **THEN** with Undo all `Hale`, `Velk` and `ZX-81` are suggested again, and with the revert only `Velk` is

#### Scenario: A flagged row is left out

- **WHEN** a suggested target carries the flag "not the dictionary form" or "different number of words"
- **THEN** Accept all does not accept it and lists it with that reason

### Requirement: Compare glossary terms by one key

The application SHALL compare glossary terms — for a duplicate in the repository, the Add term dialog and a CSV import,
for a held or removed term in every scan, and for an entry's id — by one key: the term in Unicode NFC, with leading and
trailing punctuation and a trailing possessive `’s` or `'s` removed, inner spaces collapsed and the case folded. A term
matches an entry when its key is that of the entry's lemma or of any attested form; the id stays the project id plus the
lemma's key.

**Source**: FR-GLOSS-02, FR-GLOSS-04, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a spelling the book uses for a known name (`Велемира` for `Велемир`) is that name, not a new one; before, each way in compared differently, so `Lovelace’s` could be held beside `Lovelace` and a removed name could come back in another spelling.

#### Scenario: Spellings of one term share a key

- **WHEN** the glossary holds `Hale` and `Hale's`, `Hale’s`, ` HALE ` or `"Hale,"` is added
- **THEN** the addition is refused as a duplicate, and a removed `Hale` is still removed when `Hale’s` is proposed

#### Scenario: A form matches the lemma's entry

- **WHEN** the glossary holds `Велемир` with the form `Велемира`, and a scan proposes `Велемира`, or a removed `Велемир` is proposed as `Велемиром`
- **THEN** the proposal is matched to the entry `Велемир` (or stays removed), and no second entry is created

#### Scenario: The id follows the lemma

- **WHEN** the entry `Велемир` gains the form `Велемиру`
- **THEN** its id is still the project id plus the key of `Велемир`

### Requirement: Sort and search the glossary table

The Names & style table SHALL sort by Term, Type, Gender or State when the person chooses that column's header, breaking
every tie by the source term, so that storing a change to any other column — a typed target above all — never moves its
row; and it SHALL offer a search field that shows only the rows whose source term, any of its forms or target contains
the typed text, ignoring case, and that the Escape key clears.

**Source**: FR-GLOSS-03, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a name is found by any spelling the book uses; a real book yields a hundred rows or more, in the order the scan found them; a person settling them needs to find one name and group the rows by kind. The glossary keeps no count of mentions, so there is no count column.

#### Scenario: Sorting by type keeps one type's rows in term order

- **WHEN** the table holds `Zeta` (place), `Alpha` (character), `Mid` and `Beta` (other) and the person sorts by Type
- **THEN** the rows read `Alpha`, `Zeta`, `Beta`, `Mid`, and storing a target for `Beta` leaves that order

#### Scenario: Searching by a target

- **WHEN** `Mid` has the target `Мід` and the person types `мід` into the search field
- **THEN** only `Mid` is shown, and pressing Escape clears the field and shows every row again

#### Scenario: Sorting by state

- **WHEN** the table holds `Zeta` (locked), `Alpha` (pinned), `Mid` (suggested) and `Beta` (suggested) and the person sorts by State
- **THEN** the rows read `Beta`, `Mid`, `Alpha`, `Zeta` (suggested, pinned, locked; ties by the source term)

#### Scenario: Searching by a form

- **WHEN** `Велемир` has the form `Велемиром` and the person types `велемиром` into the search field
- **THEN** only `Велемир` is shown

### Requirement: Lock only an entry that has a target

IF a change would leave a glossary entry pinned or locked with an empty target — setting the State to pinned or locked in
the table, emptying such an entry's target, confirming the Add term dialog with such a State and no target, or importing
a CSV row that is locked with no target — THEN the application SHALL refuse that change with the message
`A pinned or locked term needs a target.` and SHALL leave the glossary as it was.

**Source**: FR-GLOSS-03, FR-GLOSS-04, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a pinned or locked term is checked or replaced by its target wherever it occurs; with no target there is nothing to put back, so the name would vanish from the book. Every way into the glossary refuses such an entry rather than one of them letting it through.

#### Scenario: Locking a term with no target is refused in the table

- **WHEN** the row `Hale` has an empty Target and the person sets its State to locked
- **THEN** the State stays empty, `A pinned or locked term needs a target.` is shown, and `Hale` stays as it was

#### Scenario: Emptying a locked term's target is refused

- **WHEN** `Hale` → `Гейл` is locked and the person clears its Target
- **THEN** the target stays `Гейл` and `A pinned or locked term needs a target.` is shown

#### Scenario: The Add term dialog refuses a locked term with no target

- **WHEN** the person confirms Add term with `Justine`, no target, character, female and the State locked
- **THEN** the dialog stays open with `A pinned or locked term needs a target.` and nothing is added

#### Scenario: A CSV row locked with no target is refused

- **WHEN** an imported file has the header and the line 2 `Hale,,character,male,true`
- **THEN** line 2 is reported as refused because a locked term needs a target, and no `Hale` entry is added

#### Scenario: A pinned term with no target is refused too

- **WHEN** the row `Hale` has an empty Target and the person sets its State to pinned
- **THEN** the same message is shown and `Hale` stays as it was

### Requirement: Add a term through a dialog that refuses duplicates

WHEN the person confirms the Add term dialog with a source term, a target, a type, a gender and a State, the
application SHALL add that entry as the person's, without stress marks in the target where the target language asks for
that, and IF the source term has the glossary key of an existing entry or of one of its forms (see "Compare glossary
terms by one key"), THEN it SHALL refuse the addition and say so in the dialog.

**Source**: FR-GLOSS-04, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a name the scan missed can be added by hand; two entries for the same name would contradict each other, so the second is refused rather than silently merged. A pinned or locked term also needs a target (see "Lock only an entry that has a target").

#### Scenario: A new term is added

- **WHEN** the person adds `Justine` → `Жустіна`, character, female, locked
- **THEN** the table shows `Justine` with those values

#### Scenario: A duplicate differing only in case is refused

- **WHEN** `Justine` exists and the person adds `justine` → `Юстина`
- **THEN** the dialog stays open with a message that `justine` is already in the glossary and nothing is added

#### Scenario: A possessive of a held term is refused

- **WHEN** `Justine` exists and the person adds `Justine’s`
- **THEN** the dialog says `Justine’s` is already in the glossary and nothing is added

#### Scenario: A form of a held name is refused

- **WHEN** `Велемир` exists with the form `Велемира` and the person adds `Велемира`
- **THEN** the dialog says `Велемира` is already a form of `Велемир` and nothing is added

#### Scenario: Stress marks are removed from the typed target

- **WHEN** the person adds `Zotov` with the target `Зо́тов` and the target language's file asks for stress marks to be removed
- **THEN** the table shows `Зотов`

#### Scenario: A typed target is pinned unless the person locks it

- **WHEN** the person adds `Hale` → `Гейл` with the State left as offered
- **THEN** the entry is pinned with the origin person

### Requirement: Import and export the glossary as CSV

The application SHALL export the glossary as UTF-8 CSV with the header `term,target,type,gender,locked`, quoting as
RFC 4180 defines it, written whole through a new temporary file, with a single quote before a value that starts with
`=`, `+`, `-`, `@`, a tab or a carriage return; and WHEN a CSV is imported it SHALL update an entry matched by source
term or form, add the others as the person's entries, and report the malformed and refused rows by their lines while
importing the rest.

**Source**: FR-GLOSS-04, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a row that says locked is locked and any other row with a target is pinned; a series keeps its names across books, so a glossary must travel as a plain file any spreadsheet can open; one bad line must not throw away a hundred good ones, and a file whose every row has the same mistake gets one sentence naming it, not five thousand line numbers. A row that would lock a term with no target is refused like a malformed one (see "Lock only an entry that has a target").

#### Scenario: A term with a comma is quoted

- **WHEN** the glossary holds `Hale, Margaret` → `Гейл, Маргарет`, character, female, locked
- **THEN** the exported line is `"Hale, Margaret","Гейл, Маргарет",character,female,true`

#### Scenario: A malformed row is reported and skipped

- **WHEN** an imported file has the header, a valid line 2 `Hale,Гейл,character,male,true`, a line 3 `Milton,Мілтон`
  with two fields, and a valid line 4
- **THEN** lines 2 and 4 are imported and line 3 is reported as malformed

#### Scenario: Every row has a type the file may not use

- **WHEN** an imported file has the header and 5,000 rows, lines 2 to 5001, each with the type `person`
- **THEN** nothing is imported and the report reads "Imported 0 rows. 5,000 lines could not be read: 2–5001. The type must be one of: character, place, organisation, product, material, term, title, other." within seconds
- **AND** runs of lines are one span, at most ten spans are named, and each cause is said once

#### Scenario: Import updates an existing term

- **WHEN** the glossary holds `Hale` → `Хейл` and an imported line reads `Hale,Гейл,character,male,true`
- **THEN** the glossary holds one `Hale` entry with target `Гейл`, locked

#### Scenario: A locked row is locked and an unlocked row with a target is pinned

- **WHEN** an imported file has the lines `Hale,Гейл,character,male,true` and `Velk,Велк,character,male,false`
- **THEN** `Hale` is locked and `Velk` is pinned, both with the origin person

#### Scenario: A row that names a form updates the lemma's entry

- **WHEN** the glossary holds `Велемир` with the form `Велемира` and an imported line reads `Велемира,Велемир,character,male,false`
- **THEN** the glossary still holds one entry `Велемир`, with the target `Велемир`

#### Scenario: Stress marks are removed on import

- **WHEN** an imported line reads `Zotov,Зо́тов,character,male,false` and the target language's file asks for stress marks to be removed
- **THEN** the entry's target is `Зотов`

### Requirement: Render a locked term exactly as entered

WHILE a glossary entry is locked, the application SHALL hide each whole-word occurrence of its source term behind a
placeholder before the segment reaches the model and SHALL restore it with the entry's target rendering, never
matching the term inside a longer word or inside another placeholder.

**Source**: FR-GLOSS-03, EC-INLINE-3, `docs/README.md#retired-specification-ids`. In plain words: the model never sees a locked name, so it cannot misspell it; matching whole words only keeps `Hale` from being substituted inside `Whale`. A model that drops the placeholder fails the protected-span hard gate (see the quality-gates capability's "Treat each protected span's placeholder as a hard gate").

#### Scenario: A locked name is restored exactly

- **WHEN** `Hale` → `Гейл` is locked and the segment is `Hale opened the door.`
- **THEN** the model receives the name as a placeholder and the accepted target contains `Гейл`

#### Scenario: A longer word is left alone

- **WHEN** `Hale` is locked and the segment is `A whale and a Whale-boat.`
- **THEN** no placeholder is inserted for `Hale`

#### Scenario: An unlocked entry is not masked

- **WHEN** `Milton` → `Мілтон` is unlocked and the segment is `They left Milton.`
- **THEN** the model receives `Milton` as text

### Requirement: Give the model only the terms that occur in the chunk

WHEN a call is built, the application SHALL include only the glossary entries whose lemma or any attested form occurs
as a whole word in the window's source text, each with its type, its target and the gender when the person or the book
gave it, and never a likely gender. An entry whose target the model suggested and nobody accepted SHALL be listed
apart, and neither it nor a pinned entry SHALL be hidden behind a placeholder.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a small model's context is precious, so a two-hundred-entry glossary is trimmed to the names in play; type and gender let the model agree verbs and adjectives with a character in languages that inflect for them. Only a gender the person stated or the book proves is sent, because the model follows what the row says: a guessed gender is stored and shown to the person but never put in a request. A locked name is hidden behind a placeholder, so the model is told what that placeholder will read as.

#### Scenario: Only present terms are given

- **WHEN** the glossary holds `Hale`, `Milton` and `Baker Street` and the window mentions only `Milton`
- **THEN** the prompt lists `Milton` → `Мілтон` (place) and neither `Hale` nor `Baker Street`

#### Scenario: A locked name is listed by its placeholder

- **WHEN** `Hale` → `Гейл` (character, male) is locked and the segment `Hale opened the door.` is sent as
  `⟦g0⟧ opened the door.`
- **THEN** the prompt lists `⟦g0⟧ → Гейл, character, male`

#### Scenario: An entry with no target gives type and gender only

- **WHEN** the glossary holds `Moreau` (character, male, no target) and the window mentions `Moreau`
- **THEN** the prompt lists `Moreau` with `character` and `male` and no rendering

#### Scenario: A suggested rendering is a hint

- **WHEN** `Hale` → `Гейл` (character, male) is suggested and `Milton` → `Мілтон` is the person's, and the window mentions
  both
- **THEN** the prompt lists `Milton → Мілтон (place)` under the glossary heading and `Hale → Гейл (character,
  male)` under the suggested-renderings heading, and `Hale` is sent as written

#### Scenario: An empty glossary adds nothing

- **WHEN** the glossary is empty
- **THEN** the prompt carries no glossary terms

#### Scenario: Each entry is listed by what it holds

- **WHEN** a window names a pinned entry with the person's target, an entry with no target and a locked entry
- **THEN** the first is listed with its target rendering as guidance, the second by its type and gender alone, and the
  locked one — which the model sees only as a placeholder — as that placeholder with its rendering, type and gender

#### Scenario: The suggested renderings have their own heading

- **WHEN** a window names an entry whose target the model suggested and nobody confirmed
- **THEN** it is listed under `[Suggested renderings — not confirmed by the person]` with the line `Use each rendering
  unless it is clearly wrong; inflect it as the sentence needs.`
- **AND** it is never hidden behind a placeholder

#### Scenario: A form of a name selects its entry

- **WHEN** the glossary holds `Велемир` → `Велемир` (pinned, character, male) with the form `Велемира`, and the window's source holds only `Велемира`
- **THEN** the prompt lists `Велемир → Велемир (character, male)`

#### Scenario: A pinned name is a line, not a placeholder

- **WHEN** `Зотов` → `Зотов` is pinned and the window holds `Зотова`
- **THEN** the prompt lists the entry as a line and the source text `Зотова` is sent as written, with no placeholder

#### Scenario: A likely gender is not sent

- **WHEN** `Ivar` → `Івар` is a character whose gender is male, likely, and the window mentions `Ivar`
- **THEN** the prompt lists `Ivar → Івар (character)` with no gender
- **AND** a gender from the person or the book is listed

### Requirement: Keep the glossary editable while a translation runs

WHILE a translation of the project is at work (running, pausing, stopping, waiting on a stuck call, or waiting for the model), the Names & style screen SHALL keep the glossary editable under the banner "Translating is going on. Changes apply to the next segments translated." WHILE the Prepare stage of the run is running its names step, the screen SHALL be read-only instead, as the `app-shell` capability's "Make the screen that hidden work writes to read-only" says.

**Source**: `design.md#d20--prepare-steps-inside-the-run`, `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: hand edits stay possible because the next group of segments reads the glossary again. Which model actions are disabled while a translation runs, and the read-only screen while the names pass runs hidden, are the `app-shell` capability's rules.

#### Scenario: Typing a translation stays possible

- **WHEN** the translation of `Earth Gravity · EN → UK` is running and the person types `Велк` as the translation of `Velk`
- **THEN** the entry is stored, and the banner says the change applies to the next segments translated

#### Scenario: The names step of the run is the exception

- **WHEN** the run of `Earth Gravity · EN → UK` is in its Prepare stage and its names step is writing renderings
- **THEN** the glossary cannot be edited until the step ends, and it is editable again while the paragraphs are translated

### Requirement: Let every glossary column be resized

The glossary table SHALL let every column be resized, the last filling the remaining width, each column with a minimum width that keeps its header and a typical value whole, with grid lines, a header that stays visible and fixed row heights.

**Source**: N2 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: the person can widen what is cut, and a column can never be dragged so narrow that its content disappears. The minimum width of each column, including the new Forms and State columns, is a value of the task that builds the table, not of this requirement.

#### Scenario: A column can be resized

- **WHEN** the person drags the border of the Term column to 220 px, and then tries to drag the State column to 30 px
- **THEN** Term is 220 px wide, and State stops at its minimum, wider than 30 px, with its header `State` and the value `pinned` shown whole

### Requirement: Show the names pass's results with Undo all

WHEN the pass finishes, its dialog SHALL become a Results view with the subtitle "5 added · 0 removed · 1 changed · 49 steps · 1 min 48 s", the tabs Changes (Entry, Change, Before, After, grouped; a Why column when some row has a reason, and a Revert on each row) and Steps (the six steps with their request counts), and the actions Undo all, Show changed rows and Done.

**Source**: `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: the person sees every change the pass made and can give all of them back; the pass has six steps now that it reads no recurring words.

#### Scenario: Results list the changes

- **WHEN** the pass adds `Mira Holt` and `lantern` and drops `Hale`
- **THEN** the Results view shows "2 added · 1 removed" in its subtitle and lists the three changes in the Changes tab

#### Scenario: A reverted row reads as put back

- **WHEN** the person presses Revert on the row that added `lantern`
- **THEN** the row's chip reads "reverted", its After shows the value it has again, its words are muted, and Revert gives way to "Reverted"

### Requirement: Say so on the screen when every change of an operation is put back

WHEN every row an operation of Names & style changed is put back, by Undo all or one Revert at a time, the screen's line that announced the operation SHALL be replaced by "Undone: <operation> · every change it made is put back".

**Source**: `docs/README.md#retired-specification-ids`. In plain words: "Names prepared · model calls: 15" is no longer true once all of it is undone, and a line that claims work the tables no longer hold misleads.

#### Scenario: Undo all replaces the names pass's line

- **WHEN** the names pass ends with "Names prepared · model calls: 11" and Undo all puts back every row
- **THEN** the line reads "Undone: Prepare names automatically · every change it made is put back"

### Requirement: Run the Scan, Review and Translate actions in the same dialog with two steps

The Scan, Review and Translate actions on a card SHALL run the progress dialog with two steps, the action's requests and then the write, and SHALL NOT be hideable.

**Source**: N4 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: every model action looks the same, and only the long names pass can be hidden.

#### Scenario: A card action runs two steps and cannot be hidden

- **WHEN** the person presses Scan on the glossary card
- **THEN** the dialog lists two steps — the scan's requests and Write the results — and offers no Continue in background

### Requirement: Read an imported glossary file whole or not at all

WHEN a CSV is imported, the application SHALL read its columns by the header's names in any order, trim the term and
the target, take off the quote put before a formula-like value, and keep the last row of a term named twice, counting
such terms; IF the file is not UTF-8 or its header does not name the five columns once each, THEN it SHALL store nothing
and say which; IF storing fails part-way, THEN it SHALL put the glossary back as it was.

**Source**: FR-GLOSS-04, `docs/README.md#retired-specification-ids`. In plain words: a glossary file comes back from spreadsheets and other people, so its columns may be reordered, its cells padded, a name repeated, its encoding wrong; each of these is either read the way the person meant or refused with a reason they can act on, in their display language, and a file is never half imported.

#### Scenario: A header in another order is read by its names

- **WHEN** an imported file's header is `locked,gender,type,target,term` and its line 2 is `true,male,character,Гейл,Hale`
- **THEN** the glossary holds `Hale` → `Гейл`, character, male, locked

#### Scenario: A file that is not UTF-8 is refused by name

- **WHEN** an imported file holds the bytes `C3 28`
- **THEN** the import answers `ErrorCode.validation` with the details `reason=not-utf8`, and nothing is stored

#### Scenario: A term on two rows keeps the last

- **WHEN** an imported file has `Hale,Хейл,character,male,false` on line 2 and `hale,Гейл,character,male,true` on line 3
- **THEN** one row is imported, `Hale` → `Гейл`, and the report counts 1 duplicate

#### Scenario: A formula-like term survives a spreadsheet

- **WHEN** the glossary holds `=SUM(A1)` → `@home` and is exported
- **THEN** the exported line is `'=SUM(A1),'@home,other,unknown,false`, and importing it back gives `=SUM(A1)` → `@home`

#### Scenario: A storage failure part-way imports nothing

- **WHEN** the glossary holds `Milton` → `Мілтон`, an imported file changes `Milton` on line 2 and adds `Hale` on line 3,
  and storing line 3 fails
- **THEN** the import answers that failure and the glossary holds only `Milton` → `Мілтон`

### Requirement: Import a large glossary file in one write and say when a file holds no rows

WHEN a CSV is imported, the application SHALL read the stored glossary once and store all of the file's entries in one write, keeping the rules an edit follows (a row locked with no target refused, a changed target deferring the decided segments that used it, a person's gender shared with the other spellings of the person); IF the file holds no row (it is empty or holds only its header), THEN the result line SHALL say so after the count.

**Source**: FR-GLOSS-04, `docs/README.md#retired-specification-ids`. In plain words: row by row, every row read and wrote the whole stored glossary, so a 5,000-row file took about two and a half minutes with no sign of progress; in one write it takes seconds. And "Imported 0 rows." alone never said why nothing came in.

#### Scenario: Five thousand rows import in seconds

- **WHEN** a file of 5,000 rows, half of them naming a gender, is imported into a project stored in SQLite
- **THEN** all 5,000 entries are stored within 10 seconds

#### Scenario: A header-only file says it holds no rows

- **WHEN** a file holding only `term,target,type,gender,locked` is imported
- **THEN** the result line reads `Imported 0 rows. The file holds no rows to import.`

### Requirement: Group the inflected forms of a name into one lemma entry

WHEN the scan meets several written forms that the source language's name-ending table says can be forms of one name, the application SHALL hold them as one entry whose term is the dictionary (nominative) form and whose forms list the other attested forms, accepting the group when its nominative form is written in the book or at least two different forms point to the same one.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a Russian book writes `Велемир`, `Велемиром` and `Велемиру` for one man; without grouping each spelling became its own "name" and one run reported 381 false name swaps. The table of name endings is a mechanism any language may have; a language whose file sets none keeps one entry per written form.

#### Scenario: A nominative and an oblique form are one entry

- **WHEN** the source language is `ru` and the book writes `Велемир` 3 times and `Велемиром` 2 times mid-sentence
- **THEN** the glossary holds one entry `Велемир` with the form `Велемиром`, counted 5 times, and no entry `Велемиром`

#### Scenario: Two oblique forms that agree give the nominative

- **WHEN** the book writes `Градимиру` 2 times and `Градимиром` 2 times and never `Градимир`
- **THEN** the entry `Градимир` is held with those two forms and is marked as inferred

#### Scenario: One oblique form alone is not enough

- **WHEN** the book writes only `Градимиром`, 3 times
- **THEN** no lemma is inferred, and the form stays a candidate under its written spelling

#### Scenario: A language with no name-ending table keeps written forms

- **WHEN** the source language is `en` and the book writes `Wren` and `Wrens`
- **THEN** each stays its own entry

### Requirement: Resolve a form that fits two names by the clause around each mention

WHEN one written form can belong to two different names, the application SHALL decide each mention by the clause around it — a gendered verb ending after it, a preposition before it or a gendered form of address — and SHALL treat a mention with no such evidence as unsure: matched to both entries and giving no gender vote.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: `Велемира` is the genitive of the man `Велемир` and also the nominative of a woman `Велемира`; the clause usually settles which. A mention the clause cannot settle is not guessed: it counts for both names and votes for no gender, so one unclear sentence never decides who a character is. The Names & style table marks such an entry Unsure.

#### Scenario: A verb ending decides

- **WHEN** the source language is `ru`, the glossary holds `Велемир` (male) and `Велемира` (female), and the book writes `Велемира сказала тихо.`
- **THEN** the mention belongs to `Велемира` and counts as evidence that she is female

#### Scenario: A preposition decides

- **WHEN** the book writes `Мы пришли до Велемира.`
- **THEN** the mention belongs to `Велемир` as a masculine genitive

#### Scenario: A mention with no evidence is unsure

- **WHEN** the book writes `Это был портрет Велемира.`
- **THEN** the mention is matched to both entries and gives neither of them a gender vote
- **AND** each entry shows the Unsure mark

#### Scenario: A competition that changes nothing collapses

- **WHEN** the book writes only `Градовского`, 4 times, which could come from `Градовский` or `Градовской`, and both give the target `Градовський`
- **THEN** one entry is held, marked as inferred, under the more frequent class

### Requirement: Record where each glossary value came from

The application SHALL record the origin of an entry's gender, kind and target — person, book, rule or likely — SHALL let the person edit any value at any time, SHALL let an automatic value replace a stored one only when its origin is the same or higher in the order book, rule, likely and the stored one is not the person's, and SHALL let only the person's and the book's genders be enforced by checks.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a fact of the book is never confused with a hint: a likely value is shown to the person and may help them, but no request carries it and no check holds the text to it. A gender is never given the origin rule any more; the rule origin remains for a kind or a target that a rule of the code or a data file set, such as a title's rendering.

#### Scenario: A lower origin never replaces a higher one

- **WHEN** `Mara Quill` is female as the person set it and the model's answer is male
- **THEN** `Mara Quill` stays female with the origin person

#### Scenario: The person changes their own value

- **WHEN** `Mara Quill` is female as the person set it and the person changes her to male
- **THEN** `Mara Quill` is male with the origin person

#### Scenario: A value of the same origin is refreshed

- **WHEN** `Hale` → `Хейл` is a likely suggestion and the next review suggests `Гейл`
- **THEN** `Hale` reads `Гейл`, likely

#### Scenario: A higher origin replaces a lower one

- **WHEN** `Wren` is female, likely, and later a batched review cites two windows whose narration shows `she` for her
- **THEN** `Wren` is female with the origin book

#### Scenario: Only the person's and the book's genders are enforced

- **WHEN** `Ivar` is male, likely, and `Mara Quill` is female from the book, and a translated sentence gives each of them a verb of the other gender
- **THEN** the gender check raises a finding for `Mara Quill` and none for `Ivar`

### Requirement: Give each target a state of suggested, pinned or locked

The application SHALL give every glossary target one of three states: suggested (a hint nobody accepted), pinned (accepted: the name may take any of its forms, its spelling checked through the forms the target's name table generates) or locked (the exact text, hidden behind a placeholder and restored). A target the person types or imports SHALL be pinned unless the person chooses locked.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d4--name-forms-stress-marks-and-target-validation`, `docs/README.md#retired-specification-ids`. In plain words: a name that inflects cannot be hidden behind a placeholder, or its endings would be wrong; so accepted names are pinned, which fixes the dictionary form and lets the draft decline it, and only an exact text such as an identifier is locked. Enforcement comes from the state; the origin only says who produced the spelling.

#### Scenario: A suggested target is a hint

- **WHEN** `Hale` → `Гейл` is suggested
- **THEN** the draft is told it as a hint and nothing checks the draft against it

#### Scenario: A pinned target may be declined

- **WHEN** `Зотов` → `Зотов` is pinned and a draft writes `Зотова`
- **THEN** `Зотова` is accepted as a form of the entry
- **AND** a draft that writes `Зотев` is refused as a different spelling

#### Scenario: A locked target is restored exactly

- **WHEN** `ZX-81` → `ZX-81` is locked
- **THEN** the source is sent with a placeholder for it and the exact text is put back

#### Scenario: The person's typed target is pinned

- **WHEN** the person types `Гейл` for `Hale`
- **THEN** the entry is pinned with the origin person, and locked only if the person sets the State to locked

### Requirement: Ask the model for the most probable gender and kind of each bare name

WHEN the names pass or a model review finds characters with no gender from the person or the book, or entries of type other, the application SHALL ask the model, in batches of up to 40 bare names with no book text, for the most probable gender and kind of each, and SHALL store every answer that repeats its name as a likely value with its confidence.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a model knows that `Ivar` is almost always a man before it has read a page. Asking for the bare name costs about one call per 40 names, and the answer is always a value, never "unknown"; it is marked likely so nobody takes it for a fact, it is shown to the person only, and the book or the person overrides it.

#### Scenario: Every answer is a value

- **WHEN** the batch holds `Ivar`, `Mira Holt` and `Danube`, and the model answers `Ivar` male (0.8), `Mira Holt` female (0.9) and `Danube` river
- **THEN** `Ivar` reads male and `Mira Holt` female, both likely, and `Danube` is a place of kind river, likely
- **AND** the prompt offers male, female and neuter and no "unknown"

#### Scenario: A low confidence is shown

- **WHEN** the model answers `Sasha` female with confidence 0.55
- **THEN** `Sasha` reads `female · likely, low confidence`

#### Scenario: Batches of 40

- **WHEN** 95 names are open
- **THEN** three calls are made, with 40, 40 and 15 names

#### Scenario: A reply that does not repeat its name is asked again

- **WHEN** the model's answer for `Tobin` names `Tobias`, and then for `Tobin` in the next batch answers correctly
- **THEN** the first answer is dropped, `Tobin` is asked once more, and the second answer is stored
- **AND** a name the model never answers stays without a value

#### Scenario: Higher origins are not replaced

- **WHEN** the person set `Wren` female, the book decided `Mara Quill` female, and the model answers male for both
- **THEN** `Wren` and `Mara Quill` are unchanged

### Requirement: Render forms of address and common words by data and by the book, not by sound

WHEN targets are suggested for the glossary, the application SHALL render a title row whose term the language pair's `titleRenderings` lists (`mr`, `mrs`, `ms`, `miss`, `sir`, `dr` and so on) by that data, without asking the model, pinned with the rule as its origin, with a capital first letter where the term has one.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d16--titles-are-glossary-rows`. In plain words: a small model sounds `ms` out as `міз` and writes `Mr` in Latin letters, so the pair's file states the few certain words once. The row is pinned, not locked: a locked row is hidden behind a placeholder, which cannot decline («пане», «пана») and in the traced run was never even shown to the model (0 of 14 requests).

#### Scenario: A title of the pair's data is not asked

- **WHEN** the pair is English to Ukrainian and the title rows `ms` and `Mr` have no target
- **THEN** they get `пані` and `Пан` with no model call, pinned with the rule as origin

### Requirement: Translate a name that is also a common word in the book

WHEN a place, organisation or other name has its word written in lower case in the book at least as often as the scan's limit, the application SHALL treat it as an ordinary word to translate, not to sound out, and SHALL tell the model to translate such a word inside a longer name.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d5--likely-model-knowledge-and-target-suggestions-under-the-name-policy`, `docs/README.md#retired-specification-ids`. In plain words: a small model turns the plain word `Houses` into `Хаузиз`; the book itself shows which capitalised words are ordinary words.

#### Scenario: A place that is a common word is translated

- **WHEN** the book writes `houses` three times and `Houses` once, and `Houses` is a place under Transliterate
- **THEN** it is asked as a common word and `Будинки` is accepted

### Requirement: Check a suggested target against the target language's rules

WHEN a target is suggested or Accept all is pressed, the application SHALL reject the target, with a reason, if it holds a letter, accent mark or digit outside the target language's alphabet that the term does not hold in a word kept whole, mixes two alphabets in one word, repeats, whole or cut short, the rendering a prompt example gives another term, has no capital letter where the term has one, or has a different number of words than the term.

**Source**: `design.md#d47--a-name-is-checked-against-the-target-alphabet-and-the-model-is-trusted`, `design.md#d26--the-book-brief-has-no-language-specific-rows`, `research/review-digest.md#owner-decisions`. In plain words: a small model sometimes writes a stray letter from another alphabet (`Бі숍`, `Малcolm`) or copies a prompt example (`Гарро` for a name that sounds nothing like it); the code refuses it before it can be accepted and says why. Each target language's file lists its whole alphabet, so the check is the same for every language; a language whose file lists none is checked only for Latin letters in a non-Latin target. What the term already holds is the author's choice and stays: a symbol (`D@vid` → `Д@від`), a digit, or a word kept whole (`Star хаус`, `UH-60`) — but never one word that mixes alphabets (`Софiя` with a Latin `i`). Punctuation and quote marks are never judged. The example rule judges a suggestion and its retry, where the request's examples are known, and a cut-short counts only for a one-word example target. A hyphenated word counts as its parts on both sides; the letter a language writes for one of two spellings of one sound is never refused. A translated common word may stand in lower case (`місто` for `City`) and the later part of a hyphenated name may too (`Бейкер-стріт`), so only a target with no capital at all for a capitalised term is refused for its capitals. Every rule reads a key the target language's file may set; a language that sets none is not judged by it. The Book Brief no longer stores a hard-g choice, so no suggestion is refused for it; the two letters still count as one when forms are compared.

#### Scenario: A forbidden letter is rejected

- **WHEN** the target is Ukrainian and the suggestion for `Sinn` is `Сын`, whose `ы` the file forbids
- **THEN** it is rejected with the reason "letter not in the target alphabet"

#### Scenario: A letter from another alphabet is rejected and named

- **WHEN** the target is Ukrainian and the suggestion for `Bishop Arno Velt` is `Бі숍 Арно Вельт`
- **THEN** it is rejected, and the retry's row says the rendering has characters outside the Ukrainian alphabet: `"숍"`

#### Scenario: What the term already holds is kept

- **WHEN** the target is Ukrainian and the suggestions are `Д@від` for `D@vid`, `Star хаус` for `Star хаус` and `Мірра «Ліс»` for `Mirra Wood`
- **THEN** none is rejected

#### Scenario: One word may not mix alphabets

- **WHEN** the target is Ukrainian and the suggestion for `Софiя` (Latin `i`) is `Софiя`
- **THEN** it is rejected with the reason "letter not in the target alphabet", and `Софія` passes

#### Scenario: A prompt example is not a rendering

- **WHEN** the target is Ukrainian, the request's example renders `Mossgrove` as `Моссгроув`, and the suggestions for `Pellier` are `Моссгроув` and `Моссгро`
- **THEN** both are rejected with the reason "it copies an example from the instructions", while `Моссгроув` for a book's own `Mossgrove` passes

#### Scenario: A lost word is rejected

- **WHEN** the suggestion for `Varno City` is `Варно`
- **THEN** it is rejected with the reason "different number of words", while `Варно Сіті` passes

#### Scenario: A capital is kept

- **WHEN** the suggestion for `Hale` is `гейл`
- **THEN** it is rejected with the reason "capitalisation differs"

#### Scenario: A hyphenated name and a translated common word pass

- **WHEN** the suggestion for `Baker Street` is `Бейкер-стріт` and the suggestion for `Varno City` is `місто Варно`
- **THEN** both pass: each has two words counted by their parts and a capital letter

#### Scenario: A declared convention is not rejected for its hard g

- **WHEN** the target is Ukrainian and the suggestion for `Garcia` is `Ґарсія`, and another book's suggestion is `Гарсія`
- **THEN** neither is rejected for its hard g

#### Scenario: Alternatives of a convention are one name when forms are compared

- **WHEN** `Гарсія` is pinned and a draft writes `Ґарсії`
- **THEN** the draft's word is read as a form of the same name, not as a different spelling

### Requirement: Remove stress marks from every target the application takes in

WHERE the target language's file asks for it, the application SHALL remove stress marks from every target it takes in — a model's suggestion, an imported row, a typed edit and a learned rendering — by decomposing the text, dropping the acute and grave combining marks and recomposing it, so that the marks of `й` and `ї` survive.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d4--name-forms-stress-marks-and-target-validation`, `docs/README.md#retired-specification-ids`. In plain words: a model writes `Зо́тов` with an invisible accent that matches no text in the book, and the name then fails every comparison. Removing the accents on the way in keeps every stored spelling plain; a language such as Bulgarian, which writes a grave on `ѝ`, does not ask for it.

#### Scenario: An acute accent is removed

- **WHEN** a suggestion arrives as `Зо́тов`
- **THEN** it is stored as `Зотов`

#### Scenario: The breve of й and the diaeresis of ї stay

- **WHEN** a typed target is `Йо́сип` or `Ї́жак`
- **THEN** it is stored as `Йосип` or `Їжак`, with the `й` and the `ї` unchanged

#### Scenario: A grave accent is removed

- **WHEN** an imported target holds `ѐ`
- **THEN** it is stored as `е`

#### Scenario: A language that does not ask keeps its marks

- **WHEN** the target language's file does not ask for stress marks to be removed and a typed target holds `ѝ`
- **THEN** the target is stored as typed

### Requirement: Generate the forms of a target from the target language's name table

WHERE the target language's file sets a name-ending table, the application SHALL generate from a pinned target and the entry's gender its case forms and its vocative, including the vowel changes the file lists, and SHALL accept any generated form as the entry's rendering; where the file sets none, the only form is the target itself.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d4--name-forms-stress-marks-and-target-validation`, `docs/README.md#retired-specification-ids`. In plain words: a pinned name has to be allowed to decline, but only in the ways the language really allows; a table of endings and vowel changes in the language's own file lets the code tell `Зотова` (a form of `Зотов`) from `Зотев` (another spelling). The table is a mechanism any language may have.

#### Scenario: Forms of a masculine name

- **WHEN** the target language is Ukrainian and `Зотов` (male) is pinned
- **THEN** its forms include `Зотова`, `Зотову` and `Зотовим`, and its vocative is `Зотове`

#### Scenario: A vowel change is listed

- **WHEN** `Лев` (male) is pinned and the file lists the change from `е` to a soft sign before the ending
- **THEN** `Льва` is one of its forms

#### Scenario: The most specific row of the entry's gender is read

- **WHEN** the target language is Ukrainian, `Рудакова` (female) is pinned, and the file lists both `ова|f` and `а|f`
- **THEN** its forms include `Рудакової` and `Рудаковою` from the longer row `ова|f`, none from a masculine row, and an entry of unknown gender is given the forms of both genders

#### Scenario: Each word of a target declines

- **WHEN** `Тарас Зотов` (male) is pinned
- **THEN** its forms include `Тараса Зотова` and `Тарасом Зотовим`, at most 64 combined forms in all

#### Scenario: No table gives only the target

- **WHEN** the target language's file sets no name-ending table
- **THEN** the only form of a pinned name is the target itself

### Requirement: Flag a target that is not a dictionary form

WHERE the target language's file sets keys for oblique endings or counts words, the application SHALL flag a target that ends like an oblique or vocative form or has a different number of words than its term (a hyphenated word counting as its parts on both sides), SHALL compute the flag when the row is shown without storing it, and SHALL keep a flagged row out of Accept all.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d4--name-forms-stress-marks-and-target-validation`, `docs/README.md#retired-specification-ids`. In plain words: a person can type `Алєксєю` (a vocative) or paste a form into the Translation cell; the table says "not the dictionary form" instead of silently pinning it. The flag is computed, so changing the language file or the target changes it at once, and a language whose file sets no such key is never flagged.

#### Scenario: An oblique ending is flagged

- **WHEN** the target for `Valdor` is `Валдором` and the file lists `-ом` as non-nominative
- **THEN** the row shows "not the dictionary form" and Accept all leaves it out

#### Scenario: A vocative is flagged

- **WHEN** the target for `Alexei` is `Алєксєю` and the file lists `-ю` as a vocative ending
- **THEN** the row shows "not the dictionary form"

#### Scenario: A different word count is flagged, a compound is not

- **WHEN** the target for `Varno City` is `Варно`, the target for `Smith-Jones` is `Сміт-Джонс`, and the target for `Baker Street` is `Бейкер-стріт`
- **THEN** the first row is flagged "different number of words", and the second and third are not

#### Scenario: A language with no such key is never flagged

- **WHEN** the target language's file sets no oblique endings
- **THEN** no row is flagged for its ending

### Requirement: Read past-tense verbs after a name as gender evidence

WHERE the source language's file lists past-tense endings that show gender, the application SHALL count the first past-tense verb after a mention of a name, in the same clause, outside speech and with no other name between, as gender evidence for that name, and SHALL write the gender with the origin book when five or more such verbs are counted and 90 % or more of them show one gender.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: in Russian and Ukrainian the verb itself says who acted (`сказала`, `сказал`), so the grammar of the sentence, not a guess about whose pronoun follows, shows a woman's gender. The verb must follow the name in the same clause with no other name between, and five agreeing verbs are needed, so one odd sentence decides nothing. The endings come from the source language's file, so any language with gendered past forms gains by data alone.

#### Scenario: Another name between stops the evidence

- **WHEN** the book writes `Ольга и Велемир ушёл`
- **THEN** `ушёл` is a vote for `Велемир` only

#### Scenario: Speech and plural forms do not count

- **WHEN** the book writes `«Ольга пришла», сказал он` and `Ольга и Велемир пришли`
- **THEN** neither verb is evidence for `Ольга`

#### Scenario: A language with no such data gives no verb evidence

- **WHEN** the source language is `en`
- **THEN** only the pronouns are counted

#### Scenario: A genitive does not take the verb

- **WHEN** the source language is `ru` and the book writes `Ключ Велемира лежал на столе.`
- **THEN** `лежал` is no vote for `Велемир`: a verb counts only after a mention written as the entry's term, since an oblique form such as `Велемира` is not the subject of the clause

#### Scenario: A particle between the name and the verb is allowed

- **WHEN** the book writes `Велемир тихо ушёл.`
- **THEN** `ушёл` is one vote for male, the words the source file lists in `pastSkipWords` being passed over, while a comma, a word that is no past form (`Ольга, наверное, ушла.`) or a word on the file's `pastNotVerbs` list (`стол`) ends the search

#### Scenario: A feminine verb counts for the name before it

- **WHEN** the source language is `ru` and the book writes `Ольга пришла`, `Ольга сказала`, `Ольга ушла`, `Ольга села` and `Ольга встала`
- **THEN** `Ольга` reads female with the origin book
- **AND** with only the first three sentences no gender is written from the verbs

### Requirement: Register a gender-changed deferral when an enforced gender arrives

WHEN an entry's gender from the person or the book appears or changes after segments naming it were decided, the application SHALL register a gender-changed deferral for each of those segments, except for an entry that had no gender at all, whose waiting deferrals stay, and SHALL register none for a likely value.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a likely gender was never checked, so when the person or the book later confirms it, even to the same value, the text decided meanwhile may disagree and must be looked at. This capability records the deferral; resolving it is the translation-pipeline capability's rule for the Proofread stage.

#### Scenario: A confirmed likely value defers the segments

- **WHEN** `Ivar` was male, likely, 4 segments naming him were decided, and the person sets male
- **THEN** 4 gender-changed deferrals are registered, one on each of those segments

#### Scenario: A changed enforced value defers the segments

- **WHEN** `Mara Quill` was female from the book, 2 segments naming her were decided, and the person sets male
- **THEN** 2 gender-changed deferrals are registered

#### Scenario: An entry with no gender keeps its waiting deferrals

- **WHEN** `Tobin` had no gender, 3 decided segments naming him carry the deferrals that wait on his gender, and the book later decides male
- **THEN** the 3 waiting deferrals stay, now with their fact arrived, so each of the 3 segments is looked at, and no gender-changed deferral is added beside them

#### Scenario: A gender the person sets after the run reaches every segment that names the entry

- **WHEN** `Sam` had no gender during the run, two decided segments name `Sam` with waiting deferrals, and after the run the person sets female
- **THEN** the two waiting deferrals have their fact and are settled by the Proofread stage the next Continue runs, and no second deferral is recorded on either segment

#### Scenario: A likely gender confirmed by the book defers the segments too

- **WHEN** `Corin Ashby`'s gender was likely male, three decided segments name him, and the windows a batched review cites then prove male
- **THEN** one gender-changed deferral is registered on each of the three segments, although the value did not change

#### Scenario: A likely or rule value registers nothing

- **WHEN** the model's likely value for `Ivar` arrives after segments naming him were decided
- **THEN** no deferral is registered

### Requirement: Log the names pass as counts and never as names

WHEN a names pass ends, the application SHALL write one INFO line to the run log with the numbers of entries, forms, and genders by origin (book, likely), the entries without a gender and the rejected suggestions, and SHALL put no name, rendering or book text in it.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: the always-on run log must say what the pass did so a bad result can be traced, but it is a file the person may share, so it holds counts and choices only. No gender has the origin rule any more, so the line has no such count.

#### Scenario: No name appears

- **WHEN** the pass handled `Ivar`, `Велемир` and `Mara Quill`
- **THEN** none of those names, no target and no sentence of the book is in the run log

#### Scenario: The counts are written

- **WHEN** a pass ends with 37 entries, 58 forms, 12 genders from the book, 6 likely, 19 entries with no gender and 3 rejected suggestions
- **THEN** the run log holds `names pass entries=37 forms=58 book=12 likely=6 noGender=19 rejected=3`

### Requirement: Estimate the names pass from the seconds measured on this model

WHEN the names pass is about to start, the application SHALL estimate its time as the sum, over the kinds of call the dial's plan makes, of the number of calls times the seconds per call stored for the chosen model, and SHALL label it "measured on this model"; without stored seconds it SHALL scale the built-in constants by the model's measured speed, or else show them, labelled "estimate".

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d3--the-book-map-lemma-entries-origin-target-state`, `docs/README.md#retired-specification-ids`. In plain words: a fixed guess of "about 1 min" was wrong by a factor of ten on a slow model; the app now stores the seconds each kind of call took on that model and multiplies. At the end of every pass and run the measured seconds per kind are stored again. While the pass runs, the figures line uses the steps left times the measured seconds per kind.

#### Scenario: Stored seconds give a measured estimate

- **WHEN** the plan is 5 reading calls, 1 name-knowledge call and 1 suggestion call, and the model has stored 15, 15 and 30 seconds for those kinds
- **THEN** the estimate is 120 seconds and the card reads "About 2 min, measured on this model."

#### Scenario: A measured speed scales the constants

- **WHEN** the model has no stored seconds, its measured speed is 6.88 seconds per segment, and the built-in reference speed is 3.44 seconds per segment
- **THEN** the built-in per-call figures are doubled and the card says "estimate"

#### Scenario: Nothing measured shows the built-in figures

- **WHEN** nothing is measured for the model and the plan is 15 Balanced calls
- **THEN** the card reads "About 1–2 min, estimate."

#### Scenario: The pass stores what it measured

- **WHEN** a pass ends
- **THEN** the seconds per call kind it measured are stored on the chosen model, replacing the earlier figures for those kinds

### Requirement: Take a character's gender only from the person or from evidence the code verifies

The application SHALL write a character's gender with the origin book only from windows a batched review cites in which the code itself reads the claimed pronoun for the name, or from five or more gendered past-tense verbs right after the name of which 90 % agree; SHALL keep a gender that rests on the readings' verified quotes alone as likely; and SHALL set no gender from a count of pronouns near the name, from a list of first names or from the way the book declines the name.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a name row is followed almost always, so a wrong gender on it is repeated through the book; in the traced run a man was marked female because the code counted three "she" that belonged to a woman standing beside him, and the wrong value went into 13 requests. A count cannot tell whose pronoun it is, so it no longer decides, confirms or overrules anything, and a first name or a declined form is a guess about the language, not a fact of the book. What the code verified before it still verifies: the windows a review cites, and the verb that agrees with the name. The quotes of the single-name readings alone give a likely gender, as they did before: it is shown to the person, never sent in a request and never enforced. Everything else stays "not specified", which is the honest value.

#### Scenario: A neighbour's pronouns set nothing

- **WHEN** the book writes `she` in the sentence after `Corwin` three times and `he` once, each `she` being a woman who stands beside him, and no reading of `Corwin` quotes a pronoun
- **THEN** the row `Corwin` has gender "not specified", carries no `rule` chip, and no request lists a gender for `Corwin`

#### Scenario: A first name sets nothing

- **WHEN** an English book holds the character row `Mirabel` and a run prepares it with no model reading
- **THEN** `Mirabel` has gender "not specified"

#### Scenario: A declined form sets nothing

- **WHEN** the source language is `ru`, the row `Велемир` holds the form `Велемира`, and no verb and no cited window shows a gender
- **THEN** `Велемир` has gender "not specified"

#### Scenario: Two verified quotes give a likely gender

- **WHEN** two readings of `Corwin` quote `He nodded` and `He turned away`, the code finds each quote in the narration of the window that reading cites, and no review and no verb says more
- **THEN** `Corwin` reads male, likely, and no request lists a gender for `Corwin`

#### Scenario: The windows a review cites make the gender the book's

- **WHEN** a batched review answers `Corwin` a person, male, citing windows 1 and 3, and in both the code reads `he` outside speech as the pronoun of `Corwin`
- **THEN** `Corwin` reads male with the origin book, and the requests that name him list `male`

#### Scenario: Five agreeing verbs make the gender the book's

- **WHEN** the source language is `uk` and the narration writes `Орися сказала`, `Орися пішла`, `Орися сіла`, `Орися встала` and `Орися глянула`, with no masculine verb after the name
- **THEN** `Орися` reads female with the origin book

### Requirement: Propose the book's titles and forms of address as glossary rows

WHEN the deterministic scan runs and the book's running text uses a word of the source language's bundled title list at least 3 times, the application SHALL propose it as one glossary row of kind title, in lower case and with no gender, whose target is the rendering the language pair's title data gives, pinned with the origin rule, or empty when that data does not list the word.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `research/review-digest.md#consistency-numbers`, `design.md#d16--titles-are-glossary-rows`. In plain words: one whole book rendered "Mr" as «містер» 83 times and as «пан» 12 times, and the rows that should have held it steady were never sent: they sat in a separate list as locked rows, and a locked row is shown to the model only when its word is hidden behind a token, which it never was (0 of 14 requests). As ordinary pinned glossary rows they are sent with every request that holds the word, and a pinned word may still decline («пане», «пана»). The list of titles is a data file any source language may have; a language with no file proposes none.

#### Scenario: Titles with pair data get their rendering

- **WHEN** an English book writes `Mr.` 4 times and `sir` 3 times and the target is Ukrainian, whose pair data lists `mr>пан` and `sir>сер`
- **THEN** the glossary gains the rows `mr` → `пан` and `sir` → `сер`, each of kind title, pinned, with the origin rule and no gender

#### Scenario: A title without pair data has no target

- **WHEN** the book writes `Captain` 3 times and the pair data lists no rendering for `captain`
- **THEN** the glossary gains the row `captain` of kind title with no target

#### Scenario: A rare title is not proposed

- **WHEN** the book writes `Mrs` twice
- **THEN** no row `mrs` is proposed

#### Scenario: A title row reaches the request

- **WHEN** the row `mr` → `пан` is pinned and a window's source holds `Mr. Hale`
- **THEN** the request lists `mr → пан (title)` and sends `Mr.` as written, with no placeholder

#### Scenario: A removed title stays removed

- **WHEN** the person removed the row `sir` and the scan runs again
- **THEN** `sir` is not proposed

#### Scenario: A language without a title list proposes none

- **WHEN** the source language has no bundled title list
- **THEN** no title row is proposed

### Requirement: Pin a name's rendering once the book agrees on it

WHEN the Translate stage of a run ends, the application SHALL, with no model call, pin with the origin book the rendering of each one-word character, place, title or other row whose target is suggested, WHERE the row's source is named in at least 5 decided body paragraphs and at least 80 % of those that hold any rendering of it hold one rendering or a form of it; that rendering SHALL become the row's target.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `research/review-digest.md#consistency-numbers`, `design.md#d17--the-consistency-pass-agreement-pinning-and-the-sweep`. In plain words: almost every name of a real run stays "suggested", and nothing holds the book to a suggestion: one whole book spelled its main character a second way in 14 of 637 paragraphs. Rows with a right rendering are kept in 98–100 % of paragraphs, while the rows that really are undecided sit at 58 % and 75 %, so 80 % separates the two groups; 5 paragraphs keep a rare name from being pinned on one or two uses. Both numbers are starting values, confirmed on whole books before they are kept (`design.md#d17--the-consistency-pass-agreement-pinning-and-the-sweep`). The book's own majority wins over the unconfirmed suggestion because it is what the reader will see in most places.

#### Scenario: A book that agrees pins the row

- **WHEN** `Hale` → `Гейл` is suggested, 20 decided body paragraphs name `Hale`, 19 hold `Гейл` or a form such as `Гейла`, and 1 holds `Хейл`
- **THEN** the row reads `Гейл`, pinned, with the origin book

#### Scenario: The book's rendering wins over the suggestion

- **WHEN** `Hale` → `Хейл` is suggested and 19 of the 20 paragraphs that name `Hale` hold `Гейл`
- **THEN** the row reads `Гейл`, pinned, with the origin book

#### Scenario: A split book pins nothing

- **WHEN** 26 paragraphs name the place `Velk`, 15 hold `Велк` and 11 hold `Вельк`
- **THEN** the row stays suggested (58 % is below 80 %)

#### Scenario: A rare name is not pinned

- **WHEN** 4 decided paragraphs name `Tobin` and all 4 hold `Тобін`
- **THEN** the row stays suggested

#### Scenario: The person's rows are not touched

- **WHEN** `Milton` → `Мілтон` is pinned by the person and 9 of 10 paragraphs hold `Мільтон`
- **THEN** the row still reads `Мілтон`, pinned, with the origin person

#### Scenario: A rendering the book never writes as a word is not pinned

- **WHEN** the place `Velma` → `Вельм` is suggested and the 15 paragraphs that name `Velma` hold only `Вельма`, `Вельму` and `Вельми`, never `Вельм` itself
- **THEN** the row stays suggested `Вельм`, and no paragraph is swept

#### Scenario: Another spelling of the same first letters stays a rival

- **WHEN** `Isabel` → `Ізабель` is suggested, 8 paragraphs hold `Ізабель` and 12 hold `Ізабела`
- **THEN** the tally counts `Ізабель` and `Ізабела` as two renderings

#### Scenario: A name the book writes mostly in an oblique case is not filled

- **WHEN** the empty place row `Velma` is named in 21 paragraphs holding `на Вельмі` 10 times, `Вельми` 6, `Вельму` 3 and `Вельма` 2
- **THEN** the row stays empty: `Вельмі` reads only as an oblique case and is never pinned

#### Scenario: A genitive is counted with its title

- **WHEN** the title `sir` → `пан` is pinned, 10 paragraphs hold `пан`, 5 hold `пана` and 4 hold `пан і пані`
- **THEN** the tally counts one rendering `пан` in 19 paragraphs and no rendering `пана`

### Requirement: Fill a frequent row that has no target from the book's own rendering

WHEN the Translate stage of a run ends and a one-word character, place, title or other row with no target is named in at least 10 decided body paragraphs, the application SHALL, with no model call, give the row the rendering most of those paragraphs use: pinned with the origin book WHERE the paragraphs agree on it by the rule of "Pin a name's rendering once the book agrees on it", and as a suggested target otherwise.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `research/review-digest.md#consistency-numbers`, `design.md#d17--the-consistency-pass-agreement-pinning-and-the-sweep`. In plain words: a row with no target tells the model only the kind of the word, so each paragraph spells the name afresh: a place with an empty row came out two ways, 23 and 4 times in one run and 15 and 11 in another. A row the book uses ten times or more must not stay empty; the book's own most used spelling is the cheapest right answer, and where the book is split the spelling is stored only as a hint for the next call and the review. Ten uses is the review's figure and a starting value, confirmed on whole books in the same way as the agreement bar.

#### Scenario: An agreed spelling is pinned

- **WHEN** the row `Harrowgate` has no target, 27 decided paragraphs name it, 23 hold `Гарроуґейт` and 4 hold `Харроугейт`
- **THEN** the row reads `Гарроуґейт`, pinned, with the origin book (85 %)

#### Scenario: A name the Names step never classified is filled the same way

- **WHEN** the person skipped the Names step, so the row `Vorn` has kind other and no target, and 12 decided paragraphs name it, all holding `Ворн` or a form such as `Ворна`
- **THEN** the row reads `Ворн`, pinned, with the origin book, and Export lists `Vorn` as the same all through

#### Scenario: A split spelling is stored as a hint

- **WHEN** the row `Velk` has no target, 26 decided paragraphs name it, 15 hold `Велк` and 11 hold `Вельк`
- **THEN** the row reads `Велк`, suggested

#### Scenario: Competing renderings are counted by the paragraphs that hold them

- **WHEN** the row `Velk` has no target and the 26 decided paragraphs that name it hold `Велк` or a form such as `Велка` in 15 and `Вельк` or a form of it in 11
- **THEN** each rendering is counted once for every paragraph that holds a form of it, `Велк` leads with 15 of 26 (58 %, below the 80 % bar), and the row reads `Велк`, suggested, not pinned
- **AND** the rendering report lists the row as split with the counts 15 and 11

#### Scenario: A row under ten uses stays empty

- **WHEN** the row `Tobin` has no target and 9 decided paragraphs name it
- **THEN** the row still has no target

#### Scenario: A name of several words is reported, not filled

- **WHEN** the row `Marrow Lane` has no target and 12 decided paragraphs name it
- **THEN** the row still has no target and the rendering report lists it as "no rendering"

### Requirement: Keep no list of recurring common words

The application SHALL keep no list of recurring common words beside the glossary and SHALL make no model call that judges whether a common word of the book is a term.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `research/review-digest.md#f13--about-40--of-the-run-time-buys-nothing-in-the-exported-book`, `research/review-digest.md#time-breakdown-of-the-traced-run`, `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: the list of "recurring terms" was filled with ordinary words (about 30 of 37 rows in the traced run), its rows changed nothing a reader could see, two rows were overwritten with wrong values during the run, and the model calls that judged those words cost 204 seconds, a tenth of the run, 58 of 60 of them answering nothing. A word the person wants held steady is added to the glossary by hand as a row of kind term, where it is sent and checked like any other row.

#### Scenario: A common word is neither listed nor asked about

- **WHEN** a book writes `Warden` with a capital mid-sentence 3 times and `warden` in lower case 9 times, and a run prepares it
- **THEN** no row and no list entry for `warden` is created, and no model call asks about `warden`

#### Scenario: Names & style shows one table

- **WHEN** Names & style opens for a project
- **THEN** it shows the glossary table and no Recurring terms card

#### Scenario: A repeated word is added by hand

- **WHEN** the person adds `warden` → `наглядач` with the kind term
- **THEN** the glossary holds the row, pinned, and each request whose window holds `warden` lists it

### Requirement: Treat every spelling of one person as one person for gender

The application SHALL group the glossary entries that name one person into a cluster, computed from the entries alone
each time it is needed (no stored field, and no book index is needed), and SHALL treat the cluster as one person for
gender: a review SHALL end with one gender for the cluster, and a gender the person chooses for one member SHALL be
written to the others, a gender the person set never being overwritten.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a book calls one woman `Zephra` and `Zephra Quillon`; one verified quote for each spelling is too little to suggest a gender for either, two together suggest it for both, and a review ends with one gender for all the spellings, so the model is never left to give them two. A gender the person sets for one spelling is theirs for all of them, but `Mrs Venn` is not joined to `Arlo Venn`: she may be his wife.

#### Scenario: A short name and a full name are one person

- **WHEN** the glossary holds `Arlo`, `Venn` and `Arlo Venn`, all characters
- **THEN** each of the three has the other two in its cluster
- **AND** with `Mira Venn` added `Venn` joins neither, `Arlo` still joins `Arlo Venn` and `Mira` would join `Mira Venn`

#### Scenario: Only the first or the last word, only a character or an untyped entry

- **WHEN** the glossary holds `Dane` and `Arlo Dane Venn`, or `Venn` of type place and `Arlo Venn`
- **THEN** the entries are alone

#### Scenario: A gendered honorific joins only a name of its gender

- **WHEN** the glossary holds `Mrs Venn` and `Arlo Venn` (male, or of no gender and not a listed first name)
- **THEN** `Mrs Venn` is alone
- **AND** with `Mira Venn` (female) she joins it, `Mr Venn` joins `Arlo Venn` but not `Mira Venn`, and `Dr Venn` joins either

#### Scenario: The person's gender spreads and is never overwritten

- **WHEN** the person sets `Arlo` male and `Arlo Venn` is a suggested female
- **THEN** `Arlo Venn` becomes male as the person's, and a CSV row that sets a gender does the same
- **AND** WHEN `Arlo` is male and `Arlo Venn` female, both set by the person, they stay as they are

#### Scenario: Clearing a gender does not spread

- **WHEN** the person clears `Arlo`'s gender
- **THEN** `Arlo Venn` keeps its gender

#### Scenario: The anchor and the members of a cluster

- **WHEN** the glossary holds a multi-word entry of type character that does not open with a title (`Arlo Venn`)
- **THEN** it is an anchor, and an alias is never an anchor or a member
- **AND** a one-word entry of type character or untyped joins an anchor WHEN its word is the anchor's first or last word
  (never a middle word) and exactly one anchor holds it; a place, a term or a title never joins, and a surname two
  anchors share joins neither

#### Scenario: An honorific form joins the one anchor with that surname

- **WHEN** an honorific form (a title of the book's language from the bundled list, with or without a full stop, and a
  surname: `Mr Venn`, `Dr Venn`) names a surname
- **THEN** it joins the one anchor with that surname, and does not count as an anchor itself
- **AND** WHEN the title shows a gender (the language file's `femaleTitles` and `maleTitles`: `Mrs`, `Miss`, `Ms`, `Mr`)
  it joins only WHEN the anchor's gender (the entry's, else the first-name list's for its first word) is the same, so an
  unknown or another gender keeps `Mrs Venn` a person of her own

#### Scenario: A review ends with one gender for each cluster

- **WHEN** a review ends
- **THEN** the cluster gets the person's gender WHEN any member holds one the person set (the other members take it as
  the person's, and two members with different person-set genders are all left alone); else the verified one, else the
  suggested one, written to the members of a lower rank, with members that disagree at the top rank left alone
- **AND** a gender the person set is never overwritten

#### Scenario: A gender the person chooses is written to the other members

- **WHEN** the person chooses a gender for an entry (the table, the Add dialog, a CSV row) and the entry now holds it as
  the person's after a change (confirming a suggested or verified gender included)
- **THEN** the other members get it as the person's
- **AND** clearing a gender, editing a target or any other field does not change the other members

#### Scenario: The character sheet lists a member under its anchor

- **WHEN** the anchor has a gender and a member has none or the same
- **THEN** the sheet lists the member under its anchor, and on a line of its own WHEN the genders differ

#### Scenario: The verified quotes of every spelling are pooled

- **WHEN** one reading of `Zephra` quotes `She laughed` and one reading of `Zephra Quillon` quotes `She stood up`, and the code finds each quote in the narration of its window
- **THEN** the two quotes are pooled, and both entries read female, likely
- **AND** one quote alone would have suggested no gender for either

### Requirement: Show the glossary as the one editable table of Names & style

The Names & style screen SHALL show the glossary as its one table, with the columns Term, Kind, Forms, Translation (an empty one shows the placeholder "No target"), State (suggested, pinned or locked), Gender and a remove cross, with an origin chip (person, book, rule or likely) on Kind and Translation and (person, book or likely) on Gender, under the purpose line "Names of people and places — written the same way every time. Set the gender so names take the right grammatical form."

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`, `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: each value says where it came from, so the person can tell a fact of the book from a guess; this is where the person settles spellings before translating, if they want to. A gender is the person's, the book's or a likely value (the readings' verified quotes alone, or the model's answer for the bare name); no gender comes from a rule any more. The table explains its purpose, a changed row is marked on its edge so the term is never cut, an empty table says what to do, and the glossary is the only table of the screen.

#### Scenario: A scanned entry appears unlocked

- **WHEN** the scan proposed `Hale`
- **THEN** its row shows Term `Hale`, Kind `other`, an empty Forms cell, an empty editable Translation with the placeholder "No target", an empty State and Gender "—"

#### Scenario: Editing a target and locking it

- **WHEN** the person types `Гейл` into the Translation of `Hale` and sets its State to locked
- **THEN** the glossary entry `Hale` reads target `Гейл`, locked, with the origin person

#### Scenario: An empty glossary still offers the start

- **WHEN** the project's glossary holds no entry
- **THEN** the table reads "No names yet. Scan the book for them, or add one." with the buttons Scan the book and + Add
- **AND** Start translation is still enabled

#### Scenario: A changed row is marked

- **WHEN** the last automatic run changed the row `Earth`
- **THEN** the row shows a mark on its left edge, its tooltip reads "Changed by the last automatic run", and the Term cell reads `Earth` in full with no chip

#### Scenario: Start translation during a paused run shows it

- **WHEN** the translation of `Earth Gravity · EN → UK` is paused at 55 % and the person looks at the toolbar of Names & style
- **THEN** it offers Go to Translating, pressing it shows the paused translation offering Resume, and no new translation begins

#### Scenario: The screen with no book open

- **WHEN** no project is open
- **THEN** the Names & style step is locked in the navigation with the hint "Steps unlock when a project is open", so the screen cannot be reached and no glossary table, scan button or Start translation is shown

#### Scenario: Start translation is pressed while no start is offered

- **WHEN** the project's translation is running, paused, stopped, failed, waiting for the AI model or ready to continue, or it finished
- **THEN** the toolbar offers Go to Translating instead of Start translation, and nothing starts
- **AND** Translating offers Resume for a paused translation and Continue translation for a stopped, failed or ready-to-continue one

#### Scenario: The Type column and the remove column

- **WHEN** the table shows a row
- **THEN** its Kind is one of character, place, organisation, product, material, term, title or other, and the Translation is editable
- **AND** the last column has no header text and holds the row's remove cross

#### Scenario: The Forms column and the Unsure mark

- **WHEN** the entry `Зотов` joins the forms `Зотова` and `Зотову`, and two of its mentions also fit another entry
- **THEN** its Forms cell reads `Зотова, Зотову` with the tooltip "joins 2 forms: Зотова, Зотову" (a narrow column may cut the list; the tooltip keeps every form), and the row shows an Unsure mark whose tooltip reads "Unsure: some mentions fit two names"

#### Scenario: A meaning chip

- **WHEN** the entry `Brightwater` was sounded out and its meaning `bright water` was kept as a note
- **THEN** its row shows a meaning chip, and hovering it shows `bright water`

#### Scenario: A target's state and origin are shown

- **WHEN** `Hale` → `Гейл` was suggested by the model and then accepted
- **THEN** the row shows State pinned and the origin chip `person` beside the Translation, because accepting a suggestion is the person's decision: the chip says who decided the spelling and the state says how firmly it holds
- **AND** before the acceptance the same row shows the slanted `Гейл` with the label `likely` and State suggested

#### Scenario: The Gender column

- **WHEN** the table shows a row's gender
- **THEN** it reads female, male or neuter for a character, followed by its origin (`male · book`, `female · person` or `male · likely`), "not specified" for a character with no value yet, "not specified — no evidence in the book" for one the names pass read and found no evidence for, and "—" for any other kind; it never reads "unknown" and never shows a `rule` chip
- **AND** a likely value below a confidence of 0.7 reads `likely, low confidence`

#### Scenario: The glossary fills the screen

- **WHEN** the content is 1500 px wide, and then 1200 px wide
- **THEN** the glossary card takes the full width at both sizes, with the table filling the available height
- **AND** a card too narrow for its toolbar folds Import and Export into a three-dot menu

#### Scenario: The banner and the Start translation button

- **WHEN** a project is open
- **THEN** the screen shows the purpose line "Decide how names are translated. Optional — skip it and BookLoom prepares the names when the translation starts." and the toolbar's Start translation button

### Requirement: Review the glossary with the model on request

WHEN the person presses Review with model, the application SHALL decide by code each open entry whose past-tense verbs alone decide its gender, send every other entry not pinned or locked for a verdict, then ask the model for the most probable gender and kind of each entry still lacking one from the person or the book, storing them as likely. It SHALL change the glossary only after every call has answered; IF any call fails or Stop is pressed, THEN it SHALL change nothing.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: a frequency count cannot tell a sentence-opening interjection from a name in every case, and it never knows a type or a gender, so the model is asked to clean and classify the list. It sees how often the book uses each word in lower case too, which is the clearest sign of a common word. A row the person locked or gave a target is theirs and is never sent. A gender the model states is a fact of the book only when the windows it cites show it; the code's own count of pronouns is no longer shown to the model and no longer decides or overrules, because the count takes a neighbour's pronoun for the name's. The model is never allowed to answer "unknown" for the bare name: it gives its most probable value, and the table marks it likely so nobody mistakes it for a fact of the book.

#### Scenario: The review removes a common word and classifies a name

- **WHEN** the glossary holds `Well` and `Hale` (other, unknown), `Moreau` (character, unknown), `Milton` → `Мілтон`
  locked and `Baker Street` → `Бейкер-стріт`, and the model answers `Well` not a name, `Hale` a name (person, male),
  `Moreau` a name (place, female), and `Milton` and `Baker Street` not a name
- **THEN** `Well` is removed and remembered as removed, `Hale` reads character, male (likely), `Moreau` reads
  character, female (likely) — no window shows either by a pronoun — and `Milton` and `Baker Street` are unchanged
- **AND** only `Well`, `Hale` and `Moreau` were sent, and the line reads `Model review done: 1 row removed, 2 rows
  updated, 0 targets suggested.` when the suggestion call suggests nothing

#### Scenario: A term locked while the model thinks is left alone

- **WHEN** the person locks `Well` with the target `Ну` while the review's call is out, and the model judges `Well`
  not a name
- **THEN** `Well` → `Ну` stays, locked

#### Scenario: A failed or stopped review changes nothing

- **WHEN** the glossary holds 41 open entries and the second call fails as unreachable, or the person
  presses Stop while a call is out
- **THEN** the glossary holds the same 41 entries as before

#### Scenario: The verdict is asked under a strict schema

- **WHEN** the model is asked about an entry
- **THEN** it answers a verdict — name, term or not a name — with a type (person, place, org, term, title or other), a
  gender (male, female, neuter or unknown) and the numbers of the windows it relied on

#### Scenario: Verdicts are written against each entry as it then stands

- **WHEN** every call has answered
- **THEN** the application removes through the glossary (so the removal is remembered) each entry judged not a name
  whose type is still other and gender still unknown
- **AND** it sets the type of an entry still of type other to the model's guess

#### Scenario: Suggested targets, locked entries and the summary line

- **WHEN** the verdicts are written
- **THEN** the suggested targets that "Suggest target renderings with the model" asks for are written after the
  verdicts, in the same action
- **AND** a locked entry, a pinned one and one whose target the person chose are not changed, and the glossary is shown with the line
  `Model review done: N rows removed, M rows updated, K targets suggested.`

#### Scenario: The calls are announced, stoppable and sent only on the button

- **WHEN** the review runs
- **THEN** its calls are announced, timed, attempt-counted and stoppable as the model scan's are
- **AND** they are not sent unless the person presses the button

#### Scenario: Every open character ends with a value

- **WHEN** the book gives the character `Ivar` no verified quote and no verb ending, and the model's answer for the bare name is male with confidence 0.8
- **THEN** `Ivar` reads male, likely, and the table does not read "unknown"
- **AND** an answer with confidence 0.55 reads `likely, low confidence`

#### Scenario: A gender stands only on windows that show it

- **WHEN** the book reads `Kestrel nodded. "He never pays," said Pell.` and the model answers `Kestrel` a person, male,
  citing that window
- **THEN** `Kestrel` reads male (likely): the `he` is inside the speech, so no window shows the gender
- **AND** had the model answered female citing the windows `Kestrel stood. She left.` and `Kestrel smiled. She sat down.`, `Kestrel` would read female, from the book

#### Scenario: A count of pronouns decides nothing

- **WHEN** an open entry `Wren` is followed by `she` in five narration sentences of the book and by no `he`
- **THEN** `Wren` is sent to the model like every other open entry, and no gender is written from the count

#### Scenario: A count of pronouns overrules nothing

- **WHEN** the model answers `Corwin` a person, male, citing two windows whose narration holds `he` for him, and elsewhere the book writes `she` after `Corwin` three times
- **THEN** `Corwin` reads male, from the book

#### Scenario: The calls are cut by a budget and carry windows

- **WHEN** the other unlocked entries are sent
- **THEN** the calls are cut by a budget of about 5,000 input tokens and at most 40 entries, each entry with how many
  times the book uses it in any case and numbered windows, and with no count of pronouns
- **AND** the windows are four uses (six above 30 uses, two for a place), the first and one from each equal stretch of
  the rest, each the sentence with one before and one after

#### Scenario: A gender is verified only by the windows it cites

- **WHEN** the model gives a gender for a person still of gender unknown
- **THEN** it is set as the book's gender when most of the distinct windows it cites (strictly more than half, and at least two
  unless fewer were shown) hold, outside speech, a pronoun of that gender that the code gives the name
- **AND** otherwise it is set as likely

#### Scenario: A value of higher origin is never replaced

- **WHEN** `Mara Quill` is female from the book, `Wren` is female as the person set it, and the model answers male for both
- **THEN** `Mara Quill` and `Wren` are unchanged

### Requirement: Decide a read name from its verified readings by code

The review and the names pass SHALL share one path: the open entries the dial's names plan reads (Fast: a likely
character, typed or followed by gendered pronouns that pick it and set no gender, written five times or more; Balanced
and Max: any entry written three times or more; at most 80) SHALL be read in context, one term per call, and the code,
not the model, SHALL decide each from its readings, a gender only from their verified quotes (likely) and the
past-tense verbs.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d6--one-gender-rule-the-person-or-evidence-the-code-verifies`. In plain words: the model reads, the code decides. A small model's pronoun answers were wrong one time in ten or more, so the readings' quotes, even when the code finds each in the narration of its window, give only a likely gender, as before: it is shown to the person, and no request carries it and no check enforces it. The gender is the book's when five verbs after the name agree. The code's own count of pronouns near the name decides nothing any more, because it takes a neighbour's pronoun for the name's (a man was marked female on a count of three to one). Where nothing is found the entry stays without a gender and the model's guess for the bare name is shown as likely.

#### Scenario: The bartender is read, the common word removed

- **WHEN** a book writes `Mark` with a capital mid-sentence five times, followed by `he`, and `a mark on the wall`
  twice, and the dial is Fast
- **THEN** the Scan button adds `Mark`, the review reads it as a person's name and it stays, male
- **AND** in a book where `Mark the spot` opens three sentences and `mark` is written in lower case two times in five,
  three readings of `Mark` as an ordinary word quoting `Mark the spot` remove the entry

#### Scenario: One misread window removes nothing

- **WHEN** one window reads `Mark` as an ordinary word quoting `Mark the spot` and another quotes a phrase its own window
  does not hold
- **THEN** `Mark` is not removed

#### Scenario: A name's kind is the kind most of its name windows give

- **WHEN** a name has two windows read as a name (one window of one at Fast)
- **THEN** it takes the kind most of its name windows give: a person is a character, a place a place, an organisation
  or a thing a term
- **AND** a title majority of two windows or more makes a title; anything else changes nothing

#### Scenario: Only a person carries a gender

- **WHEN** an entry is a place, an organisation, a thing or a title
- **THEN** it carries no gender
- **AND** a gender the person set is never decided again

#### Scenario: An entry is removed only on strong evidence

- **WHEN** an entry has two ordinary-word uses whose quote stands in the window it answers, no window read as a name, a
  lower-case share of 0.2 or more in the scanned running text, and nobody typed it or gave it a gender
- **THEN** it is removed

#### Scenario: At Max a split reading gets one summary call

- **WHEN** at Max a term is read in two or more calls (or mentioned 30 times or more) and the calls read it differently
- **THEN** one `term-summary` call is made, and its reading replaces the windows' majority only when its quote stands in
  a window shown and it is one of the calls' own readings

#### Scenario: The Scan button keeps a dual-use capitalised word for the reading

- **WHEN** the book writes a capitalised word with a capital mid-sentence three times or more, and in lower case a
  fifth of the time or more
- **THEN** the Scan button keeps it for the reading and adds it only where the dial's plan reads it
- **AND** the run's own scans drop it as before

#### Scenario: Verified quotes alone give a likely gender

- **WHEN** at Balanced the untyped `Brann` is written six times and its one reading call reads every window as a
  person's name, quoting `He nodded` from the narration of each
- **THEN** `Brann` reads character, male, likely (the readings' votes alone are the model's judgement), and no batched
  review call is sent for it

#### Scenario: Two verified quotes at three in four are the bar

- **WHEN** the verified quotes of every spelling of a person are pooled
- **THEN** a likely gender is written when two or more quotes are verified and 75 % or more of them show one gender
  (three or more at 80 % when the source language is Auto), never a gender from the book
- **AND** fewer quotes or a smaller share write no gender from the readings

#### Scenario: A quote from speech is no vote

- **WHEN** a reading quotes `He never pays` and its window holds those words only inside quotation marks
- **THEN** the quote is not verified and counts for no gender

#### Scenario: A count of pronouns never decides or overrules

- **WHEN** the readings of `Brann` quote `he` from the narration of six windows, and elsewhere the book writes `she` in the sentence after `Brann` four times
- **THEN** `Brann` reads male, likely, and no value is written by rule or from the count

#### Scenario: An honorific, a title or a common noun is not a character

- **WHEN** the windows call a term a person but it is an honorific or a title of the source language (the bundled title
  list, or a run of capitalised words ending in a word of the language file's `officeTitles`: `Mrs`, `Duchess`, `Prime
  Minister`)
- **THEN** it is a title entry with no gender
- **AND** WHEN it is a common noun — a stop word or a never-alone word of the source language, or a word the book
  writes in lower case a fifth of the time or more — it stays unsure and carries no gender

#### Scenario: A person with no evidence stays unspecified

- **WHEN** the book gives a person no evidence — no verified quote, no cited window and no verb ending
- **THEN** the code decides nothing and the entry goes to the model for its most probable value, which is stored as likely
- **AND** until the model has answered (or if it never does) the Names & style gender cell reads "not specified — no evidence in the book" (Ukrainian: "не вказано — у книзі немає свідчень") instead of "unknown", the column's tooltip explaining it; any later gender and the person's own edit clear that wording

#### Scenario: Past-tense verbs decide by themselves

- **WHEN** the source language is `ru` and an open entry `Ольга` is followed in narration by past forms ending in `-ла` five times and by none ending in `-л`
- **THEN** `Ольга` reads character, female, from the book

### Requirement: Suggest target renderings with the model and refuse only what the code can prove

WHEN the model review or the model scan has its verdicts, the application SHALL, in the same action, send the open
entries (not pinned or locked) to a separate suggestion call, at most 20 per call, asking under a strict schema and the
Brief's name policy for the dictionary form of each target, keep only suggestions that pass the checks below and write
them as suggested targets of origin likely after every call has answered; IF a call fails or Stop is pressed, THEN it
SHALL write nothing.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d8--names-are-not-refused-for-their-letters-or-rewritten-from-other-names`. In plain words: a glossary of names with no targets leaves every draft to spell each name afresh, so the model proposes one spelling per name, following the policy the person chose. A suggestion is only a hint until it is accepted or the book agrees on it, and the model never undoes the person's choice. The code refuses a suggestion only for what it can prove: a copy of the source, a lost word, a letter the target language does not have, a case form, a changed identifier. It no longer refuses a rendering because its first letters do not match the way the name sounds: that rule threw away the model's translated renderings of a place and of a speaking nickname and left both sounded out, and those two rows reached 28 of 385 paragraphs. It also no longer copies one name's word into another name's rendering.

#### Scenario: Transliterated names get Cyrillic targets

- **WHEN** the policy is Transliterate, the target is Ukrainian and the review keeps `Hale` (character, male) and
  `Moreau` (character, female), and the model suggests `Гейл` and `Моро`
- **THEN** `Hale` reads `Гейл` and `Moreau` reads `Моро`, each suggested, with the origin likely and the label `likely`,
  and the line reads `Model review done: 1 row removed, 2 rows updated, 2 targets suggested.`

#### Scenario: A copied name is no transliteration

- **WHEN** the policy is Transliterate and the model answers `Hale` for `Hale`, and `Hale` again to the second ask
- **THEN** `Hale` keeps no target, while for English to German the same answer is kept

#### Scenario: An identifier is kept as written

- **WHEN** the model answers `ZX-81` for `ZX-81`, English to Ukrainian
- **THEN** it is kept with no further call

#### Scenario: A person's spellings agree

- **WHEN** `Arlo Venn` reads `Арло Венн` and the model suggests `Вен` for `Venn`
- **THEN** `Venn` reads `Венн`, and the line sent for `Venn` said `Arlo Venn → Арло Венн, so Venn → Венн`

#### Scenario: A brand follows the name policy and a material is translated

- **WHEN** the reading calls `Velmora` a brand, the policy is Transliterate and the model suggests `Velmora` and then
  `Вельмора`
- **THEN** the copy is refused and asked once more, and the entry reads `Вельмора`, not locked
- **AND** under Keep original it reads `Velmora`, locked, with no call, and a term the reading does not call a brand
  (an alloy, a drug) is asked about, translated and never locked

#### Scenario: Keep original needs no call for a name

- **WHEN** the policy is Keep original and the open entries are `Hale` (character), `Milton` (place) and `Amulet`
  (term)
- **THEN** `Hale` and `Milton` are suggested as written with no call, and only `Amulet` is sent

#### Scenario: The person's target is never overwritten

- **WHEN** the person types `Хейл` into `Hale` while the suggestion call is out, or `Moreau` already reads `Мору` typed
  by the person, and the model suggests `Гейл` and `Моро`
- **THEN** `Hale` reads `Хейл` and `Moreau` reads `Мору`, neither suggested

#### Scenario: A second review refreshes a suggestion

- **WHEN** `Hale` reads `Хейл` suggested and the next review's suggestion is `Гейл`
- **THEN** `Hale` reads `Гейл`, still suggested

#### Scenario: A failed suggestion call writes nothing

- **WHEN** the verdicts answered and the suggestion call fails with a timeout
- **THEN** the glossary holds the same entries as before the review, verdicts included

#### Scenario: The call carries the entry's evidence and a strict schema

- **WHEN** the entries are sent to a suggestion call
- **THEN** each carries its lemma (the nominative), its type, its gender when known, `speaking name` and `brand` when the term reading says so, what
  the glossary already renders of its person (`Arlo Venn → Арло Венн, so Venn → Венн`, for a spelling of a person whose
  full name has a rendering) and up to two sentences of the book that hold it (each cut at 120 characters)
- **AND** the reply is `{"suggestions":[{"term","target","meaning"}]}`, at most 20 items, a target and a meaning at most
  80 characters each, `""` meaning no suggestion or no note; the reply carries no gender

#### Scenario: The system message states the name policy

- **WHEN** the suggestion call is built
- **THEN** its system message states the Book Brief's name policy: Transliterate (the default for every language pair)
  asks for the name written letter by letter in the target language's script by that language's modern practice,
  following any convention the target language declares (such as г for a hard g in Ukrainian); Translate (shown as
  "translate or adapt names") asks for the target language's own form of a name that has one; Keep original asks for
  nothing
- **AND** a real place or person with an established name in the target language keeps it under every policy
- **AND** a nickname that is a plain word and a domain term are translated by meaning, while a proper name that only
  has a meaning is sounded out and its meaning is kept as a note

#### Scenario: Under Keep original a name is not asked about

- **WHEN** the policy is Keep original
- **THEN** no call is made for a name-like entry, and its source spelling is suggested as its target
- **AND** an entry is name-like when it is a character or a place, a brand by its reading, or a title or other entry
  that the readings verified as a proper name or that is a phrase of capitalised words (`Harbour Guild`); one rule
  decides it for the keep, the lock and the rendering checks
- **AND** any other entry of type term (a common noun, such as a material, a substance, a drug or a unit) is still asked
  about, to be translated by meaning, and is never kept or locked as a name (15j.J1)

#### Scenario: A suggestion is kept only when it is well formed

- **WHEN** a suggestion comes back
- **THEN** it is kept only for a term of its batch, on one line, without a placeholder token, at most 80 characters
- **AND** under Transliterate when the source and target scripts differ it has no letter left in the source's script once
  a Latin look-alike inside a Cyrillic word (`Вeнс`) is put back as its Cyrillic twin

#### Scenario: A rendering that leaves out a capitalised word is refused

- **WHEN** a name-like entry, and whose reading does not call it a
  speaking name (a brand follows the name policy exactly as a person's name does, 15j.J1), is rendered under
  Transliterate or Translate alike
- **THEN** a rendering that leaves out a capitalised word of the name is refused (a hyphenated word counts as its parts,
  and a translated common word that stands in lower case, such as `місто` for `City`, takes the place of one)
- **AND** `Varno City` → `Варно` is refused, `Варно Сіті` and `місто Варно` are kept (15j.J4)

#### Scenario: A last word with a non-nominative ending is refused

- **WHEN** the policy is Transliterate and a rendering's last word is the source's own transliteration plus an ending in
  the language file's `nonNominativeEndings` (endings no nominative has: `-ом`, `-ем`, `-ові`, `-ами` and the like; `-а`,
  `-у` and `-і` are left out, for `Анна`, `Павло` and `Джессі` are dictionary forms), the letter before the ending being
  one the `translit` table gives for the name's last letter and the stem no shorter than the source word, and the last
  letter of the name is not one the source language's `openNameFinals` lists
- **THEN** it is refused: `Valdor` → `Валдором` is refused for `Валдор`
- **AND** a target language whose file lists no such endings refuses nothing for an ending
- **AND** `Ann` → `Анна`, `Jess` → `Джессі`, `Sarah` → `Сара`, `Tom` → `Том`, `Lviv` → `Львів` and `Thamesor` → `Темзор`
  are kept

#### Scenario: Under every policy an identifier, a forbidden letter and a copy are refused

- **WHEN** a rendering changes an identifier (`KX-7`), holds a letter in the language file's `forbiddenLetters` (`Сын`,
  15j.J10), or equals the term ignoring case and outer space while the source and target scripts differ
- **THEN** it is refused, under every policy
- **AND** unless the entry is an identifier (one token holding a letter and a digit) or kept as written, which is kept
  even though its letters are in the source's script; the term-mapping check applies the same identity rule and does not
  count a rendering equal to the term across scripts as a learned rendering

#### Scenario: Refused renderings are asked once more

- **WHEN** renderings are refused by these rules
- **THEN** one further call per batch carries only the refused names and names each refused rendering and why, about the
  renderings refused by these rules and about no other refusal
- **AND** a rendering refused a second time leaves its entry without a target, and a failed further call returns its error

#### Scenario: The suggestions are written against each entry as it then stands

- **WHEN** every call has answered
- **THEN** a suggestion is written into an entry that is neither pinned nor locked and whose target is empty or was suggested, as a suggested target of origin likely,
  and no gender comes from the suggestion call (a person's gender is the review's)
- **AND** a target the person typed, imported, accepted or locked is not overwritten, the writes record no deferral, and
  while the calls run the screen shows `Suggesting renderings B/N` with the batch under way

#### Scenario: The lemma is asked for, not a form

- **WHEN** the entry `Велемир` joins the forms `Велемира` and `Велемиром`, two attested sentences use them, and the model answers `Велемиром`
- **THEN** the call carried the lemma `Велемир` and the sentences, the answer is refused for its non-nominative ending and asked once more

#### Scenario: A stress-marked reply is stored without the marks

- **WHEN** the model answers `Зо́тов` for `Zotov` and the target language's file asks for stress marks to be removed
- **THEN** the suggestion is stored as `Зотов`

#### Scenario: A pair's invented example is sent when it has one

- **WHEN** the language pair's file sets an example for the chosen name policy, and then when it sets none
- **THEN** the call carries that example in the first case, and in the second case is zero-shot with the schema only

#### Scenario: A rendering is not refused for its first letters

- **WHEN** the policy is Transliterate, the target is Ukrainian and the model answers `Шип` for the nickname `Thorn` and `Кам’яний міст` for the place `Stone Bridge`
- **THEN** both are kept as suggested targets, and no further call is made for them

#### Scenario: A suggested name that loses a word or holds a foreign letter is asked again

- **WHEN** the model suggests `Варно` for `Varno City`, `Валдором` for `Valdor` or `Сын` for `Son`
- **THEN** each is refused, named with its reason in one further call, and an entry refused twice has no target

#### Scenario: The renderings of one person agree

- **WHEN** one person is written under several spellings
- **THEN** a spelling takes the word the full name's rendering has in its place, the full name's rendering being the one
  the glossary holds or else the one asked in the same batch, and a full name asked about takes the words of a held
  rendering of one of its spellings

#### Scenario: Two names that share a word keep their own renderings

- **WHEN** the model suggests `Міст Марроу` for the place `Marrow Bridge` and `Брідж-роу` for the place `Bridge Row`
- **THEN** each row keeps the rendering the model gave, and no word of one rendering is written into the other

#### Scenario: A name the model adapts is kept under every policy that asks the model

- **WHEN** the source is Russian, the target Ukrainian, the entry is `Алексей` and the model answers `Олексій`
- **THEN** the answer is kept as a suggestion under Translate and under Transliterate alike

### Requirement: Keep the person's entries and removals whenever names are proposed

WHEN a scan — the deterministic scan on preparing a run, on opening Names & style or at the end of a chapter, or the
model scan — finds a term the glossary already holds by its glossary key, the application SHALL keep the existing entry
unchanged; and the application SHALL NOT let any scan, deterministic or model, propose a term the person removed in this
session, until the person adds that term again through Add term or a CSV import.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: the glossary grows while the book translates — the run prepares it at its start and adds the names it meets at the end of each chapter — and none of that growth may undo the person's work: a spelling they settled stays, and a false name they deleted does not come back at the next chapter. Adding a found name never costs the chapter's stored decisions either. The model scan honours a removal the same way.

#### Scenario: A chapter-end scan leaves the person's entry alone

- **WHEN** the person added `Hale` → `Гейл` (character, male, locked) during a pause, and at the end of `ch03.xhtml` the
  scan finds `Hale` 6 times mid-sentence
- **THEN** the entry still reads `Hale` → `Гейл`, character, male, locked, and no second `Hale` entry exists
- **AND** the decided segments of `ch03.xhtml` are stored

#### Scenario: A removed term is not proposed again

- **WHEN** the person removed the proposal `Chapter`, and the scan at the end of `ch05.xhtml` finds `Chapter` 7 times
  mid-sentence
- **THEN** `Chapter` is not added to the glossary

#### Scenario: The model scan does not bring a removal back

- **WHEN** the person removed the proposal `Chapter`, presses the model scan button, and the model proposes `Chapter`
  (term) and `Milton` (place)
- **THEN** the glossary gains an unlocked entry `Milton` of type place with no target
- **AND** `Chapter` is not added to the glossary

#### Scenario: Reopening Names & style does not bring removals back

- **WHEN** the person removed every proposed entry, leaving the glossary empty, and opens Names & style again
- **THEN** the scan runs and proposes none of the removed terms

#### Scenario: The person can add a removed term back

- **WHEN** the person removed `Moreau` and then imports a CSV holding the line `Moreau,Моро,character,male,false`
- **THEN** the glossary holds `Moreau` → `Моро`, character, male, unlocked

### Requirement: Prepare names in one pass

WHEN the application prepares names in one pass, it SHALL run these steps in order on a private copy of the glossary: scan the book for names and titles when the glossary is empty, have the model check the candidates and remove what is not a name, ask the model's most probable gender and kind for the rest, ask a rendering for each name without one, and check the suggestions against the target language's rules. It SHALL write the stored glossary once, after its last step.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: one action — the run's Prepare stage, or the button on Names & style — gets from a book to a prepared glossary. The code finds the candidates; the model then filters out the junk: the most-written candidates are read in context one call each, every other one is sent for a verdict in batches of at most 40 (fewer when 5,000 input tokens are reached first), and a candidate the model judges not a name is removed, so no rendering is asked for a sentence-opening word or a heading. This check is part of the pass wherever the pass runs, the run included; only the model scan that looks for more names stays behind its button. The pass must also be whole: an answer that arrives half-way, or a Stop, must not leave half of a result behind; what the person fixed by hand stays fixed. The pass no longer reads recurring common words: those calls were a tenth of the traced run and changed nothing. Its renderings stay suggestions unless a lock rule makes one final; a suggestion becomes pinned when the person accepts it or when the book agrees on it after the Translate stage.

#### Scenario: A brand under Keep original is locked, a name in a language that declines names is not

- **WHEN** the policy is Keep original, the target is Ukrainian and the model reads `Zorbo` as a brand and `Brann` as a
  person, with the renderings `Zorbo` and `Бранн`
- **THEN** `Zorbo` is locked with the target `Zorbo` and `Brann` is pinned with `Бранн`
- **AND** with a German target a name read as a name and not a speaking one is locked as well, but never a common noun

#### Scenario: A name is locked with the rendering it was given

- **WHEN** a name is an identifier or kept as written by the name policy (the rendering is its own spelling)
- **THEN** it is locked with the rendering it was given
- **AND** WHEN the pass read it, decided it is a name and not a speaking one, and the target language does not decline
  names and the rendering passed the checks, it is locked as well; any other rendering that passed the checks is pinned

#### Scenario: The estimate of calls and minutes

- **WHEN** the application estimates the names step before the first model call, from the dial's plan over the glossary as it will stand after its scan, and nothing is measured for the chosen model
- **THEN** a call takes 3.0–4.9 seconds at Fast, 3.5–5.7 at Balanced and 3.5–6.9 at Max (`NamesPlan`, measured on the reference model), and the minutes are rounded up at both ends
- **AND** with seconds stored for the model, the estimate is the calls times those seconds, as "Estimate the names pass from the seconds measured on this model" says

#### Scenario: The model name scan stays behind its gate

- **WHEN** the pass runs over an empty glossary
- **THEN** the deterministic scan runs, and the model name scan stays behind its gate

#### Scenario: A suggestion the checks refuse is listed, not accepted

- **WHEN** the pass has the suggestion `Валдором` for `Valdor` and the target language's file lists `-ом` as a non-nominative ending
- **THEN** `Valdor` stays suggested, and the Results view lists it with the reason "not the dictionary form"

#### Scenario: Forms are grouped before the names are decided

- **WHEN** the pass scans a Russian book with `Велемир` and `Велемиром` and the glossary is empty
- **THEN** the names step decides one entry `Велемир`, not two

#### Scenario: A pass fills the glossary and writes it at the end

- **WHEN** the glossary holds the untyped names `Brann`, `Harrowgate` and `Overture`, and the model reads `Brann` as a
  man, quoting `He nodded` from the narration of two windows, and `Overture` as not a name
- **THEN** every model call goes out against the glossary as it was, and afterwards `Brann` is a male character from the
  book with a suggested rendering, `Harrowgate` has a suggested rendering, and `Overture` is gone

#### Scenario: A stopped pass changes nothing

- **WHEN** the person presses Stop during the fourth model call
- **THEN** no fifth call is sent, the pass answers `cancelled`, and the glossary has not changed

#### Scenario: A failed call changes nothing

- **WHEN** the call that asks for renderings fails with `unreachable`
- **THEN** the pass answers `unreachable` and the glossary is as it was

#### Scenario: Nothing is written when the pass stops or fails

- **WHEN** the person stops the pass (the calling thread is interrupted, after which no further model call is sent), a
  call is cancelled, or a call fails
- **THEN** nothing is written and the pass answers with that error

#### Scenario: What the person fixed stays fixed

- **WHEN** the pass runs over a locked or pinned entry, a target the person typed, a gender the person chose, or a name
  the person removed
- **THEN** it changes none of them and adds none back

#### Scenario: The pass makes no call about common words

- **WHEN** the pass runs at Balanced over a book that writes `Warden` 3 times and `warden` 9 times
- **THEN** no call of the pass asks whether `warden` is a term

#### Scenario: The model removes what is not a name before the names are used

- **WHEN** the pass runs at Balanced over an empty glossary, the code scan proposes 240 candidates, the names plan reads the 80 most-written ones in context, and `Perhaps` and `Overhead` are two of the 160 others
- **THEN** the names step sends one reading call for each of the 80 and sends the 160 others for a verdict in calls of at most 40 candidates each — 4 calls when each batch fits the 5,000-token input budget — and `Perhaps` and `Overhead`, which the model judges not a name, are gone from the glossary before the first rendering is asked

### Requirement: Apply glossary edits from the next chunk and keep the glossary stored

WHEN the person edits the glossary while a run is paused or translating, the application SHALL apply the edit from the first chunk that starts after it, SHALL NOT change segments already decided except through the Proofread stage, and SHALL keep the glossary stored with the project across a restart; a person's edit and a name the run adds SHALL never overwrite each other.

**Source**: `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d9--stored-shapes-that-change`. In plain words: a person who spots a wrong spelling mid-run can fix it, and the rest of the book follows; earlier segments are corrected by the Proofread stage's code sweep or on the review desk, not silently. A chunk reads the glossary once, when it starts. Each change is written to the stored entry in one step, so the run adding a name at the end of a chapter and the person typing a target at the same moment both survive. The glossary is stored with the project (ADR-0043).

#### Scenario: A pause-time lock affects later chunks only

- **WHEN** the run is paused after chunk 12 and the person locks `Hale` → `Гейл`
- **THEN** chunk 13 onwards masks `Hale`, and the targets of chunks 1–12 are unchanged by the edit itself
- **AND** at Fast, which re-reads nothing, they stay unchanged in the written book

#### Scenario: A pause inside a chunk applies from the next chunk

- **WHEN** a Fast Assisted run pauses on the flagged `ch07.xhtml:41` inside the chunk `ch07.xhtml:40`–`ch07.xhtml:47`, and the person locks `Hale` → `Гейл`
- **THEN** `ch07.xhtml:42`–`ch07.xhtml:47` are drafted with `Hale` sent as text
- **AND** the chunk starting at `ch07.xhtml:48` sends `Hale` as a placeholder

#### Scenario: An edit while translating applies from the next chunk

- **WHEN** chunk 9 is being drafted and the person types `Тарн` as the target of `Tarn`
- **THEN** chunk 9 is finished without that target and chunk 10 is the first to receive `Tarn` → `Тарн`

#### Scenario: The glossary survives a restart

- **WHEN** the person adds `Mira Holt` → `Міра Голт`, closes the application and opens the same project again
- **THEN** the glossary contains `Mira Holt` → `Міра Голт`

#### Scenario: A run's addition and a person's edit do not overwrite each other

- **WHEN** the run adds the name `Velk` at the end of chapter 3 while the person types `Тарн` as the target of `Tarn`
- **THEN** the stored glossary holds both `Velk` and `Tarn` → `Тарн`

### Requirement: Offer the names pass in a progress dialog

The Names & style screen SHALL offer "Prepare names automatically" in a card above the glossary table that says what it does and how long it takes for the brief's quality dial ("About 2 min, measured on this model. You can undo it all afterwards." or, with nothing measured, "About 1–2 min, estimate."), and a press SHALL run the names pass on the chosen model in the progress dialog, whose Cancel ("Cancel writes nothing.") stops the pass and leaves the glossary as it was.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: one button gives the person the same preparation a run makes by itself at its start, and gives every change back one by one or all together. Hiding the dialog with Continue in background or Esc, and the activity chip, are the `app-shell` capability's progress-dialog rules.

#### Scenario: The estimate comes before the first call

- **WHEN** five open names are each mentioned at least three times at the Balanced dial, and the chosen model has stored 15 seconds per reading call, 15 per name-knowledge call and 30 per suggestion call
- **THEN** the estimate is 5 reading calls, 1 name-knowledge call and 1 suggestion call, 120 seconds in all, and the card reads "About 2 min, measured on this model."

#### Scenario: The estimate line

- **WHEN** the screen opens, or a change of the dial has been saved
- **THEN** the card states the estimate again ("About 2 min, measured on this model. You can undo it all afterwards.")
- **AND** the estimate is left out when it cannot be made

#### Scenario: The button is off while a model action runs

- **WHEN** any model action runs, or no model is chosen
- **THEN** the button is off while a model action runs, and with no model chosen a press reports that in the screen's banner and calls nothing

#### Scenario: The press fills the glossary and Undo all gives it back

- **WHEN** the person presses "Prepare names automatically" and the pass adds `Mira Holt` and drops `Hale`
- **THEN** the Results view shows "1 added · 1 removed" in its subtitle and lists the two changes in the Changes tab
- **AND** Undo all removes `Mira Holt` and puts `Hale` back

#### Scenario: Cancel in the progress dialog changes nothing

- **WHEN** the person presses Cancel in the progress dialog while the pass waits for the model
- **THEN** the dialog says "Stopped. Nothing was changed." and the glossary is as it was

#### Scenario: The person's entries are left alone

- **WHEN** the glossary holds a locked `Gatewarden`, a `Marrow Lane` with the person's target and a `Wren` whose female gender the person chose
- **THEN** after the pass those entries are unchanged and `Wren` is still female

#### Scenario: A removal is remembered

- **WHEN** the person removed the name `Gantry` and the model would keep it
- **THEN** the pass does not add `Gantry` back

#### Scenario: The pass runs in the progress dialog

- **WHEN** the pass runs
- **THEN** the progress dialog is shown on the work layer, the computer is kept awake, and a stopped or failed pass leaves the glossary as it was

#### Scenario: Changed rows are marked

- **WHEN** the pass succeeds and the person presses Show changed rows
- **THEN** every changed row shows the left-edge mark and the changed filter is on

### Requirement: Keep the meaning of a name made of ordinary words as a note

WHEN a name is made of ordinary words but is used as a proper name, the application SHALL ask the model to sound it out under the Transliterate policy and keep its meaning as a note on the entry, SHALL keep the rendering the model gives for a nickname that is a plain word, translated, and SHALL ask the person no question about either.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d8--names-are-not-refused-for-their-letters-or-rewritten-from-other-names`, `design.md#d21--defaults-instead-of-questions`. In plain words: a surname such as `Brightwater` is a name first; a translator sounds it out and remembers what it means, and a nickname that is a plain word is translated. The model decides which of the two a name is, and the code no longer refuses its translated rendering. The person is no longer asked about such names before a run; whoever wants another rendering types it into the Translation cell.

#### Scenario: A surname is sounded out and its meaning kept

- **WHEN** the policy is Transliterate and `Brightwater` is a surname
- **THEN** its suggested target is the sound `Брайтвотер`, and the entry holds the note `bright water`

#### Scenario: A plain-word nickname is translated

- **WHEN** the book calls a character `the Fox` as a nickname
- **THEN** the suggestion is a translation, and no meaning note is made

#### Scenario: The person is not asked

- **WHEN** the glossary holds `Brightwater` with the note `bright water` and Start translation is pressed
- **THEN** the translation starts with no question about `Brightwater`

### Requirement: List the six steps of the names pass in its progress dialog

The progress dialog of the names pass SHALL list six steps in order — Find candidates in the book, Check which candidates are names, Ask what the model knows about the names, Suggest translations for names, Check the suggestions, Write the results — each with the number of requests it sent and a done mark once ended, and a figures line that counts those six steps and times them by the requests.

**Source**: `research/review-digest.md#f13--about-40--of-the-run-time-buys-nothing-in-the-exported-book`, `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: the person sees which part of the pass is running and how much is left. The second step is named for what it does: the model checks the candidates the code found and what is not a name is removed (it read "Decide the names"; in Ukrainian it now reads «Перевірити, які кандидати є іменами»). The four steps about repeated words are gone with the list they filled. The check step sends no request and accepts nothing: the suggestions stay suggested until the person accepts them or the book agrees on them.

#### Scenario: The steps are listed with counts

- **WHEN** the pass is at its fourth step with 25 requests answered
- **THEN** the list shows six rows, the fourth reads "Suggest translations for names" with "25 requests so far", and the steps after it say "Not started"

#### Scenario: The count reads by the step's state

- **WHEN** a step is running with 25 requests, has ended with 6, ended with none, or has not begun
- **THEN** its row reads "25 requests so far", "6 requests", "no request" or "Not started"
- **AND** no count reads "of N", because no step knows its total up front

#### Scenario: The figures count the six steps

- **WHEN** the pass has ended three steps, one of them with 2 requests and two with none, and the results open after it
- **THEN** the figures line reads "50 % · 3 of about 6 steps", the three ended rows carry the done mark, and the results header counts 6 steps

### Requirement: Refuse a sounded-out name that does not sound like the term

WHEN a person's or place's name is suggested under Transliterate and is neither a speaking name nor holds a common word, the application SHALL compare the suggestion, turned back into Latin letters, with the term, and SHALL refuse one far from it with the reason "it does not sound like the name", ask once more, and leave the row without a target if the second answer is refused too.

**Source**: `design.md#d47--a-name-is-checked-against-the-target-alphabet-and-the-model-is-trusted`, `docs/evaluation/results-finish-release.md#name-survey`. In plain words: a small model sometimes invents a confident name for a well-known one (`Гард`); the drafts then repeat it everywhere. The check uses no language rule, only a generic transliteration, so it works for every target; a row left empty is filled from what the drafts agree on.

#### Scenario: An invented name is refused

- **WHEN** the target is Ukrainian, the policy is Transliterate, and the suggestion for the person `Arvelle` is `Гард`
- **THEN** it is refused with the reason "it does not sound like the name", and `Арвель` passes

#### Scenario: A translated name is not judged

- **WHEN** the person `Thornwick` is read as a speaking name and the suggestion is `Терновик`
- **THEN** it is not refused for its sound
