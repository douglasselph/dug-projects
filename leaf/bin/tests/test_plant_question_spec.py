"""Schema-v1 Plant research questions: deterministic resolution and fail-closed cases."""
import copy
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_spec as spec

EXAMPLES = ROOT / 'doc/research/experiments/card-balance/questions'


class PlantQuestionSpecTest(unittest.TestCase):
    def source(self, name='root-four-more.json'):
        return json.loads((EXAMPLES / name).read_text())

    def rejected(self, data, message):
        with self.assertRaisesRegex(spec.QuestionError, message):
            spec.validate(data)

    def test_unrelated_examples_and_deterministic_resolution(self):
        for filename in ('root-four-more.json', 'sapping-snapdragon.json'):
            with self.subTest(filename=filename):
                data = self.source(filename)
                result = spec.validate(data)
                self.assertEqual(result, spec.validate(data))
                self.assertEqual(len(result['grove']), 9)
                self.assertEqual(result['status'], 'VALIDATED_INPUT_ONLY_NOT_EXECUTED')
                self.assertTrue(all(item['fingerprint'] for item in result['grove']))
                self.assertIn('canonical_files', result['rules'])

    def test_battle_structure_requires_versioned_name(self):
        q = self.source()
        self.assertEqual('LEGACY_WHOLE_BATTLE', q['rules']['battle_structure'])
        q['rules']['battle_structure'] = 'THREE_ENGAGEMENTS'
        self.assertEqual('THREE_ENGAGEMENTS', spec.validate(q)['rules']['battle_structure'])
        q['rules']['battle_structure'] = 'CANONICAL'
        self.rejected(q, 'unknown battle_structure')

    def test_stale_or_unknown_target(self):
        q = self.source()
        q['target']['id'] = 'Root_05_BAD'
        self.rejected(q, 'unknown/stale target')
        q = self.source()
        q['target']['fingerprint'] = 'deadbeef'
        self.rejected(q, 'fingerprint stale')
        q = self.source()
        q['target']['title'] = 'old name'
        self.rejected(q, 'title does not match')

    def test_bad_grove(self):
        q = self.source()
        q['grove'][0] = q['grove'][1]
        self.rejected(q, 'duplicate Grove')
        q = self.source()
        q['grove'][0] = 'Root_05_01'
        self.rejected(q, 'target Plant is absent')
        q = self.source()
        q['grove'][0] = 'Flower_14_01'
        self.rejected(q, 'duplicate Grove|exactly one')

    def test_unsupported_effect_and_incompatible_stage(self):
        q = self.source()
        q['conditions'][1] = {'name': 'candidate', 'kind': 'effect_override',
                              'scope': 'target_seat', 'effect': 'NOT_AN_EFFECT'}
        self.rejected(q, 'unknown executable GameEffect')
        q = self.source()
        q['stages'] = ['countersearch','heldout_evaluation']
        self.rejected(q, 'requires targeted_discovery')

    def test_missing_weight_and_invalid_counts(self):
        q = self.source()
        q['policies']['frozen_weights'] = ['data/ai/missing-example.weights']
        self.rejected(q, 'does not exist')
        q = self.source()
        q['player_counts'] = [2, 5]
        self.rejected(q, 'player_counts')

    def test_seed_budget_and_unknown_fields(self):
        q = self.source()
        q['seeds']['holdout'] = q['seeds']['mechanical']
        self.rejected(q, 'holdout seed')
        q = self.source()
        q['budgets']['elites'] = 100
        self.rejected(q, 'elites exceeds')
        q = self.source()
        q['mystery'] = 'abc'
        self.rejected(q, 'unknown keys')


if __name__ == '__main__':
    unittest.main()
