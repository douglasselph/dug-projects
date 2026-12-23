#!/usr/bin/env python3
"""Paired report for a schema v2 Plant question: did a known change arrive, and did it change results?

Two questions, never merged into one verdict:
- Mechanical detection: did the treated seat's own effect telemetry change as the control says it must?
- Outcome sensitivity: did win share or VP move, against each opponent, at this number of games?
"""
import json
import math

OUTPUTS = ('immediate_vp', 'die_raise_pips', 'drawn_dice', 'drawn_pips')
OUTCOMES = ('win_share', 'final_vp', 'strike_vp', 'plant_vp')
# Two-sided 95% Student t values; larger samples use the usual large-sample correction.
T95 = (12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228, 2.201, 2.179, 2.160, 2.145, 2.131,
       2.120, 2.110, 2.101, 2.093, 2.086, 2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042)


# From "could have" to "did": each step is counted in rounds or Strikes, once per player.
STEPS = (('Buy rounds', 'buy_rounds'), ('in stock', 'target_buy_rounds_in_stock'), ('legal to buy', 'target_buy_rounds_legal'),
         ('games bought', None), ('Cultivations legal', 'target_cultivations_legal'), ('chosen', 'target_cultivations_chosen'),
         ('Strikes faced', 'strikes_faced'), ('legal', 'target_strikes_legal'), ('chosen', 'target_strikes_chosen'),
         ('all activations', 'output_resolutions'))


def half_width(values):
    n = len(values)
    if n < 2:
        return None
    mean = sum(values) / n
    spread = math.sqrt(sum((v - mean) ** 2 for v in values) / (n - 1) / n)
    return (T95[n - 2] if n - 1 <= len(T95) else 1.96 + 2.4 / (n - 1)) * spread


def seat_totals(rows):
    """One role's telemetry over its games: bought, activated, produced."""
    total = lambda key: sum(float(r[key]) for r in rows)
    return {'games': len(rows),
            'games_bought': sum(int(r['target_purchases']) > 0 for r in rows),
            'purchases': total('target_purchases'),
            'games_resolved': sum(float(r['output_resolutions']) > 0 for r in rows),
            'resolutions': total('output_resolutions'),
            **{k: total(f'output_{k}') for k in OUTPUTS},
            'opponent_pips': total('output_opponent_pips_reduced')}


def opportunities(rows):
    """Per role, over all its held-out games: every step from a chance to buy to an activation."""
    result = {}
    for role in dict.fromkeys(r['role'] for r in rows):
        mine = [r for r in rows if r['role'] == role]
        result[role] = {'games': len(mine), 'steps': [
            [label, sum(int(r[key]) for r in mine) if key else sum(int(r['target_purchases']) > 0 for r in mine)]
            for label, key in STEPS]}
    return result


def detection(control, signal, official, treated):
    """(status, plain explanation) for the treated seat's telemetry."""
    if control != 'RESEARCH_NO_EFFECT':
        found = treated[signal]
        return (('DETECTED', f'{treated["resolutions"]:.0f} treated activations gave {found:.0f} {signal}') if found > 0 else
                ('NOT_DETECTED', f'no {signal} on the treated seat'))
    if official['resolutions'] == 0:
        return 'NOT_EXERCISED', 'the official effect was never activated, so removing it shows nothing'
    if treated['resolutions'] == 0:
        return 'DETECTED_BY_ABSENCE', (f'{official["resolutions"]:.0f} official activations became none: '
                                       'the player stopped activating a card that does nothing')
    return 'DETECTED', f'{treated["resolutions"]:.0f} treated activations produced nothing'


def outcomes(official, treated, matchup):
    """Paired change for the treated seat in one matchup, game by game on the same seeds."""
    by_sample = lambda rows: {r['sample']: r for r in rows if r['matchup'] == matchup and r['role'] == 'targeted'}
    before, after = by_sample(official), by_sample(treated)
    result = {'games': len(before), 'games_changed': sum(before[k] != after[k] for k in before)}
    for metric in OUTCOMES:
        deltas = [float(after[k][metric]) - float(before[k][metric]) for k in sorted(before, key=int)]
        mean, half = sum(deltas) / len(deltas), half_width(deltas)
        shown = half is not None and any(deltas) and abs(mean) > half
        result[metric] = {'mean_change': mean, 'half_width_95': half,
                          'status': 'CHANGE_SHOWN' if shown else 'NO_CHANGE_SHOWN'}
    return result


