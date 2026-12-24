"""Root Well rule comparison (Playground PG-09): the owner measure, the alert and condition checks."""
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import root_well_rule as well

KEYS = ('output_resolutions', 'target_rounds_activated_twice', 'target_cultivations_legal', 'target_cultivations_chosen',
        'target_strikes_legal', 'target_strikes_chosen')


def games(outcomes):
    """outcomes: per game, (seat 0 buys, seat 1 buys, seat 0 win share)."""
    row = lambda bought, win: {'identity': 'x', 'target_purchases': str(int(bought)), 'win_share': str(win),
                               'final_vp': str(20 * win), **{k: '1' for k in KEYS}}
    return {i: {0: row(a, w), 1: row(b, 1 - w)} for i, (a, b, w) in enumerate(outcomes)}


class RootWellRuleTests(unittest.TestCase):
    def test_owner_measure_uses_only_games_with_one_owner(self):
        found = well.summarize(games([(1, 0, 1), (0, 1, 1), (1, 1, 1), (0, 0, 1)]))
        self.assertEqual((4, 2, 1, 0.5), (found['seats_buying'], found['sole_owner_games'], found['both_bought'], found['owner_win_share']))

    def test_alert_needs_the_whole_interval(self):
        even = [(1, 0, i % 2) for i in range(400)]
        better = [(1, 0, 0 if i % 5 == 0 else 1) for i in range(400)]
        self.assertIn('ALERT', well.compare(games(better), games(even))['verdict'])
        shuffled = [(1, 0, i // 2 % 2) for i in range(40)]
        self.assertIn('cannot tell', well.compare(games(shuffled), games(even[:40]))['verdict'])

    def test_identical_games_carry_no_uncertainty_about_the_rule(self):
        same = games([(1, 0, i % 2) for i in range(40)])
        found = well.compare(same, same)
        self.assertEqual((0, 0, 'below the alert'), (found['owner_effect_pp'], found['owner_effect_half_pp'], found['verdict']))

    def test_a_file_from_the_other_condition_is_refused(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'water-off.tsv'
            path.write_text('identity\tsample\tseat\nrules=v39-02 mode=FULL\t0\t0\nrules=v39-02 mode=FULL\t0\t1\n')
            with self.assertRaisesRegex(ValueError, 'same-round Water off'):
                well.rows_of(path, 'off')

    def test_parts_with_shared_seeds_or_other_settings_are_refused(self):
        part = lambda first, games=100, player='A': {'player': player, 'games': games, 'seeds': {k: v + first for k, v in well.SEEDS.items()}}
        well.check_parts([part(100), part(0)])
        with self.assertRaisesRegex(ValueError, 'share seed'):
            well.check_parts([part(0), part(99)])
        with self.assertRaisesRegex(ValueError, 'different code'):
            well.check_parts([part(0), part(100, player='B')])


if __name__ == '__main__':
    unittest.main()
