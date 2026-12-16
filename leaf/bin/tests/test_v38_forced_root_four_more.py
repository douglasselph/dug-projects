"""Offline contract checks for deterministic A2 matched-state evidence."""
import importlib.util
from pathlib import Path
import unittest

MODULE = Path(__file__).resolve().parents[1] / "verify_v38_forced_root_four_more.py"
spec = importlib.util.spec_from_file_location("v38_forced_r4m", MODULE)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def valid_rows():
    rows = []
    for scenario, (own, opposing) in module.SCENARIOS.items():
        state = f"v38|Root_05_02|P1=...|P2=...|{scenario}"
        for condition, effect in module.CONDITIONS.items():
            amount = 4 if condition == "OFFICIAL" else 20 if condition == "RAISE_20" else 0
            after = min(20, own + amount)
            win = after > opposing
            wound = int(win and (after - opposing >= 5))
            rows.append({
                "scenario": scenario,
                "condition": condition,
                "pre_state": state,
                "before": str(own),
                "after": str(after),
                "effect": effect,
                "resolutions": "1",
                "actual_pips": str(after - own),
                "own_total": str(after),
                "opposing_total": str(opposing),
                "winner": str(win).lower(),
                "strike_vp": str((2 + wound) if win else 0),
                "wounded_opponents": str(wound),
                "actor_wounded": str((not win) and opposing - after >= 5).lower(),
                "immediate_vp": "0",
            })
    return rows


class ForcedRootFourMoreValidatorTest(unittest.TestCase):
    def test_valid_matched_mechanical_output(self):
        result = module.validate(valid_rows())
        self.assertEqual("PASS_MECHANICAL_MATCHED_STATE_ONLY", result["status"])
        self.assertEqual(12, result["rows"])

    def test_suppression_must_execute_even_with_zero_pips(self):
        rows = valid_rows()
        next(row for row in rows if row["condition"] == "SUPPRESSED")["resolutions"] = "0"
        with self.assertRaisesRegex(ValueError, "resolutions"):
            module.validate(rows)

    def test_non_vp_amplification_must_be_real(self):
        rows = valid_rows()
        next(row for row in rows if row["condition"] == "RAISE_20")["actual_pips"] = "0"
        with self.assertRaisesRegex(ValueError, "actual_pips"):
            module.validate(rows)

    def test_matched_state_mismatch_is_rejected(self):
        rows = valid_rows()
        next(row for row in rows if row["condition"] == "SUPPRESSED")["pre_state"] = "v38|Root_05_02|changed"
        with self.assertRaisesRegex(ValueError, "not paired"):
            module.validate(rows)

    def test_strike_win_is_not_equated_to_effect_resolving(self):
        rows = valid_rows()
        next(row for row in rows if row["scenario"] == "raise20_forces_tie" and row["condition"] == "RAISE_20")["winner"] = "true"
        with self.assertRaisesRegex(ValueError, "Wrong winner"):
            module.validate(rows)

    def test_missing_or_duplicate_scenarios_rejected(self):
        with self.assertRaisesRegex(ValueError, "exactly 12"):
            module.validate(valid_rows()[:-1])
        rows = valid_rows()
        rows[-1] = rows[0].copy()
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            module.validate(rows)


if __name__ == "__main__":
    unittest.main()
