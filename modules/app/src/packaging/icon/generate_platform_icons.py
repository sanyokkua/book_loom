#!/usr/bin/env python3
"""Derive every per-OS BookLoom icon from the single processed master (DD-29, ADR-0011).

Input : appicon.png  (1024x1024 RGBA, transparent corners — produced by process_icon.py)
Output, at fixed places in the repository:
  modules/app/src/packaging/icon/BookLoom.icns   macOS icon (Pillow ICNS writer)
  modules/app/src/packaging/icon/BookLoom.ico    multi-resolution Windows icon (16..256)
  modules/app/src/main/resources/ua/bookloom/app/icon/bookloom-<n>.png
                                                 16..512: the window loads 16..256, Linux packaging passes 512
  modules/app/build/iconset/BookLoom.iconset/*   the 10 Apple iconset PNGs, for `iconutil` on macOS (not committed)

Never hand-fork a platform file: change the source artwork, re-run process_icon.py,
then re-run this script. Same master -> same platform icons.

Usage:
  python3 modules/app/src/packaging/icon/generate_platform_icons.py modules/app/src/packaging/icon/appicon.png
"""

import sys
from pathlib import Path

from PIL import Image

# Apple .iconset — (filename, pixel size)
ICONSET = [
    ("icon_16x16.png", 16),
    ("icon_16x16@2x.png", 32),
    ("icon_32x32.png", 32),
    ("icon_32x32@2x.png", 64),
    ("icon_128x128.png", 128),
    ("icon_128x128@2x.png", 256),
    ("icon_256x256.png", 256),
    ("icon_256x256@2x.png", 512),
    ("icon_512x512.png", 512),
    ("icon_512x512@2x.png", 1024),
]
ICO_SIZES = [16, 24, 32, 48, 64, 128, 256]
PNG_SIZES = [16, 32, 48, 64, 128, 256, 512]

HERE = Path(__file__).resolve().parent
APP = HERE.parents[2]  # modules/app
PNG_DIR = APP / "src" / "main" / "resources" / "ua" / "bookloom" / "app" / "icon"
ICONSET_DIR = APP / "build" / "iconset" / "BookLoom.iconset"


def fail(msg: str) -> None:
    print(f"generate_platform_icons: ERROR: {msg}", file=sys.stderr)
    sys.exit(1)


def resized(master: Image.Image, size: int) -> Image.Image:
    return master.resize((size, size), Image.LANCZOS)


def main() -> None:
    if len(sys.argv) != 2:
        fail("usage: generate_platform_icons.py <appicon.png>")
    src = Path(sys.argv[1])
    if not src.is_file():
        fail(f"master not found: {src} — run process_icon.py first")
    master = Image.open(src).convert("RGBA")
    if master.size != (1024, 1024):
        fail(f"master must be 1024x1024, got {master.size}")

    ICONSET_DIR.mkdir(parents=True, exist_ok=True)
    for name, size in ICONSET:
        resized(master, size).save(ICONSET_DIR / name)
    try:
        master.save(HERE / "BookLoom.icns")
        icns_note = "BookLoom.icns (Pillow)"
    except Exception as exc:  # pragma: no cover - platform-dependent
        icns_note = f"iconset only (Pillow ICNS writer unavailable: {exc}; run iconutil on macOS)"

    master.save(HERE / "BookLoom.ico", sizes=[(s, s) for s in ICO_SIZES])

    PNG_DIR.mkdir(parents=True, exist_ok=True)
    for size in PNG_SIZES:
        resized(master, size).save(PNG_DIR / f"bookloom-{size}.png")

    print("generate_platform_icons: wrote")
    print(f"  {icns_note}, BookLoom.ico ({','.join(map(str, ICO_SIZES))})")
    print(f"  {PNG_DIR.relative_to(APP.parent.parent)}/bookloom-<n>.png ({','.join(map(str, PNG_SIZES))})")
    print(f"  iconset ({len(ICONSET)} sizes) in {ICONSET_DIR.relative_to(APP.parent.parent)}")

if __name__ == "__main__":
    main()
