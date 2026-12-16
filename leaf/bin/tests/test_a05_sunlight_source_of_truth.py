"""A05 source-of-truth regression: canonical CSV Sunlight is a token, never Raise +3."""
import csv
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
CSV_PATH = ROOT / "data" / "Round_Cards.csv"


class A05SunlightSourceOfTruthTest(unittest.TestCase):
    def test_exactly_three_sunlight_cultivation_cards_all_gain_token(self):
        with CSV_PATH.open(newline="", encoding="utf-8-sig") as f:
            cards = list(csv.DictReader(f))
        sunshine = []
        for card in cards:
            if card["title"].strip() != "Cultivation":
                continue
            for slot in ("effect_1", "effect_2"):
                if card[f"{slot}_title"].strip().casefold() == "sunlight":
                    sunshine.append((card["name"], card[f"{slot}_text"].strip()))

        self.assertEqual(
            {
                ("Resource_Sunlight_Compost", "Gain Sunlight token"),
                ("Resource_Sunlight_Mulch", "Gain Sunlight token"),
                ("Resource_Sunlight_Water", "Gain Sunlight token"),
            },
            set(sunshine),
        )
        self.assertEqual(3, len(sunshine))

    def test_no_canonical_round_effect_uses_retired_raise_three(self):
        with CSV_PATH.open(newline="", encoding="utf-8-sig") as f:
            for card in csv.DictReader(f):
                for slot in ("effect_1", "effect_2"):
                    self.assertNotIn("raise a die +3", card[f"{slot}_text"].casefold(), card["name"])

    def test_converter_has_explicit_token_mapping_and_token_resolver(self):
        converter = (ROOT / "src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffectConverter.kt").read_text()
        resolver = (ROOT / "src/main/kotlin/dugsolutions/leaf/v35/game/operation/SunlightTokenResolver.kt").read_text()
        self.assertIn('register("""Gain Sunlight token""", GameEffect.GAIN_SUNLIGHT_TOKEN)', converter)
        self.assertIn("game.grove.tokens.pull(Token.SUNLIGHT)", resolver)
        self.assertIn("player.tokens.add(token)", resolver)


if __name__ == "__main__":
    unittest.main()
