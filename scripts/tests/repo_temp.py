"""Keeps the script tests' temporary files inside the repository: AGENTS.md forbids the system temp folder.

Each test module that makes temporary files imports this first; subprocesses inherit TMPDIR.
"""

import os
import tempfile
from pathlib import Path

TMP = Path(__file__).resolve().parents[2] / "build" / "tmp" / "script-tests"
TMP.mkdir(parents=True, exist_ok=True)
tempfile.tempdir = str(TMP)
os.environ["TMPDIR"] = str(TMP)
