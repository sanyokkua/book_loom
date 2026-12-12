#!/usr/bin/env python3
"""
check-docs.py — keep the documents true: no dead paths, no broken links, no unknown decision ids.

Four rules, each with its own scope:
  1. dead-prefix      every tracked file except openspec/changes/** and this script's own source and tests
                      must not name the deleted specification tree.
  2. missing-link /   a relative Markdown link in README.md, AGENTS.md, docs/**, .claude/** or .agents/**
     missing-heading  must point at a file that exists, and at a heading that exists when it names one.
  3. unknown-adr      an ADR-00NN id cited in a tracked file outside openspec/changes/** must have a
                      `### ADR-00NN — …` section or a row in the retired table of docs/architecture/decisions.md.
  4. missing-path     a backticked path starting with docs/, scripts/, modules/, config/, tooling/ or .github/
                      in AGENTS.md, .claude/rules/*.md or docs/project/*.md must exist.

Usage:
    python3 scripts/check-docs.py            # report; exit 1 on any finding
    python3 scripts/check-docs.py --root DIR

Stdlib only. Python 3.9+.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path
from typing import NamedTuple

DEAD_PREFIX = "spec_baseline"
OWN_FILES = {"scripts/check-docs.py", "scripts/tests/test_check_docs.py"}
CHANGES = "openspec/changes/"
DECISIONS = "docs/architecture/decisions.md"
LINK_SCOPE = ("docs/", ".claude/", ".agents/")
LINK_ROOT_FILES = {"README.md", "AGENTS.md"}
PATH_PREFIXES = ("docs/", "scripts/", "modules/", "config/", "tooling/", ".github/")

LINK_RE = re.compile(r"(?<!!)\[[^\]]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)")
IMAGE_RE = re.compile(r"!\[[^\]]*\]\(([^)\s]+)\)")
ADR_RE = re.compile(r"\bADR-(\d{4})\b")
TICK_RE = re.compile(r"`([^`\n]+)`")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
ANCHOR_TAG_RE = re.compile(r"<a\s+(?:id|name)=\"([^\"]+)\"")


class Finding(NamedTuple):
    kind: str
    path: str
    line: int
    message: str

    def __str__(self) -> str:
        return f"{self.kind:16} {self.path}:{self.line}  {self.message}"


def tracked_files(root: Path) -> list[str]:
    out = subprocess.run(["git", "ls-files", "-z"], cwd=root, check=True, capture_output=True).stdout
    return [p for p in out.decode("utf-8").split("\0") if p and (root / p).is_file()]


def read_text(path: Path) -> str | None:
    try:
        return path.read_text(encoding="utf-8")
    except (UnicodeDecodeError, OSError):
        return None


def slug(heading: str) -> str:
    """GitHub's heading anchor: lower case, markup and punctuation dropped, spaces to hyphens."""
    text = re.sub(r"`|\*\*|__|\[([^\]]*)\]\([^)]*\)", lambda m: m.group(1) or "", heading).strip().lower()
    text = re.sub(r"[^\w\- ]", "", text)
    return text.replace(" ", "-")


def anchors_of(text: str) -> set[str]:
    seen: Counter[str] = Counter()
    anchors: set[str] = set(ANCHOR_TAG_RE.findall(text))
    for line in strip_fences(text):
        match = HEADING_RE.match(line)
        if match:
            base = slug(match.group(2))
            anchors.add(base if seen[base] == 0 else f"{base}-{seen[base]}")
            seen[base] += 1
    return anchors


def strip_fences(text: str) -> list[str]:
    """The lines of a Markdown text with fenced code blocks blanked, so line numbers stay right."""
    lines, inside = [], False
    for line in text.splitlines():
        if line.lstrip().startswith(("```", "~~~")):
            inside = not inside
            lines.append("")
        else:
            lines.append("" if inside else line)
    return lines


def known_adr_ids(root: Path) -> set[str]:
    text = read_text(root / DECISIONS) or ""
    ids = set(re.findall(r"^###\s+ADR-(\d{4})\b", text, re.M))
    ids |= set(re.findall(r"^\|\s*ADR-(\d{4})\s*\|", text, re.M))
    return ids


