# Corpus verification of the document round trip

*The round-trip sweep over the owner's private book collection, and what it found. For developers who change the
document engine. The books are not in the repository; this page names none of them.*

The sweep is `./gradlew :document:corpus` (tag `corpus`, local only; see [README.md](README.md)). It opens every
book, writes it back with no edit, writes it again with every segment's text replaced by a marker plus its own source
text, masks and restores every segment, and compares the results canonically. Decision labels such as DD-43 name the
design decisions behind the checks.

## Sweep of 216 books, 2026-09-12

The collection held 197 EPUB, 9 FB2, 9 TXT and 1 Markdown file (367 MB); several books exist in three formats. First
run, before any change: open 215/216, identity 214/215 canonical-equal, fixed point 215/215, mutation marker-strip
215/215, mutation tuples 205/215, idempotence 215/215, mask probe 215/215; 2 min 39 s. FB2 and TXT twins of one book
give identical segment counts; every non-EPUB file is UTF-8 without a byte-order mark; no book yields zero segments.

Three findings, two of them in the test harness:

1. **An EPUB of poetry (book A) was refused as corrupt.** Its spine lists pages 3 to 20, and the archive ships only the
   odd-numbered files (an authoring-tool leftover). A commercial reader shows the whole poem from the nine files
   present. Fixed in the product: a spine item whose file is absent is skipped with one warning; only a spine with no
   present file refuses (`EpubReaderTest`).
2. **An EPUB of a technical book (book B) stores `mimetype` as its third zip entry.** The writer rightly moves it
   first, and the comparator read that as a reordered book. Fixed in the harness: the entry-order comparison ignores
   where the source kept `mimetype` (`GoldenComparisonMetaTest` proves a real reorder is still caught).
3. **Every TXT and Markdown book failed the mutation probe's tuple check.** The tuples carried byte-span anchors,
   which a length-changing translation legitimately moves. Fixed in the harness: the mutation probe compares identity
   and kind; the zero-edit probe still compares anchors.

After the fixes: open 216/216, identity 216/216, fixed point 216/216, mutation tuples and marker-strip 216/216,
idempotence 216/216, mask probe 216/216. Observed, not fixed at the time: declared languages written `ua`, `EN` and
`en-US` (since normalised by `LanguageTags.normalize`); the largest segment is 26,306 characters, and one segment holds
248 placeholders (chunker inputs, since handled by sentence-aligned splitting).

**Element coverage (same day).** A tag census over the 7,438 EPUB content documents and the 9 FB2 files found no
text-owning element inside a body that the structural rule does not handle (`p` 410k, `div` 170k, `span` 63k, `a`,
`li`, `h1` to `h6`, `dt`/`dd`, `td`/`th`, `caption`, `blockquote`, FB2 `p`/`v`/`subtitle`/`emphasis`). The elements
never entered (`pre`, `code`, `math`, `svg`) match what the books contain. The sweep records `textCoverage` per book
(`TextCoverage.of`, the share of visible body words that segments reach): minimum 0.9808, median 1.0000, mean 0.9997
over 216 books. The two lowest (two novels, 0.9808 and 0.9836) are a counting artefact: their paragraphs are built from
adjacent `<span>`s with no space between them, so the helper's word split differs on each boundary; the paragraphs are
segments. Text outside a body is never reached by the walker: NCX labels (11,997 across the 197 EPUBs), EPUB 3 nav
documents (20), page `<title>`s (7,450), OPF `dc:title` and `dc:description` (197 and 106), FB2 `annotation` (6 books)
and `book-title` (9), and one `img@alt`. Those became the auxiliary text units.

## Corpus run for inline masking, 2026-08-12

**Second re-run, after four independent reviewers' fixes.** The reviewers audited the change once its own checks were
green and found four defects: a Markdown link whose label wraps across a line made the whole book unopenable
(`ErrorCode.internal`, from an empty source-span list on a `SoftLineBreak`); a numbered heading could never be
translated (54 of 2,065 corpus Markdown segments across four books); a model-introduced hard line break could never be
neutralised; and the escaper wrote a visible stray backslash for one indented-code case. All four are fixed. The
corpus was re-run and not one number moved: 213 books, 212 opened, 212/212 passing the mask probe, 300,253
placeholders across 787,781 segments. The corpus was green for all four defects, because its eight Markdown books hold
no line-wrapped link label; a structured fuzz over `open()` found that one in 20,000 cases. A corpus proves only the
shapes it contains.

