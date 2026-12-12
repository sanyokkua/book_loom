# app-shell Specification

## Purpose
The application window and everything structural inside it — the title bar, the grouped navigation, the
breadcrumb, the area the current screen occupies, and the hosts that dialogs and transient messages appear in —
together with the rules that keep the window responsive, say which mockup regions each screen must match, and
say which real control stands behind each drawn one.

The workflow screens themselves are contracted by the capability whose behaviour each one surfaces: opening a
book by `book-import`, the brief by `book-brief`, the parsed structure by `document-round-trip`, driving a run by
`translation-pipeline`, pausing and stopping it by `resume`, the finished file by `export`, and every failure
surface by `notifications`.

## Requirements

### Requirement: Present one window divided into a fixed set of regions

The application SHALL present a single window containing, in fixed positions: a title bar with the product name, a theme control and an about action; a navigation column; a toolbar with a breadcrumb and the screen's actions; a banner slot; the current screen; a work layer for progress dialogs; a layer above it for other dialogs; and transient messages. The toolbar SHALL belong to the shell, not to a screen.

**Source**: FR-UI-01, `docs/README.md#retired-specification-ids`. In plain words: the furniture never moves. A person learns once where the navigation, the actions, the banners and the messages are, and every screen after that is just the middle changing. The banner slot and the two dialog layers are named so that a banner cannot end up inside a scrolled page and a question cannot hide behind work.

#### Scenario: The window opens with its regions in place

- **WHEN** the application is launched
- **THEN** the window shows a title bar, a navigation column, a toolbar with its breadcrumb, a banner slot and a screen area
- **AND** the title bar carries the text `BookLoom`, a theme control and an about action

#### Scenario: A screen with no shell-level action leaves the area empty

- **WHEN** a screen that offers no toolbar action is shown
- **THEN** the toolbar's action area is present and holds no control
- **AND** the region itself does not collapse or move the screen area

#### Scenario: An empty banner slot takes no room

- **WHEN** no banner applies
- **THEN** the banner slot has no height and the screen area starts directly beneath the toolbar

### Requirement: Keep every part of the window reachable at its smallest size

The application SHALL NOT allow the outer window to be smaller than 960 by 640 pixels. At that size every screen SHALL fit the width of the content area (944 by 600) in English and Ukrainian and every part SHALL be reachable by vertical scrolling; the navigation column SHALL scroll vertically only. A count tile SHALL keep at least 120 pixels and show its number and caption whole, and a progress bar SHALL stay 9 pixels high.

**Source**: FR-UI-01 (L10), `docs/README.md#retired-specification-ids`. In plain words: 960 by 640 is the whole window. Nothing may be cut off sideways, what does not fit in height scrolls, and Ukrainian labels, about 26 % longer, fit as well as English.

#### Scenario: The window cannot be shrunk below the minimum

- **WHEN** the application's window is shown
- **THEN** its minimum outer width is 960 pixels and its minimum outer height is 640 pixels

#### Scenario: Every screen fits the width at the outer minimum

- **WHEN** the Translating screen is shown in a content area 944 pixels wide by 600 high, in English and then in Ukrainian
- **THEN** the content area shows no horizontal scroll bar
- **AND** scrolling to the bottom brings the last control fully into view

#### Scenario: A short window scrolls the screen instead of clipping it

- **WHEN** the Translating screen is shown in a window whose content area is 300 pixels high
- **THEN** the content area scrolls vertically
- **AND** scrolling to the bottom brings the last control fully into view

#### Scenario: The toolbar and title bar fit in Ukrainian

- **WHEN** Translating is shown in Ukrainian at 960 by 640 with the translation paused
- **THEN** the toolbar's three actions and the title bar's items are shown whole or give way by priority, with none overlapping

#### Scenario: A short window scrolls the navigation column

- **WHEN** the window is 640 pixels high and the navigation column is taller
- **THEN** the title bar is fully visible and the column scrolls so that the Settings entry can be reached

#### Scenario: Count tiles keep their captions at the minimum width

- **WHEN** Translating is shown in a content area 944 pixels wide with 768 translated, 41 fixed automatically, 3 to review and 428 left
- **THEN** each of the four tiles is at least 120 pixels wide and its caption and number are shown without an ellipsis

#### Scenario: The progress bar is never squeezed away

- **WHEN** Translating is shown in a window shorter than the screen's own height, at 42 %
- **THEN** the progress bar is 9 pixels high and its filled part has a positive width

### Requirement: Report the build version in the window and in the log

The application SHALL offer an about action that names the product, its licence and the build version, and that
version SHALL read `dev` in any build that carries no injected release version.

WHEN the application starts, it SHALL write the same version to the log exactly once.

**Source:** FR-UI-09, DD-50, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: when somebody reports a bug, the first question is which build they were running, and there are
exactly two places that answer can come from — the dialog they can read to you, and the log file they can send
you. Both have to say the same thing, and the log has to say it once rather than on every screen change.

#### Scenario: The about action reports the build

- **WHEN** the about action is used
- **THEN** a dialog names the product, its licence, and the build version, which is `dev` in a build that carries
  no injected version

#### Scenario: The version is logged once at startup

- **WHEN** the application starts and reaches its first shown window
- **THEN** exactly one log line at INFO carries the build version `dev`
- **AND** no further line repeats it while screens are changed

### Requirement: Group the navigation and number the workflow

The navigation column SHALL present its entries in two named groups — the workflow and the application — with each heading in capital letters. The workflow group SHALL list Projects with no number, then five numbered steps: Import, Book Brief, Names & style, Translating and Export. It SHALL list no review step, because review is a dialog, and no entry SHALL be inert. Exactly one entry SHALL be marked current, following the screen shown.

**Source**: FR-UI-01, `docs/README.md#retired-specification-ids`. In plain words: the numbers tell a first-time user that this is a sequence with an end, and the one highlighted entry agrees with the screen. The structure is part of Import and review is a dialog, so there are five steps.

#### Scenario: The navigation has exactly two groups

- **WHEN** the navigation column is read
- **THEN** it carries exactly two group headings, `WORKFLOW` and `APPLICATION`, in that order
- **AND** the application group lists Settings alone

#### Scenario: The workflow entries are numbered in order

- **WHEN** the navigation column is read
- **THEN** the workflow group lists Projects with no number, then entries numbered 1 to 5 for Import, Book Brief, Names & style, Translating and Export
- **AND** no entry names a review queue

#### Scenario: Completed steps carry a done mark

- **WHEN** `earth-gravity.epub` is open, the person has continued from the Book Brief, and a translation has started
- **THEN** Import, Book Brief and Names & style show ✓ in place of their numbers, and Translating and Export show 4 and 5

#### Scenario: Projects can be opened

- **WHEN** the Projects entry is activated while the Book Brief is shown
- **THEN** the Projects screen is shown and its entry is marked current

#### Scenario: The current entry follows the screen

- **WHEN** Translating is shown
- **THEN** its entry is the only one marked current and the toolbar's breadcrumb reads `Workflow / Translating · step 4 of 5`

### Requirement: Use the control each drawn widget stands for

WHERE the reference rendering draws a widget for which the control-mapping table of the retired specification (`docs/README.md#retired-specification-ids`) names a real control, the screen SHALL be built from that control rather than from an approximation of it.

**Source**: FR-UI-03, `docs/README.md#retired-specification-ids`. In plain words: a segmented picker built as three radio buttons works, but makes the application read as a different program from the one designed.

#### Scenario: A quality dial is a segmented picker, not three buttons

- **WHEN** the Book Brief's quality choice is rendered
- **THEN** it is a segmented picker carrying the three choices as one control

#### Scenario: An auxiliary-text choice is a toggle switch

- **WHEN** the Book Brief's auxiliary-text choices are rendered
- **THEN** each is a toggle switch, not a checkbox

#### Scenario: An unavailable settings area uses its real control

- **WHEN** a settings area has nothing to show yet, such as Models before any AI model exists
- **THEN** it is still a tab of the same tab control as the Providers area, as are Generation, Appearance, Automation and Storage & logs

### Requirement: Match the reference rendering

The application SHALL render every screen it shows with the arrangement of parts and the roles that `modules/ui/src/test/mockup/ui-mockup.html` draws for that screen, in both the light and the dark block, except for the mockup's own aids: its "Mockup reference" pages, preview bars, mockup-only buttons, requirement badges, sample figures and table-resize glyph. A transient message SHALL NOT carry the name of the requirement it shows.

**Source**: FR-UI-04, DD-28, `docs/architecture/decisions.md#design-decisions-dd`, `docs/README.md#retired-specification-ids`. In plain words: the mockup settles how things look, and this revision describes the application as built, so the old list of departures is gone. Exact pixel placement is not part of the obligation.

#### Scenario: A screen's roles match the reference

- **WHEN** Settings is rendered under the light values
- **THEN** its card surfaces refer to the surface role, which resolves to `#ffffff`
- **AND** its separators refer to the border role, which resolves to `#ddd5c8`

#### Scenario: The export screen now carries what the reference draws

- **WHEN** the Export screen is rendered for an open project and compared with the reference
- **THEN** it carries the Save to field, the Browse action and, in the toolbar, the Export book action the reference draws

#### Scenario: A stated deviation does not fail conformance

- **WHEN** the Import screen is rendered and compared with the reference
- **THEN** the absence of the drawn preview bars and `Mockup: finish →` buttons does not fail this requirement, because it names them as mockup-only
- **AND** every other part of the screen and its roles still match

#### Scenario: Pixel placement is not asserted

- **WHEN** a screen is rendered on a machine whose font rendering differs from the reference
- **THEN** it still satisfies this requirement, provided its parts and their roles match

### Requirement: Never make a person wait on the window

The application SHALL perform opening a book, checking a provider, listing a provider's models, translating and
exporting away from the thread that draws the window, and SHALL deliver every result back to the window through a
single point that is safe to call from that other work.

No call the application makes to a port SHALL be made on the thread that draws the window, except a running
job's own pause, resume and cancel requests and the registration of its progress listener, which only set a flag
or a list entry under a short lock and never wait on the job.

**Source:** FR-UI-02, `docs/README.md#retired-specification-ids`. In plain words: a book takes hours to translate. If any of that ran where the window is drawn, the window would
be a grey rectangle the operating system offers to force-quit. The obligation is stated as "which thread called
the port" rather than "the window kept redrawing" because the first is something a test can read off the call
itself, and the second is something no test can honestly observe.

#### Scenario: Opening a book does not call the port on the drawing thread

- **WHEN** a book is opened from the import screen
- **THEN** the thread on which the document port is called is not the thread that draws the window

#### Scenario: Checking a provider does not call the port on the drawing thread

- **WHEN** the selected provider is checked from the settings screen
- **THEN** the thread on which the verification port is called is not the thread that draws the window

#### Scenario: Every result arrives through one delivery point

- **WHEN** a run publishes progress from the thread it runs on
- **THEN** the window's properties are updated on the thread that draws the window, through the one delivery
  point, and not by the publishing thread itself

### Requirement: Report an action that has not answered yet

WHILE an action the person started is running in the background and has not yet returned, the screen SHALL report that it is in progress and SHALL make the control that started it unavailable until it answers. Model work SHALL be reported in the progress dialog; opening a book SHALL be reported by a "Reading…" bar with Cancel on the Import screen. WHEN the action answers, the control SHALL be available again.

**Source**: FR-UI-02, `docs/README.md#retired-specification-ids`. In plain words: model work shows its steps in the progress dialog, and a book being read says which chapter it is on. The control is unavailable meanwhile so that it is not pressed four more times.

#### Scenario: Checking a provider reports itself while it runs

- **WHEN** the check is started on the selected provider and has not yet answered
- **THEN** the test's dialog shows it in progress and the button that started it is unavailable

#### Scenario: A finished action releases its control

- **WHEN** the verification answers with a first finding that the program cannot be reached
- **THEN** the dialog stops showing progress, the first finding is shown as a failure, and the control is available again

#### Scenario: Opening a book reports itself while it runs

- **WHEN** `earth-gravity.epub` is being read
- **THEN** the Import verdict reads `Reading…` with a bar `chapter 3 of 5` and a Cancel, and neither the file chooser nor the drop target accepts a second book

#### Scenario: A short job uses the progress dialog

- **WHEN** `Fill in from the book` is used
- **THEN** the progress dialog opens with its steps, and no separate busy card exists

### Requirement: Show the run in the title bar while one exists

WHILE no project is open, the title bar SHALL show only the product name, the theme control and the about action. WHILE a project is open, it SHALL show, left to right: the project's name, the run state's text, the stage chip while a run is running or paused, the quality and review mode, elapsed time and speed while translating, the AI-model chip, the activity chip of hidden work, and one run control, Pause or Resume, doing exactly what the toolbar's does.

**Source**: FR-UI-01, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d2--the-runs-three-stages-and-the-quality-dial`, `docs/README.md#retired-specification-ids`. In plain words: a book takes hours and a person spends most of that time on other screens. The title bar keeps the project, its run and the stage the run is in in sight from anywhere.

#### Scenario: No run, no run status

- **WHEN** the application has just been launched and no project is open
- **THEN** the title bar shows `BookLoom`, the theme control and the about action, and nothing else

#### Scenario: A running run is shown with Pause

- **WHEN** `Earth Gravity · EN → UK` translates at 51 % with about 1 h 10 min left, after 1 h 02 m, at 9.4 tok/s, in a window 1440 pixels wide
- **THEN** the title bar shows, from left to right, `Earth Gravity · EN → UK`, `51 % done · about 1 h 10 min left`, the stage chip `Translate`, `Balanced · Unattended`, `1h 02m`, `9.4 tok/s`, the chip `Model answering` and `Pause`
- **AND** the tooltip of the speed reads "how fast the model writes", and `Resume` is not shown

#### Scenario: The stage chip follows the run

- **WHEN** a Balanced run moves from drafting to proofreading marked windows
- **THEN** the stage chip changes from `Translate` to `Proofread`

#### Scenario: Preparation has its own chip

- **WHEN** a run has started and is preparing the book
- **THEN** the stage chip reads `Prepare`

#### Scenario: Max names the proofread round

- **WHEN** a Max run is reading the whole book a second time
- **THEN** the stage chip reads `Proofread · round 2 of 2: whole book`

#### Scenario: A paused run is shown with Resume

- **WHEN** the translation is paused at 51 %
- **THEN** the title bar shows `Paused at 51 %`, a grey `Model idle` chip and `Resume`, and `Pause` is not shown

#### Scenario: A provider failure is named in the title bar

- **WHEN** the translation is paused because Ollama stopped answering
- **THEN** the title bar shows the red chip `Cannot reach Ollama` and `Resume` or, while BookLoom still retries, `Pause`

#### Scenario: A finished run offers no run control

- **WHEN** every segment has been decided
- **THEN** the title bar shows `Finished` and neither `Pause` nor `Resume`

#### Scenario: A failed run offers no run control

- **WHEN** the translation ends on an unexpected error at 51 %
- **THEN** the title bar shows `Did not finish` and a red `Error` chip, and neither `Pause` nor `Resume`

#### Scenario: Pausing from another screen

- **WHEN** Settings is shown, the translation runs at 42 %, and the title bar's `Pause` is used
- **THEN** the translation pauses at 42 %, the title bar shows `Paused at 42 %` and `Resume`, and Translating, when opened, shows it paused