def assess(official, treated, control, signal):
    """The report for one control. Rows must already have passed the isolation check."""
    seat = lambda rows: [r for r in rows if r['matchup'].startswith('targeted_vs_') and r['role'] == 'targeted']
    before, after = seat_totals(seat(official)), seat_totals(seat(treated))
    status, detail = detection(control, signal, before, after)
    matchups = list(dict.fromkeys(r['matchup'] for r in official if r['matchup'].startswith('targeted_vs_')))
    untreated = sorted({r['matchup'] for r in official if r['matchup'].startswith('unrestricted_vs_')})
    return {'control': control, 'untreated_matchups_identical': untreated,
            'official_opportunities': opportunities(official),
            'mechanical_detection': {'status': status, 'detail': detail, 'official': before, 'treated': after},
            'outcome_sensitivity': {m: outcomes(official, treated, m) for m in matchups},
            'status': 'EXPLORATORY_ONLY_NO_BALANCE_VERDICT'}


def render(plan, reports, roles_table):
    change = lambda x: f'{x["mean_change"]:+.2f}' + (f' ± {x["half_width_95"]:.2f}' if x['half_width_95'] is not None else '')
    lines = [f'# {plan["question_id"]}', '', plan['target']['title'] + f' (`{plan["target"]["id"]}`). '
             'Diagnostic of the question path. **No balance verdict.**', '', '## Who plays', '', roles_table, '',
             f'Roster `{plan["roster"]["name"]}`, SHA-256 `{plan["roster"]["sha256"]}`. '
             'Grove: ' + ', '.join(c['title'] for c in plan['grove']) + '.', '',
             'Game seeds (first–last): ' + '; '.join(
                 f'{stream} training {s["training"][0]}–{s["training"][1]}, held out {s["held_out"][0]}–{s["held_out"][1]}'
                 for stream, s in plan['game_seeds'].items()) + '.', '',
             '## Did the change arrive?', '',
             'The treated seat only. Games without the treated seat were identical row for row under every control.', '',
             '| Control | Detection | Games bought (official → treated) | Activations | VP | Raise pips | Dice drawn | Opponent pips removed |',
             '|---|---|---:|---:|---:|---:|---:|---:|']
    for r in reports:
        m = r['mechanical_detection']; a, b = m['official'], m['treated']
        cell = lambda key: f'{a[key]:.0f} → {b[key]:.0f}'
        lines.append(f'| `{r["control"]}` | {m["status"]}: {m["detail"]} | {cell("games_bought")} of {a["games"]} | '
                     f'{cell("resolutions")} | {cell("immediate_vp")} | {cell("die_raise_pips")} | {cell("drawn_dice")} | {cell("opponent_pips")} |')
    if reports:
        found = reports[0]['official_opportunities']
        labels = [label for label, _ in next(iter(found.values()))['steps']]
        lines += ['', '## Could it be used, and was it? (official card)', '',
                  'Totals over all held-out games of each role. Cultivation and Strike columns count a player\'s rounds or '
                  'Strikes where activating the card was a legal Main Action with some effect, Sunlight-funded in Battle '
                  'included. All activations also counts those made by other cards and Growth Pops.', '',
                  '| Role | Games | ' + ' | '.join(labels) + ' |', '|---|---:|' + '---:|' * len(labels)]
        lines += [f'| {role} | {r["games"]} | ' + ' | '.join(str(n) for _, n in r['steps']) + ' |' for role, r in found.items()]
    lines += ['', '## Did it change results?', '',
              'Mean paired change for the treated seat with an approximate 95% interval. Bold marks an interval that '
              'excludes zero. The intervals are not adjusted for how many there are, and describe one fixed pair of '
              'trained policies.', '',
              '| Control | Matchup | Games changed | Win share | Final VP | Strike VP | Plant VP |',
              '|---|---|---:|---:|---:|---:|---:|']
    for r in reports:
        for matchup, o in r['outcome_sensitivity'].items():
            cells = [f'**{change(o[k])}**' if o[k]['status'] == 'CHANGE_SHOWN' else change(o[k]) for k in OUTCOMES]
            lines.append(f'| `{r["control"]}` | {matchup} | {o["games_changed"]} of {o["games"]} | ' + ' | '.join(cells) + ' |')
    missing = [e for e in plan['controls'] if e not in {r['control'] for r in reports}]
    lines += ['', 'Declared controls not run: ' + (', '.join(f'`{e}`' for e in missing) or 'none') + '.', '',
              'A detected control with no shown change in results means this many games could not show one. '
              'It does not mean the effect is worthless.', '']
    return '\n'.join(lines)


def write(folder, plan, report, roles_table):
    """Save one control's report and rebuild REPORT.md from every control run so far."""
    path = folder / f'report-{report["control"].removeprefix("RESEARCH_").lower()}.json'
    path.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    found = {r['control']: r for r in (json.loads(p.read_text(encoding='utf-8')) for p in sorted(folder.glob('report-*.json')))}
    (folder / 'REPORT.md').write_text(render(plan, [found[e] for e in plan['controls'] if e in found], roles_table),
                                      encoding='utf-8')
    return path