**First re-run, same day.** The mask-then-restore comparator was made whitespace-exact; it had been collapsing
whitespace as `Fb2CanonicalAssert` does, which would share the blind spot the check exists to cover. Not one number
moved: 212 of 212 openable books pass and the placeholder totals are identical. One difference stays invisible:
XML 1.0 section 2.11 makes the parser fold a carriage-return/line-feed pair into a line feed before any comparator
runs, so a `\r\n`-for-`\n` regression is caught only by a direct assertion on a captured fragment.

Command: `BOOKLOOM_CORPUS_DIR=<abs path> BOOKLOOM_CORPUS_REPORT_DIR=<abs path> ./gradlew :document:corpus --rerun-tasks`,
2 min 59 s wall-clock, against the same 213-book corpus. Every probe matched the previous baseline:

| probe | this run | previous baseline |
|---|---|---|
| open | 212 ok / 1 refused | 212 ok / 1 refused |
| books yielding zero segments | 0 | 0 |
| zero-edit identity, canonical-equal | 211 | 211 |
| fixed point (write twice), canonical-equal | 211 | 211 |
| mutation marker-strip clean | 208 | 208 |
| idempotence | 211 of 211 | 211 of 211 |

The single refusal is book A, the poetry EPUB with missing spine files described above.

### The mask probe

Mask every segment, hand the masked text back as its own translation, restore it through `unmask`, and compare
canonically with what masking started from. 212 of 212 openable books pass, 0 failures.

### Placeholder statistics

The chunker needs these numbers (DD-49 asked for them):

- placeholders across the corpus: **300,253**; segments: **787,781**
- segments carrying at least one placeholder: **90,425 (11.5 %)**; placeholders per segment overall: **0.38**
- per book: minimum 0, median 120, mean 1,416, maximum 66,011
- largest count in one segment: median per book 6, **maximum 1,015**
- 7 books hold a segment with 100 or more placeholders. The worst: a language-learning EPUB (1,015), then a
  technical book (228), another technical book (194), a children's classic in two editions (149 each) and a fantasy
  novel in FB2 (128)
- heaviest books by total: the language-learning EPUB 66,011 across 16,035 segments; a very large religious text in
  EPUB 54,232 across 32,300; a technical book 34,062 across 7,014

Plainly: naive masking could have exploded the placeholder multiset a chunk carries (DD-49). Measured, it does not:
0.38 per segment, and about one segment in nine carries any. What matters to the chunker is the worst single segment,
1,015 placeholders, which its rule "never split a masked tag pair" has to survive.

### Two defects the run found, both fixed in the same change

1. **A Markdown segment could fail its own identity restore.** Four of the eight Markdown books failed, with 23, 13,
   11 and 7 segments. A heading whose content is `1. Intro to the topic` (the content range excludes the `## `
   marker) parses on its own as an ordered list. The escaper decided a construct was model-introduced only from
   whether its delimiters fell outside a restored fragment's range, so with no placeholders it escaped the list
   marker to `1\. Intro to the topic`, and the structure check then compared `[OrderedList, ListItem, Paragraph]`
   against `[Paragraph]` and failed. Fixed: attributability now depends on the source's own construct multiset. A
   round stops once the candidate agrees with the source, and only a construct type in excess is escaped.
2. **A test-harness limit.** The comparator wrapped an FB2 fragment in a synthetic element declaring `xmlns:l`, but
   real FictionBook files declare the XLink prefix as `l` or `xlink`. One novel in FB2 uses `xlink:href`, so the
   comparator could not parse a fragment production restores correctly. The comparator now declares every prefix the
   fragment uses.

### A usability finding

