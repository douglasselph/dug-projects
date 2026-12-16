"""A06: named R3B/R3B.1 controls must not drift between Plant identities.

This locks research configuration, not canonical effects or policy weights.
"""
from __future__ import annotations

import importlib.machinery
import importlib.util
from contextlib import redirect_stdout, redirect_stderr
from io import StringIO
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


def load_launcher(alias: str, file: str):
    loader = importlib.machinery.SourceFileLoader(alias, str(ROOT / "bin" / file))
    spec = importlib.util.spec_from_loader(loader.name, loader)
    module = importlib.util.module_from_spec(spec)
    loader.exec_module(module)
    return module


r3b = load_launcher("a06_r3b", "r3b_effect_sanity_gate")
r3b1 = load_launcher("a06_r3b1", "r3b1_effect_isolation")
r3a = r3b.r3a


class A06ResearchControlIdentityTest(unittest.TestCase):
    def test_canonical_plant_names_and_printed_effects(self):
        cards, _ = r3a.read_catalog()
        self.assertEqual("Root Four More", cards["Root_05_02"]["name"])
        self.assertIn("Raise a die +4", cards["Root_05_02"]["effect_text"])
        self.assertEqual("Root Well", cards["Root_05_04"]["name"])
        self.assertIn("Gain 1 Water", cards["Root_05_04"]["effect_text"])
        self.assertNotIn("Raise a die", cards["Root_05_04"]["effect_text"])
        self.assertEqual("Queen’s Blossom", cards["Flower_17_04"]["name"])
        self.assertIn("Draw 2 dice", cards["Flower_17_04"]["effect_text"])

    def test_only_correct_card_ids_own_exaggerated_effects(self):
        expected = (("Root_05_02", "root-raise20"), ("Flower_17_04", "queen-draw4"))
        self.assertEqual(expected, r3b.CASES)
        self.assertEqual(expected, r3b1.CASES)
        self.assertNotIn("Root_05_04", [card for card, _ in r3b1.CASES])

    def test_root_well_cannot_run_raise_twenty_in_r3a(self):
        with redirect_stdout(StringIO()), redirect_stderr(StringIO()):
            with self.assertRaisesRegex(SystemExit, "root-raise20 requires --cards Root_05_02"):
                r3a.main(["--cards", "Root_05_04", "--effect-variant", "root-raise20", "--plan"])

    def test_queens_draw_four_cannot_be_used_on_root_or_other_flower(self):
        for card in ("Root_05_04", "Root_05_02", "Flower_17_03"):
            with self.subTest(card=card):
                with redirect_stdout(StringIO()), redirect_stderr(StringIO()):
                    with self.assertRaisesRegex(SystemExit, "queen-draw4 requires --cards Flower_17_04"):
                        r3a.main(["--cards", card, "--effect-variant", "queen-draw4", "--plan"])

    def test_one_sided_vp20_is_distinct_from_both_exaggerated_effects(self):
        # The official/disabled/extreme search is R3B; +20 VP is a separate
        # one-sided R3B.1 calibration applied to EITHER selected target.
        source = (ROOT / "bin/r3b1_effect_isolation").read_text(encoding="utf-8")
        self.assertIn("('vp20','research-vp20')", source)
        self.assertIn("--effect-audience=targeted", source)
        effect_source = (ROOT / "src/main/kotlin/dugsolutions/leaf/v35/effect/SimpleEffectMagnitude.kt").read_text()
        self.assertIn("GameEffect.RESEARCH_RAISE_DIE_PLUS_20 -> 20", effect_source)
        self.assertIn("GameEffect.RESEARCH_DRAW_FOUR_DICE -> 4", effect_source)
        self.assertIn("GameEffect.RESEARCH_GAIN_TWENTY_VP -> 20", effect_source)
        self.assertNotEqual("RESEARCH_RAISE_DIE_PLUS_20", "RESEARCH_GAIN_TWENTY_VP")

    def test_groves_contain_correct_target_card_not_namesake(self):
        cards, slots = r3a.read_catalog()
        self.assertNotEqual(cards["Root_05_02"]["name"], cards["Root_05_04"]["name"])
        for card, _ in r3b1.CASES:
            grove = r3a.choose_grove(card, 0, slots, 990012)
            self.assertEqual(9, len(grove))
            self.assertIn(card, grove)
            if card == "Root_05_02":
                self.assertNotIn("Root_05_04", grove)


if __name__ == "__main__":
    unittest.main()
