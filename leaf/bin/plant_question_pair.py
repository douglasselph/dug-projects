#!/usr/bin/env python3
"""One-sided frozen official-versus-suppressed Plant effect comparison.

Reusable for any canonical Plant: uses existing R3A discovery and the existing
seat-scoped research effect mechanism. Never claims unrequested stages ran.
"""
import argparse
import csv
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT/'bin'))
import importlib.machinery
import importlib.util

def load(name, path):
    loader = importlib.machinery.SourceFileLoader(name, str(path))
    spec = importlib.util.spec_from_loader(name, loader)
    module = importlib.util.module_from_spec(spec)
    loader.exec_module(module)
    return module

launcher = load('question_entrypoint', ROOT/'bin/plant_question')
r3a = launcher.load_legacy_r3a()
import plant_question_report as paired_report
import plant_question_roster as rosters


def held_out(plan):
    """Held-out roster players of a schema v2 plan; none in v1."""
    return tuple(plan['roster']['held_out']) if 'roster' in plan else ()


def paired_inputs(plan):
    conditions = {c['name']: c for c in plan['conditions']}
    official = conditions.get('official')
    suppressed = conditions.get('suppressed')
    if not official or official['kind'] != 'official' or official['scope'] != 'all_players':
        raise ValueError('requires an official all_players condition')
    if not suppressed or suppressed['kind'] != 'suppressed' or suppressed['scope'] != 'target_seat':
        raise ValueError('requires a suppressed target_seat condition')
    if suppressed['target_role_effects'] != {plan['target']['id']: 'RESEARCH_NO_EFFECT'}:
        raise ValueError('suppression does not resolve to target-only RESEARCH_NO_EFFECT')
    if 2 not in {u['players'] for u in plan['units']}:
        raise ValueError('requires a declared two-player cohort')
    if not {'targeted_discovery','unrestricted_discovery','frozen_comparison','heldout_evaluation'} <= {u['stage'] for u in plan['units']}:
        raise ValueError('requires discovery, frozen comparison and held-out stages')
    # Deliberately run only the subset supported here. Do not misreport the rest.
    subset = dict(plan, units=[u for u in plan['units'] if u['condition'] == 'official' and
                              u['players'] == 2 and u['stage'] in launcher.SUPPORTED_R3A_STAGES])
    args = launcher.execution_args(subset, 'official', 2)
    return args


def official_run_signature(plan):
    """Describe the *current* R3A official cohort, not its output-directory count.

    R3A fingerprints each run from its launcher/source/input hashes and full
    settings. Research history legitimately contains many neighboring runs.
    Do not select one by timestamp or simply take the first manifest.
    """
    args = paired_inputs(plan)
    flags = dict(zip(args[::2], args[1::2]))
    # These are the inputs explicitly supplied by the declarative adapter.
    # R3A's remaining defaults are protected by its launcher file digest.
    int_flags = ('--contexts', '--market-seed', '--generations', '--population',
                 '--elites', '--games', '--holdout-games', '--seed',
                 '--strategy-seed', '--evolution-seed')
    settings = {
        flag.removeprefix('--').replace('-', '_'): int(flags[flag])
        for flag in int_flags
    }
    settings.update({
        'cards': flags['--cards'],
        'effect_variant': flags['--effect-variant'],
        'battle_structure': flags['--battle-structure'],
    })
    # Exactly what R3A stores: the reproducible ruleset, without machine-local fields.
    extra = {}
    if 'roster' in plan:
        extra['roster'] = {'path': flags['--roster'], 'sha256': flags['--roster-sha256'],
                           'companion': flags['--companion'], 'held_out': flags['--held-out']}
    current_ruleset = r3a.ruleset_provenance.reproducible(plan['ruleset_provenance'])
    return {
        'schema': 'r3a-plant-screen-v1',
        'ruleset_provenance': current_ruleset,
        'source_sha256': r3a.audit.source_digest(),
        'launcher_sha256': r3a.audit.sha256(ROOT / 'bin/r3a_plant_screen'),
        'inputs_sha256': {name: r3a.audit.sha256(ROOT / name)
                          for name in r3a.audit.DATA_FILES + r3a.audit.RESEARCH_FILES},
        'selection': [{'target': plan['target']['id'], 'context': 0,
                       'grove': [card['id'] for card in plan['grove']]}],
        'settings': settings,
        **extra,
    }


