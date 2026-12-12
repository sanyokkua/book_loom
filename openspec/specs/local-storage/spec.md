# local-storage Specification

## Purpose
Keeping the application's work on this computer so that a translation can be closed and continued after a restart: what is stored, how a crash or an unreadable database is handled, what is never stored (a credential), and what removing a project deletes. The command line is the one user of the application that keeps nothing on disk.

## Requirements

### Requirement: Keep the application's work across a restart

The system SHALL keep projects with the Prepare steps they have finished, books, briefs, the Glossary, segment decisions with their proofread verdicts, the translation memory, the fixed frames of the runs' prompts, run state, providers, per-model settings with the person's overrides and preferences on this computer, so that each is present again after the application is closed and opened.

**Source**: `design.md#d9--stored-shapes-that-change`. In plain words: closing BookLoom does not throw the translation away. Everything a person built up (the book, the names they fixed, the settings they chose, the segments already translated) is still there on the next launch. The list of recurring terms and the chapter summaries are no longer among them: both are removed (ADR-0043 sets aside the database an older build made).

#### Scenario: A translation and its names survive a restart

- **WHEN** a project is created for a 142-segment book, the Glossary gains the name `Mira Holt`, 74 segments are decided, and the application is closed and opened again
- **THEN** the project is listed with 74 of 142 segments decided and its Glossary still holds `Mira Holt`

#### Scenario: Preferences and providers survive a restart

- **WHEN** the dark theme is chosen, a provider named `Home Ollama` is saved, and the application is closed and opened again
- **THEN** the dark theme is in force and `Home Ollama` is listed among the providers

#### Scenario: The translation memory survives a restart

- **WHEN** the decided segment `Tarn walked to Velk.` → `Тарн пішов до Велька.` is in the translation memory, and the application is closed and opened again
- **THEN** a later segment with the same source text `Tarn walked to Velk.` reuses `Тарн пішов до Велька.` without a model call, and the project holds no chapter summary

#### Scenario: Proofread verdicts survive a restart

- **WHEN** 3 segments hold proofread verdicts and the application is closed and opened again
- **THEN** the 3 segments still hold their verdicts

#### Scenario: Per-model settings survive a restart

- **WHEN** `gemma4:e4b` is given the context window `16384` and the temperature choice My value `0.5`, `gpt-oss:20b` has refused `temperature`, and the application is closed and opened again
- **THEN** Settings › Models shows `16384` and My value `0.5` for `gemma4:e4b`, and `temperature` under "Settings this model refused" for `gpt-oss:20b`

### Requirement: Write a chunk's decisions together

WHEN a chunk is decided, the system SHALL write its segment decisions, translation memory entries, deferrals, new Glossary names and run record in one step; WHEN a Proofread window is decided, it SHALL write the window's segment texts, proofread verdicts and the deferrals the window resolved in one step; a crash or a forced quit loses at most the decisions of the chunk or window in flight.

**Source**: FR-PERSIST-02, ADR-0043, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `docs/README.md#retired-specification-ids`. In plain words: a half-written chunk would leave a segment saved without the memory entry that goes with it. Writing them as one unit means the saved state is always one that makes sense. The guarantee is about the application dying; an operating-system crash or power cut may still lose the last chunk, and the application does not claim otherwise. A proofread window is the same kind of unit: a rewritten text saved without its verdict, or a deferral marked resolved while its text is unchanged, would leave the stage unable to tell what it had done.

#### Scenario: A forced quit loses only the chunk in flight

- **WHEN** chunks 1 to 6 are decided, chunk 7 is being translated, and the process is killed
- **THEN** after the next launch the segments of chunks 1 to 6 are decided and the segments of chunk 7 are pending

#### Scenario: A chunk is never half saved

- **WHEN** the process is killed while chunk 7's decisions are being written
- **THEN** after the next launch either all of chunk 7's decisions and memory entries are present or none of them is

#### Scenario: A forced quit loses only the window in flight

- **WHEN** Proofread windows 1 to 5 are decided, window 6 is being read, and the process is killed
- **THEN** after the next launch the texts and verdicts of windows 1 to 5 are present and window 6's segments hold their earlier text and no new verdict

