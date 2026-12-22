#!/usr/bin/env python3
"""Pilot adapted Buy search and fixed-specialist countersearch for a Plant question.

Only two-player canonical official/suppressed target-seat effects are supported.
Runs each phase as a separate direct-Java process; existing R3A source remains
responsible for scoring and game simulation. No balance verdict is generated.
"""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_pair as pair


def stages(plan, official_result):
    args = pair.paired_inputs(plan)
    cohort = official_result / plan['target']['id'] / 'context-00'
    specialist = cohort/'targeted'/'champion.weights'
    unrestricted = cohort/'unrestricted'/'champion.weights'
    if not specialist.is_file() or not unrestricted.is_file():
        raise ValueError('official champion weights missing; run paired frozen first')
    base_args = pair.frozen_command(plan, plan, specialist, unrestricted, Path('unused'), '0'*64)
    def command(phase, objective, folder, effect, audience, fixed=None, adapted_target=None, comparator=None):
        cmd = list(base_args)
        def setflag(key, val):
            prefix=f'--{key}='
            cmd[:] = [x for x in cmd if not x.startswith(prefix)]
            cmd.append(f'{prefix}{val}')
        setflag('phase',phase);setflag('objective',objective)
        setflag('output-dir',folder)
        setflag('effect-variant',effect);setflag('effect-audience',audience)
        # Fingerprint includes all material inputs, including the fixed opponent.
        identity={'plan':plan['fingerprint'],'ruleset':plan['ruleset_provenance']['fingerprint'],'phase':phase,'objective':objective,
                  'effect':effect,'audience':audience,'fixed':pair.r3a.audit.sha256(fixed) if fixed else None,
                  'targeted':pair.r3a.audit.sha256(adapted_target) if adapted_target else None,
                  'unrestricted':pair.r3a.audit.sha256(comparator) if comparator else None,
                  'source':pair.r3a.audit.sha256(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt')}
        setflag('fingerprint',pair.r3a.hashed(identity))
        cmd=[x for x in cmd if not x.startswith(('--targeted=','--unrestricted=','--fixed-opponent='))]
        if fixed:cmd.append(f'--fixed-opponent={fixed}')
        if adapted_target:cmd.append(f'--targeted={adapted_target}')
        if comparator:cmd.append(f'--unrestricted={comparator}')
        return cmd
    root=official_result/'question-stages'
    adapted=root/'adapted-suppressed-targeted'
    counter=root/'countersearch-official'
    adapted_eval=root/'adapted-suppressed-evaluation'
    counter_eval=root/'countersearch-heldout'
    return [
        ('adapted_training', adapted, command('train','targeted',adapted,'effect:RESEARCH_NO_EFFECT','targeted')),
        ('adapted_evaluation',adapted_eval,None),
        ('countersearch_training',counter,command('train','unrestricted',counter,'official','all',fixed=specialist)),
        ('countersearch_evaluation',counter_eval,None),
    ], command, specialist, unrestricted


def execute(question, run, no_build):
    plan=pair.launcher.make_plan(question)
    args=pair.paired_inputs(plan)
    output=ROOT/args[args.index('--output-root')+1]
    if not run:
        print(json.dumps({"question_id":plan["question_id"],"stages":["adapted_suppressed_targeted_training","adapted_suppressed_heldout_evaluation","fixed_specialist_countersearch_training","countersearch_heldout_crossplay"],"requires":"completed paired-frozen official discovery","scope":"two-player Buy-only; research pilot, no balance verdict"},indent=2))
        return 0
    result=pair.discover_result_dir(output, plan)
    tasks, build, specialist, unrestricted=stages(plan,result)
    # Build and execute commands in dependency order.  Training produces the
    # champion file whose content hash is part of the following evaluation's
    # fingerprint; assembling all commands beforehand hashes a nonexistent file.
    commands=[]
    if not no_build:
        subprocess.run(['./gradlew','writeSimulationRuntimeClasspath'],cwd=ROOT,check=True)
    for name,folder,cmd in tasks:
        if name=='adapted_evaluation':
            champion=tasks[0][1]/'champion.weights'
            if not champion.is_file():
                raise RuntimeError(f'{name}: missing adapted champion after training: {champion}')
            cmd=build('evaluate','targeted',folder,'effect:RESEARCH_NO_EFFECT','targeted',
                      adapted_target=champion,comparator=unrestricted)
        elif name=='countersearch_evaluation':
            challenger=tasks[2][1]/'champion.weights'
            if not challenger.is_file():
                raise RuntimeError(f'{name}: missing countersearch champion after training: {challenger}')
            cmd=build('evaluate','targeted',folder,'official','all',
                      adapted_target=specialist,comparator=challenger)
        folder.mkdir(parents=True,exist_ok=True)
        log=folder/'stage.log'
        # Each stage uses one direct-Java JVM; only successful stages are recorded.
        with log.open('a') as f:
            r=subprocess.run(cmd,cwd=ROOT,stdout=f,stderr=subprocess.STDOUT)
        if r.returncode:
            raise RuntimeError(f'{name} failed (exit {r.returncode}); inspect {log}')
        if 'training' in name:
            champion=folder/'champion.weights'
            if not champion.is_file():
                raise RuntimeError(f'{name}: no champion weights generated at {champion}')
        else:
            if not (folder/'holdout.tsv').is_file() or not (folder/'holdout.tsv.complete').is_file():
                raise RuntimeError(f'{name}: incomplete evaluation')
            fingerprint=next(x.split('=',1)[1] for x in cmd if x.startswith('--fingerprint='))
            target=Path(next(x.split('=',1)[1] for x in cmd if x.startswith('--targeted=')))
            opponent=Path(next(x.split('=',1)[1] for x in cmd if x.startswith('--unrestricted=')))
            if not pair.r3a.holdout_valid(folder,fingerprint,target,opponent,
                                         plan['units'][0]['budget']['holdout_games'],
                                         pair.held_out(plan)):
                raise RuntimeError(f'{name}: invalid checkpoint')
        commands.append((name,folder,cmd))
    manifest={'question_id':plan['question_id'],'plan_fingerprint':plan['fingerprint'],
              'ruleset_provenance':plan['ruleset_provenance'],
              'scope':'BUY_POLICY_ONLY','status':'EXPLORATORY_NO_BALANCE_VERDICT',
              'stages':[x[0] for x in commands],
              'source_hash':pair.r3a.audit.sha256(ROOT/'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/card/R3APlantScreenMain.kt')}
    (result/'adapted-countersearch-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
    archive=output/f'{plan["question_id"]}-adapted-countersearch.tgz'
    with tarfile.open(archive,'w:gz') as tar:
        tar.add(result/'adapted-countersearch-manifest.json',arcname='manifest.json')
        for name,folder,_ in commands:
            tar.add(folder,arcname=f'stages/{name}')
    with tarfile.open(archive,'r:gz') as tar:
        if not tar.getmembers():raise RuntimeError('empty archive')
    downloads=Path.home()/'Downloads';downloads.mkdir(exist_ok=True)
    dest=downloads/archive.name;shutil.copy2(archive,dest)
    if pair.r3a.audit.sha256(dest)!=pair.r3a.audit.sha256(archive):raise RuntimeError('archive checksum mismatch')
    print('UPLOAD THIS FILE: '+str(dest))
    return 0

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('question_file',type=Path)
    g=p.add_mutually_exclusive_group(required=True)
    g.add_argument('--plan',action='store_true');g.add_argument('--run',action='store_true')
    p.add_argument('--no-build',action='store_true')
    o=p.parse_args()
    try:sys.exit(execute(o.question_file,o.run,o.no_build))
    except (ValueError,RuntimeError,subprocess.CalledProcessError) as e:p.error(str(e))