#### Scenario: The control waits for a pause to take effect

- **WHEN** `Pause` has been used and segments 5–8 are still in flight
- **THEN** the title bar reads `Pausing…` and its run control is shown unavailable

#### Scenario: Each run state has its own text

- **WHEN** a translation is running, paused, stopped, waiting for the AI model, finished or failed, at 51 %
- **THEN** the state text reads `51 % done`, `Paused at 51 %`, `Stopped at 51 %`, `Waiting for Ollama`, `Finished` and `Did not finish` respectively

#### Scenario: The run control follows the state

- **WHEN** the translation is running, or paused, or stopped, or finished or failed
- **THEN** the run control is `Pause`, or `Resume`, or `Continue translation`, or absent respectively, and `Pause` and `Resume` are never shown together

#### Scenario: Both controls show the same state

- **WHEN** the title bar's run control is used
- **THEN** the application does what the toolbar's `Pause` or `Resume` does, and both show the same state

#### Scenario: Hidden work shows its chip

- **WHEN** the names pass is hidden at 53 %
- **THEN** the title bar shows the chip `Names · 53 % · open`

#### Scenario: No stage chip once the run has ended

- **WHEN** the run of the open project completes or fails
- **THEN** the title bar shows no stage chip, and the state text reads `Finished` or `Did not finish`

### Requirement: Search any fixed list by typing

WHERE a choice box offers a fixed list of values the application SHALL narrow the entries shown to those whose displayed name contains the typed text anywhere, ignoring letter case and accents. IF the person leaves the box without picking an entry, THEN a choice that accepts free text, as genre does, SHALL keep the typed text, and a choice that accepts only listed values, as a language does, SHALL keep the value the box held before typing began.

**Source**: FR-BRIEF-01, FR-UI-03, `docs/README.md#retired-specification-ids`. In plain words: the language list has 34 entries and the genre list about 40, and scrolling through them is slow; typing three letters is not. Matching anywhere and ignoring accents means `bokmal` finds Norwegian Bokmål and `fran` finds French without the person guessing how a name begins. Genre is the one list that also takes something the list does not hold, so a typed genre is kept; a language cannot be invented, so an unfinished search leaves the previous one in place.

#### Scenario: Typing narrows the languages

- **WHEN** `ukr` is typed into the target-language box
- **THEN** the entries shown are narrowed to `Ukrainian`

#### Scenario: A match anywhere in the name

- **WHEN** `fran` is typed into the target-language box
- **THEN** `French` is among the entries shown

#### Scenario: Accents and case are ignored

- **WHEN** `BOKMAL` is typed into the target-language box
- **THEN** `Norwegian Bokmål` is among the entries shown

#### Scenario: A typed genre is kept

- **WHEN** `solarpunk novella` is typed into the genre box and the box is left without picking an entry
- **THEN** the genre is `solarpunk novella`

#### Scenario: An unfinished language search changes nothing

- **WHEN** the target language is `Ukrainian`, `xyz` is typed into its box, and the box is left without picking an entry
- **THEN** the target language is still `Ukrainian`

### Requirement: Close each workflow step with a Back and a forward action

The application SHALL hold each workflow screen's main and run actions in the toolbar, the one action bar, always visible, as the README's layout rule L2 lists them per screen. WHILE the content is compact, Back SHALL read "‹ Back" with the full label as its tooltip.

**Source**: FR-UI-01, FR-UI-04 (L2), `docs/README.md#retired-specification-ids`. In plain words: the same buttons in the same place on every step, where they cannot scroll out of sight, make the numbered workflow feel like one path. They used to sit at the foot of each page, which could be below the fold.

#### Scenario: The import screen's footer

- **WHEN** a book is open on Import
- **THEN** the toolbar holds Continue, which shows the Book Brief

#### Scenario: Cancel clears the import screen

- **WHEN** `earth-gravity.epub` is being read on Import and Cancel on the `Reading…` bar is used
- **THEN** the Import screen shows its empty drop area and no detected book

#### Scenario: A refused book offers only another file

- **WHEN** `Purchased_Novel.epub` is refused as DRM-protected on Import
- **THEN** the verdict offers `Choose another file…` and the toolbar holds no Continue

#### Scenario: The brief's footer

- **WHEN** the Book Brief is shown
- **THEN** the toolbar holds Back to Import and Continue to Names & style

#### Scenario: The brief's footer names its targets

- **WHEN** the Book Brief is shown
- **THEN** Back leads to Import and Continue leads to Names & style

#### Scenario: Names and style's footer

- **WHEN** Names & style is shown
- **THEN** the toolbar holds Back to the Book Brief and `Start translation`, or `Go to Translating` while a run can be continued

#### Scenario: The translating screen's footer

- **WHEN** Translating is shown with the translation running, and then paused
- **THEN** the toolbar holds `Back`, `Pause`, `Stop` and `Review (6)`, and then `Back`, `Resume`, `Stop` and `Review (6)`

#### Scenario: The last step cannot go forward

- **WHEN** Export is shown
- **THEN** the toolbar holds `Back`, which shows Translating, and `⬇ Export book`, and no forward step exists

#### Scenario: Export's toolbar after writing

- **WHEN** the file has been written
- **THEN** the toolbar also holds `Open folder` and `Open book`

#### Scenario: Projects offers a new translation

- **WHEN** Projects is shown
- **THEN** the toolbar holds `+ New translation`

#### Scenario: Back is shortened when compact

- **WHEN** Names & style is shown in a content area 944 pixels wide
- **THEN** the button reads `‹ Back` and its tooltip reads `Back to Book Brief`

### Requirement: Show the chosen provider and model in the navigation footer

The navigation column SHALL end with a footer line naming the AI program and the chosen model, separated by " · ", with the tooltip "the one network destination". Its dot and text SHALL follow the same source as the AI-model chip in the title bar: red `No AI model found` when no AI program is selected or the first-launch look found none, red `No AI model chosen` when a program is selected but no model is chosen, and for example `Ollama · Cannot reach Ollama` when it does not answer.

**Source**: FR-UI-01, FR-MODEL-01, `docs/README.md#retired-specification-ids`. In plain words: the navigation is visible from every screen, so a person sees which program a translation uses and whether it answers. Footer and chip are one fact shown twice.

#### Scenario: The footer names the chosen provider and model

- **WHEN** Ollama is selected and `gemma4:26b` is chosen
- **THEN** the navigation footer reads `Ollama · gemma4:26b`

#### Scenario: No model chosen shows the empty state

- **WHEN** no AI program is selected and no AI model is chosen
- **THEN** the footer reads `No AI model found` in the error colour

#### Scenario: A program without a chosen model says the choice is missing

- **WHEN** Ollama is selected and no AI model is chosen, for example after Use this one on a provider whose model was not chosen yet
- **THEN** the footer reads `No AI model chosen` in the error colour, not `No AI model found`

#### Scenario: An unreachable program

- **WHEN** Ollama stops answering
- **THEN** the footer reads `Ollama · Cannot reach Ollama` and the title bar's chip reads `Cannot reach Ollama`

#### Scenario: Choosing a model updates the footer

- **WHEN** the footer reads `No AI model found` and `qwen3:8b` is then chosen
- **THEN** the footer reads `Ollama · qwen3:8b`

### Requirement: Let the person find and share the diagnostic log from About

The About dialog SHALL say whether the detailed diagnostic log is written in this launch, that the detailed log contains text from the book and stays on this computer unless the person shares it, and SHALL name the log folder. It SHALL offer `Open log folder`, `Copy log path` and `Save diagnostic bundle…`, which SHALL write only to the file the person picks and SHALL NOT send it anywhere.

**Source**: NFR-PRIV-04, `docs/README.md#retired-specification-ids`. In plain words: a person asked for "the log" should not need to know where an operating system keeps logs. About is the one place that says what the log holds, and it hands the log over as one file the person attaches themselves.

#### Scenario: About in an installed app without the detailed log

- **WHEN** About is opened in an installed application started without `BOOKLOOM_TRACE_FILE`
- **THEN** it reads `Detailed log: off.` and names `BOOKLOOM_TRACE_FILE=1`
- **AND** it names the log folder and says the detailed log contains text from the book

#### Scenario: Saving a diagnostic bundle

- **WHEN** the person presses `Save diagnostic bundle…` and picks `report.zip`
- **THEN** `report.zip` holds `bookloom-trace.log`, its archives and `session.json`
- **AND** the message `Diagnostic bundle saved: report.zip` is shown

#### Scenario: The folder and path actions

- **WHEN** `Open log folder` and `Copy log path` are used
- **THEN** the folder opens in the file manager and its path is on the clipboard

#### Scenario: The bundle is written off the interface thread

- **WHEN** `Save diagnostic bundle…` asks where to save and the person picks a file
- **THEN** it is written off the interface thread as one ZIP of the detailed log's files (the ordinary log when there is no detailed log) and a `session.json` naming the build, the machine and the session facts

### Requirement: Show the quality dial and review mode in the title bar

WHILE a run exists, the title bar SHALL show the run's quality dial and review mode, joined by ` · `, between the
state text and the elapsed time (`Balanced · Unattended`), in English and Ukrainian, with a hover explanation, and SHALL
show nothing for it when the run was started with none named.

**Source**: task 15d.13, `docs/README.md#retired-specification-ids`. In plain words: from any screen a person sees how hard the run works and when it will stop to ask for them.

#### Scenario: A run with the Balanced dial and Unattended mode

- **WHEN** a run starts with the dial Balanced and the review mode Unattended
- **THEN** the title bar reads `Balanced · Unattended` next to `Progress 0%`

### Requirement: Lock the five workflow steps until a project is open

WHILE no project is open, the application SHALL show workflow steps 1 to 5 in the navigation greyed and unclickable, with a tooltip and the hint "Steps unlock when a project is open", and SHALL keep Projects and Settings available. Import SHALL then be reachable only through "+ New translation".

**Source**: `docs/README.md#retired-specification-ids`. In plain words: every step works on a project's book, so before one is open there is nothing for them to show. Greying them, with the reason, is clearer than letting a person open an empty screen. The open project's name shows in the title bar.

#### Scenario: A fresh start locks the steps

- **WHEN** the application starts with no project open
- **THEN** the entries `1 Import`, `2 Book Brief`, `3 Names & style`, `4 Translating` and `5 Export` are unavailable and their tooltip reads "Steps unlock when a project is open"
- **AND** `Projects` and `Settings` can be opened

#### Scenario: Opening a project unlocks them

- **WHEN** the project `Earth Gravity · EN → UK` is opened
- **THEN** all five steps can be opened and the title bar shows `Earth Gravity · EN → UK`

### Requirement: Show every dialog inside the window, on one of two layers

The application SHALL show every dialog inside the window and open no second operating-system window except the native file choosers. Progress dialogs of model work SHALL sit on a work layer, and every question, confirmation, error, form, test and the review desk on a layer above it; a question opened during work SHALL appear above the progress dialog, which keeps its state.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a separate window for the model's calls got lost behind the main one. Two layers let a question such as "Cancel the export?" appear over the work it is about without losing where that work had got to.

#### Scenario: A question opens above running work

- **WHEN** the export's progress dialog is showing and its `Cancel` button is used
- **THEN** the dialog `Cancel the export?` with the line `No file is written.` appears above it, and the progress dialog underneath keeps its steps and figures

#### Scenario: No second window

- **WHEN** the model calls of a translation are inspected
- **THEN** they are shown inside the progress dialog and no `Model calls` window exists

### Requirement: Give every dialog one of three sizes with a fixed header and footer

The application SHALL size each dialog as a confirmation (480 pixels wide), a form or result (720 pixels wide) or a large dialog (the smaller of 1180 pixels and 92 % of the window wide, and the smaller of 820 pixels and 90 % high), SHALL fix the header and the footer, and SHALL scroll only the body. A large dialog's height SHALL not change with its content.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: the footer's buttons must be where the hand expects them, whether the body holds three lines or three hundred. The order of the footer's buttons and the rest of the dialog's look are the README's.

#### Scenario: A confirmation is narrow

- **WHEN** `Stop translating?` is shown in a window 1280 pixels wide
- **THEN** the dialog is 480 pixels wide

#### Scenario: A large dialog keeps its footer still

- **WHEN** the review desk is shown in a window 1920 pixels wide by 1080 high, first with 2 segments and then with 200
- **THEN** it is 1180 pixels wide and 820 pixels high both times, and the footer does not move

#### Scenario: A large dialog fits a small window

- **WHEN** a progress dialog is shown in a window 960 by 640 pixels
- **THEN** it is about 883 pixels wide and 576 pixels high, and its body scrolls

### Requirement: Hold a dialog nobody asked for until the window is free

WHEN a dialog opens by itself, such as the review desk at the end of a translation, the application SHALL wait until no dialog is open and no model work is visible, and only then show it. A dialog the person asked for SHALL show at once.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a desk that pops up over a question the person is answering would be taken for the question's own answer, and could swallow a keypress. Waiting costs nothing, because nothing is lost by seeing it a moment later.

#### Scenario: The review desk waits for a question

- **WHEN** a translation finishes with 6 segments to review while the dialog `Stop translating?` is open
- **THEN** the review desk is not shown until that dialog is answered

#### Scenario: A dialog the person asked for is not delayed

- **WHEN** `About` is used while model work is visible
- **THEN** About is shown at once, above the work

### Requirement: Show all model work in one progress dialog

WHEN the application asks the model for the brief, the names, a file name or a translation's calls, among them the Prepare steps of a run and its proofread windows, it SHALL show one progress dialog with a header (title, purpose line and a determinate bar), a figures line such as "51 % · 26 of about 49 steps · Left about 1 min", a list of steps with a marker and one result line each, a detail pane, and a footer holding what Cancel does.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: hours of model work used to hide behind a spinner or raw prompts in another window. One dialog shows what is being done, how far along it is and what came back, whatever the work is. The export's last check is no longer model work, so it is no longer listed; the Prepare steps of a run and its proofread windows are, and chapter summaries, which are no longer written, are not.

#### Scenario: The figures line

- **WHEN** the model work in the dialog has done 26 of about 49 steps
- **THEN** the bar sits at 51 % and the figures line reads `51 % · 26 of about 49 steps · Left about 1 min`

#### Scenario: A finished step stays selectable

- **WHEN** step 3 of the brief suggestion has finished and step 4 is running
- **THEN** step 3 shows its result line and can still be selected to see its input and output, and step 5 says it has not started

#### Scenario: Proofread windows are steps and chapter summaries are not

- **WHEN** a Balanced run has finished the names step of its Prepare stage and is proofreading the window of paragraphs 40 to 42
- **THEN** the dialog lists the step `Suggest translations for names` with its result line and a step `window ¶40–¶42` with its verdict, and no step for a chapter summary

#### Scenario: The footer says what Cancel does

- **WHEN** the brief suggestion's dialog is shown
- **THEN** its footer reads `Cancel writes nothing.` with Cancel on the right

#### Scenario: Work that cannot be stopped promises no Cancel

- **WHEN** the dialog shows the opening of a book, which cannot be stopped
- **THEN** it says `This work cannot be stopped; it ends by itself.` under its title, and neither a Cancel button nor `Cancel writes nothing.` is shown

