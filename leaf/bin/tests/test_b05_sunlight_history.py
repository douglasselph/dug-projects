"""B05: historical Sunlight comparison never silently executes with modern rules."""
import hashlib
import pathlib
import subprocess
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
ORIGINAL = ROOT / "doc/legacy/sunlight/experiment_sunlight_token_sanity_original.sh"
LAUNCHER = ROOT / "bin/legacy/experiment_sunlight_token_sanity"
EXPECTED_SHA256 = "734c2290eec9c4cc4e453fff1a28b10a637c1578932ce2bdf22b7961c2578b0a"

class B05SunlightHistoryTest(unittest.TestCase):
    def test_archived_script_is_byte_exact(self):
        self.assertEqual(hashlib.sha256(ORIGINAL.read_bytes()).hexdigest(), EXPECTED_SHA256)
        self.assertIn(b"canonical Sunlight Round effect (Raise +3)", ORIGINAL.read_bytes())

    def test_live_script_fails_before_work(self):
        for args in ([], ["--games", "1"], ["--help"]):
            result = subprocess.run(["bash", str(LAUNCHER), *args], cwd=ROOT,
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode, 2, result.stderr)
            self.assertIn("HISTORICAL EXPERIMENT RETIRED", result.stderr)
            self.assertIn("doc/historical/", result.stderr)

    def test_current_sunlight_learning_script_stays_token_based(self):
        content = (ROOT / "bin/legacy/experiment_sunlight_cultivation_learning").read_text()
        self.assertIn("GAIN_SUNLIGHT_TOKEN", content)
        self.assertNotIn("RAISE_DIE_PLUS_3", content)

if __name__ == "__main__":
    unittest.main()
