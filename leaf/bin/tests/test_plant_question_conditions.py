"""A1 generic condition mapping and market integrity regression checks."""
import copy
import json
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_conditions as conditions

EXAMPLES = ROOT / 'doc/research/experiments/card-balance/questions'


class PlantQuestionConditionsTest(unittest.TestCase):
    def example(self, name='root-four-more.json'):
        return json.loads((EXAMPLES / name).read_text())

    def test_two_unrelated_questions_and_stability(self):
        for filename in ('root-four-more.json', 'sapping-snapdragon.json'):
            q = self.example(filename)
            self.assertEqual(conditions.resolve(q), conditions.resolve(q))
            self.assertEqual(conditions.resolve(q)['conditions'][0]['global_plant_overrides'], {})
            self.assertEqual(conditions.resolve(q)['conditions'][1]['target_role_effects'],
                             {q['target']['id']: 'RESEARCH_NO_EFFECT'})

    def test_generic_research_effects_without_card_dispatch(self):
        for effect in ('RESEARCH_NO_EFFECT', 'RESEARCH_GAIN_TWENTY_VP',
                       'RESEARCH_RAISE_DIE_PLUS_20', 'RESEARCH_DRAW_FOUR_DICE'):
            q = self.example('sapping-snapdragon.json')
            q['conditions'][1] = {'name': 'candidate', 'kind': 'effect_override',
                                   'scope': 'target_seat', 'effect': effect}
            result = conditions.resolve(q)['conditions'][1]
            self.assertEqual(result['target_role_effects'], {q['target']['id']: effect})
            self.assertEqual(result['global_plant_overrides'], {})

    def test_global_effect_separate_from_seat_effect(self):
        q = self.example()
        q['conditions'][1]['scope'] = 'all_players'
        result = conditions.resolve(q)['conditions'][1]
        self.assertEqual(result['global_plant_overrides'],
                         {q['target']['id']: {'effect': 'RESEARCH_NO_EFFECT'}})
        self.assertFalse(result['target_role_effects'])

    def test_reject_illegal_market_changes(self):
        q = self.example()
        with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
            path = Path(tmp) / 'override.csv'
            rel = str(path.relative_to(ROOT))
            path.write_text('card_id,type,cost,available,scoring,effect\nRoot_05_02,,7,,,\n')
            q['conditions'][1] = {'name': 'moved', 'kind': 'plant_override',
                                   'scope': 'all_players', 'override_file': rel}
            with self.assertRaisesRegex(conditions.ConditionError, 'nine-slot Grove'):
                conditions.resolve(q)
            q['conditions'][1]['scope'] = 'target_seat'
            with self.assertRaisesRegex(conditions.ConditionError, 'target_seat supports'):
                conditions.resolve(q)

    def test_reject_outside_grove_intervention(self):
        q = self.example()
        with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
            path = Path(tmp) / 'override.csv'
            path.write_text('card_id,type,cost,available,scoring,effect\nRoot_05_01,,,,,RESEARCH_NO_EFFECT\n')
            q['conditions'][1] = {'name': 'outside', 'kind': 'plant_override',
                                   'scope': 'all_players', 'override_file': str(path.relative_to(ROOT))}
            with self.assertRaisesRegex(conditions.ConditionError, 'outside the nine-card Grove'):
                conditions.resolve(q)


if __name__ == '__main__':
    unittest.main()
