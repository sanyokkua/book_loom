import importlib.util
import subprocess
import tempfile
import repo_temp  # noqa: F401  (keeps temporary files under build/)
import unittest
from pathlib import Path


SCRIPT_PATH = Path(__file__).resolve().parents[1] / "check-docs.py"
SPEC = importlib.util.spec_from_file_location("check_docs", SCRIPT_PATH)
assert SPEC is not None and SPEC.loader is not None
CHECK_DOCS = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECK_DOCS)

DEAD = "spec" + "_baseline"  # spelled in two parts so this file is not its own finding

DECISIONS = """# Decisions

### ADR-0001 — Keep the book on this computer

Text.

## Retired decisions

| Id | What it said | Replaced by |
|---|---|---|
| ADR-0007 | An old rule | ADR-0001 |
"""


class ScanTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)
        self.write("docs/architecture/decisions.md", DECISIONS)
        self.write("README.md", "# BookLoom\n\nSee [decisions](docs/architecture/decisions.md#adr-0001--keep-the-book-on-this-computer).\n")

    def tearDown(self):
        self._tmp.cleanup()

    def write(self, rel, text):
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def scan(self):
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)
        subprocess.run(["git", "add", "-A"], cwd=self.root, check=True)
        return CHECK_DOCS.scan(self.root)

    def kinds(self, findings):
        return sorted(f.kind for f in findings)

    # A maintained file that still names the deleted tree is reported.
    def test_scan_deadPrefix_isReported(self):
        self.write("modules/app/Foo.java", f"// see docs/{DEAD}/adr/x.md\n")
        self.assertEqual(self.kinds(self.scan()), ["dead-prefix"])

    # A relative link to a file that does not exist is reported.
    def test_scan_missingLinkTarget_isReported(self):
        self.write("docs/a.md", "Read [b](b.md).\n")
        self.assertEqual(self.kinds(self.scan()), ["missing-link"])

    # A link to a heading that the target page does not have is reported.
    def test_scan_missingHeading_isReported(self):
        self.write("docs/b.md", "# Title\n\n## Real part\n")
        self.write("docs/a.md", "Read [b](b.md#real-part) and [c](b.md#no-such-part).\n")
        self.assertEqual(self.kinds(self.scan()), ["missing-heading"])

    # An ADR id with neither a section nor a retired row in decisions.md is reported.
    def test_scan_unknownAdrId_isReported(self):
        self.write("docs/a.md", "ADR-0001 and ADR-0007 are known, ADR-0099 is not.\n")
        findings = self.scan()
        self.assertEqual(self.kinds(findings), ["unknown-adr"])
        self.assertIn("ADR-0099", findings[0].message)

    # Archived changes are history and may name anything.
    def test_scan_archivedChange_isIgnored(self):
        self.write("openspec/changes/archive/2026-01-01-old/design.md", f"docs/{DEAD}/x.md ADR-0099\n")
        self.assertEqual(self.scan(), [])

    # The active change folder names the tree on purpose (manifest, ledger).
    def test_scan_activeChangeFolder_isIgnored(self):
        self.write("openspec/changes/some-change/fold-ledger.md", f"docs/{DEAD}/adr/x.md ADR-0099\n")
        self.assertEqual(self.scan(), [])

    # The checker must spell the prefix it looks for, so its own files are exempt.
    def test_scan_ownSourceAndTests_areIgnored(self):
        self.write("scripts/check-docs.py", f"PREFIX = 'docs/{DEAD}'\n")
        self.write("scripts/tests/test_check_docs.py", f"DEAD = 'docs/{DEAD}'\n")
        self.assertEqual(self.scan(), [])

    # A clean tree gives no findings and exit code 0; a missing backticked path in AGENTS.md is a finding.
    def test_scan_cleanTree_exitsZero(self):
        self.write("scripts/run.sh", "echo hi\n")
        self.write("AGENTS.md", "Run `scripts/run.sh --fast` and read `docs/architecture/decisions.md`.\n")
        self.assertEqual(self.scan(), [])
        self.assertEqual(CHECK_DOCS.main(["--root", str(self.root)]), 0)
        self.write("AGENTS.md", "Run `scripts/gone.sh`.\n")
        subprocess.run(["git", "add", "-A"], cwd=self.root, check=True)
        self.assertEqual(CHECK_DOCS.main(["--root", str(self.root)]), 1)


if __name__ == "__main__":
    unittest.main()
