## ADDED Requirements

### Requirement: Warn before export about every segment that has no translation

WHERE export of the stored book would write paragraphs in the source language for want of a usable translation, the export screen SHALL show, before Export book is pressed and except while a run is translating, one warning that gives their number and says they can be translated or edited on the review desk. The number SHALL be computed by the code that decides what export writes and SHALL equal the one the finished run state gives.

**Source**: `research/review-digest.md#f12--finished-is-shown-for-a-book-with-untranslated-paragraphs`, `research/review-digest.md#f3b--a-paragraph-with-no-accepted-target-is-exported-in-the-source-language`, `design.md#d5--one-number-for-no-translation-shown-before-export`. In plain words: a book with paragraphs still in the source language must never be a surprise found by the reader. The number is not a guess from the stored statuses: it is what export itself would do with the book right now. It counts a flagged paragraph that has no translation and no refused reply good enough to write, and a paragraph whose stored translation lost its formatting marks and so falls back to the source. It does not count what is in the source language on purpose (kinds the brief keeps, paragraphs with nothing to translate, kept foreign passages), and it does not count a flagged paragraph whose refused reply export will write.

#### Scenario: Three segments have no translation

- **WHEN** a finished run left `ch12 · p02`, `ch12 · p06` and `ch14 · p01` FLAGGED with no machine translation and no refused reply that passes the blocking checks, and the export screen is shown
- **THEN** it reads "3 segments have no translation and will be written in the source language. Translate or edit them on the review desk."
- **AND** Export book is available

#### Scenario: One segment uses the singular form

- **WHEN** only `ch12 · p02` is in that state
- **THEN** the warning reads "1 segment has no translation and will be written in the source language. Translate or edit it on the review desk."

#### Scenario: The person's edit removes the segment from the count

- **WHEN** the person saves the edit `Вона мовчала.` for `ch12 · p02` on the review desk
- **THEN** the warning no longer counts `ch12 · p02`

#### Scenario: A refused reply that export will write is not counted

- **WHEN** `ch12 · p06` is FLAGGED with no machine translation, and its stored refused reply `Він довго мовчав.` restores its formatting marks and fails no blocking check
- **THEN** the warning does not count `ch12 · p06`, and the written book holds `Він довго мовчав.` for it

#### Scenario: A translation whose formatting marks cannot be restored is counted

- **WHEN** `ch03 · p11` is ACCEPTED with the stored translation `Вона ⟦g0⟧засміялася.`, whose source holds `⟦g0⟧` and `⟦g1⟧`, so its marks cannot be restored
- **THEN** the warning counts `ch03 · p11`, and the written book holds its source text

#### Scenario: Source text kept on purpose is not counted

- **WHEN** the brief keeps footnotes untranslated, the book holds 14 footnotes and the paragraph `1999` was kept as it is because it has nothing to translate
- **THEN** the warning counts none of the 15

#### Scenario: A book with a translation for every segment shows no warning

- **WHEN** export would write no paragraph in the source language for want of a translation
- **THEN** the export screen shows no such warning

### Requirement: Show the rendering report on the Export screen

WHEN the Export screen is shown for a project that holds decided body paragraphs, the application SHALL show a closed fold "Names and dialogue in the book" whose summary line counts the rows agreed, split and without a rendering and the dialogue styles, and whose body lists the split rows and the rows without a rendering first, with their renderings and counts. The figures SHALL be counted from the stored texts each time the screen reads them.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `research/review-digest.md#consistency-numbers`, `design.md#d19--the-rendering-report`. In plain words: the person should learn before writing the file that a place is spelled two ways 15 and 11 times, not from a reader afterwards. The fold is closed so a clean book costs one line; the rows that need a decision come first. Because the count is made again whenever the screen reads its figures — when a project opens, a run ends, a review-desk action is stored or a book is exported — an edit made after the run is in the next reading.

#### Scenario: A book with one split row

- **WHEN** the stored texts give 41 agreed rows, the split row `Velk` (`Велк` 15, `Вельк` 11), no row without a rendering, 1,380 dash paragraphs and 46 quoted ones
- **THEN** the fold's line reads "Names: 41 the same all through, 1 written two ways, 0 without a translation · Speech: 1,380 with a dash, 46 in quotation marks"
- **AND** the opened fold lists `Velk` first with "Велк 15 · Вельк 11"

#### Scenario: A project with no report shows no fold

- **WHEN** the project holds no decided body paragraph
- **THEN** the Export screen shows no "Names and dialogue in the book" fold

#### Scenario: A split row leads to the glossary