### Requirement: Offer Simple and Detailed views of a step

The progress dialog SHALL show a selected step in a Simple view, with one plain sentence and the input and output in plain words, or in a Detailed view that adds the attempt, a clock against the timeout, first token, tokens, speed, the call's kind and the parsed prompt. It SHALL open in Detailed when "Show technical details" is on. Work that asks no model (Export, Import) SHALL show the step's sentence alone, with no input and output boxes and no Simple and Detailed choice.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: most people want to know what is happening, not which attempt of which call it is. The technical view is one click away for those who do.

#### Scenario: Simple is the default

- **WHEN** a progress dialog opens with "Show technical details" off
- **THEN** it shows Simple, with no attempt count, token figure or call kind

#### Scenario: Detailed adds the call

- **WHEN** Detailed is chosen on a draft call of 4 segments
- **THEN** the pane adds `Call 42 · Draft · 4 segments · attempt 1 of 2`, the clock, first token, tokens and speed

#### Scenario: Technical details open it in Detailed

- **WHEN** "Show technical details" is on and a progress dialog opens
- **THEN** it opens in Detailed

### Requirement: Follow the current step until a person chooses another

The progress dialog SHALL have a follow switch, on by default, that selects the step the work is on, and SHALL turn it off only when a person clicks or presses a key on the list, never because of a selection the application made.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a person reading an earlier step must not have it snatched away by the next step starting, and the application's own movement of the selection must not count as the person's choice.

#### Scenario: Following moves the selection

- **WHEN** follow is on and step 5 starts
- **THEN** step 5 is selected

#### Scenario: A click stops following

- **WHEN** the person clicks step 2 while step 5 runs, and step 6 then starts
- **THEN** step 2 stays selected and the switch is off

#### Scenario: Turning follow on again

- **WHEN** the switch is turned on after step 2 was chosen
- **THEN** the running step is selected again

### Requirement: Let long work continue in the background

WHERE model work is long — the names pass — the progress dialog SHALL offer "Continue in background", which hides it and shows the activity chip in the title bar (for example "Names · 53 % · open"). Short work — the brief, a file name, a test — SHALL NOT be hideable. WHEN the chip is clicked, the same dialog SHALL reopen with its state.

**Source**: owner decision 11 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/README.md#retired-specification-ids`. In plain words: a names pass can take many minutes, and a person should be able to read the book meanwhile. Short work ends before anyone could want to hide it, so it is not offered. The export's last check, once also hideable, no longer exists.

#### Scenario: Hiding the names pass

- **WHEN** `Continue in background` is used at 53 %
- **THEN** the dialog closes, the title bar shows an activity chip `Names · 53 % · open`, and the names pass keeps running

#### Scenario: Reopening

- **WHEN** the chip is clicked
- **THEN** the same dialog opens with its steps, selection and figures as they are now

#### Scenario: A short job has no such button

- **WHEN** the dialog of `Fill in from the book` is shown
- **THEN** its footer offers no `Continue in background`

### Requirement: Make the screen that hidden work writes to read-only

WHILE long model work runs in the background, the screen it writes to SHALL be read-only behind a banner reading, for example, "Names is running in the background" with the line "This screen is read-only until it ends, so its results and your edits do not overwrite each other." and a "Show progress" button.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: the background pass is writing into the glossary, so editing it by hand at the same time would lose one of the two sets of changes. Saying so, and offering a way back, is better than a silent lock. The names pass now also runs inside a run's Prepare stage, and it writes the same glossary, so the same rule holds there.

#### Scenario: The glossary is read-only

- **WHEN** the names pass is hidden at 53 %
- **THEN** Names & style is read-only and the banner reads `Names is running in the background` over `This screen is read-only until it ends, so its results and your edits do not overwrite each other.`

#### Scenario: A second job is refused

- **WHEN** `Fill in from the book` is used while the names pass is hidden
- **THEN** nothing starts and a warning message with `Show progress` is raised

#### Scenario: It ends quietly

- **WHEN** the hidden names pass ends
- **THEN** the chip is gone, a message offers `Review the results`, and no dialog opens by itself

#### Scenario: The Prepare stage of a run makes Names & style read-only

- **WHEN** a run's Prepare stage is at work, its names step has answered 25 requests, and Names & style is opened
- **THEN** Names & style is read-only under the banner `Names is running in the background`, `Show progress` opens Translating, and the screen is editable again when the Prepare stage ends

### Requirement: Show progress as one percentage of steps that never moves back

The application SHALL show an operation's progress as the share of its finished steps, one percentage in the bar and the title bar, and SHALL NOT move the bar back when work is added on the way. Which steps a translation counts is defined by translation-pipeline ("Announce the planned steps and each step's state").

**Source**: PR1–PR3 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: counting only segments made "52 % in 2 hours, 10 hours left". The bar now shows every step the work announces, and it holds still rather than going backwards when a repair adds work.

#### Scenario: Three tasks of three items

- **WHEN** a progress dialog's operation announces 3 tasks of 3 requests each and 4 requests have finished
- **THEN** the dialog counts 9 steps and its bar shows 44 %

#### Scenario: Added work does not move the bar back

- **WHEN** the bar is at 51 % and a failed check adds a repair step
- **THEN** the bar stays at 51 % until the work has caught up and then moves on

### Requirement: Show the time left only from measured time per kind of step

The application SHALL take the time left as the sum, per kind of step, of the steps left times that kind's measured time per step over the whole operation without pauses. It SHALL show it as "about …" only once 5 steps or 3 % of all steps are finished, whichever comes first, rounded below 1 hour to the minute and from 1 hour to 10 minutes (50 minutes past an hour reads as the next hour), and the shown figure SHALL change by at most 10 % of its value a minute.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: the old estimate multiplied the last 20 segments' average by every segment left, so one slow stretch was projected over the whole book. Per kind of step, over the whole run, is steadier, appears only once there is something measured, and never jumps.

#### Scenario: The owner's sanity check

- **WHEN** 52 % of the steps are done after 2 hours at steady speed, so that 1 h 51 min remain
- **THEN** the time left reads `about 2 h`

#### Scenario: Below an hour it is rounded to the minute

- **WHEN** 100 drafts of 12 seconds each remain
- **THEN** the time left reads `about 20 min`

#### Scenario: Nothing is shown too early

- **WHEN** 4 steps of 276 are finished, and then 5
- **THEN** no time left is shown at 4, and it is shown at 5

#### Scenario: Three percent comes first on a short operation

- **WHEN** an operation of 49 steps has 2 finished steps
- **THEN** the time left is shown, because 2 of 49 is more than 3 %

#### Scenario: A steady figure

- **WHEN** the shown figure is `about 40 min` and the estimate jumps to 70 minutes
- **THEN** one minute later the shown figure is at most 44 minutes

#### Scenario: Pauses are not counted

- **WHEN** a translation is paused for 3 hours overnight and resumed
- **THEN** the time left is the same as before the pause

### Requirement: Show the share of work in the bar and the count of segments in the text

The application SHALL show the share of work as one percentage ("51 % done") in the bar and the title bar, and SHALL give counts in text as segments ("74 of 142 segments done"), never printing the two percentages side by side. The bar's tooltip SHALL say "140 of 276 steps, checks included", and "How progress is counted" SHALL list planned, done and measured time per kind of step.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: two different percentages next to each other look like a mistake. The bar counts steps, the sentences count segments, and a tooltip and a breakdown explain how one relates to the other.

#### Scenario: One percentage, one count

- **WHEN** 74 of 142 segments are done and 140 of 276 steps
- **THEN** the title bar reads `51 % done` and the text reads `74 of 142 segments done`, and no second percentage is shown

#### Scenario: The tooltip explains the bar

- **WHEN** the pointer rests on the bar
- **THEN** the tooltip reads `140 of 276 steps, checks included`

#### Scenario: The breakdown lists each kind

- **WHEN** `How progress is counted` is opened on a Balanced translation
- **THEN** it lists drafts and checks, each with its planned and done steps and its measured seconds per step

### Requirement: Fit the layout to the width of the content area

The application SHALL classify the content area, and the window, as compact (below 1040 pixels), regular (1040 to 1439) or wide (1440 and above), with 16 pixels of hysteresis, in one place, and every width-dependent arrangement SHALL be decided there: a pair of cards by the class it is built for and by whether its content fits, the navigation column and the title bar by the window's class. It SHALL cap form and list screens (Projects, Import, Brief, Export, Settings) at 1320 pixels and size the navigation column 236 pixels, or 200 in a compact window.

**Source**: (L1, L4, L9), `docs/README.md#retired-specification-ids`. In plain words: the same screens must work at 960 and at 1920 pixels. The 16 pixels of hysteresis stop a layout from flipping back and forth when a scrollbar appears at the edge. Input widths and the cap on prose are the README's.

#### Scenario: The class follows the content width

- **WHEN** the content area is 1039 pixels wide, then 1040, then 1440
- **THEN** it is compact, then regular, then wide

#### Scenario: No flicker at the boundary

- **WHEN** the content area is regular at 1040 and a 12-pixel scrollbar narrows it to 1028
- **THEN** it stays regular

#### Scenario: A form screen is capped

- **WHEN** Settings is shown in a window 1920 pixels wide
- **THEN** its content column is 1320 pixels wide and centred, and Translating uses the full width

#### Scenario: A narrower navigation column

- **WHEN** the window is 1000 pixels wide
- **THEN** the navigation column is 200 pixels wide, and 236 at 1100

### Requirement: Keep list and detail side by side and stack cards where they do not fit

The application SHALL keep the list-and-detail splits of the live panel, the review desk, the progress dialogs and Settings › Providers side by side at every width. It SHALL give Names & style's one Glossary card the whole width of the content at every width, and WHILE the content is compact it SHALL stack the Import browser's Text pane and set the four count tiles 2 by 2. IF a pair of cards does not fit side by side at its content's minimum widths (two equal columns as wide as the wider minimum plus the gap, or a main column's minimum beside a side column's preferred width), THEN the application SHALL stack it whatever its breakpoint, and SHALL put it side by side again only 16 pixels past that width; no control that cannot shrink is cut at the right edge in English or Ukrainian.

**Source**: `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d7--the-recurring-term-list-is-removed-whole`. In plain words: a list without its detail is useless, so those never stack. The glossary is the one table of Names & style, so it takes the whole width. The split widths are the README's.

#### Scenario: The Glossary card fills the width below 1440 pixels

- **WHEN** Names & style is shown with a content area 1439 pixels wide, and then 944
- **THEN** both times the Glossary card is as wide as the content and no Recurring terms card is shown

#### Scenario: The Glossary card fills the width at 1440 pixels

- **WHEN** Names & style is shown with a content area 1440 pixels wide
- **THEN** the Glossary card is as wide as the content and no card stands beside it

#### Scenario: A pair stacks before a control is cut

- **WHEN** the Book Brief is shown in Ukrainian with a content area 748 pixels wide (a 1000-pixel window), above its 700-pixel breakpoint but narrower than its Tone & style card's register choice beside the Languages card
- **THEN** the Tone & style card is below the Languages card and no control of either runs past the screen's right edge

#### Scenario: The review desk never stacks

- **WHEN** the review desk is shown in a window 960 pixels wide
- **THEN** its list and its detail are side by side

#### Scenario: Four tiles go two by two

- **WHEN** the four count tiles are shown in a compact content area
- **THEN** they form two rows of two

### Requirement: Let four screens fill the window's height

The application SHALL let Translating, Import, Names & style and Settings grow to the window's height instead of scrolling a table inside a scrolling page, SHALL keep Translating's live card at least 460 pixels high and Settings' footer in view at 960 by 640, and SHALL scroll the screen only below its minimum.

**Source**: (L5), `docs/README.md#retired-specification-ids`. In plain words: a table that scrolls inside a page that scrolls is hard to use. These screens use the height they are given and only scroll when it is too small to be useful. The other minimum heights are the README's.

#### Scenario: The live card at the smallest window

- **WHEN** Translating is shown in a window 960 by 640 pixels
- **THEN** the live card is at least 460 pixels high and the page scrolls to reach what is below it

#### Scenario: Settings keeps its footer

- **WHEN** Settings › Providers is shown in a window 960 by 640 pixels
- **THEN** its form footer with Cancel and Save is in view without scrolling

#### Scenario: The text browser grows

- **WHEN** Import is shown in a window 1080 pixels high
- **THEN** the text browser fills the height below the verdict

### Requirement: Cut one-line text with a tooltip only where it is cut

WHEN one line of text does not fit, the application SHALL cut it with an ellipsis and SHALL show its whole text as a tooltip only then. Long text in detail panes and dialogs SHALL wrap, and nothing important SHALL be reachable only by hovering.

**Source**: (L8), `docs/README.md#retired-specification-ids`. In plain words: a tooltip on every label is noise, and a cut label with no tooltip hides what it said. Only a cut line needs its tooltip.

#### Scenario: A cut name has a tooltip

- **WHEN** the project name `Earth Gravity · EN → UK · 26b Max quality` does not fit its row
- **THEN** it ends in an ellipsis and its tooltip shows the whole name

#### Scenario: A short name has none

- **WHEN** the project name `Velk · EN → UK` fits
- **THEN** it shows no tooltip of its own

### Requirement: Explain a fold on its title bar only

WHERE a fold (a titled section that opens and closes) carries a hover explanation, the application SHALL show it only while the pointer is on the fold's title bar, never over the fold's open content.

**Source**: the window re-test of `finalize-ui-and-persistence` (G2-3), `docs/README.md#retired-specification-ids`. In plain words: the Connection details explanation once opened wherever the pointer rested in the open provider form and stood over the fields being filled in.

#### Scenario: The open provider form shows no fold explanation

- **WHEN** Connection details is open in Settings › Providers and the pointer rests on the Checks note inside it for more than a second
- **THEN** "Shows or hides the fields behind this provider…" is not shown, and it is shown while the pointer is on the Connection details title

### Requirement: Show scrollbars whenever content overflows

The application SHALL show scrollbars 12 pixels wide whenever content overflows, never as bars that hide themselves, with the thumb in the muted-2 role on the surface-2 track, and in the navigation column the nav-fg-muted role on the nav-bg-2 track.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a hidden scrollbar leaves a person unsure that more exists below the edge. Always showing it, and wide enough to grab, answers that.

#### Scenario: A long list shows its bar

- **WHEN** the glossary has more rows than fit
- **THEN** a vertical scrollbar 12 pixels wide is shown without any pointer movement

#### Scenario: A short list shows none

- **WHEN** the list fits
- **THEN** no scrollbar is shown

#### Scenario: A Settings tab taller than the window scrolls

- **WHEN** Settings › Storage & logs is open in Ukrainian in a content area 944 pixels wide and 600 high, and its Logs card ends below the window's edge
- **THEN** a vertical scrollbar is shown beside the tab's content, turning the mouse wheel over the content moves it, and at its end the button «Зберегти пакет діагностики...» is shown whole

### Requirement: Hide technical words unless Show technical details is on

