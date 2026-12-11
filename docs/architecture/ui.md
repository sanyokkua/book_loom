# UI architecture

*How `:ui`, the JavaFX window, is built: its screens, how background work reaches the screen safely, themes, the two
interface languages, accessibility, how errors are shown and how the window is tested. For developers changing a
screen, and for the owner to recall the choices.*

`:ui` uses only `:api`, `:util` and `:pipeline` (plus JavaFX). `:app` builds the window around it. No other module
sees JavaFX, so the translation engine runs the same without a window.

## Package structure

Packages under `ua.bookloom.ui`:

| Package | Holds | Examples |
|---|---|---|
| `ua.bookloom.ui` | The window frame built in code, navigation, start-up helpers | `AppShellView`, `NavColumn`, `Navigator`, `ViewNames`, `GuiceControllerFactory`, `UiModule`, `WindowLaunch`, `SessionInfo` |
| `.screen` | One view and a thin controller per screen, and the parts they are built from | `ImportController`, `BookBriefController`, `NamesStyleController`, `TranslatingController`, `ExportController`, `SettingsController`, `ProjectsController`, `ReviewDeskCard` |
| `.control` | Shared controls | `StepFooter`, `Banner`, `StatTile`, `SearchableCombo`, `TwoColumns`, `Wrapped`, `Tips`, `Motion`, `SmoothScroll` |
| `.dialog` | Confirmation and input cards | `ConfirmDialog`, `ExportCompleteDialog`, `ModelPickDialog`, `LeaveDialog` |
| `.state` | The state mirror, the run session and view models | `StateMirror`, `RunSession`, `TranslationRunner`, `RunStarter`, `CurrentProject`, `BookBriefViewModel`, `ReviewViewModel`, `FxThread` |
| `.i18n` | Message bundles and language choice | `Messages`, `MessageKey`, `LocaleProvider`, `OsLocaleProvider`, `ErrorWords` |
| `.theme` | Light and dark themes | `ThemeController`, `ThemeMode`, `ThemeBlock`, `ColorSchemeProvider`, `StyleClasses` |
| `.notify` | Error cards and toasts | `ErrorPresenter`, `ErrorDialog`, `Toasts`, `ToastStack`, `Severity` |

Resources are in `modules/ui/src/main/resources/ua/bookloom/ui/`: `theme.css`, `i18n/messages_en.properties`,
`i18n/messages_uk.properties`, and each screen's FXML file in `screen/`.

How screens are wired:

- A screen is an FXML file plus a controller that Guice creates (`GuiceControllerFactory`). The controller gets its
  helpers through its constructor and never creates them with `new`. The window frame and the small dialog cards are
  built in code, because an FXML file for an empty frame says less than the code.
- Every screen is a value of `ViewNames`: `PROJECTS`, `IMPORT`, `BOOK_BRIEF`, `NAMES_STYLE`, `TRANSLATING`, `EXPORT`,
  `SETTINGS`. Each value carries its title keys, step number, FXML file and icon, so the navigation column is made from
  the enum and no code names a screen by a string.
- `UiModule` checks at startup that everything `:ui` needs is wired, so a missing piece fails at once, not at the
  first click.

## Screens

The five numbered steps, each with a footer naming the provider and model:

| Step | Screen | What it does |
|---|---|---|
| 1 | Import | Opens a book and shows its format, declared language, cover, chapter tree and verdict. A book that was imported before opens its project instead of making a second one. A book opened while a project is open becomes a new project with no question; a running translation is stopped first while the verdict line says "Stopping the run..." (`ImportGuard`). **Translate automatically** runs everything in one press: the run fills the brief, prepares the names, translates and proofreads. It is disabled, with the reason as its tooltip, until a model and a target language are chosen. **Continue to Book Brief** is the step-by-step way. While a run is at work, paused or stopped, the screen offers **Go to Translating** instead (`ImportAutoAction`). |
| 2 | Book Brief | Languages (any language Java can name, not only the offered list), who narrates, how names are handled, the quality setting, and the "Also translate" switches. Read-only while a run works; the languages lock once a segment is translated. |
| 3 | Names & style | The glossary (one row per name with its forms), Scan, Review, Translate and Stop, CSV import and export, and an automatic names pass with Undo all. |
| 4 | Translating | A summary strip, a live card with Simple and Detailed rows and each call's prompt and reply, the activity log, provider-error banners (Skip segment, Retry now), Proofread stage chips, and the review desk (accept, edit, revert, skip, apply a proposal, Changed by proofread, Undo proofread, Try again with the context rebuilt from the current glossary and settings). |
| 5 | Export | Save as, side files, tiles from the project and the last export, banners for a book that is translating, partly done or empty, the folded "Names and dialogue in the book" report (counted again from the stored texts each time; a split row opens Names & style with that row selected; `RenderingsFold`, `RequestedRowSelector`), and the export-complete dialog. |

