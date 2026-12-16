#!/usr/bin/env python3
"""Aggregate verified baseline-only chunk TSVs. No training or scoring changes."""
import csv
import pathlib
import sys
from collections import defaultdict

folder = pathlib.Path(sys.argv[1])
chunks = sorted((folder / 'chunks').glob('*.tsv'))
assert chunks, 'No completed chunks'
keys = ('grove_exposed', 'legal_buy_options', 'affordable_options', 'selected_buy_options',
        'purchases', 'activations', 'final_owned', 'winner_share_of_owners',
        'owner_vp_total', 'all_player_vp_total')
counts = defaultdict(lambda: defaultdict(float))
samples = set()
for chunk in chunks:
    assert chunk.with_suffix('.complete').exists(), f'Incomplete chunk {chunk}'
    with chunk.open(newline='') as f:
        for row in csv.DictReader(f, delimiter='\t'):
            id_ = (row['players'], row['sample'])
            samples.add(id_)
            c = counts[(row['players'], row['card'])]
            for key in keys:
                c[key] += float(row[key])

def div(x, y):
    return round(x / y, 5) if y else 0

fields = ['players', 'card', 'exposures', 'legal_options', 'affordable_options',
          'selected_options', 'purchases', 'activations', 'owned_at_end',
          'purchase_per_exposure', 'purchase_per_legal_option',
          'activation_per_purchase', 'owner_win_share_sum',
          'owner_win_share_per_exposure', 'owner_vp_per_exposure',
          'total_game_vp_per_exposure']
with (folder / 'card-balance-summary.tsv').open('w', newline='') as f:
    writer = csv.DictWriter(f, fieldnames=fields, delimiter='\t')
    writer.writeheader()
    for (players, name), c in sorted(counts.items()):
        ex = c['grove_exposed']
        writer.writerow(dict(players=players, card=name, exposures=int(ex),
            legal_options=int(c['legal_buy_options']),
            affordable_options=int(c['affordable_options']),
            selected_options=int(c['selected_buy_options']),
            purchases=int(c['purchases']), activations=int(c['activations']),
            owned_at_end=int(c['final_owned']),
            purchase_per_exposure=div(c['purchases'], ex),
            purchase_per_legal_option=div(c['purchases'], c['legal_buy_options']),
            activation_per_purchase=div(c['activations'], c['purchases']),
            owner_win_share_sum=round(c['winner_share_of_owners'], 5),
            owner_win_share_per_exposure=div(c['winner_share_of_owners'], ex),
            owner_vp_per_exposure=div(c['owner_vp_total'], ex),
            total_game_vp_per_exposure=div(c['all_player_vp_total'], ex)))
print(f'Aggregated {len(chunks)} chunks, {len(samples)} unique game samples, {len(counts)} card rows.')
print('Note: owner VP and owner win share are descriptive correlations, NOT card causal effects.')
