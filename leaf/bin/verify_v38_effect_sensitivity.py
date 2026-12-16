#!/usr/bin/env python3
"""A2 v38 Root Four More effect-sensitivity pilot (NOT a balance verdict).

Compile once, reuse existing R3A question/paired runners, and execute two
one-sided frozen controls in independent Java processes. Verify mechanical
exposure, unaffected matchup parity, and per-activation output. Do not claim
that exaggerated wording produces extra pips if dice caps prevent it.
"""
from __future__ import annotations

import argparse
import csv
import io
from datetime import datetime
import hashlib
import importlib.util
import json
import math
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_pair as pair
import verify_current_card_research_readiness as readiness
from lib import research_ruleset_provenance as provenance

QUESTION = ROOT / 'doc/research/experiments/card-balance/questions/root-four-more-v38.json'
CONTROLS = {
    'raise20': 'RESEARCH_RAISE_DIE_PLUS_20',
    'vp20': 'RESEARCH_GAIN_TWENTY_VP',
}
KEY = lambda r: (r['matchup'], r['sample'], r['role'], r['seat'])
MECHANICAL = ('output_immediate_vp', 'output_die_raise_pips', 'output_drawn_dice', 'output_drawn_pips')


class SensitivityError(ValueError):
    pass


def paired_map(reference, variant):
    a, b = {KEY(r): r for r in reference}, {KEY(r): r for r in variant}
    if len(a) != len(reference) or len(b) != len(variant) or a.keys() != b.keys():
        raise SensitivityError('paired run has duplicate or unmatched seed/seat/role rows')
    unaffected = [k for k in a if k[0] == 'unrestricted_vs_baseline']
    if not unaffected or any(a[k] != b[k] for k in unaffected):
        raise SensitivityError('untreated matchup changed: effect leaked or replay diverged')
    targets = [k for k in a if k[0] == 'targeted_vs_unrestricted' and k[2] == 'targeted']
    if not targets or len(targets) != len({k[1] for k in targets}):
        raise SensitivityError('target matchup absent or repeated game sample')
    return a, b, targets


def finite(row, column):
    try:
        n = float(row[column])
    except (KeyError, ValueError, TypeError) as exc:
        raise SensitivityError(f'missing/non-numeric {column}') from exc
    if not math.isfinite(n):
        raise SensitivityError(f'non-finite {column}')
    return n


def paired_delta(a, b, keys, column):
    diffs = [finite(b[k], column) - finite(a[k], column) for k in keys]
    n = len(diffs)
    mean = sum(diffs) / n
    sample_variance = sum((x - mean)**2 for x in diffs) / (n - 1) if n > 1 else 0
    half = 1.96 * (sample_variance / n)**0.5 if n > 1 else None
    return {'n': n, 'mean_delta': mean, 'approx_95_ci':
            [mean - half, mean + half] if half is not None else None}