A relative `BOOKLOOM_CORPUS_DIR` does not work: Gradle runs the test with the module directory as its working
directory, so the path resolves under `modules/document/` and the run aborts with "Configured BOOKLOOM_CORPUS_DIR does
not exist". Use an absolute path. Set `BOOKLOOM_CORPUS_REPORT_DIR` too; unset, the report goes to an unnamed temp
directory and cannot be diffed against a later run. Also, `skippedCodeOnlyBlocks` is reported as `notMeasured`, never
`0`: the walker keeps no count, and copying its rule into the harness would be a second copy of intricate logic that
nothing would notice drifting.

## Re-run after the round-trip defect fixes, 2026-08-11

Re-measured with the committed harness, which replaced the throwaway script this note first described. 213 books; the
214th was a PDF, which refuses at format resolution by extension and is not a book file.

| probe | before | after |
|---|---|---|
| open | 212 ok / 2 refused | **212 ok / 1 refused** (the PDF is no longer discovered; book A is genuinely corrupt) |
| **books yielding zero segments** | **12** | **0** |
| zero-edit identity | 201 pass / 10 fail / 1 write refused | **211 canonical-equal / 0 fail / 1 write refused** |
| fixed point (write twice) | not measured | **211 canonical-equal / 0 fail** |
| mutation marker-strip | 207 clean | **208 clean / 0 dirty** |
| idempotence | 209 of 212 | **211 of 211 written** |