- **WHEN** the person presses the row `Velk` in the opened fold
- **THEN** Names & style opens with `Velk` selected, where typing a target pins it for the next run or review

#### Scenario: An edit on the review desk is in the next reading

- **WHEN** the row `Hale` reads agreed with `Гейл` 24, and the person then saves an edit on the review desk that writes `Хейл` in one of those paragraphs, and the Export screen is shown again
- **THEN** the row `Hale` reads "Гейл 23 · Хейл 1" among the split rows

### Requirement: Print the rendering report at the end of a command-line run

WHEN a command-line run ends, the application SHALL print the summary line of the run's rendering report, its split rows and its rows without a rendering, and SHALL write the whole report into the run's report file.

**Source**: `research/review-digest.md#f14--consistency-is-followed-but-not-enforced-or-checked-over-the-whole-book`, `design.md#d19--the-rendering-report`. In plain words: the command line already printed a consistency figure, but it was counted over the removed recurring-term list and scored a consistently wrong name as perfect. The report counted at the end of the run's Proofread stage replaces it, so a headless run and the evaluation read the names the way a reader would.

#### Scenario: The summary and the split rows are printed

- **WHEN** a command-line run ends with 41 agreed rows and the split row `Velk`
- **THEN** the output holds `renderings agreed=41 split=1 none=0 dash=1380 quotes=46 fixed=14 notFixed=1` and one line for `Velk` with its two counts

### Requirement: Name in the export's gender warning only the characters whose gender is still to be set

WHEN an export succeeds and segments wait on a character's gender, the export-complete dialog, the screen's checks and the report SHALL count and name only the segments and characters whose gender the person still has to set or confirm in Names & style, so the count and the names agree; a segment that waits on the narrator, or on a character whose gender the person or the book has since given, SHALL NOT be counted there.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `hand-run.md`. In plain words: the line says "set it in Names & style", so it counts only what can be set there. The narrator's gender belongs to the Book Brief, and a narrator deferral exists only once that gender is known; a gender already given is the Proofread stage's to apply, and a segment it could not fix is listed under "Worth a second look".

#### Scenario: The narrator's segments are not a character's gender

- **WHEN** a book is exported while 13 segments wait on the unknown gender of `Arabian` and 12 hold a deferral on the narrator's inferred gender
- **THEN** the export-complete dialog reads "13 segments wait on a character's gender: Arabian ×13. Set it in Names & style; the next export re-renders them." and the report reads "Waiting on a gender: Arabian 13"

## RENAMED Requirements

- FROM: `### Requirement: Warn about segments that wait on a fact the person has since given`
- TO: `### Requirement: Warn about segments that wait on a fact learned since they were translated`

## MODIFIED Requirements

### Requirement: Write a flagged segment in its source when no usable translation exists

IF a FLAGGED segment holds no machine translation, no edit by the person and no refused reply that restores its formatting marks and fails no blocking check, THEN the system SHALL write its source text; a FLAGGED segment that holds a machine translation SHALL be written with it, and one with only such a refused reply SHALL be written with that reply. IF the stored translation of any segment cannot have its formatting marks restored, THEN the system SHALL write that segment's source text.

**Source**: `research/review-digest.md#f12--finished-is-shown-for-a-book-with-untranslated-paragraphs`, `research/review-digest.md#f3b--a-paragraph-with-no-accepted-target-is-exported-in-the-source-language`, `design.md#d5--one-number-for-no-translation-shown-before-export`. In plain words: a paragraph that is not a translation — an English leftover, a refusal, broken formatting marks — is never written as one. A real translation is better for the reader than a paragraph in the other language, so export writes the flagged segment's machine translation when it has one, and else the model's last refused reply when that reply is fit to print. Every paragraph that still falls back to its source is what the warning before export counts.

#### Scenario: A flagged segment keeps its source text

- **WHEN** the paragraph `He opened the *old* door.` is FLAGGED because every reply for it failed the placeholder check
- **THEN** the written book contains `He opened the *old* door.` unchanged

#### Scenario: A kept machine translation is written

- **WHEN** the paragraph `She closed the window. Then she sat down.` is FLAGGED with a `sentence-count` finding and holds the machine translation `Вона зачинила вікно і сіла.`
- **THEN** the written book contains `Вона зачинила вікно і сіла.`, and the export counts the segment among the flagged segments written with their machine translation

#### Scenario: A fit refused reply is written

- **WHEN** the paragraph `He waited a long time.` is FLAGGED with no machine translation, and its stored refused reply `Він довго чекав.` restores its formatting marks and fails no blocking check
- **THEN** the written book contains `Він довго чекав.`

#### Scenario: A translation with lost formatting marks falls back to the source