The application SHALL use plain words on the main screens and SHALL show chunks, calls, tokens, attempts, rule codes and wire names only in Detailed views, Advanced folds and when Settings › Appearance › "Show technical details" is on. The switch SHALL be off by default and remembered, SHALL open every Simple and Detailed view in Detailed and open the Settings folds, and SHALL add rule codes and debug lines. There SHALL be no third mode.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a first-time reader should meet "segments 5–8", not "call 42, chunk 3 of 9". People who need the detail turn one switch on and find it everywhere it was held back.

#### Scenario: Off by default

- **WHEN** the application is first started
- **THEN** "Show technical details" is off and the live card says `Now translating: Chapter 2, segments 5–8`

#### Scenario: On shows the codes

- **WHEN** the switch is turned on
- **THEN** the same card adds `Call 42 · Draft · 4 segments · attempt 1 of 2 · chunk 3 of 9`, and a review row shows its rule code such as `omission · length ratio 0.29, expected 0.35–3.6`

#### Scenario: On opens the folds and the debug lines

- **WHEN** the switch is on and Settings › Providers and the Activity log tab are opened
- **THEN** the Connection details fold is open, and the Activity log lists its debug lines besides the plain ones

#### Scenario: The switch is remembered

- **WHEN** the switch is on and the application is restarted
- **THEN** it is still on

### Requirement: Use the words of the vocabulary on the main screens

The application SHALL say "AI model" and not "provider", "to review" and not "flagged", "translated", "fixed automatically" and "left" for accepted, repaired and remaining, "translation" for a run, "Try again now" for every retry of a run and "Try again" for a check the person starts (the Projects AI-model line and the two continue dialogs), and "Skip these 4 segments" with the real count. It SHALL explain "segment" once, in the tooltip of every segment count: "A segment is a paragraph, heading or caption — one piece of the book's text."

**Source**: `docs/README.md#retired-specification-ids`. In plain words: the words of the engine are not the words of a person translating a book. The owner kept "segment" as the unit and asked that it be explained where it is counted. Ukrainian follows the same rules.

#### Scenario: Counts use the plain words

- **WHEN** the review button is shown for 6 segments
- **THEN** it reads `Review (6)` and no main screen shows the word `flagged`

#### Scenario: The segment tooltip

- **WHEN** the pointer rests on `74 of 142 segments done`
- **THEN** the tooltip reads "A segment is a paragraph, heading or caption — one piece of the book's text."

#### Scenario: One retry verb

- **WHEN** the translation is paused after an error
- **THEN** the button reads `Try again now`, never `Retry` or `Send again`

### Requirement: Show the live card's Live and Activity log tabs

The Translating screen's live card SHALL hold two tabs, Live and Activity log. The Activity log SHALL offer the filter "All · Problems only" and list proofread entries with the other kinds, and "All calls…" on the Live tab SHALL open the progress dialog listing the translation's calls, newest first, keeping the last 50.

**Source**: `research/review-digest.md#f8--context-blocks-other-than-name-rows-add-nothing-measurable`, `design.md#d13--chapter-summaries-are-removed-with-their-switch-and-the-story-shape`. In plain words: what is happening now and what has happened are two different questions, so they get two tabs. A book makes thousands of calls, so only the latest 50 are kept for reading. The Proofread stage appears in the same places as the drafts; there is no chapter-summary entry, because none is written.

#### Scenario: Two tabs

- **WHEN** Translating is shown during a translation
- **THEN** the live card shows the tabs `Live` and `Activity log`, with `Live` selected

#### Scenario: Problems only

- **WHEN** the Activity log holds 40 lines of which 3 are problems, and `Problems only` is chosen
- **THEN** only those 3 lines are listed, and `All` lists the 40 again

#### Scenario: Proofread entries are in the Activity log and summaries are not

- **WHEN** the Activity log is opened after chapter 3 was finished and the window of paragraphs 40 to 42 was proofread
- **THEN** it lists an entry of the kind proofread and no entry of a chapter-summary kind

#### Scenario: The last 50 calls

- **WHEN** a translation has made 120 calls and `All calls…` is used
- **THEN** the progress dialog lists calls 120 down to 71, newest first, and no older call

#### Scenario: The call still at work

- **WHEN** `All calls…` is used while call 16, a Translate call of 7 segments, still waits for its answer, and call 15 was answered with their translations
- **THEN** call 16 reads `Working on Translate.` and `Nothing yet.`, not done
- **AND** call 15 reads `Translate is done.` with the translations it brought back under What it says

### Requirement: Show the Projects screen as a list grouped by book

The application SHALL show the Projects screen with the purpose line "A project is one translation of a book. One book can have several — into other languages, or the same language with another AI model. Progress is saved as you go.", a search over books and projects, an All, In progress and Finished filter, and the projects grouped under a header for each book with its cover, title, file, format, segment count and the number of translations.

**Source**: G6 and decision 8 (`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`), `docs/README.md#retired-specification-ids`. In plain words: a person may have translated a book into three languages, and wants to find which, and where it stopped. Grouping by book puts a book's translations together.

#### Scenario: Two translations of one book

- **WHEN** `Earth Gravity` has the projects `Earth Gravity · EN → UK` and `Earth Gravity · EN → DE`
- **THEN** one header shows `Earth Gravity`, `earth-gravity.epub · EPUB · 1,240 segments` and `2 translations`, with both rows below it

#### Scenario: A search with no hits

- **WHEN** `xyz` is typed in the search
- **THEN** the list reads `No project matches 'xyz'.` with a `Clear search` link

#### Scenario: The filter

- **WHEN** `Finished` is chosen
- **THEN** only projects whose translation has finished are listed

#### Scenario: A filter that leaves nothing says what it found none of

- **WHEN** the search is empty, no project is finished and `Finished` is chosen
- **THEN** the list reads `No finished translations yet.` with no `Clear search` link (`In progress` reads `No translation in progress.`), never `No project matches 'Finished'.`

#### Scenario: The search starts empty on each visit

- **WHEN** `xyz` was typed, Settings was opened and Projects is shown again
- **THEN** the search is empty, every project is listed and nothing reads `No project matches`; the chosen filter stays

### Requirement: Show what a project row says and offers

Each project row SHALL show the project's name (a "named" chip when the person named it, "open" for the open one), its languages, AI model and quality, a progress bar with its percentage and when it was last opened, a status chip coloured by meaning (an idle project — not started, paused or stopped — reads grey, never the working colour), and Continue (or Open), and a ⋯ menu with "Rename…", "Show book file" and "Remove project…".

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a row answers "which translation is this, how far has it got, and what can I do with it" without opening it.

#### Scenario: A translation in progress

- **WHEN** the project `Earth Gravity · EN → UK` is at 51 %, uses `Ollama · gemma4:e4b` on Balanced and was opened yesterday
- **THEN** its row shows `EN → UK · Ollama · gemma4:e4b · Balanced`, a bar at 51 %, `yesterday`, a `Translating` chip and `Continue`

#### Scenario: The open project

- **WHEN** a project is open
- **THEN** its row carries an `open` chip and offers `Open` rather than `Continue`

#### Scenario: The menu

- **WHEN** ⋯ is used on a row
- **THEN** `Rename…`, `Show book file` and `Remove project…` are offered

#### Scenario: A translation cut off by closing the application

- **WHEN** BookLoom was closed or ended while `Earth Gravity · EN → UK` was translating or paused, and Projects is shown after the next launch
- **THEN** its row shows a grey `Interrupted` chip and `Continue`, never `Translating` or `Paused`, and still `Interrupted` after the project was opened in this session (the store keeps that run as stopped); a run paused in this window reads `Paused`

### Requirement: Open a project at its step and never continue it by itself

WHEN Continue or Open is used on a project, the application SHALL open it at its step. A project whose stored run reads running or paused, after a clean quit or a crash, SHALL show "Ready to continue" and wait for the person to press Continue translation; a finished project SHALL show Finished, not "Ready to continue". How the stored run is read and continued is specified by resume.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D11", `docs/README.md#retired-specification-ids`. In plain words: reopening a project must not begin using the model without a person choosing to. They see where it was and press Continue translation.

#### Scenario: Continue from the list

- **WHEN** `Continue` is used on `Earth Gravity · EN → UK`, whose stored run reads paused at Chapter 2, segment 5
- **THEN** the Translating screen opens in the state Ready to continue, the toolbar offers `Continue translation`, and no model request is sent

#### Scenario: A finished project is not ready to continue

- **WHEN** `Open` is used on a project whose translation finished with 6 segments to review
- **THEN** the title bar reads `Finished` and the toolbar offers `Review (6)` and `Continue to Export`, not `Continue translation`

#### Scenario: The model is gone

- **WHEN** the stored AI model `gemma4:e4b` is no longer available and Continue is used
- **THEN** a dialog asks whether to try again, use another AI model or not now, as resume specifies

### Requirement: Opening another project never shows the run of the one left behind

WHEN Continue or Open is used on a project other than the one the window's run translates, the application SHALL leave a stopped, finished or failed run behind and show the opened project's own state; IF that run is still at work (running, pausing, paused or stopping), THEN it SHALL first ask "Stop the translation and open another project?" with `Stop and open` and Cancel, stop the run and wait for it to end before opening, and SHALL change nothing on Cancel.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D11", `docs/README.md#retired-specification-ids`. In plain words: one translation exists per application run and belongs to its project; another project must never show its figures, rows or Continue translation, and a run is never stopped without the person agreeing.

#### Scenario: A stopped run stays with its project

- **WHEN** `Curtain` was stopped at 3 of 2,720 segments and `Open` is used on `earth-gravity · EN → UK`, never started, with 142 segments
- **THEN** Translating shows Ready with 0 of 142 segments, the ready card and `Start translation`, and none of Curtain's rows

#### Scenario: A paused run is stopped only after the question

- **WHEN** `Curtain`'s translation is paused and `Open` is used on `earth-gravity · EN → UK`
- **THEN** the question names `Curtain.epub` and `earth-gravity · EN → UK`; `Stop and open` stops the run and opens earth-gravity in the state Ready, and Cancel keeps Curtain open and paused

### Requirement: Open the last project or Projects at launch

WHERE Settings › Automation "Reopen the last project" is on, the window SHALL open, at launch, the project that was open when BookLoom last closed; WHERE it is off, or no project was open, the window SHALL open Projects.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D11", `docs/README.md#retired-specification-ids`. In plain words: a person who works on one book all week should land back in it, and a person who does not want that lands on the list of their translations. When the setting applies is specified by settings.

#### Scenario: The switch is on

- **WHEN** "Reopen the last project" is on and BookLoom was closed with `Earth Gravity · EN → UK` open
- **THEN** the next launch opens `Earth Gravity · EN → UK` at its step and the title bar shows its name

#### Scenario: The switch is off

- **WHEN** "Reopen the last project" is off and BookLoom was closed with `Earth Gravity · EN → UK` open
- **THEN** the next launch opens Projects with no project open

### Requirement: Show a first-launch state on Projects when none exist

WHILE no project exists, the application SHALL show on Projects "Translate a book. Private when you use a local AI model.", How it works in four steps (choose a book · check the languages · let it translate · save the translated book, with "your original file is never changed"), the line with the result of the first-launch look, and "+ New translation". It SHALL hide search and the filter, and show "+ New translation" with a list too.

**Source**: the owner's decision that privacy is stated as "private when used with local models", `docs/README.md#retired-specification-ids`. In plain words: the first screen a new person sees must say what the program does, what to press, and whether the AI model it needs was found. It must not promise that a cloud model keeps the book on this computer, so the tagline says "private when you use a local AI model".

#### Scenario: An empty list

- **WHEN** the application starts for the first time
- **THEN** Projects shows the four steps, the AI-model line and `+ New translation`, and no search or filter

#### Scenario: The tagline does not claim a cloud model is local

- **WHEN** the first-launch Projects screen is shown
- **THEN** it shows `Translate a book. Private when you use a local AI model.` and does not say the book is translated "on your own computer"

### Requirement: Word the first-launch look's line while it runs and when it finds nothing

WHILE the first-launch look runs, the AI-model line SHALL read `Looking for an AI program on this computer…` with `Try again` visible but disabled; a screen that shows no look this session SHALL still offer `Try again` under `No AI model found`.

**Source**: `openspec/specs/llm-provider/spec.md` "Look once for a local AI program at first launch", `docs/README.md#retired-specification-ids`. In plain words: the person always sees what the program is doing and what to press next, even when the look was not run in this session.

#### Scenario: Nothing was found

- **WHEN** no program answered at the first launch
- **THEN** the line reads `No AI model found`, says `Ollama is not open. Open the Ollama app, then press Try again.` and offers `Try again` and `I use another program…`, and no error dialog is opened

#### Scenario: The look is still running

- **WHEN** the first-launch look has not ended
- **THEN** the line reads `Looking for an AI program on this computer…` and `Try again` is visible but disabled

### Requirement: Ask which model to use when several are found

WHEN the first-launch look finds several models, the application SHALL ask the person which one to use; WHILE that question is open the line SHALL still read `Looking for an AI program on this computer…` and never say a program is not open, and the navigation footer SHALL read `Looking for an AI model…`; dismissing it with `Not now` SHALL show the `No AI model chosen yet` line (the footer reads `No AI model chosen`), and `Try again` asks again.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: while the person is choosing, the screen must not claim that nothing was found; dismissing the question leaves a clear way back.

#### Scenario: Several models are found

- **WHEN** the first-launch look found Ollama with `gemma4:e4b` and LM Studio with `qwen3:8b`, and the question which one to use is open
- **THEN** the line reads `Looking for an AI program on this computer…` and the footer reads `Looking for an AI model…`

#### Scenario: The question is dismissed

- **WHEN** `Not now` is chosen on the question which model to use
- **THEN** the line reads `No AI model chosen yet`, the footer reads `No AI model chosen`, and `Try again` asks again

### Requirement: Mark a model found at first launch only in that session

The words `(found on this computer when BookLoom first opened)` SHALL appear only in the session whose first-launch look found the model, and SHALL NOT be stored.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: the words describe what happened in this session; a later session knows only the saved model, not how it was found.

#### Scenario: The model was found

- **WHEN** Ollama with `gemma4:e4b` was found when BookLoom first opened
- **THEN** the AI-model line reads `AI model: Ollama · gemma4:e4b — ready ✓ (found on this computer when BookLoom first opened)`

#### Scenario: A later session drops the words

- **WHEN** BookLoom is opened again after the session whose first-launch look found `gemma4:e4b`
- **THEN** the AI-model line holds no `(found on this computer when BookLoom first opened)` and nothing about it is stored

### Requirement: Look again when the person presses Try again

WHEN "Try again" is pressed on the "No AI model found" line, the application SHALL run the first-launch look once more, because the person asked for it, and SHALL show its result on the same line.

**Source**: ADR-0044, `docs/README.md#retired-specification-ids`. In plain words: after opening Ollama a person presses Try again and expects BookLoom to see it. That look is user-triggered, so it is within the offline rule; BookLoom still never looks by itself again.

#### Scenario: Ollama was opened in the meantime

- **WHEN** the line reads `No AI model found`, the person opens Ollama with the single model `gemma4:e4b` and presses `Try again`
- **THEN** the line reads `AI model: Ollama · gemma4:e4b — ready ✓`

#### Scenario: Still nothing

- **WHEN** `Try again` is pressed and no program answers
- **THEN** the line still reads `No AI model found` and no error dialog is opened

