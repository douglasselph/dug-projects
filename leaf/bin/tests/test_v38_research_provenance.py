"""Mechanical provenance gates; does not train policies or launch Gradle."""
import importlib.machinery
import importlib.util
import json
import tempfile
import unittest
from pathlib import Path
import sys

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'bin'))
from lib import research_ruleset_provenance as provenance
loader=importlib.machinery.SourceFileLoader('question_v38',str(ROOT/'bin/plant_question'))
spec=importlib.util.spec_from_loader(loader.name,loader)
question=importlib.util.module_from_spec(spec);loader.exec_module(question)

class ResearchRulesetProvenanceTest(unittest.TestCase):
    def test_current_and_legacy_provenance_are_distinct(self):
        old=provenance.collect('LEGACY_WHOLE_BATTLE')
        new=provenance.collect('THREE_ENGAGEMENTS')
        self.assertEqual('v38-01',new['game_revision'])
        self.assertNotEqual(old['fingerprint'],new['fingerprint'])
        self.assertIn('doc/legacy/Leaf_and_Let_Die_v38-01.pdf',new['rulebook']['path'])
        self.assertEqual(64,len(new['source_sha256']))
        self.assertEqual(7,len(new['inputs_sha256']))
        self.assertIn('data/Round_Cards.csv', new['inputs_sha256'])
        self.assertNotIn('data/Turn_Cards.csv', new['inputs_sha256'])
        with self.assertRaisesRegex(ValueError,'mismatch'):
            provenance.compatible(old,new)
        with self.assertRaisesRegex(ValueError,'historical/unverified'):
            provenance.compatible({'battle_structure':'THREE_ENGAGEMENTS'},new)
        self.assertTrue(provenance.compatible(new,new))

    def test_invalid_structure_or_missing_source_fails(self):
        with self.assertRaisesRegex(ValueError,'Unsupported'):
            provenance.collect('CANONICAL')
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(FileNotFoundError):
                provenance.collect('THREE_ENGAGEMENTS',d)

    def test_fresh_v38_questions_route_same_generic_runner(self):
        ids=[]
        for name in ('root-four-more','sapping-snapdragon'):
            plan=question.make_plan(ROOT/f'doc/research/experiments/card-balance/questions/{name}-v38.json')
            self.assertEqual('THREE_ENGAGEMENTS',plan['rules']['battle_structure'])
            self.assertEqual('THREE_ENGAGEMENTS',plan['ruleset_provenance']['battle_structure'])
            args=question.execution_args({**plan,'units':[u for u in plan['units'] if u['stage'] in question.SUPPORTED_R3A_STAGES]},'official',2)
            self.assertEqual('THREE_ENGAGEMENTS',args[args.index('--battle-structure')+1])
            self.assertTrue(any('battle-three_engagements' in str(x) for x in args))
            ids.append(plan['target']['id'])
        self.assertEqual(2,len(set(ids)))

    def test_v38_plan_is_deterministic_and_separate_from_legacy(self):
        old=question.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more.json')
        path=ROOT/'doc/research/experiments/card-balance/questions/root-four-more-v38.json'
        new=question.make_plan(path)
        self.assertEqual(new,question.make_plan(path))
        self.assertNotEqual(old['ruleset_provenance']['fingerprint'],new['ruleset_provenance']['fingerprint'])
        self.assertNotEqual(old['fingerprint'],new['fingerprint'])

if __name__=='__main__':unittest.main()
