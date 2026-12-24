"""The same controls on the free buyer: exchanged weights, honest labels, and a control that never fired."""
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'bin'))
import free_buyer_controls as free

pair = free.pair
QUESTION = ROOT / 'doc/research/experiments/card-balance/questions/rs01-vine-yield.json'


def row(matchup, role, sample, seat, resolutions=0, win=0.5, **outputs):
    return {'matchup': matchup, 'role': role, 'sample': str(sample), 'seat': str(seat), 'win_share': str(win),
            'final_vp': '10', 'strike_vp': '0', 'plant_vp': '0', 'target_purchases': '1',
            'output_resolutions': str(resolutions), **{k: '0' for k in pair.r3a.OPPORTUNITY},
            **{f'output_{k}': str(outputs.get(k, 0)) for k in pair.OUTPUTS}}


def games(resolutions=0, **outputs):
    return [r for i in range(4) for r in (
        row('targeted_vs_unrestricted', 'targeted', i, i % 2, resolutions, **outputs),
        row('targeted_vs_unrestricted', 'unrestricted', i, 1 - i % 2),
        row('unrestricted_vs_baseline', 'unrestricted', i, i % 2), row('unrestricted_vs_baseline', 'baseline', i, 1 - i % 2))]


class FreeBuyerControlTests(unittest.TestCase):
    def test_command_differs_from_the_question_only_in_weights_effect_and_games(self):
        plan = pair.launcher.make_plan(QUESTION)
        pushing, unforced = Path('pushing'), Path('free')
        usual = pair.frozen_command(plan, plan, pushing, unforced, Path('out'), 'f' * 64, 'RESEARCH_NO_EFFECT')
        fields = lambda cmd: dict(x.split('=', 1) for x in cmd if x.startswith('--'))
        for condition, effect in ((free.OFFICIAL, 'official'), ('RESEARCH_NO_EFFECT', 'effect:RESEARCH_NO_EFFECT')):
            found = fields(free.command(plan, unforced, pushing, Path('out'), 'f' * 64, condition, 12))
            self.assertEqual({**fields(usual), '--targeted': 'free', '--unrestricted': 'pushing', '--effect-variant': effect,
                              '--holdout-games': '12'}, found)

    def test_a_control_that_never_fired_is_reported_not_raised(self):
        found = free.judge(games(), games(), 'RESEARCH_RAISE_DIE_PLUS_20')
        self.assertEqual('NOT_DETECTED', found['mechanical_detection']['status'])

    def test_leakage_into_games_without_the_free_buyer_still_fails(self):
        changed = games()
        changed[2]['win_share'] = '1'
        with self.assertRaisesRegex(ValueError, 'untreated control differs'):
            free.judge(games(), changed, 'RESEARCH_NO_EFFECT')

    def test_labels_name_the_buyer_who_really_plays(self):
        self.assertEqual('free buyer vs card-pushing buyer', free.label('targeted_vs_unrestricted', 'HB'))
        self.assertEqual('card-pushing buyer vs companion HB', free.label('unrestricted_vs_baseline', 'HB'))


if __name__ == '__main__':
    unittest.main()
