"""Schema v2 Plant questions (Playground PG-08): roles, refusals, seeds and the paired report."""
import contextlib
import copy
import importlib.util
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_report as report
import plant_question_spec as spec
loader = importlib.util.spec_from_file_location('question_pair_v2', ROOT / 'bin/plant_question_pair.py')
pair = importlib.util.module_from_spec(loader)
loader.loader.exec_module(pair)

QUESTIONS = ROOT / 'doc/research/experiments/card-balance/questions'
V2 = QUESTIONS / 'pg08-root-four-more-diagnostic.json'
V1 = QUESTIONS / 'root-four-more-v39.json'


class QuestionV2Tests(unittest.TestCase):
    def setUp(self):
        self.question = json.loads(V2.read_text())

    def refused(self, message, **changes):
        question = copy.deepcopy(self.question)
        for key, value in changes.items():
            question[key] = {**question[key], **value} if isinstance(value, dict) else value
        with self.assertRaisesRegex(spec.QuestionError, message):
            spec.validate(question)

    def without(self, *effects):
        return [c for c in self.question['conditions']
                if (spec.SUPPRESSION if c['kind'] == 'suppressed' else c.get('effect')) not in effects]

    def test_roles_name_discoverers_companion_and_held_out(self):
        roles = {r['policy']: r for r in spec.validate(self.question)['roster']['roles']}
        self.assertEqual({'targeted Buy search': 'discovers', 'unrestricted Buy search': 'discovers',
                          'HB-v39-02-C': 'companion', 'HB-v39-02-D': 'held out', 'LB-v39-02-A': 'held out'},
                         {name: r['role'] for name, r in roles.items()})
        self.assertEqual({'HB-v39-02-D', 'LB-v39-02-A'}, {n for n, r in roles.items() if not r['in_training']})

    def test_incompatible_policies_are_refused(self):
        self.refused('cannot be the companion', policies={'companion': 'HB-v39-02-D', 'held_out': ['LB-v39-02-A']})
        self.refused('cannot be the companion', policies={'companion': 'LB-v39-02-A', 'held_out': ['HB-v39-02-D']})
        self.refused('not held out', policies={'held_out': ['HB-v39-02-C']})
        self.refused('diagnostic player', policies={'held_out': ['mechanical-control']})
        self.refused('not a member', policies={'held_out': ['GF-v39-02-A']})
        self.refused('Buy discovery only', policies={'search_family': 'wisp'})
        self.refused('pinned', policies={'roster': {**self.question['policies']['roster'], 'sha256': '0' * 64}})
        path = 'data/players/rosters/opening-competition-v39-02.properties'
        self.refused('needs a frozen roster', policies={'roster': {'path': path, 'sha256': spec.sha(ROOT / path)}})

    def test_missing_control_is_refused(self):
        self.refused('missing negative control', conditions=self.without(spec.SUPPRESSION))
        self.refused('missing positive control', conditions=self.without(*spec.POSITIVE_CONTROLS))

    def test_unsupported_modes_are_refused(self):
        self.refused('two players only', player_counts=[2, 3])
        self.refused('Three Engagements', rules={'battle_structure': 'LEGACY_WHOLE_BATTLE'})
        self.refused('slot order', grove=self.question['grove'][::-1])
        everyone = [{**c, 'scope': 'all_players'} for c in self.question['conditions']]
        self.refused('target_seat only', conditions=everyone)

    def test_refusals_start_no_process(self):
        question = {**self.question, 'conditions': self.without(spec.SUPPRESSION)}
        errors = io.StringIO()
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'question.json'
            path.write_text(json.dumps(question))
            with mock.patch.object(pair.subprocess, 'call') as call, mock.patch.object(pair.subprocess, 'run') as run, \
                    mock.patch.object(sys, 'argv', ['pair', str(path), '--run']), \
                    contextlib.redirect_stderr(errors), self.assertRaises(SystemExit):
                pair.main()
        self.assertIn('missing negative control', errors.getvalue())
        call.assert_not_called()
        run.assert_not_called()

    def test_undeclared_control_is_refused_before_a_run(self):
        effect = 'RESEARCH_DRAW_FOUR_DICE'
        plan = pair.launcher.make_plan(V2)
        plan['controls'].pop(effect)
        errors = io.StringIO()
        with mock.patch.object(pair.launcher, 'make_plan', return_value=plan), \
                mock.patch.object(pair.subprocess, 'call') as call, \
                mock.patch.object(sys, 'argv', ['pair', str(V2), '--run', '--control', effect]), \
                contextlib.redirect_stderr(errors), self.assertRaises(SystemExit):
            pair.main()
        call.assert_not_called()
        self.assertIn('not declared', errors.getvalue())

    def test_seeds_are_stated_and_apart(self):
        seeds = spec.validate(self.question)['game_seeds']
        for stream in seeds.values():
            self.assertLess(stream['training'][1], stream['held_out'][0])
        held = seeds['mechanical']['held_out']
        self.assertEqual(self.question['budgets']['holdout_games'] * 7, held[1] - held[0] + 1)
        self.refused('streams more than', seeds={'strategy': self.question['seeds']['mechanical'] + 5})

    def test_the_exact_grove_and_roster_reach_the_runner(self):
        plan = pair.launcher.make_plan(V2)
        args = pair.paired_inputs(plan)
        self.assertEqual(','.join(self.question['grove']), args[args.index('--grove') + 1])
        command = pair.frozen_command(plan, plan, Path('t'), Path('u'), Path('out'), 'f' * 64)
        for expected in ('--companion=HB-v39-02-C', '--held-out=HB-v39-02-D,LB-v39-02-A',
                         '--roster-sha256=' + self.question['policies']['roster']['sha256'],
                         '--grove=' + ','.join(self.question['grove']), '--evolution-seed'):
            self.assertTrue(any(x.startswith(expected) for x in command), expected)

    def test_schema_v1_gains_nothing(self):
        plan = pair.launcher.make_plan(V1)
        self.assertEqual('plant-question-plan-v1', plan['plan_schema'])
        self.assertFalse({'roster', 'controls', 'game_seeds'} & plan.keys())
        self.assertEqual((), pair.held_out(plan))
        command = pair.frozen_command(plan, plan, Path('t'), Path('u'), Path('out'), 'f' * 64)
        self.assertFalse([x for x in command if x.startswith(('--roster', '--companion', '--held-out'))])
        self.assertEqual(pair.r3a.PAIRINGS, pair.r3a.pairings())
        self.assertEqual(pair.r3a.EXPECTED_HEADER, pair.r3a.expected_header())

    def test_opportunity_columns_match_the_kotlin_observer(self):
        source = (ROOT / 'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/TargetCardObserver.kt').read_text()
        listed = source.split('COLUMNS = listOf(')[1].split(')')[0]
        self.assertEqual(list(pair.r3a.OPPORTUNITY), [x.strip().strip('"') for x in listed.split(',')])


