"""No-JVM R3A catalog, Grove, deterministic-plan, and provenance checks."""
import importlib.machinery
import importlib.util
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
loader=importlib.machinery.SourceFileLoader('r3a_plant_screen',str(ROOT/'bin/r3a_plant_screen'))
spec=importlib.util.spec_from_loader(loader.name,loader)
r3a=importlib.util.module_from_spec(spec)
loader.exec_module(r3a)


class R3AGroveTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cards,cls.slots=r3a.read_catalog()

    def test_exactly_36_in_nine_slots(self):
        self.assertEqual(len(self.cards),36)
        self.assertEqual(len(self.slots),9)
        self.assertTrue(all(len(v)==4 for v in self.slots.values()))

    def test_every_card_appears_in_correct_slot_in_all_contexts(self):
        for target in self.cards:
            for context in range(3):
                with self.subTest(target=target,context=context):
                    grove=r3a.choose_grove(target,context,self.slots,990012)
                    self.assertEqual(len(grove),9)
                    self.assertEqual(len(set(grove)),9)
                    self.assertIn(target,grove)
                    for id,slot in zip(grove,r3a.audit.SLOTS):
                        self.assertEqual((self.cards[id]['type'],self.cards[id]['cost']),slot)

    def test_market_seed_and_target_are_deterministic(self):
        for card in self.cards:
            self.assertEqual(r3a.choose_grove(card,2,self.slots,1),r3a.choose_grove(card,2,self.slots,1))

    def test_varied_context_changes_non_target_cards(self):
        for card in self.cards:
            default=r3a.choose_grove(card,0,self.slots,1)
            varied=r3a.choose_grove(card,1,self.slots,1)
            self.assertNotEqual(default,varied)
            self.assertEqual(sum(x!=y for x,y in zip(default,varied)),8)

    def test_hash_of_input_is_order_stable(self):
        self.assertEqual(r3a.hashed({'a':1,'b':2}),r3a.hashed({'b':2,'a':1}))


if __name__=='__main__':unittest.main()