### Requirement: Start a new translation from the toolbar

WHEN "+ New translation" is used, the application SHALL open Import with its empty drop area, before any book is chosen, and SHALL create the project from the book chosen there. It SHALL show the button in the toolbar of the list and in the empty state.

**Source**: (L2), `docs/README.md#retired-specification-ids`. In plain words: one obvious way in, always in the same place. A project is a translation of a book, so it exists once a book is chosen.

#### Scenario: From the empty state

- **WHEN** `+ New translation` is used with no project
- **THEN** the Import screen opens with its empty drop area, and the other steps stay locked

#### Scenario: Choosing the book creates the project

- **WHEN** `earth-gravity.epub` is then chosen on Import
- **THEN** a project of that book is created and opened, and the five steps unlock

### Requirement: Name every project automatically from its book and languages

The application SHALL name a project `<book title> · <SRC> → <TGT>` (for example `Earth Gravity · EN → UK`), taking the title from the book's metadata before a colon or else the file name. Before a target is chosen it SHALL carry no arrow — `<book title> · <SRC>` — and the source code SHALL be left out until a language is known, so a book with neither reads as its title alone.

**Source**: (item 1), `docs/README.md#retired-specification-ids`. In plain words: a person never has to invent a name, and the name says what the project is.

#### Scenario: A full name

- **WHEN** the book's title is `Earth Gravity: A Novel of Velk` and the languages are English and Ukrainian
- **THEN** the name is `Earth Gravity · EN → UK`

#### Scenario: Before a target

- **WHEN** the source is English and no target is chosen
- **THEN** the name is `Earth Gravity · EN`

#### Scenario: Under Find out from the text

- **WHEN** the source language is "Find out from the text" and none is found yet
- **THEN** the name is `Earth Gravity`, with no source code and no arrow

#### Scenario: No title in the metadata

- **WHEN** the book `earth-gravity.epub` names no title
- **THEN** the name starts with the file name, `earth-gravity · EN → UK`

### Requirement: Let an automatic name follow the languages and a typed name stay

WHILE a project's name is automatic, the application SHALL change it when the languages change and say so in a message. A name the person typed SHALL never change by itself. A named project SHALL return to its automatic name only when no other project of the book has the same language pair.

**Source**: (items 2 and 4), `docs/README.md#retired-specification-ids`. In plain words: a name that says `EN → UK` must not go on saying it after the target became German, but a name a person chose is theirs.

#### Scenario: The name follows

- **WHEN** the target of `Earth Gravity · EN → UK` (automatic) is changed to German
- **THEN** the name becomes `Earth Gravity · EN → DE` and a message says so

#### Scenario: A typed name stays

- **WHEN** the project is named `Earth Gravity with Max` and the target is changed to German
- **THEN** the name is still `Earth Gravity with Max`

#### Scenario: Returning to automatic

- **WHEN** `Use the automatic name again` is used on `Earth Gravity with Max` and no other project of the book has `EN → DE`
- **THEN** the name is `Earth Gravity · EN → DE`

### Requirement: Allow one project per language pair of a book unless it is named

The application SHALL allow one unnamed project for each language pair of a book (same content). IF a person chooses a used pair in the Brief, THEN a dialog "Same language pair" SHALL show the existing project with its AI model, quality and progress and offer "Open that project" or "Make a second <language> translation", which needs a name of its own; "Translate into another language" asks for that name in its own form and opens the dialog only when the pair turns out to be used.

**Source**: (item 3), `docs/README.md#retired-specification-ids`. In plain words: two identically named translations would be confused and overwrite each other's files. Asking once, with the choice to open the first, prevents it.

#### Scenario: A used pair

- **WHEN** `Earth Gravity · EN → UK` exists and Ukrainian is chosen again for the same book
- **THEN** the dialog shows that project (`Ollama · gemma4:e4b`, `Balanced`, `51 %`) with `Open that project` and `Make a second Ukrainian translation`

#### Scenario: The button waits for a name

- **WHEN** `Make a second Ukrainian translation` is chosen
- **THEN** the field is empty with chips `· 26b`, `· Max quality`, `· thinking low`, `· formal` and `· v2`, and the main button is disabled

#### Scenario: The error shows after the first edit

- **WHEN** the field is untouched, then `Earth Gravity · EN → UK` is typed
- **THEN** no error shows before the first edit, and then the error `That name is already used` shows and the button stays disabled

### Requirement: Refuse a project name already used by the same book

WHEN a name is typed for a project, the application SHALL refuse it with "That name is already used", shown only after the first edit, IF another project of the same book has that name after trimming and ignoring letter case, Cyrillic included. A project of another book SHALL never make a name used. How names are stored is specified by local-storage, and how exports of two projects stay apart by export.

**Source**: (item 4), owner answer of 2026-10-20 recorded in `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D10", `docs/README.md#retired-specification-ids`. In plain words: two translations of one book must be told apart in every list and dialog, but two different books that happen to share a title may each keep their natural name.

#### Scenario: Two books with the same title

- **WHEN** two different books, both titled `Earth Gravity`, are each translated from English into Ukrainian
- **THEN** both projects keep the name `Earth Gravity · EN → UK` and neither shows an error

#### Scenario: The same book refuses a name in other letter case

- **WHEN** a book has the project `Earth Gravity · EN → UK` and a second project of the same book is named `  earth gravity · en → uk `
- **THEN** after the first edit the error `That name is already used` shows and the main button stays disabled

#### Scenario: Cyrillic is folded too

- **WHEN** a book has the project `Земне тяжіння` and `ЗЕМНЕ ТЯЖІННЯ` is typed for another project of the same book
- **THEN** it is refused with `That name is already used`

### Requirement: Rename and remove a project

WHEN "Rename…" is used, the application SHALL ask for a name with chips, an error for a used name and "Use the automatic name again". WHEN "Remove project…" is used, it SHALL ask for confirmation naming the project and saying that the book file, the exported files and the book's other projects stay; what removing deletes is specified by local-storage. WHILE the project's own translation is at work (running, pausing, paused or stopping), the question SHALL instead say that removing stops the translation first ("Stop and remove"), and on confirmation the application SHALL stop the run, wait for it to end, and only then remove the project, so no write of the run fails afterwards.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: removing one translation must not take away anything else a person has, and the question says so before anything is removed.

#### Scenario: Renaming

- **WHEN** `Earth Gravity · EN → UK` is renamed `Earth Gravity for Mum`
- **THEN** the list, the title bar and the next export's label use `Earth Gravity for Mum`

#### Scenario: Removing names the project

- **WHEN** `Remove project…` is used on `Earth Gravity · EN → UK` while `Earth Gravity · EN → DE` exists
- **THEN** the confirmation names `Earth Gravity · EN → UK`, and after it is confirmed the UK row is gone and the DE row is still listed

#### Scenario: Removing the project being translated

- **WHEN** `Remove project…` is used on `Earth Gravity · EN → UK` while its translation is paused
- **THEN** the question reads "Stop the translation and remove “Earth Gravity · EN → UK”?", nothing changes before the answer, and after "Stop and remove" the run ends, the project is removed and no storage write fails

### Requirement: Translate a book into another language without importing it again

WHEN "Translate into another language" is used, the application SHALL ask for the language and the project name (required for a used pair), create a project on the already imported book that uses the currently chosen AI model, copy the brief and the Glossary (entries, kinds, genders, locked marks) with every translation emptied, never copy the translation memory, import nothing again and open the new project's brief.

**Source**: `design.md#d7--the-recurring-term-list-is-removed-whole`, `design.md#d16--titles-are-glossary-rows`. In plain words: the characters and places are the same in any language, so their list is kept; renderings and old translations would pull a new language wrong, so they are cleared. There is one list to copy now: titles are glossary rows and the recurring-term list is removed.

#### Scenario: A German copy of a Ukrainian project

- **WHEN** `Earth Gravity · EN → UK` has the glossary entry `Mira Holt` (character, female, locked) rendered `Міра Голт`, and a German translation is made
- **THEN** the new project has `Mira Holt` as a locked female character with an empty rendering, and the brief's other choices are copied

#### Scenario: Title rows are copied with empty renderings

- **WHEN** the Ukrainian project's Glossary holds the title row `warden` (title, locked) rendered `наглядач`, and a German translation is made
- **THEN** the German project has `warden` as a locked title with an empty rendering

#### Scenario: The current AI model is used

- **WHEN** the Ukrainian project used `gemma4:e4b`, `gemma4:26b` is the AI model chosen now, and a German translation is made
- **THEN** the new project uses `gemma4:26b`, and the dialog offers no choice of AI model

#### Scenario: The memory is not copied

- **WHEN** the Ukrainian project holds 300 remembered passages
- **THEN** the German project holds none

#### Scenario: Nothing is imported again

- **WHEN** `Create and open the brief` is used
- **THEN** the new project's Book Brief opens, and no `Reading…` bar is shown

#### Scenario: A used language is marked

- **WHEN** the language list is shown and Ukrainian is already used
- **THEN** it reads `Ukrainian — already in 1 project`

### Requirement: Disable model actions while a translation is at work

WHILE the run state is Translating, Pausing, Stuck call, Stopping or Waiting for the AI model, the application SHALL disable every other model action — Prepare names, Scan, Review, Translate, Fill in from the book — with the tooltip "Pause the translation first — BookLoom sends one model request at a time". WHILE the names pass runs, even hidden, Start translation SHALL wait with "Wait until the names pass ends".

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a local model answers one request at a time. These are the states in which BookLoom has a request out or sends one by itself; in every paused or ended state the model is free.

#### Scenario: A button explains itself

- **WHEN** the run state is Translating and the pointer rests on `Prepare names automatically`
- **THEN** the button is disabled and its tooltip reads `Pause the translation first — BookLoom sends one model request at a time`

#### Scenario: Waiting for the AI model locks them too

- **WHEN** the run state is Waiting for the AI model
- **THEN** `Prepare names automatically` and `Fill in from the book` are disabled with the same tooltip

#### Scenario: A paused state frees them

- **WHEN** the run state is Paused, Paused after an error, Stopped trying, Model missing or Stopped
- **THEN** `Prepare names automatically`, `Scan`, `Review`, `Translate` and `Fill in from the book` are enabled

#### Scenario: Start waits for the names pass

- **WHEN** the names pass is hidden at 53 % and Start translation is pressed
- **THEN** it is disabled with `Wait until the names pass ends`

### Requirement: Pin the run's banners above the content on every screen

WHILE a banner applies — the AI model is unreachable, a call is stuck, BookLoom gave up, the model is missing, welcome back, finished, or hidden work — the application SHALL show it in a slot between the toolbar and the scrolling content, on every screen, with "Go to Translating" where useful. The "Cannot start yet" banner SHALL be shown only on Names & style and Translating and SHALL never be raised for a missing target language.

**Source**: `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `research/ui-audit-shell-dialogs.md#defects` (D-06). In plain words: a model program that went away matters whichever screen the person is on, and a banner inside a scrolled page can be missed. A start that is not possible yet is announced only on the two screens of the run; on Import, Projects, Settings and Export it took a sixth of the window to say something nobody could act on there. Those two screens are locked while no target language is chosen, so a missing target can never be the reason shown there: that case of the banner is removed, and what is left is the missing AI model and a start the engine refused.

#### Scenario: A banner on another screen

- **WHEN** Ollama becomes unreachable while Settings is shown
- **THEN** the banner appears between the toolbar and the content of Settings and offers `Go to Translating`

#### Scenario: It does not scroll away

- **WHEN** the content below the banner is scrolled to its end
- **THEN** the banner stays in place

#### Scenario: No banner for a missing target language, the Book Brief marks it

- **WHEN** `notes.txt` is opened and its brief has no target language, and Import, Book Brief, Export, Projects and Settings are shown one after another (Names & style and Translating are locked)
- **THEN** none of them shows "Cannot start yet — no target language is chosen."; the Book Brief marks its target box "Required: choose the language to translate into.", and `Translate automatically` on Import asks for it

#### Scenario: A missing AI model is named only where Start is

- **WHEN** a project is open and no AI model is chosen
- **THEN** Translating and Names & style show "Cannot start yet — no AI model is chosen." with `Open settings`, and Import, Export, Projects and Settings show no such banner, while the title-bar chip `No AI model` and the navigation footer stay red on every screen

### Requirement: Show each of the sixteen run states the same way everywhere

The application SHALL put a project in exactly one of sixteen run states — Ready, Ready to continue, Cannot start yet, Translating, Pausing, Paused, Waiting for the AI model, Paused after an error, Stopped trying, Model missing, Stuck call, Stopping, Stopped, Finished to review, Finished nothing to review, Failed — and the title bar's text, the AI-model chip's colour, the toolbar, the banner and the live line SHALL follow that state.

**Source**: `design.md#d5--one-number-for-no-translation-shown-before-export`, `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `research/ui-audit-shell-dialogs.md#defects` (D-06). In plain words: one table, not a separate idea of "state" on each screen. If the title bar, the toolbar and the banner all read the same row, they cannot disagree. A Finished state that holds segments with no translation says how many ("Name the segments with no translation in the Finished state").

#### Scenario: Ready

- **WHEN** a project has no progress
- **THEN** the title bar reads `Ready`, the chip is grey `AI model ready`, the toolbar offers `Start translation`, the live line reads `Nothing translated yet.`, and review and export are off

#### Scenario: Ready to continue

- **WHEN** a project whose stored run reads paused, with 74 of 142 segments done, is opened
- **THEN** the title bar reads `Ready · 51 % done`, the toolbar offers `Continue translation` and `Review (6)`, the banner reads `Welcome back — 74 of 142 segments are done.` and the live line reads `Continues at Chapter 2, segment 5.`

#### Scenario: Cannot start yet

- **WHEN** no AI model is chosen and Translating is shown
- **THEN** the chip is red `No AI model`, `Start translation` is disabled with a tooltip naming what is missing, and the banner reads `Cannot start yet — no AI model is chosen.` with `Open settings`
- **AND** on Import, Projects and Export the chip is red and no such banner is shown

#### Scenario: Translating

- **WHEN** a translation runs at 51 % with about 1 h 10 min left
- **THEN** the title bar reads `51 % done · about 1 h 10 min left`, the chip is blue `Model answering`, the toolbar offers `Pause`, `Stop` and `Review (6)`, the live line reads `Now translating: Chapter 2, segments 5–8`, review is read-only ("Pause to edit"), export is disabled and the computer is kept awake

#### Scenario: Pausing

- **WHEN** Pause was used and segments 5–8 are still in flight
- **THEN** the title bar reads `Pausing…`, `Pause` is disabled, and the live line reads `Pausing… segments 5–8 are translated again when you resume.`

#### Scenario: Paused

- **WHEN** a translation is paused at 51 %
- **THEN** the title bar reads `Paused at 51 %`, the chip is grey `Model idle`, the toolbar offers `Resume`, `Stop` and `Review (6)`, the live line reads `Paused. Segments 5–8 are translated again when you resume.`, review is editable and a partial export is allowed

#### Scenario: Waiting for the AI model

- **WHEN** Ollama cannot be reached and BookLoom retries by itself
- **THEN** the title bar reads `Waiting for Ollama`, the chip is red `Cannot reach Ollama`, the toolbar offers Pause (to stop trying by itself) and `Stop`, the banner offers `Try again now`, `Skip these 4 segments` and `Open settings`, and the computer stays awake