#### Scenario: A window is never half saved

- **WHEN** the process is killed while window 6 is being written, window 6 rewriting `ch2 · p08` and resolving the deferral of the gender of `Велемир`
- **THEN** after the next launch either the rewritten text, its verdict and the resolved deferral are all present or none of them is

### Requirement: Set aside a database that cannot be used and start a fresh one

IF the stored database was made by another schema version or with other stored record shapes than this build uses, or cannot be read, THEN the system SHALL rename it to `bookloom.db.old-<yyyyMMdd-HHmmss>` beside the original, create a fresh database, write one warning line to the log, show no dialog, and raise one warning message, once, that names the renamed file and says that providers and settings were reset with the saved work.

**Source**: `design.md#d9--stored-shapes-that-change`. In plain words: before the first release the stored layout changes freely and no migrations are written. An old or damaged file is kept aside for diagnosis rather than deleted, and the application starts clean instead of failing on every launch. A fresh database counts as a first launch, so the first-launch look runs once more (the `llm-provider` capability). Each build step that changes a stored record (the glossary's entries, the lemma forms, the brief, a provider, a model's settings, a segment, a proofread verdict, the export record) changes the shape fingerprint, so the next launch starts clean; providers and settings go with the saved work and must be entered again. This change removes the chapter summary, the recurring-term list and several brief and glossary fields, so a database made by an earlier build is set aside at the first launch.

#### Scenario: A database from another schema version is put aside

- **WHEN** the application starts at 2026-10-20 09:15:02 and `bookloom.db` carries schema version 3 while this build uses version 4
- **THEN** the file is renamed `bookloom.db.old-20261020-091502`, a fresh `bookloom.db` is created, and the log gets one warning line
- **AND** no dialog is shown, the Projects screen is empty, and one warning message reads `Saved work could not be read` and names `bookloom.db.old-20261020-091502`

#### Scenario: A database with other stored record shapes is put aside

- **WHEN** the application starts at 2026-10-28 14:03:09 and `bookloom.db` holds the same schema number as this build but a glossary entry shape that this build no longer uses
- **THEN** the file is renamed `bookloom.db.old-20261028-140309`, a fresh `bookloom.db` is created, and the log gets one warning line
- **AND** the Projects screen is empty, the provider list is empty, and the one warning message names `bookloom.db.old-20261028-140309` and says that providers and settings were reset with the saved work

#### Scenario: A database of the same shapes is kept

- **WHEN** the application starts and `bookloom.db` was made by this build
- **THEN** it is opened as it is and nothing is renamed

#### Scenario: A file that is not a database is put aside

- **WHEN** `bookloom.db` holds 2 kilobytes of text that is not a database
- **THEN** it is renamed `bookloom.db.old-<yyyyMMdd-HHmmss>` with the time of that launch and a fresh database is created

### Requirement: Keep a database that is in use or cannot be written and refuse to start

IF the stored database is held locked by another program, or the file or its folder cannot be written, THEN the system SHALL leave the file where it is, untouched, and SHALL stop at startup, before any window, with one startup message in the operating system's language (English or Ukrainian) that says which of the two it is, names the data folder and tells what to do, and SHALL then exit with a non-zero status. The database opens while the window's object graph is built, so a failure there takes the same path as one in the later start-up phase.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a lock or a permission problem says nothing about whether the file is readable. Setting it aside would hide every project behind a fixable problem, so the person is told what to fix instead.

#### Scenario: A read-only database

- **WHEN** the application starts and `bookloom.db` is a valid database whose permissions are read-only
- **THEN** no `bookloom.db.old-…` file is created, `bookloom.db` is unchanged, the startup message "BookLoom cannot write its saved work in the folder <data folder>. Check the permissions of the data folder and start BookLoom again." is shown once, no window opens and the process exits with status 1

#### Scenario: A database locked by another program

- **WHEN** the application starts while another program holds `bookloom.db` in an exclusive lock
- **THEN** no `bookloom.db.old-…` file is created and the startup message "Another program is using the saved work in the folder <data folder>. Close that program and start BookLoom again." is shown