class PairedReportTests(unittest.TestCase):
    def rows(self, wins, resolutions=1, **outputs):
        base = {'matchup': 'targeted_vs_X', 'role': 'targeted', 'seat': '0', 'target_purchases': '1',
                'output_resolutions': str(resolutions), 'strike_vp': '0', 'plant_vp': '0', 'final_vp': '10',
                **{k: '0' for k in pair.r3a.OPPORTUNITY},
                **{f'output_{k}': str(outputs.get(k, 0)) for k in report.OUTPUTS}}
        return [{**base, 'sample': str(i), 'win_share': str(w)} for i, w in enumerate(wins)]

    def test_detection_and_outcome_are_separate(self):
        same = [0, 1, 0, 1]
        found = report.assess(self.rows(same), self.rows(same, drawn_dice=4), 'RESEARCH_DRAW_FOUR_DICE', 'drawn_dice')
        self.assertEqual('DETECTED', found['mechanical_detection']['status'])
        self.assertEqual('NO_CHANGE_SHOWN', found['outcome_sensitivity']['targeted_vs_X']['win_share']['status'])
        moved = report.assess(self.rows([0] * 6 + [1]), self.rows([1] * 7, immediate_vp=20),
                              'RESEARCH_GAIN_TWENTY_VP', 'immediate_vp')
        self.assertEqual('CHANGE_SHOWN', moved['outcome_sensitivity']['targeted_vs_X']['win_share']['status'])

    def test_suppression_of_an_unused_effect_is_not_a_detection(self):
        status = lambda before, after: report.assess(self.rows([1], before, drawn_dice=1), self.rows([1], after),
                                                     'RESEARCH_NO_EFFECT', None)['mechanical_detection']['status']
        self.assertEqual('NOT_EXERCISED', status(0, 0))
        self.assertEqual('DETECTED_BY_ABSENCE', status(3, 0))
        self.assertEqual('DETECTED', status(3, 2))


if __name__ == '__main__':
    unittest.main()
