"""Checks experiment orchestration/attribution without starting a JVM."""
import csv
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'bin'))
import verify_v38_competitive_sensitivity as comp
import plant_catalog_screen as screen


HEADER=comp.pair.r3a.EXPECTED_HEADER.split('\t')


def evidence(path, n=4, pips=4., vp=0., resolutions=1., tweak=None):
    pairs=(('targeted_vs_unrestricted','targeted','unrestricted'),
           ('targeted_vs_baseline','targeted','baseline'),
           ('unrestricted_vs_baseline','unrestricted','baseline'))
    with path.open('w',newline='') as stream:
        writer=csv.DictWriter(stream,fieldnames=HEADER,delimiter='\t');writer.writeheader()
        for matchup,a,b in pairs:
            for sample in range(n):
                for role,seat in ((a,sample%2),(b,1-sample%2)):
                    row={k:'0' for k in HEADER}
                    row.update(matchup=matchup,sample=str(sample),role=role,seat=str(seat),
                        win_share='0.5',final_vp='20',strike_vp='10',plant_vp='5',
                        output_resolutions=str(resolutions),output_die_raise_pips=str(pips),
                        output_immediate_vp=str(vp),target_purchases='1',target_grafted='1')
                    if tweak:tweak(row)
                    writer.writerow(row)
    return path


class CompetitiveSensitivityTest(unittest.TestCase):
    def test_plan_is_current_v38_with_independent_holdout(self):
        plan,options,identity=comp.study_plan(dict(generations=2,population=4,
                                     elites=1,train_games=12,holdout_games=128))
        self.assertEqual(options['battle_structure'],'THREE_ENGAGEMENTS')
        self.assertEqual(plan['rules']['round_pattern'],[3,2,2])
        self.assertEqual(options['holdout_games'],128)
        self.assertNotEqual(options['seed'],options['holdout_seed'])
        self.assertEqual(identity['schema'],'v38-competitive-sensitivity-v1')

    def test_train_counter_variant_targets_fixed_opponent_not_challenger(self):
        plan,options,_=comp.study_plan(dict(generations=1,population=3,elites=1,
                                              train_games=3,holdout_games=4))
        with tempfile.TemporaryDirectory() as t:
            w=Path(t)/'specialist.weights';w.write_bytes(b'fixed champion')
            args,_=comp.stage_command(plan,options,'counter-raise20-train',Path(t),
                              'train','unrestricted','raise20',fixed=w)
            self.assertIn('--objective=unrestricted',args)
            self.assertIn('--effect-audience=targeted',args)
            self.assertIn('--effect-variant=effect:RESEARCH_RAISE_DIE_PLUS_20',args)
            self.assertIn('--fixed-opponent='+str(w),args)
            self.assertIn('--battle-structure=THREE_ENGAGEMENTS',args)

    def test_evaluation_has_heldout_seed_isolation_and_same_schedule(self):
        plan,options,_=comp.study_plan(dict(generations=1,population=3,elites=1,
                                               train_games=3,holdout_games=4))
        with tempfile.TemporaryDirectory() as t:
            a=Path(t)/'target.weights';b=Path(t)/'opponent.weights'
            a.write_bytes(b'target');b.write_bytes(b'opponent')
            cmd1,_=comp.stage_command(plan,options,'official-eval',Path(t),'evaluate',
                                         'targeted','official',a,b)
            cmd2,_=comp.stage_command(plan,options,'frozen-suppressed',Path(t),'evaluate',
                                         'targeted','suppressed',a,b)
            for key in ('--seed=','--strategy-seed='):
                get=lambda cmd:next(x for x in cmd if x.startswith(key))
                self.assertEqual(get(cmd1),get(cmd2))
            self.assertNotEqual(next(x for x in cmd1 if x.startswith('--fingerprint=')),
                                next(x for x in cmd2 if x.startswith('--fingerprint=')))

    def test_paired_delta_and_report_grouping(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t);ref=evidence(p/'official.tsv')
            var=evidence(p/'variant.tsv',pips=4., resolutions=1.,
                tweak=lambda r:r.update(win_share='0.25',final_vp='17',output_die_raise_pips='0') if
                r['matchup']=='targeted_vs_unrestricted' and r['role']=='targeted' else None)
            diffs=comp.paired_stats(ref,var,4,require_untreated=True)
            self.assertAlmostEqual(-0.25,diffs['win_share']['mean_delta'])
            self.assertEqual([-0.25,-0.25],diffs['win_share']['approx_95_ci'])
            self.assertEqual(4,comp.summarize_observations(ref,4)['output_resolutions']['total'])

    def test_untreated_control_leak_is_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t);a=evidence(p/'a.tsv')
            b=evidence(p/'b.tsv',tweak=lambda r:r.update(final_vp='999') if
                       r['matchup']=='unrestricted_vs_baseline' else None)
            with self.assertRaisesRegex(ValueError,'untreated control mismatch'):
                comp.paired_stats(a,b,4,require_untreated=True)

    def test_bad_seat_and_bad_metric_are_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)
            f=evidence(p/'wrong.tsv',tweak=lambda r:r.update(seat='1') if
                 r['sample']=='0' and r['matchup']=='targeted_vs_unrestricted' and
                 r['role']=='targeted' else None)
            with self.assertRaisesRegex(ValueError,'missing or unexpected matchup/seat/role rows'):
                comp.read_target(f,4)
            g=evidence(p/'nan.tsv',tweak=lambda r:r.update(final_vp='nan') if
                 r['matchup']=='targeted_vs_unrestricted' and r['role']=='targeted' else None)
            with self.assertRaisesRegex(ValueError,'nonfinite'):
                comp.read_target(g,4)

    def test_missing_stage_does_not_produce_reassuring_report(self):
        with tempfile.TemporaryDirectory() as t:
            with self.assertRaisesRegex(RuntimeError,'missing completed stage'):
                comp.analyze(Path(t),{'holdout_games':4})

    def test_v38_screen_defaults_current_and_rejects_legacy_template(self):
        qs=screen.questions(screen.DEFAULT_TEMPLATE)
        self.assertEqual(36,len(qs))
        self.assertTrue(all(q['rules']['battle_structure']=='THREE_ENGAGEMENTS' for q in qs))
        original=json.loads(screen.DEFAULT_TEMPLATE.read_text())
        original['rules']['battle_structure']='LEGACY_WHOLE_BATTLE'
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'old.json';path.write_text(json.dumps(original))
            with self.assertRaisesRegex(ValueError,'legacy templates are prohibited'):
                screen.questions(path)


if __name__=='__main__':unittest.main()
