# Architecture decisions

*Every decision that shaped BookLoom and would be costly to reverse, with its reason and what would show it is wrong.
For anyone who wants to know why the app is built the way it is.*

A decision record says what we do, why, and what result would prove the choice wrong. Each one has a permanent id,
such as ADR-0012. When you meet that id in code, a spec or a commit, it points to the section of the same name on this
page. A decision that a later one changed is merged into it; the later id keeps a short section that links there.
Decisions that no longer apply are listed under [Retired decisions](#retired-decisions). The smaller design decisions
(DD-01 to DD-50) are in the [table at the end](#design-decisions-dd).

## Platform, build and tooling

### ADR-0001 — Java and JavaFX

- **Decision:** BookLoom is written in Java 25 with a JavaFX desktop window. Only `:ui` and `:app` may use JavaFX; the
  ArchUnit rule `fx-free-core` fails the build otherwise. The JavaFX version is now 26 ([ADR-0019](#adr-0019--javafx-26-for-its-built-in-headless-mode)).
- **Why:** One runtime draws the same window on macOS, Windows and Linux, has real threads for long jobs, and has
  records and sealed types for the data model. A core without JavaFX runs headless in tests.
- **What would prove it wrong:** The window needs per-OS forks, or a core module cannot stay free of JavaFX.

### ADR-0002 — Gradle with the Kotlin DSL

- **Decision:** The build is Gradle with the Kotlin DSL, a wrapper, convention plugins in `modules/build-logic`, one
  version catalog (`gradle/libs.versions.toml`) and committed dependency locks.
- **Why:** The JavaFX plugin picks the right per-OS JavaFX files by itself, and shared quality settings live in one
  place instead of in every module.
- **What would prove it wrong:** Keeping the convention plugins working costs more than a plain Maven build would.

### ADR-0019 — JavaFX 26 for its built-in headless mode

- **Decision:** The whole project uses JavaFX 26 (`26.0.2`). UI tests and the packaging smoke run with
  `-Dglass.platform=Headless`, which JavaFX 26 ships itself.
- **Why:** The older headless add-on (Monocle) has no release for JavaFX 22 or later, so tests on JavaFX 25 could not
  run without a display. Tests now run the same JavaFX the person installs. The cost: JavaFX 26 is not a long-term
  support release.
- **What would prove it wrong:** A long-term support JavaFX release ships the same headless mode; then the project
  moves back to it.

### ADR-0014 — Records for data, Lombok on services

- **Decision:** Data carriers are Java records, never Lombok `@Data` or `@Value` (ArchUnit `records-first`). Service
  classes may use `@RequiredArgsConstructor`, `@Slf4j` and `@Builder`.
- **Why:** Records give immutable values for free. Lombok removes the repeated constructor and logger code of
  services, which records cannot hold.
- **What would prove it wrong:** Lombok breaks the build on a JDK or Error Prone upgrade more often than the
  boilerplate it saves is worth.

### ADR-0024 — A private constructor for utility classes, generated

- **Decision:** A class with only static members uses `@NoArgsConstructor(access = AccessLevel.PRIVATE)` instead of a
  hand-written private constructor. `@UtilityClass` is not used.
- **Why:** It removes the same three repeated lines ADR-0014 removed from services, and the class still declares
  `final` and `static` where a reader sees them.
- **What would prove it wrong:** Checkstyle or a reader can no longer tell a utility class from an ordinary one.

### ADR-0021 — Code directories under `modules/`

- **Decision:** All Gradle subprojects and `build-logic` live under `modules/` (for example `modules/pipeline`). The
  Gradle project names (`:api`, `:pipeline`, …) did not change.
- **Why:** The repository holds about as much prose as code. One parent folder shows at a glance where the code is.
- **What would prove it wrong:** Tools keep assuming a flat layout and each needs a path fix.

### ADR-0020 — Public domain allowed for one dependency

- **Decision:** The licence check allows the Public Domain licence for `aopalliance:aopalliance` only, which Guice
  needs. The exception is written in `config/license/allowed-licenses.json`.
- **Why:** Public domain puts no duty on BookLoom's licence. Guice has no version without the library, and copying its
  four interfaces would hide the finding, not solve it.
- **What would prove it wrong:** A second public-domain library appears and slips through without its own review.

### ADR-0011 — One app icon, derived per OS

- **Decision:** The app is named BookLoom everywhere. `process_icon.py` cuts one 1024 × 1024 master icon with
  transparent corners from the source artwork; `generate_platform_icons.py` derives the macOS, Windows and Linux files
  from it. Both live in `modules/app/src/packaging/icon`. No platform file is edited by hand.
- **Why:** One source keeps every platform icon the same, with no dark plate behind the tile.
- **What would prove it wrong:** A platform needs a hand-made icon the scripts cannot reproduce.

## Process

### ADR-0032 — Tests are the evidence

- **Decision:** A test proves a behaviour; its name and at most one comment line say what. Tests carry no requirement
  ids, no script counts ids, and a checked box is not evidence. An acceptance test is seen failing before the code is
  written. Specification text that the code has outgrown is corrected in the same change.
- **Why:** Keeping documents consistent with each other by hand used up the time meant for building the app.
- **What would prove it wrong:** A shipped behaviour breaks, and no test name or comment says what it was meant to
  protect.

## Architecture and runtime

### ADR-0033 — A bound chat model and a pausable job

- **Decision:** The translation engine gets a chat model already bound to one provider and one model (`ChatModel`,
  made by `ChatModelFactory`). The engine never names a provider or a model; it sends neutral intents (a call kind, a
  reasoning wish, a temperature) and reads the model's profile for the window and batch size. `:llm` resolves the
  profile from the server engine, the server's facts, a built-in row and the person's overrides. A translation is a job
  (`TranslationJob`) that is its own handle: `pause()`, `resume()` and `cancel()` work from any thread, and a paused job
  waits in place.
- **Why:** Model choice belongs to the project, not to the engine. A screen drives a job with a few calls, and the
  command line uses the same job with no pauses.
- **What would prove it wrong:** A screen needs something a waiting thread cannot give, such as many books paused at
  once. (The first falsifier, a per-call setting that depends on the model, was met; the profile inside `:llm` answers
  it.)

### ADR-0008 — One model call at a time

- **Decision:** Every model call, including provider checks, passes one `InferenceGate`, a semaphore of one in `:llm`.
  It waits; it never refuses. Retries are owned by the provider layer: only on typed retryable errors, honouring
  `Retry-After`, with a fresh timeout for each attempt.
- **Why:** A local server generates one answer at a time. Parallel calls make it slower or run it out of memory.
- **What would prove it wrong:** Servers that answer many calls in parallel become the usual setup, and runs are
  measurably slower because of the gate.

### ADR-0022 — `ErrorCode.busy` covers any held resource

- **Decision:** `ErrorCode` stays at fifteen constants. `busy` means "something exclusive is already held": a second
  copy of the app meets the single-instance lock, or a review retry is asked while the project's run is translating.
  It is not retryable. The inference gate itself never returns `busy`; it waits.
- **Why:** Every module compiles against the error list; one more code for one dialog would move that floor.
- **What would prove it wrong:** Two `busy` cases need different handling from their callers.

### ADR-0039 — Why an import is refused is data, not an error code

- **Decision:** Inspecting a book returns a verdict: readable, DRM-protected (with the scheme), or unsupported (with
  the file type, such as PDF). Opening a refused book still fails with `ErrorCode.validation`. No error code is added.
- **Why:** The Import screen must tell "copy-protected" from "cannot read" without matching message text, and the
  error list stays fixed.
- **What would prove it wrong:** A second screen, outside import, needs the same distinction from a failure.

### ADR-0015 — Per-OS paths, resolved first

- **Decision:** A small resolver in `:util` finds the data and log folders by OS convention (for example
  `~/Library/Application Support/BookLoom` on macOS). A development run uses a `BookLoom-Dev` sibling;
  `BOOKLOOM_DATA_DIR` can point elsewhere. Startup order is fixed: paths, folders, single-instance lock, logging, then
  SQLite.
- **Why:** Logging and the database need their folders before anything else. A development run must never touch the
  installed app's data. A library for this would bring native code for about 30 lines.
- **What would prove it wrong:** A development run writes into production data, or an OS moves its conventions.

## Persistence

### ADR-0009 — SQLite with JDBI, state kept as JSON documents

- **Decision:** The window stores its state in SQLite (WAL mode) through JDBI's fluent API, with no ORM. Records are
  stored as JSON documents in a few tables; real columns exist only for an index, a uniqueness rule, a cascade, or a
  field the Projects list shows. Until the first release there is one schema file,
  `modules/persistence/src/main/resources/db/schema.sql`. A database with another schema number or another
  stored-record fingerprint is renamed `bookloom.db.old-<time>` and a fresh one is made, with one warning and nothing
  carried over. Flyway migrations start with the first release. One writer thread does every write.
- **Why:** Embedded, no administration, real transactions. Records still change often, so JSON avoids a mapper and a
  migration per field, and there are no installed users to migrate yet. With `synchronous=NORMAL` a crash or forced
  quit loses nothing accepted; a power cut loses at most the last commit.
- **What would prove it wrong:** A screen needs a query on a field inside JSON that takes over 200 ms with 200
  projects, or checkpoint writes take more than 10 % of a book's run time. Then those fields become columns.

### ADR-0034 — Storage behind interfaces, in memory or in SQLite

- **Decision:** The working state is reached only through storage interfaces in `ua.bookloom.api.persistence`
  (projects, segments, glossary, translation memory, deferrals, runs, settings, model settings, prompt frames, and one
  checkpoint that commits a chunk's decided segments together, all or nothing). The window binds the SQLite adapters;
  the command line and most tests bind the in-memory ones, so an evaluation run never fills the Projects list. One
  contract test suite runs against both.
- **Why:** The pipeline and the review desk share one source of truth, and the database was added as a second
  adapter, not a redesign.
- **What would prove it wrong:** The SQLite adapter cannot implement an interface without changing its signature, or
  one commit has to be split over two transactions.

### ADR-0043 — State in SQLite as JSON documents

Changed how the window stores its state: JSON documents, one schema file and no migrations before the first release
([ADR-0009](#adr-0009--sqlite-with-jdbi-state-kept-as-json-documents)), and the window on disk while the command line
stays in memory ([ADR-0034](#adr-0034--storage-behind-interfaces-in-memory-or-in-sqlite)).

### ADR-0006 — Credentials as a reference

- **Decision:** A provider stores the name of an environment variable, never the key. The key is read at call time
  and never written to the database, a log, an error or an export. A custom header whose name looks like a credential
  must also take its value from an environment variable. An OS keychain reference was planned and is not built.
- **Why:** BookLoom should not become a second, weaker place where secrets pile up, nor own an encryption key.
- **What would prove it wrong:** A secret is found in the database, a log or an export.

## Offline, privacy and providers

### ADR-0010 — Offline network policy

- **Decision:** BookLoom makes no background call: no telemetry, update check, remote crash report or asset fetch.
  Outbound calls happen only when the person acts, and only to the configured provider: translation, model listing,
  checks, and server-engine detection on Save, Test or Detect again. One exception: on the very first launch (a fresh
  database counts), after the window is shown, one silent model listing of `http://127.0.0.1:11434` (Ollama) and
  `http://127.0.0.1:1234/v1` (LM Studio); no prompt, no book text, never repeated by itself, desktop window only. Only
  `:llm` holds HTTP code (ArchUnit `no-http-in-core-except-llm`). BookLoom is private when used with local models; with
  a provider outside this computer the text is sent to that host, which is the person's choice.
- **Why:** Books stay under the person's control, and the network surface stays small enough to review. The first
  listing lets a new user with a local server start without opening Settings.
- **What would prove it wrong:** Any other outbound call is seen; or the first listing reaches another address,
  repeats by itself, or delays the first window by more than 1 second.

### ADR-0044 — One local model listing at first launch

Added the one first-launch listing of the two local addresses to the offline rule; the rule and its limits are in
[ADR-0010](#adr-0010--offline-network-policy).

### ADR-0005 — Two clients, with the server engine on the provider

- **Decision:** There are exactly two clients, chosen by provider kind: Ollama's native API (`/api/chat`) and the
  OpenAI-compatible API (`/v1/chat/completions`) for every other server. The provider also stores its server engine
  (`ServerEngine`: Ollama, LM Studio, llama-server, OpenRouter, Unsloth or generic), detected from reply shapes when the
  person saves or tests it; the person can override it. The engine picks request fields, error wording and routes
  inside the two clients.
- **Why:** Ollama's OpenAI route ignores options such as the context size (`num_ctx`). Engines differ only in fields,
  so one client per engine would duplicate transport and parsing; a stored engine means no request needs a network
  round trip.
- **What would prove it wrong:** More than one engine is detected wrongly in the live test matrix, the engine traits
  grow past about 8 version branches in one release, or one engine needs its own reply parser.

### ADR-0047 — Server engines and model profiles

Added the stored server engine and the per-model profile. Its parts are in
[ADR-0005](#adr-0005--two-clients-with-the-server-engine-on-the-provider) (engines inside the two clients),
[ADR-0010](#adr-0010--offline-network-policy) (detection is a person-started call; the privacy wording) and
[ADR-0033](#adr-0033--a-bound-chat-model-and-a-pausable-job) (the profile resolved in `:llm`).

### ADR-0012 — A translation continues on the model it started with

- **Decision:** A run records the model it used. Before a stopped or finished translation continues, the app compares
  that model with the one chosen now. If they differ, it asks whether to keep the earlier model or go on with the new
  one; closing the question starts nothing. If the model does not answer, it offers Try again, Use another and Not now.
  One model translates a project; there is no separate judge model.
- **Why:** A model changed halfway through a book changes names, tone and voice in the second half.
- **What would prove it wrong:** People almost always choose the new model, so the question is noise; or a book
  changes model between runs without being asked.
- **Note:** The code keeps no separate per-project binding; the earlier model is read from the project's last run.

### ADR-0013 — Tolerant reply handling

- **Decision:** Every model call asks for structured output, cleans the reply (`ReasoningScrubber` removes reasoning
  blocks and turn markers, then code fences and stray prose), parses leniently (unknown fields ignored), re-asks once,
  and finally reads the cleaned text as the answer. Structure has two steps per model and call kind: a schema, then the
  prompt alone; a refused schema is stored as a refused setting the person can send again. Each call kind sends a
  reasoning wish that the model's profile maps to its engine's own field, or sends nothing.
- **Why:** Local models ignore structure, think aloud, or wrap JSON in fences. Asking for structure helps; depending
  on it fails.
- **What would prove it wrong:** The lenient path accepts wrong text as a translation more often than a strict parse
  would have flagged it.

## Translation pipeline

### ADR-0035 — Three stages, one repair, and export as a separate action

- **Decision:** A run has three stages: Prepare, Translate and Proofread, and it is Completed only after Proofread. At
  Balanced and Max a failing draft gets one repair call; at Fast only a draft that lost its formatting marks is drafted
  once more. An edit stays only if no check got worse than on the text it replaces (`NeverWorse`). What code can restore,
  such as a heading's number, is restored by code. Export is its own action: it writes from the stored decisions and
  makes no model call (ArchUnit `export-makes-no-model-call`); a pending segment is written in the source language, a
  flagged one with its machine translation.
- **Why:** On a slow local model each call counts, and a repair must never make a segment worse. Review happens before
  writing, and a book can be exported at any time.
- **What would prove it wrong:** Paired grading shows more changed paragraphs got worse than better; more than 1 % of
  segments need a second round; or people finish a run and lose the translation because nothing was written.

### ADR-0046 — Three stages, one repair, never worse

Replaced the tiered repair rounds and the model judge (both retired) with three stages, one repair and the never-worse
rule. The rule is in [ADR-0035](#adr-0035--three-stages-one-repair-and-export-as-a-separate-action); the single
translating model is in [ADR-0012](#adr-0012--a-translation-continues-on-the-model-it-started-with).

### ADR-0036 — Review modes decide when a run pauses

- **Decision:** Unattended never pauses; flagged segments wait for review. Assisted pauses on every flagged segment and
  every provider error. Manual pauses after every segment. While paused, the person may accept, edit, revert, retry or
  skip. Review happens in the review desk, a large dialog inside the window; it also opens by itself when a run ends
  with segments to review, unless the Automation setting turns that off. The mode is the Automation setting
  `run.reviewMode`, read when each run starts; `BOOKLOOM_REVIEW_MODE` or `bookloom.review.mode` overrides it for the
  command line and evaluations.
- **Why:** The default stays hands-off; a careful translator can stop and fix problems as they appear. A dialog
  leaves the live progress card its full height.
- **What would prove it wrong:** Pausing loses work or blocks export; people in Assisted mostly accept the paused
  segment unchanged; or people regularly review while a run is still translating, so the desk should sit beside the
  live card.
- **Note:** The modes no longer set a trust threshold; acceptance is decided by checks alone.

### ADR-0045 — Review is a dialog and the mode a setting

Moved review from a panel into the review desk dialog and made the mode a stored setting; both are in
[ADR-0036](#adr-0036--review-modes-decide-when-a-run-pauses).

### ADR-0037 — Source language from metadata only

- **Decision:** The source language is what the book declares, normalised (`en-US` becomes `en`) and editable on the
  Book Brief. An EPUB whose package and content documents disagree raises a language warning. The target-language check
  counts letters in the target's script, only when the two languages use different scripts. Each block records the
  language it declares; under the Keep policy an inline element marked as another language is kept word for word. No
  detection library is used.
- **Why:** No new dependency, instant import, and the same result every time.
- **What would prove it wrong:** Same-script wrong-language translations (Polish for Czech) or mis-declared books turn
  up often enough that people rely on review to catch them.

### ADR-0042 — The source language may be Auto

- **Decision:** A Book Brief with no source language means Auto: the model identifies the language from the text.
  `SourceLanguage` gives prompts only a language someone chose, and gives the code's own analysis the chosen or a
  recognised declared language. With none, the code uses generic rules: no pronoun table, no plural endings, stop-word
  lists merged. Auto never blocks Start.
- **Why:** A book without metadata could not be translated without a guess, and a wrong guess silently applied the
  wrong language's rules.
- **What would prove it wrong:** A run under Auto flags more than 1.5 times as many segments as the same run with the
  language chosen, or the model misidentifies the language in 2 or more of 20 test books.

## Document model and round trip

### ADR-0003 — A skeleton plus a list of segments

- **Decision:** A book is parsed into a skeleton (the original tree, kept as it is) and an ordered list of text
  segments. Only segments go to the model; inline markup is masked as placeholders such as `⟦g1⟧`. Export writes each
  translation back into its place and never regenerates the skeleton. A golden round-trip test per format proves that
  a load and save with no edit is canonically equal to the source.
- **Why:** Structure then survives by construction, whatever the model returns, and the model sees fewer tokens.
- **What would prove it wrong:** A format can only be written by regenerating its structure.

### ADR-0004 — Four formats, written back in the same format

- **Decision:** BookLoom reads EPUB, FB2, Markdown and TXT, and exports each in its own format. PDF and DOCX are out
  of scope, and there is no conversion between formats.
- **Why:** These four separate text from structure cleanly, so the round trip holds for all of them. PDF is fixed page
  layout; DOCX is too rich to round-trip faithfully.
- **What would prove it wrong:** Many people need PDF or DOCX, and a faithful round trip for one of them becomes
  possible.

### ADR-0025 — Write-back replaces a run's inner content

- **Decision:** A segment addresses a run inside its block: the child nodes between two `<br/>`, or the whole block
  when there is none. Write-back replaces that run's inner content with the translated content. In TXT and Markdown the
  skeleton is the original text, and a segment replaces its span.
- **Why:** Writing into one text node escaped the restored markup and left the original words in place, in the 23 % of
  blocks that hold inline markup.
- **What would prove it wrong:** A real book's block cannot be expressed as runs, so a translation lands in the wrong
  place.

### ADR-0026 — DRM judged by what is encrypted

- **Decision:** An EPUB with `META-INF/encryption.xml` is allowed only when every encrypted resource is a font, judged
  by its manifest media type. Anything else is refused as DRM, with no partial import.
- **Why:** Font obfuscation is common (15 % of a measured library) and is not DRM. Judging by algorithm name refused
  normal books and would have let encrypted text through.
- **What would prove it wrong:** A book with real content encryption is imported, or a book with only obfuscated
  fonts is refused.

### ADR-0027 — A translatable block is found by structure

- **Decision:** An element is a segment when it holds its own text directly; the innermost such element is taken. The
  tag name decides only the segment's kind (heading, list item, verse line…).
- **Why:** A list of allowed tags missed text in real books; this rule raised text coverage on a measured library from
  74 % to over 99.9 %.
- **What would prove it wrong:** Text in real books is still missed, or one paragraph splits into many segments.

### ADR-0028 — jsoup stays, with one repair before parsing

- **Decision:** jsoup reads EPUB XHTML. Before parsing, an element written self-closed whose HTML content is not empty
  (`<title/>`) is rewritten as an open and close pair; void elements (`<br/>`, `<img/>`) stay self-closed.
- **Why:** HTML parsing reads such an element as unclosed and swallows the rest of the page into it. The repair fixes
  that without changing parser.
- **What would prove it wrong:** Another XHTML shape breaks jsoup that no small pre-parse rewrite can fix.

### ADR-0029 — Switch to UTF-8 when the target text does not fit

- **Decision:** Export first encodes in the book's own charset. If any character cannot be written, the whole
  document is written as UTF-8 and the encoding is re-declared (FB2 in its XML declaration; TXT and Markdown in the
  recorded charset). A byte-order mark is kept exactly when the source had one. EPUB never needs this: jsoup writes
  numeric character references.
- **Why:** It neither loses the book nor damages it, unlike refusing the export or replacing characters with `?`.
- **What would prove it wrong:** A reading system cannot open the UTF-8 output of a book it opened before.

### ADR-0030 — A missing EPUB `mimetype` entry is written

- **Decision:** When a source EPUB lacks its `mimetype` entry, export writes it: first in the archive, stored
  uncompressed, with the exact text `application/epub+zip`.
- **Why:** The format fixes every byte of that entry, so nothing is invented, and the output becomes a valid EPUB.
- **What would prove it wrong:** A reading system treats the written entry differently from the missing one.

### ADR-0031 — Masked text is character data

- **Decision:** The text sent to the model holds the decoded characters of the segment; every non-text node becomes a
  placeholder that keeps its exact markup. On the way back, restored fragments are built as nodes, never pasted into a
  markup string.
- **Why:** A character the model types, such as `<` or `&`, can then never make the restored markup invalid.
- **What would prove it wrong:** A restored segment produces invalid markup from text the model wrote.

### ADR-0040 — Paired placeholders keep their order

- **Decision:** Besides having the same placeholders, a reply must keep every opening and closing pair in order and
  properly nested. A pair that held words must still hold words. A line break must stay inside the same pair. Other
  single placeholders (an image, a locked term) may move. A violation fails that one segment, which is repaired or
  flagged.
- **Why:** Reordered pairs put formatting on the wrong words and could fail the whole export at the end.
- **What would prove it wrong:** Correct translations are flagged because a language must move a formatted phrase
  across another pair.

### ADR-0041 — Image alt text is translatable

- **Decision:** Image `alt` text (and the alt part of a Markdown image) is a translatable slot. Only the attribute
  values the design decisions list may change; every other attribute, id and link stays as it was. A second golden test
  per format proves that editing those slots changes only those values.
- **Why:** Alt text is book text: a screen reader would otherwise read image descriptions in the source language.
- **What would prove it wrong:** A translated attribute value breaks a reading system, for example because a book uses
  `alt` as a lookup key.

## Retired decisions

These ids no longer describe the app. They stay listed so an old reference still resolves.

| Id | What it said | What replaced it |
|---|---|---|
| ADR-0007 | A tiered pipeline: draft, checks, a model judge, then several repair rounds, tuned by one trust dial. | [ADR-0035](#adr-0035--three-stages-one-repair-and-export-as-a-separate-action): three stages, one repair, the never-worse rule. Its glossary and translation memory live on (DD-18). |
| ADR-0016 | OpenSpec changes replace story files; generated traceability is never built; tests carry requirement markers. | [ADR-0032](#adr-0032--tests-are-the-evidence) and the OpenSpec workflow in `openspec/`. |
| ADR-0017 | The order of the first build: infrastructure first, then the document engine beside the UI widgets, then the engine. | Nothing; that build is finished. |
| ADR-0018 | One written form for requirement ids, so a script could join tests to requirements. | [ADR-0032](#adr-0032--tests-are-the-evidence): no requirement-id tracking. |
| ADR-0023 | A milestone "the whole backend runs against a stub provider", with five extra changes to reach it. | Nothing; the milestone was reached. |
| ADR-0038 | A model judge scored a chunk of segments together; each target was still generated one segment at a time. | [ADR-0035](#adr-0035--three-stages-one-repair-and-export-as-a-separate-action): no judge; checks decide each segment. |

## Design decisions (DD)

Smaller settled choices, each with the page that describes it today. A row marked "Retired" no longer holds.

| Id | Decision in one line | Where it is described now |
|---|---|---|
| DD-01 | Local-first and offline: only person-started calls to the configured provider, plus the first-launch listing. | [ADR-0010](#adr-0010--offline-network-policy), [Offline and privacy](overview.md#offline-and-privacy) |
| DD-02 | Java 25 with a JavaFX window; JavaFX is now version 26. | [ADR-0001](#adr-0001--java-and-javafx), [ADR-0019](#adr-0019--javafx-26-for-its-built-in-headless-mode) |
| DD-03 | Gradle with the Kotlin DSL, convention plugins, a version catalog and dependency locks. | [Getting started](../development/getting-started.md) |
| DD-04 | Guice with constructor injection only, one module per Gradle module, one composition root in `:app`. | [Startup and the composition root](overview.md#startup-and-the-composition-root) |
| DD-05 | Records for data carriers, Lombok only on services. | [ADR-0014](#adr-0014--records-for-data-lombok-on-services) |
| DD-06 | Modules point inward, and only `:ui` and `:app` see JavaFX. | [Module layering](overview.md#module-layering) |
| DD-07 | A book is a skeleton plus segments; the round trip is canonical-equal. | [The round trip](document-engine.md#the-round-trip) |
| DD-08 | Formats are EPUB, FB2, Markdown and TXT; no PDF or DOCX. | [Formats](document-engine.md#formats) |
| DD-09 | General instruction models, reached through the provider interface; no special translation model. | [LLM providers](../pipeline/llm-providers.md) |
| DD-10 | Two clients by provider kind; the server engine picks fields and routes inside them. | [Clients and server engines](../pipeline/llm-providers.md#clients-and-server-engines) |
| DD-11 | Credentials are stored as an environment-variable name, never the secret. | [Credentials](../pipeline/llm-providers.md#credentials) |
| DD-12 | One model call at a time through `InferenceGate`. | [Threading](overview.md#threading) |
| DD-13 | Retries are owned by the provider layer: typed retryable errors, `Retry-After`, a fresh timeout per attempt. | [Errors, retries and timeouts](../pipeline/llm-providers.md#errors-retries-and-timeouts) |
| DD-14 | Every interface returns `Result` with one typed `AppError`; no exception crosses a module edge. | [Error envelope](overview.md#error-envelope) |
| DD-15 | A run goes end to end by itself and review is optional; the single trust dial is gone (the review mode only sets pauses). | [Review modes and the review desk](../pipeline/translation-pipeline.md#review-modes-and-the-review-desk) |
| DD-16 | A failing draft gets one repair call, kept only if no check got worse; Fast re-drafts once only when marks are lost. | [Acceptance, the one repair and the never-worse gate](../pipeline/translation-pipeline.md#acceptance-the-one-repair-and-the-never-worse-gate) |
| DD-17 | Acceptance is decided by checks in code; there is no model judge; a neural quality score is deferred. | [Quality gates](../pipeline/quality-gates.md) |
| DD-18 | Consistency comes from the glossary and a context-aware translation memory, with no embeddings; chapter summaries were removed. | [Context, glossary and memory](../pipeline/context-glossary-memory.md) |
| DD-19 | Whole paragraphs are grouped into chunks; sentences are split only when one paragraph is too long. | [Chunks and batches](../pipeline/translation-pipeline.md#chunks-and-batches) |
| DD-20 | SQLite in WAL mode with JDBI and a typed settings table; Flyway from the first release; the single-instance lock is taken before the injector. | [ADR-0009](#adr-0009--sqlite-with-jdbi-state-kept-as-json-documents), [Persistence](overview.md#persistence) |
| DD-21 | Screens are FXML with a Guice controller factory; long work runs off the FX thread and reaches the screen through the state mirror. | [The state mirror and the FX thread rule](ui.md#the-state-mirror-and-the-fx-thread-rule) |
| DD-22 | Colours come only from looked-up tokens on `.root`, one set of roles with a light and a dark value block. | [Theming](ui.md#theming) |
| DD-23 | SLF4J and Logback, written to rolling files in the per-OS log folder, never a secret. | [Logging](overview.md#logging) |
| DD-24 | Unsigned packages built by committed `jpackage` scripts, one per OS, from the `:app:collectDist` folder. | [Release and packaging](../project/release-and-packaging.md), [CI and hooks](../project/ci-and-hooks.md) |
| DD-25 | Spotless formatting, Error Prone, NullAway, Checkstyle, SpotBugs, ArchUnit and Lefthook hooks. | [Quality gate, coverage and CI](../development/quality-and-ci.md) |
| DD-26 | A passage already in another language is kept as it is by default (policy `KEEP`). | — |
| DD-27 | Each chunk's decisions are stored before the run goes on, so a stopped run continues where it ended. | [Bounded calls, pauses and recovery](../pipeline/translation-pipeline.md#bounded-calls-pauses-and-recovery) |
| DD-28 | Retired: the UI mockup was the binding visual reference. Behaviour now comes from `openspec/specs/` and colours from `theme.css`; the mockup is a historical drawing under `modules/ui/src/test/mockup`. | — |
| DD-29 | One master app icon, every platform icon derived from it by script. | [ADR-0011](#adr-0011--one-app-icon-derived-per-os) |
| DD-30 | Export writes the original format only and is its own action, possible at any time. | [Export](../pipeline/translation-pipeline.md#export) |
| DD-31 | A translation continues on the model it started with unless the person chooses otherwise. | [ADR-0012](#adr-0012--a-translation-continues-on-the-model-it-started-with) |
| DD-32 | `ChatModel` and `ChatModelFactory` hide the two clients, so callers never branch on the vendor. | [The port](../pipeline/llm-providers.md#the-port) |
| DD-33 | Replies are handled tolerantly: structure asked for, reasoning removed, lenient parse, one re-ask, text fallback. | [Reply pipeline](../pipeline/llm-providers.md#reply-pipeline) |
| DD-34 | The window speaks English (default) and Ukrainian, chosen in Settings and applied after a restart. | [Internationalisation](ui.md#internationalisation) |
| DD-35 | Tests cover units, storage, both provider dialects on a fake server, golden round trips, the pipeline and the UI headless; live tests against real local servers run only by hand. | [Testing](../development/testing.md) |
| DD-36 | A low temperature by default, set per call kind; a person can change or drop it per model. | [Model profiles](../pipeline/llm-providers.md#model-profiles) |
| DD-37 | Chunking is fixed in code, and each model call's prompt is a template file under `modules/pipeline/src/main/resources/ua/bookloom/pipeline/prompt`. | [Translation pipeline](../pipeline/translation-pipeline.md) |
| DD-38 | A model id can always be typed by hand when a server does not list its models. | [Discovery and verification](../pipeline/llm-providers.md#discovery-and-verification) |
| DD-39 | Per-OS data and log folders resolved first, with a separate development folder. | [ADR-0015](#adr-0015--per-os-paths-resolved-first), [Startup and the composition root](overview.md#startup-and-the-composition-root) |
| DD-40 | Each prompt has a local-only evaluation run as a JUnit test (tag `promptEval`), never in CI. | [Evaluation suites](../evaluation/eval-suites.md) |
| DD-41 | The rendered UI is checked by token and layout assertions headless; screenshot checks are tagged `visual` and run only by hand. | [How UI tests work](ui.md#how-ui-tests-work) |
| DD-42 | What the app knows about particular models is data in the model profiles, never a list of supported models. | [Model profiles](../pipeline/llm-providers.md#model-profiles) |
| DD-43 | Round-trip fidelity means canonical equality, not identical bytes (TXT is byte-exact). | [The round trip](document-engine.md#the-round-trip) |
| DD-44 | Tokens are estimated from characters, no tokenizer; the context window has a default and a per-model override. | [Window and budgets](../pipeline/context-glossary-memory.md#window-and-budgets) |
| DD-45 | A segment is accepted per segment by the checks (`AcceptanceRule`). Retired part: the review mode no longer owns a trust threshold. | [Acceptance, the one repair and the never-worse gate](../pipeline/translation-pipeline.md#acceptance-the-one-repair-and-the-never-worse-gate) |
| DD-46 | The glossary is seeded by a code scan; the model's names pass runs once per project in Prepare, or when the person asks on Names & style. | [The names pass](../pipeline/context-glossary-memory.md#the-names-pass) |
| DD-47 | Metadata title and author, navigation labels, image alt text and Markdown frontmatter are translatable, each behind an "Also translate" switch. | [Auxiliary text units](document-engine.md#auxiliary-text-units) |
| DD-48 | Window text uses ICU4J `MessageFormat`, so Ukrainian plural forms are right. | [Internationalisation](ui.md#internationalisation) |
| DD-49 | Code, code listings and MathML are kept word for word and never translated. | [Masking](document-engine.md#masking) |
| DD-50 | The app version comes from the git tag through a generated `version.properties`; a local build says `dev`. | [Releasing](../project/release-and-packaging.md#releasing) |

## Recording a new decision

A decision that is costly to reverse is written in the change's `design.md`. In the same change it is added here as
the next number (48 is the next one), under its theme, with Decision, Why and What would prove it wrong. Numbers
never change and are never reused; a decision that stops holding moves to [Retired decisions](#retired-decisions).

## See also

- [Overview](overview.md), [Document engine](document-engine.md), [UI](ui.md)
- [Translation pipeline](../pipeline/translation-pipeline.md), [LLM providers](../pipeline/llm-providers.md)
- [Getting started](../development/getting-started.md)
