# Hand run — `finish-app-for-release`, task 12.3

The window walked by hand on real books, from an empty data folder, the way a person would: drop a book, press
`Translate automatically`, export. Screenshots and logs are under `.temporary_context/hand-run/` (git-ignored; they
hold book text).

## Setup shared by every run

- **App:** the packaged macOS app (`./gradlew :app:collectDist && scripts/package-macos.sh`), copied out of `build/`
  and started as `BOOKLOOM_DATA_DIR=<empty folder> BookLoom.app/Contents/MacOS/BookLoom`. The task names
  `./gradlew :app:run`; computer use cannot reach that window (a bare `java` process), and the packaged app runs the
  same code.
- **Model:** the app suggests `gemma4:26b`; this Mac has it installed as `gemma4:26b-mlx` (the same model in the
  app's model table). Chosen once in the first-launch model dialog, which is the Settings › Providers choice offered
  at first start.
- **Quality:** left "By the AI model"; every run chose `Balanced`.
- **Books:** two short public-domain English novels from the local test collection (EPUB 3.0). Book names are kept out
  of the repository.
- **Click limit (owner decision 2026-12-11):** at most 5 clicks — drop, Translate automatically, Continue to Export,
  Export book, Save — or 6 when the review desk opens by itself at the end and is closed; plus the target-language
  choice in the first run only. In practice Export book writes the file at once to the shown path (no Save window),
  so the count below has no Save click.

## Run 0 — English interface, build before the Prepare-display fix (not counted)

- **Book:** EPUB 3.0, 298 KB, 14 chapters, about 28,900 words, 452 segments.
- **What it found:** while the run prepared the book, the Translating screen said "Now translating." and "No model
  call yet" although the model was answering, and showed no brief step or names step (condition (d) missed). The
  call numbers also restarted in each step, so the screen dropped calls. Fixed in `42d44cb2` (and wording in
  `cc67bf2b`); the run was then repeated from a new empty data folder as run 1.
- **Other figures:** finished in 57 min 27 s (216 model calls), 448 accepted, 4 flagged. The review desk opened by
  itself at the end, and the Finished screen offers Continue to Export, so the original limit of 4 clicks could not
  be met; the owner kept the app's behaviour and moved the limit (see Setup).

## Run 1a — English interface, build before the title and Proofread-wording fixes (not counted)

- **Book:** EPUB 3.0, 298 KB, 14 chapters, about 28,900 words, 452 segments (423 in the body, 29 other texts).
- **Model and quality:** `gemma4:26b-mlx`, `Balanced` (chosen by the run), unattended.
- **Clicks from the drop to the saved book: 5, plus the language choice.**
  1. Drop the book on the Import screen (08:52).
  2. `Translate automatically`.
  - The one question: "Translate into which language?" — Ukrainian, `Start translation`.
  3. `Close` on the review desk, which opened by itself at the end (5 segments to review).
  4. `Continue to Export`.
  5. `Export book` — written and re-opened at once; no Save window.
- **Questions asked:** only the target language.
- **Screens opened:** Import, Translating, Export; and the review desk, which opened by itself.
- **Prepare shown on Translating (condition (d)):** "Preparing the book: the brief and the names come before the first
  paragraph.", then "Fill in the Book Brief ✓ 6 requests" and "Prepare the names" with its six steps, "Check which
  candidates are names · 2 requests so far" among them, before the first paragraph
  (`shots/run1-prepare-brief.png`, `shots/run1-prepare-names.png`).
- **Wall time:** the run took 54 min 24 s (223 model calls, about 32 tokens a second). The export came at 09:53,
  because the screen was locked when the run ended.
- **Outcome:** Finished, title "Finished in 54 min 24 s" (no "not translated"): 434 translated, 12 fixed
  automatically, 5 to review, 0 kept as is, 21 worth a second look (Review (26)).
- **Paragraphs left in the source language: 0** — the export report says "Pending, written in the source language: 0"
  and "Source language: 0"; the Export screen showed no warning; a count of the exported book's 345 paragraphs
  found none written mostly in Latin letters.
- **Defects seen:** the translated title in the book's details read «Назва: …» (the model added a "Title:" label);
  the Translating screen said Proofread "continues at window 4 of 24" while Export said it "has read 22 of 24
  windows". Fixed in `c12085ec` (title label), `35d6870d`, `1fb110be` and `0a451b93` (Proofread wording). The stored shape changed with `1fb110be`, so the run was repeated from a new empty data folder.

## Run 1b — English interface, build `0a451b93` + `28122abb` (not counted)

- **What it found:** the run ended "Finished · 1 not translated": one paragraph of 3,755 characters (over the
  1,000-token budget, so drafted in pieces) had no translation at all. One piece got a reply that was not JSON twice
  (draft and re-ask), and the whole paragraph was flagged with no text, throwing away the pieces that had translated.
  Condition (e) missed. Fixed in `6a0a2740` (a piece with no usable reply is cut in two at its sentence ends and
  asked again); the gate was run again (`BUILD SUCCESSFUL in 19m 5s`, 35,153 tests, 0 failed, 6 skipped) and the run
  repeated from a new empty data folder.
- **Other figures:** 59 min 53 s, 447 accepted, 5 flagged. The title was «Дивна історія доктора Джекілла та пана
  Хайда», with no label: the title fix held.

## Run 1 — English interface (counted)

- **Build:** `6a0a2740`, data folder empty at start.
- **Book:** EPUB 3.0, 298 KB, 14 chapters, about 28,900 words, 452 segments (423 in the body, 29 other texts).
- **Model and quality:** `gemma4:26b-mlx`, `Balanced` (chosen by the run), unattended.
- **Clicks from the drop to the saved book: 5, plus the language choice.**
  1. Drop the book on the Import screen (15:58).
  2. `Translate automatically`.
  - The one question: "Translate into which language?" — Ukrainian, `Start translation`.
  3. `Continue to Export`.
  4. `Close` on the review desk, which opened by itself at the end (3 segments to review).
  5. `Export book` — written and re-opened at once; no Save window.
- **Questions asked:** only the target language.
- **Screens opened:** Import, Translating, Export; and the review desk, which opened by itself.
- **Prepare shown on Translating (condition (d)):** the brief step, then the names step with its six steps, "Check
  which candidates are names" among them, before the first paragraph (`shots/run1-prepare-brief.png`,
  `shots/run1-prepare-names.png`).