#### Scenario: Paused after an error

- **WHEN** the person paused the wait
- **THEN** the title bar reads `Paused at 51 %`, the chip is red, the toolbar offers `Resume` and `Stop`, and the banner reads `Paused. Ollama could not be reached. Check that Ollama is running and this computer can reach it, then press Resume.`

#### Scenario: Stopped trying

- **WHEN** Ollama has not answered for 12 hours
- **THEN** the chip is red `Ollama: no answer for 12 h`, the toolbar offers `Try again now` and `Stop`, and the banner reads `Ollama has not answered for 12 hours — BookLoom stopped trying by itself.`

#### Scenario: Model missing

- **WHEN** the model `gemma4:e4b` was unloaded
- **THEN** the chip is red `Model missing`, the toolbar offers `Try again now` and `Stop`, and the banner reads `The AI model gemma4:e4b is not available — check that it is installed.` with `Choose another model…`

#### Scenario: Stuck call

- **WHEN** an attempt of a draft call whose time limit is 6:00 has had no answer for 3 minutes 40 seconds
- **THEN** the chip is amber `No answer for 3:40`, the toolbar is as for Translating, the banner reads `The model is taking longer than usual (3:40). BookLoom tries again by itself at 6:00. You do not need to do anything.`, and the call line shows the one clock `3:40 of 6:00`

#### Scenario: Stopping

- **WHEN** Stop was used and calls are still in flight
- **THEN** the title bar reads `Stopping…`, every toolbar action is disabled and the live line reads `Stopping… segments 5–8 are translated next time.`

#### Scenario: Stopped

- **WHEN** a translation is stopped at 51 %
- **THEN** the title bar reads `Stopped at 51 %`, the chip is grey `Model idle`, the toolbar offers `Continue translation` and `Review (6)`, and the live line reads `Stopped. Continues at Chapter 2, segment 5.`

#### Scenario: Finished with segments to review

- **WHEN** a translation finishes with 6 segments to review
- **THEN** the title bar reads `Finished`, the toolbar offers `Review (6)` and `Continue to Export`, the Translating screen shows `Translation finished. 6 segments need your review. You can export now and review later.` with `Review 6 segments`, export is on and the review desk opens by itself

#### Scenario: Finished with nothing to review

- **WHEN** a translation finishes with 0 segments to review
- **THEN** the banner reads `Translation finished. Nothing needs your review.`, the toolbar offers `Continue to Export` and the review desk does not open

#### Scenario: Failed

- **WHEN** a translation ends on an unexpected error
- **THEN** the title bar reads `Did not finish`, the chip is red `Error`, the toolbar offers `Continue translation` and `Review (n)`, and the banner reads `The translation stopped because of an error. Finished segments are saved.` with `Show details`

### Requirement: Call a model call stuck after a minute and show one clock

WHILE an attempt of a model call has had no answer for 60 seconds or more, the application SHALL show the Stuck call state, saying the model is "taking longer than usual", and SHALL show one clock: that attempt's elapsed time against that call's own time limit, for example "3:40 of 6:00".

**Source**: (Stuck call) (Call line), `docs/README.md#retired-specification-ids`. In plain words: a slow model should look slow, not broken. One clock, counting the attempt against its own limit, says how long it has waited and when BookLoom will try again, with no second figure to reconcile. It applies to every kind of call, a proofread call as much as a draft.

#### Scenario: One clock against the call's own limit

- **WHEN** a proofread call whose time limit is 4:00 has waited 1:30 on its attempt
- **THEN** the chip reads `No answer for 1:30` and the call line shows the one clock `1:30 of 4:00`

#### Scenario: Not stuck before a minute

- **WHEN** an attempt has had no answer for 59 seconds
- **THEN** the state is Translating and no stuck-call banner is shown, and at 60 seconds the state is Stuck call

#### Scenario: A new attempt starts its clock again

- **WHEN** the stuck attempt reaches its limit and BookLoom tries again
- **THEN** the clock restarts at `0:00` for the new attempt and the state returns to Translating until 60 seconds pass without an answer

### Requirement: Show technical details of a failure only on request

WHEN a failure is shown with a "Show details" or "Details for support" action, the application SHALL show a plain message first and the technical details in a section collapsed until the person opens it, with Copy details.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: the person needs to know what went wrong in a sentence, and the support person needs the code. Both get what they need without the first being buried under the second.

#### Scenario: An unreadable file

- **WHEN** `Broken.epub` cannot be read
- **THEN** the dialog reads `BookLoom could not read this file.` with `Details for support` collapsed, and `Copy details` after it is opened

### Requirement: Ask before leaving a screen while long model work runs

WHEN a person leaves a screen while long model work started from it is running, the application SHALL ask "Model work is running" with the choices Stay and Continue in background, and SHALL change nothing until the person answers.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: moving to another screen would otherwise leave a names pass writing into a screen nobody can see. The person decides whether to wait there or let it run on in the background, where its screen turns read-only.

#### Scenario: Leaving during the names pass

- **WHEN** the names pass is at 53 % and the Export entry is activated
- **THEN** the dialog `Model work is running` offers `Stay` and `Continue in background`, and the Names & style screen is still shown

#### Scenario: Continuing in the background

- **WHEN** `Continue in background` is chosen
- **THEN** Export opens, the chip `Names · 53 % · open` shows in the title bar, and the names pass keeps running

### Requirement: Find a project's book when its file is missing or changed

IF the book file of a project is missing or its content has changed when the project is opened, THEN the application SHALL offer "Find the book…", and SHALL accept a chosen file only when its content equals the stored book's. Otherwise it SHALL say "This is a different book" and change nothing.

**Source**: `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D10", `docs/README.md#retired-specification-ids`. In plain words: a book moved to another folder should not orphan its translation, but a different book must never be attached to someone else's saved work.

#### Scenario: The file was moved

- **WHEN** `Earth Gravity · EN → UK` is opened, `earth-gravity.epub` is no longer where it was, and an identical copy is chosen with `Find the book…`
- **THEN** the project opens and remembers the new location

#### Scenario: A different book is refused

- **WHEN** `velk-chronicle.fb2` is chosen instead
- **THEN** the dialog says `This is a different book` and the project stays closed

#### Scenario: Show book file on a moved book asks to find it

- **WHEN** `earth-gravity.epub` was moved away and "Show book file" is chosen in the row's ⋯ menu
- **THEN** no file manager is asked to show it, and the same question as at Continue asks the person to find the book

### Requirement: Let title-bar items give way by priority

WHILE the window is narrower than the title bar needs, the application SHALL hide the quality and review mode, the elapsed time and the speed below the wide class (1440 pixels), and the project name in a compact window (below 1040 pixels), keeping the state text and the AI-model chip.

**Source**: `docs/README.md#retired-specification-ids`. In plain words: a narrow window loses the least important items first, so the name of the state and whether the AI model is answering are never the ones to go.

#### Scenario: Items give way in a narrow window

- **WHEN** the window is 1200 pixels wide
- **THEN** the quality, elapsed time and speed are hidden and the name is shown
- **WHEN** the window is 1000 pixels wide
- **THEN** the name is hidden as well and the state text and the chip remain

### Requirement: Keep the computer awake while model work runs

WHERE the Automation setting "Keep the computer awake" is on, which it is by default, and WHILE the run state is Translating, Pausing, Stuck call, Stopping or Waiting for the AI model, or any other activity asks the model for text, the desktop application SHALL ask the operating system to keep the computer awake. It SHALL let it sleep again when the last such activity has ended and at exit, and a failure to keep it awake SHALL never fail the run.

**Source**: (the awake column) (Help line), `docs/README.md#retired-specification-ids`. In plain words: a sleeping computer translates nothing. A person can turn this off in Settings. Asking the operating system is not network traffic.

#### Scenario: A run keeps the computer awake until the person pauses it

- **WHEN** a run starts, waits for the AI model by itself for an hour, then is paused by the person
- **THEN** the operating system is asked to keep the computer awake from the start through the wait, and the request is released at the person's pause

#### Scenario: The setting is on by default

- **WHEN** the application is first started
- **THEN** Settings › Automation shows "Keep the computer awake" switched on

#### Scenario: Turned off, nothing is held

- **WHEN** the setting is switched off and a run starts
- **THEN** the operating system is not asked to keep the computer awake, and the Translating screen's help line reads "The computer may sleep while translating — turn on Keep awake in Settings."

#### Scenario: A long names pass keeps the computer awake

- **WHEN** a names scan runs for ten minutes with no translation run
- **THEN** the computer is kept awake throughout and is let sleep when the scan ends

#### Scenario: Pausing the run does not release an export's hold

- **WHEN** the run is paused by the person while an export still asks the model
- **THEN** the computer stays awake until the export ends

#### Scenario: An operating system with no way to keep awake

- **WHEN** a run starts on an operating system for which BookLoom has no way to keep the computer awake, such as Windows today
- **THEN** nothing is held, one warning line in the log says keep-awake is not available on this system, and the run goes on

#### Scenario: Exit releases the hold

- **WHEN** the application exits while the computer is being kept awake
- **THEN** the computer may sleep again

#### Scenario: A failure to keep awake does not fail the run

- **WHEN** the operating system refuses or fails the request to keep the computer awake
- **THEN** the run goes on

#### Scenario: Every activity that asks the model for text holds the computer awake

- **WHEN** a names or terms scan, a review or translation, a review retry, an export, a suggestion or the inference test asks the model for text
- **THEN** the computer is kept awake until that activity has ended

#### Scenario: The connection chip says the AI model is being retried

- **WHEN** the run waits for the AI model by itself
- **THEN** the AI-model chip reads `Cannot reach Ollama`

### Requirement: Move through the five workflow steps and start one run at a time

WHEN a person advances from a workflow screen, the application SHALL move to the next step, and every step SHALL remain reachable from the navigation column at any time once a project is open, except Names & style and Translating while the brief has no usable language pair. WHEN `Translate automatically` on Import, or "Start translation" on Names & style or Translating, is used while a start is offered, the application SHALL start a run and show Translating.

**Source**: `design.md#d21--defaults-instead-of-questions`, `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `research/ui-audit-shell-dialogs.md#defects` (D-06). In plain words: the numbering is a suggested order, not a wizard. While a run can be continued, Start translation only shows Translating, so two runs never begin side by side. A missing target language is asked for by the automatic translation on Import (see "Ask for the target language when the automatic translation is started without one"); the two other Start buttons are on screens that stay locked without one.

#### Scenario: Continuing from the book brief shows the next step

- **WHEN** a person continues from the Book Brief, step 2
- **THEN** Names & style, step 3, is shown and its entry is marked current

#### Scenario: Start translation starts the run

- **WHEN** `earth-gravity.epub` is open, the model `gemma3:12b` is chosen, and `Start translation` is used on Names & style
- **THEN** a run starts and Translating is shown with the run running

#### Scenario: Start translation with no model starts nothing

- **WHEN** no AI model is chosen and a project with the languages English → Ukrainian is open
- **THEN** `Translate automatically` on Import and `Start translation` on Names & style and on Translating are disabled with the tooltip "Choose an AI model in Settings › Providers, then start the translation.", a press does nothing, and no run exists

#### Scenario: A start that meets a provider error is shown on Translating

- **WHEN** `gemma3:12b` is chosen, Ollama is not running, and `Start translation` is used on Names & style
- **THEN** Translating is shown with the provider-error banner in its own words and no segment is drafted

#### Scenario: The steps that need the languages stay locked without them

- **WHEN** `notes.txt` is open with no target language
- **THEN** Import, Book Brief, Export, Projects and Settings can be opened from the navigation, and Names & style and Translating cannot ("Keep Names & style and Translating locked while no target language is chosen")

#### Scenario: Resuming a paused run continues it in place

- **WHEN** the run over `earth-gravity.epub` is paused at 55 % and `Resume` is used from the title bar or Translating
- **THEN** the same run continues where it paused, and no new run begins

#### Scenario: Continuing a stopped run begins a new one at the first pending segment

- **WHEN** the run was stopped with `ch12 · p03` the first pending segment, and `Continue translation` is used
- **THEN** a new run begins at `ch12 · p03` and every segment already decided stays decided

#### Scenario: A screen is reachable without walking the workflow

- **WHEN** a project is open and the Settings entry is activated directly
- **THEN** Settings is shown, without the Book Brief having been visited

#### Scenario: A start is offered when there is nothing to continue

- **WHEN** the project has no run, or its last run completed with segments still pending
- **THEN** `Start translation` is offered

#### Scenario: A failed run offers Continue translation

- **WHEN** the last run ended Failed at 51 %
- **THEN** the toolbar offers `Continue translation`, and no `Start translation`

#### Scenario: The run is started from the translating screen

- **WHEN** Translating is opened from the navigation with `earth-gravity.epub` open and `gemma3:12b` chosen, and `Start translation` is used on the toolbar
- **THEN** a run starts, and no workflow screen carries another control that starts one besides `Translate automatically` on Import and `Start translation` on Names & style

#### Scenario: No start is offered while a run can be continued or nothing is pending

- **WHEN** the run is running, paused, stopped, paused after an error or failed, or its last run completed and left nothing pending
- **THEN** the application offers no start

#### Scenario: Start translation while a run can be resumed starts nothing

- **WHEN** a run is paused and `Start translation` is used on Names & style
- **THEN** no second run begins and Translating is shown

### Requirement: Continue an existing translation and never call it a start

Resuming SHALL mean continuing a translation that already exists for the book. WHILE it is paused, Resume SHALL continue it in place; WHILE it is stopped, interrupted by a restart or failed, "Continue translation" SHALL continue the stage that still has work (Prepare, Translate or Proofread), keeping what is already decided. A continuation SHALL never be labelled "Start", and the title bar's control SHALL do exactly what the toolbar's control of the same name does.

**Source**: FR-UI-01, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d2--the-runs-three-stages-and-the-quality-dial`, `docs/README.md#retired-specification-ids`. In plain words: Start is for a book with nothing done; Resume and Continue always carry something on. A person who closed the application overnight sees Continue translation and "Ready to continue", not a button that suggests starting over, and the run picks up the stage that was not finished, whether that is drafting or the second reading.

#### Scenario: The title bar's Resume does what the screen's does

- **WHEN** the run over `earth-gravity.epub` is paused and `Resume` is used on the title bar
- **THEN** the paused run continues, exactly as the toolbar's `Resume` does

#### Scenario: A reopened project says Continue

- **WHEN** a project with 74 of 142 segments done is opened after a restart
- **THEN** the toolbar offers `Continue translation` and nothing is labelled `Start`

#### Scenario: Continue picks up the stage with work left

- **WHEN** a project whose 142 segments are all drafted but whose proofread of 6 marked windows stopped after 2 is opened after a restart
- **THEN** the toolbar offers `Continue translation` and the run continues with the Proofread stage

#### Scenario: Resume is not offered while the run is running

- **WHEN** the run over `earth-gravity.epub` is running
- **THEN** no Resume control is offered, and none labelled `Start`

#### Scenario: Resume for a paused run, Continue translation for a stopped one

