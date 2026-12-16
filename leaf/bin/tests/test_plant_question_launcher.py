"""Planner and R3A compatibility tests; no JVM or Gradle required."""
import importlib.machinery
import importlib.util
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
loader = importlib.machinery.SourceFileLoader('plant_question_cli', str(ROOT / 'bin/plant_question'))
sp = importlib.util.spec_from_loader(loader.name, loader)
launcher = importlib.util.module_from_spec(sp)
loader.exec_module(launcher)
QUESTIONS = ROOT / 'doc/research/experiments/card-balance/questions'


class PlantQuestionLauncherTest(unittest.TestCase):
    def test_two_unrelated_questions_get_full_plans(self):
        plans = [launcher.make_plan(QUESTIONS / (name + '.json')) for name in
                 ('root-four-more', 'sapping-snapdragon')]
        self.assertNotEqual(plans[0]['target']['id'], plans[1]['target']['id'])
        for plan in plans:
            self.assertEqual(36, len(plan['units']))
            self.assertEqual('PLAN_ONLY_NO_EVIDENCE', plan['status'])
            self.assertTrue(all(u['status'] == 'PLANNED_NOT_EXECUTED' for u in plan['units']))
            self.assertEqual(9, len(plan['grove']))
            self.assertEqual(64, len(plan['fingerprint']))

    def test_plan_determinism(self):
        path = QUESTIONS / 'root-four-more.json'
        self.assertEqual(launcher.make_plan(path), launcher.make_plan(path))

    def test_execution_rejects_unimplemented_stages(self):
        plan = launcher.make_plan(QUESTIONS / 'root-four-more.json')
        with self.assertRaisesRegex(ValueError, 'A1.5'):
            launcher.execution_args(plan, 'official', 2)

    def test_execution_rejects_seat_scoped_condition(self):
        plan = launcher.make_plan(QUESTIONS / 'root-four-more.json')
        with self.assertRaisesRegex(ValueError, 'official/all_players'):
            launcher.execution_args(plan, 'suppressed', 2)

    def test_execution_accepts_only_exact_legacy_cohort(self):
        plan = launcher.make_plan(QUESTIONS / 'root-four-more.json')
        plan['units'] = [u for u in plan['units'] if u['stage'] in launcher.SUPPORTED_R3A_STAGES]
        cmd = launcher.execution_args(plan, 'official', 2)
        self.assertIn('--effect-variant', cmd)
        self.assertEqual('official', cmd[cmd.index('--effect-variant') + 1])
        self.assertIn('--no-build', ['--no-build'] + cmd)
        changed = json.loads(json.dumps(plan))
        changed['grove'][0]['id'] = 'Root_05_01'
        with self.assertRaisesRegex(ValueError, 'Grove differs'):
            launcher.execution_args(changed, 'official', 2)


if __name__ == '__main__':
    unittest.main()
