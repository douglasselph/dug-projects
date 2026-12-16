"""Catalog-screen contract tests; no JVM or long simulations required."""
import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'bin'))
import plant_catalog_screen as screen

class CatalogScreenTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.qs=screen.questions(screen.DEFAULT_TEMPLATE)

    def test_catalog_contains_36_unique_current_cards(self):
        self.assertEqual(len(self.qs),36)
        self.assertEqual(len({q['question_id'] for q in self.qs}),36)
        self.assertEqual(len({q['target']['id'] for q in self.qs}),36)
        for q in self.qs:
            self.assertEqual(len(q['grove']),9)
            self.assertIn(q['target']['id'],q['grove'])
            self.assertEqual(q['player_counts'],[2])

    def test_question_files_are_reusable_and_not_overwritten(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp)
            files=screen.materialize(self.qs[:2],root)
            self.assertEqual(files,screen.materialize(self.qs[:2],root))
            files[0].write_text('altered externally')
            with self.assertRaisesRegex(RuntimeError,'refusing to overwrite'):
                screen.materialize(self.qs[:2],root)

    def test_empty_screen_has_no_false_assessments(self):
        with tempfile.TemporaryDirectory() as temp:
            old=screen.find_result
            try:
                screen.find_result=lambda q:None
                report=screen.write_report(self.qs[:2],Path(temp))
            finally:
                screen.find_result=old
            self.assertEqual(report['completed'],0)
            self.assertEqual(report['invalid'],0)
            self.assertTrue(all(c['status']=='NOT_RUN' for c in report['cards']))
            self.assertTrue(all('Investigate' in c['assessment'] for c in report['cards']))
            self.assertTrue((Path(temp)/'index.csv').is_file())
            self.assertTrue((Path(temp)/'README.md').is_file())

    def test_result_lookup_uses_question_battle_structure(self):
        from unittest.mock import patch
        q=self.qs[0]
        def discover(root, plan):
            self.assertIn(f"battle-{plan['rules']['battle_structure'].lower()}",str(root))
            self.assertIn('/official/players-2',str(root))
            self.assertEqual(plan['target']['id'],q['target']['id'])
            return Path('/does-not-exist')
        with patch.object(screen.pair, 'discover_result_dir', side_effect=discover) as call:
            self.assertIsNone(screen.find_result(q))
            self.assertEqual(call.call_count,1)

    def test_both_cards_use_one_paired_runner_contract(self):
        for q in (self.qs[0],self.qs[-1]):
            plan=screen.plan_from_question(q)
            args=screen.pair.paired_inputs(plan)
            self.assertEqual(args[args.index('--cards')+1],q['target']['id'])

if __name__=='__main__':unittest.main()
