**Status:** Final (built clauses) / Planned (clauses marked so) **Owner:** architect **Audience:** architect, engineering (`:ui`), QA, UX **Last Updated:** 2026-10-19
**Cross-references:** `docs/spec_baseline/specification/mockups/ui-mockup.html`, `docs/spec_baseline/specification/mockups/README.md`,
`openspec/changes/archive/2026-10-27-finalize-ui-and-persistence/proposal.md`,
`docs/spec_baseline/specification/01_Product/01_FUNCTIONAL_REQUIREMENTS.md`, `docs/spec_baseline/specification/01_Product/09_THEMING.md`,
`docs/spec_baseline/specification/01_Product/11_NOTIFICATIONS_AND_ERRORS.md`,
`docs/spec_baseline/specification/00_Foundation/04_DESIGN_DECISIONS.md`

# UI Screens and States

This is the binding UI specification. `docs/spec_baseline/specification/mockups/ui-mockup.html` is the visual source of truth (DD-28)
and `docs/spec_baseline/specification/mockups/README.md` (cited below as "the mockup README") describes every screen, dialog, global
pattern (G1–G12), layout rule (L1–L10), word and run state of the target UI, and **how an agent builds and checks the JavaFX UI against the mockup** (its section "For AI agents": render the mockup in a browser, capture the app in the same state and size, compare screenshots, never port mockup-only elements); this document enumerates every screen,
state, dialog, toast, banner, and empty state, and maps each control to a concrete JavaFX control. Every UI story cites
the mockup via the P6 visual-reference pattern. **Binding acceptance is
scoped:** the mockup's **structure, looked-up tokens, and geometry** are gated in CI (headless TestFX/Monocle —
`04_Build_and_Release/06_TESTING_STRATEGY.md#ui-conformance`); **pixel fidelity** is a **nightly/on-demand**
tolerant-diff check, not a merge gate (`#visual-validation`). This document does not restate pixel values — those live
in the mockup. It realizes `FR-UI-*`.

**Status convention.** The mockup README is the target of the next change, *finish the UI and keep progress in SQLite*
(proposal `2026-10-19-ui-finalization-and-persistence.md`). A clause marked **Planned — UI finalization + SQLite**
(short form **Planned**) is that target and is **not built**; a clause marked **Built today** describes the app as it
runs now and is replaced by the Planned clause beside it when the change ships; an unmarked clause is built and
unchanged by the change. Nothing is saved across a restart today (ADR-0034); everything that needs the project store is
Planned.

## shell-and-navigation {#shell-and-navigation}

The application shell has a title bar, a left navigation grouped into Workflow / Application, a breadcrumb, a
toolbar-actions area, a content host, a busy (work) layer, a modal host with scrim, and a toast host. **Planned:** a
pinned banner slot between the toolbar and the content (`#shell-banners`, L3).

| Element            | JavaFX control                    | Notes                                                                                                                                                |
|--------------------|-----------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------|
| Window / stage     | `Stage` + root `BorderPane`       | `.root` carries theme tokens                                                                                                                         |
| Title bar          | `HBox`                            | Built today: product name, then the run status (only while a run exists, `#title-bar-run-status`), then the theme toggle. Planned: see `#title-bar-run-status` |
| Left navigation    | `ScrollHost` around a `VBox`      | Workflow (Projects, then five numbered steps, `#workflow-navigation`) and Application groups; 236 px wide (200 px in a compact window, L9; no icon rail), scrolls vertically when the window is short |
| Breadcrumb         | `Label`/`Breadcrumbs`-style bar   | Reflects current screen; Planned: "Workflow / Step · step n of 5" (`#shell-breadcrumb`)                                                              |
| Toolbar actions    | `ToolBar` / `HBox` of `Button`    | The one action bar (L2): each screen's main and run actions, always visible (`StepFooter` in `#shell-actions`)                                       |
| Banner slot        | `VBox` (`#shell-banners`)         | **Planned.** Pinned above the scrolling content; holds the run banners and the hidden-work banner (L3)                                               |
| Theme toggle       | `ToggleButton`                    | **2-state light↔dark quick-toggle** only; the tri-state selector including `system` lives in Settings → Appearance (`07_SETTINGS.md#appearance-tab`) |
| Content host       | `ScrollHost` around a `StackPane` | Hosts the active screen; scrolls when the screen is taller or wider than the window, and fits width and height so a growing list still fills it       |
| Work layer + scrim | `StackPane` overlay (`BusyHost`)  | Holds the progress dialogs of model work (`#busy-card`, G4), below the modal host                                                                    |
| Modal host + scrim | `StackPane` overlay (`ModalHost`) | For `Dialog`/`Alert`; above the work layer (G1)                                                                                                      |
| Toast host         | Native token-styled JavaFX nodes  | ok/info/warn/err, stacked in-shell at the bottom right (`#shell-toast-host`; G2, see `#toasts`)                                                  |

Smallest window: the stage's minimum is 960 × 640 as the outer window, title bar and borders included (the window opens
at 1024 × 700); the content area inside it is smaller by that decoration — about 944 wide with 8 px borders and about 612
high with a 28 px title bar. At that size every screen fits the width of the content area (proved for 944 × 600) and
every part stays reachable, scrolling vertically where the screen is taller: the navigation column and the content host
scroll rather than clip, every scroll pane is one `ScrollHost` (fitted to its width, a vertical bar whenever its content
is taller; a Settings tab holds its content in one, since a tab clips what it holds — `ScrollGuardTest`), and the wheel
reaches the last control of every catalogued screen, tab and dialog in English and Ukrainian at 944 or 960 by 600 or 640
(`ScreenScrollTest`), a count tile (`.stat`) keeps its 120 px minimum width, never narrower than its figure, and never shows an ellipsis for its caption or its figure, and a progress bar keeps its 9 px height (a progress bar's
own minimum height is zero, so the height is fixed in the stylesheet). The layout rules L1–L10 are in
`#layout-and-sizes`.

### Title bar run status {#title-bar-run-status}

**Built (task 5.8).** While no project is open (and no run exists), the title bar shows only the product name, the
theme toggle and About. While one is, it reads, left to right: product name · the **activity chip** of hidden work
(`ActivityChip`, for example "▬ Names · 53 % · open") · the project's name (`#shell-run-project`: the book's title up to
a subtitle, or the file name without its extension, then the language pair, "Earth Gravity · EN → UK") · the state text
of its run-state row (`#shell-run-state`, `#run-states`, for example "51 % done · about 1 h 10 min left") · the quality
dial and review mode (`#shell-run-mode`, "Balanced · Unattended") · while a run works, the **stage word** (plain title-bar text; the AI-model chip is the one pill) naming its
stage (Prepare, Translate or Proofread, with a tooltip saying what each does; it follows the run and disappears when the
run ends, and gives way last; `RunStatusBar` from `StageTracker`) · while translating, elapsed time and speed
(`#shell-run-elapsed`, `#shell-run-rate`, "9.4 tok/s" with its tooltip) · the **AI-model chip** (`#shell-run-connection`,
a state marker coloured by G11 — grey "AI model ready" / "Model idle", blue "Model answering", amber "No answer for
3:40", red "Cannot reach Ollama" (only when nothing answered), "Ollama reports an error" (it answered with an HTTP
5xx or a reply BookLoom cannot read), "Model missing", "No AI model", "Error"; its tooltip keeps the last answer, timeouts,
failures and speeds, and it opens Settings) · the one run control (`#shell-run-control`), which is the toolbar's Pause or
Resume of the same row with the same label ("Try again now" when the run stopped trying or the model is missing,
"Continue translation" once stopped, shown unavailable while pausing or stopping, absent when ready, finished or failed).
`RunStatusBar` reads the row from `RunStateSource`, the same row the toolbar and the banner read. Items give way by the
window's width class (L1): below the wide class (1440 px) the mode, the elapsed time and the speed are hidden, in a
compact window (below 1040) the name; the state text, the chip and the control always stay (`PriorityRow.dropBelow`,
`TitleBarGiveWayTest`). A
narrower title bar still shortens the name first and hides the speed, the mode and the elapsed time in that order
(`LayoutFitTest`). The project's name shows in the title bar, not in the sidebar (G6).

### Background work and the progress dialog {#busy-card}

Every background operation is registered as an activity with a title, a start time, optional progress (a fraction, a
step, key/value details and a time left) and, when it can be stopped, a cancel. Work the window waits for is
**blocking**: opening and inspecting a book, preparing a run, the export, the glossary's model
scan and review, the Book Brief's style suggestion, the file-name suggestion, the provider's inference test and a
review retry. The translation run itself, the model listing, the connection check and structure checks are not.

While a blocking activity runs with its dialog shown, the work layer (`#shell-busy-host`) fades in (160 ms) — after
400 ms, so work that ends at once never flashes it — over a scrim (`#shell-busy-scrim`) that swallows clicks, and no key
reaches the window behind it. Short work also disables the navigation column and the toolbar actions, and the navigator
refuses every navigation; long work (the names pass, the export) does not lock them, so leaving its screen asks "Model
work is running" (Stay · Continue in background). Tab stays in the dialog; it goes when the work ends. The layer sits
between the frame and the dialog layer, so an error dialog or a question that arrives meanwhile is shown above it, and
the progress dialog keeps its state underneath.