- **WHEN** the stored translation of `She ⟦g0⟧laughed⟦g1⟧.` is `Вона ⟦g0⟧засміялася.`
- **THEN** the written book contains the source paragraph, and the export report lists it among the paragraphs written in the source language

### Requirement: State the side files and the proofread summary

WHEN an export succeeds, the screen's checks and the dialog SHALL also name each side file written, one per line, and state the proofread summary, "Proofread: 38 segments re-read, 5 to review, 13 worth a second look", which splits the waiting segments as the review desk does (flagged ones are "to review", the rest "worth a second look"), leaves out a group with no segments, and reads "nothing waiting for you" when none waits, and neither SHALL mention a model pass the export makes.

**Source**: FR-EXPORT-01, FR-EXPORT-03, FR-EXPORT-04, DD-30, ADR-0035, `docs/known-limits.md#15-left-open-by-the-hand-test`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: the proofread line says how much of the book the Proofread stage read and how much still waits for the person, in the same two groups the review desk shows, from the counts stored with the export; the export itself makes no model call.

#### Scenario: The proofread summary is reported

- **WHEN** `Frankenstein.epub` is exported after its Proofread stage re-read 38 segments and 18 still wait, 5 of them flagged
- **THEN** the screen's checks and the export-complete dialog read "Proofread: 38 segments re-read, 5 to review, 13 worth a second look"

#### Scenario: A Fast book reports what waits

- **WHEN** a Fast book is exported with 4 segments carrying a proofread mark and none re-read
- **THEN** the checks read "Proofread: 0 segments re-read, 4 worth a second look"

#### Scenario: The export names no model pass

- **WHEN** any book is exported
- **THEN** no check line and no dialog line mentions a consistency pass

### Requirement: Show the tiles from the project before any export

The export screen SHALL show four tiles filled from the project before any export: segments done, translated without changes, reviewed by the person, and "checked when written" ("—" until a file is written). After a written export the first tile SHALL read what the stored export wrote and the fourth "checked: opens, nothing missing", also after a restart. A line under the tiles SHALL give the stored export's proofread summary, "—" before any.

**Source**: openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md (E1), `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/README.md#retired-specification-ids`. In plain words: the person sees how much of the book is done before choosing to write it, instead of four empty tiles that only fill after the file exists.

#### Scenario: Tiles show the project's figures before an export

- **WHEN** the project `Earth Gravity · EN → UK` has 74 of 142 segments done, 50 translated without changes and 6 reviewed by the person, and nothing has been exported
- **THEN** the tiles read "74 of 142", 50 translated without changes, 6 reviewed by you, and "checked when written" with "—"

#### Scenario: The check tile fills in after writing

- **WHEN** the book is written and its check passes
- **THEN** the fourth tile reads "✓" with "checked: opens, nothing missing", and the translated-without-changes and reviewed tiles keep the project's live figures

#### Scenario: The tiles after a restart come from the stored export

- **WHEN** the last export of `Earth Gravity · EN → UK` wrote 70 segments with 72 pending, the application restarts, and the project now has 74 of 142 segments done
- **THEN** the first tile reads "70 of 142" with "segments written", and the fourth reads "✓" with "checked: opens, nothing missing"

#### Scenario: The proofread line reads the stored export

- **WHEN** the last export of `Earth Gravity · EN → UK` was written with 12 segments re-read and 3 waiting (all 3 worth a second look), and the application is restarted
- **THEN** the line under the tiles reads "Proofread: 12 segments re-read, 3 worth a second look"

#### Scenario: The proofread line is empty before any export

- **WHEN** nothing has been exported
- **THEN** the line under the tiles reads "—"

### Requirement: Warn when the Proofread stage has not read every window

WHILE the Proofread stage has planned windows still unread and the run is paused, stopped or ended, the export screen SHALL state before Export book is pressed how many windows were read of how many are planned, and that the person can continue on Translating or export as it is.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/README.md#retired-specification-ids`. In plain words: a book written after only part of the proofreading is still a good book, but the person should know that the rest has not been read yet and how to finish it.

#### Scenario: Proofread stopped half-way

- **WHEN** a Balanced run planned 120 proofread windows, was stopped after 40, and the export screen is shown
- **THEN** it reads "Proofread has read 40 of 120 windows — Continue on Translating to read the rest, or export as it is."

#### Scenario: Desk edits left an early window unread

- **WHEN** 550 of 644 windows hold a verdict and an edit on the review desk left window 23 unread
- **THEN** the banner reads "Proofread has read 550 of 644 windows" and names no place the stage stopped at, so it agrees with "Proofread has read 550 of 644 windows; Continue translation reads the other 94 windows." on Translating
- **AND** Export book is available

