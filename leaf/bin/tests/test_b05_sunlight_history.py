"""B05: historical Sunlight comparison never silently executes with modern rules."""
import hashlib
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
ORIGINAL = ROOT / "doc/legacy/sunlight/experiment_sunlight_token_sanity_original.sh"
EXPECTED_SHA256 = "734c2290eec9c4cc4e453fff1a28b10a637c1578932ce2bdf22b7961c2578b0a"

class B05SunlightHistoryTest(unittest.TestCase):
    def test_archived_script_is_byte_exact(self):
        self.assertEqual(hashlib.sha256(ORIGINAL.read_bytes()).hexdigest(), EXPECTED_SHA256)
        self.assertIn(b"canonical Sunlight Round effect (Raise +3)", ORIGINAL.read_bytes())

if __name__ == "__main__":
    unittest.main()