The work layer holds the **progress dialog** (`control/ProgressDialog`, root id `#busy-card`, XL size), one pattern for
all model work (mockup README, G4); no second OS window exists except the native file choosers (G1;
`control/ModelCallsWindow` is removed). Each activity keeps its dialog and `state/ProgressDialogModel` until it ends,
and the tracker's changes reach them at most ten times a second. The progress dialog is used by: Fill in the brief from
the book, Prepare names automatically and the Scan / Review / Translate card actions, Suggest a file name, Export · last
check before saving, and All calls (the translation's model calls). Its parts:

| Part | Content | Behaviour |
|---|---|---|
| Header | Title, purpose line, determinate bar | The bar counts every step of every task of the operation (G10); its tooltip says "n of N steps" |
| Figures line | "51 % · 26 of about 49 steps · Left about 1 min"; Detailed also shows elapsed, speed and task figures | Task and item counters live in the list rows ("25 of 30 requests"), not in the figures line |
| Simple / Detailed | Simple: one plain sentence for the selected step and Input \| Output in plain words. Detailed: adds the info grid (attempt, a clock against the timeout, first token, tokens, speed), the call kind code and the parsed prompt (G5) | Opens in Detailed when **Show technical details** is on (G12) |
| Follow current step | Switch | On: the list selects the step the work is on. Only a person's click or key turns it off |
| Left list | Steps or items in groups, each with a state marker (G11) and one result line; the list and the detail are the two panes of one split, each keeping its rows 10 px from its border, with one 1 px divider line between them | Finished steps stay selectable with their data; a step not started says so |
| Requests of a stage | Under the selected stage row (the names pass and every work that plans stages), the stage's requests as a compact list of fixed-height lines: "Request 3 · answered · 0:04 · 36.4 tok/s", "Request 4 · waiting 0:12 · attempt 2/2", "Request 5 · failed · 0:30", "Request 6 · stopped"; a request whose call is no longer kept says "done" or "failed". Each call belongs to the request announced just before it, so two calls in one 100 ms update are never swapped. The list follows the newest request, keeping a request on show for 1.5 s after its reply so the answer can be read; choosing a line shows that request in the detail pane and turns follow off | Replaces the single "last request" a stage row showed |
| What a request asked and read | A call about no segment (names, kinds, readings, suggestions, term choice and review) says **what it asked** the moment it goes out (Simple: one line per name or term under a heading in the stage's own words — "Names asked about", "Terms asked about", "Names to render", "Book passages read", "Paragraphs checked", "Text summarized", "Book details sent"; a call about segments keeps "What it reads") and, once the reply is parsed, **what the reply was read as** beside each line (under "Model's reading", "Model's answer", "Suggested renderings", "Model's suggestion", "Model's verdict", "Summary" or "Suggested name"; `Faquarl → male, character`; a line the reply gave nothing for says "no answer"). Every inference call of a dialog (names pass, glossary, recurring terms, brief, file name, summary, word check) says what it asked. Detailed adds the call line, clock, tokens and speed, the prompt and reply views, and two collapsed JSON blocks with Copy: **Request as sent (JSON)**, shown as soon as the request goes out, and **Reply as received (JSON)**, shown once it is answered; both laid out with indentation, with no header or credential. Simple never shows them. A stage's request list reads "Request 2" while the stage runs and "Request 2 of 5" once it has ended; after a reply the next request is followed after a 1.5 s hold | A stage that sent requests never says "This step made no model call" |
| Footer | Left: **Continue in background** (long work only) and one line saying what Cancel does ("Cancel writes nothing."), shown only while the work can be cancelled (work that cannot, such as opening a book, says "This work cannot be stopped; it ends by itself." under the title instead). Right: Cancel, then the result action | The export pass also offers **Write the file now** |

**Continue in background** is offered only for long work — the names pass and the export pass; short work (brief
suggestion, file name, tests) cannot be hidden. Hiding collapses the dialog into the title bar's activity chip; a click
on the chip reopens the same dialog with its state. While work is hidden, the screen it writes to is **read-only**
behind a banner ("Names & style work is running in the background", then "This screen is read-only until it ends, so its results and your edits do not overwrite each other." and a Show progress button), and other model work is
refused with a toast offering "Show progress". When it finishes, the chip goes and a toast with **Review the results**
appears; nothing pops up by itself. A press of Cancel disables the button until the work ends; work that cannot be
stopped shows no Cancel and says so. Esc hides long work, the export included, and cancels short work;
only the export's Cancel button asks first ("Cancel the export? No file is written.").

### Start and Resume {#start-and-resume}

**Start** begins a new run at the first pending segment. It is offered only by the Names & style screen's
`Start translation` action (`#screen-names-and-style`) and by the Translating screen's own start control
(`#screen-translating`), and only when the project has no run yet, its last run completed with pending segments left
(for example after an "Also translate" switch was turned on once the run had completed), or its last run failed.
While a run can be resumed instead, `Start translation` starts nothing — it only navigates to Translating, where
Resume is offered.

**Resume** continues the book's one run. From **Paused** or a **provider error** it continues in place, at the
segment it left off on. From **Stopped** it begins a new run at the first pending segment, because a stopped run
re-enters at the first pending segment rather than mid-chunk.

**Planned wording** (mockup README, Run states): the toolbar labels are **Start translation**, **Continue translation**,
**Pause**, **Resume**, **Stop** and **Try again now** (the one retry verb); the table in `#run-states` says which is
offered in each state. Pause is a break inside this translation (segments in flight are translated again on resume);
Stop ends translating for now. Both keep everything, and Stop is a secondary (not red) button.

### Workflow navigation {#workflow-navigation}

The left navigation's **WORKFLOW** group numbers its five steps — **1 Import, 2 Book Brief, 3 Names &
style, 4 Translating, 5 Export** — each showing a done mark (number, or ✓ when done) once its work is complete, under an
uppercase heading. The **APPLICATION** group (also an uppercase heading) lists Settings; **Planned:** the WORKFLOW group
also lists **Projects** above the steps (the mockup README, Window chrome), and Projects gets a screen
(`#screen-projects`). **Built today:** Projects is an inert entry — it is listed but has no screen yet, so "Continue"
skips it. Every workflow step — Import, Book Brief, Names & style, Translating, Export — has a live screen; Review is
not a step (G7): it is a dialog, the review desk (`#screen-review`). The
navigation footer is described in `#navigation-footer`.

**Step gating.** A step opens only when what it needs exists. Import and Settings are always open. Book Brief,
Names & style, Translating and Export are **locked** while no book is open (`Open a book first`); Names &
style and Translating are also locked while the source or target language is unset or the two are the same (`Choose the
languages in Book Brief`). Export needs only a book, because a stopped or running book can be exported at any time. A locked entry is
drawn muted (`nav-item-locked`) but stays clickable: the click is refused with no message (a toast is not raised for it), and
its hover text states the reason. Every route to a screen — the column, Back and Continue — goes through the same
refusal. While Continue on Book Brief cannot be pressed, a line beside it names what is missing, because a disabled button
shows no hover text. Book Brief is marked done once Continue was pressed with usable languages, or a run exists;
Translating is also marked done for a stopped or failed run with no segment left undecided.
**Planned (G6):** without an open project, steps 1–5 are greyed and unclickable, with a tooltip and the hint "Steps
unlock when a project is open"; Projects and Settings stay available (`NavColumn` + `StepLocks` / `StepAvailability`).

### Navigation footer {#navigation-footer}

**Built (task 5.8).** The navigation column's footer (`#nav-footer`) reads "AI program · model", for example `Ollama ·
gemma4:26b`, with the tooltip "The one network destination: the AI program and model BookLoom sends its requests to." It
reads the same source as the title bar's AI-model chip (`RunStateSource`): `No AI model found` as a red state marker
when no program is selected or the look found none, `No AI model chosen` when a program is selected without a model — `Looking for an AI model…`, not red, while the look at the local programs runs or its "Which model
should BookLoom use?" question is open, and `No AI model chosen` after that question was answered Not now — and, while a project is open and the chip is red, the program and the chip's words (`Ollama ·
Cannot reach Ollama`).

P6 reference: match the shell chrome, nav grouping, and theme toggle in the mockup, except for the departures named
below. The mockup's "Mockup reference" group (Component library, Dialogs, Notifications and Run states pages) and its
dashed preview bars and mockup-only buttons are specimens for the designer and are not part of the application.

### Departures from the mockup {#shell-departures}

The mockup README is the target; until the next change ships, the build differs from it in these places (each closes
when the Planned clause ships), and differs on purpose in the rest:

- **Built today, closed by the change:** Projects has no screen; the work layer shows a small busy card with a separate
  Model calls window; review was a panel inside Translating (now the review desk dialog, 6.6a); run controls also sit in the title bar and the
  Translating screen; nothing is saved (no project store, no remembered settings);
  the Settings tabs hold a subset of the mockup's contents (`#screen-settings`).
- **The Structure step** — the mockup's older draft drew the book's structure as a step of its own; since 15i.U3 the
  Import screen shows the reading-order tree, its segments and the book's facts, so the workflow has five steps and
  Book Brief leads straight to Names & style (G7).
- **The per-node formatting pills on the structure tree** — formatting is reported for the whole book in the statistics card,
  not per node.
- **The import card's `valid` badge, "EPUBCheck passed"** — nothing validates a book beyond opening it; the round-trip and
  resource-id checks this build runs are its own checks, not EPUBCheck's.
- **The import screen's "Source language override" dropdown** — the source language is chosen on the Book Brief, not
  on Import (ADR-0037).
- **Toasts naming no requirement** — the mockup's toast text is illustrative; this document and
  `11_NOTIFICATIONS_AND_ERRORS.md` are the binding toast contract.
- **The preview-state switchers** — every screen shows its own live state, not a designer-only switcher between
  states.

### Hover explanations {#hover-explanations}

Every button, toggle, field, combo, segmented choice and table header a person can operate explains itself in a
tooltip that appears after 400 ms, wraps at 320 px and stays long enough to read. The text is a `<label key>.tip`
catalogue entry in both languages, set once through `Tips`, and it is also the control's accessible help. The bubble is
painted with the title bar's colour pair, so it is dark on the light block and stays readable on the dark one. A
disabled control shows none, because JavaFX delivers it no pointer events. The Names & style subtitle lists the three
things to do: fill Target, set Type and Gender, lock what must never change. **Planned (L8):** one-line text is cut with an
ellipsis and gets a tooltip only when it is cut (an `Overrun` helper on `Labeled`); long text wraps in detail panes and
dialogs; nothing important is hidden behind a hover.

## layout-and-sizes {#layout-and-sizes}

**Planned — UI finalization + SQLite.** The window minimum is 960 × 640 (`AppShellView`). JavaFX has no media queries,
so the rules are Java (mockup README, "Layout and sizes"):

| ID | Rule | JavaFX |
|---|---|---|
| **L1** | Width classes: compact < 1040 px · regular 1040–1439 · wide ≥ 1440, entered at the floor and kept until 16 px below it (at least the scrollbar width), for the **content area** (screens) and for the **window** (navigation column, title bar). Every width-dependent arrangement is decided in this one place, with one rule: the narrow form as soon as the width is below what the wide form needs, the wide form back only 16 px past it. No screen measures a width or holds a breakpoint of its own (`ResponsiveGuardTest`) | `LayoutClass`: hosts (the window root, the content host) carry pseudo-classes `compact` / `regular` / `wide`; `LayoutClass.of` / `follow` for a node's class, `isNarrow` for a content-driven decision (`TwoColumns`, `FormGrid`, the Brief's segmented choices); no logging in the listener |
| **L2** | The toolbar is the one action bar: Import → Continue · Translate automatically (or Go to Translating); Brief → Back · Continue; Names → Back · Start translation (or Go to Translating); Translating → Back · Pause / Resume · Stop · Review (n), or Start / Continue / Try again now by run state; Export → Back · ⬇ Export book, then Open folder · Open book; Projects → + New translation. In compact the Back label shortens to "‹ Back", the full label as tooltip | `StepFooter.claim()` mounts buttons in `#shell-actions` |
| **L3** | A pinned banner slot between the toolbar and the scrolling content holds the run banners (provider unreachable, stuck, gave up, model missing, cannot start, welcome back, finished) and the hidden-work banner. Run banners show on every screen while they apply, with "Go to Translating", except a finished run's (Translating only) and a start that lacks the AI model or was refused (Names & style and Translating only, `BannerView.Where`) | `VBox #shell-banners` in `AppShellView` above the `ScrollPane` |
| **L4** | Content caps: form and list screens (Projects, Import, Brief, Export, Settings) at 1320 px; prose and hints at 680 px; Translating and Names & style use the full width. Input widths by kind: number 120, name 360, URL or path 640, model 480 | `maxWidth` on a centred content column; `prefColumnCount` / `maxWidth` per field |
| **L5** | Screens that fill the window: Translating (the live panel), Import (the text browser, min 360 px high), Names & style (the two tables); they grow to the window height instead of scrolling inside a scroll | A `fills-viewport` style class opts out of the `minHeight = USE_PREF_SIZE` that `AppShellView.showContent` applies |
| **L6** | Never stacks, list \| detail splits: the live panel (list 240 px … 34 %), the review desk and progress dialogs (list 220 px … 30 %), Settings › Providers (list 240, or 200 in compact). In compact, Detailed Input \| Output stacks inside the detail pane | `SplitPane` with divider positions and minimum sizes |
| **L7** | Stacks in compact: Names & style's two cards; the Import browser (Chapters \| Segments on top, Text below, 200 px); two-column card rows (Brief, Export, Settings › Storage); four tiles go 2 × 2. A pair stacks whenever its area is narrower than the class it is built for **or** its width is below what its content needs side by side — two equal columns as wide as the wider column's minimum width plus the gap, or, for a main column with a side column (Export's side files), the main column's minimum, the gap and the side column's preferred width — so no control that cannot shrink (a segmented choice, a button) is cut in any language; it goes back side by side only 16 px past that width. The provider form's labelled rows put each label above its control the same way when the label column and the widest control do not fit | `TwoColumns` (equal, or `withSideColumn`), `FormGrid` |
| **L8** | Truncation: one-line text is cut with an ellipsis and gets a tooltip only when it is cut; long text wraps in detail panes and dialogs. A button never gives way to the text beside it (Rename… beside a long project name keeps its words; the name is cut, with its tooltip), a segmented choice puts its labels on two lines before it would be cut, and a stat tile's caption wraps | `Overrun` helper on `Labeled`; `minWidth = USE_PREF_SIZE` on buttons in a row |
| **L9** | Nav width 236 px, or 200 px in a compact window (below 1040 px); no icon rail | CSS `.root:compact .shell-nav` |
| **L10** | Ukrainian labels are about 26 % longer: every fit test (title bar, toolbar, dialog footers, segmented controls in narrow panes) also runs under `uk`. Every screen state and dialog is checked at the content widths 944 (the 960 window), 1000, 1040, 1100, 1250, 1440, 1700 and 1920: no control runs past the viewport that clips it or past its card, no button or segmented choice is narrower than it asks, and no cut one-line text lacks a tooltip holding its words | `LayoutFitTest` (it absorbed the former title-bar fit test), `ScreenFitTest` and `DialogFitTest` over `FitProbe`, in `en` and `uk` |

Built today: every pair is a `TwoColumns` built for a class (Names & style wide; the Brief, Import, Export, Export's
title card, Settings › Generation and Storage, and the live call's prompt | reply regular) that also stacks while its
content does not fit (L7), and the fit checks of L10 hold at every width.

## global-patterns {#global-patterns}

**Planned — UI finalization + SQLite.** These apply to every screen (mockup README, G1–G12); the sections below cite
them by number.

- **G1 — Dialogs live in the window, on two layers.** The work layer (`BusyHost`) holds the progress dialogs (G4);
  `ModalHost`, above it, holds questions, confirmations, errors, the review desk, the provider tests and the forms. A
  question opened during work appears **above** the progress dialog. One card per layer: a dialog the person did not ask
  for (the review desk opening at the end of a run) **waits** until no dialog is open and no work is visible
  (`openWhenFree`, a `showWhenFree` queue in `ModalHost`). Focus is trapped in the card (Tab wraps); **Esc** closes a
  dialog (on a progress dialog it hides long work, asks first before losing an export, and closes short work); **Enter**
  (or Ctrl/⌘+Enter inside a text area) runs the footer's main button; only About closes on a click outside. Sizes:
  `.dialog` 480 px (a confirmation), `.wide` 720 px (a form or result), `.xl` min(1180, 92 % of the window) wide with a
  fixed min(820, 90 %) height so the footer never moves (progress dialogs, the review desk, the tests). Header (icon,
  title, one-line purpose, ✕) and footer (safe action first, main action last) are fixed; only the body scrolls, and an
  `.xl` body is fit to its height so a pane marked to grow reaches the footer. The first body line stands 16–18 px under
  the header's last line on every card (header bottom padding 4 px, body top padding 14 px, no divider). One
  footer rule: at most one filled main button (`btn-primary`), rightmost; Cancel, Close, Not now, Keep editing and the
  other keep-as-is answers are the outlined `btn-secondary` to its left, a lone Close included; the red outlined
  `btn-danger-outline` is only for an action that discards or deletes — a progress dialog's Cancel while the work
  runs, and `btn-secondary` once it holds its answer. No second OS window except the native file choosers.
- **G2 — Toasts bottom-right**, newest at the bottom, at most 4; success and info stay 5 s, warning, error and toasts
  with an action 12 s; each has ✕; a toast may carry one action ("Review the results"); while a dialog or visible work
  is open its feedback is a line in its own footer, not a toast (`notify/ToastStack`, 16 px inset, 360 px wide).
- **G3 — Visible scrollbars:** 12 px, a `muted-2` thumb on a `surface-2` track (the navigation column `nav-fg-muted` on
  `nav-bg-2`), shown whenever content overflows, never overlay bars; one rule in `theme.css`; `ThemeScrollLinkBarTest`
  checks the thumb at 3:1 (FR-THEME-13).
- **G4 — The progress dialog** (`#busy-card`).
- **G5 — Parsed prompts and replies, in Detailed views only:** each message a card headed by its role (SYSTEM, USER)
  with part count, tokens and Copy; each prompt section collapsible; rule lists as bullets; name and term slots as a
  Term \| Rendering \| Note grid; preceding pairs as Source \| Translation; items as Id \| Segment \| Text; in detail
  panes `⟦gN⟧` marks are chips, in one-line rows they are left out (the full text with marks `⟦1⟧` is the tooltip), in
  editors they are protected text marks `⟦1⟧`; a JSON reply is an Id \| Segment \| Translation returned \| Result grid;
  "Raw messages, exactly as sent" and "Raw reply" are collapsed blocks with Copy (`PromptView`, `ReplyView`).
- **G6 — Workflow steps need an open project** (`#workflow-navigation`).
- **G7 — Five steps:** Import (with the book's text browser) · Book Brief · Names & style · Translating · Export. Review
  is a dialog.
- **G8 — No fixed, non-actionable rows:** no Accent row and no decorative text; each screen has at most one purpose
  line.
- **G9 — Two kinds of table.** Editable or sortable lists (Glossary, Recurring terms, Projects search results) are
  `TableView`s with every column resizable (`CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN`, minimum widths such as Term
  96, Kind 126, Forms its header's width while no row has a form (76 once one does), Translation 200, State 80,
  Gender 115, action 36), grid lines, a header that stays visible, **fixed
  row heights** (46 px; long lists stay virtualised), and a cell's key text never cut by something else in the cell; a
  changed row is marked by its **left edge**, never by a chip in the term cell, and the full text is in the tooltip.
  Read-only grids in dialogs (findings, reply items, breakdowns, Previous \| Translated) are bordered, non-resizable
  `GridPane`s whose text wraps.
- **G10 — Progress and time left count all the work** (`#progress-counting`).
- **G11 — State markers and one colour map.** Every state is an icon + word (Ikonli Feather); one colour per meaning
  everywhere (markers, chips, badges, the title-bar chip): grey = waiting, queued, idle; blue = working; green = done;
  amber = needs you or slow; red = failed or unreachable; sand = kept as is, skipped. "Waiting" means queued only; the
  model at work is "translating…" or "answering". Links are always underlined and use `--info-fg` (4.5:1 on every
  surface in both themes); the selected segment of a segmented control is selected from the first frame (before its skin exists) and gets a 2 px `--text-strong` bar besides the fill.
- **G12 — Simple first, technical details on request.** Main screens use plain words (`#words`); chunks, calls, tokens,
  attempts, rule codes and wire names appear only in Detailed views, in the Advanced folds, and when Settings ›
  Appearance › **Show technical details** is on. That switch is off by default and remembered; it makes every Simple /
  Detailed view open in Detailed, opens the Settings folds, and shows the technical lines. There is no third mode.

### Progress and time left {#progress-counting}

**Planned.** The unit is a **step**, counted over the whole operation (3 tasks × 3 items are 9 steps). For a translation
run: a step per segment draft, plus the chapter summaries and the Proofread windows the dial reads (a repair or a re-ask joins when it starts); a kept-as-is segment is a draft step done at once. For a
dialog: each step's items (requests, or 1 for a code step). Unknown counts are estimated and marked "about" until
known; work found on the way (the one repair after a failed check, or Fast's marks-only re-draft, a re-ask, a resend after a timeout) joins the total when it
starts, and the bar never moves back. **Time left** is the sum over step kinds of steps left × the measured time per
step of that kind, excluding pauses; a kind not run yet borrows the draft time scaled by its size; it is shown after 5
steps or 3 %, rounded, as "about …", and moves at most 10 % a minute. The bar and the title bar show the share of the
work ("51 % done"); text lines count segments ("74 of 142 segments done"); the two are never printed side by side as two
percentages; the bar's tooltip says "140 of 276 steps, checks included". **ⓘ How progress is counted** opens the
breakdown per kind of step (planned, done, measured time per step). The estimate before Start follows one rule
(design D3 "Estimates"): "about 2 h 21 min, measured on this model" when a run measured every kind of call the plan
makes on the chosen model; otherwise a range from its seconds per drafted segment marked "estimate from the model
test" or "estimate from an earlier translation"; no time and no relative cost when nothing was measured. **Built:** `state/ProgressLedger` counts every step of every kind and measures the time per kind
over the whole operation without pauses (it replaced `RunFigures.percent` and the 20-segment window of `RunClock`);
`StartEstimates` decides the estimate before Start, and its wiring to the quality card is group 6.3.

### Words {#words}

**Planned.** Segment stays the unit of text; every segment count's tooltip says "A segment is a paragraph, heading or
caption — one piece of the book's text." Main screens use the right-hand words of the mockup README's Words table:
"segments 5–8" for chunk/batch/call, "AI model" for provider in sentences (banners name the program, "Ollama"), "to
review" for flagged (buttons "Review (6)"), "worth a second look" for suspicious, "translated / fixed automatically /
left" for auto-accepted / repaired & accepted / remaining, "translated again alone" for fell back, "translation /
translating" for run, **"Try again now"** for Retry / Send again / Retry now, "Skip these 4 segments" (always the count),
"✦ Fill in from the book" for Suggest with model, "Text in other languages", "samples", "Spell in the target alphabet"
(by target language), "Picture descriptions", "Table of contents and chapter titles", "Copyright and edition notes",
The **Glossary**, **Recurring terms**, **Scan · Review · Translate** and **Locked** keep the
owner's names (15i.U5). Ukrainian follows the same rules: one idea per sentence, ICU plurals for every count, no
gendered past tense for "you". "Stay paused" is gone (the toolbar's Pause does it).

## screen-projects {#screen-projects}

Purpose: list existing projects and start a new one. **Built today:** the screen does not exist (the navigation entry is
inert). **Planned — UI finalization + SQLite** (new `screen/ProjectsView`, `ProjectsViewModel` over a `ProjectStore` port
in `:api`, SQLite adapter in `:persistence`):

| Control            | JavaFX control          | Behaviour                            |
|---------------------|--------------------------|----------------------------------------|
| Purpose line       | `Label`                 | "A project is one translation of a book. One book can have several — into other languages, or the same language with another AI model. Progress is saved as you go." |
| Search and filter  | `TextField`, segmented All / In progress / Finished | Searches books and projects; no hits: "No project matches 'xyz'." with [Clear search] |
| Project list       | `TableView` / card list, **grouped by book** | A book header (cover, title, file · format · segments, "n translations", **＋ Translate into another language**) and one row per project: name (a "named" chip if named, "open" for the open one), languages · AI model · quality, a bar with % and last opened, a status chip coloured by G11 (Translating in blue; Not started, Paused and Stopped in grey, as idle; Finished and Exported in green; Stopped by an error in red; planned: Cannot reach LM Studio), **Continue** or **Open**, ⋯ (Rename…, Show book file, Remove project…) |
| ＋ New translation | `Button` in the toolbar (list) or the empty state | Creates a project and opens Import |

Continue / Open opens the project at its step; a translation that was going waits paused (Ready to continue,
`#run-states`). If the AI model is missing or changed, the continue dialogs appear (`#dialogs-other`).

States: **populated** (grouped list), **search without a match**, and **empty / first launch** (`#empty-state-projects`):
"Translate a book on your own computer" with **How it works** in four steps (choose a book · check the languages · let
it translate · save the translated book; "your original file is never changed"), the **AI-model line** (found ✓ —
"AI model: Ollama · gemma4:e4b — ready ✓ (found on this computer when BookLoom first opened)" — or **No AI model
found**: "BookLoom could not choose an AI model by itself. Press Try again, or choose the AI program and model in Settings." with [Try again] and "I use another
program…", which opens Settings; while Try again looks, the line reads "Looking for an AI program on this computer…"
with Try again off, and when it finds nothing again it adds "Still nothing answered."), and **＋ New translation**.
The tagline under the title reads "Translate a book. Private when you use a local AI model." While no project exists,
a **recommendation line** follows by this computer's memory ("This computer has {GB} GB. Choose the largest model it
can run: a larger model translates better, and which one is best depends on the languages." and one suggestion: from 24
GB gemma4:26b with `ollama pull gemma4:26b-a4b`, under 24 GB gemma4:e4b, with a note that gemma4:26b needs 24 GB);
the command is text and is never run. The same line shows under the
model field and in the model-pick dialog, and every model picker (the Providers model list, the
model-pick dialog) has a **Filter models by name** field (`07_SETTINGS.md#models-tab`).

**First launch and the AI model (owner decision 13, planned).** On the first launch BookLoom looks **once, by itself**
for Ollama (`127.0.0.1:11434`) and LM Studio (`127.0.0.1:1234`) on this computer; if it finds one with models it creates
the provider and selects the only model, or asks which one when there are several. This is the one exception to "no
network call the person did not start": local only, once, no answer needed, degrading silently; every later check is
user-triggered (Settings tests, "Try again"). The exception is written in AGENTS.md, `.claude/rules/offline-and-privacy.md`,
`03_PRIVACY_AND_OFFLINE.md` (NFR-OFFLINE-05), DD-01 and ADR-0044.

Requirements: FR-NOTIF-05. P6 reference: Projects and Projects-empty.

### Project names {#project-names}

**Planned (PN).** A project is one translation of a book; the same book can be translated into several languages, or
into the same language more than once (another model, quality or thinking setting).

1. **Automatic name** `<book title> · <SRC> → <TGT>`, for example `Frankenstein · EN → UK`: the title is the metadata
   title before ":", or the file name; under "Find out from the text" the detected language is used, and until there is
   one the source code is left out; before a target is chosen it has no arrow: `Frankenstein · EN`, or only the title while the source is not known either.
2. **It follows the languages** while it is automatic (`nameOrigin` AUTO); a toast says when it changes. A typed name
   (USER) never changes.
3. **A language pair is unique per book** (same `Project.contentHash`) **unless the project is named.** Choosing a used
   pair (in the Brief, or in Translate into another language) opens **Same language pair**: the existing project with its
   AI model, quality and progress; **Open that project**; **Make a second <language> translation**, which needs a name
   of its own (the field starts empty, with suggestion chips `· 26b`, `· Max quality`, `· thinking low`, `· formal`,
   `· v2`). The primary button stays disabled until the name is filled in and unused; the error shows only after the
   first edit and the placeholder never equals an existing name.
4. **Names are unique** (trimmed, case-insensitive). A named project returns to its automatic name only when no other
   project of the book has the same pair.
5. **Where it shows:** Projects (with an "open" chip on the open one), the title bar, the remove and continue dialogs,
   and the label of side files, so exports of two projects with the same pair never collide (`earth-gravity.uk.md` and
   `earth-gravity.uk.26b-max.md`).

Dialogs: **Translate into another language** (Translate into, with a used language marked "already in n projects";
From, the book's source; project name; **Start from**: the brief · Glossary and Recurring terms with translations
emptied · optionally the latest project's AI model; "Create and open the brief"; nothing is imported again — the book
is reused by `contentHash`); **Same language pair**; **Rename…** (chips, uniqueness error, a typed name of at most 120
characters with no `/`, `\` or control character — each refused in its own line — "Use the automatic name again"); **Remove project…** (deletes this project's saved work only — never the book, the exported files or the
book's other projects; while its own translation is at work the question is "Stop the translation and remove …?" with
**Stop and remove**, and the run ends before anything is deleted). `Project` gains `name` and `nameOrigin`; a `ProjectNames` service in `:pipeline` builds the name
and reports a conflict as a typed result.

## screen-import {#screen-import}

Purpose: open a book, confirm what was detected and read the book's structure before going on.

| Control                 | JavaFX control                       | Behaviour                                                                                                                                                       |
|--------------------------|----------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Drop zone / file picker | drag-drop target (`GridPane`) + `FileChooser` | FR-IMPORT-02. Browse files… is the Open action. The full box while no book is open, a refused file, a DRM-blocked book or a cancelled import is shown; once a book is open the box is one line (style class `dropzone-compact`: glyph, title, "or" and Browse on one row) and still accepts drops; a dropped folder is refused at once with a warning ("That is a folder"), before any question or reading |
| Cover                    | `ImageView` or a neutral placeholder  | Shows the book's cover image when the format carries one, else a neutral placeholder                                                                           |
| Book details card        | card of key/value rows (`Label`s)     | Rows, in order: file; format with its version (e.g. `EPUB 2.0`); `Title · Author`; declared language written `English (en)`; chapters · `~words`; DRM `none` (a card exists only for a readable book, and the inspection names an encryption scheme only for a protected one) |
| Book facts card          | one card: a `GridPane` of figures, the run total and the check rows | Titled `Book facts`. Translatable segments; images (kept as-is); code blocks with their "preserved" note; embedded fonts; verse lines; footnotes · tables; inline formatting; then the round-trip and identifier checks and, when a segment is larger than one chunk, the warning that it will be split. The checks run once the book is open, off the FX thread, and never hold Continue back. Each figure is shown by exactly one card: the words and chapters are on the details card, the segment total is the tree's own count |
| Structure card           | `TreeView` (virtualized)              | The reading-order tree, nested and titled from the book's own navigation (its ToC/nav document); a count pill per node shows its segment count; a node with no title reads `Untitled`. Rows have one fixed height (34 px): a long title ends in an ellipsis and is its own hover text. Read-only: nothing offers to include, exclude, rename or reorder a part. Picking a node lists its unit's segments; a grouping node with no unit lists its descendants' units; the first node with a unit is picked on opening |
| Segments card            | search `TextField`, kind `ComboBox`, `ListView` (virtualized, fixed 34 px rows), read-only reading pane | The picked part's source segments in reading order with no model call, so it works before a model is chosen; the list above and the picked segment's text below. Header `N segments · M chunks (planned)`. A row shows: locator (`ch1 · p02`), kind chip, the text on one ellipsised line, the token estimate (with Show technical details on), a `kept as is` chip for a segment a run copies unchanged (numeral, scene break, lone letter) or a `kept as source` chip for an auxiliary kind the brief's *Also translate* switches leave untranslated, and, with Show technical details on, a planned-chunk badge `n/m` (tint alternates per chunk; the first row of each chunk has a rule above it). The chunk is the plan `ProjectService.plan` computes (same packing, current brief and dial), not a promise: the real run drafts in token-budgeted batches that may differ at the edges. A search field keeps rows whose text or locator contains the typed text (case-insensitive); a kind choice keeps one kind; `Showing K of N` appears while a filter hides rows. Picking a row opens the whole text in the reading pane with locator and kind (tokens and chunk with Show technical details on), each formatting token as a chip. States: nothing picked, loading, listing failed (`The segments could not be listed.`), part without segments, filter without a match. The listing is asked again when a brief save finishes |
| Continue / Cancel        | `Button`s                              | `Continue to Book Brief` leads to the Book Brief; `Cancel` discards the import                                                                                  |
| Translate automatically  | `Button` (primary, the toolbar's last) | Offered while the Translating toolbar offers a start: sends the same START command as Names & style and opens Translating, where the run fills the brief, prepares the names, translates and proofreads by itself; its tooltip says so. Disabled, with the reason as its tooltip and accessible help, while no AI model is chosen; with no target language it asks "Translate into which language?", stores the answer in the Book Brief and starts (the title bar's chip and the navigation footer name a missing model on every screen; a line beside it would not fit the toolbar at 944 px); Import shows no "Cannot start yet" banner. While a run is at work, paused or stopped it reads `Go to Translating` and only opens that step (`ImportAutoAction`) |

Layout of a detected book, top to bottom: the compact drop zone; the details card beside the facts card; the structure
card beside the segments card; the footer. Each pair is a `TwoColumns` control (`ui.control`): side by side while the
content area is regular or wide and both cards fit at their minimum widths (L7), else stacked with the first card above the second, in the same order for Tab and
for a reader. Since 15i.U3 there is no Structure step: this screen is where the structure is read, and its Continue
leads to the Book Brief, whose Continue leads to Names & style.

States (`#importState`), all decided by the inspection the application performs on open (ADR-0039):

| State                  | Trigger                                                                                                          | UI                                                                                                                              |
|--------------------------|---------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------|
| idle                    | Nothing chosen yet                                                                                              | Drop zone                                                                                                                       |
| opening                 | A book has been handed to the port                                                                              | Progress line naming the file                                                                                                   |
| detected                | Supported, no DRM, no language disagreement                                                                     | Detected-file card + Continue                                                                                                   |
| language-mismatch       | An EPUB's own language declarations disagree (its package language against its content documents' majority), or the book declares a language the application does not recognize | Warning banner alongside the detected-file card                                                                                 |
| refused (DRM)           | DRM detected (EC-DRM-1)                                                                                         | Banner `This book is DRM-protected.`, naming the file and the encryption scheme when known (e.g. `ZIP encryption` for a zipped FB2); `Import blocked`; `Choose another file` |
| refused (unsupported)   | An unsupported or corrupt file type (FR-IMPORT-05)                                                              | Banner `Couldn't read this file.`, naming the detected type as `not supported`, plus the supported-formats hint                 |

There is no "Preview state" switcher on this screen — the states above are the screen's real behaviour, not a
designer-only selector — and no detected-from-text language row: the source language is chosen on the Book Brief, not
detected on Import (ADR-0037).

**Planned — UI finalization + SQLite (I1–I4).** The screen is reshaped around a one-line verdict and a text browser
that fills the height (L5), capped at 1320 px (L4):

| Element | Behaviour | Code |
|---|---|---|
| Header row | Title and a one-row drop zone: "Drop another book here or Choose a file…". Dropping a book while one is open asks **Open another book?** (`#dialogs-other`), whose primary is **Open as a new project**; "Replace and delete this translation" is the named destructive choice | `ImportController`, `ImportGuard`, `dialog/OpenAnotherBookDialog` |
| **Verdict** (one line) | ✓ "BookLoom can translate this book: 5 chapters, about 4,100 words. Your file is never changed." · **Reading…** (an indeterminate bar, Cancel) · **Already in projects** (names them, Show them; no project is created) · **Two language marks** ("The file names two languages: its details say English, its chapters are marked Ukrainian. BookLoom does not read the text to decide — check “Translate from” in the Book Brief." — a comparison of the file's own declarations, never a text analysis) · **DRM** ("locked by the shop it came from") · **Damaged** ("<file> could not be read as an EPUB. The file may be damaged.", Details — also for a file whose content is not the format its name promises; a `.txt` or `.md` that holds an archive, a NUL byte or control noise reads "<file> is not a text file.") · **Unsupported** ("It reads EPUB, FB2, Markdown and plain text"; a type that is not known is never named, "<file> is not a format BookLoom reads.") · **No text** ("This book has no text to translate." — the body holds no word, the file is empty, or an FB2 has no body; no project is made); each error offers Choose another file… | `ImportState` variants |
| **About this book** (fold, open with each book) | It opens with each book and keeps the person's collapse until another book is opened. Summary line: format · chapters · words · images · cover. Open: cover (or "No cover · N/A", I2), file, title · author, the declared language, DRM; segments to translate, kept as they are, images · footnotes · tables "kept in place", formatting "kept exactly", the check "read and written back with nothing lost". The technical lines (round trip, ids, the group-budget warning) show only with Show technical details; a failed check is always told in full | `AboutBookFold`, `ImportCardView`, `ImportBookView`, `StructureChecks*`. The rows of both columns are `kv` rows (one height, one divider line); a book whose chapters have no parts shows its chapter titles at the row's own padding, with no room kept for a disclosure arrow |
| **The book's text** (I3) | Three panes in one `SplitPane` (minimum widths 160 / 240 / 220): **Chapters** (tree, count pills) → **Segments** of the chapter (search the text or a place like "ch1 · p05", kind filter I4, one-line rows with the kind chip or "kept as is"; marks left out, full text in the tooltip) → **Text** of the segment (location and kind; tokens and chunk only with technical details; marks as chips). In compact, Text moves under the other two (200 px). Search with no hits: "Nothing matches 'xyz'." | `StructureTextBrowser` (one `SplitPane`) over `StructureBrowser` + `StructureSegmentsPane` (virtualised) |

Requirements: FR-IMPORT-01..07. P6 reference: Import and each import state.

## screen-book-brief {#screen-book-brief}

Purpose: capture the Book Brief. **Planned purpose line:** "We filled this in from the book. Check the two languages —
everything else is optional and can be changed later."

| Column and section    | Control                                                                                                    | JavaFX control                                            | Requirement              |
|-----------------------|--------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------|--------------------------|
| Left: Languages       | **Translate from** (led by **Find out from the text**) and **Translate into**, both editable and searchable over the same 34 languages; the model's "Looks like English — Use it" proposal under an Auto source | two searchable `ComboBox`es, a `Label` and a `Button`        | FR-BRIEF-01              |
| Left: How to translate | names of people and places (Translate · Spell in the target alphabet · Keep as written), text in other languages (keep-as-is / translate / translate+note), footnotes, units, close to the original ↔ natural slider | `SegmentedButton`/`ToggleGroup`, `ToggleSwitch`, `Slider`      | FR-BRIEF-04..07          |
| Left: Also translate  | Table of contents and chapter titles (also governs page titles), Picture descriptions, The book's title and author (also governs the description), Copyright and edition notes (Markdown front-matter values) | four `ToggleSwitch`es, each without text of its own: the label in the form's label column (it carries the tip and names the switch for a screen reader), the thumb in the value column, so the four thumbs stand at one x | FR-BRIEF-04, FR-DOC      |
| Left: Quality and speed | Fast/Balanced/Max, three hint lines, and the model row with a `change` link                                   | `SegmentedButton`/`ToggleGroup`, `Label`s, `Hyperlink`         | FR-BRIEF-08              |
| Right: Tone & style (predicted) | the Suggest button, then genre (searchable free-text field over the forty genres), register, voice/era, Who reads it, Who tells the story (Unknown · “I” · “He / she”) and Narrator's gender (Unknown · Female · Male; off, with the line "Only for a story told as “I”", unless the story is told as “I”), each with its basis line; then **Story shape** (One story · Separate stories, marked `(likely)` until the person picks it; hidden while no analysis has read one) and the **Chapter summaries** switch under it, with the line "Suggested: on — the chapters tell one story" or "Suggested: off — separate stories" (with `(likely)` while the shape is), none with no analysis, and after the person turns it on with finished chapters "{n} finished chapters will be summarised before the next passage." The switch is on with no analysis, follows the shape until the person turns it, then keeps the person's value whatever a later suggestion finds; read-only while a translation is at work, editable while paused, and a change applies from the next Continue | `Button`, searchable `TextField`/`ComboBox`, `ComboBox`s, `SegmentedButton`, `ToggleSwitch`, `Label`s | FR-BRIEF-02, FR-BRIEF-03 |

The screen has two columns (`TwoColumns`, side by side from the regular class, L7): the **left** holds what the
person decides and the model never touches, the **right** holds what the model predicts. The columns sit side by side
in a regular or wide content area while both fit at their minimum widths — the register and names choices with their
labels on two lines — and stack otherwise, left above right, and Tab walks the left
column, the right column, then the footer in both layouts. Each predicted field shows its basis under it when the
suggestion wrote it (built wording; planned: "samples", see mockups/README.md Words): "3 of 4 passages" (a plural form of the count of passages read), "“quote” · 2 of 3 passages",
"From what the model knows of this book" or "Counted over the whole book"; a field nothing supported shows the
"? Uncertain" chip beside "1 of 4 passages" and keeps the value it had.

**Auto.** The source list begins with **Find out from the text** (the Auto entry), which is chosen for a book that declares no
language the application can name and which the person can choose over a declared one; the target list has no Auto
entry. Under Auto the screen says the model will identify the language, `Continue` needs only a target language, and
after Suggest the language most passages read as is offered as "Looks like English" beside a **Use it** button, which
sets the source language and nothing else; the proposal is never applied without the click and is shown only while the
source is Auto.

Both the source and the target language are editable and searchable over the same 34-language list (the source also
holds Auto, first); the source is
preselected from the normalized declaration on the detected-file card or, when an EPUB's content documents disagree,
from their majority. Choosing the same language for both is refused with `The source and target languages are the
same.` There is no destination card on this screen — the save path and overwrite switch live on the Export screen
(`#screen-export`).

Every card on this screen is **live**: Tone & style, How to translate, Also translate and Quality and speed all
feed the run — none are drawn disabled. The faithful↔natural slider defaults to **55**. The **"Also translate"
toggle group** controls which auxiliary text units the run translates: **Table of contents and chapter titles** (on by default;
also governs the translation of page titles), **Picture descriptions** (image alt text; on), **The book's title and author** (on; also
governs the translation of the description), and **Copyright and edition notes** (Markdown front-matter values; off). The quality dial shows its three hint
lines and a model row naming the chosen provider and model with a `change` link — there is no readiness badge.
Segmented-button labels **wrap** rather than truncate at narrow widths. There is no review-mode control on this
screen (**Planned:** the review mode is Settings › Automation, `#screen-settings`). Opened with no book, the screen shows a **no-book state** ("No book is open" with an action that leads to
Import) instead of the form.

**Planned — UI finalization + SQLite (B1–B3, I).** The cards keep their content and take the words of `#words`:

| Element | Behaviour | Code |
|---|---|---|
| While translating | Read-only, with the banner "Pause the translation to change the brief. Changes apply to segments not translated yet." [Pause] (the engine rereads the brief's switches only at resume, and tone and style are not proven to be rederived) | `BriefView` |
| Languages | **Translate from** (Find out from the text · a language · Other) with "The book says English" · **Translate into** · **Project name** line ("automatic — follows the languages", Rename…). A used pair opens Same language pair (`#project-names`). **Locked once translating has started** ("To translate into another language, use Translate into another language on Projects") | `BriefLanguagesCard` |
| Tone & style | Genre and Who reads it (each with "Suggested from the book · why ›", which opens the brief dialog), Register, Voice and period notes, Who tells the story, Narrator's gender (never asked at Start; for a first-person story with no gender stated a notice says so and names this field), Story shape with the Chapter summaries switch (above); **✦ Fill in from the book**. A field the analysis filled shows **`(likely)`** beside its label (hover: filled in from the book, confirm or change it) until the person confirms or changes it; the narrator's gender reads "Male (likely)" / "Female (likely)" for the model's guess and "Male, from the book" for a gender the book's own words proved | `BriefToneCard`, `BriefEvidenceRow`, `NarratorNotice`, `NarratorGenderOrigin`, `StyleSuggestion`, `BriefStoryShapeField`, `ChapterSummariesSwitch`, `BriefSummaries` |
| How to translate | Names of people and places (Translate · Spell in the target alphabet · Keep as written), Text in other languages, Footnotes, Units, Close to the original ↔ natural. The same rows for every target language: no row depends on the target. Each pick is stored with the brief and confirms its field | `BriefPoliciesCard` |
| Also translate | Table of contents and chapter titles · Picture descriptions · The book's title and author · Copyright and edition notes (off) | `BriefAlsoCard` |
| Quality and speed | Fast · Balanced · Max quality; while the brief leaves the quality to the AI model, the line "Chosen for the AI model when the translation starts: Fast on a small model, Balanced otherwise." under the choice, and once a segment is decided "Chosen for the AI model: Fast on a small model." (or Balanced on a large model); one line on what the choice does and its relative cost; "For this book on this computer: about 2 h 21 min, measured on this model", or a range such as "about 2–3 h, estimate from the model test"; no line when nothing was measured (G10); the AI-model line with "change" | `BriefQualityCard` |

**Fill in the brief from the book** (progress dialog, short, B1–B3; `#busy-card`): header "50 % · 3 of 6 steps · Left about
30 s"; group **What it decides** (five rows: Genre, Register, Who tells the story, Who reads it · voice, Story shape, each
with its value so far and its agreement, "3 of 4 samples agree"; the story shape is decided by the last step alone, so
it reads "Decided by the last step" while the samples are read and then "One story — 2 of 2 samples agree" over the two
windows it compares; a value nothing supports — no window that holds its quote, no accepted knowledge — reads
"Fantasy (likely)" with no agreement count; selecting one shows each sample's answer with its **verified quote** (for
the story shape, the two quotes with their samples' places), and a value without a quote is not used); group **Steps**:
(1) what the model knows about the book — skipped when the title is the file name, (2) read sample 1…K (K = 3 / 4 / 5
for Fast / Balanced / Max) with the location range, (3) decide genre, readers, voice and story shape; Simple detail: a plain sentence, then Sent (the sample) \| Answer (a Field \| Value \| Quote grid);
Detailed adds the info grid, the code (`book-knowledge`, `brief-suggestion` or `brief-synthesis`) and the parsed prompt.
Footer: "Nothing is written to the brief until you apply it." Cancel · **Apply to the brief** (when all steps have ended).
Not hideable; Esc cancels.

P6 reference: Book Brief with its sections, including the "Also translate" group.

## screen-structure {#screen-structure}

Folded into **Import** (`#screen-import`) in 15i.U3: there is no Structure screen, step or navigation entry. The
reading-order tree, the segment browser, the book's facts and the round-trip, resource-id and oversized-segment checks
are the Import screen's Structure, Segments and Book facts cards, with the same behaviour and element ids
(`structure-*`). A failed check never blocks Continue. The departure from the mockup is listed under
`#shell-departures`.

## screen-names-and-style {#screen-names-and-style}

Purpose: review and edit the glossary and the book's recurring terms before or during a run. **Planned purpose line:**
"Decide how names and repeated words are translated. Optional — skip it and BookLoom builds both while it translates."

The screen holds **two equal cards**, the Glossary and the Recurring terms, each built from the same widget (15i.U5):
the same toolbar in the same order, the same table look (46 px rows) and the same row cross in the last column. They
sit side by side when the content area is wide (1440 px, L1) and stack, Glossary above Recurring terms, when it
is narrower (one child order either way, so Tab reads the same); the tables fill the height (L5, L7).

| Control              | JavaFX control                       | Behaviour                                                                                          |
|------------------------|-----------------------------------------|--------------------------------------------------------------------------------------------------|
| Prepare names automatically | A warm card (`names-style-auto-bar`) above both cards: the title, a line on what it does, a muted line under it (`names-style-auto-subtitle`) and the primary `Button` (`names-style-auto`) | One press runs the whole names pass (15i.N8) with the chosen model: scan, decide the names, scan and read the recurring terms, translate both, lock by rule. The line states the plan's estimate for the brief's dial: the calls of each kind times the seconds measured on the chosen model ("About 2 min, measured on this model. You can undo it all afterwards."), else the built-in figures scaled by the model's seconds per segment ("About 1–2 min, estimate. You can undo it all afterwards."), asked of the port again when the screen opens and when a change of the dial has been saved, and blank when the port cannot say. Off while any model action runs, and with no model chosen it reports so in the banner and calls nothing. Built today the shared busy card shows it and that card's Cancel is the Stop; **Planned:** it runs in the progress dialog (`#names-progress-dialog`), whose Cancel is the Stop, and a stopped or failed pass changes neither table. Its results view is "Prepare names automatically — results" with a "Names (n)" section and a "Recurring terms (n)" section, a Revert on each row and one Undo all across both; "Show changed rows" turns on both cards' changed filters |
| Confirm suggested genders | `Button` (`names-style-confirm-genders`, ghost), beside Prepare names automatically | Shown only while a character's gender is a suggestion (marked "suggested"); one press turns every suggested character gender into the person's (15j.J3), kept in the results dialog with Undo all, which puts the suggested marks back. Off while any model action runs. The export notice and the Start question name suggested genders "suggested — confirm", apart from unknown ones |
| Glossary table         | `TableView`                             | One row per name (its lemma). Columns: Term, Kind, Forms (the other spellings the book uses), Translation, State (suggested, pinned, locked) and an unnamed last column holding the row's ✕, with Gender beside State, every one resizable (`CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN`, minimum widths Term 96, Kind 126, Forms its header's width while no row has a form (76 once one does), Translation 200, State 80, Gender 115, remove 36, each raised to its header's name plus room for the sort arrow; the sum fits the 730 px table of a 1024 px window; a header's words start where its cells' text starts; Translation keeps one field width in every row, its origin chip and tick sitting in a 100 px slot of their own; Kind and Gender show a common value with its origin ("персонаж · книга") on one line, and a longer one ("організація · ймовірно") wraps once instead of ending in an ellipsis; the overflow "⋯" menu shows no arrow); Term, Kind, Gender and State sort by header, ties by term. An empty target shows the placeholder "No target". Kind, Translation and Gender carry an origin chip (person, book, rule, likely); a suggested target is slanted with the label `likely` and a tick that accepts it; the Unsure mark (hover: why) shows on a row whose mentions also fit another name; review flags (an oblique-looking target, a word count unlike the term's) show in the row and stay out of Accept all. Gender reads "—" for a row that is not a character, with the pronoun evidence (`he ×6`) or "(likely)"; a row the last model operation changed is marked by the row's left edge (the `:changed` row pseudo-class), never by a chip in the Term cell (G9). Start translation asks "N entries have no target — the model will choose" (listing them) when any entry has no target |
| Recurring terms table  | `TableView`                             | Columns: Term, Translation (the rendering the run keeps: the person's, else the learned or most used one), Used ("13 times", counted over all of the term's forms), "→ Glossary" (moves the term to the glossary) and an unnamed last column holding the ✕. Same placeholder and changed-row mark |
| Search field           | `TextField`                             | Each card's own: shows only rows whose term or target contains the text; Escape clears it         |
| + Add                  | `Button`                                | Glossary: opens the add-glossary-term dialog (FR-GLOSS-04; refuses locking a term that has no target). Recurring terms: opens a small card for one word or title; a term the glossary or the list holds is refused in the banner above the cards |
| Scan · Review · Translate | `Button`s                            | Each card's model actions, one model action at a time across both cards; Scan adds, Review removes what is not worth keeping, Translate fills the missing targets. **Planned:** each runs the progress dialog with two steps (the action's requests, then write); not hideable |
| Stop                   | `Button`, shown while a model action runs | Interrupts the action; nothing is written; a waiting line names the request and attempt; shown on both cards |
| Accept all             | `Button`, Glossary only                 | Shown only while a row holds a suggested target; makes the valid suggestions the person's in one write (stress marks stripped, targets validated first) and sends the rejected rows with their reasons to the Results view, where Undo all puts everything back |
| Changed in last run    | `ToggleButton`                          | Per card, shown only while some row is marked; keeps the marked rows, so the results dialog's "Show changed" has a way back |
| Import · Export        | `Button`s + `FileChooser` (`FileChooserPort`) | Per card, `glossary.csv` and `recurring-terms.csv`. Glossary import refuses locking a row that has no target. When a card is too narrow both fold, before anything else, into one three-dot menu (`<card>-more`; Planned: ⋯ holds Import CSV, Export CSV, Show only changed) |
| `Start translation`    | `Button`                                | Starts a new run at the first pending segment when Start is offered (`#start-and-resume`)          |
| Info banner            | `Label`                                 | `Skip this and the app builds names on the fly as it translates.`                                  |

The toolbar is one line at 960 and 1024 px in English and Ukrainian, also while Stop is shown: Import and Export fold
into the menu first and the search field narrows after that, so no caption is ever cut.

A **deterministic scan** runs automatically when the screen opens, proposing entries from the book's own text; these
proposals start **unlocked** (design.md D10). Locking is allowed only for an entry that has a target — the table, Add
term, and CSV import each refuse a lock with no target with `A locked term needs a target.` The info banner is true
either way: a run never depends on this screen — it adds the names it meets at each body unit's end as it translates
(design.md D5). With no book open the screen shows a **no-book state**: it says no book is open, routes to Import,
and shows no table, no scan, and no `Start translation`.

**Planned — UI finalization + SQLite (N1–N5, I).**

- **While translating:** the screen stays editable, with the banner "Translating is going on. Changes apply to the next
  segments translated." (the glossary is read again for every group of segments). While the names pass runs in the
  background, the screen is read-only (G4).
- **Glossary card:** title with count; purpose line "Names of people and places — written the same way every time. Set
  the gender so names take the right grammatical form." (N1); toolbar: search · + Add · **Scan** · **Review** ·
  **Translate** · ⋯ (Import CSV, Export CSV, Show only changed), each with a plain tooltip; **Locked** tooltip "always use
  exactly this spelling". **Empty:** "No names yet. Scan the book for them, or add one." with [Scan the book] [+ Add].
- **Recurring terms card:** purpose line "Words the book repeats — kept the same all through the book. Learned while
  translating, or set here." and **How it works** (shortened). **Empty:** "No recurring terms yet. They are found when
  you prepare names, or while translating." A search that hides every row reads "No name matches the search".

### Prepare names automatically — progress and results {#names-progress-dialog}

**Planned (G4, long; N4, N5).** The steps are the six `NamesPassImpl` stages, in order:

| # | Step | Code |
|---|---|---|
| 1 | Find candidates in the book | `scan` |
| 2 | Check which candidates are names | `names`: `term-reading`, `review-terms` |
| 3 | Ask what the model knows about the names | `name-knowledge` |
| 4 | Suggest translations for names | `names-translate` |
| 5 | Check the suggestions (no request: every suggestion against the target language's rules) | `check` |
| 6 | Write the results | `write` |

Each row has its request count ("25 requests so far", "6 requests", "no request", "Not started"; never "of N"). Figures: "53 % · 26 of about 49 steps · Left about 1
min". Detail: a plain sentence; What the model reads (candidates with counts and quotes) \| What it says; Detailed adds
the info grid, the stage code and the parsed prompt; a finished step shows its result, one not started says so.
Footer: Continue in background · "Cancel writes nothing." · Cancel; Esc hides. The warm card on the screen says "About 2
min, measured on this model. You can undo it all afterwards.", or with no speed measured on this model "About 1–2 min,
estimate. You can undo it all afterwards." **Results** (the same card when done; wide; fits the window): subtitle "5 added ·
0 removed · 1 changed · 49 steps · 1 min 48 s"; tabs **Changes** (Entry \| Change \| Before \| After, grouped; the headings, 8 px under the tabs, stand over their columns at any width, as headings and rows share one width function, `control/ResultColumns`; the After field has one width on every row, with the kind words in a column of their own after it; each Change chip is centred on its row) and
**Steps**; footer Undo all · Show changed rows · Done (`ProgressDialog.results` is the Results view; `ChangeResults`
and Undo all stay). Names & style states: **empty** (the glossary offers Scan the book and + Add), **translation at work** (a banner "Translating is going on. Changes apply to the next segments translated.", both tables stay editable), **read-only** (the pass runs in the background: a banner and every editing control off) and **Results**..

Requirements: FR-GLOSS-01..05. P6 reference: Names & style / Glossary — proposed.

## screen-translating {#screen-translating}

Purpose: drive and monitor the automatic run, and review flagged segments without leaving the screen. The dashboard
binds to the state mirror's observable surface, built from the events the engine emits
(`07_UI_ARCHITECTURE_JAVAFX.md#jobprogress`); it never polls.

Subtitle: `A stopped run resumes where it left off — until the application closes.` (Built today; **Planned:** progress
is saved, so the subtitle changes with the project store.)

| Control               | JavaFX control            | Behaviour                                                                                                                                       |
|-------------------------|------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| Help line               | `HBox` banner (info)         | While a translation runs, once per project and closable (`SleepHelp`, `help.sleepLineClosed.<project>`): the keep-awake sentence, or the keep-awake-off one |
| Summary strip           | `TranslatingSummaryStrip`    | Every state: the big line (about … left, Finished in …, the measured estimate before a start, else the run's title), the bar over all steps, "791 of 1,240 segments done · Chapter 7 of 11 · 1h 21m elapsed", the counts (translated / fixed automatically / to review / kept as is — kept-verbatim plus kept-as-source — and worth a second look), "n to review" (opens the review desk) and the closed "How progress is counted"; while a run works, the **stage strip** Prepare · Translate · Proofread with the stage in work marked — Balanced "Proofread · round 1 of 2: marked windows", Max naming the round ("round 2 of 2: whole book"), Fast "Proofread · marks for review, no model calls" (`StageStrip`) |
| Ready card              | card                         | IDLE only: book, model, review mode, quality, segments to translate, the Book Brief's own **Chapter summaries** switch with its lines (turning it here turns it on the Brief) and the run-state row's line ("Nothing translated yet.") |
| Live card               | `LiveCallPanel` (≥ 460 px, fills the height) | Every other state. Tabs Live · Activity log. Live: Simple / Detailed (Detailed at first with technical details on; the choice and the follow switch are kept for the session), Show each segment when translated, Follow again, All calls…; the call line (`#translating-live-line`, the run-state row's line, "Waiting for the model… m:ss" from 10 s, the call itself in Detailed) with a stuck call's one clock (`#translating-live-clock`); the run's rows in book order, the chunk being translated last and earlier chunks above it as history (`LiveRowList`, markers by `RowMarker`) with a 1 px divider under each filled row only, never under the empty space below a short list, beside the selected row's detail (`LiveRowDetail`: Source \| Translation, both texts starting at the same top whatever their lengths — a row kept as is shows its kept text, or "No words — only formatting" — what the model works on now; Detailed adds the row's call, its prompt and reply); each kept chapter summary is a row `Chapter {n} summarised` after its chapter's rows (marker "summary kept"), whose detail shows its text alone, the words later drafts are told about that chapter; each proofread window the stage read is a row `window ch7 · p40–p42` (marker "proofread") whose detail lists each segment it read with its locator, verdict (kept, proposed, rejected, unchanged), the reason in words, and Before \| After (`control/WindowDetail`, `control/ProofreadWords`) |
| Activity log            | `ListView` (monospace)       | The live card's second tab: All · Problems only, Jump to latest. Tagged entries, eight kinds — `ok`, `fix`, `mem`, `sum`, `proof` (a window's verdict counts: "Proofread ch7 · p42: 1 kept, 0 proposed, 0 rejected, 2 unchanged."), `retry`, `err`, `info` — naming segments by locator (e.g. `ch7 · p42`); technical `info` lines (answered calls, the one repair per segment) only with Show technical details; bounded to the last 500 |
| Controls                | `Button`s in the toolbar     | Start / Continue translation, Resume / Try again now, Pause, Stop, `Review (n)`, Continue to Export; which are offered follows the run-state table (`#run-states`) |

The start toast reads `Translation started` / `Progress is saved as you go.` (Built.)

### The 16 run states {#run-states}

**Built (task 5.8).** Every surface follows the row of the current state: the title bar, the AI-model chip (colour by
G11), the toolbar (L2), the pinned banner (L3) and the live line. `state/RunStateView` is one pure row per state, worked
out from `RunState` plus the recovery and call details (`RunNotice`, `RecoveryState`, `WaitingCall`, the controls on
offer, the stored counts) by `RunStateSource`; `RunStateMappingTest` walks all sixteen rows. As built:

- A banner is pinned in `#shell-banners` on every screen while it applies, with **Go to Translating** off Translating
  while that step is open; a finished run's banner shows on Translating only, and Cannot start yet on Names & style
  and Translating only (`RunBanner`, design D23 of `finish-app-for-release`). A missing target language raises no
  banner: both steps stay locked without one, and Translate automatically on Import asks for it
  (`dialog/TargetLanguageDialog`). An action that opens the screen on show is left out (Open settings on Settings). A pause on an error (Waiting for the AI model, Paused
  after an error, Stopped trying) offers Try again now, Skip these N segments (N the segments of the call in flight)
  and Open settings; Model missing offers Choose another model…; a failed run offers Show details and opens no dialog
  by itself.
- The live line shows in the live card's call line (`#translating-live-line`), and before a run in the ready card
  (`#translating-ready-line`). Where a run continues is not known yet, so "Continues at …" reads "picks up at the first
  segment not done".
- Finished, nothing to review still offers Review (0), so a clean Unattended run can be spot-checked through All
  segments; the desk does not open by itself.
- A start refused in place (`validation`) shows "The run was refused" with its message, warning role, no settings route.
- While Translating, Pausing, Stuck call, Stopping or Waiting for the AI model (`RunStateView.isAtWork()`), the other
  model actions are off with "Pause the translation first — BookLoom sends one model request at a time"; while the
  names pass runs, Start waits with "Wait until the names pass ends" (`BlockedWords`).

| State | Code | Title bar · chip | Toolbar | Banner | Live line · current-call rows | Review · Export · awake |
|---|---|---|---|---|---|---|
| Ready | IDLE | "Ready" · AI model ready (grey) | **Start translation** | — | "Nothing translated yet." · waiting | off · off · no |
| Ready to continue | IDLE + stored progress | "Ready · 51 % done" | **Continue translation** · Review (6) | "Welcome back — 74 of 142 segments are done." (all decided, Proofread windows left: "Continue translation goes on with Proofread at window 41 of 120.") | "Continues at Chapter 2, segment 5." (a book whose segments are all decided but whose Proofread has windows left: "Continues with Proofread at window 41 of 120.") · waiting | editable · partial · no |
| Cannot start yet | IDLE + `MissingInput` | "Ready" · No AI model (red) | Start (disabled, tooltip names what is missing; a disabled control's tooltip shows on hover through `DisabledTips` on the window's scene, which JavaFX alone never does) | "Cannot start yet — no AI model is chosen." [Open settings] | — | off · off · no |
| Translating | RUNNING | "51 % done · about 1 h 10 min left" · Model answering (blue) | **Pause** · Stop · Review (6) | — | "Now translating: Chapter 2, segments 5–8" (in Proofread: "Now proofreading: ch7 · p40–ch7 · p42") · translating… | read-only ("Pause to edit") · disabled · yes |
| Pausing | PAUSING | "Pausing…" | Pause disabled · Stop | — | "Pausing… segments 5–8 are translated again when you resume." · translating… | read-only · disabled · yes |
| Paused | PAUSED | "Paused at 51 %" · Model idle (grey) | **Resume** · Stop · Review (6) | — | "Paused. Segments 5–8 are translated again when you resume." · **waiting** | editable · partial · no |
| Waiting for the AI model | PAUSED + recovery waiting | "Waiting for Ollama" · Cannot reach Ollama (red) | Pause ("stop trying by itself") · Stop | "BookLoom cannot reach Ollama — Is the Ollama app open? BookLoom tries again by itself in 0:12." [Try again now] [Skip these 4 segments] [Open settings] | "Waiting for Ollama. Segments 5–8 are sent again when it answers." · waiting | editable · partial · yes |
| Paused after an error | PAUSED, recovery held | "Paused at 51 %" · Cannot reach Ollama (red) | **Resume** · Stop | "Paused. Ollama could not be reached. Open Ollama, then press Resume." | as Paused | editable · partial · no |
| Stopped trying | PAUSED, recovery gave up (12 h) | "Paused at 51 %" · Ollama: no answer for 12 h (red) | **Try again now** · Stop | "Ollama has not answered for 12 hours — BookLoom stopped trying by itself." | as Paused | editable · partial · no |
| Model missing | PAUSED + model unloaded | "Paused at 51 %" · Model missing (red) | **Try again now** · Stop | "The AI model gemma4:e4b is not available — check that it is installed." [Choose another model…] | as Paused | editable · partial · no |
| Stuck call | RUNNING + call past its usual time | as Translating · No answer for 3:40 (amber) | Pause · Stop · Review (6) | "The model is taking longer than usual (3:40). BookLoom tries again by itself at 6:00. You do not need to do anything." | "The model is taking longer than usual with segments 5–8." · translating… · one clock "3:40 of 6:00" | as Translating |
| Stopping | STOPPING | "Stopping…" | all disabled | — | "Stopping… segments 5–8 are translated next time." | read-only · disabled · yes |
| Stopped | STOPPED | "Stopped at 51 %" (stopped in Proofread: "Stopped · Proofread window 41 of 120") · Model idle | **Continue translation** · Review (6) | — | "Stopped. Continues at Chapter 2, segment 5." · waiting | editable · partial · no |
| Finished, to review | COMPLETED | "Finished" (or "Finished · 2 not translated" when export would write 2 paragraphs in the source language, the banner then naming them before the review count) · Model idle | Review (6) · **Continue to Export** | "Translation finished. 6 segments need your review. You can export now and review later." [Review 6 segments; when some of the 6 are audit doubts the action names the split, "Review 6 segments: 4 to review, 2 worth a second look", and the toolbar's Review (6) says the same split as its tooltip; the summary card already shows "to review" and "worth a second look" apart and is unchanged] — on Translating only; the desk opens by itself | "All segments translated." · no chapter, no chunk (Completed only after the Proofread stage; a later fact such as a gender set on Names & style that leaves Proofread windows reads "Continues with Proofread at window 6 of 18." and offers Continue translation at once) | editable · on · no |
| Finished, nothing to review | COMPLETED, 0 flagged | "Finished" | **Continue to Export** | "Translation finished. Nothing needs your review." | as above | "Nothing needs your review" · on · no; the desk does **not** open |
| Failed | FAILED | "Did not finish" · Error (red) | **Continue translation** · Review (n) | "The translation stopped because of an error. Finished segments are saved." [Show details] | "Stopped by an error at Chapter 2, segment 5." | editable · partial · no |

The Stop dialog says: "74 of 142 segments are done and saved. The 4 being translated now are translated next time. For
a short break, use Pause."; during Proofread it says "The 4 being proofread now are proofread next time." instead. ("Stay paused" and "Retry now / Send again" are gone; **Try again now** is the one retry
verb.)

### Changes while translating {#changes-while-translating}

**Planned (I).**

- **Names & style:** editable, with the banner "Changes apply to the next segments translated." (`#screen-names-and-style`).
- **Book Brief:** read-only while translating; the languages are locked once translating has started
  (`#screen-book-brief`).
- **Provider or model change** during a translation asks first, in the resume dialog's words (`#dialog-provider-binding`).
- **Export:** disabled while translating, pausing or stopping, with "Pause or stop the translation to export"; allowed
  when paused, stopped or failed, with the banner "74 of 142 segments are translated. The other segments keep the
  original text" (`#screen-export`).
- **A screen another job writes to** (the names pass hidden in the background) is read-only (G4).

### Translating screen — layout {#translating-planned}

**Built (task 6.5), except where noted.** The toolbar and banner follow `#run-states` (L2, L3). The screen fills the window (L5):

| Element | Behaviour | Code |
|---|---|---|
| Help line | Once per project, closable: "BookLoom keeps the computer awake while it translates. Closing a laptop lid still puts it to sleep — after sleep, translating goes on by itself. Nothing finished is lost." If keep-awake is off: "The computer may sleep while translating — turn on Keep awake in Settings." | new |
| **Summary strip** (C1) | Big: "about 1 h 10 min left" (Finished: "Finished in 2 h 25 min"; Ready: the measured estimate). The bar over all steps (tooltip "51 % of all the work — 140 of 276 steps, checks included"). Facts: **74 of 142 segments done** · 36 translated · 12 fixed automatically · 6 to review · 20 kept as is · Chapter 2 of 5 · elapsed. A **"6 to review"** button opens the review desk. **ⓘ How progress is counted** (`#progress-counting`) | `screen/TranslatingSummaryStrip` |
| **Live card** (fills the height, L5) | Tabs **Live** · **Activity log**. Live: Simple / Detailed · **Show each segment when translated** (Auto-show) · Follow again (after a manual pick) · All calls… | `control/LiveCallPanel` (rebuilt) |
| Call line | Simple: the plain line of the run state ("Now translating: Chapter 2, segments 5–8"). Detailed adds "Call 42 · Draft · 4 segments · ch2 · p05–p08 · attempt 1 of 2 · 0:21 of 3:00". One clock: the stuck state shows "3:40 of 6:00" | `LiveCallView` header |
| **List \| detail split** (never stacks, L6) | Left: the run's segments in reading order — the chunk being translated last, earlier chunks above it as history (the latest 500 rows; a new run starts empty) — one line each (marks left out, tooltip with the full text), each with a G11 marker: waiting · translating… · drafted, checking… · translated · to review · translated again alone · kept as is. Markers follow the run state: when paused, the current call's rows are "waiting" | per-row state from the call state + `SegmentOutcomeNote` + `SegmentDrafted` |
| Simple detail | The segment's marker and location (a "to review" one names why), a bordered **Source \| Translation** grid ("Being translated now…" / "Not translated yet." when empty, T4), and **Being translated now**: the sources of the call in flight | — |
| Detailed detail | The row's call (found by its call id in the current, previous or kept calls): its tokens, **Sent to the model** (parsed, G5) and **The model's reply** (grid by id); "Not sent yet — it goes out in a later call." for a row no call carried. No first-token figure and no next-call line (no source for either) | `LiveRowDetail`, `LiveCallView`, `PromptView`, `ReplyView` |
| Show each segment when translated | On: when a reply arrives, the first newly translated segment is selected, unless the person clicked one (then "Follow again"). Only a click or key turns following off | `LiveCallPanel` |
| Chapter summary row (D10) | When a chapter's summary is kept, the list adds the row **Chapter 3 summarised** (UK "Розділ 3 підсумовано") after the chapter's last row, one line of the summary beside it and the marker "summary kept"; its detail shows the two or three sentences alone (no Source \| Translation grid), wrapped whole. A chapter summarised again on Continue replaces its row; with the Chapter summaries switch off there is no such row. The log adds `sum Σ Chapter 3 was summarised.` (the chapter, never the text). The scene summary line under the detail is gone | `ChunkRows.summaryKept` from `ChapterSummaryKept`, `LiveRow.Stage.SUMMARISED`, `RowMarker.SUMMARISED`, `LiveRowDetail` |
| Activity log tab | All · Problems only. Plain lines ("Segments 1–4 of chapter 2 translated in one reply · 3 accepted · 1 to review"); debug lines only with technical details | `control/TaggedLog`, `ActivityLogFeed` |
| All calls… | The progress dialog listing the translation's calls, newest first (last 50 kept), each named by its kind in words (Translate, Review, Placeholder repair); Simple shows each reply matched to its segments (a reply with no translated text says Detailed shows it, a review's says it answers with edits), Detailed the full call (replaces `ModelCallsWindow`); the call still waiting on a running translation is listed as at work ("Working on Translate.", "Nothing yet."), never as done | `ProgressDialog` |

The **review desk** is a dialog opened from this screen (`#screen-review`).

### Review desk {#screen-review}

Purpose: review the segments that need the person (and, on request, those worth a second look and every segment)
without leaving the screen shown. **Built** as an `.xl` `ModalCard` (`ReviewDeskCard`, opened by `ReviewDeskLauncher`;
`ReviewListPane`, `ReviewDeskDetail`, `ReviewDeskTabs`, `FindingRows`, `ReadableView`, `ContextSection`, `PromptView`):

- **Opens** from "Review (n)", the summary strip's "n to review" and a finished run's banner, on the segment a review
  pause names, and **by itself** when a translating run reaches Completed with segments to review and
  `automation.openReviewDesk` is on (it waits for a free slot, G1; never for a project reopened already completed).
  With nothing to review it says "Nothing needs your review", and All segments stays available.
- **Header:** "4 of 6 left — if a segment reads well, press Accept. You can export now and come back later." While
  translating the desk is read-only ("read-only while translating") with the banner "Pause the translation to edit,
  accept or try again." [Pause]; while a retry is in flight on a run that is not translating the banner says "Trying
  again… the desk is available when the model answers." with no Pause.
- **Left pane:** a filter box (To review (n) · Worth a second look (n) · Changed by proofread (n) · Waiting on a gender
  (n) · All segments, all five always; Worth a second look explains on hover that it lists the accepted segments the
  audit or the Proofread stage still doubts — at Fast each gender mismatch the mark list named, as `gender now known:
  Корін Ешбі — female`; Changed by proofread lists the kept or proposed rewrites; Waiting on a gender the segments with
  an open gender deferral) and ‹ › to move; rows show the location, a **state marker** (to review · accepted · your
  edit · proofread — a kept proofread rewrite — · later · kept as source) and a one-line "why · text" with no formatting tokens; a muted line under the list
  names the shortcuts.
- **Detail:** the locator, the worst finding said in plain words ("may be missing words", never the rule's code) and the Technical details switch (the shared one); Original
  (read-only) \| Translation (the editor), both boxes at one top and one height — the Translation label carries the
  lower-case chip "editable" (or "read-only" while a run translates) and the hint about the formatting marks stands
  under the pair, never under one box; the readable view under them, its source and its target each as tall as their
  lines up to four whole lines and scrolling beyond, its chips and marked words with no border so no line stands taller
  than the text. **Planned (6.6b):** protected formatting marks
  `⟦1⟧` in the editor and the strip naming them; until then the editor shows the `⟦gN⟧` tokens and a refused save
  names the tokens it lacks.
- **Tabs:** **What may be wrong** (one label per finding — kind · severity · who raised it — and the plain reason plus
  "if it reads well, press Accept"; the rule's kind and own words only with Technical details); **What the model saw**
  (for a batch-drafted segment the sections that batch request really sent, else the segment's stored context);
  **Suggestion** (Now \| Suggested by the check, applied only by "Use the suggestion"). A segment the Proofread stage
  read shows "Proofread · kept" (proposed, rejected, unchanged) with its reason, and a kept rewrite "Edit applied" with −
  before / + after.
- **Footer:** **Close**; **More ▾** (Leave for later · Try again · Try again with a note… · Undo my edit · Undo proofread,
  each with what it does; Undo my edit is off with no edit to undo, Undo proofread with no kept proofread rewrite — it
  puts back the text, status and findings before the rewrite); the **one main button** **✓ Accept & next**, which turns into **✓ Save my
  edit & next** once the text is edited (T7), and "& continue" when a review pause resumes after it. Ctrl/⌘+Enter runs
  the main button and plain Enter does nothing; Ctrl+Alt+↓/↑ moves between segments. **Try again with a note** opens an
  inline panel inside the desk, and Undo and unsaved typing ask in an inline bar, so no second card replaces the desk.
  Escape and Close ask first when typing is not saved; the bar about unsaved typing closes by itself once the typing
  is saved or typed back, and any question closes when another segment is shown. Feedback is a footer line (G2).

**Target editor.** The editable pane shows, in order of preference: the saved human edit, else the machine target,
else the model's refused reply, else the source — all in **masked** form: `⟦gN⟧` tokens stay visible and a locked
name shows as its locked rendering. Over a refused reply a note says why it was refused, from its findings: lost
formatting marks, letters of another alphabet, part in another language, else the checks under "What may be wrong".
Saving an edit that deletes or reorders a token is refused, naming the reason; a revised segment can be edited again.

**Edit vs accept.** The one main button is Save my edit once the text is edited, so Accept never silently discards an
unsaved edit, and a re-read of the list never replaces what the person is typing. Accept (`SegmentActions`) moves a
`FLAGGED` segment to `ACCEPTED` and confirms an already-`ACCEPTED` segment; it is refused on `PENDING` or `REVISED`, and
on a segment with no machine target (`There is no machine translation to accept — edit it or retry.`). Save my edit
(REVISED) keeps its behaviour.

**Retry.** Retry (with or without a note) is allowed whenever no run of the project is currently running; it is
refused as busy while one is. While a retry is in flight, Resume and the other review actions are disabled.

Requirements: FR-ALGO-01, FR-RESUME-03, FR-REVIEW-01..07. P6 reference: Translating, each run state, and Review queue
(side-by-side).

## screen-export {#screen-export}

Purpose: choose the destination and export the translated book.

| Control                   | JavaFX control                | Behaviour                                                                                                                                |
|------------------------------|----------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| Save as / Change… (card **Where to save**) | `Label` + `FileChooser`          | The destination as a short path (cut from the front when it does not fit, so the file name stays in sight) ("Books ▸ earth-gravity.uk.md", "(in your home folder)" beside it) whose tooltip is the full path; it is chosen, never typed. Defaulted from the source name and target language with the shared naming rule. **✦ Suggest a name** asks the model in a short progress dialog and the answer is used only on "Use this name"; when the author was kept in the source alphabet a hint says so, gone once the name changes; an edit of the title only says "The title changed. Press ✦ Suggest a name…" and asks nothing. Under it: "If a file with this name exists, BookLoom asks before replacing it." |
| Format                       | read-only `Label`                 | The book's original format (EPUB/FB2/MD/TXT) — export is same-format only; there is **no format chooser** (DD-30, FR-EXPORT-01)          |
| Title and author             | read-only `Label`s + `TextField`s | Original (read-only) and translated (editable); a book that names no author says "The book names no author"; the title's reason line names where it came from. A title with formatting marks shows them as `⟦0⟧` and the field keeps every one; an edit that is not saved says "Not saved: …" |
| Also save (side files)       | three `CheckBox`es (live)         | "Glossary (CSV) — reuse it for the next book" / "Bilingual copy (original and translation side by side)" / "Quality report (what needed review)" (FR-EXPORT-05) — the glossary and the report start checked and the bilingual copy unchecked, as in the mockup; each produces its file when checked; an existing chosen side file is asked about like the book |
| Banners                      | `Banner`s                         | Translating: "Pause or stop the translation to export. You can export what is done so far; the rest keeps the original text." [Pause]. Partial: "74 of 142 segments are translated. The other segments keep the original text". Nothing translated: "Nothing is translated yet." The export in the background: the screen is read-only until it ends |
| Tiles                        | stat tiles                        | Before any export, from the project: **74 of 142** segments done · translated without changes · reviewed by you · "checked when written" (—). After a written export, the first from the stored export ("70 of 142" segments written, also after a restart) and the fourth ✓ "checked: opens, nothing missing"; the middle two stay live. The four tiles are four equal columns of the row, in every language. The stored export's Proofread sentence is the first line of the checks list below (also after a restart), in the same indent as the ticked lines, never a loose line under the tiles |
| `⬇ Export book`              | `Button` in the toolbar           | Writes the book; unavailable while a run of this project is translating ("Pause or stop the translation to export") or nothing is translated ("Nothing is translated yet."), the reason beside it. When the book or a chosen side file exists it asks first ("Replace 2 existing files?" naming each path on its own line in the short form of Saved to — folders below the home folder or the whole folder outside it, then ▸ and the file name — which breaks only after a "/" or a "▸", never inside a name); Cancel writes nothing |
| Open folder · Open book      | `Button`s                         | After an export. Open folder shows the written file in the system file manager: `open -R` on macOS, `explorer.exe /select,` on Windows (an exit code of 1 still counts as success), `xdg-open` on its folder on Linux |

The partial-export statement names **pending segments** (not yet decided), **segments kept as source by choice** and
**segments kept as is** (a chapter number, a scene break — nothing to translate, decided with no model call) apart, so a
partial export never describes every remaining segment as the same kind of gap. The
**export-complete dialog** (`#dialog-export-complete`) is the export's **only** success notice — no `ok` toast
duplicates it; it opens also when the export finished in the background, and holds the row **Proofread** (the
stored summary: segments re-read, segments still waiting). A finished export is recorded on its project (`ExportRecord`) by the
window only; the command line keeps nothing.

States: **populated** (ready to export), **running** (a run translates: banner with Pause, action disabled), **partial**
(banner), **nothing translated** (banner, action disabled) and **exported** (checks, Open folder,
Open book). With no book open the screen shows only its tiles and the unavailable action.

### Suggest a file name — progress dialog {#dialog-progress-file-name}

One step: what was sent and the answer. Footer: "Cancel keeps the current name." · Cancel · **Use this name**, which
puts the name in Save as; Cancel keeps the current name.

### Export — progress dialog {#dialog-progress-export}

Export makes no model call, so the dialog holds two steps: **Check the translation** (the destination, the side files
and every segment's text, `ExportProgress.Step` VALIDATING) and **Write the file** (WRITING). Footer: Continue in
background and Cancel, which asks "Cancel the export? No file is written."; Esc hides and the activity chip reopens it.
On finish **Export complete** opens (`#dialog-export-complete`). The earlier "last check before saving" steps
(rereading next to the neighbours, retrying doubted segments) and the Write the file now button were removed in group
14 of `redesign-translation-pipeline`.

Requirements: FR-EXPORT-01..06. Export always writes the book back in its original format; converting to another format
is out of scope (DD-30). P6 reference: the page title reads "Export the translated book" before an export, "The translated book is ready" after one with nothing pending, and "Your book so far" after a partial one (a partial book is not "ready").

## screen-settings {#screen-settings}

Purpose: host the six settings tabs.

| Control | JavaFX control             | Behaviour                                                                  |
|---------|------------------------------|------------------------------------------------------------------------------|
| Tabs    | `TabPane` (`#settingsTab`)   | Providers / Models / Generation / Appearance / Automation / Storage & logs |

Each tab's fields, defaults, and ranges are specified in `07_SETTINGS.md`. **Built:** all six tabs, kept in SQLite across a restart (finalize 7.1–7.4), with the contents below; the Providers tab also shows the detected server engine (`07_SETTINGS.md#providers-tab`). Subtitle:
"Your books stay private when you use a local model. BookLoom sends your text only to the AI model you choose here." Keys are never saved, only
environment-variable names.

**How changes are saved (H1).** **Providers** and **Models** save explicitly through a pinned form footer: "● Unsaved
changes" · Cancel · Save; leaving them with changes (another provider, another tab, navigation, closing the window)
asks **Unsaved changes** — Keep editing · Discard · Save (`LeaveGuard` gains a dirty-form check). The other tabs
**apply at once** and say when: "Changes apply at once", "to the segments not translated yet", or "after BookLoom
restarts".

- **Providers.** List \| form side by side at every width (list 240, or 200 in compact; the form column capped at 860
  px, which makes the tab 1114 px wide at most, the outer width of every Settings tab; its footer pinned; in a form too narrow for the 190 px label column beside its widest control, each label sits
  above its control, L7). Detail header: the provider's name, "current" or **Use this one**, **Delete…** (confirm); while the provider is in use, Delete is off and its reason wraps on its own line under the header.
  **Summary card:** "Your AI model: Ollama · gemma4:e4b — ready ✓ · Answers in about 1 second · 7 models available" ·
  Test · Change model (outlined); neutral until a test passed, green after a passed one, red after a failed one.
  **Connection details** (fold; opens by itself when there is a problem, for a new provider, or
  with Show technical details): the GoText form — Name (a name another provider shows, ignoring case, is a finding
  that refuses Save) · Kind (Ollama / OpenAI-compatible) · Sign-in (None · Bearer
  token · API-key header + header name; key from environment variable, "set" / "not set"; a value that is not a
  variable name or reads like a key is refused) · Address (absolute `http`/`https` with a host, port 1–65535, no user
  name or password) · **Models
  endpoint** and **Inference endpoint** overrides (the inference one disabled for Ollama, with the reason) · Connect and
  request timeouts · Model (list + ↻, or typed) · Use custom headers (values may be `${env:NAME}`) · Use custom models
  (chips; a header name of up to 64 token characters). Each finding sits under its field (`#<field-id>-error`, the
  field's edge in the error role) once the person has typed or pressed Save; Save stays pressable, its hover names the
  first finding, and a press lists them all at the top of the fold; the store refuses the same description. **Checks** in plain words ("Ollama answers (41 ms)", "7 models found — the chosen one is there", "The model
  replied in 1.2 s") with **Details**; when Ollama or LM Studio on this computer (a loopback address) does not answer,
  the reason and the test dialog's verdict say "<Name> is not open. Open the app, then test again." instead of the
  failure's generic words, which stay for any other address or an answer with an error. `ProviderConfig` gains `displayName`, `auth`, `credentialRef`, `modelsPath`,
  `chatPath`, `headers`; header injection is in `:llm` `HttpExchange`; `ProviderVerifierImpl` takes an unsaved config.
  The test dialog is `#dialog-test-provider`; a test that an earlier failure ruled out (Models and Inference after a
  failed Test connection, with or without Test inference) keeps its tab and says "Not attempted — the connection
  failed first." instead of showing another test's request. A result row's **Details** keeps its whole width; the
  reason under the chip wraps.
- **Models** (decision 6). A read-only title "{model} · {provider}" for the current provider's current model, with "Each
  model keeps its own settings. All are optional — off means BookLoom picks the value per task." No chooser, filter,
  Refresh or list of models: a model is chosen on the Providers tab; with none chosen a line and the link **Open
  Providers** stand instead. The model facts (identity, quant, declared languages, licence, thinking hint, BookLoom's
  verdict, Found out from the program, structured answers, "Model facts as of {date}") are one hint-styled block
  (`#settings-model-facts`, `screen/ModelFactsBlock`) under the Providers form's model picker, not on this tab. **Use one temperature** (slider; off = the
  per-task defaults of `ChatRequests`); **Use context window** (number; filled in from what is loaded; read-only where the engine sets it, saying who does); **Limit answer length** (off = `OutputLimit` per request); **Advanced**: the field that carries the
  answer length (`max_completion_tokens` / `max_tokens`; not used for Ollama); **Thinking**: what thinking control the
  model offers, that BookLoom sends thinking off for draft, repair, proofread, names and brief calls, and Recommended
  (off) · Allow on proofreading and names · Always — no choice when the model has no control or always thinks;
  **Sampling**: what BookLoom sends (its temperature per call kind, neutral values where a server's defaults are not
  neutral) and Profile default · Custom (temperature, `top_k`, `top_p`, `min_p`; an empty field keeps the profile's
  value, a typed temperature is the Temperature row's My value). Pinned footer (H1).
- **Generation** (holds no setting): what the quality choice does (a read-only grid from `DialParameters`, "The same
  for every model."); Time limits: fixed (`CallLimits`, read by `RequestTimeouts`), including silence while streaming. The
  Models, Appearance and Automation cards stop at 860 px, Generation and Storage & logs and the one-line subtitle at 1114 px.
  Thinking and Sampling are set per model on the Models tab.
- **Appearance:** Theme; Language of the app ("Applies after BookLoom restarts." [Restart now]); **Show technical
  details** (G12). There is no Accent row and no Reduce-motion switch in the mockup README's tab.
- **Automation:** When to stop and ask you (Never — translate unattended · When something needs review · After every
  segment = `ReviewMode` UNATTENDED / ASSISTED / MANUAL); Default quality (By the AI model, chosen on a fresh
  installation · Fast · Balanced · Max quality; the line under it says By the AI model means Fast on a small model,
  Balanced otherwise); Open the review desk when a translation
  finishes with segments to review; Keep the computer awake (with the lid
  note); Reopen the last project. There is no OS-notification switch.
- **Storage & logs:** Your projects (saved in, size, saved as it goes, Open data folder, Make a backup…, Delete all
  data…); Logs (folder, kept 10 launches, Detailed diagnostic log, Open log folder, Save a diagnostic bundle…). Paths
  are shown short with the full path as tooltip. Delete all data… asks first (`dialog/DeleteDataDialog`, `DIALOG`
  size): what is deleted (all projects, translations, glossaries, providers, settings), what is never touched (the
  chosen book files, the exported files, the logs), a warning line when a translation is running or paused that it is
  stopped first; Cancel (default, Enter and Escape) · Make a backup first (writes the backup, then asks again) · Delete
  all data (danger outline). Confirming stops the run, deletes `bookloom.db` with its `-wal`/`-shm` files and restarts
  through Restart now's mechanism; a failed delete keeps the data and shows one error naming the data folder. About
  has Open log folder only; the data folder is opened from this tab.

P6 reference: Settings with each tab.

## dialogs {#dialogs}

All dialogs use `Dialog`/`Alert` (or `ModalCard`) in the modal host with scrim; progress dialogs sit on the work layer
(`#busy-card`). Layers, keys and sizes are in `#global-patterns` (G1).

### dialog-welcome {#dialog-welcome}

"Welcome to BookLoom" first-run dialog. Control: `Dialog`. P6 reference: welcome dialog. (The mockup README shows the
first launch as the empty Projects screen, `#screen-projects`; whether the dialog stays is open.)

### dialog-add-edit-provider {#dialog-add-edit-provider}

Add/edit provider with endpoint, kind, auth, and credential-reference fields, plus the Test connection / models /
inference trio (FR-PROV-06). The kind selects the client implementation (Ollama → native client; everything else →
OpenAI-compatible). Model fields come from live discovery when the provider offers it, and always allow **manual
model-ID entry** (a free-text field used when the server has no discovery endpoint — DD-38, FR-MODEL-02). One model
slot only: the translator (no judge or helper, no embedding). Controls: `Dialog` with `TextField`/`ComboBox`/editable
`ComboBox` and three test `Button`s each showing a per-stage result. **Planned:** the form lives in Settings ›
Providers (the Connection details fold, `#screen-settings`); the tests open `#dialog-test-provider`. P6 reference: Add
provider dialog. Built: under the address the detected-engine line with **Detect again** beside it (and, after a
detection with no answer, "The server does not answer, so the engine was not detected again."), the **Treat this server
as…** row (hidden for an app that cannot translate a book), the one-time inline offer of Ollama's own connection with
**Use it** and **Keep as is**, and a fourth check row, **Test advanced features**, which reads "Advanced features
(optional, uses the model)" until it runs and then one verdict line per check (`07_SETTINGS.md#providers-tab`). The
inference and advanced rows have a second button under the first, **Test with details**
(`#settings-test-inference-details`, `#settings-test-advanced-details`), which runs the test and opens
`#dialog-test-provider` at once; the first button runs it quietly.
Also built: the engine help — the address hint `http://127.0.0.1:9931/v1` for llama-server, the Unsloth key hint and
tools line under the address, LM Studio's "has no model" sentence on a failed id check, the one-time line under the
model entry when an `@variant` was removed, and a notice at Start when LM Studio will load the model with its own
settings; under the summary card the privacy line ("Your book stays private when you use a local model.", naming the
host for a provider outside this computer) and, for LM Studio, the note about its server log; the neutral "cloud" label
beside cloud models in the model list. No consent dialog or acknowledgement box.

### dialog-test-provider {#dialog-test-provider}

**Built.** Test connection / models / inference / advanced features: a verdict banner first ("The model replied
correctly. Translation can start."); the request line (method and full URL, Copy as curl with the key hidden and the
body exactly as sent); three columns — **Body** (request JSON, indented) \| **Status / Time / Model load (Ollama) /
First token / Speed / Tokens / Structured** \| **Response** (indented when it is JSON, else as it came), each pane
scrolling inside its column so the banner never overlaps; footer: switch between the tests · **Stop** (while a test
runs) · Close. The request line is the route the engine was actually reached on.

States: *not run* ("Not tested yet."); *waiting* — opened by **Test with details** (or the summary card's Test), the
request line and the body show as soon as the request is sent, the Response column reads "Waiting for the model" and
Time counts up (`#test-metric-time`); *finished* — the reply, the verdict and the figures replace the wait, and the
dialog stays open until Close. A stage that has ended while a later one still runs already shows its result. Close or
Escape during a run asks `#test-close-card` ("Close while the test is running?": **Stop and close** · **Close and keep
running**). The quiet Test buttons never open this dialog, and no model test opens the progress dialog.

The Advanced features dialog starts with what the test is for (`#test-advanced-intro`), then `#test-checks`: one row
per check (`#test-check-<token>`) with Asked, Came back and Verdict, and one line per call ("Call 1: 1.2 s · 34.0
tok/s"); the Body and Response columns list every call under "<check>, call <n>".

### dialog-provider-binding {#dialog-provider-binding}

Resume-time provider/model prompts protecting per-project consistency (DD-31, FR-PROV-09, FR-PROV-10). Two variants,
both `Alert` (confirmation): (a) **bound provider/model unavailable** — the project's bound provider or model could not
be verified; offer to fall back to the current default (only on confirm) or cancel; (b) **settings differ from the
project's last-used** — the current settings default differs from what this project last used; offer *apply the new
provider/model to this project* or *continue with the previously-used one* (default: continue). **Planned wording
(needs the project store):** **AI model not answering** — Try again · Use another AI model… · Not now; **A different
model is chosen** — Use the earlier model · Continue with the new one. P6 reference: Provider/model binding prompt.

### dialog-add-glossary-term {#dialog-add-glossary-term}

**Ships in this build.** Add a glossary term: source, target, type, gender, State (suggested, pinned or locked). The dialog refuses a duplicate
source term — by its lemma or any of its forms — and refuses locking a term that has no target (`A locked term needs a target.`). Control: `Dialog`
(`dialog/AddTermDialog`; `AddRecurringTermDialog` for one recurring word or title).
FR-GLOSS-04. P6 reference: Add glossary term.

### dialog-retry-with-note {#dialog-retry-with-note}

**Built** as an **inline panel inside the review desk**, not a second dialog (F1, `#screen-review`): "Try again with a
note…" opens a `TextArea` note field and a checkbox offering **lower temperature for this retry**, with Cancel and "Try
again with this note" (Ctrl/⌘+Enter while the panel is open). FR-REVIEW-A2. P6
reference: Retry with note.

### dialog-confirm-irreversible {#dialog-confirm-irreversible}

**Ships in this build.** A yes/no card (`#confirm-card`) asked before something that cannot be undone, in the modal host:
**Stop the run** (from the Translating screen's Stop and the banner's Stop; decided segments are kept; **Planned**
title **Stop translating?**, buttons Keep translating · Stop, text in `#run-states`), **Discard this project** (Import's
Cancel, only when the project holds work: a run began or a later step is done) and **Quit BookLoom** (closing the
window while a run or any activity is under way; confirming stops the work and closes). The safe answer is
the default: **Cancel** (`#confirm-cancel`) is the default button and takes the focus, Escape and a click outside do
nothing but close the card, and only the confirming button (`#confirm-yes`, worded for the action and in the danger
look) runs the action. Review's Leave for later discards nothing and asks nothing. A card whose answer something waits on (the
open-another question while a run is stopping) keeps its buttons disabled until the answer is carried out. Control: `Dialog`. P6 reference: Confirm dialogs.

### dialog-confirm-delete {#dialog-confirm-delete}

Confirm deleting a provider (or, Planned, removing a project: `Remove project…` deletes this project's saved work only).
Control: `Alert` (confirmation). P6 reference: Delete provider?.

### dialog-unsaved-changes {#dialog-unsaved-changes}

Warn on navigating away from unsaved edits. Control: `Alert` (confirmation). **Planned:** in Settings › Providers and
Models only — Keep editing · Discard · Save (H1). P6 reference: Unsaved changes.

### dialog-error-with-details {#dialog-error-with-details}

Error dialog with an expandable technical-details section surfacing the typed `AppError` safe details (FR-NOTIF-03,
FR-NOTIF-04): a plain message, "Details for support", Copy details (`notify/ErrorDialog`). Control: `Alert` (error)
with expandable content. P6 reference: Translation failed.

### dialog-export-complete {#dialog-export-complete}

**Ships in this build.** Shown once the run's export stage finishes writing the book: the written path, the format,
and an `Open folder` action that shows the file in the system file manager. It is the export's **only** success
notice — no `ok` toast duplicates it. **Planned content:** Saved as (the short path, breaking only after a "/" or a "▸"; the tooltip and Copy path keep the whole path; Copy path is a secondary button on the first line's baseline), Check, Size, Also saved, Proofread (segments
re-read · waiting); Close · Open folder · Open book. Control: `Dialog` (`dialog/ExportCompleteDialog`). P6
reference: Export complete.

### dialog-about {#dialog-about}

About dialog (product name, version, MIT license). The version comes from the build-generated version resource
(`AppVersion` reader — DD-50, FR-UI-09): the tag-injected full version in release artifacts, **`dev`** in any
non-release build. Control: `Dialog`; the only dialog that closes on a click outside. P6 reference: BookLoom (about).

### Other dialogs {#dialogs-other}

**Planned** unless a built dialog is named (mockup README, "Other dialogs"):

| Dialog | When | Code |
|---|---|---|
| Add to the glossary | + Add (built) | `dialog/AddTermDialog`, `AddRecurringTermDialog` |
| Stop translating? | Stop — Keep translating · Stop | `ConfirmDialog` |
| Unsaved changes | Leaving Providers or Models with changes — Keep editing · Discard · Save | new |
| Cancel the export? / Write the file now? | Export dialog footer — they open above it (G1) | `ConfirmDialog` |
| Delete provider / Remove project | Settings / Projects | `ConfirmDialog` |
| Open another book? | Dropping a book while a translation exists — Open as a new project (primary) · Replace and delete this translation · Cancel | `OpenAnotherBookDialog` |
| Model work is running | Leaving during long work — Stay · Continue in background | `LeaveDialog`, `LeaveGuard` |
| Error with details | Unreadable file and other hard failures | `notify/ErrorDialog` |
| AI model not answering / A different model is chosen | Continuing a project — Try again · Use another AI model… · Not now; Use the earlier model · Continue with the new one | new (persistence) |
| Same language pair · Rename · Translate into another language | Project names (`#project-names`) | new |
| About | Title bar (built) | `AboutDialog` |

## toasts {#toasts}

Toasts (native token-styled JavaFX nodes stacked in the shell) come in four types — ok / info / warn / err — specified
with their triggers in `11_NOTIFICATIONS_AND_ERRORS.md#toasts`. FR-NOTIF-01. P6 reference: Notifications.
Bottom-right, 16 px inset, 360 px wide, newest at the bottom, at most 4; success and info stay 5 s, warning, error and
toasts with an action 12 s; each has ✕; one optional action (`ToastAction`, "Review the results"); while a dialog or
visible work is open, feedback is a line in its footer, not a toast. The occasions are a closed list (`ToastOccasion`,
`11_NOTIFICATIONS_AND_ERRORS.md#toasts`).

## banners {#banners}

Persistent banners in three severities — info / warn / err — e.g. language-mismatch (warn), DRM-blocked (err),
provider-error (err). FR-NOTIF-02. Specified in `11_NOTIFICATIONS_AND_ERRORS.md#banners`. **Planned (L3):** run banners
(provider unreachable, stuck, gave up, model missing, cannot start, welcome back, finished) and the hidden-work banner
sit in the pinned slot `#shell-banners` and show on every screen while they apply, with "Go to Translating"; their
wording is the Banner column of `#run-states`.

## empty-states {#empty-states}

Every list screen has an empty state (FR-NOTIF-05): Projects (first launch, `#screen-projects`; "No project matches
'xyz'." for a search with no hits), the review desk ("Nothing needs your review"), Providers (no providers configured), the Import text browser ("Nothing matches
'xyz'."), and the Names & style glossary and Recurring terms tables ("No names yet. Scan the book for them, or add one."
and "No recurring terms yet. They are found when you prepare names, or while translating."; "No name matches the search"
while a search hides every row). P6 reference: each empty state in the mockup.

## control-mapping-summary {#control-mapping-summary}

| Mockup widget      | JavaFX control                    |
|---------------------|--------------------------------------|
| Segmented picker   | `SegmentedButton` / `ToggleGroup` (+ the 2 px selected bar, G11) |
| Side-by-side panes | two `TextArea`                    |
| Data table (editable) | `TableView`, `FLEX_LAST_COLUMN`, fixed cell size |
| Read-only grid     | bordered `GridPane`               |
| List \| detail split | `SplitPane` with divider positions and minimum sizes |
| Chapter tree       | `TreeView`                        |
| Prompt section     | `TitledPane`                      |
| Formatting marks   | detail panes: `TextFlow` chips; editors: `TextArea` + `TextFormatter` |
| State marker       | `Label` + Ikonli icon + word      |
| Toggle             | `ToggleSwitch`                    |
| Tabs               | `TabPane`                         |
| Dialog / alert     | `Dialog` / `Alert` / `ModalCard` on `ModalHost`; progress dialogs on the work layer |
| Toast              | Native token-styled nodes (`ToastStack` + `ToastAction`) |
| Ticking figures    | `FigureLabel` (no re-layout per tick) |
| Width classes      | `LayoutClass` pseudo-classes (no CSS media queries in JavaFX) |
| Icon               | Ikonli                            |

No new library is needed (JavaFX 26, ControlsFX, Ikonli Feather); nothing needs a second `Stage`.
