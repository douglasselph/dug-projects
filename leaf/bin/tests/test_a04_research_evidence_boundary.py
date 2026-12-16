"""A04 tests: Buy-only research output is NOT a 36-card balance verdict.

No Gradle/JVM required. This exercises the real R3A report function against
synthetic full-heldout tables with deliberately extreme outcomes.
"""
from __future__ import annotations

import csv
import importlib.machinery
import importlib.util
import tempfile
import unittest
from collections import Counter
from pathlib import Path
from types import SimpleNamespace

ROOT = Path(__file__).resolve().parents[2]


def load_extensionless(module, path):
    loader = importlib.machinery.SourceFileLoader(module, str(path))
    spec = importlib.util.spec_from_loader(loader.name, loader)
    value = importlib.util.module_from_spec(spec)
    loader.exec_module(value)
    return value


r3a = load_extensionless('a04_r3a_plant_screen', ROOT / 'bin/r3a_plant_screen')
r3b = load_extensionless('a04_r3b_effect_sanity_gate', ROOT / 'bin/r3b_effect_sanity_gate')


class A04EvidenceBoundaryTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cards, cls.slots = r3a.read_catalog()
        cls.card_id = 'Root_05_02'

    def synthetic_screen(self, target_win: float, purchases: int, resolutions: int):
        """Actual R3A report, full six role/matchup groups; no fake assessment."""
        run = tempfile.TemporaryDirectory()
        self.addCleanup(run.cleanup)
        root = Path(run.name)
        target_dir = root / self.card_id / 'context-00' / 'holdout'
        target_dir.mkdir(parents=True)
        header = r3a.EXPECTED_HEADER.split('\t')
        with (target_dir / 'holdout.tsv').open('w', newline='', encoding='utf8') as file:
            writer = csv.DictWriter(file, fieldnames=header, delimiter='\t')
            writer.writeheader()
            for matchup in r3a.PAIRINGS:
                for sample in range(8):
                    for seat, role in enumerate(matchup.split('_vs_')):
                        is_target = role == 'targeted'
                        win = target_win if is_target else 1.0 - target_win
                        row = {key: '0' for key in header}
                        row.update(matchup=matchup, sample=str(sample), role=role,
                                   seat=str(seat), win_share=str(win),
                                   final_vp='80' if is_target else '10',
                                   strike_vp='40' if is_target else '2',
                                   plant_vp='20' if is_target else '3',
                                   target_purchases=str(purchases if is_target else 0),
                                   target_cultivation_resolutions=str(resolutions if is_target else 0),
                                   final_named_plants='synthetic', final_dice='synthetic')
                        writer.writerow(row)
        args = SimpleNamespace(effect_variant='official', contexts=1,
                               holdout_games=8, target_min_purchase_rate=0.15)
        overview = r3a.report(root, self.cards,
                              [{'target': self.card_id, 'context': 0}], args)
        target = next(x for x in overview if x['card_id'] == self.card_id)
        others = [x for x in overview if x['card_id'] != self.card_id]
        report_text = (root / 'ASSESSMENT.md').read_text(encoding='utf8')
        with (root / 'all-plant-screen.csv').open(newline='', encoding='utf8') as f:
            csv_rows = list(csv.DictReader(f))
        return target, others, report_text, csv_rows

    def test_even_a_perfect_specialist_does_not_certify_balance(self):
        target, others, assessment, rows = self.synthetic_screen(1.0, purchases=4, resolutions=8)
        self.assertEqual(target['specialist_win_share_vs_unrestricted'], 1.0)
        self.assertEqual(target['specialist_purchase_rate'], 1.0)
        self.assertEqual(target['status'], 'Investigate')
        self.assertIs(target['evidence_sufficient'], False)
        self.assertEqual(len(others), 35)
        self.assertTrue(all(x['status'] == 'Not run' for x in others))
        self.assertEqual(len(rows), 36)
        self.assertEqual(next(r for r in rows if r['card_id']==self.card_id)['evidence_sufficient'], 'False')
        self.assertIn('not a balance certification', assessment)
        self.assertIn('not an adversarial best-response search', assessment)
        self.assertIn('all non-Buy play uses Human Baseline', assessment)
        self.assertIn('**before** assigning No concern demonstrated or Strong balance concern', assessment)

    def test_even_an_unused_card_is_not_deemed_dead(self):
        target, _, assessment, _ = self.synthetic_screen(0.0, purchases=0, resolutions=0)
        self.assertEqual(target['specialist_win_share_vs_unrestricted'], 0.0)
        self.assertEqual(target['specialist_purchase_rate'], 0.0)
        self.assertEqual(target['specialist_resolutions_per_game'], 0.0)
        self.assertEqual(target['status'], 'Investigate')
        self.assertIs(target['evidence_sufficient'], False)
        self.assertIn('failed target purchase exploration', target['limitations'])
        self.assertIn('passive scoring may apply', ' '.join(target['limitations']))
        self.assertIn('passive, end-game, or simply unused', assessment)

    def test_all_36_slots_tracked_but_no_balance_verdict_invented(self):
        tracker = ROOT / 'doc/research/telemetry/balance-evidence/CARD_BALANCE_EVIDENCE_TRACKER.csv'
        with tracker.open(newline='', encoding='utf8') as f:
            rows = list(csv.DictReader(f))
        self.assertEqual(len(rows), 36)
        self.assertEqual(set(row['card_id'] for row in rows), set(self.cards))
        self.assertEqual(Counter((row['type'], int(row['cost'])) for row in rows),
                         {k: 4 for k in r3a.audit.SLOTS})
        for row in rows:
            self.assertEqual(row['balance_assessment'], 'Not run')
            self.assertEqual(row['independent_targeted_search'], 'PENDING')
            self.assertEqual(row['multifamily_expert_exploitation'], 'PENDING')
            self.assertEqual(row['expert_counterplay'], 'PENDING')
            self.assertEqual(row['causal_effect_and_passive_value'], 'PENDING')

    def test_extreme_controls_are_calibration_not_counterstrategy_search(self):
        self.assertEqual(dict(r3b.CASES),
                         {'Root_05_02': 'root-raise20', 'Flower_17_04': 'queen-draw4'})
        self.assertIn('Raise a die +4', self.cards['Root_05_02']['effect_text'])
        self.assertIn('Draw 2 dice', self.cards['Flower_17_04']['effect_text'])
        r3b_code = (ROOT / 'bin/r3b_effect_sanity_gate').read_text(encoding='utf8')
        r3b1_code = (ROOT / 'bin/r3b1_effect_isolation').read_text(encoding='utf8')
        self.assertIn('NOT a balance certificate', r3b_code)
        self.assertIn('There is no countersearch against the exaggerated effects yet.', r3b_code)
        self.assertIn('does not replace adaptive strategy search or deliberate countersearch', r3b1_code)


if __name__ == '__main__':
    unittest.main()