### Requirement: Store a credential never, only the name of an environment variable

The system SHALL store, for a provider that needs a key, only the name of the environment variable that holds it, and SHALL NOT write a key to the database, a log, an exported file or a backup.

**Source**: FR-PERSIST-05, ADR-0043, `docs/README.md#retired-specification-ids`. In plain words: a saved settings file is easy to copy or share by mistake. Keeping only the variable's name means the secret stays in the person's own environment and never travels with their data.

#### Scenario: Only the variable name is saved

- **WHEN** a provider is saved with its key taken from the environment variable `HOME_API_KEY` whose value is `sk-test-123`
- **THEN** the stored provider holds `HOME_API_KEY`
- **AND** no stored value, log line or backup contains `sk-test-123`

#### Scenario: An exported book holds no key

- **WHEN** a book is translated through that provider and exported as `earth-gravity.uk.epub` with its side files
- **THEN** neither the exported book nor any side file contains `sk-test-123` or `HOME_API_KEY`

### Requirement: Require a credential-like header to name an environment variable

IF a custom header's name contains `authorization`, `key`, `token` or `secret` — compared ignoring letter case, as a part of the name — and its value is not a `${env:NAME}` reference, THEN the system SHALL refuse to save the provider and say which header needs a reference.

**Source**: ADR-0043, `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D13", `docs/README.md#retired-specification-ids`. In plain words: typing a secret straight into a header value would store it. Requiring a reference for any header that looks like a credential closes that route, and the message names the header so it is easy to fix. The match is a plain part of the name, so `X-Monkey` (it contains `key`) also needs a reference; a false alarm costs one `${env:NAME}`, a miss would store a secret.

#### Scenario: A literal key in a header is refused

- **WHEN** a provider is saved with the custom header `X-Api-Key` set to `abc123`
- **THEN** the save is refused with a message naming `X-Api-Key` and nothing is stored

#### Scenario: A reference is accepted

- **WHEN** a provider is saved with the custom header `X-Api-Key` set to `${env:HOME_API_KEY}`
- **THEN** the provider is saved and the header holds the text `${env:HOME_API_KEY}`

#### Scenario: A harmless header keeps its literal value

- **WHEN** a provider is saved with the custom header `X-Team` set to `translation`
- **THEN** the provider is saved with that literal value

#### Scenario: The match ignores case and finds a part of the name

- **WHEN** a provider is saved with the custom header `x-session-TOKEN` set to `t-1`, and another with `X-Monkey` set to `banana`
- **THEN** both saves are refused, one naming `x-session-TOKEN` and the other naming `X-Monkey`

### Requirement: Remove a project's saved work and nothing else

WHEN a person removes a project, the system SHALL delete that project's stored data — its brief, glossary, segment decisions with their proofread verdicts, translation memory, the stored prompt frames and run — and SHALL NOT delete the book file, any exported file, or any other project of the same book.

**Source**: `design.md#d9--stored-shapes-that-change`, `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`. In plain words: Remove forgets the translation inside BookLoom; it never reaches out to files the person owns. A second translation of the same book is a different project and stays. A project holds one glossary and no chapter summaries any more, so neither a second term list nor a summary is named among what is removed.

#### Scenario: Removing one of two translations of a book

- **WHEN** the book `earth-gravity.epub` has the projects `Earth Gravity · EN → UK` and `Earth Gravity · EN → DE`, and the first is removed
- **THEN** its decisions, brief and glossary are gone and `Earth Gravity · EN → DE` is unchanged
- **AND** the book file `earth-gravity.epub` and a previously exported `earth-gravity.uk.epub` are untouched

#### Scenario: The database file gives back the removed project's space

- **WHEN** the only project, whose glossary takes most of a 3 MB `bookloom.db`, is removed
- **THEN** the file is rewritten without the freed pages (`VACUUM`, then the WAL is checkpointed), so the Storage tab's size falls to under a quarter; a rewrite another reader blocks only leaves the space, with one WARN

#### Scenario: Verdicts and remembered passages go with the project