- **WHEN** the run is paused, paused after an error, or stopped
- **THEN** `Resume` is offered on the toolbar and the title bar for the first two, and `Continue translation` for a stopped run

### Requirement: Show the run's stage on the Translating summary strip

WHILE a run is at work, the Translating summary strip SHALL show the stages Prepare, Translate and Proofread with the stage in work marked; at Max the Proofread chip SHALL name the round in work, and at Fast the Proofread step SHALL read "marks for review, no model calls".

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d2--the-runs-three-stages-and-the-quality-dial`, `docs/README.md#retired-specification-ids`. In plain words: a run now has three stages, and a person watching must know which one is going and, at Max, how far the second reading of the book has got. At Fast, Proofread makes no model call, and the strip says so rather than leaving a bare stage that never moves.

#### Scenario: The stage in work is marked

- **WHEN** a Balanced run has finished drafting and is proofreading marked windows
- **THEN** the strip shows `Prepare`, `Translate` and `Proofread` with `Proofread` marked as the stage in work

#### Scenario: Max names the round

- **WHEN** a Max run is reading the whole book a second time
- **THEN** the Proofread chip reads `Proofread · round 2 of 2: whole book`

#### Scenario: Fast makes no proofread call

- **WHEN** a Fast run reaches its Proofread step
- **THEN** the step reads "marks for review, no model calls"

#### Scenario: Prepare comes first

- **WHEN** a run has just started and is preparing the book (the style sheet, the brief suggestion and the names)
- **THEN** `Prepare` is marked

### Requirement: Show a proofread window as a live-card row with its verdict

WHEN the Proofread stage reads a window of paragraphs, the live card SHALL list it as a row such as `window ¶40–¶42` whose detail shows the text before, the text after and the verdict, kept, proposed, rejected or unchanged, with the reason in words.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d15--the-proofread-stage-deferrals-and-proofread-marks`, `docs/README.md#retired-specification-ids`. In plain words: Proofread may rewrite a few paragraphs, and a person must be able to see what changed and why an edit was kept or turned down, in the same place as the draft calls.

#### Scenario: A kept edit

- **WHEN** the window of paragraphs 40 to 42 was proofread and the gender ending of a verb was fixed
- **THEN** the row `window ¶40–¶42` shows the text before and after and the verdict `kept: gender ending fixed`

#### Scenario: A rejected edit

- **WHEN** a proofread rewrite of the same window added the Russian word `что` and the never-worse gate turned it down
- **THEN** the row shows the verdict `rejected: added a Russian word «что»` and the text after is the text before

#### Scenario: Unchanged and proposed

- **WHEN** the model returned the paragraphs as they were, and in another window the edit waits for the person
- **THEN** the first row shows `unchanged` and the second `proposed`

### Requirement: Show a figure the engine did not report as a dash

WHERE a call's time to first token, prompt-reading time, cached share or speed was not reported by the engine, the application SHALL show `–` in the live card, the call detail and the progress dialog, and SHALL NOT show 0 or count it in an average.

**Source**: `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d23--timings-interactive-callers-and-the-model-name-filter`, `docs/README.md#retired-specification-ids`. In plain words: some servers report no time to first token. Showing 0 would make them look instant and would pull every average down, so a missing figure stays visibly missing.

#### Scenario: A call without a time to first token

- **WHEN** the call detail of a draft call answered through Ollama's OpenAI-compatible route is opened
- **THEN** its time to first token reads `–`

#### Scenario: A reported figure is shown

- **WHEN** LM Studio reports a time to first token of 0.21 seconds
- **THEN** the call detail shows 210 ms

#### Scenario: A missing figure is left out of the average

- **WHEN** three calls reported 200 ms, 400 ms and nothing
- **THEN** the average time to first token reads 300 ms, from the two calls that reported it

### Requirement: Name the recommended model on the empty Projects screen

WHILE no project exists, the Projects screen SHALL show a line that advises choosing the largest model the computer can run, says that which model is best depends on the languages, and names one model as a suggestion for the computer's memory with its pull command as text; it SHALL NOT run the command.

**Source**: `research/review-digest.md#owner-decisions`, `research/review-digest.md#f1--the-model-sets-the-quality-ceiling`, `design.md#d21--defaults-instead-of-questions`. In plain words: a new person does not know which model fits their computer. What was measured is that a larger model translates better; which large model is best depends on the languages — gemma4 did well for Ukrainian, another family may do better for another language — and BookLoom holds no measurements per language, so it gives no table of models by language. The line therefore recommends size, names gemma4:26b only as a suggestion that did well for Ukrainian, and leaves the download to the person. Which memory fits which suggestion is the settings capability's rule.

#### Scenario: A 16 GB computer

- **WHEN** the application starts for the first time on a computer with 16 GB of memory
- **THEN** the line reads "This computer has 16 GB. Choose the largest model it can run: a larger model translates better, and which one is best depends on the languages. A suggestion that fits: gemma4:e4b (`ollama pull gemma4:e4b`). gemma4:26b did well for Ukrainian and needs 24 GB."

#### Scenario: A 32 GB computer

- **WHEN** the first launch happens on a computer with 32 GB of memory
- **THEN** the line reads "This computer has 32 GB. Choose the largest model it can run: a larger model translates better, and which one is best depends on the languages. A suggestion that did well for Ukrainian: gemma4:26b" followed by the `ollama pull` command, as text, with the exact tag the suggestion holds for it

#### Scenario: Nothing is pulled

- **WHEN** the line is shown
- **THEN** BookLoom starts no download

#### Scenario: A list of projects hides the line

- **WHEN** at least one project exists
- **THEN** the line is not shown

### Requirement: Answer Enter, Escape and Tab alike in every dialog

WHILE a dialog is open, the application SHALL keep Tab inside it, SHALL run the footer's main button on Enter (Ctrl or Command with Enter inside a text area, and everywhere in the review desk, whose main button decides a segment and so runs only on Ctrl or Command with Enter), and SHALL close it on Escape. On a progress dialog Escape SHALL hide long work and cancel short work; only the export dialog's Cancel button SHALL ask "Cancel the export?". Only About SHALL close on a click outside it.

**Source**: owner answer of 2026-10-20 recorded in `openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/design.md` "D1", `openspec/changes/archive/2026-11-12-redesign-translation-pipeline/design.md#d16--export-validates-and-writes-with-no-model-call`, `docs/README.md#retired-specification-ids`. In plain words: a person at the keyboard should be able to answer any dialog without finding the mouse, and Escape never loses long work: it only puts it out of the way. The export no longer has a last check to hide, so the only long work Escape hides is the names pass.

#### Scenario: Enter presses the main button

- **WHEN** `Stop translating?` is shown and Enter is pressed
- **THEN** the main button of its footer is activated

#### Scenario: Plain Enter in the review desk decides nothing

- **WHEN** the review desk is open on `ch5 · p12` with a row of its list focused and Enter is pressed
- **THEN** no segment is accepted, and Ctrl+Enter (Command+Enter on macOS) runs the desk's main button

#### Scenario: Enter in a text area adds a line

- **WHEN** the cursor is in the note field of a dialog and Enter is pressed
- **THEN** a new line is added, and Ctrl+Enter (Command+Enter on macOS) activates the main button

#### Scenario: Escape hides long work

- **WHEN** the names pass's progress dialog is showing and Escape is pressed
- **THEN** the dialog is hidden, the names pass keeps running, and the activity chip in the title bar shows it

#### Scenario: Escape cancels short work

- **WHEN** the progress dialog of `Fill in from the book` is showing at step 3 of 6 and Escape is pressed
- **THEN** the work is cancelled, the dialog closes and nothing is written to the brief

#### Scenario: Focus stays in the card

- **WHEN** Tab is pressed on the last control of a dialog
- **THEN** focus moves to the first control of the same dialog

#### Scenario: A click outside closes About only

- **WHEN** the scrim outside the open About dialog is clicked, and then outside an open `Stop translating?` dialog
- **THEN** About closes and `Stop translating?` stays open

### Requirement: Ask for the target language when the automatic translation is started without one

WHEN `Translate automatically` is pressed on Import while the open project's brief has no target language, the application SHALL start nothing and SHALL show the dialog "Translate into which language?" with the brief's language list without the source language, Cancel, and `Start translation`, which stays disabled until a language is chosen. WHEN it is confirmed, the application SHALL store the language as the brief's target and go on with the start as if it had been chosen before.

**Source**: `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d21--defaults-instead-of-questions`. In plain words: the target language is the one decision an automatic translation cannot guess. It is asked at the moment and place the person starts, not announced on screens where nothing can be done about it. Names & style and Translating stay locked until a target language is chosen, so their own Start buttons cannot be pressed without one: this dialog has one caller, the Import screen's action. The language is normally pre-filled from the last one used, so the dialog is rare.

#### Scenario: The question at the automatic translation

- **WHEN** `earth-gravity.epub` (source English) is open on Import with `gemma4:26b` chosen and no target language, and `Translate automatically` is pressed
- **THEN** the dialog "Translate into which language?" is shown, its list holds no `English`, and no run exists

#### Scenario: Confirming starts the run

- **WHEN** `Ukrainian` is chosen in that dialog and its `Start translation` is pressed
- **THEN** the brief's target is `uk`, the project is named `Earth Gravity · EN → UK`, Translating is no longer locked and is shown, and the start goes on to a running translation

#### Scenario: Cancel changes nothing

- **WHEN** Cancel or Escape is used in that dialog
- **THEN** the brief still has no target language, no run exists, Import is still shown and no banner is raised

#### Scenario: A language the book already has is not started here

- **WHEN** the same book already has the project `Earth Gravity · EN → UK` and `Ukrainian — already in 1 project` is chosen in the dialog
- **THEN** `Start translation` stays disabled and the dialog says "This book already has a project with these languages — choose them on the Book Brief, where it gets its own name."

#### Scenario: A missing model is still named

- **WHEN** no AI model is chosen, the brief has no target language, and `Translate automatically` is looked at on Import
- **THEN** it is disabled with the tooltip "Choose an AI model in Settings › Providers, then start the translation.", and no language dialog can be opened

### Requirement: Keep Names & style and Translating locked while no target language is chosen

WHILE a project is open and its brief has no target language, or its source and target languages are the same, the application SHALL keep Names & style and Translating greyed in the navigation with the tooltip "Choose the languages in Book Brief". WHEN a target language that differs from the source is chosen — on the Book Brief or in the dialog of the automatic translation — both steps SHALL open.

**Source**: `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`. In plain words: no step that needs the language opens before the language is chosen. Names cannot be given a spelling in a language nobody chose, and a translation cannot run into one. So the missing language is asked for where the person is — by the automatic translation on Import, or on the Book Brief — and never by a button on a screen that is locked.

#### Scenario: No target language

- **WHEN** `notes.txt` is open with the source `English` and no target language
- **THEN** `3 Names & style` and `4 Translating` are both unavailable with the tooltip "Choose the languages in Book Brief"

#### Scenario: A language chosen in the dialog opens both steps

- **WHEN** `Ukrainian` is confirmed in the dialog "Translate into which language?" for that book
- **THEN** `3 Names & style` and `4 Translating` are available and Translating is shown

#### Scenario: The same language twice

- **WHEN** the source and the target are both `English`
- **THEN** `3 Names & style` and `4 Translating` are both unavailable with that tooltip

### Requirement: Replace the shown name when typing starts in a choice box

WHEN a searchable choice box that shows a chosen value gains the keyboard focus, by Tab or by a click, the application SHALL select its whole text, so that the first typed character replaces the name instead of being inserted into it. A click in a box that already has the focus SHALL place the caret.

**Source**: `research/combo-box-behaviour.md#a-what-the-control-does-today-and-the-two-defects` (A.2), `research/combo-box-behaviour.md#c-proposed-contract-and-the-smallest-way-to-build-it` (rule 1). In plain words: the text in such a box is the name of a chosen value, not prose being edited. Typing "en" into "Find out from the text" used to give "Find out fromen the text" and an empty, dead list.

#### Scenario: A click, then typing

- **WHEN** the source-language box shows "Find out from the text", it is clicked, and `en` is typed
- **THEN** the box holds `en` and the list is narrowed by `en`

#### Scenario: Tab, then typing

- **WHEN** the focus moves into the target-language box showing `Ukrainian` by Tab and `pol` is typed
- **THEN** the box holds `pol` and the list shows `Polish`

#### Scenario: A second click places the caret

- **WHEN** the genre box has the focus and holds `solarpunk novella`, and the person clicks between `solarpunk` and `novella`
- **THEN** the caret stands there and nothing is selected

### Requirement: Open a choice box's list from the keyboard and move through it without choosing

WHEN the Down key or the arrow button is used on a closed searchable choice box whose text is empty or is the chosen value's name, the application SHALL open the whole list with the chosen entry marked and in view. WHILE the list is open, Down and Up SHALL move a highlight from row to row and SHALL change neither the text nor the chosen value, and any change of the text SHALL remove the highlight.

**Source**: `research/combo-box-behaviour.md#b-what-an-editable-type-to-filter-box-is-expected-to-do`, `research/combo-box-behaviour.md#c-proposed-contract-and-the-smallest-way-to-build-it` (rules 3–6). In plain words: this is what every platform's combo box does. Here Down used to choose the second row at once and close the list, and Down on a closed box did nothing.

#### Scenario: Down opens the whole list

- **WHEN** the target-language box shows `Ukrainian`, has the focus, and Down is pressed
- **THEN** the list opens with all 34 languages and `Ukrainian` marked and in view

#### Scenario: Arrows choose nothing

- **WHEN** `e` is typed into an empty target-language box and Down is pressed twice
- **THEN** the second listed row is highlighted, the list is still open, the box still holds `e` and no language is chosen

#### Scenario: Typing drops the highlight

- **WHEN** a row is highlighted and `n` is typed
- **THEN** no row is highlighted and the list is narrowed by `en`

#### Scenario: Nothing matches

- **WHEN** `zz` is typed into the target-language box
- **THEN** no list is shown and the box holds `zz`

### Requirement: Choose a listed entry by a click or by Enter

WHEN a row of a searchable choice box's list is clicked, the application SHALL choose that row whatever was chosen before. WHEN Enter is pressed, it SHALL choose the highlighted row; else the value the typed text names exactly (or, in a box that takes free text, the text itself); else the only listed row; and otherwise SHALL choose nothing and keep the text and the list. After a choice the box SHALL show the chosen name, close the list and offer the whole list again.

**Source**: `research/combo-box-behaviour.md#a-what-the-control-does-today-and-the-two-defects` (A.3, A.4), `research/combo-box-behaviour.md#c-proposed-contract-and-the-smallest-way-to-build-it` (rules 7, 8, 11, 13, 14). In plain words: a click on the one remaining row was ignored when the entry chosen before stood at the same row number, and Enter chose the first row even when several matched, or wiped the text when none did.

#### Scenario: A click on the only row

- **WHEN** the source-language box shows "Find out from the text", `eng` is typed and the one listed row `English` is clicked
- **THEN** the source language is `en`, the box shows `English`, the list is closed and holds every language again

#### Scenario: Enter on a single match

- **WHEN** `eng` is typed into the same box and Enter is pressed
- **THEN** the source language is `en`

#### Scenario: Enter with several matches chooses nothing