Outside the steps:

- **Projects** lists, opens, continues, renames and removes stored projects. The window opens here. Only one
  translation runs at a time; importing or switching while a run can continue asks first.
- **Settings** has tabs: Providers (shows the detected engine; Test checks the form as typed, in three stages), Models
  (name filter, rows per engine, overrides), Generation (what each quality setting does), Automation, Appearance (theme
  and interface language; the language applies after a restart) and Storage & logs.

The title bar shows the run and a connection chip. The window opens at 1024 × 700 and can shrink to 960 × 640; at
narrow widths the title bar hides items by priority. Screens must fit on macOS, Windows and Linux, whose fonts measure
text differently: wrapping labels use `Wrapped.wholeLines`, buttons that must stay whole set
`setMinWidth(Region.USE_PREF_SIZE)`, and crowded rows wrap instead of squeezing.

## The state mirror and the FX thread rule

JavaFX has one thread that draws the window, the FX Application Thread. A control may only be changed on that thread;
changing it from another thread can corrupt or crash the window. Translation runs on background threads. So something
must carry news from the background to the screen safely. That something is the state mirror.

Think of `StateMirror` as a notice board. The engine pins news on it from any thread; the screens only read the board.
Pinning always happens on the FX thread, because each pin is handed over with `Platform.runLater`.

- `StateMirror` is one shared object (`@Singleton`) that holds what the screens show about the current run: its state,
  figures, failure, report, the activity log (at most 500 entries), the live card and the review section. Screens can
  read its properties but not change them.
- Its `publish*` methods are the only way to change it. Each one wraps the change in `Platform.runLater`, so it can be
  called from any thread, and changes arrive in the order they were made. There is deliberately no second path: two
  paths would make the rule impossible to check.
- `TranslationRunner` starts a run on the `@BackgroundExecutor` pool and listens to the `TranslationJob`
  (`JobListener`). It turns each event (segment started, drafted or decided, model call started or finished, paused,
  finished) into a `publish*` call. Controllers watch the mirror and never ask the engine directly.
- When a run ends, `TranslationRunner` first stops the clock that ticks the progress figures, then publishes the run's
  outcome. So no late tick can land after the final state and show stale numbers.
- Pause, resume, stop and skip are calls from the screen into the `TranslationJob`; their effect comes back as events,
  and so as mirror updates.
- `FxThread.run` runs a callback at once when already on the FX thread, otherwise later on it. It is used for the
  results of other background work, such as a provider test.
- Frequent updates (live progress, ticks) are batched or driven by a clock, not one `runLater` per event. Nothing logs
  inside layout code, a table cell's `updateItem` or a listener that fires often, which would flood the log.
- Long work (runs, provider checks, file reading) never runs on the FX thread. Many small waits use the virtual-thread
  `@IoExecutor`.

## Theming

- **Colours are named roles.** `theme.css` defines every colour once, as a named role on `.root`, for example
  `-color-primary: #a58075;`. Every other rule uses the role names, never a colour value. A screen class may not call
  `setStyle` at all; the architecture test `NO_INLINE_STYLE_IN_UI` fails the build if one does. Why: a colour change is
  then one line, and dark mode cannot miss a widget.
- **One set of roles, two sets of values.** The light values sit on `.root`, and `.root.theme-dark` gives the same
  roles dark values. Switching the theme toggles one style class on the window's root. `ThemeController` holds the
  choice (`LIGHT`, `DARK` or `SYSTEM`, stored as the setting `ui.theme`), and `ColorSchemeProvider` reads the operating
  system's light or dark choice for `SYSTEM`.
- **Brand colours.** Charcoal, Slate, Sand Dollar and Cognac, with muted status colours. Status shown as words uses its
  own text role, because the fill colour is too light to read as text.
- **Readable in both themes.** Text has a contrast of at least 4.5 : 1 against the surface behind it, and icons and
  control edges 3 : 1 (WCAG AA). `ContrastTest` computes this from the real colour values.
- **Reduced motion.** Every animation lives in `Motion`, and all of them stop when motion is reduced. Who decides, in
  order: the environment variable `BOOKLOOM_REDUCE_MOTION`, then the system property `bookloom.reduceMotion`, then the
  operating system's setting. The first one that says yes (`1`, `true`, `yes`, `on`) or no (`0`, `false`, `no`, `off`)
  wins, in both directions: `BOOKLOOM_REDUCE_MOTION=0` turns animation on even when the system asks for less motion.
  Motion never carries information alone: with animation off, each change still shows at once. The test tasks set the
  property, so tests see final states without waiting.