def discover_result_dir(output_root, plan):
    """Fail closed unless exactly one completed R3A manifest matches this plan.

    Stale historical runs are ignored, not deleted. Repeated identical runs
    normally reuse one R3A fingerprinted directory and its checkpoints.
    """
    expected = official_run_signature(plan)
    all_manifests = sorted(output_root.glob('*/manifest.json'))
    matches = []
    for file in all_manifests:
        try:
            manifest = json.loads(file.read_text(encoding='utf8'))
        except (OSError, ValueError):
            continue
        if not isinstance(manifest, dict):
            continue
        if any(manifest.get(key) != expected[key] for key in expected if key != 'settings'):
            continue
        actual_settings = manifest.get('settings', {})
        if not isinstance(actual_settings, dict) or any(
                actual_settings.get(key) != value for key, value in expected['settings'].items()):
            continue
        # The legacy runner's own manifest fingerprint pins the selected
        # directory name and detects manually modified/mixed runs.
        if file.parent.name != r3a.hashed(manifest)[:20]:
            continue
        matches.append(file.parent)
    if len(matches) != 1:
        raise RuntimeError(
            f'expected one current manifest-matched R3A run, found {len(matches)} '
            f'among {len(all_manifests)} in {output_root}; '
            'stale or modified historical runs cannot be used as current evidence'
        )
    return matches[0]


def frozen_command(plan, original, targeted, unrestricted, output, fingerprint,
                   effect_variant="RESEARCH_NO_EFFECT"):
    class O:
        pass
    o = O()
    b = original['units'][0]['budget']; seeds = original['units'][0]['seeds']
    o.generations = b['generations']; o.population = b['population']; o.elites = b['elites']
    o.games = b['train_games']; o.holdout_games = b['holdout_games']
    o.sigma = 0.6; o.mutations = 12
    o.evolution_seed = seeds['evolution' if 'roster' in plan else 'holdout']; o.seed = seeds['mechanical']; o.strategy_seed = seeds['strategy']
    o.battle_structure = plan['rules']['battle_structure']
    o.effect_variant = "official"
    o.target_boost = 15.; o.target_min_purchase_rate = 0.15
    o.target_purchase_bonus = 0.2; o.flower_enabler_boost = 8.
    if 'roster' in plan:
        roster = plan['roster']
        o.roster = roster['path']; o.roster_sha256 = roster['sha256']
        o.companion = roster['companion']; o.held_out = ','.join(roster['held_out'])
    card = plan['target']['id']; grove = [c['id'] for c in plan['grove']]
    cmd = r3a.args_for_stage(o, card, grove, output, 'targeted', fingerprint, 'evaluate',targeted,unrestricted)
    # R3A accepts research effect enum through the generic effect:NAME selector.
    # The default is the historical suppressed pairing. Explicit alternatives
    # allow independent *frozen* seat-isolated sensitivity controls.
    if effect_variant not in CONTROLS:
        raise ValueError(f'unsupported frozen effect variant: {effect_variant}')
    cmd = [x if not x.startswith('--effect-variant=') else f'--effect-variant=effect:{effect_variant}' for x in cmd]
    cmd.append('--effect-audience=targeted')
    return cmd


def evidence_rows(path):
    with path.open(newline='', encoding='utf-8') as f:
        return list(csv.DictReader(f, delimiter='\t'))


