# book-import Specification

## Purpose
How a person gets a book into the application and learns what the application made of it: choosing or dropping a
file, seeing what the parse actually found in it, and being refused with a reason the person can act on when the
file is protected, damaged or of a kind the application does not read.

## Requirements

### Requirement: Open a book and report what was found

The import screen SHALL accept a book from the file picker or dropped onto its full-width drop zone, whose content is centred, and on success SHALL show one verdict line, the "About this book" fold, open, and the book's text browser, with Continue in the toolbar opening step 2 · Book Brief, reading the title and author from the metadata keys `title` and `author`.

**Source**: `design.md#d24--about-this-book-opens-with-the-book`, `research/ui-audit-workflow.md#defects`. In plain words: the import screen takes a book either way and reports what was found; Markdown supplies a title only from its front matter and plain text supplies neither. The fold that holds the details is open as soon as the book is read, so the person sees at once that the right book was opened.

#### Scenario: An EPUB opens and reports itself

- **WHEN** `earth-gravity.epub`, an EPUB with 5 top-level chapters, 4,100 words of body text, a declared cover, title `Earth Gravity` and author `Ada North`, is opened
- **THEN** the verdict reads "BookLoom can translate this book: 5 chapters, about 4,100 words. Your file is never changed."
- **AND** the fold's title-bar summary names the format, 5 chapters, about 4,100 words and the cover
- **AND** Continue in the toolbar opens step 2 · Book Brief

#### Scenario: A regional declaration is shown normalized

- **WHEN** an EPUB whose package declares the language `en-US` is opened
- **THEN** the declared-language row reads `English (en)`

#### Scenario: A plain-text book reports what little it declares

- **WHEN** `notes.txt`, holding 640 words and declaring no title, author or language, is opened
- **THEN** the fold shows `TXT`, 1 chapter and 640 words, the cover area reads "No cover", and no title, author or language row is shown

#### Scenario: A Markdown book with a title but no author shows the title alone

- **WHEN** `notes.md`, whose front matter states `title: Field Notes` and no author, is opened
- **THEN** the title row reads `Field Notes` with no separator and no author, and the cover area reads "No cover"

#### Scenario: A Markdown book without a frontmatter title omits both rows

- **WHEN** `notes.md`, whose front matter states no `title`, is opened
- **THEN** the single `Title · Author` row is absent, and the chapters, words, images and fonts are reported
- **AND** the verdict still says BookLoom can translate the book

#### Scenario: An FB2 book reports its format without a version

- **WHEN** a valid `velk.fb2` is opened
- **THEN** the fold's format row reads `FB2`

#### Scenario: The two metadata keys are named once

- **WHEN** an EPUB whose package declares the title `Earth Gravity` and the creator `Ada North`, and an FB2 whose title information declares the book title `Velk Chronicles` and the author `Tarn Ives`, are opened
- **THEN** both parsed books carry their title and author under the same two keys, `title` and `author`
- **AND** the two folds read `Earth Gravity · Ada North` and `Velk Chronicles · Tarn Ives`

#### Scenario: A protected book is refused with its own message

- **WHEN** a book whose content documents are encrypted is opened
- **THEN** the verdict says the book is locked by the shop it came from and offers Choose another file…
- **AND** Continue is not available

#### Scenario: A file the application cannot read is refused

- **WHEN** `notes.pdf` is dropped onto the screen
- **THEN** the verdict is Unsupported and says "It reads EPUB, FB2, Markdown and plain text", and offers Choose another file…

#### Scenario: A file of an unknown type is never named "Unknown"

- **WHEN** `notes.xyz`, whose bytes match no known type, is dropped onto the screen
- **THEN** the verdict reads `notes.xyz is not a format BookLoom reads. It reads EPUB, FB2, Markdown and plain text.` and never prints `Unknown`

#### Scenario: A damaged book of a supported format is refused with its reason

- **WHEN** `broken.epub`, whose ZIP container is truncated, is opened
- **THEN** the verdict reads `broken.epub could not be read as an EPUB. The file may be damaged.` with a Details control, and offers Choose another file…

#### Scenario: A file whose content is not the format its name promises is damaged, not unsupported

- **WHEN** `corrupt.epub`, which holds plain text instead of a ZIP archive, or `odd.fb2`, which has no FictionBook root, is opened
- **THEN** the inspection answers the `DAMAGED` verdict with the format the name promises, and the verdict reads `corrupt.epub could not be read as an EPUB. The file may be damaged.` (`odd.fb2 could not be read as an FB2 book. …`), never `is Unknown`

