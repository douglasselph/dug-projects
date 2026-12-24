#!/usr/bin/env python3
"""Root Well's same-round Water, on (the rule) against off (research only), on the same seeds (Playground PG-09).

One Human Baseline plays both seats, so a seat's overall win share is 50% by construction and says nothing. The
measure, fixed before any run:

  Owner win share: how often the player who bought Root Well wins, in games where the opponent did not buy it.
  Effect of the rule: owner win share with the rule on, minus off, in percentage points (pp).
  Alert: 5 pp or more. An alert asks for a review; it does not prove an unfair exploit.

  bin/root_well_rule.py run --games 1000 --out output/playground/<run>    both conditions at once, one JVM each
  bin/root_well_rule.py report --out output/playground/<run>
  bin/root_well_rule.py report --out PART PART ... --to DIR               one report over parts with separate seeds

--first N starts N games into the seed range, so a later run or part plays games no earlier one has.
"""
import argparse
import csv
import json
import math
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'bin'))
from lib import research_ruleset_provenance as provenance

MAIN = 'dugsolutions.leaf.simulation.v35.experiment.card.RootWellRuleMainKt'
ROSTER = 'data/players/rosters/frozen-v39-02.properties'
PLAYER = 'HB-v39-02-C'
# The first-game Grove with Root Well in Root Four More's slot.
GROVE = 'Root_05_04,Root_07_01,Root_09_03,Vine_07_04,Vine_09_01,Vine_11_04,Flower_11_03,Flower_14_02,Flower_17_04'
SEEDS = {'seed': 9_100_000, 'strategy-seed': 19_100_000}
CONDITIONS = ('on', 'off')
ALERT_PP = 5
OFF_MARK = 'features=rootWellWaterSameRound=off'


def mean_half(values):
    n = len(values)
    if n < 2:
        return (values[0] if values else float('nan')), float('nan')
    mean = sum(values) / n
    return mean, 1.96 * math.sqrt(sum((v - mean) ** 2 for v in values) / (n - 1) / n)


def rows_of(path, condition):
    with path.open(newline='', encoding='utf-8') as f:
        rows = list(csv.DictReader(f, delimiter='\t'))
    identities = {r['identity'] for r in rows}
    if len(identities) != 1 or (OFF_MARK in identities.pop()) != (condition == 'off'):
        raise ValueError(f'{path} was not played with same-round Water {condition}')
    games = {}
    for r in rows:
        games.setdefault(int(r['sample']), {})[int(r['seat'])] = r
    if any(set(seats) != {0, 1} for seats in games.values()):
        raise ValueError(f'{path} has an incomplete game')
    return games


def summarize(games):
    bought = lambda r: int(r['target_purchases']) > 0
    seats = [r for g in games.values() for r in g.values()]
    owners = [r for r in seats if bought(r)]
    sole = [(g[s], g[1 - s]) for g in games.values() for s in (0, 1) if bought(g[s]) and not bought(g[1 - s])]
    total = lambda key: sum(int(r[key]) for r in owners)
    win, win_half = mean_half([float(a['win_share']) for a, _ in sole])
    margin, margin_half = mean_half([float(a['final_vp']) - float(b['final_vp']) for a, b in sole])
    return {'games': len(games), 'seats_buying': len(owners), 'both_bought': sum(bought(g[0]) and bought(g[1]) for g in games.values()),
            'sole_owner_games': len(sole), 'owner_win_share': win, 'owner_win_half': win_half,
            'owner_margin_vp': margin, 'owner_margin_half': margin_half,
            'activations': total('output_resolutions'), 'rounds_activated_twice': total('target_rounds_activated_twice'),
            'cultivations_legal': total('target_cultivations_legal'), 'cultivations_chosen': total('target_cultivations_chosen'),
            'strikes_legal': total('target_strikes_legal'), 'strikes_chosen': total('target_strikes_chosen')}


def paired_half(on, off):
    """95% half-width of the difference in owner win share, resolved game by game: most games are the same in both."""
    def influence(games):
        pairs = {k: [float(g[s]['win_share']) for s in (0, 1) if int(g[s]['target_purchases']) > 0
                     and int(g[1 - s]['target_purchases']) == 0] for k, g in games.items()}
        owners = sum(len(p) for p in pairs.values())
        if owners < 2:
            return None
        share = sum(w for p in pairs.values() for w in p) / owners
        return {k: sum(w - share for w in p) * len(games) / owners for k, p in pairs.items()}
    a, b = influence(on), influence(off)
    return mean_half([a[k] - b[k] for k in on])[1] if a and b else float('nan')


def compare(on, off):
    a, b = summarize(on), summarize(off)
    if on.keys() != off.keys():
        raise ValueError('the conditions did not play the same games')
    plain = lambda g: [{k: v for k, v in g[s].items() if k != 'identity'} for s in (0, 1)]
    diff = (a['owner_win_share'] - b['owner_win_share']) * 100
    half = paired_half(on, off) * 100
    verdict = ('no estimate: too few games with one owner' if math.isnan(half) else
               'ALERT: the rule adds 5 pp or more to the owner' if diff - half >= ALERT_PP else
               'below the alert' if diff + half < ALERT_PP else 'cannot tell: the interval includes the 5 pp alert')
    return {'on': a, 'off': b, 'games_changed': sum(plain(on[k]) != plain(off[k]) for k in on),
            'owner_effect_pp': diff, 'owner_effect_half_pp': half, 'verdict': verdict}


