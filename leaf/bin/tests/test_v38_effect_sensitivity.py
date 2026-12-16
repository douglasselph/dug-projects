"""Deterministic current-v38 sensitivity gate invariants; no JVM required."""
import importlib.util
import io
import json
import tarfile
import tempfile
import csv
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'bin'))
spec = importlib.util.spec_from_file_location('v38_sensitivity', ROOT/'bin/verify_v38_effect_sensitivity.py')
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


def row(sample, matchup, role, output_resolutions=1, pips=4, vp=0):
    return dict(matchup=matchup, role=role, sample=str(sample), seat=str(sample % 2),
                output_resolutions=str(output_resolutions),
                output_die_raise_pips=str(pips), output_immediate_vp=str(vp),
                output_drawn_dice='0', output_drawn_pips='0',
                win_share='0.5', final_vp='20', strike_vp='10')


def cohorts():
    official = [row(i,'targeted_vs_unrestricted','targeted') for i in range(4)]
    official += [row(i,'unrestricted_vs_baseline','baseline',0,0) for i in range(4)]
    return official


class SensitivityTest(unittest.TestCase):
    def test_failure_report_does_not_hide_incomplete_status(self):
        report = mod.markdown_report({'status': 'FAIL_INCOMPLETE',
                                      'error': 'mechanical archive unavailable'})
        self.assertIn('FAIL_INCOMPLETE', report)
        self.assertIn('mechanical archive unavailable', report)
        self.assertIn('not a card-balance verdict', report)

    def test_current_v38_plan_uses_only_root_four_more(self):
        p = mod.pilot_plan()
        self.assertEqual('Root_05_02', p['target']['id'])
        self.assertEqual('THREE_ENGAGEMENTS', p['rules']['battle_structure'])
        self.assertEqual({'raise20', 'vp20'}, set(mod.CONTROLS))

    def test_suppression_is_exercised_and_zero_output(self):
        a = cohorts()
        b = [dict(x) for x in a]
        for x in b:
            if x['matchup'] == 'targeted_vs_unrestricted':
                x.update(output_die_raise_pips='0', output_resolutions='1')
        res = mod.assess_control(a,b,'suppressed')
        self.assertEqual('PASS_DISABLED_ZERO_OUTPUT',res['status'])
        self.assertEqual(4,res['official_resolutions'])
        self.assertEqual(0,res['intervention_output_totals']['output_die_raise_pips'])
        self.assertEqual(4,res['outcome_differences']['win_share']['n'])

    def test_suppression_with_any_output_fails(self):
        a = cohorts(); b = [dict(x) for x in a]
        for x in b:
            if x['matchup'] == 'targeted_vs_unrestricted': x['output_die_raise_pips'] = '0'
        b[0]['output_drawn_dice'] = '1'
        with self.assertRaisesRegex(mod.SensitivityError,'suppressed effect'):
            mod.assess_control(a,b,'suppressed')

    def test_vp20_requires_exact_output_per_resolution(self):
        a=cohorts(); b=[dict(x) for x in a]
        for x in b:
            if x['matchup']=='targeted_vs_unrestricted':
                x.update(output_die_raise_pips='0', output_immediate_vp='20')
        self.assertEqual('MECHANICAL_CONTROL_EXERCISED',mod.assess_control(a,b,'vp20')['status'])
        b[1]['output_immediate_vp'] = '19'
        with self.assertRaisesRegex(mod.SensitivityError,'exactly 20 VP'):
            mod.assess_control(a,b,'vp20')

    def test_raise20_can_be_constrained_without_false_positive(self):
        a=cohorts(); b=[dict(x) for x in a]
        for x in b:
            if x['matchup']=='targeted_vs_unrestricted':
                x['output_die_raise_pips']='0'
        self.assertEqual('EXERCISED_BUT_CAPPED_OR_NO_GAIN',mod.assess_control(a,b,'raise20')['status'])
        b[0]['output_die_raise_pips']='7'
        self.assertEqual('MECHANICAL_CONTROL_EXERCISED',mod.assess_control(a,b,'raise20')['status'])

    def test_incomplete_exposure_not_accepted(self):
        a=cohorts(); b=[dict(x) for x in a]
        for x in b:
            if x['matchup']=='targeted_vs_unrestricted':
                x.update(output_die_raise_pips='0',output_resolutions='0')
        self.assertEqual('NOT_EXERCISED',mod.assess_control(a,b,'vp20')['status'])
        self.assertEqual('SUPPRESSED_ZERO_OUTPUT_UNEXERCISED',mod.assess_control(a,b,'suppressed')['status'])
        a[0]['output_resolutions']='0';a[1]['output_resolutions']='0';
        a[2]['output_resolutions']='0';a[3]['output_resolutions']='0';
        with self.assertRaisesRegex(mod.SensitivityError,'did not resolve'):
            mod.assess_control(a,b,'raise20')

    def test_untreated_mismatch_and_key_duplication_fail_closed(self):
        a=cohorts(); b=[dict(x) for x in a]
        b[-1]['final_vp']='99'
        with self.assertRaisesRegex(mod.SensitivityError,'untreated matchup'):
            mod.assess_control(a,b,'raise20')
        with self.assertRaisesRegex(mod.SensitivityError,'duplicate or unmatched'):
            mod.assess_control(a,b+[b[-1]],'raise20')

    def test_non_finite_measurement_is_rejected(self):
        a=cohorts(); b=[dict(x) for x in a]
        b[0]['output_die_raise_pips']='nan'
        with self.assertRaisesRegex(mod.SensitivityError,'non-finite'):
            mod.assess_control(a,b,'raise20')

    def test_suppression_no_activations_remains_inconclusive_not_false_nonzero_failure(self):
        a = cohorts()
        def intervention(effect):
            b = [dict(x) for x in a]
            for x in b:
                if x['matchup'] != 'targeted_vs_unrestricted':
                    continue
                if effect == 'suppressed':
                    x.update(output_resolutions='0', output_die_raise_pips='0')
                elif effect == 'vp20':
                    x.update(output_immediate_vp='20', output_die_raise_pips='0')
                elif effect == 'raise20':
                    x.update(output_die_raise_pips='10')
            return mod.assess_control(a, b, effect)
        controls = {name: intervention(name) for name in ('suppressed', 'raise20', 'vp20')}
        self.assertEqual('SUPPRESSED_ZERO_OUTPUT_UNEXERCISED', controls['suppressed']['status'])
        self.assertTrue(controls['suppressed']['suppressed_output_zero'])
        status, exit_code = mod.classify_calibration(controls)
        self.assertEqual('INCONCLUSIVE_SUPPRESSION_NEVER_ACTIVATED', status)
        self.assertEqual(2, exit_code)
        report = mod.markdown_report({'status': status, 'controls': controls})
        self.assertIn('never activated', report)
        self.assertNotIn('suppression control did not produce zero output', report)
        # A genuinely exercised no-op can clear the mechanical control gate.
        controls['suppressed'] = mod.assess_control(a, [dict(r, output_die_raise_pips='0')
            if r['matchup'] == 'targeted_vs_unrestricted' else dict(r) for r in a], 'suppressed')
        self.assertEqual(('PASS_MECHANICAL_CONTROLS_ONLY_COMPETITIVE_SENSITIVITY_UNPROVEN', 0),
                         mod.classify_calibration(controls))

    def test_offline_archive_reassessment_requires_matching_real_rows(self):
        a = cohorts()
        def make(effect):
            rows = [dict(x) for x in a]
            for x in rows:
                if x['matchup'] != 'targeted_vs_unrestricted':
                    continue
                if effect == 'suppressed':
                    x.update(output_resolutions='0', output_die_raise_pips='0')
                if effect == 'raise20':
                    x['output_die_raise_pips'] = '10'
                if effect == 'vp20':
                    x.update(output_immediate_vp='20', output_die_raise_pips='0')
            return rows
        def tsv(rows):
            buf = io.StringIO()
            writer = csv.DictWriter(buf, fieldnames=list(rows[0]), delimiter='\t', lineterminator='\n')
            writer.writeheader()
            writer.writerows(rows)
            return buf.getvalue().encode()
        with tempfile.TemporaryDirectory() as folder:
            archive_path = Path(folder) / 'historical.tgz'
            with tarfile.open(archive_path, 'w:gz') as archive:
                contents = {'sensitivity.json': json.dumps({
                    'schema': 'v38-effect-sensitivity-v1',
                    'status': 'FAIL_INCOMPLETE', 'error': 'suppression control did not produce zero output',
                    'ruleset_provenance': {'battle_structure': 'THREE_ENGAGEMENTS'},
                }).encode(), 'official.tsv': tsv(a)}
                for effect in ('suppressed', 'raise20', 'vp20'):
                    contents[f'{effect}.tsv'] = tsv(make(effect))
                for name, blob in contents.items():
                    entry = tarfile.TarInfo(name)
                    entry.size = len(blob)
                    archive.addfile(entry, io.BytesIO(blob))
            results, code = mod.reassess_archive(archive_path)
            self.assertEqual('INCONCLUSIVE_SUPPRESSION_NEVER_ACTIVATED', results['status'])
            self.assertEqual(2, code)
            self.assertNotIn('error', results)
            self.assertEqual('ARCHIVE_ONLY_NO_SIMULATION', results['reassessment']['type'])
            self.assertEqual('MECHANICAL_CONTROL_EXERCISED', results['controls']['vp20']['status'])
            # Invalid source rows must fail rather than be relabeled.
            with tarfile.open(archive_path, 'w:gz') as archive:
                for name, blob in contents.items():
                    if name == 'vp20.tsv':
                        blob = tsv(make('vp20')[:-1])
                    entry = tarfile.TarInfo(name)
                    entry.size = len(blob)
                    archive.addfile(entry, io.BytesIO(blob))
            with self.assertRaisesRegex(mod.SensitivityError, 'unmatched'):
                mod.reassess_archive(archive_path)

    def test_frozen_effect_options_preserve_suppression_default(self):
        plan = mod.pilot_plan()
        base = mod.pair.frozen_command(plan,plan,Path('a.weights'),Path('b.weights'),Path('result'),'a'*64)
        self.assertIn('--effect-variant=effect:RESEARCH_NO_EFFECT',base)
        for effect in mod.CONTROLS.values():
            cmd = mod.pair.frozen_command(plan,plan,Path('a.weights'),Path('b.weights'),Path('result'),'a'*64,
                                          effect_variant=effect)
            self.assertIn('--effect-variant=effect:'+effect,cmd)
            self.assertIn('--effect-audience=targeted',cmd)
        with self.assertRaisesRegex(ValueError, 'unsupported'):
            mod.pair.frozen_command(plan,plan,Path('a.weights'),Path('b.weights'),Path('result'),'a'*64,
                                    effect_variant='IGNORED_UNKNOWN')


if __name__=='__main__':
    unittest.main()