## Internationalisation

- Two bundles: `messages_en.properties` (the default) and `messages_uk.properties`. They must have the same keys.
- Messages use ICU's `MessageFormat` (`com.ibm.icu.text.MessageFormat`), not Java's own. Why: only ICU knows the
  Ukrainian plural forms (one, few, many, other), as in "1 розділ, 2 розділи, 5 розділів". A pattern that cannot be
  read is shown as it is, with one WARN line.
- Every message is reached through the `MessageKey` enum, never a string. `MessageKeyRegistryTest` checks that every key
  exists in the bundles and none is unused; `FxmlMessageKeyTest` checks the keys the FXML files name.
- `Messages` chooses its language once, at first use, so a screen is never half in one language. `OsLocaleProvider`
  chooses Ukrainian when the operating system is Ukrainian and English otherwise. The Appearance tab can store a
  choice as `ui.language`; it applies after a restart.
- The 34 languages offered for translation are a convenience list; any language Java can name works as source or
  target. They have nothing to do with the two interface languages.
- Words: privacy is always "private when used with local models". Error words are chosen from the error code
  (`ErrorWords`), so the window never shows a raw exception message.

## Accessibility and affordances

- Every control a person can operate (button, switch, field, list, column header) explains itself on hover.
  `TooltipCoverageTest` walks the real screens and states and names any control without a tip.
- The keyboard alone can work each workflow screen. `FocusTraversalTest` presses Tab again and again on Import (both
  states), Book Brief, Names & style, Translating (running and review), Export and the results dialog. It checks that
  every operable control is reached and that the focus comes back round to the start, so nothing is out of reach and
  nothing traps the focus.
- Contrast and reduced motion: see [theming](#theming).
- These tests run in the ordinary `:ui` test task, so a failure fails the build.

## Error presentation

Failures reach the window as `AppError` values (see the [error envelope](overview.md#error-envelope)).

- A hard failure is shown by `ErrorPresenter` as a card in the window: its title and message, the technical details
  folded below, a Copy details button, and Retry when the error is `retryable`. The failure that ends a run gets its own
  wording, saying that the translated segments are kept.
- A smaller outcome is a toast (`Toasts`, shown in `ToastStack`).
- A stop the person asked for (`cancelled`) is not shown as a failure.
- Details come only from `SafeDetails`; the `cause` is never shown.

For example, a provider that does not answer gives `unreachable`, which is retryable, so its card offers Retry. A
missing model gives `modelNotFound`, which is not, so its card offers only Dismiss.

## How UI tests work

- **No screen needed.** UI tests run on JavaFX 26's built-in headless platform (`glass.platform=Headless`, set in the
  shared test settings, ADR-0019), so they run on a build server with no display. `FxTestBase` gives a faster TestFX
  set-up than `ApplicationTest`.
- **Tests check behaviour, not wiring.** Property to screen: change a view-model property or call a mirror `publish*`,
  then check the control changed. Screen to action: press the control, then check that a recording fake received the
  call. Bindings are never inspected.
- **Screens and states.** `ConformanceCases` lists each screen in each state, and `ConformanceTestBase` shows it.
  `ScreenConformanceTest` checks that the named parts of each screen paint with the expected colour roles in both
  themes, and `ScreenConformanceCoverageTest` checks that every reachable screen has a case. The old design mockup is
  kept beside the tests in `modules/ui/src/test/mockup/` as a historical drawing; the window has moved on from it, and
  only `ThemeTokenCatalogueTest` still reads its list of colour role names.
- **Fit tests.** `FitMatrix`, `FitProbe` and `DialogFitTest` check that text fits at the supported window sizes. Text
  is measured with the system's own font, so a test green on macOS can fail on Linux. Before pushing a change to a
  screen, a dialog or UI words, run `scripts/ci-linux-ui.sh` (see [quality and CI](../development/quality-and-ci.md)).
- **Language tests** (`modules/ui/src/test/java/ua/bookloom/ui/i18n/`): same keys in both bundles, valid ICU patterns,
  all Ukrainian plural forms, language choice.
- **Visual checks.** The `visual` test set needs a fixed environment, runs only by hand and is not part of `check`.
- To run the module's tests: `./gradlew :ui:fastTest`, or the focused loop in [testing](../development/testing.md).

## See also

- [Overview](overview.md), [Document engine](document-engine.md), [Decisions](decisions.md)
- [Testing](../development/testing.md), [Quality and CI](../development/quality-and-ci.md)