#### Scenario: An EPUB that names one document twice

- **WHEN** an EPUB's manifest holds two items with the same id, or its spine lists one document twice
- **THEN** the repeated manifest id is refused as an unreadable book (`validation`, "could not be read as a book") and no project is left in Projects; a document the spine repeats is read once, at its first place, so every stored segment id is unique; and whenever storing a new project's segments fails, the project row written before them is removed again

#### Scenario: A file named as text that holds something else

- **WHEN** `noise.txt` holds binary bytes (a NUL byte, or more than one control character in ten besides tab, line breaks and form feed) or `book.txt` is an EPUB archive renamed
- **THEN** the inspection answers `DAMAGED` before any reader runs, no project is stored, and the verdict reads `noise.txt is not a text file.` (Ukrainian `noise.txt — не текстовий файл.`) with Choose another file…; a UTF-16 or UTF-32 text with its byte-order mark is still read

#### Scenario: A book with no text is refused

- **WHEN** a 0-byte or whitespace-only `empty.txt`, an empty Markdown file, a 0-byte `.epub` or `.fb2`, an FB2 with no paragraph or no `<body>` at all, or an EPUB whose body is empty is opened
- **THEN** the import answers the `NO_TEXT` verdict and stores no project, and the verdict reads `This book has no text to translate.` (Ukrainian `У цій книзі немає тексту для перекладу.`) with Choose another file… and no Continue

#### Scenario: Opening a second book replaces the first

- **WHEN** the project `Earth Gravity · EN → UK` is open and `velk.fb2` is dropped
- **THEN** no question is asked and `velk.fb2` replaces it as the open book, as a new project, while `Earth Gravity · EN → UK` stays in Projects with its translation ("Open another book as a new project while a project is open")

#### Scenario: Cancel releases the book

- **WHEN** `Frankenstein.epub` is reported on the card and `Cancel` is pressed
- **THEN** the book is released and the screen shows only the drop zone
- **AND** the Book Brief reports that no book is open
- **AND** the project this import stored new is removed, so it is not listed in Projects; a project that was stored before this import, or one a run already decided segments in, is kept

### Requirement: Normalize a declared language code before using it

WHEN a book's declared language code is read, the system SHALL normalize it before showing it or preselecting it:
letter case SHALL be folded to the standard form, the retired code `ua` SHALL become `uk`, and a region SHALL be
dropped (`en-US` → `en`, `pt-BR` → `pt`), except for Chinese as *Keep the script of a Chinese language code* states.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: books spell the same language many ways — `EN`, `en-GB`, the old `ua` for Ukrainian — and each spelling would otherwise look like a different language, fail to preselect anything on the Book Brief, and raise false mismatch warnings. Chinese is the one case where the part after the dash matters, because Simplified and Traditional Chinese are written differently and are separate choices on the brief.

#### Scenario: Case is folded

- **WHEN** a book declares `EN`
- **THEN** the normalized language is `en`

#### Scenario: The retired Ukrainian code is mapped

- **WHEN** an FB2 book declares `<lang>ua</lang>`
- **THEN** the normalized language is `uk` and the card reads `Ukrainian (uk)`

#### Scenario: A region is dropped

- **WHEN** a book declares `en-US`
- **THEN** the normalized language is `en`

#### Scenario: A Portuguese region is dropped

- **WHEN** a book declares `pt-BR`
- **THEN** the normalized language is `pt`

### Requirement: Keep the script of a Chinese language code

WHEN the declared language code is Chinese, the system SHALL keep its script distinction: `zh`, `zh-CN` and `zh-SG`
SHALL become `zh-Hans`, and `zh-TW` and `zh-HK` SHALL become `zh-Hant`.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: Chinese is the one case where the part after the dash matters, because Simplified and Traditional Chinese are written differently and are separate choices on the brief.

#### Scenario: Traditional Chinese keeps its script

- **WHEN** a book declares `zh-TW`
- **THEN** the normalized language is `zh-Hant`

#### Scenario: Bare Chinese means Simplified

- **WHEN** a book declares `zh`
- **THEN** the normalized language is `zh-Hans`

#### Scenario: The other Chinese regions follow their script

- **WHEN** books declare `zh-CN`, `zh-SG` and `zh-HK`
- **THEN** the normalized languages are `zh-Hans`, `zh-Hans` and `zh-Hant`

