"""A02 checks: complete four-per-slot catalog and reproducible R3A Groves."""
import importlib.machinery
import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def load_script(name):
    loader = importlib.machinery.SourceFileLoader(name, str(ROOT / 'bin' / name))
    spec = importlib.util.spec_from_loader(loader.name, loader)
    mod = importlib.util.module_from_spec(spec)
    loader.exec_module(mod)
    return mod


r0 = load_script('r0_audit_inputs.py')
r3a = load_script('r3a_plant_screen')


class A02ResearchEnvironmentTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cards, cls.slots = r3a.read_catalog()

    def test_audit_accepts_real_catalog(self):
        parsed = {cid: {'type': card['type'], 'cost': card['cost']}
                  for cid, card in self.cards.items()}
        counts = r0.validate_catalog_slots(parsed)
        self.assertEqual(list(counts[key] for key in r0.SLOTS), [4]*9)

    def test_audit_rejects_malformed_four_per_slot(self):
        parsed = {cid: {'type': card['type'], 'cost': card['cost']}
                  for cid, card in self.cards.items()}
        parsed['Root_07_01']['cost'] = 5  # still 36 cards, now 5 Root5 / 3 Root7
        with self.assertRaisesRegex(SystemExit, 'Expected four candidates'):
            r0.validate_catalog_slots(parsed)

    def test_all_thirty_six_targets_have_legal_nine_card_context(self):
        self.assertEqual(len(self.cards), 36)
        self.assertEqual(set(self.slots), set(r0.SLOTS))
        for target in self.cards:
            for context in range(3):
                grove = r3a.choose_grove(target, context, self.slots, 990012)
                with self.subTest(target=target, context=context):
                    self.assertEqual(len(grove), 9)
                    self.assertIn(target, grove)
                    self.assertEqual([(self.cards[c]['type'], self.cards[c]['cost']) for c in grove], list(r0.SLOTS))


if __name__ == '__main__':
    unittest.main()
