# book-brief Specification

## Purpose
The instruction a person gives before a run: which language the book is translated into, what the book says its
own language is, and — visible but not yet answerable — the tone, the policies, the balance and the quality dial
that the engine will one day read.

## Requirements

### Requirement: Choose the source and target languages

The book-brief screen SHALL let a person choose the target language and choose or change the source language, and WHEN a book is opened SHALL preselect as the source the language the book declares, normalized. WHERE it declares none, or a code the application cannot name, and its content documents give no majority, the screen SHALL start with the source language **Auto**, SHALL say that the model will identify it, and SHALL keep `Continue` available once a target language is chosen (ADR-0042).

**Source**: FR-BRIEF-01, FR-IMPORT-03, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/next_features.md` (removed in 2026-11; open items are in `docs/known-limits.md`) §15 ("The source language cannot be corrected"), `docs/README.md#retired-specification-ids`. In plain words: the application takes the source language from the book's metadata and never guesses it from the text (it does not guess; the model identifies the language when none is chosen), so the metadata's answer is only a starting point. Real books declare the wrong language — one surveyed EPUB declares `en-US` for Ukrainian text, and the locked selector made the model keep Ukrainian passages verbatim in a Polish translation — so the person must be able to correct it. A book that declares nothing gets no invented default: it is Auto, and a run with a wrong chosen source language is worse than a run that asks the model.

#### Scenario: The declared language is preselected and can be changed

- **WHEN** a book declaring `en` is open
- **THEN** the source language shows `English`
- **AND** choosing `Ukrainian` as the source is accepted and kept

#### Scenario: A mis-declared book is corrected

- **WHEN** `Croatian_Lesson_Police.epub`, declaring `en-US`, is open and the person changes the source to
  `Ukrainian` and the target to `Polish`
- **THEN** the brief holds source `uk` and target `pl`

#### Scenario: A book that declares nothing is Auto

- **WHEN** a plain-text book declaring no language is open and `uk` is chosen as the target
- **THEN** no source language is chosen (Auto), the screen says the model will identify it, and `Continue` is
  available
- **AND** after `English` is chosen as the source, `Continue` stays available

#### Scenario: A declared language outside the list is preselected

- **WHEN** an EPUB declaring `la` is open
- **THEN** the source language shows `Latin`

#### Scenario: A book with no package language takes its chapters' language

- **WHEN** an EPUB whose package declares no language and whose content documents all declare `de` is open
- **THEN** the source language shows `German` and `Continue` is available once a target is chosen

#### Scenario: An unrecognized declaration is also Auto

- **WHEN** a book declaring `xx-yy` is open and a target is chosen
- **THEN** no source language is chosen and `Continue` is available

#### Scenario: A declared regional code is normalized

- **WHEN** a book declaring `en-US` is open
- **THEN** the source language shows `English`

#### Scenario: A language-mismatch warning preselects the content documents' language

- **WHEN** the import screen raised a language-mismatch warning for the open book
- **THEN** the source language is the language the book's content documents declare

#### Scenario: A majority of the content documents decides when the book declares nothing

- **WHEN** the book declares no language but more than half of all its content documents (silent ones included) agree
- **THEN** the source language is that content language

#### Scenario: Auto is the first entry of the source list

- **WHEN** the source language is Auto
- **THEN** it is shown as the first entry of the source list, "Auto — the model identifies it", no source language is chosen, and the code uses generic rules, assuming no language

### Requirement: Offer one searchable list of languages for source and target

The book-brief screen SHALL show the same 34 languages in the source and target lists and, WHEN a person types into either field, narrow the list to those whose display name contains the typed text anywhere, ignoring case and accents. WHEN the field loses focus holding text that names a recognized language the list lacks, as a display name or tag, the screen SHALL accept it and show its display name; otherwise it SHALL keep the previous language, or none.

**Source**: FR-BRIEF-01, `docs/README.md#retired-specification-ids`. In plain words: a list of 34 languages is too long to scroll every time, so typing a few letters finds the entry — `bokmal` finds Norwegian Bokmål without the accent. Both fields share one list because any of these languages can be either side of a translation. The list is only the common European languages, not a limit: a person translating Latin types `Latin` or `la` and gets it, because the application can name it. Text that names no language is refused rather than sent to the model as a language.

#### Scenario: Both lists hold the same 34 languages

- **WHEN** the source list and the target list are opened
- **THEN** each holds exactly 34 entries, the same in both, including `Norwegian Bokmål`, `Chinese (Traditional)`
  and `Irish`

#### Scenario: Typing narrows the list

- **WHEN** `ukr` is typed into the target field
- **THEN** the list shows only `Ukrainian`

#### Scenario: A match anywhere in the name counts

- **WHEN** `chin` is typed into the source field
- **THEN** the list shows `Chinese (Simplified)` and `Chinese (Traditional)`

#### Scenario: Accents and case are ignored

- **WHEN** `BOKMAL` is typed into the target field
- **THEN** the list shows `Norwegian Bokmål`

#### Scenario: A language outside the list is accepted by name

- **WHEN** `Latin` is typed into the target field and focus leaves it
- **THEN** the target is `la` and the field shows `Latin`

#### Scenario: A language outside the list is accepted by tag

- **WHEN** `la` is typed into the source field and focus leaves it
- **THEN** the source is `la` and the field shows `Latin`

#### Scenario: Unmatched text is not accepted as a language

- **WHEN** the target is `Polish` and `Elvish` is typed into the target field and focus leaves it
- **THEN** the target is still `Polish`

#### Scenario: The 34 languages are these

- **WHEN** the source list or the target list is read
- **THEN** it holds English and the other 23 official languages of the European Union (Bulgarian, Croatian, Czech, Danish, Dutch, Estonian, Finnish, French, German, Greek, Hungarian, Irish, Italian, Latvian, Lithuanian, Maltese, Polish, Portuguese, Romanian, Slovak, Slovenian, Spanish, Swedish), Chinese (Simplified), Chinese (Traditional), Ukrainian, Russian, Belarusian, Turkish, Japanese, Norwegian Bokmål, Serbian and Korean

#### Scenario: A language is recognized by a well-formed tag

- **WHEN** the typed text is a well-formed BCP-47 tag whose language the application can name, and focus leaves the field
- **THEN** the language is recognized and accepted

### Requirement: Refuse a brief whose source and target are the same language

IF the chosen source language and the chosen target language are the same, THEN the book-brief screen SHALL show the message `The source and target languages are the same.` beside the language fields, SHALL keep `Continue` unavailable until they differ, and SHALL NOT store the brief while they are the same, so the project keeps its stored pair and its name.

**Source**: FR-BRIEF-01, `docs/README.md#retired-specification-ids`. In plain words: a run like that would spend hours asking a model to translate a book into the language it is already in. Storing the pair renamed the project to `X · EN → EN` and announced it, so a refused pair is now only shown; any other choice made meanwhile is stored with the next pair that differs.

#### Scenario: The same language on both sides is refused

- **WHEN** the source is `English` and `English` is chosen as the target
- **THEN** the message `The source and target languages are the same.` is shown and `Continue` is unavailable

#### Scenario: Changing either side clears the refusal

- **WHEN** that brief's target is changed to `Ukrainian`
- **THEN** the message disappears and `Continue` becomes available

#### Scenario: A refused pair is never stored

- **WHEN** the project `Night · EN → UK` has its target changed to `English`, its genre set to `Noir`, and its target changed back to `Ukrainian`
- **THEN** the stored target stays `uk` throughout, the project stays named `Night · EN → UK` with no message about a new name, and the genre `Noir` is stored with the last change

### Requirement: Capture the tone and style of the translation

The book-brief screen SHALL offer, in its Tone & style card, a genre field that suggests exactly 40 predefined genres, filters them as typed and accepts free text; a register choice of `Formal / literary`, `Neutral` or `Casual`, defaulting to `Neutral`; and free-text narrative voice / era and audience fields. WHERE a predefined genre is chosen, the run SHALL receive its English name whatever the interface language; WHERE free text is entered, the run SHALL receive that text as written.

**Source**: FR-BRIEF-02, `docs/README.md#retired-specification-ids`. In plain words: these fields tell the model what kind of book it is translating — a Gothic novel for adults reads differently from a children's adventure — and that shapes every sentence. A list helps people name a genre quickly, but books do not fit lists, so free text is allowed. Forty is a fixed count, not an estimate, because a fixed catalogue is what a completeness test can check and "about forty" is not. The prompt is written in English, so a chosen genre reaches it in English even when the interface shows it in Ukrainian.

