#!/usr/bin/env python3
"""A2 v38 competitive-sensitivity *pilot*, not an all-card balance verdict.

Independent Buy-only searches for official/suppressed/Raise+20 Root Four More,
paired frozen evaluations, and variant-appropriate fixed-specialist counters.
Uses the existing R3A direct-Java worker and checkpoint format. One Gradle
build for the full batch; each independent condition runs in its own JVM.
"""
from __future__ import annotations

import argparse
from datetime import datetime, timedelta
import fcntl
import hashlib
import json
import math
from pathlib import Path
import shutil
from types import SimpleNamespace
import subprocess
import sys
import tarfile
import time

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_pair as pair
from lib import research_ruleset_provenance as provenance

QUESTION = ROOT / 'doc/research/experiments/card-balance/questions/root-four-more-v38.json'
OUTPUT_BASE = ROOT / 'output/experiments/v38-competitive-sensitivity'
RUNNER = ROOT / 'bin/verify_v38_competitive_sensitivity.py'
EFFECTS = {
    'official': 'official',
    'suppressed': 'effect:RESEARCH_NO_EFFECT',
    'raise20': 'effect:RESEARCH_RAISE_DIE_PLUS_20',
    'vp20': 'effect:RESEARCH_GAIN_TWENTY_VP',
}
METRICS = ('win_share', 'final_vp', 'strike_vp', 'plant_vp', 'target_purchases',
           'target_grafted', 'output_resolutions', 'output_die_raise_pips',
           'output_immediate_vp', 'output_drawn_dice', 'output_drawn_pips')


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def study_plan(settings):
    plan = pair.launcher.make_plan(QUESTION)
    pair.paired_inputs(plan)  # validates current Grove and launcher support
    current = provenance.collect('THREE_ENGAGEMENTS')
    if (plan['target']['id'] != 'Root_05_02' or
        plan['rules']['battle_structure'] != 'THREE_ENGAGEMENTS' or
        plan['rules']['round_pattern'] != [3, 2, 2] or
        plan['ruleset_provenance']['fingerprint'] != current['fingerprint']):
        raise ValueError('not a current v38 Root Four More question/ruleset')
    if settings['population'] < 3 or settings['elites'] >= settings['population']:
        raise ValueError('invalid policy population/elites')
    seeds = plan['units'][0]['seeds']
    # Intentionally independent from the old 8-game exploratory cohort.
    options = dict(generations=settings['generations'], population=settings['population'],
                   elites=settings['elites'], games=settings['train_games'],
                   holdout_games=settings['holdout_games'], sigma=0.6, mutations=12,
                   evolution_seed=seeds['holdout'] + 600000,
                   seed=seeds['mechanical'] + 600000,
                   strategy_seed=seeds['strategy'] + 600000,
                   battle_structure='THREE_ENGAGEMENTS', effect_variant='official',
                   target_boost=15.0, target_min_purchase_rate=0.15,
                   target_purchase_bonus=0.2, flower_enabler_boost=8.0)
    # An independent, fixed held-out seed schedule is shared across all evaluations.
    options['holdout_seed'] = seeds['holdout'] + 9000000
    options['holdout_strategy_seed'] = seeds['strategy'] + 9000000
    identity = {'schema':'v38-competitive-sensitivity-v1',
                'question':plan['fingerprint'],
                'ruleset':current['fingerprint'],
                'runner':digest(RUNNER),
                'worker':digest(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt'),
                'options':options}
    return plan, options, identity


def manifest_fingerprint(identity):
    return pair.r3a.hashed(identity)


def stage_command(plan, options, stage_name, folder, phase, objective, effect,
                  targeted=None, unrestricted=None, fixed=None):
    params = SimpleNamespace(**options)
    params.effect_variant = EFFECTS[effect]
    # All nonofficial interventions are strictly one-sided.
    args = pair.r3a.args_for_stage(params, plan['target']['id'],
                                  [x['id'] for x in plan['grove']], folder,
                                  objective, 'fingerprint-placeholder', phase,
                                  targeted, unrestricted)
    args = [x for x in args if not x.startswith('--fingerprint=')]
    args.append('--effect-audience=targeted')
    if fixed is not None:
        args.append('--fixed-opponent='+str(fixed))
    if phase == 'evaluate':
        args = [x for x in args if not x.startswith(('--seed=', '--strategy-seed='))]
        args.extend([f'--seed={options["holdout_seed"]}',
                     f'--strategy-seed={options["holdout_strategy_seed"]}'])
    signature = {
        'study':manifest_fingerprint(study_identity(plan, options)),
        'stage':stage_name, 'phase':phase, 'objective':objective,
        'effect':effect, 'audience':'targeted',
        'fixed_sha':digest(fixed) if fixed else None,
        'targeted_sha':digest(targeted) if targeted else None,
        'unrestricted_sha':digest(unrestricted) if unrestricted else None,
        'arguments':[x for x in args if not x.startswith('--output-dir=')],
    }
    fingerprint = manifest_fingerprint(signature)
    args.append('--fingerprint='+fingerprint)
    return args, fingerprint


def study_identity(plan, options):
    # The plan is already source- and ruleset-fingerprinted. Do not place the
    # current wall-clock time or Git dirty status into a checkpoint identity.
    return {'schema':'v38-competitive-sensitivity-v1', 'question':plan['fingerprint'],
            'ruleset':plan['ruleset_provenance']['fingerprint'],
            'runner':digest(RUNNER),
            'worker':digest(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt'),
            'options':options}


def launch(args, log):
    log.parent.mkdir(parents=True, exist_ok=True)
    with log.open('a', encoding='utf8') as out:
        with subprocess.Popen(args, cwd=ROOT, stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT, text=True, bufsize=1) as proc:
            for line in proc.stdout:
                print(line, end='', flush=True)
                out.write(line)
            status = proc.wait()
    if status:
        raise RuntimeError(f'command exited {status}; inspect {log}')


def execute_stage(plan, options, root, stage_name, phase, objective, effect,
                  targeted=None, unrestricted=None, fixed=None, progress=None):
    started = time.monotonic()
    folder = root / 'stages' / stage_name
    folder.mkdir(parents=True, exist_ok=True)
    args, fp = stage_command(plan, options, stage_name, folder, phase, objective,
                             effect, targeted, unrestricted, fixed)
    manifest = folder / 'stage-identity.json'
    identity = {'fingerprint':fp, 'command':args,
                'fixed_sha':digest(fixed) if fixed else None}
    if manifest.exists() and json.loads(manifest.read_text()) != identity:
        raise RuntimeError(f'stage identity changed; refusing mixed checkpoint: {stage_name}')
    manifest.write_text(json.dumps(identity, indent=2)+'\n')
    if phase == 'train':
        ready = (pair.r3a.validate_generations(folder, fp,
                 options['generations'], options['population']) == options['generations']
                 and (folder/'champion.weights').is_file())
    else:
        ready = pair.r3a.holdout_valid(folder, fp, targeted, unrestricted,
                                       options['holdout_games'])
    if ready:
        print(f'CHECKPOINT {stage_name}: validated and reused', flush=True)
    else:
        print(f'RUN {stage_name} ({phase}, {effect}, {objective})', flush=True)
        launch(args, folder/'stage.log')
    if phase == 'train':
        if pair.r3a.validate_generations(folder, fp,
                options['generations'], options['population']) != options['generations']:
            raise RuntimeError(f'incomplete training: {stage_name}')
        champion = folder/'champion.weights'
        if not champion.is_file():
            raise RuntimeError(f'missing champion: {stage_name}')
        if progress:
            progress(stage_name, ready, time.monotonic()-started)
        return champion
    if not pair.r3a.holdout_valid(folder, fp, targeted, unrestricted,
                                 options['holdout_games']):
        raise RuntimeError(f'invalid held-out checkpoint: {stage_name}')
    if progress:
        progress(stage_name, ready, time.monotonic()-started)
    return folder/'holdout.tsv'


def read_target(path, n):
    rows = pair.evidence_rows(path)
    expected = n * 6
    if len(rows) != expected:
        raise ValueError(f'{path}: expected {expected} rows, got {len(rows)}')
    keys = [(r['matchup'], r['sample'], r['role'], r['seat']) for r in rows]
    if len(set(keys)) != expected:
        raise ValueError(f'{path}: duplicate game/role/seat rows')
    pairings=(('targeted_vs_unrestricted','targeted','unrestricted'),
              ('targeted_vs_baseline','targeted','baseline'),
              ('unrestricted_vs_baseline','unrestricted','baseline'))
    required = {
        (name,str(sample),role,str(seat))
        for name,a,b in pairings
        for sample in range(n)
        for role,seat in ((a,sample%2),(b,1-sample%2))
    }
    if set(keys) != required:
        raise ValueError(f'{path}: missing or unexpected matchup/seat/role rows')
    target = sorted((r for r in rows if r['matchup'] == 'targeted_vs_unrestricted'
                     and r['role'] == 'targeted'), key=lambda x: int(x['sample']))
    if len(target) != n or [int(r['sample']) for r in target] != list(range(n)):
        raise ValueError(f'{path}: incomplete targeted pairing')
    for r in target:
        if int(r['seat']) != int(r['sample']) % 2:
            raise ValueError(f'{path}: seat rotation mismatch')
        for field in METRICS:
            if not math.isfinite(float(r[field])):
                raise ValueError(f'{path}: nonfinite {field}')
    return rows, target


def paired_stats(original, changed, n, require_untreated=False):
    raw_a, a = read_target(original, n)
    raw_b, b = read_target(changed, n)
    if require_untreated:
        ctrl = lambda rows: sorted((r for r in rows if r['matchup'] ==
                                    'unrestricted_vs_baseline'),
                                   key=lambda x:(int(x['sample']),x['role']))
        if ctrl(raw_a) != ctrl(raw_b):
            raise ValueError('untreated control mismatch across paired conditions')
    if [(x['sample'],x['seat']) for x in a] != [(x['sample'],x['seat']) for x in b]:
        raise ValueError('paired seed/seat mismatch')
    out = {}
    for field in METRICS:
        diffs = [float(y[field])-float(x[field]) for x,y in zip(a,b)]
        mean = sum(diffs)/n
        variance = sum((v-mean)**2 for v in diffs)/(n-1) if n>1 else 0
        half = 1.96 * (variance/n)**0.5 if n>1 else None
        out[field] = {'n_games':n, 'mean_delta':mean,
                      'approx_95_ci': [mean-half, mean+half] if half is not None else None}
    return out


def summarize_observations(path, n):
    _, target = read_target(path, n)
    out = {'games':n, 'seat_0_games':sum(int(r['seat'])==0 for r in target)}
    for field in METRICS:
        vals = [float(r[field]) for r in target]
        out[field] = {'total':sum(vals), 'mean':sum(vals)/n}
    out['actual_effect_exercised'] = out['output_resolutions']['total'] > 0
    resolutions=out['output_resolutions']['total']
    out['raised_pips_per_resolution'] = (out['output_die_raise_pips']['total']/resolutions
                                          if resolutions else None)
    return out


def analyze(root, options):
    h = options['holdout_games']
    def evidence(stage):
        folder=root/'stages'/stage
        f=folder/'holdout.tsv'
        if not f.is_file():
            raise RuntimeError(f'missing completed stage {stage}')
        manifest=folder/'stage-identity.json'
        if not manifest.is_file():
            raise RuntimeError(f'missing evidence provenance: {stage}')
        proof=json.loads(manifest.read_text())
        cmd=proof['command']
        def arg(key):
            return Path(next(x.split('=',1)[1] for x in cmd if x.startswith(key+'=')))
        if not pair.r3a.holdout_valid(folder, proof['fingerprint'],
                         arg('--targeted'), arg('--unrestricted'), h):
            raise RuntimeError(f'checkpoint fails content/weight validation: {stage}')
        return f
    official = evidence('official-eval')
    reports = {}
    base = summarize_observations(official, h)
    for variant in ('suppressed','raise20','vp20'):
        path = evidence('frozen-'+variant)
        obs = summarize_observations(path,h)
        delta = paired_stats(official,path,h,require_untreated=True)
        if variant=='suppressed' and any(obs[x]['total'] != 0 for x in
                ('output_immediate_vp','output_die_raise_pips','output_drawn_dice','output_drawn_pips')):
            raise RuntimeError('suppressed effect produced mechanical output')
        if variant=='vp20' and obs['output_immediate_vp']['total'] != 20*obs['output_resolutions']['total']:
            raise RuntimeError('VP20 effect did not award 20 per resolution')
        reports['frozen-'+variant] = {'comparison':'same trained policies, changed target-seat effect',
                                     'observations':obs, 'paired_delta':delta}
    for variant in ('suppressed','raise20'):
        path = evidence('adapted-'+variant+'-eval')
        reports['adapted-'+variant] = {
            'comparison':'separately optimized target Buy policy, not a same-policy causal delta',
            'observations':summarize_observations(path,h),
            'paired_delta':paired_stats(official,path,h,require_untreated=True)}
    for variant in ('official','raise20'):
        path=evidence('counter-'+variant+'-eval')
        reference = official if variant=='official' else evidence('adapted-raise20-eval')
        reports['counter-'+variant] = {
            'comparison':'fixed specialist vs separately trained challenger; changes opponent too',
            'observations':summarize_observations(path,h),
            'paired_delta':paired_stats(reference,path,h,require_untreated=False)}
    critical=[]
    if not base['actual_effect_exercised']:
        critical.append('Official effect was not exercised in full-game holdout')
    if not reports['frozen-raise20']['observations']['actual_effect_exercised']:
        critical.append('Raise +20 was not exercised')
    if reports['frozen-raise20']['observations']['output_die_raise_pips']['total'] == 0:
        critical.append('Raise +20 produced no realized increase (dice caps/targeting)')
    if not reports['frozen-vp20']['observations']['actual_effect_exercised']:
        critical.append('VP20 was not exercised')
    if not reports['frozen-suppressed']['observations']['actual_effect_exercised']:
        critical.append('Suppressed effect was never activated; full-game suppression remains observationally unexercised')
    flags = list(critical)
    if h < 100:
        flags.append('Fewer than 100 independent game samples; very broad exploratory interval')
    observed_raise=reports['frozen-raise20']['observations']
    if (base['raised_pips_per_resolution'] is not None and
        observed_raise['raised_pips_per_resolution'] is not None and
        observed_raise['raised_pips_per_resolution'] <= base['raised_pips_per_resolution']):
        flags.append('Raise +20 did not increase pips per resolution in this observed cohort; examine caps, targets, and changed decisions')
    flags.extend(['Only one training seed per condition, one Grove, two players, Buy-policy adaptation only',
                  'Plant targeting, Cultivation/Battle Main/Support and Wisp decisions remain Human Baseline',
                  'Countersearch tests one challenger, not robustness against all independent expert strategies'])
    return {'schema':'v38-competitive-sensitivity-report-v1',
            'status':'EXPLORATORY_WITH_LIMITATIONS' if not critical else 'INVESTIGATE_INCOMPLETE_SENSITIVITY',
            'ruleset':'THREE_ENGAGEMENTS', 'official':base, 'comparisons':reports,
            'flags':flags, 'decision':'INVESTIGATE_ONLY_NO_CARD_BALANCE_VERDICT'}


def markdown(report):
    lines=['# A2 v38 — Root Four More competitive-sensitivity pilot','',
           f'**Status:** {report["status"]}',
           '**Assessment:** Investigate (no balance verdict)','',
           'All games use a legal nine-card Grove, 3/2/2 rounds and v38 Three Engagements.',
           'Only Buy decisions are trained; all companion policy families remain Human Baseline.','',
           '| Comparison | Δ win share (pp) | Δ final VP | Resolutions |',
           '|---|---:|---:|---:|']
    for name,data in report['comparisons'].items():
        d=data['paired_delta']; c=data['observations']
        lines.append(f'| {name} | {100*d["win_share"]["mean_delta"]:+.1f} | '
                     f'{d["final_vp"]["mean_delta"]:+.2f} | '
                     f'{c["output_resolutions"]["total"]:g} |')
    lines+=['','**Intervals are exploratory normal approximations over paired independent game samples.**',
            'No claim is made of causal order or human skill parity.','',
            '## Limitations and incomplete gates','']
    lines += ['- '+x for x in report['flags']]
    lines+=['','## How to read the comparisons','',
            '- Frozen comparisons isolate an effect with the same frozen Buy policies.',
            '- Adapted comparisons change both effect and learned Buy policy.',
            '- Countersearch comparisons change the opponent; they do not estimate an effect-only delta.',
            '- Suppression avoidance is not proof an effect has zero usefulness.',
            '- A stronger effect is not dominant without independent, counterable expert play.','']
    return '\n'.join(lines)


def package(root, status):
    (root/'run-status.json').write_text(json.dumps(status,indent=2)+'\n')
    archive = root/'v38-competitive-sensitivity-evidence.tgz'
    with tarfile.open(archive,'w:gz') as out:
        for f in sorted(root.rglob('*')):
            if f.is_file() and f!=archive and f.name!='.lock':
                out.add(f, arcname=str(f.relative_to(root)))
    dest=Path.home()/'Downloads';dest.mkdir(parents=True,exist_ok=True)
    final=dest/f'leaf-v38-competitive-sensitivity-{root.name}.tgz'
    shutil.copy2(archive,final)
    if digest(archive)!=digest(final):
        raise RuntimeError('output archive copy checksum mismatch')
    print('UPLOAD THIS FILE: '+str(final), flush=True)
    return final


def run_study(root, plan, options, no_build):
    total_stages=14
    completed=0
    durations=[]
    begin=time.monotonic()
    def progress(name, skipped, duration):
        nonlocal completed
        completed+=1
        if not skipped:
            durations.append(duration)
        remaining=(total_stages-completed)*(sum(durations)/len(durations)) if durations else None
        finish=(datetime.now()+timedelta(seconds=remaining)).strftime('%Y-%m-%d %I:%M %p') if remaining is not None else 'pending first completed stage'
        print(f'OVERALL_PROGRESS {completed}/{total_stages} stage={name} skipped={int(skipped)} '
              f'elapsed={time.monotonic()-begin:.0f}s estimated_remaining='
              f'{remaining if remaining is not None else "unknown"}s projected_finish={finish}',flush=True)
    if not no_build:
        launch(['./gradlew','--no-daemon','writeSimulationRuntimeClasspath'],root/'build.log')
    elif not (ROOT/'build/simulation-runtime-classpath.txt').is_file():
        raise RuntimeError('--no-build requires a precompiled simulation classpath')
    train = lambda name,effect,objective='targeted',fixed=None: execute_stage(
        plan,options,root,name,'train',objective,effect,fixed=fixed,progress=progress)
    evaluate = lambda name,effect,t,u: execute_stage(
        plan,options,root,name,'evaluate','targeted',effect,targeted=t,unrestricted=u,progress=progress)
    # Official independent discovery, then common held-out baseline.
    specialist = train('official-targeted-train','official')
    generalist = train('official-unrestricted-train','official','unrestricted')
    evaluate('official-eval','official',specialist,generalist)
    # Frozen effects: same policies and paired held-out seeds in each condition.
    for variant in ('suppressed','raise20','vp20'):
        evaluate('frozen-'+variant,variant,specialist,generalist)
    # Reoptimization allows target-search adaptation to the intervention.
    adapted={}
    for variant in ('suppressed','raise20'):
        adapted[variant]=train('adapted-'+variant+'-train',variant)
        evaluate('adapted-'+variant+'-eval',variant,adapted[variant],generalist)
    # Challenger learns against the fixed specialist; the Kotlin worker applies
    # the variant to that fixed opponent, NEVER to the challenger.
    for variant in ('official','raise20'):
        held = specialist if variant=='official' else adapted['raise20']
        challenger=train('counter-'+variant+'-train',variant,'unrestricted',held)
        evaluate('counter-'+variant+'-eval',variant,held,challenger)
    return analyze(root,options)


def main(argv=None):
    ap=argparse.ArgumentParser(description=__doc__)
    mode=ap.add_mutually_exclusive_group(required=True)
    mode.add_argument('--plan',action='store_true')
    mode.add_argument('--run',action='store_true')
    mode.add_argument('--report',action='store_true')
    ap.add_argument('--generations',type=int,default=2)
    ap.add_argument('--population',type=int,default=4)
    ap.add_argument('--elites',type=int,default=1)
    ap.add_argument('--train-games',type=int,default=12)
    ap.add_argument('--holdout-games',type=int,default=128)
    ap.add_argument('--no-build',action='store_true')
    ap.add_argument('--output-root',type=Path,default=OUTPUT_BASE)
    args=ap.parse_args(argv)
    settings={k:getattr(args,k) for k in ('generations','population','elites','train_games','holdout_games')}
    if any(v<1 for v in settings.values()):
        ap.error('budgets must be positive integers')
    try:
        plan,options,identity=study_plan(settings)
        runid=manifest_fingerprint(identity)[:20]
        root=(args.output_root.resolve()/runid)
        if args.plan:
            print(json.dumps({'status':'PLAN_ONLY','study_id':runid,'ruleset':'THREE_ENGAGEMENTS',
                'target':plan['target']['title'],'grove':[x['title'] for x in plan['grove']],
                'budgets':settings, 'stages':14, 'independent_conditions':
                ['official','suppressed','raise20','vp20'],
                'scope':'two-player Buy-policy only; no balance verdict',
                'result_dir':str(root)},indent=2))
            return 0
        root.mkdir(parents=True,exist_ok=True)
        with (root/'.lock').open('a+') as lock:
            fcntl.flock(lock.fileno(),fcntl.LOCK_EX|fcntl.LOCK_NB)
            previous=root/'manifest.json'
            if previous.exists() and json.loads(previous.read_text())!=identity:
                raise RuntimeError('run manifest changed: refusing mixed research')
            previous.write_text(json.dumps(identity,indent=2)+'\n')
            if args.run:
                tic=time.monotonic()
                try:
                    report=run_study(root,plan,options,args.no_build)
                    report['elapsed_seconds']=round(time.monotonic()-tic,2)
                    (root/'assessment.json').write_text(json.dumps(report,indent=2)+'\n')
                    (root/'ASSESSMENT.md').write_text(markdown(report))
                    package(root,{'status':'COMPLETE_EXPLORATORY_NOT_BALANCE_CERTIFIED'})
                    print('STATUS: '+report['status'],flush=True)
                    return 0
                except (RuntimeError,ValueError,OSError,subprocess.CalledProcessError) as exc:
                    package(root,{'status':'FAIL_INCOMPLETE','error':str(exc)})
                    print('STATUS: FAIL_INCOMPLETE — '+str(exc),file=sys.stderr)
                    return 1
            report=analyze(root,options)
            (root/'assessment.json').write_text(json.dumps(report,indent=2)+'\n')
            (root/'ASSESSMENT.md').write_text(markdown(report))
            package(root,{'status':'COMPLETE_EXPLORATORY_NOT_BALANCE_CERTIFIED'})
            return 0
    except (RuntimeError,ValueError,OSError,BlockingIOError) as exc:
        ap.error(str(exc))

if __name__=='__main__':
    sys.exit(main())