- **WHEN** `e` is typed into an empty target-language box and Enter is pressed
- **THEN** no language is chosen, the box still holds `e` and the list stays open

#### Scenario: An exact tag wins over a partial match

- **WHEN** `en` is typed into the target-language box, where several names contain "en", and Enter is pressed
- **THEN** the target language is `en`

#### Scenario: A highlighted row

- **WHEN** `Pol` is typed into the "Translate into" box of "Translate into another language", Down is pressed and then Enter
- **THEN** `Polish` is chosen

#### Scenario: Free text

- **WHEN** `solarpunk novella` is typed into the genre box and Enter is pressed
- **THEN** the genre is `solarpunk novella`

#### Scenario: Enter never clears the text

- **WHEN** `zz` is typed into the target-language box and Enter is pressed
- **THEN** the box still holds `zz` and nothing is chosen

#### Scenario: No failure reaches the window

- **WHEN** `English` is the chosen target, `e` is typed and the row `English` is clicked
- **THEN** `English` is chosen and no error is reported

### Requirement: Cancel an unfinished search in a choice box with Escape

WHEN Escape is pressed in a searchable choice box whose list is open or whose text differs from the chosen value's name, the application SHALL close the list, show the chosen value's name again (nothing when none is chosen), choose nothing, and SHALL NOT pass the key on, so a dialog holding the box stays open. WHEN there is nothing to cancel, Escape SHALL act as it does anywhere else.

**Source**: `research/combo-box-behaviour.md#c-proposed-contract-and-the-smallest-way-to-build-it` (rule 9). In plain words: Escape used to close the list and leave the half-typed text, which the next move of the focus then took as a choice: "eng" left behind became English.

#### Scenario: Escape restores the name

- **WHEN** the target is `Ukrainian`, `eng` is typed into its box, Escape is pressed and the focus is moved away
- **THEN** the box shows `Ukrainian` and the target is still `uk`

#### Scenario: A dialog stays open

- **WHEN** `Pol` is typed in the language box of "Translate into another language" and Escape is pressed once
- **THEN** the box is empty again and the dialog is still open; a second Escape closes the dialog

### Requirement: Give every dialog footer one main action on the right

Every dialog footer SHALL hold at most one filled main button and SHALL place it rightmost; the button that leaves without acting (Cancel, Close, Not now, Keep editing, or the choice that keeps things as they are) SHALL be the outlined secondary button to its left; an action that discards or deletes SHALL be the red outlined button, and red SHALL be used for nothing else. A dialog whose only button is Close SHALL show it as the outlined secondary button.

**Source**: `research/ui-audit-shell-dialogs.md#cross-dialog-inconsistencies` (D-02, D-03, D-04), `research/ui-audit-settings.md#defects` (S-18). In plain words: the hand expects the confirming button in one place. Cancel had four looks, one dialog had its main button on the left, the leave guard had none, and a red Cancel beside "Apply to the brief" read as a destructive action.

#### Scenario: The leave guard

- **WHEN** "Save the changes to Ollama?" is shown
- **THEN** its footer reads `Keep editing` (outlined), `Discard` (red outlined), `Save` (filled), left to right

#### Scenario: Switching provider

- **WHEN** "Use LM Studio for the rest of this book?" is shown
- **THEN** `Keep Ollama` (outlined) stands left of `Use LM Studio` (filled)

#### Scenario: Cancel is never borderless or red on a finished result

- **WHEN** "Add glossary term", "Export complete" and the finished "Fill in the brief" dialog are shown
- **THEN** `Cancel`, `Close` and `Cancel` are outlined secondary buttons, and `Add term`, `Open book` and `Apply to the brief` are the filled ones

#### Scenario: Cancelling work in progress stays red

- **WHEN** the names pass is running in its progress dialog
- **THEN** its `Cancel`, which discards the pass, is the red outlined button

#### Scenario: A lone Close

- **WHEN** About is shown
- **THEN** `Close` is an outlined secondary button

### Requirement: Keep the banner slot as wide as the content below it

The banner slot SHALL end at the same right edge as the cards of the screen below it, at every window width and whether or not the content has a scrollbar, and the scrolled content SHALL start one card gap (14 pixels) below the slot, so no card slides under a banner's edge.

**Source**: `research/ui-audit-workflow.md#defects` (W-02, W-03), `research/ui-audit-shell-dialogs.md#defects` (D-07). In plain words: the banner was 8 to 20 pixels wider than everything under it, and scrolled cards came out from under it with no gap.

#### Scenario: Equal right edges

- **WHEN** Names & style shows the welcome-back banner at 1440 and at 1000 pixels of window width
- **THEN** the banner's right edge and the right edge of the first card are at the same x at both widths

#### Scenario: A gap under the banner

- **WHEN** the content of Export is scrolled by 200 pixels under a banner
- **THEN** the first visible card's top is clipped 14 pixels below the banner's bottom edge, not at it

### Requirement: Show whole lines and aligned pairs in the detail panes

A pane that shows prompt or reply text SHALL wrap it inside the visible width; a source and translation shown side by side SHALL start at the same top edge and, where both are boxes, be equally high; a pane limited to a number of lines SHALL be cut on a whole line; and the live card's segment list SHALL keep one width whether the run is going on or finished.

**Source**: `research/ui-audit-workflow.md#defects` (W-11, W-12, W-13, W-18, W-19). In plain words: prompt text ran under its own scrollbar, the English box of the review desk stood 6 pixels higher and up to 65 pixels taller than the Ukrainian one, the readable view showed the clipped top of a third line, and the segment list was 225 pixels wide while running and 375 after.

#### Scenario: Prompt text wraps

- **WHEN** the Detailed view shows a prompt whose longest line has 400 characters
- **THEN** no horizontal scrollbar is shown and the last character of every line is inside the box

#### Scenario: The review desk's two boxes

- **WHEN** the review desk shows a segment in English or in Ukrainian interface language
- **THEN** the source box and the translation box have the same top and the same height

#### Scenario: The segment list keeps its width

- **WHEN** Translating is shown at 1440 pixels while the run goes on, and again after it finished
- **THEN** the segment list has the same width both times

### Requirement: Name the segments with no translation in the Finished state

WHILE a project is in the Finished state and its export would write paragraphs in the source language for want of a usable translation (the number the `export` capability warns about), the application SHALL show that number in the title bar's state text, in the Translating screen's finished banner before the count of segments to review, and in the run-finished message, and SHALL say in the banner that an export writes them in the source language.

**Source**: `design.md#d5--one-number-for-no-translation-shown-before-export`, `research/review-digest.md#f12--finished-is-shown-for-a-book-with-untranslated-paragraphs`. In plain words: three measured novels ended "Finished" with 24, 5 and 1 paragraphs still in the source language, and the person learned it only from the dialog shown after the file was written. The word "Finished" must not hide them: the number is shown wherever the state is shown, and it is the same number the Export screen warns about.

#### Scenario: Finished with two segments that have no translation

- **WHEN** the translation of `Earth Gravity · EN → UK` completes with 6 segments to review, 2 of which hold no translation
- **THEN** the title bar reads `Finished · 2 not translated`
- **AND** the banner reads `Translation finished. 2 segments have no translation and will be exported in the source language. 6 segments need your review.` with `Review 6 segments`
- **AND** the run-finished message reads `Translation finished` with `2 segments have no translation` on its second line

#### Scenario: One segment uses the singular form

- **WHEN** 1 segment holds no translation and 1 segment needs review
- **THEN** the title bar reads `Finished · 1 not translated` and the banner reads `Translation finished. 1 segment has no translation and will be exported in the source language. 1 segment needs your review.`

#### Scenario: Finished with a translation for every segment

- **WHEN** the translation completes with 6 segments to review and export would write each of them with a translation
- **THEN** the title bar reads `Finished` and the banner reads `Translation finished. 6 segments need your review. You can export now and review later.`

#### Scenario: The number follows the review desk

- **WHEN** the person saves an edit for one of the 2 segments with no translation
- **THEN** the title bar reads `Finished · 1 not translated`

#### Scenario: A refused reply that export will write is not counted

- **WHEN** the translation completes with 2 FLAGGED segments that hold no machine translation, and the refused reply of one of them is fit for export to write
- **THEN** the title bar reads `Finished · 1 not translated`

#### Scenario: The words are in both languages

- **WHEN** the interface language is Ukrainian and 2 segments hold no translation
- **THEN** the title bar and the banner give the same number in Ukrainian words, with the plural form for 2

### Requirement: Start a translation without asking about the book

WHEN Start translation is pressed for a project that has a target language and a chosen model, the application SHALL start the run at once and SHALL show no question about names with a meaning, about who narrates or about characters' genders.

**Source**: `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`, `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `research/review-digest.md#f5--wrong-facts-from-prepare-go-into-every-later-call`, `design.md#d21--defaults-instead-of-questions`. In plain words: Start could show three cards in a row, and a forced male-or-female answer about the narrator was a coin flip that went into every request. "Not stated" is a complete answer the pipeline handles: nothing is held to a gender nobody stated. Whoever wants to answer does so on the Book Brief ("Who tells the story") and on Names & style (the Gender and Translation columns), before or during the run.

#### Scenario: Start with characters of unknown gender

- **WHEN** the glossary holds five characters named 5 times or more with no gender, the brief's narrator is first person with gender not stated, and Start translation is pressed
- **THEN** the run starts and no card is shown

#### Scenario: A missing target language still asks

- **WHEN** `Translate automatically` is pressed on Import with no target language
- **THEN** the dialog "Translate into which language?" opens ("Ask for the target language when the automatic translation is started without one"), and the run starts when a language is chosen, with no further question

### Requirement: Show the application's icon on its windows

The system SHALL give the main window, and the window that reports a failed start, the BookLoom icon in the sizes 16, 32, 48, 64, 128 and 256 pixels, so that the operating system shows it in the title bar and in the task bar where it draws a window's icon.

**Source**: `research/ci-and-release.md#d-packaging-facts` (Icons, gap 2), `design.md#d36--one-icon-source-under-modulesapp-the-window-gets-its-icon`. In plain words: today the running window has no icon of its own, so on Linux and Windows the title bar and the task bar show the toolkit's default picture even though the launcher file carries the BookLoom icon; a person then cannot find the app among open windows.

#### Scenario: The main window carries the icon in six sizes

- **WHEN** the application starts and its main window is shown
- **THEN** the window's icon list holds six images, `16×16`, `32×32`, `48×48`, `64×64`, `128×128` and `256×256` pixels
- **AND** each is the BookLoom tile on a transparent background

#### Scenario: The task bar shows the BookLoom icon on Linux

- **WHEN** the packaged application `BookLoom/bin/BookLoom` is started on a Linux desktop
- **THEN** the task-bar entry and the window's title bar show the BookLoom icon, not the default Java icon

#### Scenario: A failed start still shows the icon

- **WHEN** the application cannot open its database file `bookloom.db` and shows the start-failure message
- **THEN** that message window's icon list holds the same six images

### Requirement: Disable the start actions while no AI model is chosen

WHILE no AI model is chosen, `Translate automatically` on Import and "Start translation" on Names & style and Translating SHALL each be disabled, with a tooltip that names the missing model.

**Source**: `design.md#d21--defaults-instead-of-questions`, `design.md#d23--where-the-cannot-start-notice-shows-and-the-question-at-start`. In plain words: a start that cannot work is not offered, and the tooltip says what is missing so the person knows what to do next; this was the second half of "Move through the five workflow steps and start one run at a time".

#### Scenario: Start translation with no model starts nothing

- **WHEN** no AI model is chosen and a project with the languages English → Ukrainian is open
- **THEN** `Translate automatically` on Import and `Start translation` on Names & style and on Translating are disabled with the tooltip "Choose an AI model in Settings › Providers, then start the translation.", a press does nothing, and no run exists

### Requirement: Refuse other model work while hidden work runs

WHILE long model work runs in the background, other model work SHALL be refused with a message that offers "Show progress".

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: two jobs writing the same glossary would lose one of the two sets of changes, so the second is refused and the message offers the way to the first.

#### Scenario: A second job is refused

- **WHEN** `Fill in from the book` is used while the names pass is hidden
- **THEN** nothing starts and a warning message with `Show progress` is raised

### Requirement: Make Names & style read-only while the Prepare stage of a run works

WHILE the run's Prepare stage is at work, Names & style SHALL be read-only in the same way, with "Show progress" leading to Translating.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: the names step of a run writes the same glossary as a hidden names pass, so the same read-only rule holds there; the window cannot tell which Prepare step runs, so the whole stage counts.

#### Scenario: The Prepare stage of a run makes Names & style read-only

- **WHEN** a run's Prepare stage is at work, its names step has answered 25 requests, and Names & style is opened
- **THEN** Names & style is read-only under the banner `Names is running in the background`, `Show progress` opens Translating, and the screen is editable again when the Prepare stage ends

### Requirement: End hidden work without opening anything by itself

WHEN long model work in the background ends, the chip SHALL go and a message with "Review the results" SHALL appear; nothing SHALL open by itself.

**Source**: `research/review-digest.md#f11--the-windows-short-path-skips-the-models-brief-and-names-work`, `design.md#d20--prepare-steps-inside-the-run`. In plain words: the person decides when to look at the results; a dialog that opens by itself would interrupt whatever they are doing.

#### Scenario: It ends quietly

- **WHEN** the hidden names pass ends
- **THEN** the chip is gone, a message offers `Review the results`, and no dialog opens by itself

### Requirement: Open a book chosen while a project is open as a new project

WHEN a book is chosen for import while a project is open, whatever its run state, the application SHALL open it as a new project without asking, and SHALL never remove the open project.

**Source**: hand run 12.3, owner decision 2026-12-11 ("a new book always becomes a new project — never ask"), `docs/README.md#retired-specification-ids`. In plain words: the question "Open another book?" always had the same right answer, so it is gone; the earlier translation stays, saved, in Projects, and a translation is deleted only from Projects. The Import screen's side is book-import's ("Open another book as a new project while a project is open").

#### Scenario: A finished translation stays in Projects

- **WHEN** the translation `Earth Gravity · EN → UK` is finished and open, and `velk-chronicle.fb2` is dropped on Import
- **THEN** no dialog is shown, `velk-chronicle.fb2` opens as a new project and the window shows its own state (no run), and `Earth Gravity · EN → UK` stays in Projects, finished

#### Scenario: A paused translation stays paused

- **WHEN** the translation of `earth-gravity.epub` is paused and `velk-chronicle.fb2` is chosen
- **THEN** `velk-chronicle.fb2` opens as a new project and `Earth Gravity · EN → UK` stays in Projects, paused

#### Scenario: A running translation is stopped before the new book opens

- **WHEN** the translation of `earth-gravity.epub` is running and `velk.fb2` is chosen
- **THEN** Import shows "Stopping the run… velk.fb2 opens once it has stopped.", the run is stopped and waited for, and only then does `velk.fb2` open while `Earth Gravity · EN → UK` stays in Projects and can be continued later

#### Scenario: A book already stored is named, not imported

- **WHEN** `Earth Gravity · EN → UK` is open and `earth-gravity.epub` is dropped again
- **THEN** no dialog is shown, the verdict reads "Already in projects: Earth Gravity · EN → UK." and nothing is imported
