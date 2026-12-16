"""Fast tests for generic frozen official/suppressed research adapter."""
import importlib.util
import sys
import json
import tempfile
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'bin'))
spec=importlib.util.spec_from_file_location('question_pair',ROOT/'bin/plant_question_pair.py')
mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)

class PairTests(unittest.TestCase):
    def test_two_unrelated_question_plans(self):
        for name in ('root-four-more','sapping-snapdragon'):
            plan=mod.launcher.make_plan(ROOT/f'doc/research/experiments/card-balance/questions/{name}.json')
            args=mod.paired_inputs(plan)
            self.assertIn('--cards',args)
            self.assertEqual(plan['target']['id'],args[args.index('--cards')+1])

    def test_frozen_command_uses_generic_targeted_research_effect(self):
        plan=mod.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more.json')
        cmd=mod.frozen_command(plan,plan,Path('target.weights'),Path('control.weights'),Path('out'),'f'*64)
        self.assertIn('--effect-variant=effect:RESEARCH_NO_EFFECT',cmd)
        self.assertIn('--effect-audience=targeted',cmd)

    def test_leakage_is_rejected(self):
        common={'matchup':'unrestricted_vs_baseline','sample':'0','seat':'0','role':'baseline',
                'win_share':'0','final_vp':'1','strike_vp':'0','plant_vp':'0'}
        affected=dict(common,matchup='targeted_vs_unrestricted',role='targeted',
                      output_immediate_vp='0',output_die_raise_pips='0',output_drawn_dice='0',output_drawn_pips='0')
        base=[dict(common),dict(affected)]
        changed=[dict(common,final_vp='2'),dict(affected)]
        with self.assertRaisesRegex(ValueError,'untreated control'):
            mod.check_isolation(base,changed)
        changed[0]['final_vp']='1'
        self.assertEqual('PASS',mod.check_isolation(base,changed)['untreated_control'])
        changed[1]['output_drawn_dice']='1'
        with self.assertRaisesRegex(ValueError,'mechanical'):
            mod.check_isolation(base,changed)

    def test_current_manifest_selected_among_historical_run_directories(self):
        plan=mod.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more-v38.json')
        expected=mod.official_run_signature(plan)
        with tempfile.TemporaryDirectory() as tmp:
            out=Path(tmp)
            def install(manifest):
                folder=out/mod.r3a.hashed(manifest)[:20]
                folder.mkdir()
                (folder/'manifest.json').write_text(json.dumps(manifest))
                return folder
            old=dict(expected, source_sha256='old-source')
            install(old)
            old_budget=dict(expected, settings={**expected['settings'], 'games':999})
            install(old_budget)
            current=install(dict(expected, study='official current test run'))
            self.assertEqual(current,mod.discover_result_dir(out,plan))
            # A second invocation must resolve the exact same resumable run.
            self.assertEqual(current,mod.discover_result_dir(out,plan))

    def test_current_manifest_absent_fails_instead_of_reusing_stale(self):
        plan=mod.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more-v38.json')
        stale=mod.official_run_signature(plan)
        stale['inputs_sha256']={**stale['inputs_sha256'],'data/Wisp_Cards.csv':'older-catalog'}
        with tempfile.TemporaryDirectory() as tmp:
            folder=Path(tmp)/mod.r3a.hashed(stale)[:20]
            folder.mkdir()
            (folder/'manifest.json').write_text(json.dumps(stale))
            with self.assertRaisesRegex(RuntimeError,'one current manifest-matched'):
                mod.discover_result_dir(Path(tmp),plan)

    def test_modified_manifest_directory_is_not_trusted(self):
        plan=mod.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more-v38.json')
        expected=mod.official_run_signature(plan)
        with tempfile.TemporaryDirectory() as tmp:
            folder=Path(tmp)/'unrelated-history'
            folder.mkdir()
            (folder/'manifest.json').write_text(json.dumps(expected))
            with self.assertRaisesRegex(RuntimeError,'one current manifest-matched'):
                mod.discover_result_dir(Path(tmp),plan)

    def test_missing_suppressed_condition_rejected(self):
        plan=mod.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more.json')
        plan['conditions']=[x for x in plan['conditions'] if x['name']!='suppressed']
        with self.assertRaisesRegex(ValueError,'suppressed'):
            mod.paired_inputs(plan)

if __name__=='__main__':unittest.main()