- **Wall time:** 58 min 4 s (227 model calls, about 32 tokens a second).
- **Outcome:** Finished with every segment translated: 449 accepted, 3 flagged (written with the machine translation
  and listed for review). Translated title «Дивна історія доктора Джекілла та пана Хайда».
- **Paragraphs left in the source language: 0** — the export report says "Pending, written in the source language: 0"
  and "Source language: 0"; no untranslated-text warning on Export; a count of the exported book's 345 paragraphs
  found none written mostly in Latin letters (`shots/run1-export-done.png`).
- **Seen on Export:** the note "Proofread has read 27 of 28 windows — Continue on Translating to read the rest, or
  export as it is." One Proofread window got no readable reply and was left unread; that is reported honestly, and it
  is not text left untranslated. The count disagreed with the log (`read=33 unread=1` of 34 windows): a defect, fixed
  in `ff66ace9` (a window a kept rewrite answered now still counts as read).

## Run 2a — Ukrainian interface, build `ff66ace9` (not counted)

- **Setup:** Settings › Appearance › Мова застосунку › Українська, then the app was closed and started again with the
  same data folder (the app's own "Restart now" was not used, so the folder setting could not be lost).
- **What it found:** after Проєкти › "+ Новий переклад" and the drop of the second book, the app asked "Відкрити іншу
  книгу?" (Open as a new project / Replace and delete this translation / Cancel), because the first project was still
  open. Condition (c) missed. Owner decision 2026-12-11: a new book always becomes a new project, never asked; fixed
  in `0f28325b` (the dialog and its replace path are gone). The owner also saw that dialog's button row drawn wider
  than the dialog in Ukrainian; it went with the dialog.

## Run 2b — Ukrainian interface, build `2a8df73a` (not counted)

- **What it found:** the drop opened the book as a new project with no question and the remembered target
  (EN → UK), but the Translating screen showed only the names step: the run skipped the Book Brief with "the brief
  was filled before Start", though genre, era and audience were empty. The second book is told in the first person;
  the import preselected "First person" through the same setter a person's own choice uses, and the run took that as
  a brief the person had filled. Condition (d) missed. The run was stopped at 0 %; fixed in `08c7f7d6` (a narrator
  preselected from the narration is marked "likely" and does not count as filled). Gate after it:
  `BUILD SUCCESSFUL in 17m 58s`, 35,036 tests, 0 failed, 6 skipped. The half-started project was removed in Projects
  before run 2 (setup, not counted).

## Run 2 — Ukrainian interface (counted)

- **Build:** `08c7f7d6`, the same data folder as run 1 (the half-started project of run 2b removed in Projects first).
- **Book:** EPUB 3.0, 475 KB, 33 chapters, about 78,400 words, 973 segments (906 in the body); told in the first
  person.
- **Model and quality:** `gemma4:26b-mlx`, `Balanced` (chosen by the run), unattended; target language EN → UK
  remembered, not asked.
- **Clicks from the drop to the saved book: 5.**
  1. Drop the book on the Import screen (Проєкти › "+ Новий переклад" first, 19:46).
  2. `Перекласти автоматично`.
  3. `Закрити` on the review desk, which opened by itself at the end (8 segments to review).
  4. `Перейти до експорту`.
  5. `Експортувати книгу` — written and re-opened at once; no Save window.
- **Questions asked:** none.
- **Screens opened:** Import, Translating, Export; and the review desk, which opened by itself. Its buttons fit in
  Ukrainian.
- **Prepare shown on Translating (condition (d)):** "Заповнити опис книги" first, then "Підготувати імена" with its
  six steps, "Перевірити, які кандидати є іменами" among them, before the first paragraph
  (`shots/run2-prepare-brief.png`, `shots/run2-prepare-names.png`). The brief was filled by the model (genre, era,
  audience).
- **Wall time:** 2 h 14 min 6 s (438 model calls, about 32 tokens a second).
- **Outcome:** "Завершено за 2 год 14 хв", no "not translated": 965 accepted, 8 flagged (written with the machine
  translation and listed for review). Translated title «Франкенштейн; або, сучасний Прометей».
- **Paragraphs left in the source language: 0** — the export report says "Pending, written in the source language: 0"
  and "Source language: 0"; no untranslated-text warning on Export; a count of the exported book's 766 paragraphs
  found none written mostly in Latin letters (`shots/run2-export-done.png`).
- **Seen on Export:** "Вичитка прочитала 58 з 63 вікон" (five Proofread windows with no readable reply, reported
  honestly), and gender notices that disagree and are partly wrong: the screen says 12 segments wait on "a fact you
  have already given (рід narrator)" though nothing was given and the raw word "narrator" shows; the export dialog says
  25 wait on a character's gender ("Arabian ×13"); the report says 42 and 13. A defect; see the commit after this
  entry.