# Research controls a frozen held-out pairing can apply to the target seat (R-05).
# Columns are the per-seat totals R3A writes; each row's constraint and the
# aggregate signal define what "detected" means for that control.
OUTPUTS = ('immediate_vp', 'die_raise_pips', 'drawn_dice', 'drawn_pips')
CONTROLS = {
    'RESEARCH_NO_EFFECT': {'zero': OUTPUTS, 'signal': None},
    'RESEARCH_GAIN_TWENTY_VP': {'zero': ('die_raise_pips', 'drawn_dice', 'drawn_pips'), 'signal': 'immediate_vp',
                                'per_resolution': ('immediate_vp', 20, 20)},
    'RESEARCH_RAISE_DIE_PLUS_20': {'zero': ('immediate_vp', 'drawn_dice', 'drawn_pips'), 'signal': 'die_raise_pips'},
    'RESEARCH_DRAW_FOUR_DICE': {'zero': ('immediate_vp', 'die_raise_pips'), 'signal': 'drawn_dice',
                                'per_resolution': ('drawn_dice', 0, 4)},
}


def check_isolation(base, changed, control='RESEARCH_NO_EFFECT'):
    """Untreated games must be identical; the treated seat must show exactly the control's output."""
    if control not in CONTROLS:
        raise ValueError(f'unsupported control: {control}')
    expect = CONTROLS[control]
    key=lambda r:(r['matchup'],r['sample'],r['role'],r['seat'])
    a={key(x):x for x in base}; b={key(x):x for x in changed}
    if len(a)!=len(base) or len(b)!=len(changed) or a.keys()!=b.keys():
        raise ValueError('paired rows or pairing keys do not align')
    untreated=[k for k in a if k[0].startswith('unrestricted_vs_')]
    if not untreated or any(a[k]!=b[k] for k in untreated):
        raise ValueError('untreated control differs: effect leakage or RNG non-isolation')
    affected=[r for r in changed if r['matchup'].startswith('targeted_vs_') and r['role']=='targeted']
    if not affected:
        raise ValueError('no targeted experimental observations')
    for row in affected:
        if any(float(row[f'output_{k}']) != 0 for k in expect['zero']):
            raise ValueError(f'{control} target generated mechanical effect output outside the control')
        if 'per_resolution' in expect:
            column, low, high = expect['per_resolution']
            n = float(row.get('output_resolutions', 0))
            if not low * n <= float(row[f'output_{column}']) <= high * n:
                raise ValueError(f'{control} output {column} is not {low}..{high} per resolution')
    if expect['signal'] and sum(float(r[f'output_{expect["signal"]}']) for r in affected) <= 0:
        raise ValueError(f'Investigate: {control} was not detected (no {expect["signal"]} on the treated seat)')
    changes={}
    for metric in ('win_share','final_vp','strike_vp','plant_vp'):
        values=[float(b[k][metric])-float(a[k][metric]) for k in a if k[0]=='targeted_vs_unrestricted' and k[2]=='targeted']
        changes[metric]={'n':len(values),'paired_mean_delta':sum(values)/len(values)}
    result = {'control': control, 'untreated_control': 'PASS', 'control_output': 'PASS',
              'treated_resolutions': sum(float(r.get('output_resolutions', 0)) for r in affected),
              'matched_targeted_vs_unrestricted': changes, 'status': 'EXPLORATORY_ONLY_NO_BALANCE_VERDICT'}
    if control == 'RESEARCH_NO_EFFECT':
        result['suppressed_output'] = 'PASS'
    return result


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('question_file', type=Path)
    p.add_argument('--plan',action='store_true')
    p.add_argument('--run',action='store_true')
    p.add_argument('--no-build',action='store_true')
    p.add_argument('--control',default='RESEARCH_NO_EFFECT',choices=sorted(CONTROLS),
                   help='research effect for the frozen target-seat pairing (default: suppressed)')
    o=p.parse_args()
    try:
        plan=launcher.make_plan(o.question_file)
        args=paired_inputs(plan)
        if 'roster' in plan and o.control not in plan['controls']:
            raise ValueError(f'{o.control} is not declared by the question; its controls: {sorted(plan["controls"])}')
    except (ValueError,OSError) as exc:
        p.error(str(exc))
    if o.plan or not o.run:
        print(json.dumps({'question_id':plan['question_id'],'planned_subset':['official discovery',
          'official frozen held-out', 'target_seat suppressed frozen held-out'],
          'unimplemented_stages':'all remaining declared question cohorts and stages',
          'r3a_arguments':args},indent=2))
        return 0
    output=ROOT/args[args.index('--output-root')+1]
    cmd=[sys.executable,str(ROOT/'bin/r3a_plant_screen'),*args]
    if o.no_build:cmd.append('--no-build')
    rc=subprocess.call(cmd,cwd=ROOT)
    if rc:return rc
    result=discover_result_dir(output, plan)
    target=plan['target']['id']; cohort=result/target/'context-00'
    official=cohort/'holdout'/'holdout.tsv'
    t=cohort/'targeted'/'champion.weights'; u=cohort/'unrestricted'/'champion.weights'
    if not all(x.is_file() for x in (official,t,u)):
        raise RuntimeError('missing official evidence or frozen policy weights')
    suppressed=o.control=='RESEARCH_NO_EFFECT'
    variant=result/('paired-suppressed' if suppressed else 'paired-'+o.control.removeprefix('RESEARCH_').lower())
    variant.mkdir(exist_ok=True)
    inputs={'schema':'plant-question-paired-v1','plan':plan['fingerprint'],
       'ruleset':plan['ruleset_provenance']['fingerprint'],
       'weights':{str(x):r3a.audit.sha256(x) for x in (t,u)},
       'evaluator':r3a.audit.sha256(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt')}
    if not suppressed:inputs['control']=o.control  # suppressed keeps its historical fingerprint
    fp=r3a.hashed(inputs)
    frozen=frozen_command(plan,plan,t,u,variant,fp,o.control)
    if not r3a.holdout_valid(variant,fp,t,u,plan['units'][0]['budget']['holdout_games'],held_out(plan)):
        with (variant/'evaluate.log').open('a') as log:
            proc=subprocess.run(frozen,cwd=ROOT,stdout=log,stderr=subprocess.STDOUT)
        if proc.returncode:raise RuntimeError(f'{o.control} evaluation failed; see '+str(variant/'evaluate.log'))
    if not r3a.holdout_valid(variant,fp,t,u,plan['units'][0]['budget']['holdout_games'],held_out(plan)):
        raise RuntimeError(f'invalid {o.control} evaluation checkpoint')
    before,after=evidence_rows(official),evidence_rows(variant/'holdout.tsv')
    findings=check_isolation(before,after,o.control)
    reports=()
    if 'roster' in plan:
        assessed=paired_report.assess(before,after,o.control,CONTROLS[o.control]['signal'])
        reports=(paired_report.write(result,plan,assessed,rosters.render(plan['roster']['roles'])),result/'REPORT.md')
    findings_file=result/('paired-findings.json' if suppressed else f'{variant.name}-findings.json')
    findings_file.write_text(json.dumps(findings,indent=2)+'\n')
    (result/'question-plan.json').write_text(json.dumps(plan,sort_keys=True,indent=2)+'\n')
    archive=output/(f'{plan["question_id"]}-paired-frozen.tgz' if suppressed else f'{plan["question_id"]}-{variant.name}.tgz')
    with tarfile.open(archive,'w:gz') as tar:
        for file in (official,variant/'holdout.tsv',findings_file,
                     t,u,result/'manifest.json',result/'question-plan.json',variant/'evaluate.log',*reports):
            tar.add(file,arcname=str(file.relative_to(result)))
    with tarfile.open(archive,'r:gz') as tar:
        if not tar.getmembers():raise RuntimeError('empty results archive')
    downloads=Path.home()/'Downloads';downloads.mkdir(exist_ok=True)
    dst=downloads/archive.name;shutil.copy2(archive,dst)
    if r3a.audit.sha256(dst)!=r3a.audit.sha256(archive):raise RuntimeError('archive checksum mismatch')
    print('UPLOAD THIS FILE: '+str(dst))
    return 0

if __name__=='__main__':
    sys.exit(main())
