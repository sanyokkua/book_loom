# Release and packaging

*How BookLoom is packaged and released, and where the app icon comes from. For contributors who build or publish an archive.*

BookLoom is packaged with `jpackage`, driven by scripts and not by a Gradle plugin. Every platform ships one portable
archive and no installer. This page says only what the scripts and the workflow files do. See also
[development/getting-started.md](../development/getting-started.md#packaging) and [scripts.md](scripts.md#packaging).

## Pipeline

1. `./gradlew :app:collectDist` stages `app.jar` and the full runtime classpath, including the platform's JavaFX jars,
   into the `build/dist/libs` folder of `:app`.
2. A script for the OS runs `jpackage` against that folder and writes to `build/package/`.
3. `scripts/launch-smoke.sh` starts the result and checks that it really launched (pull requests only, macOS and Linux
   only).

jpackage cannot cross-compile. Build each archive on its own OS.

## Scripts and outputs

Each script leaves exactly one archive in `build/package/`, beside the app-image folder jpackage wrote. The name is
`BookLoom-<version>-<os>-<arch>`, where the architecture word is `aarch64` or `x86_64`:

| OS | Script | JDK | Archive in `build/package/` |
|---|---|---|---|
| macOS | `scripts/package-macos.sh` | a JDK 25 with `jpackage`; plain Temurin, not one that bundles JavaFX | `BookLoom-<version>-macos-aarch64.tar.gz` and `BookLoom-<version>-macos-x86_64.tar.gz` (each is built on its own architecture; the `.app` is inside) |
| Linux | `scripts/package-linux.sh` | the same | `BookLoom-<version>-linux-x86_64.tar.gz` and `BookLoom-<version>-linux-aarch64.tar.gz` |
| Windows | `scripts\package-windows.bat` | Liberica 25 "Full" (`jdk+fx`) | `BookLoom-<version>-windows-x86_64.zip`, holding the `BookLoom\` folder with `BookLoom.exe` |

That is five archives per release. No script builds an installer (no disk image, no Linux package, no `.msi`). The
Windows zip is made with the `tar.exe` that ships with Windows (`%SystemRoot%\System32\tar.exe`), because a `tar` found
first on `PATH` can be GNU tar, which cannot write a zip.

The macOS app is tarred, not zipped, to keep the launcher's execute bit. `scripts/package-macos.sh --print-icon` prints
the icon path and exits before any build. The packaging workflow compares the packaged icon with it, so the workflow
holds no icon path of its own.

### Shared settings

`scripts/jpackage-common.sh` holds them for macOS and Linux.

| Setting | Value |
|---|---|
| Main class | `ua.bookloom.app.bootstrap.Launcher`, module `ua.bookloom.app` |
| Launch mode | module path: every jar stays in the image's `app/mods`, so `module-info.java` is enforced and a missing `requires`, `exports` or `opens` fails at start |
| Runtime | built by `jlink` with only the listed JDK modules (`java.base`, `java.desktop`, `java.net.http`, `java.sql` and others, `--strip-debug`, `--compress zip-6`) into `build/runtime`. jpackage cannot link it itself, because five dependencies are automatic modules and jlink refuses those |
| JVM options | `-Dbookloom.env=prod`, `-Dguice_bytecode_gen_option=DISABLED`, `--add-modules=ALL-MODULE-PATH`, `--enable-native-access=javafx.graphics`, `-Xmx2g` (a whole book keeps about 32 MB; without a cap Java may grow to a quarter of the computer's memory), `-XX:G1PeriodicGCInterval=60000` (memory the app no longer uses goes back to the system while it is idle) |
| Version | `APP_VERSION` from the environment, else the Gradle `version` (the `appVersion` property, default `dev`), else `dev`. jpackage needs a numeric `X.Y.Z`, so a tag contributes its numeric part and an un-tagged build (`dev`) uses `1.0.0` as OS metadata. The archive name carries the full string. A version whose first number is `0` is refused, by `jpackage-common.sh` and by the `.bat`, with a message naming jpackage's rule. The version the app reports comes from a generated `version.properties` and stays `dev` for un-tagged builds |
| Architecture word | `arch_word` in `jpackage-common.sh`: `arm64` becomes `aarch64`, any other `uname -m` value is used as printed. `scripts/tests/test_packaging_common.py` covers it and the version rules |
| Icons | the two folders described in [Icons](#icons) |

**Why `--add-modules=ALL-MODULE-PATH`.** Guice is an automatic module, and its dependency Guava is an ordinary module
that nothing in the app `requires` by name. Java only loads modules that something requires, so without this option
Guava would not be resolved in the packaged app and Guice would fail at start. The option makes every jar on the module
path resolve. It also covers jars the app reaches only through reflection.

The `-Dbookloom.env=prod` option matters: without it the image would use the development data folder and appear to
work against the wrong data. The launch smoke checks for it.

The Windows `.bat` repeats the shared settings by hand (its header says the two must be changed together), with one
difference. It passes `--input` and `--main-jar app.jar` with jlink options, so the Windows image runs on the
classpath with the JDK's own JavaFX jmods and not on the module path.

**Signing.** None of the scripts signs or notarizes anything. The archives are unsigned, so macOS and Windows warn
before the first start. `.github/release-notes.md` tells the reader what to click.

## Icons

BookLoom has one icon. One picture is turned into every file each system needs, by two scripts, and the results are
committed. They are committed because packaging reads them from a clean checkout and CI has no Pillow (the Python
imaging library).

The files live in two folders:

| Folder | Holds |
|---|---|
| `modules/app/src/packaging/icon` | the source and the master (`BookLoom-source.png`, `appicon.png`), the two generator scripts (`process_icon.py`, `generate_platform_icons.py`), and the finished `BookLoom.icns` (macOS) and `BookLoom.ico` (Windows) that `scripts/package-macos.sh` and `scripts\package-windows.bat` pass to `jpackage --icon` |
| `modules/app/src/main/resources/ua/bookloom/app/icon` | the PNG sizes 16, 32, 48, 64, 128, 256 and 512 (`bookloom-<size>.png`). The window loads 16 to 256 as its title-bar and task-bar icon (`WindowIcons`). `scripts/package-linux.sh` passes the 512 one to `jpackage` |

`scripts/jpackage-common.sh` names the two folders (`ICON_DIR` and `ICON_PNG_DIR`) and stops with a message if an icon
is missing, because `jpackage` would otherwise fall back to its default icon without an error.

**Never edit a generated file by hand.** The systems would then show different icons. To change the icon, replace
`BookLoom-source.png`, run both scripts from the repository root, and commit what they write. The steps, with the
exact commands, are in `modules/app/src/packaging/icon/README.md`. In short:

1. `process_icon.py` cuts the glass tile out of the black backdrop and writes `appicon.png`, a 1024 by 1024 picture on
   a transparent background. Without this step the Dock, the Windows task bar and Linux launchers would show a dark
   plate behind the rounded tile.
2. `generate_platform_icons.py` makes every other file from `appicon.png`: the PNG sizes, the `.icns` and the `.ico`.
   On a Mac, `iconutil` makes a better `.icns` from the iconset the generator leaves in the `build/iconset` folder of
   `:app`.

## Launch smoke tests

| Script | What it proves |
|---|---|
| `scripts/launch-smoke.sh [image]` | starts the image headless (`-Dglass.platform=Headless`, `-Dbookloom.smoke.resolveAll=true`, also passed through `JAVA_TOOL_OPTIONS` on macOS) with a temporary `BOOKLOOM_DATA_DIR`. It waits up to `SMOKE_TIMEOUT_SECONDS` (default 90) for four log lines (`app started version=`, `injector built and two-phase init complete`, `window shown, initialView=`, `resolve-all passed`), fails at once on `resolve-all FAILED`, and requires `environment=PROD` in the startup line. Failing to launch is a hard failure, never a skip |
| `scripts/launch-smoke-readonly-db.sh [image]` | with `bookloom.db` made read-only, the image shows the startup-failure message instead of dying silently |

"Resolve all" builds the injector in Guice's production stage, loads every screen and resolves every interface. It
catches a binding or a resource that only fails in the packaged image. Both scripts find the launcher at
`build/package/BookLoom.app/Contents/MacOS/BookLoom` on macOS and `build/package/BookLoom/bin/BookLoom` elsewhere.
Neither has a Windows version, so CI never starts the Windows image.

## What CI packages

`.github/workflows/package.yml` holds the five legs once (macOS aarch64 on `macos-15`, macOS x86_64 on
`macos-15-intel`, Linux x86_64 on `ubuntu-24.04`, Linux aarch64 on `ubuntu-24.04-arm`, Windows x86_64 on `windows-2025`
with Liberica `jdk+fx`). Two workflows call it:

- **`verify.yml`**, on every pull request to `master`: version `dev`, the launch smoke on the four macOS and Linux legs
  (the second smoke script too), artifacts kept 14 days.
- **`release.yml`**: the version of the tag, no launch smoke, artifacts kept 1 day.

Each leg runs `:app:collectDist -PappVersion=<version>` and its script. It then looks inside the archive (the Windows
zip lists `BookLoom/BookLoom.exe`, the Linux tarball lists `BookLoom/lib/BookLoom.png`, the macOS bundle holds
`BookLoom.icns` equal to the committed one) and uploads `build/package/*.tar.gz` and `*.zip` as `bookloom-<target>`.
Details: [ci-and-hooks.md](ci-and-hooks.md).

## Releasing

A release is a tag on `master` of one of four forms: `vX.Y.Z`, `vX.Y.Z-alpha<n>`, `vX.Y.Z-beta<n>` or
`vX.Y.Z-RC<n>`. A version starting with `0` is refused (`v0.*`). A tag whose commit is not on `master` is refused.
`release.yml` then packages the five archives and checks that exactly the five names above are present. It writes
`SHA256SUMS` (one checksum line per archive) and publishes a GitHub Release with the six files. The release notes are
`.github/release-notes.md` (first-launch steps for each OS, the privacy sentence, and that the archives were built by
the release run, not started by it) plus GitHub's generated notes. A pre-release tag is marked as a pre-release.

A release runs no test and starts no image. The launch smoke runs on pull requests. So the archives of a tagged build
were never started by the run that built them, but every commit that reached `master` through a pull request had its
four macOS and Linux images started ([known-limits.md](../known-limits.md)).

**Dry run.** `workflow_dispatch` (input `version`, default `1.0.0-RC0`) and a pull request that touches
`.github/workflows/release.yml`, `.github/workflows/package.yml`, `scripts/package-*`, `scripts/jpackage-common.sh` or
`.github/release-notes.md` run the same jobs and publish nothing. They keep the six files as the workflow artifact
`release-dry-run` and print the `gh release create` command they would run.

## Building locally

```bash
./gradlew :app:collectDist
./scripts/package-macos.sh        # or package-linux.sh, or scripts\package-windows.bat
./scripts/launch-smoke.sh         # macOS and Linux
APP_VERSION=1.2.3 ./scripts/package-macos.sh   # set the version in the archive name
```

Windows needs Git Bash or WSL for the other scripts and Python 3 for the sync check
([development/getting-started.md](../development/getting-started.md)).
