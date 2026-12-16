"""R3B no-JVM control design, paired-outcome, and provenance checks."""
import importlib.machinery
import importlib.util
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
loader=importlib.machinery.SourceFileLoader('r3b',str(ROOT/'bin/r3b_effect_sanity_gate'))
spec=importlib.util.spec_from_loader(loader.name,loader)
r3b=importlib.util.module_from_spec(spec)
loader.exec_module(r3b)


class SanityGateTests(unittest.TestCase):
    def test_official_catalog_not_mutated_by_research_controls(self):
        cards, slots=r3b.r3a.read_catalog()
        self.assertIn('Raise a die +4',cards['Root_05_02']['effect_text'])
        self.assertIn('Draw 2 dice',cards['Flower_17_04']['effect_text'])
        self.assertEqual({c for c,_ in r3b.CASES}, {'Root_05_02','Flower_17_04'})
        for card,variant in r3b.CASES:
            self.assertIn(card,r3b.r3a.choose_grove(card,0,slots,990012))
            self.assertIn(variant,{'root-raise20','queen-draw4'})

    def test_paired_outcomes_by_sample_seat_role(self):
        def make(win,order=False):
            rows=[]
            for matchup in r3b.r3a.PAIRINGS:
                a,b=matchup.split('_vs_')
                for i in range(12):
                    for seat,role in ((0,a),(1,b)):
                        rows.append({'matchup':matchup,'sample':str(i),'seat':str(seat),'role':role,
                                 'win_share':str(win if seat==0 else 1-win),
                                 'final_vp':'20','strike_vp':'12','plant_vp':'8',
                                 'target_purchases':'1',
                                 'target_cultivation_resolutions':'1','target_battle_resolutions':'0',
                                 'target_other_resolutions':'0'})
            return list(reversed(rows)) if order else rows
        result=r3b.paired_comparison(make(0.25),make(0.75,True))
        found=result['targeted_vs_unrestricted:targeted']
        self.assertEqual(found['games'],12)
        self.assertAlmostEqual(found['paired_metrics']['win_share']['delta'],0.5)
        self.assertEqual(found['variant_effect_resolutions'],12)

    def test_paired_checks_reject_missing_sample(self):
        def one(sample):
            return {'matchup':'targeted_vs_unrestricted','sample':str(sample),'seat':'0','role':'targeted',
                    'win_share':'1','final_vp':'20','strike_vp':'12','plant_vp':'8',
                    'target_purchases':'1','target_cultivation_resolutions':'1',
                    'target_battle_resolutions':'0','target_other_resolutions':'0'}
        with self.assertRaises(SystemExit):
            r3b.paired_comparison([one(0)],[one(1)])


if __name__=='__main__': unittest.main()
