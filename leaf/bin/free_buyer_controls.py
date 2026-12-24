#!/usr/bin/env python3
"""The same frozen controls as a finished card question, on the free buyer instead of the card-pushing buyer.

A question's controls change the card only for the "targeted" role. This plays the held-out matchups again with the
two trained buyers' weight files exchanged, so the free buyer fills that role. Evaluation treats both files alike; no
training happens and the question's own results are only read. In the raw rows, "targeted" therefore means the FREE
buyer and "unrestricted" the CARD-PUSHING buyer. The official card is replayed too: each matchup has its own seeds.

This is a follow-up chosen after seeing pilot results. Label it so.

  bin/free_buyer_controls.py QUESTION.json --out DIR            all five conditions, resuming finished ones
  bin/free_buyer_controls.py QUESTION.json --out DIR --games 4  smoke run
"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import plant_question_pair as pair

ROOT, r3a, report = pair.ROOT, pair.r3a, pair.paired_report
OFFICIAL = 'official'
NAMES = {'targeted': 'free buyer', 'unrestricted': 'card-pushing buyer', 'baseline': 'companion'}


def label(matchup, companion):
    a, b = matchup.split('_vs_')
    name = lambda x: f'{NAMES[x]} {companion}' if x == 'baseline' else NAMES.get(x, x)
    return f'{name(a)} vs {name(b)}'


def command(plan, free, pushing, out, fingerprint, condition, games):
    """The question's own frozen command with the two weight files exchanged."""
    effect = 'RESEARCH_NO_EFFECT' if condition == OFFICIAL else condition
    cmd = pair.frozen_command(plan, plan, free, pushing, out, fingerprint, effect)
    swap = {'--holdout-games': str(games)}
    if condition == OFFICIAL:
        swap['--effect-variant'] = 'official'
    return [f'{x.split("=")[0]}={swap[x.split("=")[0]]}' if x.split('=')[0] in swap else x for x in cmd]


def judge(official, treated, control):
    """Isolation must hold. A control that never fired is a finding here, not a failure: a free buyer may ignore the card."""
    try:
        pair.check_isolation(official, treated, control)
    except ValueError as exc:
        if 'was not detected' not in str(exc):
            raise
    return report.assess(official, treated, control, pair.CONTROLS[control]['signal'])


def win_shares(rows):
    result = {}
    for m in dict.fromkeys(r['matchup'] for r in rows):
        mine = [r for r in rows if r['matchup'] == m and r['role'] == m.split('_vs_')[0]]
        wins = [float(r['win_share']) for r in mine]
        result[m] = {'games': len(mine), 'win_share': sum(wins) / len(wins), 'half_width_95': report.half_width(wins),
                     'games_bought': sum(int(r['target_purchases']) > 0 for r in mine),
                     'activations': sum(float(r['output_resolutions']) for r in mine)}
    return result


def render(plan, base, reports, games):
    companion = plan['roster']['companion']
    pct = lambda x, half, sign='': f'{100 * x:{sign}.1f}' + (f' ± {100 * half:.1f}' if half is not None else '')
    lines = [f'# {plan["target"]["title"]}: controls on the free buyer', '',
             f'Question `{plan["question_id"]}`; {games} games per matchup and condition. Follow-up chosen after seeing pilot '
             'results. **No balance verdict.**', '', '## With the real card', '',
             '| Matchup | Win share % | Games bought | Activations per game |', '|---|---:|---:|---:|']
    lines += [f'| {label(m, companion)} | {pct(s["win_share"], s["half_width_95"])} | {s["games_bought"]} of {s["games"]} | '
              f'{s["activations"] / s["games"]:.2f} |' for m, s in base.items()]
    lines += ['', '## Change when only the free buyer\'s card is altered', '',
              'Same seeds, change in the free buyer\'s result with an approximate 95% interval. Not adjusted for the number of '
              'comparisons; one trained buyer per card.', '',
              '| Control | Matchup | Games changed | Win share, points | Final VP |', '|---|---|---:|---:|---:|']
    for r in reports:
        for m, o in r['outcome_sensitivity'].items():
            w, v = o['win_share'], o['final_vp']
            bold = lambda text, x: f'**{text}**' if x['status'] == 'CHANGE_SHOWN' else text
            vp = f'{v["mean_change"]:+.2f}' + (f' ± {v["half_width_95"]:.2f}' if v['half_width_95'] is not None else '')
            lines.append(f'| `{r["control"]}` | {label(m, companion)} | {o["games_changed"]} of {o["games"]} | '
                         f'{bold(pct(w["mean_change"], w["half_width_95"], "+"), w)} | {bold(vp, v)} |')
    lines += ['', '## Did the change arrive?', '']
    lines += [f'- `{r["control"]}`: {r["mechanical_detection"]["status"]}, {r["mechanical_detection"]["detail"]}' for r in reports]
    return '\n'.join(lines + ['', 'Games without the free buyer were identical row for row under every control.', ''])


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('question', type=Path)
    p.add_argument('--out', type=Path, required=True)
    p.add_argument('--games', type=int, help='games per matchup (default: the question\'s own)')
    o = p.parse_args()
    plan = pair.launcher.make_plan(o.question)
    if 'roster' not in plan:
        p.error('needs a schema v2 question')
    args = pair.paired_inputs(plan)
    result = pair.discover_result_dir(ROOT / args[args.index('--output-root') + 1], plan)
    cohort = result / plan['target']['id'] / 'context-00'
    pushing, free = (cohort / role / 'champion.weights' for role in ('targeted', 'unrestricted'))
    games = o.games or plan['units'][0]['budget']['holdout_games']
    if games < 2 or games % 2:
        p.error('--games must be even, so both seats are played equally')
    out, held = o.out.resolve(), pair.held_out(plan)
    rows = {}
    for condition in (OFFICIAL, *plan['controls']):
        folder = out / condition.removeprefix('RESEARCH_').lower()
        folder.mkdir(parents=True, exist_ok=True)
        fp = r3a.hashed({'schema': 'free-buyer-controls-v1', 'plan': plan['fingerprint'], 'condition': condition, 'games': games,
                         'source': r3a.audit.source_digest(), 'free': r3a.audit.sha256(free), 'pushing': r3a.audit.sha256(pushing)})
        valid = lambda: r3a.holdout_valid(folder, fp, free, pushing, games, held)
        if not valid():
            print(f'{plan["question_id"]} {condition}: tail -f {folder / "evaluate.log"}', flush=True)
            with (folder / 'evaluate.log').open('a') as log:
                code = subprocess.run(command(plan, free, pushing, folder, fp, condition, games), cwd=ROOT, stdout=log,
                                      stderr=subprocess.STDOUT, env=os.environ).returncode
            if code or not valid():
                raise SystemExit(f'{condition} failed or left an invalid checkpoint; see {folder / "evaluate.log"}')
        rows[condition] = pair.evidence_rows(folder / 'holdout.tsv')
    base = win_shares(rows[OFFICIAL])
    reports = [judge(rows[OFFICIAL], rows[c], c) for c in plan['controls']]
    (out / 'summary.json').write_text(json.dumps({'question': plan['question_id'], 'plan': plan['fingerprint'], 'games': games,
        'roles': NAMES, 'official': base, 'controls': reports}, indent=2) + '\n')
    text = render(plan, base, reports, games)
    (out / 'REPORT.md').write_text(text, encoding='utf-8')
    print(text)


if __name__ == '__main__':
    main()