### Requirement: Treat a code the application cannot name as unrecognized

IF the normalized code is not a well-formed language tag the application can name, THEN the system SHALL treat the
declaration as unrecognized rather than guessing the nearest language, and a code the application can name SHALL be
recognized whether or not the Book Brief lists it.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: a language the brief does not list is still a real language, while a code nobody can name is not a guess to make on the person's behalf.

#### Scenario: A language outside the list is recognized

- **WHEN** a book declares `la`
- **THEN** the normalized language is `la`, the card reads `Latin (la)` and the language verdict is match

#### Scenario: An unknown code is not guessed

- **WHEN** a book declares `xx-yy`
- **THEN** no language is derived from it and the declaration is treated as unrecognized

### Requirement: Warn when an EPUB's own language declarations disagree

WHEN an EPUB is opened whose package declares one language and more than half of all its content documents (silent ones included) declare a different one (both compared after normalization), the import screen SHALL show the Two language marks verdict line naming both languages by display name, SHALL still show the "About this book" fold and the book's text browser, and SHALL keep Continue available.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037, `docs/README.md#retired-specification-ids`. In plain words: an EPUB often contradicts itself — the package says English while every chapter says Ukrainian — and that is worth a line; the person is warned, not stopped, because the source language stays editable on the brief.

#### Scenario: The chapters outvote the package

- **WHEN** `earth-gravity.epub`, whose package declares `en` and whose 24 content documents all declare `xml:lang="uk"`, is opened
- **THEN** the verdict reads "The file names two languages: its details say English, its chapters are marked Ukrainian. BookLoom does not read the text to decide — check “Translate from” in the Book Brief."
- **AND** the "About this book" fold and the text browser are shown and Continue is available

#### Scenario: Region differences are not a mismatch

- **WHEN** an EPUB whose package declares `en-US` and whose content documents declare `lang="en"` is opened
- **THEN** no Two language marks verdict is shown

### Requirement: Preselect the content documents' language as the source of an EPUB

WHEN the import screen shows an EPUB's language-mismatch warning, the Book Brief SHALL preselect the content
documents' language as the book's source language; WHERE the package declares no language and more than half of all
content documents (silent ones included) agree, the system SHALL raise no warning and SHALL preselect that language as the
source.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: the chapters' own declaration is preferred because it sits next to the text and is written by whatever produced the text, while the package language is often a template default.

#### Scenario: The content documents' language is preselected

- **WHEN** `Witcher.epub`, whose package declares `en` and whose 24 content documents all declare `xml:lang="uk"`,
  is opened
- **THEN** the Book Brief opens with `Ukrainian` preselected as the source language

#### Scenario: A missing package language is filled from the chapters

- **WHEN** an EPUB whose package declares no language has content documents all declaring `de`
- **THEN** no warning is shown and the preselected source language is `German`

### Requirement: Raise no language warning without a content majority

WHERE no single language is declared by more than half of all content documents (silent ones included), or no content
document declares a language, the system SHALL raise no warning and SHALL use the package's language.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: without a clear majority there is no contradiction to report, so the package's declaration stands.

#### Scenario: A tie raises no warning

- **WHEN** an EPUB whose package declares `en` has two content documents declaring `uk` and two declaring `en`
- **THEN** no warning is shown and the source language preselected on the Book Brief is `English`

#### Scenario: Silent content documents raise no warning

- **WHEN** an EPUB whose package declares `fr` has content documents that declare no language at all
- **THEN** no warning is shown and the preselected source language is `French`

### Requirement: Raise the language-mismatch warning for an EPUB only

A book in any other format SHALL NOT raise the language-mismatch warning: FB2 and Markdown carry a single declaration
and plain text carries none.

**Source**: FR-IMPORT-03, EC-LANG-1, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: a contradiction needs two declarations to disagree, and only an EPUB carries two.

#### Scenario: A plain-text book never warns

- **WHEN** `notes.txt` is opened
- **THEN** no language-mismatch warning is shown and the Book Brief starts with no source language chosen

### Requirement: Warn when a book declares a language the application does not recognize

IF a book's declared language, after normalization, is not a language tag the application can name, THEN the import screen SHALL show a line quoting the declared code as written and saying the model will identify the source language and that it can be chosen on the Book Brief, SHALL keep Continue available, and SHALL leave the Book Brief with the source language "Find out from the text" (no source language chosen; ADR-0042).

