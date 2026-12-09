# App icon

The BookLoom icon starts as one picture and is turned into every file a system needs by two scripts. The files are
committed, because packaging reads them from a clean checkout and CI has no Pillow.

## Where the files are

| File | What it is |
|---|---|
| `BookLoom-source.png` (this folder) | The original artwork as the owner supplied it: a glass tile with an open book and two speech bubbles on a black backdrop, 1254×1254. Never edited. |
| `appicon.png` (this folder) | The master every other file comes from: the tile alone on a transparent background, 1024×1024. Made by `process_icon.py`. |
| `BookLoom.icns`, `BookLoom.ico` (this folder) | The macOS and Windows icons that `scripts/package-macos.sh` and `scripts/package-windows.bat` pass to `jpackage --icon`. |
| `modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-<n>.png` | The PNG sizes 16, 32, 48, 64, 128, 256 and 512. The window loads 16–256 as its title-bar and task-bar icon; `scripts/package-linux.sh` passes the 512 one to `jpackage`. |

## Making the files again

A change to the icon means: replace `BookLoom-source.png`, then run both scripts from the repository root and commit
what they write. Never edit one platform file by hand — the systems would then show different icons.

```bash
pip install pillow
python3 modules/app/src/packaging/icon/process_icon.py modules/app/src/packaging/icon/BookLoom-source.png modules/app/src/packaging/icon/appicon.png
python3 modules/app/src/packaging/icon/generate_platform_icons.py modules/app/src/packaging/icon/appicon.png
```

`generate_platform_icons.py` writes the `.icns` with Pillow so it works on any system. On a Mac the Apple tool gives
the better file; the generator leaves the ten iconset sizes in `modules/app/build/iconset/` for it:

```bash
iconutil --convert icns modules/app/build/iconset/BookLoom.iconset -o modules/app/src/packaging/icon/BookLoom.icns
```

## Why the backdrop is removed

The artwork sits on a black square. Shipped as it is, the Dock, the Windows task bar and Linux launchers would show a
dark plate behind the rounded tile. `process_icon.py` cuts the tile out, so only the tile is drawn, on transparency.
Its output always has fully transparent corners; the script checks that.
