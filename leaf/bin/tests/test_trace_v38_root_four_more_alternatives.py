import importlib.util
import io
import json
from pathlib import Path
import tarfile
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location(
    "trace_v38_root_four_more_alternatives", ROOT / "bin/trace_v38_root_four_more_alternatives.py")
trace = importlib.util.module_from_spec(spec)
spec.loader.exec_module(trace)


class TraceSuppressedRootFourMoreTest(unittest.TestCase):
    def sample_command(self):
        return ["bin/lib/run_simulation_java", trace.MAIN, "--phase=evaluate", "--target-id=Root_05_02",
                "--effect-variant=effect:RESEARCH_NO_EFFECT", "--effect-audience=targeted",
                "--battle-structure=THREE_ENGAGEMENTS",
                "--grove=Root_05_02,Root_07_04,Root_09_03,Vine_07_01,Vine_09_01,Vine_11_04,Flower_11_03,Flower_14_02,Flower_17_04",
                "--holdout-games=128", "--output-dir=/historical", "--targeted=/old-target",
                "--unrestricted=/old-unrestricted", "--fingerprint=old"]

    def make_archive(self, path, cmd=None, rules="THREE_ENGAGEMENTS"):
        data = {"schema": "v38-competitive-sensitivity-v1",
                "options": {"battle_structure": rules}}
        contents = {
            "manifest.json": json.dumps(data).encode(),
            "stages/frozen-suppressed/stage-identity.json": json.dumps({"command": cmd or self.sample_command()}).encode(),
            trace.WEIGHTS[0]: b"target weights", trace.WEIGHTS[1]: b"unrestricted weights",
        }
        with tarfile.open(path, "w:gz") as tf:
            for name, body in contents.items():
                info = tarfile.TarInfo(name)
                info.size = len(body)
                tf.addfile(info, io.BytesIO(body))

    def test_archive_replay_preserves_frozen_seeds_and_effect(self):
        with tempfile.TemporaryDirectory() as td:
            archive = Path(td) / "study.tgz"
            self.make_archive(archive)
            _, cmd, weights = trace.load_reference(archive)
            self.assertEqual(2, len(weights))
            replay = trace.replay_command(cmd, Path(td), 32)
            self.assertIn("--effect-variant=effect:RESEARCH_NO_EFFECT", replay)
            self.assertIn("--holdout-games=32", replay)
            self.assertIn(f"--targeted={td}/targeted.weights", replay)
            self.assertIn("--battle-structure=THREE_ENGAGEMENTS", replay)

    def test_reject_wrong_ruleset_and_scope(self):
        with tempfile.TemporaryDirectory() as td:
            archive = Path(td) / "study.tgz"
            self.make_archive(archive, rules="LEGACY_WHOLE_BATTLE")
            with self.assertRaises(ValueError):
                trace.load_reference(archive)
            altered = ["--effect-audience=all" if x == "--effect-audience=targeted" else x
                       for x in self.sample_command()]
            self.make_archive(archive, cmd=altered)
            with self.assertRaises(ValueError):
                trace.load_reference(archive)

    def test_parse_actual_substitute_and_context(self):
        rows = trace.parse_trace([
            "TRACE_SUPPRESSED_GAME\tmatchup=targeted_vs_unrestricted\tsample=3\ttargetSeat=1\tseed=42\n",
            "TRACE_SUPPRESSED_MAIN\tplayer=1\tround=4\tremaining=2\tselected=DRAW\tselectedScore=53\t"
            "suppressedScore=-10000\tdrawScore=53\tnextDie=D8\texpectedDrawPips=4.5\t"
            "possibleOfficialRaisePips=4\tallMainScores=DRAW:53|PLANT:Root_05_02:-10000\n"
        ])
        self.assertEqual(1, len(rows))
        self.assertEqual("targeted_vs_unrestricted", rows[0]["matchup"])
        self.assertEqual("3", rows[0]["sample"])
        self.assertEqual("DRAW", rows[0]["selected"])
        self.assertEqual("4", rows[0]["possibleOfficialRaisePips"])

    def test_reject_missing_game_marker(self):
        with self.assertRaises(ValueError):
            trace.parse_trace(["TRACE_SUPPRESSED_MAIN\tselected=DRAW\tsuppressedScore=-10000\n"])

    def test_budget_bounds(self):
        with self.assertRaises(ValueError):
            trace.replay_command(self.sample_command(), Path("/tmp"), 0)
        with self.assertRaises(ValueError):
            trace.replay_command(self.sample_command(), Path("/tmp"), 257)


if __name__ == "__main__":
    unittest.main()
