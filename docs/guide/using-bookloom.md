# Using BookLoom

*A walk through the window, screen by screen, from an empty Projects list to an exported book. For people who use
the app, and for the owner checking what each screen does and why.*

BookLoom translates a whole book with an AI model. It reads EPUB, FB2 (`.fb2` and `.fb2.zip`), Markdown and plain
text (TXT). The translated book keeps the structure of the original: chapters, headings, lists, footnotes, links,
images and embedded fonts. Your original file is never changed; the translation is written to a new file.

The window has a column on the left with the steps: **Projects**, **Import book**, **Book Brief**, **Names & style**,
**Translating**, **Export**, and **Settings** below them. A step unlocks once it makes sense: the steps after Import
need an open book, and Translating needs the languages chosen in the Book Brief.

You can go through every step by hand, or press one button and let BookLoom do the rest. Both paths are described
below.

## Projects

![The Projects screen on first launch, with the four steps and the AI model line](../screens/01-projects-empty.png)

A **project** is one translation of one book. A book can have several projects: into other languages, or into the
same language with another AI model. Progress is saved as you go.

On the very first launch the list is empty. The screen then shows four short steps (choose a book, check the
languages, let it translate, save the book) and a line about the AI model. BookLoom looks once for an AI program on
this computer (Ollama or LM Studio). If it finds one, the line reads like "AI model: Ollama · gemma4:e4b — ready ✓".
If the program has several models, a dialog asks **Which model should BookLoom use?**; **Not now** leaves the choice
for later. If nothing answers, **Try again** looks once more. **Change...** and **I use another program...** open
Settings.

The line also suggests a model that fits this computer's memory, with the command to download it. BookLoom shows the
command as text only; it never runs it.

Once there are projects, they are grouped by book. Each book row has **＋ Translate into another language**, which
makes a new project from the stored copy of the book without importing it again. Each project row shows its
languages, status (Not started, Translating, Paused, Stopped, Finished, Exported, Stopped by an error) and progress.
**Open** or **Continue** opens a project where you left it; nothing starts by itself. The **⋯** menu holds
**Rename...**, **Show book file** and **Remove project...**. Removing a project deletes only its saved work; the book
file, exported files and the book's other projects stay.

The search box and the filters **All**, **In progress** and **Finished** narrow the list.

## Import book

![The Import screen with a book dropped and the About this book fold open](../screens/02-import.png)

Drag a book onto the screen, or press **Browse files...**. BookLoom reads it on this computer and gives a verdict,
for example: "BookLoom can translate this book: 24 chapters, about 81,000 words. Your file is never changed."

A new book always becomes a new project. If another project is open, it stays in Projects, saved, and nothing asks
first. If its translation is running, BookLoom stops it first and shows "Stopping the run..." until it has stopped;
you can continue it later from Projects. A paused or finished translation is left as it is. To delete a translation,
use **Remove project...** on Projects.

Other verdicts you may meet:

| Verdict | What it means |
|---|---|
| Already in projects | This book is already stored; **Show them** opens its projects |
| Locked by the shop it came from | The file is protected (DRM) and cannot be read |
| Could not be read | The file is damaged; **Details** shows why |
| Not a format BookLoom reads | Only EPUB, FB2, Markdown and plain text are read |
| The file names two languages | Its details and its chapters disagree; check "Translate from" in the Book Brief |

**About this book** opens a fold with the file, format, title, author and language, the chapter tree and every
segment as BookLoom split it. A **segment** is one paragraph, heading, caption or similar piece of text. The fold
also shows a **round-trip check**: BookLoom writes the book back untranslated and compares it with the original, so
you see before translating whether BookLoom can save a copy of the book.

Then choose one of two buttons:

- **Continue to Book Brief** goes through the steps by hand.
- **Translate automatically** does everything by itself. If the book has no target language yet, a dialog asks
  **Translate into which language?**, and the translation starts as soon as you choose one. BookLoom fills in the
  brief, prepares the names, translates and proofreads. You can review everything afterwards.

**Cancel** forgets the book that was just opened.

## Book Brief

![The Book Brief with the languages, the translation choices and the tone filled in from the book](../screens/03-book-brief.png)

The brief tells the model what kind of book this is. Most fields are filled from the file; you mainly review them.

