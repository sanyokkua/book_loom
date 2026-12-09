# Known limits

*What BookLoom does not do well yet, or does not do on purpose. For anyone deciding what to trust or what to fix next.*

Each entry says what happens, where it lives and what would fix it. A short label such as D21 names the entry so other
pages can point to it.

## Translation quality

These are accepted limits, measured in the closing run of the pipeline redesign
([results](evaluation/results-redesign-closing-run.md)). The review desk is the guard for each.

| Limit | What happens | Label |
|---|---|---|
| Quality not proven better than the old pipeline | The new pipeline scored 0.9682 against 0.9108 on term consistency. In a blind paragraph-by-paragraph reading it won 66 to 47, which is short of the bar (p = 0.090; the bar is p < 0.05) | D20 |
| Narrator gender slips | In first-person chapters, 9 paragraphs at Balanced and 5 at Max changed the narrator's gender (for example "I went" written with a feminine verb for a male narrator). The old pipeline had 0 | D21 |
| Source-language words in Russian to Ukrainian output | About 5 of 100 sampled paragraphs keep a Russian word where a Ukrainian one differs slightly. No check reads single words; the language check reads a whole paragraph | D22 |
| Possessives and case forms as separate glossary rows | The names pass can store "Mara" and "Mara's" as two rows. 7 of the top 20 names had two spellings in one book. Fix: merge forms into one entry | D23 |
| Empty Forms column | On a short invented English to Ukrainian book, the names pass gave short-name entries with an empty Forms column. Low impact | D24 |

## Document engine

The engine in `modules/document` reads and writes the four formats. Five limits are open.

| Limit | What happens | Where | What would fix it | Label |
|---|---|---|---|---|
| A second write reuses the first write's tree | Writing one opened EPUB twice works from the tree the first write already changed, because the writer edits the opened book's tree in place instead of a copy | `EpubWriter` (the tree comes from `ParsedEpub.spineTreesByHandleId()`) | Copy the tree before writing, or state in the contract that a book is written once | D4 |
| Markdown shortcut link loses its definition | A source line `[Mara]` with a definition `[Mara]: https://example.org/mara` works. If the label is translated to `[Мара]` and the definition is not, the next parse reads `[Мара]` as plain text, not a link | `MarkdownEscaper`, `MarkdownStructureCheck` | Compare link labels with their definitions when restoring a segment | D9 |
| Segments that hold only one token | A Markdown table cell that holds only code, like `` `x` ``, becomes a segment whose masked text is one token. The model call is wasted; nothing is corrupted. About 46 such cells in a collection of 200 books | `MarkdownWalker` | Skip a Markdown segment whose masked form is one token, as the XHTML walker already does for code-only runs | D15 |
| Markdown structure is checked per segment | The check compares one segment against its source. A model reply that changes how blocks join across segments is not seen. One measured book opened again with 28 segments where it had 31 | `MarkdownStructureCheck` | Add a check of the whole document after the segments are restored | D16 |
| Little DEBUG logging | These classes write no DEBUG or TRACE lines: `EpubWriter`, `MarkdownWriter`, `TxtWriter`, `XhtmlParser`, `OpfParser` (only one WARN), `DrmAdjudicator`, `EpubStructureBuilder`, `ZipEntryReader`, `FormatResolver`, `CharsetLadder`, `TreeMasker`, `PlainTextMasker`, `Unmasker`, `MarkdownEscaper`, `MarkdownStructureCheck`. A failure in them is harder to explain from a log | `modules/document` | Add the parameter and branch lines the logging rule asks for | D18 |

## Provider calls and logging

- **Structured output.** When a provider rejects a structured-output request, BookLoom silently asks again in a plainer
  form (`StructuredRungs`). There is no separate repair call for broken JSON and no search for JSON inside prose: an
  unparseable reply is asked again, or the segment is flagged.
- **Credentials.** Authentication is a bearer header read from an environment variable whose name the person gives.
  An operating-system keychain is not built.
- **Log volume.** DEBUG is verbose on purpose, about 37 lines per segment. For a large book set
  `BOOKLOOM_LOG_LEVEL=INFO`. The run log and the detailed log are size-bounded
  ([logging](architecture/overview.md)).

## Smaller limits

- **Hyphenated words in the term sweep.** `WholeWord` treats a hyphen as a word boundary. Sweeping a row `Мара` also
  rewrites the `Мара` inside `Мара-бік`. An older bug, recorded and not fixed.
- **Consistency pass fills.** A glossary row is filled only with a word the book writes in its dictionary form. A row
  for a name the book writes only in other cases (`Бренза`, `Брензу`) stays empty.
- **Command line.** Translating every book of a folder is not a goal. Run the command once per book.
- **Book Brief labels.** Long Ukrainian option labels may be cut at a window width of 1024 px. Cosmetic.
- **Windows.** The reveal-in-folder action handles the odd `explorer.exe` exit code, but the quoting of its
  `/select,<path>` argument has not been checked on a real Windows machine. Packages are unsigned on every platform.
- **Database before release.** Until the first release the schema is one file. A database with a different schema or
  record shape is renamed `bookloom.db.old-<time>` and a fresh one is created (ADR-0043).

## Build and release

- **Release archives are built, not started.** The release run (`release.yml`) builds the five archives and publishes
  them. It runs no test and starts no image. The launch smoke runs on the pull request (`verify.yml`), on the four
  POSIX images only, so the archives of a tagged build were never started by the run that built them. The Windows
  image is only built and its zip listed for `BookLoom\BookLoom.exe`; it is never started on CI. A downloaded archive of
  the first pre-release is started by hand. See [ci-and-hooks.md](project/ci-and-hooks.md#releaseyml).
- **A direct commit to `master` is compiled, not tested.** `build.yml` runs `assemble`, `testClasses` and
  `:app:archTestClasses` on a push that no pull request covers. It runs no test. Tests run only on a pull request
  (`verify.yml`).
- **Long requirement texts.** 109 requirements in 11 of the main specs under `openspec/specs/` are longer than 500
  characters. `openspec validate --specs --strict` treats that warning as a failure and fails; the run without
  `--strict` passes.
