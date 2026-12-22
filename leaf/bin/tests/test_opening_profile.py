"""Tests for bin/opening_profile.py (PG-07b.2 file-driven opening personalities)."""
import importlib.util
import shutil
import tempfile
import unittest
from pathlib import Path

LEAF = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("opening_profile", LEAF / "bin" / "opening_profile.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class OpeningProfileToolTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        for source in mod.CODE:
            (self.root / source).parent.mkdir(parents=True, exist_ok=True)
            (self.root / source).write_text(f"// {source}\n")
        reg = self.root / mod.REGISTRY
        reg.parent.mkdir(parents=True, exist_ok=True)
        reg.write_text("HB-v39-02-C.candidate=abc\nHB-v39-02-C.record=rec\nHB-v39-02-C.revision=r1\n"
                       "HB-v39-02-C.family=human-baseline\nHB-v39-02-C.rules=v39-02\n"
                       "GF-v39-02-A.candidate=abc\nGF-v39-02-A.family=human-baseline\nGF-v39-02-A.opening_sha256=gf\n")

    def tearDown(self):
        shutil.rmtree(self.root)

    def test_create_binds_sources_and_never_overwrites(self):
        out = mod.create(self.root, 1.15, Path("data/players/opening/x.properties"))
        text = out.read_text()
        self.assertTrue(text.startswith("# leaf-opening-profile-v3 rules=v39-02\n"))
        self.assertIn("id=opening-dice-115\n", text)
        self.assertIn("dice_development_weight=1.15\n", text)
        self.assertIn("scope=cultivation-before-first-battle\n", text)
        self.assertIn("code=" + ",".join(mod.CODE) + "\n", text)
        self.assertIn("code_sha256=" + ",".join(mod.sha256(self.root / s) for s in mod.CODE), text)
        with self.assertRaisesRegex(mod.ProfileError, "never overwritten"):
            mod.create(self.root, 1.2, Path("data/players/opening/x.properties"))
        with self.assertRaisesRegex(mod.ProfileError, "inside the checkout"):
            mod.create(self.root, 1.2, Path("/tmp/outside-checkout.properties"))

    def test_weights_must_be_finite_and_positive(self):
        self.assertEqual(0.9, mod.parse_weight("0.90"))
        self.assertEqual("090", mod.weight_label(0.9))
        for bad in ("0", "-1", "nan", "inf", "x"):
            with self.assertRaises(mod.ProfileError):
                mod.parse_weight(bad)

    def test_sweep_writes_profiles_a_development_registry_and_rosters(self):
        made = mod.sweep(self.root, [1.0, 1.05], Path("output/sweep"), today="2026-12-21")
        self.assertEqual(["ODW-v39-02-A", "ODW-v39-02-B"], [m["name"] for m in made])
        registry = (self.root / "output/sweep/development-registry.properties").read_text()
        self.assertIn("ODW-v39-02-B.parent=HB-v39-02-C\n", registry)
        self.assertIn("ODW-v39-02-B.status=provisional\n", registry)
        self.assertIn("ODW-v39-02-A.opening=output/sweep/profiles/opening-dice-100.properties\n", registry)
        roster = (self.root / made[1]["roster"]).read_text()
        self.assertIn("roster.status=experimental", roster)
        self.assertIn(f"member.ODW-v39-02-B.opening_sha256={made[1]['profile_sha256']}", roster)
        self.assertIn("member.GF-v39-02-A.opening_sha256=gf", roster)
        self.assertNotIn("member.HB-v39-02-C.relative", roster)
        self.assertFalse((self.root / "data/players/opening").exists(), "a sweep never writes under data/")
        with self.assertRaisesRegex(mod.ProfileError, "not empty"):
            mod.sweep(self.root, [1.1], Path("output/sweep"))


if __name__ == "__main__":
    unittest.main()