#### Scenario: A finished Proofread stage shows no warning

- **WHEN** all 120 planned windows were read
- **THEN** the export screen shows no Proofread warning

#### Scenario: Fast plans no windows

- **WHEN** a Fast run has ended, its Proofread stage having only marked segments for the review desk
- **THEN** the export screen shows no "Proofread stopped" warning

### Requirement: Keep the proofread summary with the written export

WHEN a book is written, the system SHALL store with the export the number of segments the Proofread stage had read and the number still waiting for the person (FLAGGED, or holding a proofread mark or an open deferral, when the book was written), with how many of those are FLAGGED (the review desk's "To review"), so that the tiles and the report read them again after a restart.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/README.md#retired-specification-ids`. In plain words: what the file contains should be stated from what was true when it was written, not from what the project looks like later; the summary that used to describe the consistency pass now describes the proofreading, and is kept with the export record.

#### Scenario: The summary survives a restart

- **WHEN** a book is written while 12 segments were re-read by the Proofread stage and 3 still wait (1 FLAGGED, 1 holding a proofread mark and 1 an open gender deferral), and the application is closed and opened again
- **THEN** the export screen shows "Proofread: 12 segments re-read, 1 to review, 2 worth a second look" from the stored export

#### Scenario: Later work does not rewrite the record

- **WHEN** the person then clears 2 of the 3 waiting segments on the review desk
- **THEN** the stored export still says 3 waiting until the book is written again

### Requirement: Warn about segments that wait on a fact learned since they were translated

WHERE segments wait on a fact learned after they were decided — a character's gender, or the narrator's gender — that a Continue would still apply, the export screen SHALL state before Export book is pressed how many segments wait, which fact each waits on, in the screen's language, and that Continue on Translating applies it, without saying who gave the fact. A segment a proofread window has already read, or any segment at Fast, SHALL NOT be counted.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `hand-run.md`. In plain words: when BookLoom learns a gender after the paragraphs were translated — from the person, from the book, or by counting the narrator's forms in the finished translation — the paragraphs are not corrected until the Proofread stage reads them. A Continue applies the fact to a paragraph that already agrees with it (code settles it) and, at Balanced and Max, to one that disagrees and no window has read; the export screen says so instead of letting the person think the fix is already in the file. Once the Proofread stage has tried and failed, Continue would change nothing, so the screen does not ask for it; the segment is a review-desk item. Hand run 12.3 showed "12 segments wait on a fact you have since given (gender of narrator)" after a run that had inferred the narrator's gender itself and already proofread those segments.

#### Scenario: Segments wait on a gender

- **WHEN** 3 segments were decided before the person set the gender of `Велемир` to male, and no proofread window has read them since
- **THEN** the export screen reads "3 segments wait on a fact learned after they were translated (gender of Велемир). Continue on Translating to apply it."

#### Scenario: Two facts are named

- **WHEN** 2 segments wait on the gender of `Велемир` and 1 on the gender of `Mara Quill`
- **THEN** the export screen reads "3 segments wait on a fact learned after they were translated (gender of Велемир, gender of Mara Quill). Continue on Translating to apply it."

#### Scenario: The narrator's gender is named in the screen's language

- **WHEN** a Balanced run inferred the narrator's gender and 7 segments that disagree with it were left unread because the model's replies could not be read, and the screen is in Ukrainian
- **THEN** the export screen reads "7 сегментів чекають на факт, що з’ясувався вже після їхнього перекладу (стать оповідача). Продовжте на екрані «Переклад», щоб застосувати його."

#### Scenario: A segment the Proofread stage already read does not wait

- **WHEN** a proofread window read a segment that disagrees with the narrator's inferred gender and its rewrite was refused
- **THEN** the export screen does not count it as waiting on a fact, and the review desk lists it under "Worth a second look"

#### Scenario: Nothing waits

- **WHEN** no deferred fact has arrived since the segments were decided
- **THEN** the export screen shows no such line

## REMOVED Requirements

### Requirement: Warn about segments that will be written in the source language because their formatting marks were lost

**Reason**: The warning covered one cause only. "Warn before export about every segment that has no translation" replaces it with one warning and one number for every paragraph export would write in the source language for want of a translation, lost formatting marks included (`research/review-digest.md#f12--finished-is-shown-for-a-book-with-untranslated-paragraphs`).

**Migration**: The banner `export-banner-source-fallback` and its message `export.banner.source_fallback` are replaced by the new warning; the count `ReviewCounts.sourceFallback` is deleted.