#### Scenario: A new book starts with the defaults

- **WHEN** a book is opened and the brief is shown
- **THEN** the register is `Neutral` and the genre, voice / era and audience fields are empty

#### Scenario: The genre field offers exactly forty entries

- **WHEN** the genre field's suggestions are read with nothing typed
- **THEN** there are exactly 40 of them, including `Literary fiction`, `Gothic novel`, `Graphic novel` and `True
  crime`

#### Scenario: Typing filters the genre suggestions

- **WHEN** `gothic` is typed into the genre field
- **THEN** the suggestions include `Gothic novel` and exclude `Science fiction`

#### Scenario: A free-text genre is kept as written

- **WHEN** `Cosy mystery set in 1920s Kyiv` is typed into the genre field and no suggestion is chosen
- **THEN** the brief holds the genre `Cosy mystery set in 1920s Kyiv`

#### Scenario: A predefined genre reaches the run in English

- **WHEN** the interface is Ukrainian and the person chooses the suggestion shown as `Готичний роман`
- **THEN** the run receives the genre `Gothic novel`

#### Scenario: The forty predefined genres are these

- **WHEN** the genre field's suggestions are read
- **THEN** they are Literary fiction, Classic literature, Historical fiction, Gothic novel, Romance, Historical romance, Mystery, Detective fiction, Crime fiction, Thriller, Psychological thriller, Horror, Science fiction, Fantasy, Epic fantasy, Dystopian fiction, Adventure, Western, War fiction, Humor, Satire, Young adult, Children's literature, Fairy tale, Short stories, Poetry, Drama, Memoir, Biography, Autobiography, Essay, Travel writing, History, Philosophy, Religion and spirituality, Popular science, Self-help, Business, True crime and Graphic novel

### Requirement: Capture the translation policies

The book-brief screen SHALL offer, in its Translation policies card, a character-and-place-name policy, a foreign-language-passage policy, a footnote policy, a unit policy and a faithful ↔ natural slider from 0 to 100 labelled `literal · balanced · free`, each with the choices and the default the scenarios name.

**Source**: FR-BRIEF-03, FR-BRIEF-04, FR-BRIEF-05, FR-BRIEF-06, FR-BRIEF-07, DD-26, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d5--likely-model-knowledge-and-target-suggestions-under-the-name-policy`, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: these are the decisions a human translator makes once per book — do the names stay English, get spelled in the target alphabet, or get translated; does a Latin epigraph stay Latin; are footnotes translated; do miles become kilometres; how close to the original wording should the translation stay. The name policy `Translate or adapt` lets the model use the target language's own form of a name that has one, and only when the person chooses it; names are sounded out by default for every language pair. The defaults are the safe choices for most fiction: names transliterated, foreign passages kept foreign, footnotes translated, units kept, and a balance just past the middle towards natural.

#### Scenario: A new book starts with the policy defaults

- **WHEN** a book is opened and the brief is shown
- **THEN** the name policy is `Transliterate` whatever the language pair, the foreign-passage policy is `Keep as-is`, the footnote policy is
  `Translate`, the unit policy is `Keep`, and the slider stands at `55`

#### Scenario: A policy change is kept

- **WHEN** the name policy is set to `Keep original` and the slider is moved to `20`
- **THEN** the brief holds the name policy `Keep original` and the balance `20`

#### Scenario: The slider stays within its range

- **WHEN** the slider is dragged past its left end
- **THEN** the balance is `0`, not a negative value

#### Scenario: Each policy offers these choices

- **WHEN** the Translation policies card is shown
- **THEN** the name policy offers `Translate or adapt`, `Transliterate` and `Keep original`, the foreign-passage policy `Keep as-is`, `Translate` and `Translate + note`, the footnote policy `Translate` and `Keep`, and the unit policy `Keep` and `Metric`

#### Scenario: Transliterate is the default for every pair

- **WHEN** a book is opened for `en` → `de`, and another for `ru` → `uk`
- **THEN** both briefs hold the name policy `Transliterate`

#### Scenario: What Translate or adapt means is said on hover

- **WHEN** the person hovers `Translate or adapt`
- **THEN** the explanation says the model may use the target language's own form of a name that has one, and that nothing is adapted under the other two choices

### Requirement: Choose which auxiliary text is also translated

The book-brief screen SHALL offer, in its Also translate card, four switches: `ToC / navigation labels`, `Image alt-text` and `Book metadata (title/author)`, each on by default, and `Frontmatter values`, off by default. The ToC switch SHALL also govern each page's own title, and the metadata switch the book's description, wherever the format carries one.

**Source**: FR-BRIEF-09, FR-DOC-11, DD-47, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: besides the chapters, a book carries text a reader still sees — the table of contents, image descriptions read aloud by screen readers, the title on the library shelf. Each is translated by default except Markdown frontmatter values, which often hold copyright and edition notes that should stay as written. A page's own title reads like a navigation label — it is the same kind of short wayfinding text — and a description reads like the title and author it sits beside, so each rides along with the switch it resembles instead of the mockup growing two more toggles it does not draw (see design).

#### Scenario: A new book starts with three switches on

- **WHEN** a book is opened and the brief is shown
- **THEN** `ToC / navigation labels`, `Image alt-text` and `Book metadata (title/author)` are on, and
  `Frontmatter values` is off

#### Scenario: Switching off navigation labels also keeps page titles untranslated

- **WHEN** a book whose pages carry their own titles is translated with `ToC / navigation labels` switched off, then
  exported
- **THEN** no page title is sent for translation
- **AND** every exported page title is unchanged from the source

#### Scenario: Switching on book metadata also translates the description

- **WHEN** a book with the description `A gripping tale of survival.` is translated with
  `Book metadata (title/author)` on
- **THEN** the description `A gripping tale of survival.` is sent for translation

#### Scenario: Switching off book metadata leaves the description in the source language

- **WHEN** a book with a description is translated with `Book metadata (title/author)` switched off
- **THEN** the description stays in the source language along with the title and author

### Requirement: Choose the quality dial and show what it turns on

The book-brief screen SHALL offer, in its Quality vs speed card, a dial of `Fast`, `Balanced` or `Max`, set as Settings › Automation's "Quality new books start at" says, with a one-line hint naming what the position does about fixing, proofreading and extra calls and the line "The same for every model.".

**Source**: `research/review-digest.md#f16--defaults-work-against-the-goal`, `design.md#d21--defaults-instead-of-questions`. In plain words: the dial trades speed for care, and a person can only make that trade knowingly if the screen says what each position costs — how many fixing calls a piece gets, which passages are re-read, and how many extra calls that costs. The line under the hint says whether a position means the same on every model: it does. The model row is shown because the model is the other half of the quality question, and the link keeps the one place it is changed in Settings, so this row cannot drift from that choice. It carries no readiness badge because that would mean keeping a verification result between checks, which this build does not do; `app-shell`'s "Match the reference rendering" states this as a deviation from the reference rendering, alongside the sidebar's own readiness dot. The review mode — when the run stops for the person — is a preference about how they like to work, not a property of the book, so it does not belong here. The quality of a new book is no longer always Balanced: it follows the model's size at the first start unless the person chose one.

#### Scenario: Balanced is the default and its hint names the same dial for every model

- **WHEN** a book is opened on a fresh installation and the brief is shown
- **THEN** the dial is at `Balanced`, the line of "Say that the quality is chosen by the model until the person chooses one" is shown under it, and the hint reads
  `Balanced: fixing calls — one repair per piece · proofread — marked and doubtful windows · extra calls — about one call per marked passage`
- **AND** the line below reads `The same for every model.`

#### Scenario: The hint follows the dial

- **WHEN** the dial is moved to `Max`
- **THEN** the hint reads `Max: fixing calls — one repair per piece · proofread — marked and doubtful windows, then the whole book re-read · extra calls — about one call per marked passage, plus one call per 4 paragraphs of the whole book`

#### Scenario: The model row names the configured model and links to Settings

- **WHEN** the configured provider is Ollama with the model `gemma4:26b` and the brief is shown
- **THEN** the model row reads `gemma4:26b · Ollama` followed by a `change` link
- **AND** pressing `change` opens the Settings screen
- **AND** the row carries no readiness badge

