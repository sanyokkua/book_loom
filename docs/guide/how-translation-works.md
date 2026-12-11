# How translation works

*What BookLoom does with a book between Start and the exported file, in plain words. For people who use the app and
want to know why it behaves as it does. Developers find the code-level version in
[Translation pipeline](../pipeline/translation-pipeline.md).*

## The book is split, not rewritten

When a book is opened, BookLoom splits it into **segments**: one paragraph, heading, list item, caption or footnote
each. Everything else — the chapter files, images, fonts, styles, links — is kept aside untouched. Only the text of
the segments is translated, and at export it is put back into the same places.

Formatting inside a paragraph, such as *italics* or a link, is replaced by small numbered markers before the text goes
to the model. The model sees `Mara ⟦g1⟧opened⟦g2⟧ the door.` and must return the markers in its answer. BookLoom then
turns them back into the original formatting. This is why a translated book keeps its look: the model never touches
the markup itself.

A segment with nothing to translate — only numbers, symbols or a single letter, such as "IV" or "* * *" — is copied as
it is, with no model call.

## The stages of a run

A run goes through three stages, and export is a separate step after it.

### 1. Prepare

BookLoom gets ready before it translates the first paragraph.

- **The brief.** If nobody filled in the Book Brief, the run asks the model for it: genre, register, narrator, who
  reads it. It reads a few passages spread through the book and keeps a value only when most passages agree. A brief
  you filled in is left alone; the "First person" BookLoom preselects from the book's narration (marked likely) does
  not count as filled in.
- **The names.** If you did not prepare the names on Names & style, the run does: it finds names that recur in the
  book, asks the model which are real names, and suggests a translation for each. "Mara Venn" might become "Мара
  Венн".

Both happen at most once per project. This is why **Translate automatically** needs no questions beyond the target
language: every step you skipped is done inside the run.

### 2. Translate

The model drafts the book in reading order, a few segments per request (a **batch**). A batch never crosses a chapter
boundary. Each request carries context, so the model does not translate a paragraph blind:

- the style from the brief (register, narrator, how to treat names);
- the **glossary**: the names in this part of the book with their agreed translation;
- nearby text, so a sentence that continues across paragraphs reads right;
- the **translation memory**: a paragraph already translated, such as a repeated epigraph, is reused, but only after
  it passes the same checks as a fresh draft.

Each answer then goes through code repairs (quotes, apostrophes, spacing in the target language's style) and the
checks described below. Balanced and Max ask for one correction when a check finds a problem serious enough to fix;
that call names every problem. Fast only asks for another draft when formatting marks are still missing. The
corrected text is kept only if it is no worse than the draft; otherwise the draft stays.

Progress is saved after every group of segments. A stop, a crash or a restart loses at most the group in flight.

### 3. Proofread

When the last chapter is drafted, BookLoom looks at the book as a whole.

First, with no model call: names the book agrees on are fixed in place, an old spelling of a name is replaced
everywhere, and dialogue gets one style (dashes or quotation marks, not both). Then BookLoom checks accepted passages
again if you have not already reviewed them, and the doubtful ones are listed.

Then, depending on the quality level, the model rereads **windows**: a few doubtful paragraphs with a neighbour on
each side. It answers with small edits ("replace *пішов* with *пішла*"), not a new translation. An edit is applied
only if the text it names occurs exactly once, and only if the checks find the result no worse.

### 4. Export

Export writes the book in its original format. BookLoom reopens the saved book and checks the number of passages and
the formatting inside them. It makes **no model call**. You can export an unfinished book after pausing or stopping
the run; segments not translated yet are written in the source language.

## Quality levels

You choose the level per book in the Book Brief.

| Level | Fixing calls | Proofread |
|---|---|---|
| **Fast** | none, except one re-draft when formatting marks were lost | no model calls; doubtful segments are marked for your review |
| **Balanced** | one repair per segment that fails a check | one call per window of marked and doubtful paragraphs |
| **Max quality** | as Balanced | as Balanced, then a second round over the story text |

Max is the slowest, because it rereads more of the book. The figures from the test books are in the
[evaluation](../evaluation/results-finish-release.md).

**By the AI model** is the default for new books. When the translation starts, BookLoom picks **Fast** for models with
fewer than 14 billion internal values (parameters, the numbers a model learned), or for models it does not recognise.
It picks **Balanced** for a larger one. On a small model the proofread costs about a quarter of the run and changes
about 1 % of the text, so it is not worth the wait.

## The checks every answer passes

The model's answer is checked by code before it is accepted. Some examples:

| Check | It catches |
|---|---|
| Markup check | a formatting marker lost, doubled or moved |
| Language and alphabet checks | part of the answer still in the source language, or letters of another alphabet ("Mара" with a Latin M) |
| Untranslated-text check | the source copied back instead of translated |
| Length and sentence checks | an answer much shorter than the source, or a sentence missing |
| Name checks | a glossary name written differently ("Мера" instead of "Мара"), or a locked name changed |
| Number check | "1854" in the source and "1845" in the answer |
| Quote and address checks | unbalanced quotation marks, or a character addressed as "ти" in one line and "ви" in the next |
| Gender check | a narrator or character whose verbs take the wrong gender |
| Refusal and leak checks | "I cannot translate this", or instructions from the request copied into the answer |

## Flagged segments and the review desk

A segment is **flagged** when the checks could not clear it, even after the repair. The run does not stop for it
(unless you chose a review mode that pauses). Near the end, BookLoom makes one more plain draft of each flagged
segment that still has no translation, so few paragraphs are left in the source language.

The **review desk** is where you deal with what the code could not decide. It lists:

- **To review** — flagged segments; each says what may be wrong.
- **Worth a second look** — accepted segments a later check still doubts. A segment you accept or edit leaves it:
  your decision is final.
- **Changed by proofread** — what the proofread rewrote, with an undo.
- **Waiting on a gender** — segments that name a character whose gender is still to be set in Names & style: the same
  segments the Export warning counts. The narrator's gender is the Book Brief's, so it is not listed here.

You accept, edit, or ask the model to try again, optionally with a note. Exporting does not wait for the desk:
a flagged segment is written with its machine translation if it has one, or in the source language if not.

## Where your text goes

BookLoom sends book text only to the provider you set in Settings. **Your book stays private when you use a local
model**, such as Ollama or LM Studio on this computer. With a provider outside this computer, including a cloud model
you select through a program installed here, the text you translate is sent to that provider's host; that is your
choice, and BookLoom does not ask for extra consent.

What BookLoom never does:

- It makes no network call except to the provider you set, and only when you or your run asks it to work.
- The one exception: on the very first launch, it asks the two usual local addresses (Ollama at
  `http://127.0.0.1:11434` and LM Studio at `http://127.0.0.1:1234/v1`) for their list of models, once, with no book
  text. **Try again** on Projects repeats it only when you press it.
- No update checks, no usage statistics, no crash reports sent anywhere.
- Opening, splitting and exporting a book need no network at all.
- Keys are never stored, only the name of the environment variable that holds them.

## See also

- [Using BookLoom](using-bookloom.md) — the screens
- [Settings](settings.md) — every setting
- [Translation pipeline](../pipeline/translation-pipeline.md) — the same stages in code, for developers
- [LLM providers](../pipeline/llm-providers.md) — how a request reaches a model
- [Quality checks](../pipeline/quality-gates.md) — the full list of checks
