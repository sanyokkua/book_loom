# Running and debugging

*How to run the app and the command line, where they write, how logging works, and the headless end-to-end proof. For contributors.*

## Running

```bash
./gradlew :app:run                # the BookLoom window: opens 1024x700, minimum 960x640
./gradlew :app:run --debug-jvm    # waits before main, listening on 127.0.0.1:5005
```

`run` is a plain `JavaExec` with the main class `ua.bookloom.app.bootstrap.Launcher`, started on the **classpath**. A
green `:app:run` therefore says nothing about the module graph. The packaged image proves that
([Packaging](getting-started.md#packaging)).

**Three warnings print on every run, and none matters:**

- `Unsupported JavaFX configuration: classes were loaded from 'unnamed module'` (the classpath start);
- `System::load has been called by … NativeLibLoader` (native access is switched on for test tasks only);
- `sun.misc.Unsafe … HiddenClassDefiner` (inside Guice). This one is switched off for `:app:translate` below, but not here.

**Provider keys work with `:app:run` too.** A Gradle daemon started before you exported a key never sees it, and an
IDE or Dock launch never sees a shell's `export`. BookLoom's one lookup (`ua.bookloom.app.SystemEnvironmentVariables`)
reads the process environment, then the user's OS store, at call time. The OS store is `launchctl getenv` on macOS, the
registry user and machine environment on Windows, and `environment.d` plus `/etc/environment` on Linux. So
`launchctl setenv NAME value` works without restarting the daemon or the window. How to set a key per OS:
[Provider keys](getting-started.md#provider-keys).

### What the window does

The whole workflow has five numbered steps (Import, Book Brief, Names & style, Translating, Export), plus Projects and
Settings.

- **Import.** Open a book in one of four formats (EPUB, FB2, Markdown, TXT). The card shows the format, declared
  language, cover and chapter count. It refuses a DRM-protected or unsupported file. It shows the book's structure
  tree and its round-trip check.
- **Book Brief.** Source and target language (any language the JDK can name, or Auto for the source), tone and style,
  the policies for names, foreign passages, footnotes and units, who narrates, the quality dial (Fast, Balanced, Max),
  the "Also translate" switches, and a file name the model can suggest.
- **Names & style.** The glossary, with search, Scan, Review with model, Translate, and CSV import and export. Or one
  "Prepare names automatically" pass with Undo all.
- **Translating.** Start, pause, resume, stop. A live panel shows every model call and the activity log. A banner
  shows provider errors with Retry now and Skip segment. The review panel (accept, edit, revert, leave for later,
  apply a proposal, retry with a note) sits in the same screen.
- **Export.** Save to a place, and write the side files (glossary CSV, bilingual HTML, quality report). Export makes no
  model call. When it ends, a dialog offers to show the file in the file manager. A stopped or partial run can be
  exported, and whatever it did not translate stays in the source language.

To verify a provider, open Settings › Providers: it checks the connection, then the models, then runs a test
inference, and shows how long each took. Choose a model and start. Pause and Stop also abort the request in flight.

The window translates one book at a time. Opening another book opens it as a new project without asking; a translation
that is still running is stopped first. The finished segments are saved, and the run continues from Projects. The Projects screen lists, opens,
continues, renames and removes stored projects.

### Review mode

Settings › Automation › "When to stop and ask you" sets the mode. It is stored as `run.reviewMode` and applies from
the next run start.

| Mode | What happens |
|---|---|
| `Unattended` (also `auto`; the default) | nothing pauses the run |
| `Assisted` (also `semi-manual`) | the run pauses on a flagged segment and on an error |
| `Manual` | the run also pauses after every segment |

A launch setting overrides the stored choice for that launch: the environment variable `BOOKLOOM_REVIEW_MODE`, else
the system property `bookloom.review.mode`. For `:app:run`, hand it to the started JVM, for example
`JAVA_TOOL_OPTIONS="-Dbookloom.review.mode=manual"`. Settings then names the setting that decides. A value that names
no mode counts as set, means `unattended`, and is named once in the log. The command line always runs unattended. The
mode shows on the Translating screen's ready card and in the session facts of the detailed log.

### Storage, settings and language

**Storage.** The window keeps its settings, providers, books, projects and every decided segment in SQLite
(`bookloom.db` in the data folder, in WAL mode; ADR-0043). A run can be resumed after a restart, and the theme,
provider, model and brief are remembered. If the database schema or the shape of stored records changed, the old file
is renamed `bookloom.db.old-<time>` and a new one is created. There is no migration before the first release. The
command line and most tests use the in-memory adapters and never create `bookloom.db` (ADR-0034).

**Settings.** Six tabs: Providers, Models, Generation, Appearance (theme and interface language), Automation, and
Storage & logs.

**Interface language.** The first launch follows the operating system: a Ukrainian locale shows `uk`, anything else
`en`. Settings › Appearance has a language chooser (`en` or `uk`, stored as `ui.language`) and a Restart now button,
because the choice applies after a restart. To see Ukrainian without changing the OS or the setting:

```bash
./gradlew :app:run -Duser.language=uk -Duser.country=UA
```

The build script does nothing special for this. Gradle copies `user.language`, `user.country`, `user.variant` and
`file.encoding` from its own JVM into every JVM it starts, so `OsLocaleProvider` sees `uk_UA`. The log then says
`OS locale uk_UA is Ukrainian, displaying uk`.

### Startup log lines

These three lines tell you which environment and folders a run used:

```
INFO [main] ua.bookloom.app.bootstrap.Launcher - app started version=dev environment=DEV dataDir=… logDir=…
INFO [JavaFX-Launcher] … BookLoomApplication - injector built and two-phase init complete
INFO [JavaFX Application Thread] … BookLoomApplication - window shown, initialView=IMPORT
```

### Where the app writes

`ua.bookloom.util.paths.AppPathsResolver` chooses the folders. `-Dev` is added to the name in the dev environment.

| OS | Data (holds `bookloom.lock` and `bookloom.db`) | Logs (`bookloom.log` and rolled files) |
|---|---|---|
| macOS | `~/Library/Application Support/BookLoom[-Dev]` | `~/Library/Logs/BookLoom[-Dev]` |
| Linux | `$XDG_DATA_HOME` or `~/.local/share/bookloom[-dev]` | `$XDG_STATE_HOME` or `~/.local/state/bookloom[-dev]/logs` |
| Windows | `%LOCALAPPDATA%\BookLoom[-Dev]` | `%LOCALAPPDATA%\BookLoom[-Dev]\logs` |

**Environment.** The first match wins: `BOOKLOOM_ENV` (`dev` or `prod`), then `-Dbookloom.env=prod`, then jpackage's
`jpackage.app-path` property, then **dev**. Packaged images are marked `prod` by `scripts/jpackage-common.sh`. Never set
`prod` in a development run: it points a debug session at the user's real data.

`BOOKLOOM_DATA_DIR`, when it is an absolute path, replaces the whole per-OS layout (logs go to its `logs/` child).
`./gradlew :app:run` and `:app:translate` (and so `scripts/e2e-fixture.sh`) set it to the repository's git-ignored
`.temporary_context/dev-data` unless you set it yourself. A development machine therefore keeps no BookLoom files
outside the checkout.

**Startup order** (`Launcher`): resolve the environment, resolve the paths, create the folders, lock
`dataDir/bookloom.lock`, resolve the log level, configure Logback, publish `StartupContext`, then `Application.launch`.
Nothing before the Logback step may log. An ArchUnit rule (`bootstrap-no-static-logger`) enforces this. Exit codes:
**0** means another instance already runs (a refusal, not a failure), **1** means startup failed.

### Switches for development and diagnosis

Three more settings change the window itself. They are for testing and bug reports, not for daily use.

| Setting | Values | What it does |
|---|---|---|
| `BOOKLOOM_WINDOW` (environment variable) | five values separated by spaces: `x y width height maximized`, for example `120 80 1200 800 false` | Puts the window at that place and size. BookLoom itself sets it when you press Restart now (Settings › Appearance), so the new copy opens where the old one was. An ordinary launch has no such variable and opens at the default size. A value that cannot be read, has a width or height of zero or less, or points at a place on no screen (a monitor was unplugged) is ignored, and the window opens at its default place. |
| `bookloom.smoothScroll` (system property) | `false` switches it off; anything else, or not set, leaves it on | Smooth mouse-wheel scrolling. One wheel notch glides over a few frames instead of jumping. Set `false` to get JavaFX's plain scrolling, for example to see whether a scroll problem comes from the glide. |
| `bookloom.log.scroll` (system property) | `true` switches it on; default off | Writes one `TRACE` line for every scroll event (`deltaX`, `deltaY`, inertia, units). Use it to capture a trackpad problem for a bug report. It costs frame time. See [Measuring scroll smoothness](#measuring-scroll-smoothness). |

`:app:run` does not pass `-D` options to the started JVM, so hand the two properties over with `JAVA_TOOL_OPTIONS`:

```bash
JAVA_TOOL_OPTIONS="-Dbookloom.smoothScroll=false" ./gradlew :app:run
JAVA_TOOL_OPTIONS="-Dbookloom.log.scroll=true" ./gradlew :app:run
```

---

## Logging

**Log level.** `BOOKLOOM_LOG_LEVEL` sets it, else the system property `bookloom.log.level` (`TRACE`, `DEBUG`, `INFO`,
`WARN`, `ERROR`, in any letter case), else the default: `INFO` for an installed (`prod`) app and `TRACE` for a
development run. The window and the command line use the same rule. A value that is not a level falls back to the
default and logs one `WARN` line naming it. Every other logger stays at `WARN`, so a library never drowns BookLoom's
own lines. Book text, prompts and model replies are written only at `TRACE`, never at `DEBUG` or above
(`.claude/rules/logging.md`).

**Where the log goes.** A development or packaged run writes `bookloom.log` into the folder in the table above. On
macOS a dev run writes `~/Library/Logs/BookLoom-Dev/bookloom.log`.

A **test** run writes its own log: `modules/<module>/build/test-logs/test-<worker>.log`. There is one file per test
JVM, because a module's tests run in parallel forks. `<worker>` is Gradle's test-worker id, and the newest file is the
last run. Today `:app`, `:document`, `:llm` and `:pipeline` have it (`src/test/resources/logback-test.xml`). To read one
at `TRACE`:

```bash
BOOKLOOM_LOG_LEVEL=TRACE ./gradlew :<module>:test --tests '<class>' --rerun
```

**A development run's `TRACE` default is verbose.** It writes about 37 lines per segment, so a book of 5,000 segments
produces roughly 50 MB of log. Translate a large book with `BOOKLOOM_LOG_LEVEL=INFO` unless you are following one
segment through its log.

### The detailed log (the one to share)

Beside `bookloom.log`, a run can write `bookloom-trace.log` in the same folder. On macOS that is
`~/Library/Logs/BookLoom-Dev/bookloom-trace.log` for a dev run and `~/Library/Logs/BookLoom/bookloom-trace.log` for an
installed app.

- **Content.** Every BookLoom line down to `TRACE`, prompts, replies and book text included. One line per event (a
  line break inside a message is written as ` ⏎ `), with the `job` and `segment` on each line.
- **Size.** It rolls at 20 MB into `bookloom-trace.1.log.gz` to `.4.log.gz`, about 100 MB at most.
- **When it is on.** On by default in a development run, off in an installed app. `BOOKLOOM_TRACE_FILE=1` (or
  `-Dbookloom.trace.file=true`) turns it on for one launch. `0` or `false` turns a dev run's log off. The lasting way
  is the Settings › Storage & logs switch. It writes the marker file `detailed-log.on` in the data folder and applies
  from the next launch. The variable or property wins over the marker file, and a development run writes the log
  whatever the switch says.
- **What it does not change.** `bookloom.log`, the console and their level stay as they were. Other libraries stay at
  `WARN` in both files.
- **Header.** Each file, and each file after a roll, starts with a `#` header: version, OS, JVM, JavaFX, locale, log
  level, whether the detailed log is on, and the session facts known so far. Those are provider, kind, endpoint host
  (never a URL's user part, path or query), model, dial, review mode, the brief's choices, and the book's file name,
  format and size. Each change of a fact is also one `INFO session update …` line.
- **Run summary.** A running job writes one `INFO run summary periodic …` line at most once a minute (accepted,
  flagged, verbatim and pending counts, model calls, average and p95 call time, tokens per second, timeouts, current
  segment) and a `run summary final …` line at its end.

**To share it,** open **About** in the title bar. It says whether the detailed log is on, names the folder, and offers
*Open log folder*, *Copy log path* and *Save diagnostic bundle…*. The bundle is a ZIP of the `bookloom-trace*` files (or
`bookloom.log` when the detailed log is off) plus `session.json`. It is written where you choose and sent nowhere. The
detailed log contains book text, so it stays on the machine unless the person shares it.

### The evidence log

The detailed log rolls at 20 MB, so a very long run keeps only its last hours. `bookloom-trace-evidence.log` keeps
the full `TRACE` of every segment that ended **flagged** or went through **repair**, for the whole run.

- **Size.** 100 MB, rolled into `bookloom-trace-evidence.1.log.gz` to `.4.log.gz`. The oldest content goes first.
- **How it works.** A segment's lines are held in memory (at most 64 segments of 400 lines and 8 MB in all) until the
  pipeline's decision line carries the `EVIDENCE_KEEP` marker. Then they are written, with the segment's later lines.
  A segment accepted at once is forgotten.
- **When it is on.** With the detailed log. The diagnostic bundle includes it.

To read why a segment such as `part0044.html:16` was flagged, search for that segment key in the evidence file first.

### The run log

A long run at `DEBUG` loses its start in the rolling files. `bookloom-trace-run-<yyyyMMdd-HHmmss>.log` (the launch
time) is written on every launch, with the detailed log on or off.

- **Content.** BookLoom lines at `INFO` and above for that launch (the names pass, the brief, run summaries, flags,
  failures), plus the `WARN` and `ERROR` lines of other libraries. With the detailed log on it has the same `#`
  header.
- **No book text.** It never gets `DEBUG` or `TRACE` lines, so it holds no book text and stays small. It is never
  rolled.
- **Kept.** The last 10 launches' run logs. The oldest is deleted at the next launch (a failed delete is one `WARN`
  line). The diagnostic bundle includes them.

Read it first to see how a run went. Then read the evidence file to see why one segment was flagged.

---

## Command line

`./gradlew :app:translate` runs `ua.bookloom.app.bootstrap.TranslateLauncher`. It repeats `Launcher`'s steps before the
injector (paths, single-instance lock, logging) without starting JavaFX. Then it runs
`ua.bookloom.app.cli.TranslateCommand`:

```bash
./gradlew -q :app:translate --args="'<book>' [--to <lang>] [--from <lang>] [--overwrite] \
  [--provider pseudo|ollama|lmstudio|openai-compatible] [--model <id>] [--base-url <url>] [--timeout <seconds>] \
  [--quality fast|balanced|max] [--names translate|transliterate|keep] [--code-prepare] \
  [--max-outage <duration>] [--report <file>] [--stop-after <segments>] [--no-partial]"
```

**Quote a book path that contains spaces** inside `--args`, with an inner pair of single quotes. Otherwise Gradle's
tokenizer splits it into two arguments before the command sees one. The command then exits 2 and prints the reason,
then the usage line.

```bash
./gradlew -q :app:translate --args="'/path/with spaces/Book.epub' --to uk"
```

### Choosing the book, language and provider

- Without provider flags, the command translates `<book>` with the offline `pseudo` model (the text comes back in
  upper case). It writes `<name>.<to><suffix>` beside the book.
- `--to` defaults to `uk`. Without `--from`, the source language is the one the import preselected (the book's
  declared language, else Auto). `--from auto` asks the model to identify it even when the book declares one.
- `--provider ollama` and `--provider lmstudio` use their local presets and need `--model`. `--provider
  openai-compatible` also needs `--base-url`. `--timeout` sets the per-request timeout in seconds.
- `-q` keeps Gradle's own messages out of the way, so you see the command's own start and finish lines. `--overwrite`
  allows replacing an existing destination.

For LM Studio, a requested model id that the server does not know can still get a reply from the model that is
currently loaded. BookLoom logs a `WARN` about the mismatch and keeps the usable reply. To avoid a typo costing a whole
run, check the start-up output and the server's loaded model first.

### What a run does

The command runs a book the way the window does. It is the headless proof tool.

- `--quality` and `--names` are saved on the brief. Without `--quality`, the quality is left to the AI model (Fast on a
  small model, Balanced otherwise, chosen when the run starts). Names default to Transliterate, and `keep` means Keep
  original.
- The Prepare stage asks the model for the brief suggestion and the names pass, as the window does. The report lists
  them under `prepare` (`brief` and `names`, each with `calls`, `failed` and `seconds`). `--code-prepare` skips both
  calls and prepares with the code's scans alone, so `prepare` then shows zeros.
- The run pauses on an error and **recovers from an outage by itself**, with the window's schedule and probe (see
  [Leaving a run overnight](#leaving-a-run-overnight)), for up to `--max-outage` (default `12h`; also `90m`, `1h30m`,
  `45s` or ISO `PT2H`). It prints a line when an outage begins. A pause only a person can end (a wrong key, a missing
  model, a refused request, an outage past the limit) stops the run with `Stopping the run: <reason>`.
- A run that did not complete, Ctrl+C included, **still exports what it translated**, with the rest in the source
  language. It prints `Partial: <path> (accepted=…, flagged=…, pending=…) — the run ended <state>: <reason>`.
  `--no-partial` writes nothing instead.
- `--stop-after <n>` ends the run once `n` segments are decided, so a measurement can use part of a book. The partial
  export is written as for any stopped run.

**The rendering report.** A completed run prints one line after the Proofread stage, for example:

```
renderings agreed=41 split=1 none=0 dash=1380 quotes=46 fixed=14 notFixed=1
```

The numbers are glossary rows that agreed, were split between spellings, or had no rendering; dash and quoted-speech
paragraphs; and paragraphs whose spelling the consistency pass fixed or could not fix. Each paragraph counts once, and
speech is counted only by `dash` and `quotes`. A line `renderings split <term>: <spelling> <count> · <spelling>
<count>` follows for each split row, and `renderings none <term>: paragraphs=<n>` for each row with no rendering. A
partial run has no report.

**The JSON report.** `--report <file>` writes a summary:

- provider, model, dial and names;
- phase timings and model calls;
- how the run ended and why;
- every flagged segment with its reason and finding kinds;
- each outage and the names review counts;
- what the export wrote, source fallbacks included;
- the whole rendering report under `renderings` (`agreed`, `split`, `none`, `dash`, `quotes`, `fixed`, `notFixed`, and
  `rows` of `{term, kind, paragraphs, state, renderings:[{text, count}]}`). This is the one section that holds glossary
  terms and their spellings.

`modelCallsByKind` holds, for each kind of call (draft, repair, proofread …), the attempts and failures, prompt and
completion tokens, the tokens the server says its cache served, and the elapsed, prompt-evaluation and generation
seconds. These are counts and times only, never book text. Each figure is summed from what the calls reported, and is
left out when no call reported it. The final `run summary` log line carries the same totals as `byKind[…]`. The names
pass, the brief suggestion and the export each end with one `prep summary byKind[…] stage=… project=…` line.

### Exit codes

The command line's exit codes differ from the window's on purpose.

| Code | Meaning |
|---|---|
| 0 | the book completed and was written |
| 1 | nothing was written: the book could not be opened; the run did not complete under `--no-partial`; the export failed; the destination exists and `--overwrite` was not given; or BookLoom is already running |
| 2 | invalid arguments |
| 3 | the run did not complete (failed, stopped or interrupted), and what it translated was written |

The window exits **0** when another instance already runs, because a second window is a refusal, not a failure. The
command line exits **1** in that case, because a script needs to know nothing was written. Through Gradle the codes
collapse: the `translate` task fails on any non-zero code, so `./gradlew` exits 1 for 1, 2 and 3. A script that must
tell them apart reads the printed line (`Invalid command arguments: …` starts a usage error, `Partial: …` a partial
export).

---

## The headless end-to-end proof

```bash
scripts/e2e-fixture.sh <epub|fb2|md|txt|all> [--provider ollama|lmstudio] [--model <id>] \
  [--quality fast|balanced|max] [--names …] [--code-prepare] [--out <dir>] [-- <more flags>]
```

It translates the invented "Earth Gravity" fixture book (`modules/app/src/test/resources/fixtures/earth-gravity/`)
through the command above with a real local model and `--names transliterate`. The run prepares with the model unless
`--code-prepare` is given. Then `scripts/validate-translated-book.py --lang uk` checks the written book. The script
prints one line per format: time, exit code, segment counts (accepted, flagged and its share, auto-accepted, repaired,
kept verbatim, pending, source fallbacks, outages) and the validator's result with each FAIL line under it.

Per format it keeps the book, the `--report` JSON, the console output and the validator output in
`build/e2e/<fmt>/`. The model must already be served (`ollama serve`, or LM Studio's server). Ollama loads the model
on the first call, which takes 30 to 60 seconds. The script starts and stops nothing.

```bash
scripts/e2e-fixture.sh all                                        # gemma4:e4b-nvfp4 on Ollama, Balanced
scripts/e2e-fixture.sh epub --provider lmstudio                   # google/gemma-4-e4b via LM Studio's /v1 (load a model first)
scripts/e2e-fixture.sh epub --model gemma4:12b-mlx                # a larger model for comparison
```

---

## Leaving a run overnight

A window run never hangs silently.

- **Outage or timeout.** A provider outage (`unreachable`, 5xx, 429), a timeout, or a step that throws pauses the run.
  The run then **recovers by itself**. It waits 15 s, 30 s, 1, 2, 5 and 10 minutes, then 10 minutes each time. At every
  wake-up it probes the provider (connection and model list, no inference) and resumes when the probe passes. The
  banner reads "Waiting for the provider · Next try in 4:12 · attempt 6 · down since 02:14". The title bar and the
  connection chip say so too. Every step is an activity-log line and an `INFO` line in the log. After 12 hours down,
  it stops waking and waits for you.
- **Your controls.** Pause holds the run for you. Retry now and Skip segment act at once. Stop ends it.
- **Problems waiting does not fix.** A wrong key, a missing model or a rejected request (`validation`) always wait for
  you.
- **Unloaded model.** LM Studio's `Model unloaded` (`modelUnavailable`) usually loads again on the next request. The run
  wakes like an outage but only six times. Then the banner says "The model is not available — load it in the provider
  at <host> and press Resume".
- **Stalls.** A model call outstanding for 1.5 times its own timeout, or 20 minutes with no segment decided, is ended
  by the stall watchdog and retried as a timeout. After two pauses the segment is flagged and the run goes on.
- **Keeping the computer awake.** While a run is at work, including a wait, BookLoom keeps the computer awake: on macOS
  with `caffeinate -i -m -w <pid>`, on Linux with `systemd-inhibit` when installed, and on Windows not at all (one
  `WARN` line; set the power plan yourself). These are local processes, so the offline rule is untouched.
- **Crash or power loss.** Every decided segment is stored as the run goes, so a crash or power loss costs at most the
  last chunk in flight. The run continues from Projects. SQLite with `synchronous=NORMAL` does not survive every power
  loss.

---

## Measuring scroll smoothness

The build sets no JavaFX rendering flags, and none should be added without numbers. To measure, hand the flags to the
started JVM through `JAVA_TOOL_OPTIONS` and scroll the long views: the Names & style glossary with a few hundred rows,
and the Translating screen's log and review list during a run.

```bash
JAVA_TOOL_OPTIONS="-Djavafx.pulseLogger=true -Dprism.verbose=true" ./gradlew :app:run
```

- `prism.verbose` prints once which renderer is used (`es2`, `mtl`, `d3d`, or `sw`, software, which is slow
  everywhere) and whether vsync is on.
- The pulse logger prints every pulse slower than one frame (17 ms by default, change it with
  `-Djavafx.pulseLogger.threshold=<ms>`), with where the time went: CSS, layout or rendering.

Compare before and after a change on the same book and window size. A run of long pulses while scrolling a list points
at its cells.

A trackpad sends a couple of hundred scroll events a second to the FX thread, so the scroll code does not log per
event. It writes one `DEBUG` line a second:

```
scroll: N events, X px in, Y px out, max gap Z ms, D target detached
```

`D` counts events of a gesture whose node was replaced in the middle (a rebuilt row, a swapped panel). JavaFX keeps
sending them to the gone node, and `GestureRescue` passes them to the nearest scroll pane or list still on screen. To
capture every raw event for a bug report, start with `JAVA_TOOL_OPTIONS="-Dbookloom.log.scroll=true"` and the detailed
log on ([switches](#switches-for-development-and-diagnosis)).

A trackpad's vertical swipe carries a pixel or two of sideways noise, so the larger of the two parts decides the
direction and only the vertical part is applied. What a list cannot take of a frame's pixels goes on to the pane around
it, and a list that moved zero is passed over in that direction until it moves.

To measure a hand run on a trackpad, start with `BOOKLOOM_LOG_LEVEL=DEBUG`, swipe for ten seconds on Translating during
a run and on Names & style, and read the `scroll:` lines of `ua.bookloom.ui.control.ScrollStats`:

- `N events` per one-second line is the event rate. Aim for 150 or more while the fingers move.
- `max gap` is the longest pause between events. Aim for under 40 ms.
- A gesture is cut when its lines stop while the fingers still move. If `D target detached` is above zero, the rescue
  caught a gesture that would have been cut.

---

## Screenshots

The pictures in `docs/screens/` come from the packaged app, run on an empty data folder with the invented sample book.
Retake them when a screen changes. Each file stays under 4 MB.

1. Build and package the app, then copy it out of `build/` (a later `clean` would delete it under the running app):

   ```bash
   ./gradlew :app:collectDist && scripts/package-macos.sh
   mkdir -p .temporary_context/shots/data && cp -R build/package/BookLoom.app .temporary_context/shots/
   ```

2. Start it with its own data folder and a fixed window size, so every shot has the same size:

   ```bash
   open -n .temporary_context/shots/BookLoom.app --env BOOKLOOM_DATA_DIR=$PWD/.temporary_context/shots/data --env "BOOKLOOM_WINDOW=80 60 1280 840 false"
   ```

3. Pick the model `gemma4:e4b-nvfp4` in the first-start dialog and switch to the light theme.
4. Walk the workflow with `modules/app/src/test/resources/fixtures/earth-gravity/earth-gravity.epub`, English into
   Ukrainian, and take each shot of the window alone: run the command, press Space, then click the BookLoom window
   (`-o` leaves out the window shadow).

   ```bash
   screencapture -o -i docs/screens/01-projects-empty.png
   ```

| File | What is on screen |
|---|---|
| `01-projects-empty.png` | Projects on first launch, after the model is picked |
| `02-import.png` | Import with the sample book opened |
| `03-book-brief.png` | Book Brief: Ukrainian chosen, then **Fill in from the book** applied |
| `04-names-and-style.png` | Names & style after **Prepare names automatically** |
| `05-translating.png` | Translating, a minute into the run |
| `06-finished.png` | Translating after the run (close the review desk first) |
| `07-review-desk.png` | The review desk that opens when the run finishes |
| `08-export.png` | Export, before **Export book** |
| `09-settings-providers.png` | Settings › Providers with **Connection details** open |
| `10-settings-models.png` | Settings › Models |
| `11-settings-automation.png` | Settings › Automation |
| `12-dark-theme.png` | Names & style in the dark theme |

Export writes beside the source book by default; move the exported files out of the fixture folder afterwards.
