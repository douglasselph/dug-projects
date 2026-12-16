"""Offline evidence audit catches fake countersearch success without Java."""
import csv
import hashlib
import io
import json
from pathlib import Path
import sys
import tarfile
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'bin'))
import audit_v38_competitive_evidence as audit


def make_archive(path, *, corrupt=None, status='COMPLETE_EXPLORATORY_NOT_BALANCE_CERTIFIED'):
    n = 4
    contents = {
        'manifest.json': json.dumps({'options': {'holdout_games': n, 'battle_structure': 'THREE_ENGAGEMENTS'}}).encode(),
        'run-status.json': json.dumps({'status': status}).encode(),
    }
    weights = {'official-targeted-train': b'S', 'official-unrestricted-train': b'G',
               'adapted-suppressed-train': b'S', 'adapted-raise20-train': b'T',
               'counter-official-train': b'C', 'counter-raise20-train': b'G'}
    for stage, data in weights.items():
        contents[f'stages/{stage}/champion.weights'] = data
    for stage in audit.EVALS:
        stream = io.StringIO()
        fields = ['matchup', 'sample', 'role', 'seat', *audit.METRICS]
        writer = csv.DictWriter(stream, fieldnames=fields, delimiter='\t')
        writer.writeheader()
        for name, a, b in audit.PAIRS:
            for sample in range(n):
                for role, seat in ((a,sample%2),(b,1-sample%2)):
                    row = dict.fromkeys(fields, '0')
                    row.update(matchup=name, sample=str(sample), role=role, seat=str(seat),
                               win_share='0.5', final_vp='20', strike_vp='10', plant_vp='5',
                               output_resolutions='1', output_die_raise_pips='4',
                               output_immediate_vp='0', target_purchases='1', target_grafted='1')
                    if role == 'targeted' and name == 'targeted_vs_unrestricted':
                        if stage in ('frozen-suppressed','adapted-suppressed-eval'):
                            row['output_die_raise_pips'] = '0'
                        if stage == 'frozen-vp20':
                            row['output_die_raise_pips']='0'
                            row['output_immediate_vp']='20'
                    writer.writerow(row)
        text = stream.getvalue().encode()
        prefix = f'stages/{stage}/'
        targeted = ('adapted-suppressed-train' if stage=='adapted-suppressed-eval'
                    else 'adapted-raise20-train' if stage in ('adapted-raise20-eval','counter-raise20-eval')
                    else 'official-targeted-train')
        opponent = ('counter-official-train' if stage=='counter-official-eval'
                    else 'counter-raise20-train' if stage=='counter-raise20-eval'
                    else 'official-unrestricted-train')
        cmd = ['--phase=evaluate', '--objective=targeted', '--target-id=Root_05_02',
               '--effect-variant='+audit.EFFECT_BY_EVAL[stage], '--effect-audience=targeted',
               '--seed=123', '--strategy-seed=456',
               '--battle-structure=THREE_ENGAGEMENTS',f'--holdout-games={n}',
               '--targeted=/test/stages/'+targeted+'/champion.weights',
               '--unrestricted=/test/stages/'+opponent+'/champion.weights']
        ident = {'fingerprint': audit.sha(stage.encode()), 'command': cmd}
        marker = ':'.join([ident['fingerprint'],audit.sha(weights[targeted]),
                           audit.sha(weights[opponent]),audit.sha(text)])
        contents[prefix+'stage-identity.json'] = json.dumps(ident).encode()
        contents[prefix+'holdout.tsv'] = text
        contents[prefix+'holdout.tsv.complete'] = marker.encode()
    by_stage = {name:list(csv.DictReader(io.StringIO(contents[f'stages/{name}/holdout.tsv'].decode()),
                                         delimiter='\t')) for name in audit.EVALS}
    mapping = {'frozen-suppressed':'frozen-suppressed',
               'frozen-raise20':'frozen-raise20', 'frozen-vp20':'frozen-vp20',
               'adapted-suppressed':'adapted-suppressed-eval',
               'adapted-raise20':'adapted-raise20-eval',
               'counter-official':'counter-official-eval',
               'counter-raise20':'counter-raise20-eval'}
    comp = {}
    for key, stage in mapping.items():
        reference='adapted-raise20-eval' if key=='counter-raise20' else 'official-eval'
        comp[key]={'paired_delta':{metric:{'mean_delta':audit.deltas(by_stage[reference],
                           by_stage[stage],metric)['mean']} for metric in
                           ('win_share','final_vp','output_die_raise_pips')}}
    contents['assessment.json'] = json.dumps({'ruleset':'THREE_ENGAGEMENTS','comparisons':comp}).encode()
    if corrupt:
        contents[corrupt] += b'tamper'
    with tarfile.open(path,'w:gz') as out:
        for name, data in contents.items():
            entry=tarfile.TarInfo(name)
            entry.size=len(data)
            out.addfile(entry,io.BytesIO(data))


