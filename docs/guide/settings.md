# Settings

*Every setting on the six Settings tabs: its label as the window shows it, its default, what it changes, and an
example. For people who use the app, and for the owner recalling why each default is what it is.*

Settings opens from the left column. The tabs are **Providers**, **Models**, **Generation**, **Automation**,
**Appearance** and **Storage & logs**. Choices on Automation and Appearance are stored the moment you make them. The
Providers and Models forms have a **Save** button; leaving with unsaved changes asks first.

## Providers

A **provider** is the program or server that runs the AI model: Ollama or LM Studio on this computer, or any server
that speaks the OpenAI-compatible protocol. The list shows each provider; the one marked **current** is used for new
translations. **+ New provider** opens an empty form. Nothing is stored until **Save**.

At the top of a provider's form is a summary line, for example "Your AI model: Ollama · gemma4:e4b — ready ✓", with
**Test** and **Change model**. The fields sit under **Connection details**.

| Field | Default | What it does |
|---|---|---|
| Name | empty, required | The name in the list; two providers cannot share one |
| Kind | as chosen | **Ollama** (its own protocol) or **OpenAI-compatible** (LM Studio and most servers) |
| Sign-in | None | **None**, **Bearer token** (`Authorization: Bearer <key>`) or **API-key header** (a header you name, `X-Api-Key` to start with) |
| Key variable | empty | The **name** of an environment variable that holds the key, such as `OPENROUTER_API_KEY` |
| Address | `http://localhost:11434` for Ollama, `http://localhost:1234/v1` for OpenAI-compatible | Where the program listens; must start with `http://` or `https://` |
| Models endpoint (override) | empty | Only for a server that lists its models at an unusual path |
| Inference endpoint (override) | empty | Only for a server that answers at an unusual path; not used for Ollama |
| Connect timeout, seconds | 10 | How long to wait for the program to accept a connection |
| Request timeout (at least), seconds | 180 | The shortest wait for an answer; at most 3600. Slow calls get more time automatically |
| Model | empty | The model used for translation; pick from the list or type its name. **↻ Refresh** reads the list again |
| Use custom models | off | Adds model names the program does not list |
| Use custom headers | off | Adds your own headers to every request, for a gateway or proxy |

**The key is never stored.** Only the variable's name is saved, and the key is read from the environment when a
request is sent. The field shows **set** or **not set** beside the name. If you type something that looks like a key
instead of a name, the form refuses it. A custom header that carries a key must be written as `${env:NAME}`. An app
started from the Dock or the Start menu does not see variables set in a shell profile; the form says how to set one
for your user account, and [Provider keys](../development/provider-keys.md) has the details.