def check_dead_prefix(rel: str, text: str) -> list[Finding]:
    if rel.startswith(CHANGES) or rel in OWN_FILES:
        return []
    return [Finding("dead-prefix", rel, n, line.strip()[:120])
            for n, line in enumerate(text.splitlines(), 1) if DEAD_PREFIX in line]


def check_links(root: Path, rel: str, text: str, cache: dict[str, set[str]]) -> list[Finding]:
    if not (rel in LINK_ROOT_FILES or rel.startswith(LINK_SCOPE)) or not rel.endswith(".md"):
        return []
    findings = []
    for n, line in enumerate(strip_fences(text), 1):
        line = re.sub(r"`[^`]*`", "", line)
        for target in LINK_RE.findall(line) + IMAGE_RE.findall(line):
            findings += check_one_link(root, rel, n, target, cache)
    return findings


def check_one_link(root: Path, rel: str, n: int, target: str, cache: dict[str, set[str]]) -> list[Finding]:
    if re.match(r"^[a-z][a-z0-9+.-]*:", target, re.I) or target.startswith("<"):
        return []
    file_part, _, anchor = target.partition("#")
    dest = (root / rel).parent / file_part if file_part else root / rel
    try:
        dest_rel = dest.resolve().relative_to(root.resolve()).as_posix()
    except ValueError:
        return [Finding("missing-link", rel, n, f"{target} leaves the repository")]
    if not dest.exists():
        return [Finding("missing-link", rel, n, target)]
    if anchor and dest.is_file() and dest.suffix == ".md":
        if dest_rel not in cache:
            cache[dest_rel] = anchors_of(read_text(dest) or "")
        if anchor.lower() not in cache[dest_rel]:
            return [Finding("missing-heading", rel, n, target)]
    return []


def check_adr_ids(rel: str, text: str, known: set[str]) -> list[Finding]:
    if rel.startswith(CHANGES) or rel in OWN_FILES:
        return []
    findings = []
    for n, line in enumerate(text.splitlines(), 1):
        for num in sorted(set(ADR_RE.findall(line))):
            if num not in known and num != "0000":
                findings.append(Finding("unknown-adr", rel, n, f"ADR-{num} has no section in {DECISIONS}"))
    return findings


def in_path_scope(rel: str) -> bool:
    return rel == "AGENTS.md" or re.fullmatch(r"\.claude/rules/[^/]+\.md|docs/project/[^/]+\.md", rel) is not None


def check_paths(root: Path, rel: str, text: str) -> list[Finding]:
    if not in_path_scope(rel):
        return []
    findings = []
    for n, line in enumerate(text.splitlines(), 1):
        for span in TICK_RE.findall(line):
            token = span.split()[0] if span.split() else ""
            if not token.startswith(PATH_PREFIXES) or re.search(r"[*<>{}…$]|\.\.\.", token):
                continue
            path = re.sub(r"(#.*|:\d[\d,\-]*)$", "", token).rstrip(".,;:")
            if not (root / path).exists():
                findings.append(Finding("missing-path", rel, n, token))
    return findings


def scan(root: Path) -> list[Finding]:
    root = Path(root)
    known = known_adr_ids(root)
    cache: dict[str, set[str]] = {}
    findings: list[Finding] = []
    for rel in tracked_files(root):
        text = read_text(root / rel)
        if text is None:
            continue
        findings += check_dead_prefix(rel, text)
        findings += check_links(root, rel, text, cache)
        findings += check_adr_ids(rel, text, known)
        findings += check_paths(root, rel, text)
    return findings


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Check that the documents point at things that exist.")
    parser.add_argument("--root", default=Path(__file__).resolve().parents[1], type=Path)
    args = parser.parse_args(argv)
    findings = scan(args.root)
    for finding in findings:
        print(finding)
    counts = Counter(f.kind for f in findings)
    summary = ", ".join(f"{kind}={counts[kind]}" for kind in sorted(counts)) or "none"
    print(f"check-docs: {len(findings)} finding(s) ({summary})")
    return 1 if findings else 0


if __name__ == "__main__":
    sys.exit(main())