def assess_control(official, changed, effect):
    """Use actual state output, not the nominal text of an exaggerated effect."""
    if effect not in ('suppressed', *CONTROLS):
        raise SensitivityError('unexpected sensitivity condition')
    a, b, keys = paired_map(official, changed)
    output = {k: sum(finite(b[x], k) for x in keys) for k in MECHANICAL}
    ordinary = {k: sum(finite(a[x], k) for x in keys) for k in MECHANICAL}
    resolutions = sum(finite(b[x], 'output_resolutions') for x in keys)
    official_resolutions = sum(finite(a[x], 'output_resolutions') for x in keys)
    if official_resolutions <= 0:
        raise SensitivityError('official Root Four More did not resolve in held-out comparison')
    if effect == 'suppressed' and any(v != 0 for v in output.values()):
        raise SensitivityError('suppressed effect produced mechanical output')
    if effect == 'vp20' and abs(output['output_immediate_vp'] - 20 * resolutions) > 1e-6:
        raise SensitivityError('+20 VP control did not award exactly 20 VP per resolution')
    if effect == 'raise20' and output['output_immediate_vp'] != 0:
        raise SensitivityError('Raise +20 unexpectedly awarded immediate VP')
    if effect == 'vp20' and output['output_die_raise_pips'] != 0:
        raise SensitivityError('+20 VP control unexpectedly raised dice')
    if resolutions == 0:
        status = 'SUPPRESSED_ZERO_OUTPUT_UNEXERCISED' if effect == 'suppressed' else 'NOT_EXERCISED'
    elif effect == 'suppressed':
        status = 'PASS_DISABLED_ZERO_OUTPUT'
    elif effect == 'raise20' and output['output_die_raise_pips'] == 0:
        status = 'EXERCISED_BUT_CAPPED_OR_NO_GAIN'
    else:
        status = 'MECHANICAL_CONTROL_EXERCISED'
    return {
        'status': status, 'effect': effect,
        'matched_games': len(keys), 'official_resolutions': official_resolutions,
        'intervention_resolutions': resolutions,
        'suppressed_output_zero': (all(v == 0 for v in output.values()) if effect == 'suppressed' else None),
        'official_output_totals': ordinary,
        'intervention_output_totals': output,
        'intervention_raise_pips_per_resolution':
            output['output_die_raise_pips'] / resolutions if resolutions else None,
        'official_raise_pips_per_resolution':
            ordinary['output_die_raise_pips'] / official_resolutions,
        'outcome_differences': {c: paired_delta(a, b, keys, c) for c in
                                ('win_share', 'final_vp', 'strike_vp')},
        'limitations': ('A changed full-game trajectory can change activation count and die targeting; '
                        'per-resolution average is not a same-state causal comparison. '
                        'Intervals are exploratory and assume independent game samples.')
    }


def pilot_plan():
    plan = pair.launcher.make_plan(QUESTION)
    pair.paired_inputs(plan)
    if plan['target']['id'] != 'Root_05_02' or plan['rules']['battle_structure'] != 'THREE_ENGAGEMENTS':
        raise SensitivityError('not the current v38 Root Four More study')
    current = provenance.collect('THREE_ENGAGEMENTS')
    if current['fingerprint'] != plan['ruleset_provenance']['fingerprint']:
        raise SensitivityError('question plan and current ruleset differ')
    return plan


def run_logged(command, path):
    with path.open('a', encoding='utf8') as log:
        with subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT, text=True, bufsize=1) as proc:
            for line in proc.stdout:
                print(line, end='', flush=True)
                log.write(line)
            code = proc.wait()
    if code:
        raise SensitivityError(f'command failed (exit {code}); see {path}')