Under the model the form shows what BookLoom knows about it: what it understood the name to be, the languages its
maker declares, a quality note on a compressed version ("Very close to full quality" down to "too compressed for
translation"), and BookLoom's verdict (recommended, usable, experimental...). A model running on the provider's own
servers is marked **cloud**. If the model is not installed yet, the form shows the command to download it; BookLoom
does not run it.

**Server engine.** On Save, Test or Detect again, BookLoom asks the server which program it is: Ollama, LM Studio,
llama-server, OpenRouter, Unsloth, or a generic OpenAI-compatible server. It shapes its requests for that program.
**Detect again** asks once more and never reaches the model, so it also works during a translation. **Treat this
server as...** names the program yourself when detection is wrong, for example behind a proxy; detection never
overwrites that choice. When an OpenAI-compatible address turns out to be Ollama, the form offers Ollama's own
connection. With it you can set how much text the model can read and how varied its wording can be (see Models).

**Checks.** They use the values in the form, saved or not, and change nothing.

| Button | What it checks |
|---|---|
| Test connection | The server answers at the address. No book text is sent |
| Test models | The server lists its models, and the chosen one is in the list |
| Test inference | One short request to the chosen model, timed. Needs a model |
| Test advanced features | A few short calls with invented text. Tests whether the server follows a requested reply format, turns thinking off, accepts word-choice settings (`top_k`, `min_p`), and limits reply length. A translation then sends only what works. Cannot run during a translation |

**Test with details** opens a window with the request as sent and the reply as it arrives, with time and speed.
**Copy as curl** copies the request with the key replaced by `••••`.

**Use this one** makes the provider current. If a book is half translated with another model, a dialog asks whether
to switch, because one model keeps the style of a book even. **Delete...** removes the provider and its model
settings after a question; the program itself is not touched.

The tab always states the privacy rule: your book stays private when you use a local model. With a provider outside
this computer, the text you translate is sent to that provider's host.

## Models

Each model keeps its own settings. All are optional: left alone, BookLoom picks the value per task. The tab edits the
current model only; **Open Providers** appears when none is chosen. It first shows what the program reported, for
example "it can read 32,768 tokens at once". A **token** is a piece of a word; a page of text is roughly 500 tokens.

| Setting | Default | Choices and effect |
|---|---|---|
| Temperature | Let BookLoom choose | How varied the wording is. **Let BookLoom choose** uses 0.0 for checks and 0.1–0.2 for translating. **My value** sends one value, 0.00 to 2.00, on every request. **Don't send** leaves it out, for models that refuse it |
| Thinking | Recommended (off) | Whether the model reasons before it answers. **Recommended (off)** is fastest. **Allow on proofreading and names** lets those two think. **Always** thinks on every call: slowest. The line above says what the model supports, for example "This model can turn thinking on and off" |
| Sampling | Profile default | **Profile default** sends BookLoom's temperature per kind of call and neutral values where a server's own defaults are not neutral. **Custom** lets you type temperature, `top_k`, `top_p` and `min_p`; an empty field keeps the profile's value |
| Use context window | off | How many tokens one request may hold, 512 to 1,048,576. Filled in from what the program loaded. Larger is slower and uses more memory. For Ollama it is sent as `num_ctx`. LM Studio and llama-server set the window when they load the model, so it is changed there |
| Limit answer length | off | Caps the tokens of one answer. Off is recommended: each request is limited by its expected length. Cannot exceed the context window |
| Advanced › Field that carries the answer length | `max_tokens` | `max_tokens` (older servers) or `max_completion_tokens` (standard). Not used for Ollama. A server that refuses `max_tokens` gets `max_completion_tokens` automatically |

**Settings this model refused.** When a model answers with an error to a setting, BookLoom stops sending it, repeats
the request once without it, and lists it here with the date and what it does instead. Example: "Refused on Dec 3.
BookLoom stopped sending it and repeated the request without it." **Try again now** forgets the refusal, so the next
request carries the setting again.

## Generation

This tab is read-only. It shows what the quality choice of each book changes. The quality itself is chosen per book
in the Book Brief.

| | Fast | Balanced | Max quality |
|---|---|---|---|
| Fixing calls | none, marks for review (lost formatting marks retried once) | one repair per piece | one repair per piece |
| Proofread | marks for review, no model calls | marked and doubtful windows | marked and doubtful windows, then Max also rereads eligible story passages in small groups |
| Extra model calls | none | about one call per marked passage | the same, plus one call per few story paragraphs |

The time limits are fixed:

| Limit | Value |
|---|---|
| Names, brief, file name | 120 s (longer for a model that always thinks) |
| Other calls | Half a second per expected token, up to 10 minutes. The provider's request timeout is used if it is longer |
| Silence while streaming | For Ollama, stop waiting after 60 s without new text, or sooner if the provider's request timeout is shorter |
| Tries | up to 3; a slow answer is asked again once, shorter |

## Automation

| Setting | Default | What it changes |
|---|---|---|
| When to stop and ask you | Never — translate unattended | **Never** translates the whole book and leaves review for the end. **When something needs review** pauses at each segment that needs a look. **After every segment** pauses after each one. This setting applies when you start the next translation |
| Default quality for new books | By the AI model | **By the AI model** picks Fast on a small model and Balanced otherwise, when the translation starts. Or Fast, Balanced, Max quality. A book takes this when first opened; then it keeps its own in the Book Brief |
| Open the review desk when a translation finishes with segments to review | on | Shows the segments to review as soon as a run ends |
| Keep the computer awake while translating | on | Asks the system not to sleep while BookLoom waits on the model. A closed lid still sleeps |
| Reopen the last project when BookLoom starts | on | Off opens Projects at launch. A run that was going waits paused until you continue |

A "small" model is one under 14 billion parameters, or one BookLoom does not recognise. On a small model, a proofread
costs a large share of the run for very little changed text, which is why it starts at Fast.

The review mode can also be set for one launch with the environment variable `BOOKLOOM_REVIEW_MODE` (`unattended`,
`assisted` or `manual`). The tab then says that the variable decides, and keeps your choice for other launches.

## Appearance

| Setting | Default | What it changes |
|---|---|---|
| Theme | Match the computer | Light, Dark, or follow the operating system's colour scheme. Applies at once |
| Language of the app | Match the computer | English or Українська. Applies after a restart; **Restart now** closes and reopens BookLoom |
| Show technical details | off | Opens every progress view in Detailed and shows request figures, tokens and technical names. For people who tune models |

## Storage & logs

**Your projects** shows where they are saved, their size and project count, and that saving happens as it goes:
after every group of segments.

| Item | What it does |
|---|---|
| Open data folder | Opens the folder that holds `bookloom.db` |
| Make a backup... | Writes a copy of all projects and settings to a file you choose. No key is in it |
| Delete all data... | Deletes all projects, translations, glossaries, providers and settings, then restarts BookLoom as on first launch. Asks first and offers a backup. Book files, exported files and logs are not touched |

The data folder is `~/Library/Application Support/BookLoom` on macOS, `%LOCALAPPDATA%\BookLoom` on Windows and
`~/.local/share/bookloom` on Linux.

**Logs** shows the log folder and how many launches are kept: the last 10. Each launch writes one small run log with
the main events and errors, never book text.

**Detailed diagnostic log** — default off in an installed app. On, it writes every step, including book text, to
`bookloom-trace.log`. It applies after a restart and stays on this computer unless you send it. About › **Save
diagnostic bundle...** puts the logs in one ZIP file for a problem report; nothing is sent anywhere.

## Environment variables

| Variable | Effect |
|---|---|
| `BOOKLOOM_DATA_DIR` | An absolute folder used for data instead of the usual one; logs go in its `logs` subfolder |
| `BOOKLOOM_LOG_LEVEL` | `TRACE`, `DEBUG`, `INFO`, `WARN` or `ERROR`. Default `INFO` in an installed app. An unknown value falls back to the default |
| `BOOKLOOM_TRACE_FILE` | `1`/`true`/`yes`/`on` or `0`/`false`/`no`/`off`: turns the detailed log on or off for this launch, over the Settings switch |
| `BOOKLOOM_REVIEW_MODE` | `unattended`, `assisted` or `manual` for this launch |
| `BOOKLOOM_REDUCE_MOTION` | `1` turns off the window's short animations; otherwise the system setting decides |

## See also

- [Using BookLoom](using-bookloom.md)
- [How translation works](how-translation-works.md)
- [LLM providers](../pipeline/llm-providers.md) — how a request reaches a model, for developers