**Source**: FR-IMPORT-03, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: a code the application cannot name is not a language it can preselect, and quoting it as written lets the person see what the book claimed and choose accordingly.

#### Scenario: An unrecognized code is quoted and nothing is preselected

- **WHEN** an EPUB whose package declares `xx-yy` is opened
- **THEN** a line shows the code `xx-yy` and says the model will identify the source language, which can be chosen on the Book Brief
- **AND** Continue is available
- **AND** step 2 · Book Brief opens with "Translate from" set to "Find out from the text"

### Requirement: Block a DRM-protected book and name its encryption

WHEN a book whose content is DRM-encrypted is chosen, the import screen SHALL show the DRM verdict line, saying the book is locked by the shop it came from and naming the file, under the error banner `This book is DRM-protected.`, SHALL offer Choose another file… as its only action, and SHALL offer no way to continue.

**Source**: FR-IMPORT-04, FR-IMPORT-05, EC-DRM-1, ADR-0039, `docs/README.md#retired-specification-ids`. In plain words: a protected book is not broken and not the person's mistake, so the line says why it cannot be used and points at the only way forward; the banner is the notifications capability's.

#### Scenario: An Adobe-protected EPUB is blocked by name

- **WHEN** `Purchased_Novel.epub`, whose encryption manifest encrypts its content documents under the Adobe ADEPT scheme, is dropped onto the screen
- **THEN** the verdict line says `Purchased_Novel.epub` is locked by the shop it came from, under the banner `This book is DRM-protected.`, and names the encryption `Adobe ADEPT`
- **AND** the only action is Choose another file…, and Continue is not available

#### Scenario: Font obfuscation is not DRM

- **WHEN** an EPUB whose only encrypted entries are fonts obfuscated with the IDPF font-obfuscation algorithm is chosen
- **THEN** the verdict says BookLoom can translate the book, and "About this book" shows DRM `none`

### Requirement: Name the encryption scheme of a blocked book

The DRM verdict SHALL name the encryption scheme where the inspection names one — from the book's encryption manifest, or `ZIP encryption` for a zipped FB2 whose entry is encrypted — and WHERE the scheme cannot be identified it SHALL name no scheme and still block the import.

**Source**: FR-IMPORT-04, FR-IMPORT-05, EC-DRM-1, ADR-0039, `docs/README.md#retired-specification-ids`. In plain words: naming the scheme ("Adobe ADEPT") tells the person which shop's protection this is, but an unrecognized scheme must never let the book through.

#### Scenario: A password-protected zipped FB2 is blocked by name

- **WHEN** `earth-gravity.fb2.zip`, whose `earth-gravity.fb2` entry carries the zip encryption flag, is chosen
- **THEN** the DRM verdict names the file `earth-gravity.fb2.zip` and the encryption `ZIP encryption`, and Continue is not available

#### Scenario: An unidentified scheme still blocks

- **WHEN** an EPUB whose content documents are encrypted under an algorithm the application does not recognize is chosen
- **THEN** the DRM verdict is shown naming no scheme, and Continue is not available

### Requirement: Refuse a DRM-protected book to every other caller with the validation code

Opening a DRM-protected book through any caller other than the import screen — the command line included — SHALL still
fail with `ErrorCode.validation`, exactly as before the DRM-blocked state existed.

**Source**: FR-IMPORT-04, FR-IMPORT-05, EC-DRM-1, ADR-0039 (`docs/architecture/decisions.md#adr-0039--why-an-import-is-refused-is-data-not-an-error-code`), `docs/README.md#retired-specification-ids`. In plain words: the error vocabulary is unchanged, so scripts that rely on the command line's exit codes see nothing new.

#### Scenario: The command line still refuses with the same code

- **WHEN** `Purchased_Novel.epub` is translated from the command line
- **THEN** opening it fails with `ErrorCode.validation` and the command exits with the same exit code as before this
  change

### Requirement: Refuse a file of an unsupported type and name what it is

WHEN a file whose type is not one the application reads is chosen, the import screen SHALL show the Unsupported verdict line, naming the file and its detected type with "not supported" and saying "It reads EPUB, FB2, Markdown and plain text", under the error banner `Couldn't read this file.`, SHALL offer Choose another file… as its only action, and SHALL offer no way to continue.

**Source**: FR-IMPORT-01, FR-IMPORT-05, ADR-0039, `docs/README.md#retired-specification-ids`. In plain words: when someone drops a PDF, "unsupported" alone leaves them wondering whether the file is damaged; naming the type and listing what is supported answers the question in one glance. The banner is the notifications capability's.