class EvidenceAuditTest(unittest.TestCase):
    def test_discovery_does_not_count_identical_weight_as_new_strategy(self):
        hashes={'original-generalist':'g','official-specialist':'s',
                'adapted-suppressed':'s','adapted-raise20':'a',
                'counter-official':'c','counter-raise20':'g'}
        comparisons={key:{'win_share':{'mean':value,'approx_95_ci':[value-0.1,value+0.1]}}
                     for key,value in [('counter-official',0.12),('counter-raise20',0.0)]}
        flags=audit.discovery(hashes,comparisons)
        self.assertFalse(flags['adapted-suppressed']['distinct_weights'])
        self.assertTrue(flags['adapted-raise20']['distinct_weights'])
        self.assertFalse(flags['counter-official']['observed_challenge_improvement'])
        self.assertFalse(flags['counter-raise20']['observed_challenge_improvement'])

    def test_counter_must_win_against_reference_on_holdout_not_just_change_weights(self):
        hashes={'original-generalist':'g','official-specialist':'s',
                'adapted-suppressed':'x','adapted-raise20':'a',
                'counter-official':'c','counter-raise20':'d'}
        comparisons={'counter-official':{'win_share':{'mean':-0.04,'approx_95_ci':[-0.11,0.03]}},
                     'counter-raise20':{'win_share':{'mean':-0.20,'approx_95_ci':[-0.3,-0.1]}}}
        flags=audit.discovery(hashes,comparisons)
        self.assertTrue(flags['counter-official']['observed_challenge_improvement'])
        self.assertFalse(flags['counter-official']['confirmed_challenge_improvement'])
        self.assertTrue(flags['counter-raise20']['confirmed_challenge_improvement'])

    def test_completed_archive_roundtrip_reports_no_false_counter(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)/'data.tgz';make_archive(p)
            result=audit.audit(p)
            self.assertEqual('EVIDENCE_VERIFIED_RESEARCH_LIMITED',result['status'])
            self.assertEqual(4,result['holdout_games_per_matchup'])
            self.assertFalse(result['policy_discovery']['counter-raise20']['observed_challenge_improvement'])
            self.assertFalse(result['policy_discovery']['adapted-suppressed']['distinct_weights'])
            self.assertIn('No card-balance verdict.',audit.markdown(result))

    def test_tampered_holdout_is_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)/'data.tgz';make_archive(p,corrupt='stages/official-eval/holdout.tsv')
            with self.assertRaisesRegex(ValueError,'altered or incomplete checkpoint marker'):
                audit.audit(p)

    def test_noncomplete_archive_is_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)/'data.tgz';make_archive(p,status='FAIL_INCOMPLETE')
            with self.assertRaisesRegex(ValueError,'completed study'):
                audit.audit(p)

    def test_mismatched_heldout_seed_schedule_is_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)/'data.tgz'
            make_archive(p)
            with tarfile.open(p, 'r:gz') as source:
                data={m.name:source.extractfile(m).read() for m in source if m.isfile()}
            key='stages/frozen-raise20/stage-identity.json'
            ident=json.loads(data[key]);ident['command']=[part.replace('--seed=123','--seed=999')
                for part in ident['command']]
            data[key]=json.dumps(ident).encode()
            with tarfile.open(p, 'w:gz') as dest:
                for name, raw in data.items():
                    member=tarfile.TarInfo(name);member.size=len(raw)
                    dest.addfile(member,io.BytesIO(raw))
            with self.assertRaisesRegex(ValueError,'seed and strategy-seed schedules differ'):
                audit.audit(p)

    def test_wrong_intervention_in_archive_is_rejected(self):
        with tempfile.TemporaryDirectory() as t:
            p=Path(t)/'data.tgz';make_archive(p)
            with tarfile.open(p, 'r:gz') as source:
                data={m.name:source.extractfile(m).read() for m in source if m.isfile()}
            key='stages/frozen-raise20/stage-identity.json'
            ident=json.loads(data[key]);ident['command']=[part.replace(
                '--effect-variant=effect:RESEARCH_RAISE_DIE_PLUS_20',
                '--effect-variant=official') for part in ident['command']]
            data[key]=json.dumps(ident).encode()
            with tarfile.open(p, 'w:gz') as dest:
                for name, raw in data.items():
                    member=tarfile.TarInfo(name);member.size=len(raw)
                    dest.addfile(member,io.BytesIO(raw))
            with self.assertRaisesRegex(ValueError,'wrong effect condition'):
                audit.audit(p)

    def test_cannot_resolve_weight_paths_outside_known_stages(self):
        with self.assertRaisesRegex(ValueError,'not under staged research'):
            audit.champ_from_argument('/tmp/champion.weights')
        with self.assertRaisesRegex(ValueError,'unknown stage champion'):
            audit.champ_from_argument('/tmp/stages/unknown/champion.weights')


if __name__ == '__main__':
    unittest.main()
