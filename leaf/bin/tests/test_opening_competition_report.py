"""Tests for bin/opening_competition_report.py (PG-07b.3 matched opening competition)."""
import hashlib
import importlib.util
import math
import shutil
import tempfile
import unittest
from pathlib import Path

LEAF = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("opening_competition_report", LEAF / "bin" / "opening_competition_report.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

HEADER = "game\tmatchup\tmirror\tpair\torder\tseat1\tseat2\tmechanical_seed\tstrategy_seed"


def schedule(pairs, first_seed):
    lines, game = [HEADER], 0
    for pair in range(pairs):
        for a, b in mod.MATCHUPS:
            for order, (x, y) in enumerate(((a, b), (b, a))):
                lines.append(f"{game}\t{a}-vs-{b}\tfalse\t{pair}\t{order}\t{x}\t{y}\t{first_seed + pair}\t{first_seed + 100 + pair}")
                game += 1
    return "\n".join(lines) + "\n"


class OpeningCompetitionReportTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())

    def tearDown(self):
        shutil.rmtree(self.root)

    def shard(self, name, pairs, seed):
        folder = self.root / name
        folder.mkdir()
        (folder / "schedule.tsv").write_text(schedule(pairs, seed))
        return folder

    def test_shards_in_order_are_the_single_schedule_and_nothing_else_is(self):
        whole = hashlib.sha256(schedule(5, 1000).encode()).hexdigest()
        a, b, gap = self.shard("a", 3, 1000), self.shard("b", 2, 1003), self.shard("gap", 2, 1004)
        text, rows, offsets = mod.merged_schedule([a, b])
        self.assertTrue(mod.matches_digest(text, whole))
        self.assertEqual([(0, 0), (18, 3)], offsets)
        self.assertEqual([str(i) for i in range(30)], [r["game"] for r in rows])
        for wrong in ([b, a], [a, gap], [a], [a, a]):
            self.assertFalse(mod.matches_digest(mod.merged_schedule(wrong)[0], whole))
        with self.assertRaisesRegex(mod.ReportError, "not the scheduled competition"):
            mod.load([a, gap], [a, gap], whole)

    def test_interval_uses_the_seed_pair_and_student_t(self):
        self.assertAlmostEqual(2.0096, mod.t_critical(49), 4)
        self.assertAlmostEqual(12.7062, mod.t_critical(1), 3)
        m, h = mod.interval([0.0, 0.5, 1.0, 0.5])
        self.assertAlmostEqual(0.5, m)
        self.assertAlmostEqual(3.18245 * math.sqrt(1 / 6) / 2, h, 4)
        self.assertTrue(math.isnan(mod.interval([1.0])[1]))

    def test_verdict_calls_an_interval_containing_the_null_inconclusive(self):
        self.assertEqual("inconclusive", mod.verdict(0.55, 0.05, 0.5))
        self.assertEqual("higher", mod.verdict(0.56, 0.05, 0.5))
        self.assertEqual("lower", mod.verdict(0.40, 0.05, 0.5))

    def games(self, results):
        """(game, pair, seat, player, opponent, win share)"""
        pg = [dict(game=str(g), pair=str(p), seat=str(s), player=a, opponent=b, win_share=str(w), margin="1") for g, p, s, a, b, w in results]
        return mod.Games({"game-player-results.csv": pg, "opening-player-results.csv": [], "battle-dice.csv": [],
                          "die-purchases.csv": [dict(game="0", seat="1", round="2", index_in_round="1", item="D8", paid="8"),
                                                dict(game="0", seat="1", round="5", index_in_round="1", item="D20", paid="20")],
                          "plant-purchases.csv": []})

    def test_a_pair_averages_both_seat_orders_and_a_half_played_pair_is_refused(self):
        g = self.games([(0, 0, 1, mod.DF, mod.GF, 1), (0, 0, 2, mod.GF, mod.DF, 0), (1, 0, 2, mod.DF, mod.GF, 0.5), (1, 0, 1, mod.GF, mod.DF, 0.5)])
        self.assertEqual({"0": 0.75}, g.per_pair(mod.DF, mod.GF, "win_share"))
        self.assertEqual({"0": 0.25}, g.per_pair(mod.GF, mod.DF, "win_share"))
        self.assertEqual(((2, 1, "D8", "8"),), g.opening(g.pg[("0", "1")]), "purchases after round 3 are not the opening")
        half = self.games([(0, 0, 1, mod.DF, mod.GF, 1), (0, 0, 2, mod.GF, mod.DF, 0)])
        with self.assertRaisesRegex(mod.ReportError, "without both seat orders"):
            half.per_pair(mod.DF, mod.GF, "win_share")


if __name__ == "__main__":
    unittest.main()
