# Document engine

*How `:document` opens a book, cuts it into paragraphs, hides inline markup from the model, puts the markup back and
writes the book again without changing its structure. For developers working on formats, and for the owner to recall
the rules.*

## What the module offers

`:document` answers three `:api` interfaces; nothing else in it is visible to other modules.

| Interface | Class | What it does |
|---|---|---|
| `DocumentPort` | `DocumentService` | `open` a book, `write` it, `close` it, `unmask` a translation, `repairPlaceholders` in a reply |
| `BookInspector` | `BookInspectorService` | `inspect` a file before anything is translated; `profile` an opened book |
| `SentenceSplitter` | `IcuSentenceSplitter` | split a paragraph that is too long at sentence ends |

Inside the module, problems are Java exceptions (`CorruptContainerException`, `DrmRefusedException`,
`MalformedFragmentException`, `DocumentNotOpenException`, `MaskInvariantException`). `DocumentService` is the one
place that turns them into a `Result` with an `AppError`. An opened book's parsed state is kept in one registry per
format (`OpenEpubRegistry`, `OpenFb2Registry`, `OpenMarkdownRegistry`, `OpenTxtRegistry`) until `close` frees it.

## The round trip

The idea (ADR-0003): a book is split into a **skeleton** and a list of **segments**. The skeleton is everything that is
not translatable text: tags, styles, images, the zip container. A segment is one piece of text to translate, usually a
paragraph, a heading or a caption. Only the segments go to the model. The skeleton is kept as it is and only receives
the translated text back. This is why a translated book keeps its layout.

```mermaid
flowchart TD
    file["Book file"] --> resolve["Which format? The file name decides, the first bytes confirm"]
    resolve --> parse["Reader: skeleton plus ordered units and segments"]
    parse --> mask["Hide inline markup behind ⟦gN⟧ placeholders"]
    mask --> translate[":pipeline translates the text with placeholders"]
    translate --> gate["Placeholder check"]
    gate -->|"fails"| refuse["validation error, nothing restored"]
    gate -->|"passes"| restore["Put the markup back"]
    restore --> check["Format check: valid XML, same Markdown structure"]
    check --> write["Writer: each text goes into its own place in the skeleton"]
    write --> out["Book in the same format"]
```

1. **Read.** The reader builds the skeleton (a parsed tree, or for Markdown and TXT the original bytes) and an ordered
   list of `Unit`s (chapters and similar), each holding ordered `Segment`s. Which block becomes a segment: one that
   holds text of its own (ADR-0027).