#### Scenario: A PDF is named and refused

- **WHEN** `book.pdf`, whose bytes begin with `%PDF-`, is dropped onto the screen
- **THEN** the Unsupported verdict names `book.pdf` and the detected type `PDF` with "not supported", under the banner `Couldn't read this file.`
- **AND** it says "It reads EPUB, FB2, Markdown and plain text", and the only action is Choose another file…

#### Scenario: A Word document is named and refused

- **WHEN** `report.docx` is chosen
- **THEN** the Unsupported verdict names the detected type `DOCX`

#### Scenario: Choosing another file leaves the state

- **WHEN** the Unsupported verdict is shown, Choose another file… is pressed and `earth-gravity.epub` is chosen
- **THEN** the verdict "BookLoom can translate this book: …" for `earth-gravity.epub` replaces the Unsupported verdict

### Requirement: Name an unrecognizable file as Unknown

WHERE the type of a file the application cannot read cannot be recognized at all, the Unsupported state SHALL show the
detected type `Unknown`.

**Source**: FR-IMPORT-01, FR-IMPORT-05, ADR-0039 (`docs/architecture/decisions.md#adr-0039--why-an-import-is-refused-is-data-not-an-error-code`), `docs/README.md#retired-specification-ids`. In plain words: a file nobody can identify is still refused with a reason, rather than with an empty type.

#### Scenario: An unrecognizable file is refused as unknown

- **WHEN** `mystery.bin`, holding 2,048 random bytes, is chosen
- **THEN** the Unsupported state shows the detected type `Unknown`

### Requirement: Refuse an unsupported file to every other caller with the validation code

Opening a file of an unsupported type through any caller other than the import screen SHALL still fail with
`ErrorCode.validation`.

**Source**: FR-IMPORT-01, FR-IMPORT-05, ADR-0039 (`docs/architecture/decisions.md#adr-0039--why-an-import-is-refused-is-data-not-an-error-code`), `docs/README.md#retired-specification-ids`. In plain words: the distinction is carried as data for the screen only; every other caller sees the same error code as before.

#### Scenario: The command line refuses a PDF with the validation code

- **WHEN** `book.pdf`, whose bytes begin with `%PDF-`, is translated from the command line
- **THEN** opening it fails with `ErrorCode.validation`

### Requirement: Show no preview-state switcher on the import screen

The import screen SHALL NOT show the "Preview state" selector the reference rendering draws above the drop zone; the
screen's state SHALL be decided only by the file that was chosen.