def perform(plan, folder):
    run_logged(['./gradlew', '--no-daemon', 'writeSimulationRuntimeClasspath'], folder / 'build.log')
    run_logged([sys.executable, str(ROOT/'bin/plant_question_pair.py'),
                str(QUESTION), '--run', '--no-build'], folder / 'paired.log')
    args = pair.paired_inputs(plan)
    output_root = ROOT / args[args.index('--output-root') + 1]
    result = pair.discover_result_dir(output_root, plan)
    cohort = result / plan['target']['id'] / 'context-00'
    official_file = cohort / 'holdout' / 'holdout.tsv'
    weights = (cohort/'targeted'/'champion.weights', cohort/'unrestricted'/'champion.weights')
    if not official_file.is_file() or any(not p.is_file() for p in weights):
        raise SensitivityError('missing frozen official cohort/weights')
    stage = Path.home()/'Downloads'/f"{plan['question_id']}-paired-frozen.tgz"
    if not stage.is_file():
        raise SensitivityError('paired suppressed stage archive was not published')
    shutil.copy2(stage, folder/'source-paired-frozen.tgz')
    official = pair.evidence_rows(official_file)
    official_sets = [k for k in official if k.get('matchup') == 'targeted_vs_unrestricted' and k.get('role') == 'targeted']
    if not official_sets:
        raise SensitivityError('official test has no targeted observations')
    suppressed_file = result/'paired-suppressed'/'holdout.tsv'
    if not suppressed_file.is_file():
        raise SensitivityError('no suppressed frozen comparison')
    reports = {'suppressed': assess_control(official, pair.evidence_rows(suppressed_file), 'suppressed')}
    for name, effect in CONTROLS.items():
        destination = result/f'sensitivity-{name}'
        destination.mkdir(parents=True, exist_ok=True)
        fp = pair.r3a.hashed({'schema':'v38-effect-sensitivity-v1',
            'plan':plan['fingerprint'], 'ruleset':plan['ruleset_provenance']['fingerprint'],
            'effect':effect, 'weights':[pair.r3a.audit.sha256(p) for p in weights],
            'evaluator':pair.r3a.audit.sha256(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt')})
        command = pair.frozen_command(plan, plan, *weights, destination, fp, effect_variant=effect)
        budget = plan['units'][0]['budget']['holdout_games']
        if not pair.r3a.holdout_valid(destination, fp, *weights, budget):
            run_logged(command, folder/f'{name}.log')
        else:
            (folder/f'{name}.log').write_text('Reused validated existing checkpoint\n')
        if not pair.r3a.holdout_valid(destination, fp, *weights, budget):
            raise SensitivityError(f'{name} checkpoint failed validation')
        shutil.copy2(destination/'holdout.tsv', folder/f'{name}.tsv')
        reports[name] = assess_control(official, pair.evidence_rows(destination/'holdout.tsv'), name)
    shutil.copy2(official_file, folder/'official.tsv')
    shutil.copy2(suppressed_file, folder/'suppressed.tsv')
    return reports




def classify_calibration(controls):
    """Separate observational absence of an effect from mechanically tested no-op.

    A zero-output suppressed cohort whose agent never activates the effect does
    NOT certify the intervention was exercised. This is an inconclusive control,
    not an invalid-data failure, and not a passing suppression test.
    """
    suppressed = controls['suppressed']
    raise20 = controls['raise20']
    vp20 = controls['vp20']
    if suppressed['status'] not in ('PASS_DISABLED_ZERO_OUTPUT', 'SUPPRESSED_ZERO_OUTPUT_UNEXERCISED'):
        raise SensitivityError('suppression control status is invalid')
    if suppressed['intervention_output_totals'] and any(v != 0 for v in suppressed['intervention_output_totals'].values()):
        raise SensitivityError('suppressed effect produced mechanical output')
    if vp20['status'] == 'NOT_EXERCISED':
        return 'INCONCLUSIVE_VP20_NOT_EXERCISED', 2
    if vp20['status'] != 'MECHANICAL_CONTROL_EXERCISED':
        raise SensitivityError('positive +20 VP control status is invalid')
    if raise20['status'] in ('NOT_EXERCISED', 'EXERCISED_BUT_CAPPED_OR_NO_GAIN'):
        return 'INCONCLUSIVE_NONVP_CONTROL_NOT_MECHANICALLY_EXERCISED', 2
    if raise20['status'] != 'MECHANICAL_CONTROL_EXERCISED':
        raise SensitivityError('Raise +20 control status is invalid')
    if suppressed['status'] == 'SUPPRESSED_ZERO_OUTPUT_UNEXERCISED':
        return 'INCONCLUSIVE_SUPPRESSION_NEVER_ACTIVATED', 2
    return 'PASS_MECHANICAL_CONTROLS_ONLY_COMPETITIVE_SENSITIVITY_UNPROVEN', 0


def reassess_archive(path):
    """Recompute every control from archived TSVs without running Gradle/Java.

    A reassessed result remains historical evidence, not a fresh experiment
    against the current checkout; preserve the original provenance and digest.
    """
    required = ('sensitivity.json', 'official.tsv', 'suppressed.tsv', 'raise20.tsv', 'vp20.tsv')
    try:
        with tarfile.open(path, 'r:gz') as archive:
            data = {}
            for name in required:
                member = archive.getmember(name)
                if not member.isfile() or member.size > 20_000_000:
                    raise SensitivityError(f'unsafe or oversized archive member: {name}')
                stream = archive.extractfile(member)
                if stream is None:
                    raise SensitivityError(f'cannot read archive member: {name}')
                data[name] = stream.read().decode('utf-8')
    except (tarfile.TarError, KeyError, UnicodeError) as exc:
        raise SensitivityError(f'missing or invalid calibration archive: {exc}') from exc
    prior = json.loads(data['sensitivity.json'])
    if prior.get('schema') != 'v38-effect-sensitivity-v1' or 'ruleset_provenance' not in prior:
        raise SensitivityError('not a complete v38 sensitivity evidence archive')
    if prior['ruleset_provenance'].get('battle_structure') != 'THREE_ENGAGEMENTS':
        raise SensitivityError('archive does not use v38 Three Engagements')
    def parse(name):
        rows = list(csv.DictReader(io.StringIO(data[name]), delimiter='\t'))
        if not rows:
            raise SensitivityError(f'empty calibration observations: {name}')
        return rows
    official = parse('official.tsv')
    controls = {name: assess_control(official, parse(f'{name}.tsv'), name)
                for name in ('suppressed', 'raise20', 'vp20')}
    status, exit_code = classify_calibration(controls)
    result = {key: value for key, value in prior.items()
              if key not in ('controls', 'error', 'status')}
    result.update(status=status, controls=controls,
                  reassessment={'source_archive_sha256': hashlib.sha256(path.read_bytes()).hexdigest(),
                                'type': 'ARCHIVE_ONLY_NO_SIMULATION',
                                'note': 'Recomputed from archived observations; no code or policies were run.'})
    return result, exit_code


def markdown_report(result):
    """Readable explanation of measured controls; always state limits."""
    lines = ['# V38 Root Four More effect-sensitivity pilot', '',
             f"**Gate:** {result['status']}", '',
             'This is a two-player, one-Grove frozen Buy-policy calibration, '
             '**not a card-balance verdict**.', '']
    if result.get('reassessment'):
        lines += ['**Archive reassessment only:** existing TSV observations were rechecked; no simulations were run.', '']
    if result.get('controls', {}).get('suppressed', {}).get('status') == 'SUPPRESSED_ZERO_OUTPUT_UNEXERCISED':
        lines += ['**Suppression limitation:** the disabled effect generated zero output, but the targeted player never activated it. This is consistent with the policy avoiding an inert action; it does NOT demonstrate a forced no-op activation. The suppression control remains inconclusive until a forced-use scenario executes it.', '']
    if result.get('error'):
        lines += [f"**Failure:** {result['error']}", '']
    controls = result.get('controls', {})
    if controls:
        lines += ['| Condition | Status | Effect resolutions | Raised pips | Immediate VP |',
                  '|---|---|---:|---:|---:|']
        for name in ('suppressed', 'raise20', 'vp20'):
            item = controls.get(name)
            if not item:
                continue
            values = item['intervention_output_totals']
            lines.append(f"| {name} | {item['status']} | {item['intervention_resolutions']:g} | "
                         f"{values['output_die_raise_pips']:g} | {values['output_immediate_vp']:g} |")
        lines += ['', '## Paired observed outcomes (intervention minus official)', '']
        for name, item in controls.items():
            lines.append(f'### {name}')
            for measure, datum in item['outcome_differences'].items():
                ci = datum['approx_95_ci']
                interval = f' ({ci[0]:+.3f} to {ci[1]:+.3f} approx. 95% interval)' if ci else ''
                lines.append(f"- {measure}: {datum['mean_delta']:+.3f}{interval}; n={datum['n']} paired games")
            lines.append('')
    lines += ['## What this does not establish', '',
              '- Eight held-out games per matchup do not support a competitive sensitivity conclusion.',
              '- Zero suppressed activations are not evidence of a directly exercised no-op; use a same-state forced activation test.',
              '- Die caps and changed trajectories can suppress the nominal advantage of Raise +20.',
              '- Buy policy is frozen; activation and tactical targeting retain Human Baseline limits.',
              '- The +20 VP control validates direct VP telemetry, not strategic non-VP exploitation.',
              '- Independent countersearch, same-state effect comparisons and multi-Grove/player counts are still required.', '']
    return '\n'.join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument('--plan', action='store_true')
    group.add_argument('--run', action='store_true')
    group.add_argument('--reassess-archive', type=Path, metavar='ARCHIVE',
                       help='recompute the uploaded sensitivity results without rerunning any simulations')
    parser.add_argument('--mechanical-archive', type=Path,
                        help='current PASS archive from bin/verify_current_card_mechanics')
    o = parser.parse_args(argv)
    if o.plan:
        try:
            p = pilot_plan()
            print(json.dumps({'status':'PLAN_ONLY_NOT_RUN', 'target':p['target']['title'],
                'ruleset':p['ruleset_provenance']['fingerprint'],
                'stages':['official discovery and suppressed pairing', 'one-sided Raise +20',
                          'one-sided +20 VP', 'mechanical exposure and paired outcomes'],
                'holdout_games_per_matchup':p['units'][0]['budget']['holdout_games'],
                'budget_warning':'tiny diagnostic pilot; no balance or sensitivity certification'},indent=2))
            return 0
        except (SensitivityError, ValueError, OSError) as exc:
            parser.error(str(exc))
    downloads = Path.home()/'Downloads'
    downloads.mkdir(exist_ok=True, parents=True)
    folder = Path(tempfile.mkdtemp(prefix='leaf-v38-sensitivity-',dir=downloads))
    status = {'schema':'v38-effect-sensitivity-v1','status':'FAIL_INCOMPLETE',
              'scope':'Root Four More: two-player one-Grove frozen Buy policy; no balance verdict'}
    code = 1
    try:
        if o.reassess_archive is not None:
            status, code = reassess_archive(o.reassess_archive)
        else:
            if o.mechanical_archive is None:
                raise SensitivityError('--mechanical-archive is required; use the real file in ~/Downloads, or rerun bin/verify_current_card_mechanics')
            status['mechanical'] = readiness.validate_mechanical(o.mechanical_archive)
            status['mechanical_sha256'] = hashlib.sha256(o.mechanical_archive.read_bytes()).hexdigest()
            plan = pilot_plan()
            status['plan_fingerprint'] = plan['fingerprint']
            status['ruleset_provenance'] = plan['ruleset_provenance']
            status['controls'] = perform(plan, folder)
            status['status'], code = classify_calibration(status['controls'])
    except (SensitivityError, readiness.ReadinessError, ValueError, OSError, subprocess.SubprocessError) as exc:
        status['error'] = str(exc)
        print('SENSITIVITY CHECK FAILED: '+str(exc), file=sys.stderr)
    (folder/'sensitivity.json').write_text(json.dumps(status,indent=2,sort_keys=True)+'\n')
    (folder/'ASSESSMENT.md').write_text(markdown_report(status))
    stamp = datetime.now().strftime('%Y%m%d-%H%M%S')
    target = downloads/f'leaf-v38-effect-sensitivity-{stamp}.tgz'
    with tarfile.open(target,'w:gz') as tar:
        for file in sorted(folder.iterdir()):
            tar.add(file,arcname=file.name)
    with tarfile.open(target,'r:gz') as tar:
        if 'sensitivity.json' not in tar.getnames():
            print('archive verification failed',file=sys.stderr)
            return 1
    shutil.rmtree(folder)
    print(f'NC A2 EFFECT SENSITIVITY: {status["status"]}')
    print(f'UPLOAD THIS FILE: {target}')
    return code


if __name__ == '__main__':
    sys.exit(main())
