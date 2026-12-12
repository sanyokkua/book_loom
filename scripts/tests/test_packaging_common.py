import os
import subprocess
import unittest
from pathlib import Path


COMMON = Path(__file__).resolve().parents[1] / "jpackage-common.sh"


def run_bash(version, body):
    # APP_VERSION is always set so resolve_version never starts gradlew.
    return subprocess.run(
        ["bash", "-c", f'. "{COMMON}"; {body}'],
        env={**os.environ, "APP_VERSION": version},
        capture_output=True,
        text=True,
    )


class PackagingCommonTest(unittest.TestCase):
    def test_numeric_version_prerelease_keepsNumbers(self):
        # A pre-release tag gives jpackage only its numeric part.
        result = run_bash("1.0.0-RC1", 'printf %s "$NUMERIC_VERSION"')
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stdout, "1.0.0")

    def test_source_zeroMajor_exitsNonZero(self):
        # A version whose first number is 0 is refused, naming jpackage, instead of becoming 1.0.0.
        result = run_bash("0.9.0", "true")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("jpackage", result.stderr)

    def test_arch_word_arm64_isAarch64(self):
        # macOS reports arm64; archive names use the matrix word aarch64.
        result = run_bash("1.0.0", "arch_word arm64")
        self.assertEqual(result.stdout, "aarch64")

    def test_arch_word_x86_64_isUnchanged(self):
        # x86_64 is already the matrix word.
        result = run_bash("1.0.0", "arch_word x86_64")
        self.assertEqual(result.stdout, "x86_64")

    def test_icon_missing_exitsNonZero(self):
        # jpackage falls back to its own icon without an error, so a missing icon file must stop the script.
        result = run_bash("1.0.0", 'require_icon "/no/such/BookLoom.icns"')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("/no/such/BookLoom.icns", result.stderr)

    def test_icon_present_passes(self):
        # The committed macOS icon exists, so the check passes.
        result = run_bash("1.0.0", 'require_icon "${ICON_DIR}/BookLoom.icns"')
        self.assertEqual(result.returncode, 0, result.stderr)


if __name__ == "__main__":
    unittest.main()