#### Scenario: No review-mode control is on the brief

- **WHEN** the brief is shown
- **THEN** no control offers `Automatic`, `Assisted` or `Manual`

#### Scenario: The hint for Fast

- **WHEN** the dial is moved to `Fast`
- **THEN** the hint reads `Fast: fixing calls — none, marks for review (lost formatting marks retried once) · proofread — none · extra calls — no extra calls`

### Requirement: Carry every brief choice into the run

WHEN a run is started, the system SHALL build the instructions sent to the model from the brief as it then stands, once for the book, and SHALL send them with every translation request of the run, with a short reminder. WHILE an "Also translate" switch is off, the run SHALL NOT translate that kind of auxiliary text, and the exported book SHALL keep it as in the source language. WHILE a book stays open, its brief choices SHALL be kept when the person moves to another screen and back.

**Source**: `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`, `design.md#d26--the-book-brief-has-no-language-specific-rows`, `research/review-digest.md#owner-decisions`. In plain words: until now every control on this screen except the target language was drawn and ignored. A brief that does not reach the model is decoration, so this is the requirement that makes the screen mean something: what the person set is what the model is told, on every call, and a switch that says "do not translate the table of contents" leaves the table of contents alone.

#### Scenario: Register and name policy reach the model

- **WHEN** a run is started from a brief with register `Formal / literary` and name policy `Keep original`
- **THEN** every translation request of that run instructs the model to use a formal, literary register and to keep
  character and place names in their original spelling

#### Scenario: A switched-off kind stays in the source language

- **WHEN** a book with an image whose alt text is `A ship at sea` is translated with `Image alt-text` switched off
  and then exported
- **THEN** no translation request carries `A ship at sea`
- **AND** the exported image's alt text is still `A ship at sea`

#### Scenario: A switched-on kind is translated

- **WHEN** the same book is translated with `Book metadata (title/author)` on
- **THEN** the book's title is sent for translation and the exported book declares the translated title

#### Scenario: Choices survive a trip to another screen

- **WHEN** the register is set to `Casual`, the person opens Structure and then returns to the brief
- **THEN** the register is still `Casual`

#### Scenario: Every brief choice is in the instructions

- **WHEN** a run is started
- **THEN** the run is built from the source and target languages, genre, register, narrative voice / era, audience, the four policies, the faithful ↔ natural balance, and the quality dial; the apostrophe, the quotation marks, the form of address and a spelling convention come from the target language's own rules and are no brief choice

#### Scenario: The instructions are built once and a reminder goes with each call

- **WHEN** a run of three translation requests is started
- **THEN** the three requests carry the same instructions text, and each also carries a reminder of at most two lines

#### Scenario: The target language's own rules reach the model

- **WHEN** a run is started for a Ukrainian target
- **THEN** every translation request carries the Ukrainian rules for the apostrophe, the quotation marks and ти or ви from the target language's own rules, and the brief holds no such choice

### Requirement: Keep the destination off the brief

The book-brief screen SHALL NOT offer a destination path, a Browse action or an overwrite switch; where the
translated book is written SHALL be chosen on the Export screen.

**Source**: FR-EXPORT-04, ADR-0035 (`docs/architecture/decisions.md#adr-0035--three-stages-one-repair-and-export-as-a-separate-action`), `docs/README.md#retired-specification-ids`. In plain words: a run no longer writes the book — exporting is its own action that can happen at any time, even halfway through — so asking where to save before the translation even starts asks the question at the wrong moment.

#### Scenario: The brief has no destination card

- **WHEN** the brief is shown for an open book
- **THEN** no `Where to save` card, path field, `Browse…` button or overwrite switch is present

### Requirement: Wrap segmented choices rather than truncating them

WHERE a label of a segmented choice on the brief does not fit its segment, the screen SHALL wrap the label onto a
further line or widen the segment, and SHALL NOT cut the label short with an ellipsis.

**Source**: `docs/next_features.md` (removed in 2026-11; open items are in `docs/known-limits.md`) §15 ("Book Brief segmented buttons truncate Ukrainian labels at 1024 px"), `docs/README.md#retired-specification-ids`. In plain words: Ukrainian words are longer than English ones, and the hand test found the name policy reading "Транслітерув…" and "Залишати оригі…" in a 1024-pixel window — a choice whose label cannot be read cannot be chosen with confidence.

#### Scenario: Ukrainian policy labels are readable at 1024 px

- **WHEN** the interface is Ukrainian and the window is 1024 pixels wide
- **THEN** the name-policy labels `Транслітерувати` and `Залишати оригінал` are shown in full, with no ellipsis

### Requirement: Say when the target language has no tested translation rules

The Book Brief SHALL show, under the target language box, a note stating that the language's translation rules are not
tested yet and that the general rules are used, with a hover explanation, in the interface language, for any target whose
language-rules file is not marked `status=tested` or does not exist, and SHALL show no note for a tested language or while
no target is chosen. The note SHALL never block continuing.

**Source**: `openspec/changes/archive/2026-10-19-complete-translation-workflow/additional-work.md` 15d.5b. In plain words: a language written for with care translates better than one with only general advice, and a person should know which one they picked.

#### Scenario: A language without tested rules

- **WHEN** the target is German and German's rules are untested
- **THEN** the note is shown and Continue stays available

#### Scenario: A tested language

- **WHEN** the target is Ukrainian
- **THEN** no note is shown

### Requirement: Capture who narrates the book

The book-brief screen SHALL offer, in its Tone & style card, a narrator choice of `Not stated`, `First person` or `Third person` and a narrator-gender choice of `Not stated`, `Male` or `Female`, both defaulting to `Not stated`, the gender available only while the narrator is in the first person; each control SHALL explain itself on hover. The brief SHALL hold the choice as `BookBrief.narrator` (the person and the gender), and every change of the brief SHALL keep the narrator it holds.

**Source**: FR-BRIEF-02, ADR-0038; tasks 15d.10, `docs/README.md#retired-specification-ids`. In plain words: a first-person narrator's past-tense verbs show their gender in Ukrainian and many other languages (`я зачинив` / `я зачинила`), and the source gives no hint of it, so the person says it once and every call and check uses it.

#### Scenario: A new book starts with no narrator stated

- **WHEN** a book is opened and the brief is shown
- **THEN** the narrator choice is `Not stated` and the gender choice is not available

#### Scenario: A first-person female narrator reaches the brief

- **WHEN** the person chooses `First person` and then `Female`
- **THEN** the brief holds a first-person female narrator and the gender choice is available

#### Scenario: Another change keeps the narrator

- **WHEN** a first-person male narrator is set and the register, the genre and the dial are then changed
- **THEN** the brief still holds the first-person male narrator

#### Scenario: A brief made before the narrator existed reads as it did

- **WHEN** a brief made before the narrator existed is read
- **THEN** it holds the unspecified narrator

### Requirement: Suggest the narrator from the source

WHEN a book is opened, the application SHALL read its narration chapter by chapter, outside quotes and dialogue, and keep a narrator hint (its person and the chapters judged), leaving the gender to "Read the narrator's gender from the source in Prepare". WHILE the hint is `FIRST`, or `MIXED` with a quarter or more of its chapters first person, and the gender is not chosen and the narrator is not third person, the Tone & style card SHALL show a notice and preselect `First person`.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d21--defaults-instead-of-questions`. In plain words: a first-person book told by a man and translated with no narrator gender came out with feminine verbs (`я була`), because nothing told the model or the checks who "I" is. The source shows that the book says "I", and where its language has gendered past forms Prepare also reads the gender from them, but where it does not the application notices the first and shows a note; it asks no question at Start, because "not stated" is a complete answer, and a gender that is only likely is held to no verb form.

#### Scenario: A first-person book shows the notice and preselects the person

- **WHEN** a book whose narration says "I", in a source language with no gendered past forms, is opened and its brief is shown
- **THEN** the notice is shown, the narrator choice is `First person`, the gender choice is `Not stated` and the brief's
  gender is unchanged
- **AND** the narrator is marked likely, so the run's brief step still asks the model, and picking any narrator removes the mark

#### Scenario: A third-person book with "I" only in quotes shows nothing

- **WHEN** the only "I" of the book is inside quotation marks and the brief is shown
- **THEN** no notice is shown and the narrator is `Not stated`

#### Scenario: A chapter is first person by its pronouns

- **WHEN** a chapter has at least six narration sentences and at least a tenth of its narration sentences contain the source language's `firstPersonPronouns` (`I`, `я`, `ich`, `je`)
- **THEN** the chapter is first person, the hint also holds the share of such sentences and the first-person chapters, and the book is `FIRST` when every judged chapter is, `THIRD` when none is and `MIXED` otherwise

#### Scenario: A language that drops its subject gets no hint

- **WHEN** the source language lists no `firstPersonPronouns`
- **THEN** no hint is made

#### Scenario: The notice is worded and explained in both languages

- **WHEN** the notice is shown
- **THEN** it reads `The narrator's gender is not stated. Set it under Who tells the story if you know it.` (Ukrainian `Стать оповідача не вказано. Якщо ви її знаєте, вкажіть у полі «Хто розповідає».`) with a hover explanation that says the gender may be left unset