- **WHEN** the project `Earth Gravity · EN → UK` holds 3 proofread verdicts and 120 remembered passages and is removed
- **THEN** none of them remains, and the projects of other books keep theirs

### Requirement: Delete the stored book with its last project

WHEN the last project of a book is removed, the system SHALL also delete the stored book (its metadata and file location), and SHALL leave the book file on disk untouched.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md` (Persistence), ADR-0043. In plain words: a stored book with no project would be an invisible leftover; the next import of the same file stores it again.

#### Scenario: The last project of a book takes the stored book with it

- **WHEN** `Earth Gravity · EN → UK` is the only project of `earth-gravity.epub` and it is removed
- **THEN** no stored book for `earth-gravity.epub` remains, Projects no longer shows the book, and `earth-gravity.epub` is still on disk

#### Scenario: A book with another project keeps its stored row

- **WHEN** `Earth Gravity · EN → UK` is removed while `Earth Gravity · EN → DE` remains
- **THEN** the stored book stays and Projects still shows it with one translation

### Requirement: Store a book once and reuse it by its content

The system SHALL store a book's metadata and the location of its file once, under the hash of its content, and SHALL let every project of that content use it; the book's bytes SHALL NOT be copied into the database, and the file SHALL be read again when a project opens.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md` (Persistence), ADR-0043. In plain words: translating the same book into a second language must not copy the book again, and the same bytes under a new file name are still the same book.

#### Scenario: A second language reuses the stored book

- **WHEN** `earth-gravity.epub` is translated into Ukrainian and then into German
- **THEN** one book is stored, holding its metadata and the location of `earth-gravity.epub`, and two projects refer to it
- **AND** the database holds no copy of the book's bytes

#### Scenario: The file is read again when a project opens

- **WHEN** a project of `earth-gravity.epub` is opened after a restart
- **THEN** the book is read again from its stored location and its content hash is checked against the stored one

#### Scenario: The same bytes under another file name are the same book

- **WHEN** a copy of `earth-gravity.epub` named `earth-gravity-copy.epub`, with identical bytes, is imported
- **THEN** it matches the stored book by its content hash, no second book is stored, and Projects shows its translations under the one book

### Requirement: Accept a found book only when its content matches

WHEN the person chooses a file with Find the book… for a project whose book file is missing, the system SHALL accept it only when its content hash equals the stored one, and SHALL then store the new location for the book, so that every project of that book opens from it; IF the content differs, THEN it SHALL store nothing and say the file is a different book.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md` (Persistence), `docs/README.md#retired-specification-ids`. In plain words: a moved book can be found again without importing it anew, but another book, or another edition, can never be attached to a translation by mistake.

#### Scenario: Find the book updates the one location

- **WHEN** `earth-gravity.epub` was moved to `~/Books/earth-gravity.epub` and the person chooses that file with Find the book…
- **THEN** the stored location becomes `~/Books/earth-gravity.epub` and both projects of that book open from it

#### Scenario: A different file is refused

- **WHEN** the person chooses `other-book.epub`, whose content hash differs, with Find the book…
- **THEN** the stored location is unchanged and the person is told the file is a different book

### Requirement: Keep project names unique within one book, ignoring letter case

The system SHALL refuse a project name that equals the name of another project of the same book when letter case is ignored, Cyrillic letters folded like Latin ones, and SHALL report the duplicate instead of saving it; projects of different books MAY carry the same name.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D10", decision 9 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: Projects groups translations by book, so two translations of one book that differ only by capitals would look the same under one heading. Two different books — two editions with the same title, for example — each keep their automatic name.

#### Scenario: Two books with the same title and pair both keep the name

- **WHEN** `earth-gravity.epub` and `earth-gravity-2nd-edition.epub`, whose contents differ, are each given a project for English to Ukrainian
- **THEN** both projects are stored with the name `Earth Gravity · EN → UK`

#### Scenario: A Cyrillic name differing only by case is refused in one book

- **WHEN** a project of `earth-gravity.epub` is named `Земля` and another project of the same book is renamed `земля`
- **THEN** the rename is refused as a duplicate name and `Земля` is unchanged