- **Languages.** *Translate from* is read from the file. If the file does not say, *Find out from the text* lets the
  model name the language from a sample. *Translate into* is required. A language whose rules BookLoom has not tested
  yet is marked "Untested language"; it still works, with general advice only.
- **Project name.** Automatic by default ("book title · from → into"). **Rename...** gives it a name of your own.
- **✦ Fill in from the book.** The model reads a few passages spread through the book and suggests genre, register,
  narrative voice, audience and narrator. A field is filled only when most passages agree, and each suggestion shows a
  quote from the book. Nothing is written until you press **Apply to the brief**.
- **Tone & style.** Genre, register (Formal, Neutral, Casual), notes on voice or era, who reads it, and who tells the
  story. For a story told as "I", you can set the narrator's gender. Languages such as Ukrainian show it in past-tense
  verbs ("я пішов" or "я пішла"), so BookLoom checks the narrator's own words against it.
- **How to translate.** Names of people and places (translate, spell in the target alphabet, or keep as written),
  text in other languages, footnotes, units, and a slider from "close to the original" to "natural".
- **Also translate.** Table of contents and chapter titles, picture descriptions, and the book's title and author are
  on by default. Copyright and edition notes are off.
- **Quality and speed.** Fast, Balanced or Max quality, with an estimate of the time for this book on this computer.
  [How translation works](how-translation-works.md#quality-levels) explains each level.

While a translation runs, the brief is read-only. Pause to edit it; the change applies to segments not translated
yet. Once BookLoom has processed a segment, the project's languages stay fixed.

## Names & style

![The Names & style table after Prepare names automatically, with the suggested translations](../screens/04-names-and-style.png)

This step is optional. If you skip it, BookLoom prepares the names when the translation starts.

The **glossary** is a table of names and terms with their translation. It keeps a name the same all through the book:
if "Mara Venn" becomes "Мара Венн" in chapter 1, it stays so in chapter 30. Each row has a kind (character, place,
term, title...), its other forms in the book, a translation, a state and a gender.

| State | Meaning |
|---|---|
| suggested | The model's hint, used only as a hint while translating |
| pinned | Accepted; the name may take any grammatical form ("Мари", "Марою") |
| locked | This exact text everywhere |

The buttons above the table:

- **Prepare names automatically** does it all in one pass: finds the names, reads each in context and suggests a
  translation. Nothing changes until the pass finishes, and the results list lets you undo each change or all of
  them.
- **Scan**, **Review** and **Translate** do the same work in separate steps.
- **Accept all** checks every suggested translation against the target language's rules and accepts those that
  pass. **Confirm suggested genders** accepts every gender the model marked as "likely".
- **+ Add**, **Import...** and **Export...** (a CSV file, handy for the next book of a series).

**Start translation** starts the run and opens Translating. If some rows have no translation, a dialog asks first:
**Review names** stays here, **Start anyway** lets the model choose those spellings while translating.

## Translating

![The Translating screen while a run is under way](../screens/05-translating.png)

This screen shows the run. Before the start it lists the book, the model, the review mode, the quality and how many
segments wait. **Start translation** begins.

While it runs you see the stage (Prepare, Translate, Proofread), a progress bar, the time left, the speed of the
model and counts: translated, fixed automatically, to review, kept as is, worth a second look. The **Live** view
shows each segment beside its translation; **Detailed** adds what was sent to the model and what came back. Before the
first paragraph is sent, the Prepare stage asks the model for the Book Brief and the names: the Live view then lists
**Fill in the Book Brief** and **Prepare the names**, each with its requests so far, the names steps (such as **Check
which candidates are names**) under them, and what the model is asked now. Calls are numbered once across the whole
run. The **Activity log** records every decision.

If Proofread has not read every window when a run stops or ends, the Live line says how many it did read, for example
"Proofread has read 22 of 24 windows; Continue translation reads the other 2 windows." The Stopped title and the
banner of a reopened project say the same, and the Export screen gives the same count in its warning.

- **Pause** cancels the request in flight and waits. That request is sent again on **Resume**; nothing decided is
  lost.
- **Stop** ends the run for now, after a question. Finished segments are saved; **Continue translation** picks up
  at the first segment not done, also after a restart.
- If the AI program stops answering, the run waits and tries again by itself. After 12 hours without an answer it
  stops trying and waits for you (**Try again now**, **Skip this segment**, or **Choose another model...**).

By default BookLoom keeps the computer awake while it translates. A closed laptop lid still puts it to sleep; the run
goes on after it wakes.

![The Translating screen when the run has finished](../screens/06-finished.png)

When the run ends, the banner says what happened, for example "Translation finished. 12 segments need your review.
You can export now and review later."

### The review desk

![The review desk with a flagged segment, its findings and the edit area](../screens/07-review-desk.png)

A **flagged** segment is one the checks could not clear. **Review (12)** opens the review desk. It can also open by
itself when a run ends (a setting in Automation).

The list on the left has filters: **To review**, **Worth a second look**, **Changed by proofread**, **Waiting on a
gender** and **All segments**. For the chosen segment the desk shows the source, the translation and three tabs:
**What may be wrong** (for example "a name may not match the glossary"), **What the model saw**, and **Suggestion**.

- **✓ Accept & next** keeps the model's translation.
- Edit the text and press **✓ Save my edit & next** to keep yours. Leave the small formatting labels in the text;
  they keep features such as italics and links. Spaces stand in for no-break spaces between them, and a reply the
  checks refused can be saved as it is — a reference list or a web address that rightly stays in the source language.
- **More ▾** holds **Leave for later**, **Try again**, **Try again with a note...** (for example "Keep it more
  formal."), **Undo my edit** and **Undo proofread**.

The desk is read-only while the run translates; **Pause** makes it editable.

## Export

![The Export screen with the file name, side files and the title card](../screens/08-export.png)

Export writes the translated book in its original format. Pause or stop a running translation before exporting. You
can save the book before translation is complete: segments still untranslated are written in the source language, and
the screen says how many.

- **Save as** and **Change...** choose the file. **✦ Suggest a name** asks the model for a file name built from the
  translated title and author.
- **Title and author** shows the translated title and author; edit them here and the same text is written into the
  book's details, the table of contents and the title page.
- **Names and dialogue in the book** counts how each name was written ("written two ways") and how speech is marked.
  A name opens Names & style.
- **Also save:** the glossary as CSV, a bilingual HTML page (original and translation side by side), and a quality
  report of what needed review.
- **⬇ Export book** writes the file, opens it again and checks the number of passages and the formatting inside them.
  If the file exists, BookLoom asks before replacing it. Exporting makes no call to the AI model.
- After the export, a Proofread line says how many segments were re-read and how many wait for you, split as the review
  desk splits them: "Proofread: 38 segments re-read, 5 to review, 13 worth a second look". A group with no segments is
  left out.
- When a gender became known after some passages were translated — one you gave, or the narrator's gender BookLoom
  counted in the finished translation — and the Proofread stage has not read those passages yet, a warning says how
  many wait, for example "7 segments wait on a fact learned after they were translated (the narrator's gender).
  Continue on Translating to apply it." A passage the Proofread stage already read but could not fix is on the review
  desk under Worth a second look instead. The export warning about a character's gender counts only characters whose
  gender you still have to set or confirm in Names & style.

When it is done, **Open book**, **Open folder** and **Copy path** are offered.

## Settings

![Settings, Providers tab](../screens/09-settings-providers.png)

![Settings, Models tab](../screens/10-settings-models.png)

![Settings, Automation tab](../screens/11-settings-automation.png)

Settings has six tabs: Providers, Models, Generation, Automation, Appearance, Storage & logs. Every setting is
described in [Settings](settings.md).

![The window in the dark theme](../screens/12-dark-theme.png)

## Other dialogs you may meet

| Dialog | When it appears |
|---|---|
| This book already has a ... translation | You choose languages another project of this book already uses; open it, or name a second one |
| AI model not answering | You continue a project and its model does not answer |
| A different model is chosen | You continue a project with another model than it started with |
| Use ... for the rest of this book? | You switch provider while a book is half translated |
| Find the book | The book file has moved or changed since import; only the same content is accepted |
| Quit BookLoom? / Quit without exporting? | You close the window while work runs, or before exporting |

## See also

- [How translation works](how-translation-works.md)
- [Settings](settings.md)
- [Known limits](../known-limits.md)