def render(result):
    a, b = result['on'], result['off']
    share = lambda s: f'{s["owner_win_share"]:.1%} ± {s["owner_win_half"]:.1%}'
    per = lambda s, key: f'{s[key] / s["seats_buying"]:.2f}' if s['seats_buying'] else '–'
    table = [('Games', a['games'], b['games']), ('Players buying Root Well', a['seats_buying'], b['seats_buying']),
             ('Games with exactly one owner', a['sole_owner_games'], b['sole_owner_games']),
             ('**Owner win share**', share(a), share(b)),
             ('Owner VP margin', f'{a["owner_margin_vp"]:+.1f} ± {a["owner_margin_half"]:.1f}', f'{b["owner_margin_vp"]:+.1f} ± {b["owner_margin_half"]:.1f}'),
             *((label, per(a, key), per(b, key)) for label, key in (
                 ('Activations per owner', 'activations'), ('Rounds activated twice or more, per owner', 'rounds_activated_twice'),
                 ('Cultivations legal, per owner', 'cultivations_legal'), ('Cultivations chosen, per owner', 'cultivations_chosen'),
                 ('Strikes legal, per owner', 'strikes_legal'), ('Strikes chosen, per owner', 'strikes_chosen')))]
    return '\n'.join(['# Root Well: same-round Water on or off', '',
                      f'`{PLAYER}` in both seats, same seeds. Games that differ between conditions: {result["games_changed"]} of {a["games"]}.', '',
                      f'**Effect of the rule on the owner: {result["owner_effect_pp"]:+.1f} ± {result["owner_effect_half_pp"]:.1f} '
                      f'percentage points of win share. {result["verdict"]}.**', '',
                      '| | Same round (the rule) | Later round only |', '|---|---:|---:|',
                      *(f'| {x} | {y} | {z} |' for x, y, z in table), '',
                      'Owner win share counts games where one player bought Root Well and the other did not. Players who buy it may '
                      'differ in other ways, so read the difference between the columns, not either column alone. '
                      'Intervals are approximate 95%; the difference is resolved game by game on the shared seeds.', ''])


def check_parts(manifests):
    """Parts may be pooled only if they differ in seeds and size alone, and share no seed."""
    fixed = lambda m: {k: v for k, v in m.items() if k not in ('seeds', 'games')}
    if any(fixed(m) != fixed(manifests[0]) for m in manifests):
        raise ValueError('the parts were played with different code, inputs or settings')
    for stream in SEEDS:
        ranges = sorted((m['seeds'][stream], m['seeds'][stream] + m['games']) for m in manifests)
        if any(a[1] > b[0] for a, b in zip(ranges, ranges[1:])):
            raise ValueError(f'the parts share {stream} values')


def report(parts, out):
    manifests = [json.loads((part / 'manifest.json').read_text()) for part in parts]
    check_parts(manifests)
    conditions = []
    for c in CONDITIONS:
        games = {}
        for i, (part, manifest) in enumerate(zip(parts, manifests)):
            found = rows_of(part / f'water-{c}.tsv', c)
            if found.keys() != set(range(manifest['games'])):
                raise ValueError(f'{part} does not hold its {manifest["games"]} games')
            games.update({(i, k): g for k, g in found.items()})
        conditions.append(games)
    out.mkdir(parents=True, exist_ok=True)
    result = compare(*conditions)
    (out / 'summary.json').write_text(json.dumps(result, indent=2) + '\n')
    (out / 'REPORT.md').write_text(render(result), encoding='utf-8')
    print(render(result))


def run(out, games, first=0):
    seeds = {k: v + first for k, v in SEEDS.items()}
    manifest = {'schema': 'root-well-rule-v1', 'games': games, 'grove': GROVE.split(','), 'player': PLAYER,
                'roster': {'path': ROSTER, 'sha256': provenance.checksum(ROOT / ROSTER)}, 'seeds': seeds, 'alert_pp': ALERT_PP,
                'ruleset': provenance.reproducible(provenance.collect('THREE_ENGAGEMENTS')),
                'runner': provenance.checksum(Path(__file__))}
    out.mkdir(parents=True, exist_ok=True)
    path = out / 'manifest.json'
    if path.is_file() and json.loads(path.read_text()) != manifest:
        raise SystemExit(f'{out} holds a run with other code, inputs or settings. Use a fresh folder.')
    path.write_text(json.dumps(manifest, indent=2) + '\n')
    running = []
    for condition in CONDITIONS:
        target = out / f'water-{condition}.tsv'
        if target.is_file():
            print(f'water-{condition}: already complete', flush=True)
            continue
        log = (out / f'water-{condition}.log').open('w')
        print(f'water-{condition}: tail -f {log.name}', flush=True)
        running.append((condition, subprocess.Popen(
            ['bin/lib/run_simulation_java', MAIN, f'--same-round-water={condition}', f'--games={games}', f'--grove={GROVE}',
             f'--roster={ROSTER}', f'--player={PLAYER}', f'--out={target}', *(f'--{k}={v}' for k, v in seeds.items())],
            cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)))
    failed = [c for c, process in running if process.wait()]
    if failed:
        raise SystemExit(f'failed: {failed}; see the logs in {out}')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('command', choices=('run', 'report'))
    p.add_argument('--out', type=Path, nargs='+', required=True)
    p.add_argument('--to', type=Path, help='where a report over several parts goes')
    p.add_argument('--first', type=int, default=0)
    p.add_argument('--games', type=int, default=1000)
    o = p.parse_args()
    if o.games < 1:
        p.error('--games must be positive')
    if o.first < 0:
        p.error('--first must not be negative')
    if len(o.out) > 1 and (o.command == 'run' or not o.to):
        p.error('several parts can only be reported, with --to')
    parts = [x.resolve() for x in o.out]
    if o.command == 'run':
        run(parts[0], o.games, o.first)
    report(parts, o.to.resolve() if o.to else parts[0])


if __name__ == '__main__':
    main()