#### Scenario: A Latin name differing only by case is refused in one book

- **WHEN** a project of `earth-gravity.epub` is named `Earth Gravity · 26b` and another project of the same book is created as `EARTH GRAVITY · 26B`
- **THEN** the creation is reported as a duplicate name and nothing is stored

### Requirement: Keep the database in the per-user data folder under a single running instance

The system SHALL keep the database in the per-user data folder, and WHILE one BookLoom is running, a second launch SHALL show the dialog "BookLoom is already running" and exit without opening the database.

**Source**: FR-PERSIST-03, FR-PERSIST-04, FR-PERSIST-06, `docs/README.md#retired-specification-ids`. In plain words: the saved work belongs to the person, in the place their operating system gives to applications, and two windows writing to one file would corrupt it, so a second launch is turned away with one plain sentence.

#### Scenario: The database is in the data folder

- **WHEN** the application runs on macOS for the user `ok`
- **THEN** the database is `~/Library/Application Support/BookLoom/bookloom.db` and nothing is written beside the book
- **AND** a development run uses `~/Library/Application Support/BookLoom-Dev/bookloom.db` instead

#### Scenario: A second launch is refused

- **WHEN** BookLoom is running and a second BookLoom is started
- **THEN** the second one shows the dialog "BookLoom is already running", and exits after it is closed without opening the database

### Requirement: Make a backup copy on request

WHEN a person chooses Make a backup… and a destination, the system SHALL write a copy of the stored work to that destination, SHALL leave the stored work unchanged and writable, and SHALL NOT replace a file that already exists.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a person can keep a safe copy before an experiment or a computer change. The copy is made only when they ask, and it contains no key because none is stored.

#### Scenario: A backup is written

- **WHEN** Make a backup… is chosen with the destination `~/Backups/bookloom-2026-10-20.db`
- **THEN** that file exists and, when the database held 3 projects, opens with exactly those 3 projects

#### Scenario: A backup never overwrites

- **WHEN** Make a backup… is chosen with the destination of a file that already exists, or of a folder that does not exist
- **THEN** nothing is written, the existing file is untouched, and the error has the code `validation`

#### Scenario: A cancelled backup writes nothing

- **WHEN** the destination dialog of Make a backup… is cancelled
- **THEN** no file is written and nothing is reported as an error

### Requirement: Delete all data on request

WHEN a person confirms Delete all data…, the system SHALL first stop a translation that is running or paused and wait for it to end, SHALL then delete the database file and its `-wal` and `-shm` files and nothing else, and SHALL restart BookLoom on a fresh database with the first-launch defaults and look. The chosen book files, the exported files and the logs SHALL NOT be touched.

**Source**: owner request (finalize 9 final QA), `docs/README.md#retired-specification-ids`. In plain words: a person can start over from nothing without hunting for files. The run is stopped first because it writes to the file until it ends.

#### Scenario: All data is deleted and BookLoom starts fresh

- **WHEN** Delete all data… is confirmed while a translation is paused and 3 projects are stored
- **THEN** the translation has ended before any file is deleted, `bookloom.db`, `bookloom.db-wal` and `bookloom.db-shm` are gone, the logs folder is still there, and the restarted BookLoom lists no project and no provider and runs the first-launch look once

### Requirement: Keep the data whole when it cannot be deleted

IF a database file cannot be deleted by Delete all data… (the folder is read-only, another program holds the file), THEN the system SHALL keep the stored work whole and usable, SHALL NOT restart, and SHALL show one message that names the data folder.

**Source**: owner request (finalize 9 final QA), `docs/README.md#retired-specification-ids`. In plain words: a delete that cannot finish never leaves half a database behind and never fails silently.

#### Scenario: A read-only data folder keeps the data

- **WHEN** Delete all data… is confirmed and the data folder cannot be written to
- **THEN** `bookloom.db` is still there with its projects, BookLoom does not restart, and one message titled "Data not deleted" names the data folder

### Requirement: Keep nothing on disk from the command line

WHEN a book is translated from the command line, the system SHALL keep its working state in memory only, and SHALL NOT create, read or change the database.