**Source**: (the Import screen's "Preview state" row), `docs/README.md#retired-specification-ids`. In plain words: the switcher exists in the reference drawing so a reader can flip between the four import states without real files; in the application it would let a person display a "DRM blocked" card for a book that is fine, so it is left out.

#### Scenario: The switcher is absent

- **WHEN** the import screen is shown with no book chosen
- **THEN** it shows the heading, the supported-formats line and the drop zone, and no control that selects between
  Detected, Language mismatch, DRM blocked and Unsupported

### Requirement: Say in one line what the import found

The import screen SHALL show exactly one verdict line: can translate (with the chapters and the words), Reading… (an indeterminate bar and Cancel, because the parsers report no chapter count while they work), Already in projects (naming them, with Show them), Two language marks, DRM, Damaged or Unsupported; each refusal SHALL offer Choose another file….

**Source**: `docs/README.md#retired-specification-ids`. In plain words: after choosing a file the person gets one plain sentence saying whether BookLoom can translate it, and what to do when it cannot.

#### Scenario: Reading shows an indeterminate bar and Cancel

- **WHEN** a book is being read
- **THEN** the verdict is "Reading…" with an indeterminate progress bar and a Cancel button

#### Scenario: Cancel while reading abandons the import

- **WHEN** the person presses Cancel on the Reading line and the read finishes afterwards
- **THEN** the page returns to the drop zone at once, the project the read created is removed, its result is ignored, and a project that was already open stays open

#### Scenario: A book that is already a project is named

- **WHEN** the person opens a file whose content matches the existing projects `Earth Gravity · EN → UK` and `Earth Gravity · EN → PL`
- **THEN** the verdict line is Already in projects, names both projects, and offers Show them, and no dialog opens
- **AND** no project is created or removed, and Continue is not offered

#### Scenario: Show them opens the book's projects

- **WHEN** the person presses Show them on that verdict line
- **THEN** the Projects screen opens on the book group `Earth Gravity` listing both projects

### Requirement: Round the word count only from a thousand up

The import screen SHALL show the words of the translatable body text as the exact number below 1,000 ("640 words") and, from 1,000 up, rounded to the nearest hundred with "about" ("about 4,100 words"), in the verdict line and in the "About this book" summary alike.

**Source**: FR-IMPORT-02, `docs/README.md#retired-specification-ids`. In plain words: a short text is counted exactly, and a long book gets a round figure that is never more exact than it needs to be; both places say the same number.

#### Scenario: A long book is rounded to the hundred

- **WHEN** an EPUB has 78,214 words of body text
- **THEN** the verdict and the fold's summary both say "about 78,200 words"

#### Scenario: A short text keeps its exact count

- **WHEN** `notes.txt` has 640 words
- **THEN** the verdict and the fold's summary both say "640 words", without "about"

#### Scenario: The boundary is a thousand

- **WHEN** one book has 999 words and another has 1,049
- **THEN** they show "999 words" and "about 1,000 words"

### Requirement: Compare only the file's own language marks

The Two language marks verdict SHALL compare only what the file declares about itself, the package language against the chapters' language tags, and SHALL NOT read the book's text to decide.

**Source**: ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: BookLoom has no language detector, so it only points out when the file contradicts itself and leaves the choice to the person.

#### Scenario: Text in another language raises no verdict by itself

- **WHEN** an EPUB whose package says English and whose chapters carry no language tag holds Ukrainian text
- **THEN** the verdict says BookLoom can translate the book, no Two language marks verdict is shown, and no text of the book was read to decide

### Requirement: Show the book's details in an About this book fold that opens with the book

WHEN a book is opened or shown on Import, the "About this book" fold SHALL be open and show the cover or "No cover", the file, `Title · Author`, the declared language, DRM and what is kept, omitting a row the book does not state, with a summary line (format, chapters, words, images, cover) in its title bar. A fold the person closed SHALL stay closed until another book is opened, and the text browser below SHALL keep at least 360 pixels of height.

**Source**: `design.md#d24--about-this-book-opens-with-the-book`, `research/ui-audit-workflow.md#defects` (W-32). In plain words: the first thing a person wants after dropping a file is to see that BookLoom read the right book. The details used to be one click away behind a closed fold; now they are shown, and one click puts them away for that book.

#### Scenario: The fold is open after a drop

- **WHEN** `earth-gravity.epub` is dropped on Import and read
- **THEN** the fold is open and shows the cover, `earth-gravity.epub`, `Earth Gravity · Mara Linde` and `English`, and its title bar reads `EPUB · 12 chapters · about 78,200 words · 3 images · cover`

#### Scenario: The fold omits what the book does not state

- **WHEN** `notes.txt` declaring no title, author or language is opened
- **THEN** the open fold shows the cover area "No cover" and no title, author or language row

#### Scenario: Closing lasts for this book only

- **WHEN** the person closes the fold, opens Book Brief and comes back to Import, and then opens `second-book.fb2` as a new project
- **THEN** the fold is still closed for the first book and is open for `second-book.fb2`

#### Scenario: The text browser keeps its room

- **WHEN** the fold is open in a window 960 by 640 pixels
- **THEN** the text browser is at least 360 pixels high and the page scrolls to reach its end

#### Scenario: Both columns of the fold share one row style

- **WHEN** the open fold shows its details on the left and its counts and checks on the right
- **THEN** the rows of both columns have the same height and the same divider line

### Requirement: Count chapters as the structure does

The chapter count SHALL be the number of top-level nodes of the structure tree, and the screen SHALL show no row for a language detected from the text.

**Source**: FR-IMPORT-02, ADR-0037 (`docs/architecture/decisions.md#adr-0037--source-language-from-metadata-only`), `docs/README.md#retired-specification-ids`. In plain words: the fold and the book's text browser always agree on how many chapters there are, and no language is guessed from the text.

#### Scenario: Chapters are the top-level nodes

- **WHEN** an EPUB has 11 top-level table-of-contents entries, two of them with sub-entries
- **THEN** the fold's summary says 11 chapters and the Chapters pane lists 11 top-level nodes

### Requirement: Browse the book's text in three panes

The book's text browser SHALL be three panes — Chapters, the selected chapter's Segments, and the selected segment's Text — with a search of the text or of a place such as `ch1 · p05`, a kind filter, a kind chip on each row, and the line "Nothing matches 'xyz'." when nothing is found.

**Source**: openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md (I3, I4), `docs/README.md#retired-specification-ids`. In plain words: the person can read what BookLoom found before translating, and find a paragraph by its words or its place.

#### Scenario: The text browser narrows by search

- **WHEN** the person types `xyz` into the segment search and no segment of the chapter contains it
- **THEN** the Segments pane reads "Nothing matches 'xyz'."

#### Scenario: The text browser shows a segment's text

- **WHEN** the person selects chapter 1 and then the segment at `ch1 · p05`
- **THEN** the Text pane shows that segment's location, its kind and its text with formatting marks as chips

#### Scenario: A Markdown chapter lists its own segments

- **WHEN** a Markdown book `# One` / `First.` / `Second.` / `# Two` / `Third.` is opened and the person selects `One`
- **THEN** the Segments pane lists exactly `One`, `First.` and `Second.`, and selecting `First.` shows `First.` in the Text pane

#### Scenario: The picked segment survives the listing being asked again

- **WHEN** the person has selected a segment and a brief save lists the chapter's segments again
- **THEN** the same row stays selected and the Text pane still shows its text

### Requirement: Open the import screen empty from New translation

WHEN the person presses "+ New translation" on Projects, the application SHALL open step 1 · Import showing only its heading, the formats line and the drop zone, and SHALL create the project only when a book is opened; until then Projects SHALL list no new project and, WHILE no project is open, steps 2 to 5 SHALL stay locked.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a translation is always of a book, so pressing New translation leads to choosing the book, and leaving without one leaves nothing behind.

#### Scenario: New translation opens an empty import screen

- **WHEN** Projects is empty and the person presses "+ New translation"
- **THEN** step 1 · Import shows its heading, the formats line and the drop zone, and Book Brief, Names & style, Translating and Export are locked

#### Scenario: Leaving without a book creates nothing

- **WHEN** the person presses "+ New translation" and then opens Projects without choosing a book
- **THEN** Projects still shows its empty state

### Requirement: Offer the automatic translation on the Import screen

WHILE a book is open on Import and the run controls offer a start for its project, the toolbar SHALL offer `Translate automatically` as its main action beside Continue, with an explanation of what it does; WHILE a run is at work or can be resumed or continued, it SHALL offer Go to Translating instead; WHILE no AI model is chosen the action SHALL be disabled with the tooltip that names the missing model, and Import SHALL show no "Cannot start yet" banner.

**Source**: `design.md#d21--defaults-instead-of-questions`, `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `design.md#d20--prepare-steps-inside-the-run`, `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`. In plain words: the shortest path was one drop, seven clicks and one forced decision. The run can now start where the book was dropped, with one press. The explanation, shown as the action's tooltip, reads "BookLoom fills in the Book Brief, finds and prepares the names, translates and proofreads the book by itself. You can review everything afterwards." A person who wants to go step by step uses Continue, as before. Whether a start is offered is read from the one table of run controls the Translating toolbar reads, so Import never shows an action whose command is unavailable: a run paused in its Prepare stage has no decided segment and is not at work, yet it is resumed, not started.

#### Scenario: A book with a run offers its run instead

- **WHEN** the open book's translation is paused at 55 %
- **THEN** the Import toolbar offers Go to Translating and no `Translate automatically`

#### Scenario: No model, no banner on Import

- **WHEN** a book is open on Import and no AI model is chosen
- **THEN** `Translate automatically` is disabled with the tooltip "Choose an AI model in Settings › Providers, then start the translation." and Import shows no "Cannot start yet" banner

#### Scenario: The action is named in Ukrainian

- **WHEN** the interface language is Ukrainian and a book is open on Import
- **THEN** the action reads «Перекласти автоматично» and its explanation reads «BookLoom сам заповнить опис книги, знайде й підготує імена, перекладе та вичитає книгу. Усе можна переглянути потім.»

#### Scenario: A run paused in Prepare at 0 % is resumed, not started again

- **WHEN** `Translate automatically` was pressed, the run was paused during its names step with 0 of 142 segments decided, and Import is opened
- **THEN** the Import toolbar offers Go to Translating and no `Translate automatically`, and Translating offers `Resume`

### Requirement: Do every remaining step of an automatic translation without a question

WHEN `Translate automatically` is pressed, the application SHALL open the Translating screen and start a run that does every remaining step by itself — the brief suggestion and the names step of its Prepare stage, the Translate stage and the Proofread stage — and SHALL ask nothing except the target language when the brief has none.

**Source**: `design.md#d21--defaults-instead-of-questions`, `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `design.md#d20--prepare-steps-inside-the-run`, `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`. In plain words: "automatic" means the person presses once and the app does the rest: it reads the book and fills the brief (genre, style, who narrates), finds the names, lets the model remove what is not a name and suggest a spelling for the rest, translates, and proofreads as the quality setting says. What it skips is the screens — the Book Brief and Names & style are not opened — never the work: the run's own Prepare steps are not skipped. What the person already set is kept: a brief the person filled in is not replaced, and a names pass that already finished is not repeated. The Book Brief and Names & style can be opened at any time afterwards to review what the run wrote.

#### Scenario: Drop a book and translate automatically

- **WHEN** an English book is dropped on the window, the last used target is Ukrainian, a model is chosen, and `Translate automatically` is pressed on Import
- **THEN** the Translating screen opens and the run is in its Prepare stage, with no dialog in between and without the Book Brief or Names & style having been opened

#### Scenario: The run does the brief, the names, the translation and the proofreading

- **WHEN** that run is left alone on a Balanced project with an untouched brief and an empty glossary
- **THEN** its Prepare stage suggests the brief and prepares the names, its Translate stage drafts every segment, its Proofread stage reads the marked paragraphs, the run ends Finished, and no question was asked

#### Scenario: What the person set is kept

- **WHEN** the person chose the genre `Fantasy` on the Book Brief and ran "Prepare names automatically" on Names & style, then goes back to Import and presses `Translate automatically`
- **THEN** the run makes no brief call and no names call, and translates with the brief and the glossary as the person left them

#### Scenario: A refused start is shown on Translating

- **WHEN** `Translate automatically` is pressed on Import and the provider does not answer
- **THEN** the Translating screen is open and shows the provider-error banner in its own words, and Import shows none

#### Scenario: The first book asks for its target

- **WHEN** no target language was ever used and `Translate automatically` is pressed on Import
- **THEN** the dialog "Translate into which language?" of the `app-shell` capability opens, and the run starts when a language is chosen

### Requirement: Open another book as a new project while a project is open

WHEN a book is dropped or chosen on the import screen while a project is open, the application SHALL open it as a new project without asking, SHALL never remove the open project, and SHALL show the new book's own state.

**Source**: hand run 12.3, owner decision 2026-12-11 ("a new book always becomes a new project — never ask"), `docs/README.md#retired-specification-ids`. In plain words: a second book never destroys the first project and never waits on a question: it becomes a project of its own, and the first one stays in Projects, where it can be continued or deleted.

#### Scenario: Dropping a second book opens it as a new project

- **WHEN** the translation `Earth Gravity · EN → UK` is finished and open, and `velk-chronicle.fb2` is dropped
- **THEN** no dialog appears, `velk-chronicle.fb2` opens as a new project and is reported on Import, and `Earth Gravity · EN → UK` is still listed on Projects with its progress

#### Scenario: Choosing a file does the same

- **WHEN** the project `Earth Gravity · EN → UK` is open and the person picks `velk.fb2` with Choose a file…
- **THEN** `velk.fb2` opens as a new project without a question

#### Scenario: A running translation is stopped before the new book opens

- **WHEN** the translation of `earth-gravity.epub` is running and `velk.fb2` is dropped
- **THEN** the verdict line reads "Stopping the run… velk.fb2 opens once it has stopped." and Choose a file… is disabled, the run is stopped and waited for, and only then does `velk.fb2` open while `Earth Gravity · EN → UK` stays in Projects and can be continued later
- **AND** the line has a moving bar and no Cancel, and a book dropped while the run stops is not opened

#### Scenario: A paused or stopped translation is left as it is

- **WHEN** the translation of `earth-gravity.epub` is paused, or stopped, and `velk.fb2` is dropped
- **THEN** `velk.fb2` opens at once as a new project, nothing is cancelled, and `Earth Gravity · EN → UK` stays in Projects paused (or stopped), to be continued later

#### Scenario: A book already stored is named, not imported

- **WHEN** `Earth Gravity · EN → UK` is open and its own `earth-gravity.epub` is dropped again
- **THEN** the verdict reads "Already in projects: Earth Gravity · EN → UK." and nothing is imported
