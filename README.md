# BookLoom

*Download BookLoom, choose a translation model, or build the app from source.*

BookLoom is a desktop app that translates whole books. It reads EPUB, FB2, Markdown and TXT files.

The translation is done by a language model. It can run on your own computer, through Ollama or LM Studio. Any server
that speaks the OpenAI API also works. BookLoom preserves the book's layout and media: structure, images and fonts
stay as they were. It also updates the language and sorting information in EPUB files.

BookLoom is private when used with local models: the book stays on this computer. A cloud model receives the text
being translated, even when you select it through a program installed on this computer. If you choose a provider
outside this computer, the text being translated is sent to that provider's host. That is your own choice. Opening a
book never needs the network, and BookLoom has no account, no telemetry and no update check.

![The Translating screen shows progress, the current chapter and the translated text as it arrives.](docs/screens/05-translating.png)

## Download

Each release has five archives and a checksum file:

| System | Archive |
|---|---|
| macOS, Apple silicon | `BookLoom-<version>-macos-aarch64.tar.gz` |
| macOS, Intel | `BookLoom-<version>-macos-x86_64.tar.gz` |
| Windows, 64-bit | `BookLoom-<version>-windows-x86_64.zip` |
| Linux, 64-bit Intel or AMD | `BookLoom-<version>-linux-x86_64.tar.gz` |
| Linux, ARM | `BookLoom-<version>-linux-aarch64.tar.gz` |

Use `SHA256SUMS` to check that your downloaded file matches the release file. Put the download next to `SHA256SUMS`
and run:

```bash
shasum -a 256 -c SHA256SUMS --ignore-missing     # macOS and Linux
certutil -hashfile <file> SHA256                 # Windows: compare the printed value with the line in SHA256SUMS
```

### First start

The archives are not signed, so macOS and Windows warn you before the first start. Each archive unpacks to a folder
you can put anywhere.

- **macOS.** Unpack the archive and try to open `BookLoom.app`. When macOS refuses, open System Settings, then
  Privacy & Security. In the Security section choose **Open Anyway** (it is offered for about an hour) and enter
  your password. Or remove the download flag in Terminal, then open the app again:
  `xattr -dr com.apple.quarantine BookLoom.app`
- **Windows.** Unzip the archive and run `BookLoom\BookLoom.exe`. When SmartScreen shows "Windows protected your
  PC", choose **More info**, then **Run anyway**.
- **Linux.** Unpack the archive and run `BookLoom/bin/BookLoom`. The icon for a launcher of your own is
  `BookLoom/lib/BookLoom.png`.

## Screens

| Import | Book Brief |
|---|---|
| ![Import: a book is opened and its title, author and chapters are shown.](docs/screens/02-import.png) | ![Book Brief: the languages, the tone and how names are treated.](docs/screens/03-book-brief.png) |
| **Review desk** | **Export** |
| ![Review desk: the segments that still need a person, each with the source and the translation side by side.](docs/screens/07-review-desk.png) | ![Export: the finished book is written in the format it came in.](docs/screens/08-export.png) |

![The same app in the dark theme.](docs/screens/12-dark-theme.png)

The screens show invented sample books.

## Choosing a model

A larger model can translate better. Results depend on the model and the languages. BookLoom reads how much
memory the computer has and shows advice under the model field. It reads the memory locally, with no network call.
The advice says:

> This computer has 16 GB. Choose the largest model it can run: a larger model translates better, and which one
> is best depends on the languages. A suggestion that fits: gemma4:e4b (`ollama pull gemma4:e4b`). gemma4:26b did
> well for Ukrainian and needs 24 GB.

From 24 GB on, the suggestion is `gemma4:26b`, fetched with `ollama pull gemma4:26b-a4b`. The line is shown only for
Ollama. BookLoom shows the pull command as text and never runs it. Copy it into a terminal yourself. The names are
suggestions, not requirements: any model your server offers can be chosen.

## Provider keys

A key is never stored by BookLoom. A provider that needs one (LM Studio with a key, OpenAI, a company gateway) takes
only a name, never the key itself. In Settings, Providers, the field is called "Key variable". In **Key variable**,
enter a name such as `LMS_KEY`. BookLoom uses that name to look up the key in your computer's settings (an
environment variable) each time it makes a call.

Type the bare name, for example `LMS_KEY`, not `$LMS_KEY`. An app opened from the Dock, the Start menu or a file
manager does not see `export` lines in a shell profile, so set the variable for your user account:

```bash
launchctl setenv LMS_KEY <key>     # macOS, until you log out
setx LMS_KEY <key>                 # Windows, for your user account
```

On Linux, put `LMS_KEY=<key>` in `~/.config/environment.d/50-bookloom.conf`. BookLoom sees a new value within two
seconds, so no restart is needed. The form shows the variable as "set" once BookLoom can read it. To keep the macOS
value after a reboot, see [provider keys](docs/development/provider-keys.md).

## Build from source

You need JDK 25. It is not downloaded for you. Gradle comes from the committed wrapper, so always use `./gradlew`.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25)   # macOS with several JDKs only
./gradlew :app:run                                  # start the app
./gradlew build                                     # compile, check style and run the tests
./gradlew clean build check spotlessCheck           # the full check, about 20 minutes
```

`./gradlew :app:run` keeps its data (database, logs) in `.temporary_context/dev-data` inside the repository. Set
`BOOKLOOM_DATA_DIR` to an absolute path to use another folder. First-time setup, IDE use, packaging and
troubleshooting are in [docs/development/getting-started.md](docs/development/getting-started.md).

## Documentation

| What | Page |
|---|---|
| How to use BookLoom, screen by screen | [docs/guide/using-bookloom.md](docs/guide/using-bookloom.md) |
| Every setting | [docs/guide/settings.md](docs/guide/settings.md) |
| How a translation is made | [docs/guide/how-translation-works.md](docs/guide/how-translation-works.md) |
| The index of all pages | [docs/README.md](docs/README.md) |
| What BookLoom does not do well | [docs/known-limits.md](docs/known-limits.md) |

## License

MIT. See [LICENSE](LICENSE).