**Source**: ADR-0043, `docs/README.md#retired-specification-ids`. In plain words: scripted and evaluation runs must never fill the person's Projects list or depend on what the window stored, so the command line starts clean every time.

#### Scenario: A command-line run leaves the Projects list unchanged

- **WHEN** the command line translates `fixture.md` while the window's database lists 3 projects
- **THEN** after it ends the database still lists exactly those 3 projects and was not opened by the run

### Requirement: Never freeze the window on storage work

The system SHALL run every database read and write away from the thread that draws the window, so that the screen stays responsive while storage work is in progress.

**Source**: ADR-0043, `docs/README.md#retired-specification-ids`. In plain words: saving after every chunk must not make the buttons and the scrolling stall, or a long book would feel broken.

#### Scenario: The window responds during a slow write

- **WHEN** a chunk's decisions take 800 ms to write
- **THEN** a click on Pause during those 800 ms is handled without waiting for the write

### Requirement: Store each distinct fixed part of a run's prompts once per project

WHEN a run sends model calls, the system SHALL store each distinct fixed part of its prompts (the parts that stay the same across the run's calls) once per project, and store with each segment a key to the fixed part its call used and only the sections that differed for its call.

**Source**: `design.md#d12--what-a-translate-request-carries`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`, `design.md#d26--the-book-brief-has-no-language-specific-rows`. In plain words: the writing rules, the style sheet and the examples are the same in every call of a run, so keeping them with every segment would copy them thousands of times; they can change between runs (a brief edit, another model), so a project may hold several fixed parts, and each segment points at the one its call used. The desk's "What the model saw" joins that fixed part and the segment's own sections back together. No chapter summary is sent, so a segment's record names none; the example of a brief change is the register, because the brief no longer holds a quotation-mark choice.

#### Scenario: Two segments share one stored frame

- **WHEN** a run drafts `ch1 · p01` and `ch1 · p02` with the same writing rules and style sheet
- **THEN** the project holds one stored copy of those rules and style sheet, and each segment's record holds the key to it and its own window sections

#### Scenario: What the model saw is complete after a restart

- **WHEN** the application is restarted and the person opens "What the model saw" for `ch1 · p02`
- **THEN** it shows the stored frame together with that segment's own sections

#### Scenario: A stored call record holds no chapter-summary key

- **WHEN** a call is made after three chapters were finished
- **THEN** its stored record holds the key to its fixed part and its own sections, and no chapter-summary key, because no chapter summary exists

#### Scenario: A brief changed between two runs gives two frames

- **WHEN** the first run drafts `ch1 · p01` with the register `Neutral`, the person changes the brief's register to `Casual`, and a second run drafts `ch9 · p01`
- **THEN** the project holds two stored frames; "What the model saw" for `ch1 · p01` shows the first and for `ch9 · p01` the second

### Requirement: Store a proofread verdict with each segment the stage read

WHEN the Proofread stage decides a segment, the system SHALL store with the segment a proofread verdict holding the window's fingerprint, the verdict (kept, proposed, rejected or unchanged), the reason and, for a kept rewrite, the text it replaced and the status the segment had before it.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d26--stored-shapes-and-database-resets`, `docs/README.md#retired-specification-ids`. In plain words: the verdict is the stage's receipt for a segment it read (a proofread mark, by contrast, is the note that a segment still has to be read). It lets a restart skip work already done, lets the desk show what changed and why, and lets Undo proofread put the earlier text and status back.

#### Scenario: A kept rewrite stores the text it replaced

- **WHEN** the Proofread stage keeps `Тарн прийде завтра.` in place of `Тарн прийшов завтра.` on an ACCEPTED segment and the application is restarted
- **THEN** the segment holds the text `Тарн прийде завтра.`, the verdict kept, the reason, the fingerprint, `Тарн прийшов завтра.` as the text it replaced and ACCEPTED as the status before

#### Scenario: An unchanged verdict stores no earlier text

- **WHEN** the model answers unchanged for a segment
- **THEN** its verdict holds unchanged and no replaced text

#### Scenario: Removing the project removes the verdicts

- **WHEN** the project is removed
- **THEN** no proofread verdict of it remains

### Requirement: Keep the per-model overrides, probe verdicts and measured seconds on the model's settings

The system SHALL keep, on each model's stored settings, the person's thinking and sampling overrides for that model, what the checks of that model found (whether the thinking switch works, whether structured answers are honoured, which output cap field is used), the seconds measured for each kind of call, and each setting the model refused together with the kind of call it refused it for.

**Source**: `design.md#d9--stored-shapes-that-change`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`. In plain words: what the person chose for a model, and what BookLoom learnt about it by testing, belongs to that model and is still there after a restart, so a model is not tested again for the same fact. The example of a call kind is a proofread call, because chapter-summary calls are gone.

#### Scenario: An override survives a restart

- **WHEN** the person sets thinking to "Always" for `qwen2.5:1.5b` and the application is closed and opened again
- **THEN** Settings › Models shows "Always" for `qwen2.5:1.5b`

#### Scenario: A refusal remembers its call kind

- **WHEN** `gpt-oss:20b` refused `temperature` for the proofread call and the application is restarted
- **THEN** the stored settings of `gpt-oss:20b` still hold `temperature` refused for the proofread call, and a draft call still sends it

#### Scenario: Probe verdicts survive a restart

- **WHEN** the inference test found that `qwen2.5:1.5b` ignores a structured-answer request, and the application is restarted
- **THEN** the stored settings still say structured answers are ignored, and the verdict names the test as its source

#### Scenario: Measured seconds survive a restart

- **WHEN** a run measured 3.2 seconds per draft call and 6.1 per proofread call for `gemma4:e4b`
- **THEN** after a restart the next estimate uses those figures for each kind of call

### Requirement: Never store what a server says about a model

The system SHALL NOT store facts read from a server about a model (its context length, its capabilities, its size, its loaded state, its file name); it SHALL read them again at each check.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d20--model-profiles-resolution-reasoning-sampling-message-shaping`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d26--stored-shapes-and-database-resets`, `docs/README.md#retired-specification-ids`. In plain words: a server's answer can be wrong tomorrow, since the person may reload the model with a larger window or swap the file under the same name; keeping yesterday's answer would hide that, so only what the person chose and what BookLoom's own tests found is kept.

#### Scenario: A reloaded model shows its new window

- **WHEN** `gemma4:e4b` was reported by Ollama with a 4096-token window, the application is restarted, and the model is then reloaded with 16384
- **THEN** the next check shows 16384 and the stored settings never held 4096

#### Scenario: The database holds no server answer

- **WHEN** a provider's models have been listed and their details read
- **THEN** the database holds no row with those details

### Requirement: Keep no setting or record for a behaviour that is gone

The system SHALL keep no global Thinking or Sampling setting, no last-check setting, no per-segment count of repair rounds, no rolling summary, no chapter summary, no chapter-summaries switch, no story shape, no apostrophe, quotation-mark, address or hard-g choice of a brief, no list of recurring terms, no mark that a gender rule was tried on a glossary entry and no answer to a question about a name's meaning, and SHALL read none of them if an older file still held them.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`, `design.md#d26--the-book-brief-has-no-language-specific-rows`, `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d9--stored-shapes-that-change`. In plain words: the per-model profile and overrides replace the global switches; the export no longer runs a last check; there is one repair, so a count of rounds says nothing; the rolling summary and the chapter summaries that replaced it are both gone, with their switch and the story shape; the Book Brief's language-specific choices are gone; and the recurring-term list, the gender marks of the removed rules and the answers to the removed Start questions are gone with the behaviour they served. Nothing stores them, and the database an older build made is set aside rather than read.

#### Scenario: Generation stores no thinking or sampling

- **WHEN** the person changes every control on Settings › Generation and the application is restarted
- **THEN** the settings table holds no thinking and no sampling entry

#### Scenario: No last-check entry

- **WHEN** the Automation tab is saved
- **THEN** the settings table holds no last-check entry

#### Scenario: A decided segment holds no round count

- **WHEN** a segment is accepted after its one repair
- **THEN** its record says it was repaired and holds no count of rounds

#### Scenario: No rolling summary is written

- **WHEN** a run decides 200 segments
- **THEN** the project holds no rolling summary and no chapter summary

#### Scenario: No recurring-term document is written

- **WHEN** a run prepares and translates a book of 200 segments
- **THEN** the project holds a glossary document and no recurring-term document

#### Scenario: A glossary entry holds no rule mark and no meaning answer

- **WHEN** the names pass has read the character `Brightwater` and found no gender
- **THEN** the stored entry holds its kind, its meaning note `bright water` and a gender of unknown, and no field that says a gender rule was tried or how its meaning was answered

#### Scenario: An older database is set aside

- **WHEN** the application starts on a database whose stored shapes still hold recurring terms
- **THEN** the file is renamed `bookloom.db.old-<time>` and a fresh database is created

### Requirement: Store which Prepare steps a project has finished

The system SHALL store with each project whether its brief step and its names step of the Prepare stage have finished, each written in the same all-or-nothing write as that step's result — for the names step, the glossary rows it removed, changed and added and the deferrals they raise — so that after a restart a finished step is known to be finished.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`, `design.md#d9--stored-shapes-that-change`. In plain words: a run now asks the model for the brief and the names before it translates, which takes minutes. A run that is stopped and continued, or an application that is closed and opened, must not ask again for what it already has, and must ask again for a step that never finished; the mark and the result are one write so they cannot disagree. A step that failed for a reason other than the provider being away is a different case: its result write stores nothing, and the run then marks the step finished by a separate save, with the glossary as it was, so that the step is not tried again by every continue.

#### Scenario: A finished names step survives a restart

- **WHEN** a run's names step finishes with 37 glossary rows, the application is closed during the Translate stage and opened again, and the run is continued
- **THEN** the project still says the names step is finished, and the continued run makes no names call

#### Scenario: A step that never finished is not marked

- **WHEN** the application is closed while the names step waits for its twentieth call
- **THEN** after the restart the project says the names step is not finished and the glossary holds what it held before the step began

#### Scenario: The mark and the result are one write

- **WHEN** storing the names step's result fails
- **THEN** that write stores no row, no deferral and no mark

#### Scenario: A refused names write leaves nothing behind after a restart

- **WHEN** the names step's write changes 12 glossary rows, adds 25 and names one changed row the project does not hold, so the write is refused with `ErrorCode.validation`, and the database file is closed and opened again before anything else is written
- **THEN** the glossary holds exactly the rows it held before the step, no deferral of the step exists, and the project says the names step is not finished

#### Scenario: A failed names step the run went on from is finished after a restart

- **WHEN** the names step's write was refused, the run then recorded the step as failed by its own separate save of the project (the `translation-pipeline` capability's "Go on with code defaults when a Prepare step fails") and went on, and the database file is closed and opened again
- **THEN** the glossary holds exactly the rows it held before the step, and the project says the names step is finished, so a continued run makes no names call

#### Scenario: A stored names write is whole after a restart

- **WHEN** the names step's write of 12 changed rows, 25 added rows and 3 deferrals succeeds, and the database file is closed and opened again
- **THEN** the glossary holds the 37 rows, the 3 deferrals are open, and the project says the names step is finished

### Requirement: Remember the target language last used

WHEN a translation starts, the system SHALL store its target language as the last one used, in the settings table, replacing the earlier value.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `research/review-digest.md#f16--defaults-work-against-the-goal`, `design.md#d21--defaults-instead-of-questions`. In plain words: the target language was the one decision the shortest path forced on the person for every book. Most people translate into one language, so the last one used is offered for the next book; it is a preference like the theme, so it lives in the settings table.

#### Scenario: The last target is kept across a restart

- **WHEN** a translation into `uk` starts, the application is closed and opened again, and a new book is imported
- **THEN** the settings table holds `uk` as the last target language

#### Scenario: A later run replaces it

- **WHEN** a translation into `uk` starts and later one into `pl`
- **THEN** the settings table holds `pl`