#### Scenario: A mixed book with few first-person chapters is third person

- **WHEN** the hint is `MIXED` with fewer than a quarter of its judged chapters first person, such as a preface or a letter in a third-person novel
- **THEN** no notice is shown, nothing is preselected and no question is asked

#### Scenario: The hint is read once, at import

- **WHEN** another source language is chosen in the brief after import, or the preselected language has no pronoun data (`UNRECOGNIZED`)
- **THEN** the notice is not recomputed in the first case and none is shown in the second
- **AND** the hint is read again in the run's preparation with the brief's language (known limitation of the 2026-10-07 review: the screens would need a port that re-reads the book's text, which is not worth it while the person can choose the narrator by hand)

#### Scenario: A source with gendered past forms may settle the gender

- **WHEN** a Russian first-person book is opened and Prepare has read the narrator as female from the book
- **THEN** the narrator choice is `First person`, the gender choice is `Female` and no notice is shown

### Requirement: Keep the proving quotes and the origin of the narrator's gender

The brief's narrator SHALL keep the proving quotes and the gender origin `VERIFIED` for a gender the code verified, so a later step can check the quotes again. A quote that calls the narrator by a name nobody knows yet SHALL be kept on the narrator as a pending quote, with the gender still unknown.

**Source**: FR-BRIEF-02; tasks 15h.G2, 15i.B4, `docs/README.md#retired-specification-ids`. In plain words: the model was free to say "male" from nothing, and its answer was then thrown away for a book whose narrator was already set to first person. Now the model has to point at a line the code can check — a name it can look up or a word like "ma'am" — and the gender it proves fills only a gap, marked as a suggestion.

#### Scenario: The origins of a gender

- **WHEN** the narrator's gender is set by the person, known with no proof, counted from the narrator's words in the run, or unknown
- **THEN** its origin is `PERSON`, `SUGGESTED`, `INFERRED` or `NONE` respectively

#### Scenario: A quote naming an unknown person is pending

- **WHEN** a quote is in the sample, the name stands in it, the narrator does not say it to someone else, and nobody knows the name yet
- **THEN** it proves nothing now and is kept on the narrator as a pending quote with the gender unknown

### Requirement: Check the narrator's pending quotes again after the names

`SetupAssistant.recheckNarrator(projectId)` SHALL make no model call and write nothing, and for a first-person narrator of unknown gender SHALL return the narrator with that gender and the origin `VERIFIED` when a name in a pending quote is a glossary character of confirmed gender; otherwise it SHALL return it unchanged. WHEN the names step of a run's Prepare stage ends, or a names pass from Names & style ends, the application SHALL run the re-check and store a gender it verified.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`, `design.md#d21--defaults-instead-of-questions`. In plain words: the model may point at "Hold on tight, Brindle" before anybody knows Brindle is a woman; once the names pass or the person has said so, the same quote proves the narrator's gender, and nobody is asked what the book already says. The re-check now runs when the names are ready, inside the run, and nobody is asked anything.

#### Scenario: A pending vocative is verified by the names pass

- **WHEN** the brief's narrator is first person with the pending quote `Hold on tight, Brindle`, the glossary now holds
  `Brindle` as a female character the person set, and the names step of the run's Prepare stage ends
- **THEN** the narrator is stored as female with the origin `VERIFIED` before the first draft call is sent

#### Scenario: A suggestion is no proof

- **WHEN** the glossary holds `Brindle` as female only suggested
- **THEN** the re-check returns the narrator unchanged and the narrator's gender stays not stated

#### Scenario: A name the narrator says to someone else is no proof

- **WHEN** the pending quote is `Mind the step, Brindle` and the book has `"Mind the step, Brindle," I said`
- **THEN** the re-check returns the narrator unchanged

#### Scenario: Confirmed means the person's or verified

- **WHEN** a pending quote's name is a glossary character whose gender is the person's or verified
- **THEN** the gender counts as confirmed, and one that is only a suggestion does not

#### Scenario: A verified narrator keeps the proving quotes

- **WHEN** the re-check verifies a gender
- **THEN** the returned narrator keeps the proving quotes
- **AND** a quote the narrator says to someone else verifies nothing

#### Scenario: Other narrators are returned as they are

- **WHEN** the narrator's gender is set, inferred or suggested, or the narrator is third person
- **THEN** the re-check returns the narrator as it is

#### Scenario: An unknown project answers a validation error

- **WHEN** the project is not stored or its book is not open
- **THEN** the re-check answers a `validation` error

#### Scenario: A failed or empty re-check leaves the gender unstated without a question

- **WHEN** the re-check fails or verifies nothing
- **THEN** the narrator's gender stays not stated, the run goes on, and no question is asked

#### Scenario: A third-person or gendered narrator is not re-checked

- **WHEN** the narrator is third person or already has a gender
- **THEN** the re-check changes nothing

### Requirement: Mark a suggested field likely unless its basis holds

The register SHALL be kept by a strict majority of the windows read, and the narrator's person SHALL be the detector's when it answers, else a strict majority of the windows. The genre, audience and voice / era SHALL stand unmarked only when the synthesis's basis holds; any other field SHALL take the model's most probable value, shown as `(likely)` until the person confirms or changes it. WHILE the source language is Auto, the language most windows name SHALL be a proposal only.

**Source**: FR-BRIEF-02; tasks 15h.G1, 15i.B2–B4; `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d6--brief-policy-keys-declared-conventions-and-story-shape`, `docs/README.md#retired-specification-ids`. In plain words: one window can be an odd stretch of a book, and a model's memory of a famous title can be wrong, so a field is shown without a mark only when most of the book's passages say it, or when the model's checked knowledge of the book says the same as the passages; otherwise the field shows the model's most probable value marked likely, and the person confirms or changes it. No field is left empty.

#### Scenario: A window with no verified answer counts against every register

- **WHEN** a window has no verified answer, or its call failed
- **THEN** it counts against every value of the register majority

#### Scenario: A mixed book is first person when a quarter of its chapters are

- **WHEN** the detector reads a mixed book with at least a quarter of its judged chapters told as "I" (alternating narrators, or three chapters of eight)
- **THEN** the narrator is first person, and otherwise third person (a preface, a letter or a character's account inside a third-person novel)

#### Scenario: The genre, audience and voice come from the synthesis

- **WHEN** the synthesis answers
- **THEN** the genre is one of the 40 listed names, the audience is `adult`, `young adult`, `children`, `general` or `academic`, and the voice / era has at most 12 words

#### Scenario: A field stands on one of three bases

- **WHEN** the synthesis cites support for the genre, the audience or the voice / era
- **THEN** it stands only on two cited windows that each had a verified reading of the field, or on accepted knowledge whose own field agrees with the value, or on one cited window when that knowledge agrees or the one window holds every line of the story (a story of fifteen hundred tokens read in a window of a thousand is not that)

#### Scenario: A cited window counts once and only for what it read

- **WHEN** a window is cited for a value
- **THEN** it counts once, and only when it read the field and its reading says the same as the value (a window that read `fantasy` does not support `Thriller`)

#### Scenario: Each field says what it stands on

- **WHEN** a field is kept
- **THEN** it names its basis before its value and says what it stands on (`from 3 of 4 passages`, `from what the model knows of this book`, the detector's count), and a likely field says `the model's best guess`

#### Scenario: No majority gives a likely register

- **WHEN** no register has a strict majority of the windows
- **THEN** the register is the synthesis's most probable value, shown as `(likely)`

#### Scenario: A field with no basis is a likely value

- **WHEN** the synthesis names the voice / era `Victorian` and cites no window and no accepted knowledge
- **THEN** the voice / era is `Victorian`, shown as `Victorian (likely)`, and a field that stands on a basis carries no mark

### Requirement: Make the brief read-only while a translation is going on

WHILE the run state of the open project is Translating, Stuck call, Waiting for the AI program, Pausing or Stopping, the Book Brief SHALL be read-only and SHALL show the banner "Pause the translation to change the brief. Changes apply to segments not translated yet." with a Pause button; in every other run state, Paused included, it SHALL be editable except the languages, which "Lock the languages once translating has started" governs.

**Source**: openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md (open question 7, recorded default: read-only until a pause), `docs/README.md#retired-specification-ids`. In plain words: the engine rereads the brief's switches only when it resumes, so an edit made mid-run would look accepted and change nothing; the screen therefore waits for a pause and says so.

#### Scenario: The brief is read-only during a translation

- **WHEN** the translation of `Earth Gravity · EN → UK` is running and the person opens the Book Brief
- **THEN** every control is disabled and the banner reads "Pause the translation to change the brief. Changes apply to segments not translated yet." with a Pause button

#### Scenario: Pausing makes it editable again

- **WHEN** the person presses Pause in that banner and the translation reaches Paused
- **THEN** the controls are enabled and the banner is gone

#### Scenario: The brief stays read-only while stopping

- **WHEN** the person presses Stop and the run state is Stopping
- **THEN** every control of the Book Brief is still disabled and the banner is still shown

#### Scenario: Waiting for the AI program keeps it read-only

- **WHEN** the run is waiting for the AI program and retries by itself
- **THEN** every control of the Book Brief is disabled and the banner is shown, because an edit then would be as lost as while translating

#### Scenario: A paused run with decided segments keeps only the languages locked

- **WHEN** the translation is Paused with 74 decided segments
- **THEN** the register, the names policy and the "Also translate" switches can be changed, and Translate from and Translate into are disabled

### Requirement: Lock the languages once translating has started

WHILE a project has started translating — it holds at least one decided segment or a run is in progress — the Book Brief SHALL lock both language choices and SHALL point to "Translate into another language" on Projects for another target.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: changing the languages under finished segments would mix two translations in one book, so a new target is a new project.

#### Scenario: Languages are locked after the first decided segment

- **WHEN** the project `Earth Gravity · EN → UK` has 74 decided segments, is paused, and the Book Brief is shown
- **THEN** the Translate from and Translate into choices are disabled with the hint "To translate into another language, use Translate into another language on Projects"

#### Scenario: Languages are free before translating

- **WHEN** a new project has no decided segment and no run
- **THEN** both language choices can be changed

### Requirement: Show the project name on the brief and let the person rename it

The Book Brief's languages card SHALL show a Project name line reading "automatic — follows the languages" while the name is automatic, with a Rename… action, and an automatic name SHALL follow the chosen languages as `<title> · <SRC> → <TGT>`, with no arrow until a target is chosen (`<title> · <SRC>`, or only the title while no source is known).

**Source**: openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md (PN1), `docs/README.md#retired-specification-ids`. In plain words: the person sees what the project is called and why, and a name they typed is never overwritten by a language change.

#### Scenario: The automatic name follows a language change

- **WHEN** the project `Earth Gravity · EN` has the target changed to Ukrainian
- **THEN** the Project name line reads "automatic — follows the languages" and the project is named `Earth Gravity · EN → UK`
- **AND** a toast says that the name changed

#### Scenario: A typed name is shown as the person's own

- **WHEN** the project was renamed to `Earth Gravity, 26b`
- **THEN** the Project name line shows `Earth Gravity, 26b` with the words "named by you" and the same Rename… link, and the title bar shows the same name

#### Scenario: The line shows the stored name

- **WHEN** the Book Brief is shown for a stored project
- **THEN** the Project name line and the title bar show the name the project is stored under, never a name worked out on the screen

#### Scenario: A typed name never changes

- **WHEN** the person renamed the project to `Earth Gravity, 26b` and then changes the target from Ukrainian to Polish
- **THEN** the project is still named `Earth Gravity, 26b`

### Requirement: Open Same language pair when the chosen pair is already used

IF the person chooses a source and target that another project of the same book already uses, THEN the Book Brief SHALL open the dialog "Same language pair" naming that project, with "Open that project" and "Make a second <language> translation" that requires a name of its own.

**Source**: openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md (PN2), `docs/README.md#retired-specification-ids`. In plain words: two projects with the same pair would be indistinguishable, so the person either goes to the existing one or names a deliberate second one.

#### Scenario: A used pair opens the dialog

- **WHEN** `Earth Gravity · EN → UK` exists and the person sets the target of a second project of the same book to Ukrainian
- **THEN** the dialog "Same language pair" names `Earth Gravity · EN → UK` and offers "Open that project" and "Make a second Ukrainian translation"

#### Scenario: Keep and Esc keep the previous pair

- **WHEN** the dialog is open and the person presses "Keep Ukrainian" (or "Keep the current choice" when no language was chosen before) or Esc
- **THEN** the two language boxes show the previous pair again and nothing is stored

#### Scenario: Open that project discards the edit

- **WHEN** the person presses "Open that project"
- **THEN** the other project opens and the edit of the first one is discarded

#### Scenario: Only a second translation keeps the new pair

- **WHEN** the person chooses "Make a second Ukrainian translation" with a name that is unused
- **THEN** the brief and that name are stored together and the brief keeps the new pair

#### Scenario: The second translation needs its own name

- **WHEN** the person chooses "Make a second Ukrainian translation" and the name field is empty
- **THEN** the primary button is disabled, and it becomes enabled once the name is filled in and unused (for example `Earth Gravity · 26b`)

### Requirement: Show the brief suggestion in a progress dialog that is not hideable

The brief suggestion SHALL run in a progress dialog whose Steps group lists what the model knows about the book (not listed when the title is the file name), reading sample 1 to K (K = 3, 4 or 5 for Fast, Balanced or Max, fewer when the story is too short for K windows), and deciding genre, readers and voice; Esc SHALL cancel it and it SHALL NOT be hideable.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`. In plain words: the suggestion is short work, so the person watches its steps and can stop it, but it is not pushed into the background. The last step no longer decides a story shape.

#### Scenario: The steps follow the dial and skip unknown knowledge

- **WHEN** the person presses "✦ Fill in from the book" on Balanced for a book whose title is only its file name
- **THEN** the dialog lists no "what the model knows" step, then Read sample 1 to Read sample 4 with their location ranges, then Decide genre, readers and voice

#### Scenario: A known title adds the knowledge step

- **WHEN** the person presses "✦ Fill in from the book" on Balanced for a book with a known title
- **THEN** the dialog lists what the model knows about the book, Read sample 1 to Read sample 4 and Decide genre, readers and voice (1 + 4 + 1 steps)

#### Scenario: Esc cancels the suggestion

- **WHEN** the person presses Esc in the dialog before it has ended
- **THEN** the suggestion is cancelled and the brief is unchanged

### Requirement: Show what the suggestion decides with its agreement and verified quote

The dialog's "What it decides" group SHALL list four rows, genre, register, who tells the story, and who reads it with the voice, each with its value so far and its agreement ("3 of 4 samples agree"); selecting one SHALL show each sample's answer with its verified quote, and a value without support SHALL be shown as likely.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`. In plain words: the person can see why each field has its value and read the sentence of the book that supports it.

#### Scenario: A field shows its agreement and quote

- **WHEN** on Balanced three of four samples answer `formal` for the register, each with a quote found in its sample
- **THEN** "What it decides" shows Register `Formal` with "3 of 4 samples agree", and selecting it shows each sample's answer with its quote

#### Scenario: What it decides lists four rows and no story shape

- **WHEN** the "What it decides" group is shown after the last step
- **THEN** it lists four rows and no row for a story shape

#### Scenario: A value without support is shown as likely

- **WHEN** the genre has no cited window and no accepted knowledge
- **THEN** its row shows the value with `(likely)` and no agreement count

### Requirement: Write nothing to the brief until the person applies the suggestion

WHEN the brief suggestion is run from "✦ Fill in from the book", the application SHALL write nothing to the brief until the person presses "Apply to the brief", which SHALL be offered when all steps have ended, and Cancel SHALL leave the brief unchanged. A suggestion made by a run's Prepare stage SHALL be written by the run with no "Apply", as the `translation-pipeline` capability's "Suggest the brief inside the run's Prepare stage when nobody has filled it" states.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: in the dialog a model's suggestion is only a proposal; the brief changes when the person says so. The one exception is the run's own suggestion on a brief nobody has touched: there the press of Start translation is the person's consent, every field the run writes is marked likely and stays editable, and a brief the person filled is never suggested over.

#### Scenario: Nothing is written until Apply

- **WHEN** all steps have ended and the person closes the dialog with Esc before pressing "Apply to the brief"
- **THEN** the suggestion is cancelled and the brief is unchanged

#### Scenario: A failed or stopped suggestion offers no Apply

- **WHEN** the model cannot answer or the person stops the suggestion
- **THEN** the dialog closes, no "Apply to the brief" is offered, the brief is unchanged and the card says "The suggestion was stopped. The brief is unchanged." after a stop

#### Scenario: The language proposal and the evidence are kept only on Apply

- **WHEN** the person closes the dialog without pressing "Apply to the brief"
- **THEN** no evidence line and no proposed source language is kept, and both appear only after Apply

#### Scenario: Apply writes the decided fields

- **WHEN** all steps have ended and the person presses "Apply to the brief"
- **THEN** the decided genre, register, narrator and readers are written to the brief and the dialog closes

#### Scenario: A run writes its suggestion without Apply

- **WHEN** Start translation is pressed on a book whose brief nobody has touched, and the run's Prepare stage decides an informal register
- **THEN** the brief holds the informal register, marked likely, and no "Apply to the brief" was offered or pressed

### Requirement: Judge the narration when the run starts when the import could not

WHEN Start translation is pressed and the open book's narration was not judged when it was opened (it declares no language and its source was chosen afterwards), the application SHALL first judge it from the text with no model call and no write — in the brief's source language, or under Auto in every language whose first-person pronoun it knows, never showing one — and SHALL use that judgement for the run's brief step and its narrator line; it SHALL ask no question.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d21--defaults-instead-of-questions`. In plain words: a first-person Markdown or text book was judged only by the run, after the Start question, so the run's own reading of the narrator came too late for its first calls; the judgement is now made when the run starts, and no question follows.

#### Scenario: A first-person Markdown book is judged first person without a question

- **WHEN** `Harbour.md`, told as "I" with `Anna` named 9 times and no gender in the glossary, is opened, its source set to English and its target to Ukrainian, and Start translation is pressed
- **THEN** the run starts with no question, the narration is judged first person before the brief step, and neither the narrator nor `Anna` is given a gender nobody stated

#### Scenario: A first-person Markdown book with an Auto source is judged without a question

- **WHEN** `Harbour.md`, told as "I" and declaring no language, is opened in the window over its SQLite store, its source left at `Find out from the text` and its target set to Ukrainian, and Start translation is pressed
- **THEN** the narration reads as first person with the English pronoun `I`, and the run starts with no question

### Requirement: Cap the free-text fields every call carries

The Book Brief SHALL take at most 100 characters of genre, 200 of audience and 500 of narrative voice and era notes; typing stops at the cap and a paste keeps only what fits.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: these fields go into every model call of the run, so a pasted page would be sent thousands of times; each cap is far more than a genre, an audience or a note on the voice needs.

#### Scenario: A pasted page is cut to the cap

- **WHEN** 600 characters are pasted into Audience and into Narrative voice / era notes
- **THEN** Audience holds 200 characters and the notes 500, and the brief stores exactly those

### Requirement: Keep the narrator's most probable gender as likely and verify it only by evidence the code checks

WHEN the model's style suggestion answers the narrator's gender, the application SHALL set the gender from the book, shown as `Male, from the book` or `Female, from the book` with the quote, when the code verifies the quote it cites, and otherwise keep the answer as a likely gender, shown as `Male (likely)` or `Female (likely)`; a gender the person, the book's count or the run's count set is never replaced, and a third-person narrator gets none.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d21--defaults-instead-of-questions`. In plain words: the model was free to say "male" from nothing, and its answer was then thrown away for a book whose narrator was already set to first person. Now the model always gives its best answer. When it points at a line the code can check — a name it can look up or a word like "ma'am" — the line is the book's own evidence, so the gender is the book's; with nothing checkable it stays likely, so nobody takes it for a fact. No check holds the text to a likely gender: the translation-pipeline capability's "Tell the model who narrates and who is present" gives it to every call as `likely male` or `likely female`, which orders no verb form. The person's choice and the book's own forms outrank it. Nothing about the likely gender changes here; only the question at Start is gone, so the likely value is no longer offered there for confirmation.

#### Scenario: A vocative of a glossary person genders the narrator

- **WHEN** the glossary holds the character `Tobin` as male, the narrator is first person with no gender, and the model quotes `"Keep up, Tobin," Mara called back to me.` from the sample with the name `Tobin`
- **THEN** the narrator's gender is male and shown as `Male, from the book` with the quote

#### Scenario: A gender with nothing the code can check is still kept as likely

- **WHEN** the model answers `female` with a quote that holds neither a known name nor a word of address
- **THEN** the narrator's gender is female, shown as `Female (likely)` with no quote
- **AND** Start translation asks nothing; the person may change the gender under "Who tells the story" on the Book Brief

#### Scenario: A name the narrator says to someone else is no vote

- **WHEN** a window holds `"Mind the step, Lucy," I said` and the model answers `female` with the name `Lucy`
- **THEN** that window gives no gender vote

#### Scenario: A name in the quote proves the gender whatever the model said

- **WHEN** the quote calls the narrator by a name, or the narrator gives it (`"Keep up, Tobin," Mara called back to me.`), the name the model gives stands in the quote, and it is a glossary character of known gender (the whole term or one word of it) or a name of the source language's first-name list
- **THEN** that name's gender is the narrator's, from the book, whatever the model said

#### Scenario: Words of address of one gender prove it when no name does

- **WHEN** the quote has no name but holds words of the source language file's `addressTerms` table (`term>male` / `term>female`, such as `sir`, `ma'am`, `пане`, `дівчино`) of one gender only
- **THEN** that gender is the narrator's, from the book

#### Scenario: The narrator's own introduction is a vote

- **WHEN** a window holds `"I'm Lucy," I said`
- **THEN** the name `Lucy` is a vote for the narrator's gender, while a name the attribution beside quoted speech shows the narrator saying to someone else is not

#### Scenario: One window proves a gender unless another proves the other

- **WHEN** one window proves a gender and no other window proves the other gender
- **THEN** the gender is kept as the book's and shown with its quote and the number of proving windows, not as uncertain

#### Scenario: The likely mark explains itself

- **WHEN** the narrator's gender is shown as `Male (likely)` or `Female (likely)`
- **THEN** a hover explanation is shown, in English and Ukrainian

#### Scenario: A gender nobody would replace is not replaced

- **WHEN** the person set the narrator's gender to male and the model answers female
- **THEN** the narrator stays male as the person's choice

### Requirement: State a time estimate on the brief as measured or as an estimate

The Quality and speed card SHALL show the time as measured, "about … , measured on this model", when this model has measured seconds for every kind of call the plan makes; otherwise as a range marked "estimate" and where it was measured, scaled from this model's measured seconds per drafted segment; and no time when nothing was ever measured for the model. Tokens per second alone SHALL give no time, and the card SHALL NOT show a relative cost.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d2--the-runs-three-stages-and-the-quality-dial`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d23--timings-interactive-callers-and-the-model-name-filter`, `docs/README.md#retired-specification-ids`. In plain words: a made-up number for hours of work misleads, so a time appears only when the model was measured on this computer. When every kind of call the chosen quality makes (draft, repair, proofread) has its own measured seconds, the time is the planned calls of each kind times those seconds; when only a draft speed is known, from the model test or an earlier run, the built-in per-call figures are scaled by it and shown as a range that says it is an estimate and where the speed came from. A claim of how much dearer Max is than Fast was a guess too and is gone. This is the one place the estimate before Start is specified; the speeds it reads are stored by the settings capability's "Store the speed the inference test measured on the model".

#### Scenario: Stored seconds per call kind give a measured estimate

- **WHEN** the chosen model has stored seconds for each call kind and the book's plan at Balanced adds up to 8,460 seconds
- **THEN** the card shows "For this book on this computer: about 2 h 21 min, measured on this model"

#### Scenario: Measured per kind

- **WHEN** `gemma4:e4b` stored 3.0 seconds per draft call and 6.0 seconds per proofread call, and Balanced plans 300 draft calls and 20 proofread calls and no other kind
- **THEN** the card shows "For this book on this computer: about 17 min, measured on this model"

#### Scenario: A speed per segment gives a labelled estimate

- **WHEN** the model test measured 3.0 seconds per segment, no seconds per call kind are stored, the book has 3,000 segments and the dial is at Fast
- **THEN** the card shows a range that holds 2 h 30 min, such as "For this book on this computer: about 2–3 h, estimate from the model test", worked out from the built-in figures scaled by that speed

#### Scenario: A kind never measured makes it an estimate

- **WHEN** an earlier Fast run stored 3.0 seconds per draft call, no proofread call was ever measured, and the dial is at Balanced
- **THEN** the card shows a range marked "estimate from an earlier translation", not "measured on this model"

#### Scenario: Tokens per second alone give no estimate

- **WHEN** the title bar showed 9.4 tok/s during a test, but no seconds per segment were measured for the chosen model
- **THEN** the card shows no time and no relative cost

#### Scenario: Nothing measured shows no time

- **WHEN** no inference test and no earlier run exist for the chosen model
- **THEN** the card shows no estimate line and does not say Balanced costs about 1.5 times Fast

### Requirement: Mark every field the analysis filled as likely until the person decides

WHEN the brief suggestion fills a field of the Book Brief, the Book Brief SHALL show `(likely)` beside it until the person confirms or changes it, and a likely value SHALL feed the instructions like any other brief value.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d6--brief-policy-keys-declared-conventions-and-story-shape`, `docs/README.md#retired-specification-ids`. In plain words: a guess that looks like a decision gets trusted; the mark keeps it a guess until the person has looked at it, yet the translation can already use it.

#### Scenario: An applied suggestion carries marks

- **WHEN** the person applies a suggestion that filled the register `Casual` and the genre `Mystery`
- **THEN** the brief shows `Casual (likely)` and `Mystery (likely)`

#### Scenario: Confirming or changing removes the mark

- **WHEN** the person confirms `Casual` or changes `Mystery` to `Thriller`
- **THEN** neither carries the mark

#### Scenario: A person's own choice has no mark

- **WHEN** the person set the audience `adult`
- **THEN** it shows no mark

#### Scenario: A likely value feeds the instructions

- **WHEN** a run is started with `Casual (likely)`
- **THEN** its requests instruct the model to use a casual register

### Requirement: Read the narrator's gender from the source in Prepare

WHERE the source language's file lists a first-person pronoun and gendered past forms, Prepare SHALL count the narrator's first-person past forms in narration, outside quotes and dialogue, and SHALL store the narrator's gender as verified when at least 3 forms are counted and 80 % or more agree, showing the count.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d21--defaults-instead-of-questions`. In plain words: in Russian and Ukrainian the narrator's own verb says who "I" is (`я пришла`), so a book told in the first person usually has its narrator's gender without anybody being asked. The count is the book's own evidence, so it outranks the model's guess; a language with no gendered past forms, such as English, falls through to the later steps.

#### Scenario: The count settles the gender

- **WHEN** the source language is `ru` and the narration holds 43 first-person past forms, 41 of them feminine
- **THEN** the narrator's gender is female, verified, and the Brief shows "Narrator: female (from the book, 41 of 43 forms)"

#### Scenario: A particle between the pronoun and the verb is allowed

- **WHEN** the narration says `я тоже не спал`
- **THEN** it counts as one masculine form

#### Scenario: Speech does not count

- **WHEN** the only `я пришла` of a chapter stands inside a character's quoted speech
- **THEN** it is not counted

#### Scenario: Too few or too mixed forms settle nothing

- **WHEN** the narration holds 3 forms and 2 of them are feminine
- **THEN** the gender is not stored as verified, and the model's likely answer, if any, stays shown as likely

#### Scenario: A language with no gendered past forms is not counted

- **WHEN** the source language is `en`
- **THEN** no count is made and the later steps decide

### Requirement: Show the same Book Brief rows for every target language

The Book Brief SHALL show the same cards, rows and choices whatever the source and target languages are, and SHALL show no row that exists for some target languages only. The apostrophe, the quotation marks, the form of address between strangers and in a family, and the spelling of a hard g SHALL follow the target language's own rules and SHALL NOT be asked.

**Source**: `research/review-digest.md#owner-decisions`, `design.md#d26--the-book-brief-has-no-language-specific-rows`. In plain words: the owner decided that the window is the same for every language. Five rows appeared only for Ukrainian and Russian targets; a person translating into German saw a different screen. The language's own rules already hold a tested default for each of the five, and a brief nobody touched has always used exactly those.

#### Scenario: Ukrainian and German show the same rows

- **WHEN** the Book Brief is shown for the target `uk`, and then for the target `de`
- **THEN** "How to translate" holds the same rows both times — names of people and places, text in other languages, footnotes, units and the close ↔ natural slider — and no row named Apostrophe, Quotation marks, Address between strangers, Address in a family or Hard g in foreign names

#### Scenario: The defaults still reach the book

- **WHEN** a book is translated into `uk` and the model writes `Він сказав: "Не пам'ятаю..."`
- **THEN** the stored translation is `Він сказав: «Не пам’ятаю…»`, with the Ukrainian apostrophe and quotation marks, although the brief holds no such choice

#### Scenario: A model suggestion proposes none of them

- **WHEN** "Fill in from the book" is used for a `uk` target
- **THEN** the dialog lists no decision about the apostrophe, the quotation marks, the address or the hard g

### Requirement: Offer the last used target language for a new book

WHEN a book is imported and a target language was used before, the application SHALL set the new brief's target language to the one last used, unless it equals the book's source language, in which case the target SHALL stay empty.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `research/review-digest.md#f16--defaults-work-against-the-goal`, `design.md#d21--defaults-instead-of-questions`. In plain words: the target language was the one decision the shortest path forced on the person for every book. Most people translate into one language, so the second book starts with it filled in; the very first book still asks once — on the Book Brief, or in the dialog "Translate into which language?" of the `app-shell` capability when the automatic translation is started on Import —, and that answer is the last used target from then on.

#### Scenario: The second book has its target filled in

- **WHEN** the last translation started into `uk` and an English book is imported
- **THEN** the new brief reads English → Ukrainian

#### Scenario: A book already in the last target stays empty

- **WHEN** the last target was `uk` and a Ukrainian book is imported
- **THEN** the new brief's target language is empty

#### Scenario: The first book has no target yet

- **WHEN** no translation was ever started and a book is imported
- **THEN** the new brief's target language is empty

### Requirement: Say that the quality is chosen by the model until the person chooses one

WHILE a brief's quality is marked "by the model", the Book Brief SHALL show under the quality control the line "Chosen for the AI model when the translation starts: Fast on a small model, Balanced otherwise." until a segment of the project is decided and "Chosen for the AI model: Fast on a small model." (or "Balanced on a large model.") afterwards, and WHEN the person chooses a quality the mark SHALL be removed and the line no longer shown.

**Source**: `research/review-digest.md#f16--defaults-work-against-the-goal`, `design.md#d21--defaults-instead-of-questions`. In plain words: the app picks the quality from the model's size at the first start (the translation-pipeline capability's rule), so the screen must not pretend the person chose Balanced. The person's own choice always wins and is never changed by the app. Until a segment is decided a later start, perhaps on another model, may still choose again, so the line names the rule until then and the choice afterwards.

#### Scenario: A new brief says the quality is chosen by the model

- **WHEN** a book is imported while Settings › Automation says "By the AI model"
- **THEN** the Book Brief shows the line under the quality control

#### Scenario: The person's choice removes the mark

- **WHEN** the person chooses Max
- **THEN** the line is gone, and a run on a small model starts at Max

#### Scenario: After the first start the control shows what was chosen

- **WHEN** the first run started on `gemma4:e4b` and decided its first segment
- **THEN** the control shows Fast and the line reads "Chosen for the AI model: Fast on a small model."

### Requirement: Fill the brief from the run's own suggestion

WHEN a run's Prepare stage has written a brief suggestion by the rule of the Book Brief's own Apply button, the Book Brief of the open window SHALL show each field it filled with the "likely" mark and its evidence once the run has left its Prepare stage, SHALL stay read-only until the window has taken the stored brief, and a later edit SHALL keep every field the run wrote that the edit does not change.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: the suggestion now also arrives without a button press. One rule writes it in both cases, so a field the model left empty keeps the person's value, an uncertain register is not applied, and every field the model filled carries the likely mark. The window holds its own copy of the brief, so it takes the stored brief when the run leaves Prepare and again when the run ends; without that, the first edit after the run would save the old copy over what the run wrote. The stored brief is read in the background, so the Book Brief opens for editing only when that reading has been taken (or has failed): no edit can fall between the reading and the replacement and be undone by it. The person who opens the Book Brief sees which values the model put there and why, and can change any of them for the paragraphs not translated yet.

#### Scenario: The fields a run filled are marked

- **WHEN** a run's Prepare stage decided an informal register and a first-person narrator for a brief nobody had touched, and the run has reached its Translate stage
- **THEN** the Book Brief shows `Informal` and `First person`, each with the "likely" mark and its evidence line, read-only while the translation is at work

#### Scenario: A later edit keeps what the run wrote

- **WHEN** that run has ended and the person sets the audience to `Young adults` on the Book Brief
- **THEN** the stored brief holds the audience `Young adults`, the informal register and the first-person narrator, the two still marked likely

#### Scenario: A field the model left empty keeps the brief's value

- **WHEN** the run's suggestion decides the register and leaves the genre empty, and the brief held no genre
- **THEN** the brief still holds no genre and the genre carries no "likely" mark

#### Scenario: The Book Brief opens for editing only after the stored brief is taken

- **WHEN** a run ends and the reading of its stored brief has not been delivered to the window yet
- **THEN** the Book Brief is still read-only; once the reading is delivered it shows the run's fields and can be edited, and the audience `Young adults` set then is saved together with the informal register and the first-person narrator

### Requirement: Suggest the tone and style from verified readings, one decision for each field

WHEN the brief suggestion runs, from "✦ Fill in from the book" or in a run's Prepare stage, the application SHALL ask what the model knows of the book, read several samples with one `brief-suggestion` call each, ask one `brief-synthesis` call over the facts and the samples' verified readings, and decide each field once; a failed sample counts as no reading, and a stop leaves the brief unchanged.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: one sample can be an odd stretch of a book and a model's memory can be wrong, so a field is kept only when most samples or checked knowledge say it. The story shape is no longer asked: it only chose the default of the removed chapter-summaries switch.

#### Scenario: Three of four windows decide the register

- **WHEN** three of four windows answer `casual` with quotes found in them and the fourth answers `formal`
- **THEN** the suggested register is `Casual`, shown as "3 of 4 samples agree"

#### Scenario: A split register stays neutral and uncertain

- **WHEN** two windows answer `casual` and two answer `formal`
- **THEN** the suggested register is the synthesis's most probable value, `Neutral`, shown as `Neutral (likely)` and not as agreed

#### Scenario: One window alone does not decide the genre

- **WHEN** the synthesis names `Mystery` citing one of four windows and the model does not know the book
- **THEN** the genre is `Mystery`, shown as `Mystery (likely)` and not as agreed

#### Scenario: A cited window that read another genre is no support

- **WHEN** the synthesis names `Thriller` citing two windows that read `fantasy` and `romance`
- **THEN** the genre is `Thriller`, shown as `Thriller (likely)` with no basis named

#### Scenario: One failed window does not fail the suggestion

- **WHEN** one of four window calls fails and the other three answer
- **THEN** the suggestion is made from the three, the failed window counting against every majority

#### Scenario: A stop during the synthesis changes nothing

- **WHEN** the person stops the suggestion while the synthesis call is running
- **THEN** the suggestion ends as cancelled and the brief is unchanged

#### Scenario: Knowledge that agrees keeps the audience

- **WHEN** the model's accepted knowledge says `adult readers` and the synthesis names the audience `adult` on that
  knowledge
- **THEN** the audience is `adult`, shown as from what the model knows of this book

#### Scenario: The detector's person outweighs the windows

- **WHEN** the detector reads the book as third person and every window answers `first`
- **THEN** the suggested narrator is third person

#### Scenario: Under Auto the windows' language is only proposed

- **WHEN** the source language is Auto and three of four windows say the passage is French
- **THEN** the suggestion proposes French and the brief's source language stays Auto

#### Scenario: Knowledge is accepted only by its echo check

- **WHEN** the model answers what it knows of the book
- **THEN** the answer is accepted only when the title (also by its part before `;` or `:`) and the author (in either name order) match the metadata, and the year is no later than five after a metadata year, because that year is often an edition's

#### Scenario: The number of windows follows the dial

- **WHEN** the suggestion is made on Fast, Balanced or Max for a story long enough
- **THEN** 3, 4 or 5 single windows of the story are read, of at most 1,500, 2,500 or 4,000 tokens each

#### Scenario: A short story gets fewer windows

- **WHEN** the suggestion is made on Balanced for a story of 6,000 tokens
- **THEN** 2 windows are read, because 6,000 tokens hold only two windows of 2,500 tokens; a book with any story text gets at least 1

#### Scenario: An answer is kept only with a quote found in its window

- **WHEN** a window's answer is read
- **THEN** it is kept only with a quote found in its window: a register's quote in the window's narration, outside the characters' speech, and a genre or an audience never without a quote

#### Scenario: No synthesis for an unknown book that no window read

- **WHEN** the book is unknown to the model and no window read genre, audience or voice
- **THEN** no `brief-synthesis` call is made, because nothing could stand

#### Scenario: The suggestion fails only when stopped or when every window fails

- **WHEN** the person stopped it, or every window call failed
- **THEN** the suggestion fails, whereas a failed knowledge question or synthesis only leaves its fields uncertain

#### Scenario: A stop during the knowledge question changes nothing

- **WHEN** the person stops the suggestion while the knowledge question is running
- **THEN** the suggestion ends as cancelled and the brief is unchanged

#### Scenario: No field is left empty

- **WHEN** the windows give no clear answer for the audience
- **THEN** the audience is the synthesis's most probable value, for example `general`, shown as `general (likely)`

### Requirement: Show the model row on the quality card

The Quality vs speed card SHALL hold a model row naming the provider and the model, with a `change` link that opens Settings and no readiness badge.

**Source**: `design.md#d21--defaults-instead-of-questions`. In plain words: the model is the other half of the quality question, and the link keeps the one place it is changed in Settings, so the row cannot drift from that choice. It carries no readiness badge because that would mean keeping a verification result between checks, which this build does not do.

#### Scenario: The model row names the configured model and links to Settings

- **WHEN** the configured provider is Ollama with the model `gemma4:26b` and the brief is shown
- **THEN** the model row reads `gemma4:26b · Ollama` followed by a `change` link
- **AND** pressing `change` opens the Settings screen
- **AND** the row carries no readiness badge

### Requirement: Offer no review-mode choice on the brief

The book-brief screen SHALL NOT offer a review-mode choice; the review mode is decided when the application is launched.

**Source**: `design.md#d21--defaults-instead-of-questions`. In plain words: when the run stops for the person is a preference about how they like to work, not a property of the book, so it does not belong on the brief.

#### Scenario: No review-mode control is on the brief

- **WHEN** the brief is shown
- **THEN** no control offers `Automatic`, `Assisted` or `Manual`

### Requirement: Show the dial at Balanced while the quality is still to be chosen by the model

WHILE the quality of a book is still to be chosen by the AI model, the book-brief screen SHALL show the dial at `Balanced`.

**Source**: `research/review-digest.md#f16--defaults-work-against-the-goal`, `design.md#d21--defaults-instead-of-questions`. In plain words: the quality of a new book follows the model's size at the first start unless the person chose one, and until then the dial rests at the middle position instead of looking unset.

#### Scenario: The dial rests at Balanced before the first start

- **WHEN** a book is opened with the model `gemma4:e4b` and no quality has been chosen for it
- **THEN** the dial is shown at `Balanced`