2. **Hide markup.** Inline markup becomes placeholders (see [masking](#masking)).
3. **Translate.** Done by `:pipeline`, which sees only the text with placeholders.
4. **Put back.** `DocumentService.unmask` tidies the spacing around line breaks, runs the placeholder check, restores
   the markup and checks the result for its format. `repairPlaceholders` fixes, by code, a reply whose placeholders
   are wrong, in two ways: put the missing ones back (`RESTORE_MISSING`) or place them all again (`REWRAP_ALL`).
5. **Write.** The writer puts each translated text into its own place in the skeleton (ADR-0025) and writes the
   container. A segment with no translation is written from its source, so a stopped run can still be exported.

**What a segment holds.** Its source text (`sourceInner`), the text with placeholders (`masked`), the placeholder
list, a hash of the source, the hashes of its neighbours, where it sits in the skeleton (`NodeAnchor`,
`ByteSpanAnchor` or `AttributeAnchor`), and its decision: `status` (`PENDING`, `ACCEPTED`, `FLAGGED` or `REVISED`) and
the translated text. Parser types never leave the module; the skeleton is reached through an opaque `SkeletonHandle`.

**Two kinds of hash.**

- A segment's hash is taken after Unicode NFC normalisation (`HashUtil.sha256OfNfcText`). The same word typed with a
  combined letter or with a letter plus accent therefore gets the same hash. The translation memory is keyed by this
  hash, so an equal paragraph is found again.
- The `Document` also carries a hash of the whole file's bytes (`contentHash`). It tells whether a stored project
  still belongs to the book on disk, and finds a book that was imported before.

## Formats

`BookFormat` has four values: `EPUB` (`.epub`), `FB2` (`.fb2`, `.fb2.zip`), `MARKDOWN` (`.md`, `.markdown`) and `TXT`
(`.txt`). A book is always exported in its own format.

**Which format.** The file name decides and the first bytes only confirm (`FormatResolver`). Why: every text file is
also valid Markdown and TXT, so trying parsers one after another would open a broken EPUB as Markdown. A zip signature
is required where a container is expected, a bare FB2 must start with a FictionBook root, and Markdown and TXT refuse
archives and binary content. A `.txt.zip` file or a folder named `.fb2` is refused with its own reason.

| | How it is read | What the writer keeps | Refused | Never translated |
|---|---|---|---|---|
| **EPUB** | Every zip entry in order (limits: 10,000 entries, 256 MiB, compression ratio 200). `container.xml`, then the OPF package (manifest, spine, language, title, author), then each XHTML file with jsoup. A spine file that is missing is skipped with a warning. | `mimetype` first and uncompressed (added if the source had none, ADR-0030); every other entry in its order with its own compression; ids, namespaces, CDATA, comments, entities, each file's prolog. The target language is written where readers look (`dc:language`, `xml:lang`, `lang`). | Encrypted content other than a declared font (ADR-0026); an encrypted zip; no OPF metadata; a spine with no file present. | `pre`, `code`, `math`, `svg`, `listing`; blocks with no text of their own. |
| **FB2** | One XML document through `SecureXml`: entities are expanded from the book's header or a bundled list, and an external DTD is answered from that list, never fetched. The declared encoding is cross-checked against the text. | Bare stays bare, zip stays zip; the encoding, line endings, comments, CDATA and a byte-order mark exactly when the source had one. If a translated character does not exist in the declared encoding, the whole file is written as UTF-8 with the declaration changed (ADR-0029). | An encrypted zip member; a declared encoding the content contradicts. | `math`, `svg`, `pre`, `listing`. FB2 `code` is a text style and is translated. |
| **Markdown** | Parsed with commonmark only to find the blocks; the skeleton is the original bytes. Front matter (`---` at the top) is split off. A bare web address is one placeholder. | The original bytes, with only translated spans replaced; emphasis marks, bullets, fences and the final newline stay. An existing front-matter `lang` is set to the target; a `lang` key is never added. Text an encoding cannot hold makes the file UTF-8 (ADR-0029). | Nothing specific. | Code blocks, raw HTML blocks, link definitions, front-matter keys, and values YAML reads as a number, date, boolean, URL, list or map. |
| **TXT** | No parser: blocks are found at blank lines. One `PARAGRAPH` per block. | Exact bytes: encoding, byte-order mark, line endings. Text the encoding cannot hold makes the file UTF-8, with a byte-order mark only if the source had one. | Nothing specific. | Nothing. |

## What the app never changes

The skeleton is never rebuilt. A translated book differs from its source only in:

- the text covered by translated segments;
- image `alt` text, the one attribute value that is translated (ADR-0041);
- in an EPUB package, the language and the sort keys of a title or author whose text changed. A title's sort keys
  (`opf:file-as`, `calibre:title_sort` and the file-as refine) are removed. An author's `file-as` is rewritten from
  the translated name when the source key was "surname first" and the new name has two or more words in an alphabetic
  script; otherwise it is removed. Why: a sort key in the old language would file the translated book under the
  wrong letter;
- in Markdown, an existing front-matter `lang` value.

Everything else stays: ids, links and anchors, images, fonts, entry order, namespaces, comments, and the EPUB unique
identifier (it is the key that unlocks obfuscated fonts).

**How this is tested.** The golden round-trip tests open each format and write it back with nothing translated. The
result must be equal to the source when both are compared in a normalised form: re-parsed or canonical XML, EPUB entry
order and the `mimetype` rule, and TXT byte for byte. Raw bytes are not compared for EPUB, FB2 and Markdown, because the
libraries may write equal content with different spacing. The tests are in
`modules/document/src/test/java/ua/bookloom/document/golden/` (for example `EpubGoldenRoundTripTest`,
`FormatGoldenRoundTripTest`, `AllFormatsDeterminismTest`); `GoldenComparisonMetaTest` checks that the comparers
themselves catch a change. The owner's corpus sweep (`./gradlew :document:corpus`, local only) repeats this on a large
private collection.

## Masking

The model must translate words without touching tags. So inline markup is replaced by placeholders before the text
goes to the model. A placeholder is `⟦g` + a number + `⟧` (the brackets are U+27E6 and U+27E7, which almost never
appear in books). Numbers start at 0 in the order of appearance.

**A small example** (Markdown, from the tests):

| Step | Text |
|---|---|
| Source | `the *old* door` |
| What the model sees | `the ⟦g0⟧old⟦g1⟧ door` |
| The model's Ukrainian reply | `⟦g0⟧старі⟦g1⟧ двері` |
| Written into the book | `*старі* двері` |

The emphasis moved to the front of the sentence, which is normal in another language, and it came back as emphasis.

The rules:

- **Pairs and single placeholders.** An element that holds text, such as `<em>old</em>`, becomes an opening and a
  closing placeholder around its text: a pair (ADR-0040). An empty element, CDATA, a comment or an inline code span
  becomes one single placeholder that holds the exact source markup. `math`, `svg`, `pre`, `listing` and XHTML `code`
  are always one single placeholder; their text is never translated.
- **No forged placeholders.** A real `⟦` or `⟧` in the book's text is itself hidden behind a placeholder, so source text
  can never pretend to be one.
- **Text, not markup.** The text with placeholders is plain characters; markup is rebuilt from the stored pieces, not
  pasted into a markup string (ADR-0031).
- **Per format.** `TreeMasker` handles EPUB and FB2 trees; `MarkdownMasker` uses the source positions of inline parts
  (`MarkdownSpans`); TXT has no markup.
- **Other languages inside the text.** Each pair records the `lang` or `xml:lang` its element declares, so a phrase in
  another language can be kept as it is.
- Hiding markup never changes `sourceInner` or the segment's hash, and equal input always gets equal placeholders.
  `MaskWriter` refuses to build a result whose placeholder list and text disagree.

## The placeholder gate

`PlaceholderGate.compare` is the check between the model's reply and the book. A reply is refused when it breaks one
of these rules (`GateRule`):

| Rule | Refused when |
|---|---|
| `STRAY_BRACKET` | a `⟦` or `⟧` stands outside a whole placeholder (one split by a space or misspelt) |
| `MULTISET` | a placeholder is missing, doubled or invented |
| `PAIR_ORDER` | a pair closes before it opens, or two pairs cross instead of nesting (ADR-0040) |
| `EMPTIED_PAIR` | a pair that held text in the source is empty in the reply |
| `LINE_BREAK` | a line-break placeholder moved into a different pair |
| `TEXT_OUTSIDE_PAIRS` | the source has text outside all pairs and the reply has none (one pair now wraps every word) |
| `PAIR_SPAN` | a pair that wrapped a phrase now wraps a share of the words several times smaller or larger |

For example, the reply `⟦g0⟧старі двері` is refused by `MULTISET`: `⟦g1⟧` is missing, so nobody knows where the
emphasis ends. Single placeholders may move freely, because word order differs between languages.

When a rule fails, nothing is restored and the result is `ErrorCode.validation`; the pipeline then decides what to do
(repair or flag). Its `SafeDetails` list the expected placeholders in full and the received ones up to a limit.

After the check passes:

- **EPUB and FB2.** `Unmasker` restores the markup in one pass, escaping `&`, `<` and `>` in the text between
  placeholders. The result must be valid XML 1.0 text.
- **Markdown.** `MarkdownEscaper` escapes Markdown marks the model added, for example a `*` that would start new
  emphasis, only where the result has more of them than the source; at most 20 rounds. `MarkdownStructureCheck` then
  parses source and result and compares which kinds of parts each has. A difference is `validation`.
- **TXT.** The restored text is the result.

Image `alt` text and front-matter values come back as plain text, because the writer escapes them once itself.

## Character encodings

`CharsetLadder` finds the encoding of a text file in this order: a byte-order mark, then an encoding named in the file,
then ICU's guess (it must be at least 10 % sure; pure ASCII is taken as UTF-8), then UTF-8.
`ForeignWordCoherence` checks the guess again only when it is a single-byte encoding, so a Western book with a short
passage in another script is not read as the wrong single-byte encoding.

## Inspection

`BookInspectorService` tells what a book is before anything is translated. Its answer is an `InspectionVerdict`:
`READABLE`, `DRM_PROTECTED` (with the scheme named), `UNSUPPORTED`, or `DAMAGED` (the name promises a format the content
is not). `NO_TEXT` is given later, by the import, when an opened book has no word to translate. It also reads language
hints from the book's metadata only, never from guessing the text (ADR-0037), takes the cover, builds the chapter tree
from the book's own table of contents so that every body segment is counted once, and counts words. It never needs the
network. `BookInspector.profile` adds the tree and the counts for an opened `Document`.

## Sentence splitting

`IcuSentenceSplitter` cuts a segment that is too long at the sentence ends of the source language. Placeholders are
replaced by one neutral character before ICU sees the text, and the pieces join back into the original without cutting
a pair. `:pipeline` never splits text itself; it uses this interface.

## The extra unit

Every opened book ends with one extra unit, with id `aux` (ADR-0041). It holds the text that is not in the body:

- EPUB: table-of-contents link texts, NCX labels that differ from them, and image `alt` text;
- FB2: the book title, the author names (one pair around each part of a name) and the annotation;
- Markdown: front-matter text values and image alternative text.

These segments have the `SegmentKind` values `METADATA_TITLE`, `METADATA_AUTHOR`, `METADATA_DESCRIPTION`,
`FRONTMATTER_VALUE`, `ALT` and `NAV_LABEL`. The unit always exists; the "Also translate" switches of the Book Brief
decide only whether a run translates it. A book written back with nothing translated is still equal to its source.

## Errors

| Cause | `ErrorCode` |
|---|---|
| DRM, a broken container, a broken fragment, a failed placeholder check, a different Markdown structure, a character XML cannot hold, placeholders that cannot be repaired | `validation` |
| A book that is not open, or any unexpected exception | `internal` |

`details` never hold paths, file content or exception messages (`SafeDetails`).

## Known limits

Raw HTML blocks, code blocks and link definitions in Markdown are never translated. The Markdown structure check works
per segment, so a construct that spans two segments is not caught. The kept list: [known limits](../known-limits.md).

## See also

- [Overview](overview.md), [UI](ui.md), [Decisions](decisions.md)
- [Testing](../development/testing.md) for the golden and corpus tests
- [Corpus verification](../evaluation/corpus-verification.md)