All twelve zero-segment books now produce real content and round-trip it: 959 to 9,066 segments each, every one
canonical-equal on identity and fixed point. All ten baseline identity failures now pass (five books of one fantasy
series, two of another, a technical book on microservices, a children's classic and one FB2 novel).

Four write refusals remain, all correct: three TXT books whose `windows-1251` charset cannot represent the harness's
`⟪T⟫` marker (`TxtWriter` refusing loudly is the right behaviour), and one EPUB with no `mimetype` entry (since
handled: the writer now synthesises it).

The report keys each book by its path relative to the corpus directory, not its bare file name, so a run diffs
row for row against a previous one: 213 of 213 rows matched the baseline. A bare name would not do, because the corpus
holds two different books that share one base name.

Two harness artefacts, not product defects. `rawBytesEqual` is false for 199 of 211 identity writes and 34 of 211
fixed-point writes while `canonicalEqual` is true for all: a zip records a per-entry timestamp, and jsoup rewrites an
XML prolog to a comment, both allowed by DD-43. And the mutation probe's `tuplesMatchOpen` is false for every Markdown
and TXT book, because those formats anchor by absolute byte span and the marker lengthens the text ahead of every
later segment; the marker-strip check is clean for all 208.

## The original verification (preserved as measured, before any fix)

Branch `feature/add-fb2-md-txt-roundtrip`, against 214 real books (194 EPUB, 8 Markdown, 7 FB2, 4 TXT, 1 PDF),
314 MB. The per-book output was kept under the git-ignored `.temporary_context/`, so it does not travel to another
clone and no book title enters the repository. Real books never enter the repository (DD-48's rule), so every finding
below carries a minimal hand-authorable repro for a synthetic fixture. The standing fixture rule applies: whichever
change takes a defect adds a synthetic fixture with that shape to `fixture/FixtureCatalog.java`. The coverage
assertion catches nothing the fixtures do not contain.

The earlier corpus run only ever called `DocumentPort.open` and never wrote a book back. This run opened every
book, wrote it back with zero edits, reopened it, wrote it again with every segment's text replaced, and reopened once
more. Headline: **207 of 208 books that could be written survived a full text replacement with byte-exact
marker-strip equality**, on 626,276 segments.

| Probe | Result |
|---|---|
| T0 open | 212 ok / 2 refused (both refusals correct) |
| T1 zero-edit identity | 201 pass / 10 fail / 1 write refused |
| T2 mutation (all books) | 208 written, 207 marker-strip clean |
| T4 idempotence | 209 ok / 3 not |
| T3 coverage | EPUB median 1.000, FB2 at least 0.996, TXT at least 0.901, Markdown at least 0.853 |
| T5 container caps | none fired; 5 to 12 times headroom |

Classification: **(a)** violates a requirement of that change, fix there; **(b)** deferred to a later change, record
only; **(c)** covered by no requirement, needs a decision.

### (a) F1 - A self-closed `<script/>` collapses the whole book. 12 books, zero segments.

Four independent routes agree on the same 12 books. `XhtmlParser` parses with jsoup's HTML tree builder.
`<script>` is a raw-text element: the tokeniser enters script-data state on the start tag and leaves it only on a
literal `</script>`. The XML self-closing form never produces one, so the rest of the document, the whole `<body>`,
is read as script text. `body.children()` is 0, the walker has nothing to walk, and the book opens "successfully" with
nothing to translate and no message.

Measured on the pinned jsoup 1.23.1, which corrects the mechanism the plan assumed:

| in `<head>` | `body.children()` |
|---|---|
| baseline | 2 |
| `<script/>` | **0** |
| `<style/>` | **0** |
| `<noscript/>` | **0** |
| `<title/>` | 2 (unaffected) |
| `<textarea/>` | 3 (unaffected) |

The test is not "HTML raw-text element": `title` and `textarea` are unaffected, and `noscript`, which is affected, was
missing from the plan. 21 corpus books carry a self-closed `<title/>` and are healthy. A book with one self-closed and
one paired `<script>` parses correctly, because the later `</script>` ends the swallow. All 12 share one fingerprint
(`<script src="js/book.js"/>`, an `EPB-UUID` and a `Body_onLoad`), the output of one desktop publishing tool; they are
nine novels of one author series, two volumes of a children's classic and one satirical novel.

Requirement violated: a segment for every block that owns direct non-whitespace text (FR-DOC-01, ADR-0027), and the
coverage requirement. Both fixes (XML-first parsing, or keeping jsoup and normalising) were live: jsoup was chosen in
part because it resolves named HTML entities with no DTD fetch, and 53 books use `&nbsp;` under an XHTML 1.1
DOCTYPE, but the 12 affected books use only `&amp;`, a predefined XML entity. Comparator consequence: either fix leaves
`<script ...></script>` where the source held `<script .../>` (allowed by DD-43), but `EpubCanonicalAssert` re-parses
both sides with jsoup, so the source side is still swallowed and the two do not compare equal. The comparator must
normalise both sides, and `GoldenComparisonMetaTest` must gain a case proving it still catches a real difference.
Fixture owed: an EPUB whose `<head>` holds `<script src="..."/>` with real prose in `<body>`, plus `<style/>` and
`<noscript/>` cases, which are proven broken and absent from the corpus.

### (a) F2 - A zero-edit write deletes a newline from inside `<pre>`. 2 books.

HTML's parser drops one U+000A after a `<pre>` start tag; the serialisation rule says to prepend one back when the
first child text starts with U+000A. jsoup 1.23.1 does the parse half and not the serialise half, so the pair is not a
round trip. Measured on an EPUB of poetry with a `pre` element (book C):

| step | first text node of `pre.poem` |
|---|---|
| source | `<pre class="poem">` then two newlines, then `<a line of the poem>` |
| `parse(source)` | one newline, then spaces, then `<a line of the poem>` |
| serialise and re-parse | spaces, then `<a line of the poem>` |
| serialise and re-parse again | stable |

It converges after two cycles, having deleted a line inside a `<pre>` for good. Blast radius: one leading newline is
safe (both sides strip it); two or more is lossy. 5 EPUBs contain a `<pre>`, and 2 of them have one with two or more
leading newlines (book C and a second edition of the same children's classic). Requirement violated: DD-43 (identity
must be canonical-equal), DD-49 (block code preserved via the skeleton only) and ADR-0025 (write-back replaces only a
run's inner content). Fix shape: prepend U+000A on serialisation when a `pre`, `textarea` or `listing` first child
text starts with one. No comparator change is needed; it caught this correctly. Fixture trap: a fixture with only one
leading newline passes whether or not the bug is fixed; it needs two.

### (a) F3 - FB2 write returns `internal` on a bare `&` or `<` in translated text. 7 of 7 FB2 books.

`SkeletonAnchors.writeBack` parses `targetInner` as markup. For FB2 that goes through `Jdom2TreeNode.parseFragment`
and `SecureXml`, a strict XML parser. A bare `&` or `<` is not well-formed, so a `JDOMException` became an
`IllegalArgumentException("Translated content is not well-formed markup")`. That is not a `CorruptContainerException`, so
`DocumentService.write` missed its `validation` branch and the generic catch classified it `internal`. EPUB is
unaffected because `JsoupTreeNode` uses the lenient `Jsoup.parseBodyFragment`; the asymmetry is the proof (7 of 7 FB2
fail, 0 EPUB fail).

Two separate questions. First, the classification is wrong regardless: malformed inline markup in translated content is
a known failure and belongs in `validation`. Second, whether a bare `&` should be accepted is masking territory:
translated prose does contain "Tom & Jerry" and "R&D", so the escaping policy had to be designed, not patched.

### (a) F4 - Three Russian TXT files resolve as `windows-1252` when they are `windows-1251`.

Silent mojibake with no exception, the dangerous kind:

```
windows-1252: 'Ñïàñèáî, ÷òî ñêà÷àëè êíèãó ...'
windows-1251: 'Спасибо, что скачали книгу ...'
```

Whole-file detection is swamped by a large ASCII and French majority. Blast radius: exactly 195 bytes in the 0xC0 to
0xFF range per file, all in the download site's attribution header and footer. The body is 7-bit ASCII with accents as
HTML numeric entities, and the remaining non-ASCII bytes are punctuation that sits at the same code points in both
code pages. The prose is unaffected; the boilerplate at head and tail is corrupted, and it is still segmented and would
be translated and exported. It is the "decodes without error, wrong answer" case the charset ladder exists to prevent.

### (a) F5 - `TextCoverage` could not measure two of the four formats correctly.

This was the canary for the coverage requirement. Two causes, both read from the source: for Markdown and TXT the
numerator kept raw `**bold**` and `` `code` `` markup while EPUB and FB2 numerators were parsed to strip it; and for TXT
the denominator was decoded as UTF-8 while the numerator used the resolved charset (on one book that is 22,298
replacement characters, a made-up loss of about 10 %). Declared floors were Markdown 0.90, FB2 0.95, EPUB 0.99, TXT 0.99,
and corpus Markdown landed at 0.853 to 0.956, straddling its own floor. The floor had been calibrated against a metric
that understates by about 15 points on markup-dense files, so the check could not tell markup noise from a segmenter
that lost 10 % of the prose. The failure mode was a passing test.

### (a) F6 - `OpfParser` dropped title, author and language for a legacy `<dc-metadata>` OPF.

`OpfParser.readTexts` read only direct children of `<metadata>`. One EPUB (book D) nests them one level deeper in an
older `<dc-metadata>` wrapper: title, creator and language were all present and all reported null. The metadata
requirement obliges populating them from each format's own source.

### (c) F7 - The reader accepts EPUBs the writer can never export.

`EpubReader` imposed no `mimetype` requirement; `EpubWriter` required one, because DD-43 puts `mimetype` first and
STORED on output. Book D has 68 entries and none named `mimetype`, so it opened with 13 units and 836 segments and then
refused every write, including a zero-edit one, with `ErrorCode.validation`. The refusal is right (the writer cannot
invent a conformant container); the defect is the asymmetry. Decided afterwards: synthesise the entry on write
(ADR-0030).

### (c) F8 - No `close()` or eviction anywhere in `:document`.

All four `Open*Registry` classes are singletons over a bare `ConcurrentHashMap` with no remove. Per open EPUB the
registry kept every entry's inflated bytes plus a full jsoup tree per spine document for the life of the process, so
every finished translation job would leak its book. Decided afterwards: `DocumentPort.close(Document)` releases an
opened book.

### (c) F9 - `EpubWriter` mutates the registry-held tree in place.

`writeSegmentsBack` changes `parsed.spineTreesByHandleId()`, the live tree, not a copy, so a second `write()` on one
document works from an already-changed tree. Latent in production, but it invalidated the first harness design. Still
listed in [../known-limits.md](../known-limits.md#document-engine).

### (c) F10 - Oversized segments are a downstream risk, out of scope there.

One segment of 26,306 characters in one fantasy novel; 15 books have segments over 5,000. They are single genuine
`<p>` elements, and splitting them in the document engine would break the skeleton rule. Against the settings' 512-token
minimum `num_ctx`, that one segment overflows by 15 to 20 times. Decided afterwards: sentence-aligned splitting in the
pipeline.

### (b) Deferred, recorded only

- `detectedSourceLang` was null everywhere (language detection came later).
- No metadata or front-matter segments yet (they came with the auxiliary text units).
- No masking yet: `masked == sourceInner` (the masking change).
- `SegmentKinds` classifies by tag name only, so EPUB `<p class="v">` verse (1,876 segments in one poetry collection)
  is `PARAGRAPH`, not `VERSE_LINE`. This is what ADR-0027 mandates. The text is segmented and translates correctly.
- One book declares three `dc:language` values (`en-US`, `ru-RU`, `uk-UA`); the reader takes the first, as its Javadoc
  says, while the body is Ukrainian. A source-data problem for language detection.

### Correct behaviour, confirmed

- **Both open refusals are right.** The PDF refuses at format resolution by extension. Book A is genuinely corrupt:
  its spine declares 18 chapters and the archive ships only 9 of them.
- **All 30 EPUBs with `encryption.xml` open, and all are font-only**: 99 `CipherReference`s across two algorithm URIs,
  each resolving to a font media type. This matches the survey ADR-0026 cites. No non-font resource is encrypted.
- **TXT export refusal on unrepresentable characters is correct.** `TxtWriter` fails loudly rather than silently
  switching encoding. The 3 windows-1252 books refusing the mutation probe are conformant behaviour.
- **Container caps are well set**: 5 times headroom on entry count, 11.3 on uncompressed bytes, 12.3 on compression
  ratio, against the corpus maxima. None fired.
- **Zero empty segments and zero duplicate ids across 626,276 segments**, shown from the raw data and then shown to be
  guaranteed by three blank-guards plus the id construction.
- **No quadratic behaviour** in the walker. The two slow outliers (15 s and 10 s) are linear with a large constant, on
  documents with 9,000 to 19,000 direct children under one element.
- **Idempotence holds on 209 of 212 real books**; the 3 exceptions already failed T1.
- **Performance**: median 384 ms for about 8 open and write operations per book; a single open has median 20 ms and
  maximum 320 ms.

### Not a product defect: F11 - the FB2 identity contract contradicts itself for one real shape

One FB2 novel (book E) was the only FB2 failing T1. A suspicion of run-recomputation drift across its 11,947 `<br/>`
elements, which would have been serious corruption, was refuted. The canonical diff is one localised insertion of 24
characters (canonical lengths 2,042,239 against 2,042,263), a `<lang>` element appearing in `title-info`. `Fb2Writer.setTargetLanguage`
runs on every write and adds `<lang>` when `title-info` has none; book E is the only one of seven FB2 books that declares
no language, so the harness fell back to `uk` and a node appeared that was not in the source.

The writer is right: the requirement says to replace or add `<lang>` in `title-info`. The real finding is that two
requirements contradict each other on a shape no fixture held: always stamp the target language on export, and a
zero-edit FB2 write is canonical-XML-equal. `primary.fb2` carries both `<lang>` and `<src-lang>`, so the identity
golden had only exercised the replace branch, a no-op. Resolution: fix the test's contract and the fixtures, not the
writer; the FB2 identity golden states that the language declaration is stamped. Fixture owed, small enough to write
by hand:

```xml
<?xml version="1.0" encoding="utf-8"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
  <description><title-info>
      <genre>prose</genre><book-title>Sample</book-title>
  </title-info></description>
  <body><section><p>Hello world.</p></section></body>
</FictionBook>
```

### F12 - The 10 T1 failures are three mechanisms, not one

A first analysis called them one cluster ("self-closed `<p/>` or `<a/>`"). Adversarial checking on the real bytes split
it into three and found a ninth EPUB the analysis had left out.

**F12a - a technical book on microservices (book F): real, single-pass, content-corrupting.** One chapter holds
`<a data-primary="..." data-type="indexterm" id="idm45112632171480"/>`. jsoup ignores the self-close on a non-void
element, so the anchor stays open and swallows `</p></div></section>`, blank lines and the whole next
`<section><div><h1>...`. The id appears 4 times in the output against once in the source, and an `<h1>` ends up
inside an anchor. Confirmed in a single pass, with no comparator involved. Same root cause as F1 (self-close ignored on
a non-void element), a different element and blast radius. The related `t2.M1.diffCount=3302 / 5398` and
`t4.diffCount=3307` are node-path cascades from one inserted sibling, seen in a different chapter that has 6 self-closed
index anchors.

**F12b - 5 books of one series and 2 of another: the production write is not idempotent.** The first attribution was
wrong: the source has no self-closed `<p/>` or `<a/>` near the failure. The trigger is a `<p>` that illegally wraps a
`<div>`:

```html
<p class="p1"><div class="image"><img class="z1" src="images/i_003.jpg"/></div></p>
```

This is legal XML and invalid HTML5. jsoup auto-closes the `<p>` before the `<div>`, and the stray `</p>` becomes an
empty paragraph. A reviewer called this "manufactured by a redundant second parse in the comparator" and advised
comparing against a single-parse source; that advice would have hidden a real defect. Measured with production's own
parse and serialise only:

```
out1: ...<p /><div>x</div><p />\n</div><p>\n</p>...
out2: ...<p /><div>x</div><p>\n</p></div><p>\n</p>...
write idempotent (out1 == out2)?  false      out2 == out3?  true
```

The write is not a fixed point; it settles on the second pass. Severity is low (`body().text()` is identical, no
content is lost), but the skeleton must never be regenerated, and a zero-edit write that changes structure breaks that.
The larger lesson is a blind spot in the method: `<p><div>x</div></p>` un-nests on the first parse, a real structural
change against the source, and it appears identically on both sides of the comparator, so it cancels. A re-parse-based
canonical comparison (DD-43) cannot detect a change the parser applies to both sides. This is a limit of the
verification method, recorded as a known gap.

**F12c - the poetry book with a `pre` element (book C): the `<pre>` newline of F2.** Unrelated to self-closing tags;
the first analysis left it out. Reproduced independently.

### Nothing remained open

Every T1, T2 and T4 failure had a mechanism, and every mechanism a minimal repro or a statement of what could not be
determined.

## If you run a corpus sweep again, read this first

Five measurement errors were caught, each of which would have given a confident wrong conclusion.

1. **Gradle can report `BUILD SUCCESSFUL` having executed nothing.** Environment variables are not task inputs, so
   changing `BOOKLOOM_CORPUS_DIR` left `:document:test` up to date. Use `--rerun-tasks`, and check the executed against
   up-to-date split and that the report file exists. Never trust the exit code alone.
2. **The test JVM's working directory is the module, not the repository root.** A relative `BOOKLOOM_CORPUS_DIR` throws
   `NoSuchFileException`. Pass an absolute path.
3. **Never let a probe change the output file name.** For Markdown, TXT and FB2 the unit href is the file name and segment
   ids derive from it, so writing to `t2-M1.md` renamed every segment and made id lookups miss everywhere. It reported
   a `stripMismatchCount` of 11947/11947 on FB2 and 758/758 on Markdown, a total failure on books whose segmentation
   is stable. Give each probe its own directory and keep the original name. The tell was an asymmetry: EPUB looked
   believable while three other formats looked catastrophic.
4. **Diff the canonical forms, not raw bytes.** jsoup rewrites an XML prolog to a comment, so a raw diff reports
   `firstDiffIndex: 1` on nearly every EPUB and buries the real difference. Record `rawBytesEqual` and `canonicalEqual`
   separately. `Fb2CanonicalAssert.xmlOf` returns raw XML; `canonicalize` is a different method.
5. **`EpubWriter` mutates the registry-held tree in place**, so a probe must never reuse another probe's registry entry.
   Open a fresh `DocumentService` and a fresh document for each write probe, or each mutation compounds the last.

## Round-two re-run, after the second audit's eleven fixes

Re-run on the full 213-book corpus with an absolute `BOOKLOOM_CORPUS_DIR` and `--rerun-tasks`: `BUILD SUCCESSFUL in
2m 52s`, `16 actionable tasks: 16 executed`.

Read `maxPlaceholdersInOneSegment` as a maximum, not a total. It is reported per book, so summing the column over 213
books gives 3,598, which is not a segment, a book or a bound. The true figure is the maximum of the per-book maxima.

| Statistic | Round one | Round two | |
|---|---|---|---|
| Books opened / refused | 212 / 1 | 212 / 1 | unchanged |
| Segments | 787,781 | 787,781 | unchanged |
| Placeholders | 300,253 | 300,253 | unchanged |
| Segments carrying at least one placeholder | 90,425 | 90,425 | unchanged |
| Most placeholders in one segment | 1,015 | 1,015 | unchanged (the language-learning EPUB) |
| Mask-then-restore ok | 212 / 212 | 212 / 212 | unchanged |
| Mask mismatches | 0 | 0 | unchanged |
| `fixedPoint.canonicalEqual` | true on all attempted | true on 211, 2 not attempted | unchanged |

The refused book is still book A (`ErrorCode.validation`). The two books without a fixed-point comparison are book A and
the EPUB with no `mimetype`, whose write failure is identical across both runs.

"Unchanged" is evidence of no regression, not evidence that the round-two fixes fire. No book holds an FB2 inline
`<math>` or `<svg>` (made atomic in round two, which would have reduced the placeholder count), nor a run whose only
content is a named-atomic span (no longer a segment, which would have reduced the segment count). Those two are proven
by `Fb2ForeignContentMaskingTest` and `NamedAtomicRunSegmentationTest`. The same holds for every other round-two fix
except the Markdown escaper's: those defects need a translated target, and this sweep only performs identity restores.
What the sweep shows is that eleven fixes in the masker, both tree adapters, the write path and the error envelope
changed nothing about how 213 real books parse, mask and round-trip.

`fixedPoint.rawBytesEqual` differs run to run in both directions (43 books differed on that field alone between two
runs of the same code, while `canonicalEqual` held everywhere). DD-43 makes canonical, not raw, the contract; the field
is diagnostic only and never a baseline.

## Sweep after the auxiliary text units, 2026-09-28

The collection is now 235 books (earlier baselines counted 213 to 216), so old totals are not comparable. Result: open
235/235 (no refusal), 826,298 segments, 0 books with zero segments, zero-edit identity canonical-equal 235/235, fixed
point 235/235, mutation counts and tuples 235/235, marker-strip clean 235/235, idempotence 235/235, mask and unmask
235/235 (322,208 placeholders).

The first sweep was not green, and the failures were real: 21 books failed zero-edit canonical equality and 55 the
marker-strip probe. Root causes, each fixed with a test written first:

- **Byte-order mark written twice (6 books from one test-file site).** The parser kept a leading BOM as body text and
  the prolog writer added it again. The parser now drops it before jsoup.
- **Region tag rewritten (7 books).** `en-US` was rewritten to `en` for target `en`. A value that already names the
  target language is left alone.
- **Raw line feed inside an attribute (1 book).** An XML reader reads it as a space, while the writer's `&#10;` reads
  back as a line feed. A raw LF, CR or tab in an attribute value is turned into a space on read.
- **`.xml`-named spine documents (8 books from one e-book manager).** A comparator gap that predates the change:
  `EpubCanonicalAssert` now compares an `.xml` entry whose root is `html` as XHTML; every other `.xml` entry stays
  byte-exact.
- **Repeated NCX `navPoint` ids (36 books).** Several segments shared one id. The first keeps `aux:ncx:<id>`; each repeat
  becomes `aux:ncx:<id>:<entry path>`.
- **Probe assumptions (19 books).** `CorpusMutation` now expects the marker inside an image's alt text and inside each
  FB2 author name part, which is where write-back correctly puts it.

`skippedCodeOnlyBlocks` is still `notMeasured`. Each sweep appends to `modules/document/build/test-logs/test.log`; after
three sweeps it reached 1.4 GB and made `DocumentServiceDiagnosticsTest` run out of heap. Delete it before a build.
