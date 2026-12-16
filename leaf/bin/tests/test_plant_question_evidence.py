"""Deterministic tests for v38 two-question pilot evidence reader."""
import csv
import io
import importlib.util
import json
from pathlib import Path
import tarfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
MODULE = ROOT / 'bin/plant_question_evidence.py'
spec = importlib.util.spec_from_file_location('plant_question_evidence', MODULE)
e = importlib.util.module_from_spec(spec)
spec.loader.exec_module(e)


def tgz(files):
    out = io.BytesIO()
    with tarfile.open(fileobj=out, mode='w:gz') as t:
        for name, data in files.items():
            payload = data if isinstance(data, bytes) else (json.dumps(data) if not isinstance(data, str) else data).encode()
            meta = tarfile.TarInfo(name)
            meta.size = len(payload)
            t.addfile(meta, io.BytesIO(payload))
    return out.getvalue()


def row(matchup, role, seat, sample, output=0):
    return dict(matchup=matchup, role=role, seat=str(seat), sample=str(sample),
        win_share='1', final_vp='20', strike_vp='10', plant_vp='5',
        target_purchases='2', target_grafted='2', target_cultivation_resolutions=str(output),
        target_battle_resolutions='0', target_other_resolutions='0',
        output_resolutions=str(output), output_immediate_vp='0',
        output_die_raise_pips=str(output*3), output_drawn_dice='0',
        output_drawn_pips='0')


def rows(effect):
    return [row(matchup, role, sample%2, sample, effect if role == 'targeted' and matchup.startswith('targeted_vs_') else 0)
            for matchup, roles in (('targeted_vs_unrestricted', ('targeted', 'unrestricted')),
                                  ('targeted_vs_baseline', ('targeted', 'baseline')),
                                  ('unrestricted_vs_baseline', ('unrestricted', 'baseline')))
            for sample in range(2) for role in roles]


def tsv(records):
    f = io.StringIO()
    w = csv.DictWriter(f, fieldnames=list(records[0]), delimiter='\t', lineterminator='\n')
    w.writeheader()
    w.writerows(records)
    return f.getvalue()


def build_mock(tamper=False):
    provenance = {'battle_structure':'THREE_ENGAGEMENTS', 'game_revision':'v38-01',
                  'fingerprint':'same-ruleset'}
    files = {}
    questions=[]
    for title, cid in (('Root Four More','Root_05_02'),('Sapping Snapdragon','Flower_11_03')):
        qid=title.lower().replace(' ','-')
        questions.append({'id':qid, 'target':title, 'plan_fingerprint':qid+'-plan'})
        grove=[{'id': f'Card_{i}', 'title': f'Card {i}'} for i in range(8)] + [{'id':cid,'title':title}]
        plan={'question_id':qid, 'fingerprint':qid+'-plan',
              'ruleset_provenance':provenance, 'target':{'id':cid,'title':title},
              'grove':grove, 'units':[{'budget':{'holdout_games':2}}]}
        official=rows(1)
        suppressed=rows(0)
        # The no-op effect may still resolve but has zero measurable output.
        suppressed[0]['output_resolutions']='1'
        paired=e.check_pair(official,suppressed)
        findings={'untreated_control':'PASS','suppressed_output':'PASS',
                  'matched_targeted_vs_unrestricted':{
                    col:{'paired_mean_delta':val} for col,val in
                    paired['suppressed_minus_official_targeted_vs_unrestricted'].items()}}
        p=tgz({'manifest.json':{'selection':[{'grove':[x['id'] for x in grove]}],
                  'selected_cards':{cid:{}}, 'ruleset_provenance':provenance},
               'question-plan.json':plan,'paired-findings.json':findings,
               f'{cid}/context-00/holdout/holdout.tsv':tsv(official),
               'paired-suppressed/holdout.tsv':tsv(suppressed)})
        a=tgz({'manifest.json':{'question_id':qid,'plan_fingerprint':qid+'-plan',
                    'ruleset_provenance':provenance, 'scope':'BUY_POLICY_ONLY',
                    'status':'EXPLORATORY_NO_BALANCE_VERDICT',
                    'stages':['adapted_training','adapted_evaluation','countersearch_training','countersearch_evaluation']},
               'stages/adapted_evaluation/holdout.tsv':tsv(rows(0)),
               'stages/countersearch_evaluation/holdout.tsv':tsv(rows(1))})
        for suffix, data in (('paired-frozen',p),('adapted-countersearch',a)):
            name=f'{qid}-{suffix}.tgz'
            files['stage-archives/'+name]=data
    verification={'status':'PASS_TWO_V38_QUESTION_COHORTS_EXPLORATORY_ONLY',
                  'questions':questions, 'steps':[{'exit_code':0}],
                  'ruleset_provenance':provenance,
                  'archives':[{'filename':name.rsplit('/',1)[1], 'sha256':e.sha256(data)}
                              for name,data in files.items()]}
    files['verification/verification.json']=json.dumps(verification)
    if tamper:
        name=next(x for x in files if x.endswith('paired-frozen.tgz'))
        files[name] = files[name] + b'tampered'
    return tgz(files)


class EvidenceTest(unittest.TestCase):
    def test_end_to_end_two_questions(self):
        data=e.analyze(build_mock())
        self.assertEqual(data['verification'],'PASS_TWO_DISTINCT_V38_PLANT_QUESTIONS')
        self.assertEqual(len(data['assessments']),2)
        for q in data['assessments']:
            self.assertEqual(q['assessment'],'INVESTIGATE_INSUFFICIENT_EVIDENCE')
            self.assertTrue(q['checks']['paired_suppression_isolated'])
            self.assertEqual(q['stages']['official_frozen']['observations'],2)
            self.assertIn('## '+q['target']['title'], e.markdown(data))

    def test_tampered_embedded_archive_is_rejected(self):
        with self.assertRaisesRegex(e.EvidenceError, 'checksum-mismatched'):
            e.analyze(build_mock(tamper=True))

    def test_unaffected_control_must_be_identical(self):
        a=rows(1); b=rows(0)
        b[-1]['final_vp']='999'
        with self.assertRaisesRegex(e.EvidenceError, 'unaffected controls'):
            e.check_pair(a,b)

    def test_suppressed_activation_is_not_mechanical_output(self):
        a=rows(1); b=rows(0)
        b[0]['output_resolutions']='1'
        self.assertEqual(e.check_pair(a,b)['suppressed_noop_resolution_count'], 1)
        b[0]['output_die_raise_pips']='1'
        with self.assertRaisesRegex(e.EvidenceError, 'nonzero mechanical'):
            e.check_pair(a,b)

    def test_missing_pair_and_missing_column_rejected(self):
        a=rows(1); b=rows(0)
        with self.assertRaisesRegex(e.EvidenceError, 'keys differ'):
            e.check_pair(a,b[:-1])
        files={'a.tsv': 'matchup\tsample\nfoo\t0\n'.encode()}
        with self.assertRaisesRegex(e.EvidenceError, 'missing required columns'):
            e.read_tsv(files,'a.tsv')

    def test_no_premature_balance_verdict(self):
        self.assertIn('NOT card balance',e.analyze(build_mock())['interpretation'])


if __name__ == '__main__':
    unittest.main()
