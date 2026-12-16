"""No-JVM R3A catalog, Grove, deterministic-plan, and provenance checks."""
import contextlib
import importlib.machinery
import importlib.util
import io
import tempfile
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


class R3ACurrentRulesTests(unittest.TestCase):
    """R-03: current rules by default; results count only under the current identity."""

    def plan_output(self, *extra):
        out=io.StringIO()
        with contextlib.redirect_stdout(out):
            r3a.main(['--cards','Root_05_02','--plan',*extra])
        return out.getvalue()

    def test_default_battle_structure_is_three_engagements(self):
        self.assertIn('R3A Battle structure: THREE_ENGAGEMENTS',self.plan_output())
        self.assertIn('R3A Battle structure: LEGACY_WHOLE_BATTLE',
                      self.plan_output('--battle-structure','LEGACY_WHOLE_BATTLE'))

    def test_rules_key_matches_kotlin_identity_format(self):
        edition,catalog=r3a.ruleset_provenance.research_identity()
        self.assertEqual(f'rules={edition} mode=FULL catalog={catalog} battle=',r3a.current_rules_key())

    def test_results_without_or_with_another_identity_never_count(self):
        with tempfile.TemporaryDirectory() as d:
            folder=Path(d)
            self.assertFalse(r3a.identity_matches(folder))
            self.assertEqual(0,r3a.validate_generations(folder,'f'*64,1,3))
            (folder/'holdout.tsv').write_text('header\n')
            (folder/'holdout.tsv.complete').write_text('anything\n')
            self.assertFalse(r3a.holdout_valid(folder,'f'*64,folder/'holdout.tsv',folder/'holdout.tsv',1))
            (folder/r3a.IDENTITY_FILE).write_text('rules=v39-01 mode=FULL catalog=old battle=THREE_ENGAGEMENTS\n')
            self.assertFalse(r3a.identity_matches(folder))
            (folder/r3a.IDENTITY_FILE).write_text(r3a.current_rules_key()+'THREE_ENGAGEMENTS\n')
            self.assertTrue(r3a.identity_matches(folder))


if __name__=='__main__':unittest.main()
