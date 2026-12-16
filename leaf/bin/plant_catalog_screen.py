#!/usr/bin/env python3
"""Resumable 36-Plant exploratory screening coordinator and evidence index.

Uses existing question specifications and paired-frozen adapter unchanged.
No research verdicts: missing/weakly exercised data are explicitly reported.
"""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import time

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT/'bin'))
import plant_question_spec as spec
import plant_question_pair as pair

DEFAULT_TEMPLATE = ROOT/'doc/research/experiments/card-balance/questions/root-four-more-v38.json'
DEFAULT_OUT = ROOT/'output/experiments/plant-catalog-screen'


def slug(text):
    import re
    return re.sub('-+', '-', re.sub('[^a-z0-9]+', '-', text.lower())).strip('-')


def questions(template):
    base=json.loads(Path(template).read_text())
    rules=base.get('rules',{})
    if rules.get('battle_structure') != 'THREE_ENGAGEMENTS' or rules.get('round_pattern') != [3,2,2]:
        raise ValueError('36-Plant current catalog screen requires THREE_ENGAGEMENTS and 3/2/2; legacy templates are prohibited')
    catalog=spec.catalog()
    _, slots=pair.r3a.read_catalog()
    result=[]
    for cid,card in sorted(catalog.items(),key=lambda kv:(kv[1]['type'],kv[1]['cost'],kv[1]['title'])):
        q=json.loads(json.dumps(base))
        q['question_id']=slug(card['title'])+'-effect-screen'
        q['question']=f'Does {card["title"]} have a useful or possibly dominant effect?'
        q['hypothesis']='Exploratory official/suppressed effect comparison; no definitive balance verdict.'
        q['target']={'id':cid,'title':card['title'],'fingerprint':spec.fingerprint(card)}
        q['grove']=pair.r3a.choose_grove(cid,0,slots,q['seeds']['market'])
        q['player_counts']=[2]  # execution support is intentionally two-player only
        spec.validate(q)
        pair.paired_inputs(pair.launcher.make_plan_data(q) if hasattr(pair.launcher,'make_plan_data') else plan_from_question(q))
        result.append(q)
    assert len(result)==36 and len({q['question_id'] for q in result})==36
    return result


def plan_from_question(q):
    # The existing planner expects a path; temporary files are deliberately not
    # created during --plan. Mirror its validated contract through a temp dir.
    import tempfile
    with tempfile.TemporaryDirectory() as d:
        p=Path(d)/'question.json';p.write_text(json.dumps(q))
        return pair.launcher.make_plan(p)


def materialize(qs, folder):
    folder.mkdir(parents=True,exist_ok=True)
    paths=[]
    for q in qs:
        path=folder/(q['question_id']+'.json')
        content=json.dumps(q,indent=2,sort_keys=True)+'\n'
        if path.exists() and path.read_text()!=content:
            raise RuntimeError(f'question changed; refusing to overwrite existing research definition: {path}')
        if not path.exists():path.write_text(content)
        paths.append(path)
    return paths


def find_result(q):
    plan = plan_from_question(q)
    args = pair.paired_inputs(plan)
    root = ROOT / args[args.index('--output-root') + 1]
    try:
        folder = pair.discover_result_dir(root, plan)
    except RuntimeError:
        return None
    if not (folder/'paired-findings.json').is_file():return None
    return folder


def inspect(q):
    entry={'card':q['target']['title'],'card_id':q['target']['id'],'question_id':q['question_id'],
           'scope':'two-player Buy-only, Human companion', 'assessment':'Investigate — exploratory screen only',
           'status':'NOT_RUN','sample_count':None,'actual_resolutions':None,'suppressed_resolutions':None,
           'win_delta_pp':None,'vp_delta':None,'flags':[]}
    folder=find_result(q)
    if folder is None:
        entry['flags'].append('No complete paired-frozen evidence')
        return entry
    try:
        data=json.loads((folder/'paired-findings.json').read_text())
        official=pair.evidence_rows(folder/q['target']['id']/'context-00'/'holdout'/'holdout.tsv')
        suppressed=pair.evidence_rows(folder/'paired-suppressed'/'holdout.tsv')
        check=pair.check_isolation(official,suppressed)
        if data['untreated_control']!='PASS' or data['suppressed_output']!='PASS' or check['status']!='EXPLORATORY_ONLY_NO_BALANCE_VERDICT':
            raise ValueError('isolation report failed')
        target=[r for r in official if r['matchup']=='targeted_vs_unrestricted' and r['role']=='targeted']
        target_s=[r for r in suppressed if r['matchup']=='targeted_vs_unrestricted' and r['role']=='targeted']
        if not target:raise ValueError('no targeted rows')
        actual=sum(float(r['output_resolutions']) for r in target)
        suppressed_count=sum(float(r['output_resolutions']) for r in target_s)
        metrics=check['matched_targeted_vs_unrestricted']
        entry.update(status='EXPLORATORY_COMPLETE',sample_count=len(target),actual_resolutions=actual,
                     suppressed_resolutions=suppressed_count,
                     win_delta_pp=100*metrics['win_share']['paired_mean_delta'],
                     vp_delta=metrics['final_vp']['paired_mean_delta'])
        if actual==0:entry['flags'].append('Effect was not exercised: cannot judge effect utility')
        if suppressed_count!=0:entry['flags'].append('Suppressed-effect attribution not zero')
        if len(target)<100:entry['flags'].append('Small held-out sample: provisional signal only')
        entry['flags'].append('No adapted-policy/countersearch evidence merged into this first-pass index')
    except (OSError,ValueError,KeyError,ZeroDivisionError) as e:
        entry['status']='EVIDENCE_INVALID';entry['flags'].append(str(e))
    return entry


def write_report(qs, out):
    out.mkdir(parents=True,exist_ok=True)
    rows=[inspect(q) for q in qs]
    report={'schema':'plant-catalog-screen-v1','catalog_count':len(qs),
            'completed':sum(r['status']=='EXPLORATORY_COMPLETE' for r in rows),
            'invalid':sum(r['status']=='EVIDENCE_INVALID' for r in rows),
            'interpretation':'Exploratory Buy-only screening; no card is certified balanced or weak/dominant.',
            'cards':rows}
    (out/'summary.json').write_text(json.dumps(report,indent=2)+'\n')
    keys=('card','card_id','question_id','status','sample_count','actual_resolutions',
          'suppressed_resolutions','win_delta_pp','vp_delta','scope','assessment','flags')
    with (out/'index.csv').open('w',newline='') as f:
        w=csv.DictWriter(f,fieldnames=keys);w.writeheader()
        for r in rows:w.writerow({**r,'flags':' | '.join(r['flags'])})
    lines=['# Plant catalog — exploratory effect screen','',
           f'Completed: **{report["completed"]} / {len(qs)}**; invalid: **{report["invalid"]}**.','',
           '**No balance verdicts are issued.** This is a two-player, Buy-only exploratory screen.','',
           '| Plant | Status | Effect resolutions | Δ win pp (suppressed − official) |',
           '|---|---|---:|---:|']
    for r in rows:
        n='—' if r['actual_resolutions'] is None else f'{r["actual_resolutions"]:g}'
        delta='—' if r['win_delta_pp'] is None else f'{r["win_delta_pp"]:+.1f}'
        lines.append(f'| {r["card"]} | {r["status"]} | {n} | {delta} |')
    lines+=['','## Interpretation','',
            'A positive delta means suppression improved the tested frozen policy, **not** that the card effect is harmful.\n',
            'Even substantial apparent changes require adapted policies, competent effect use, countersearch and independent held-out confirmation.\n',
            'Cards with missing/invalid evidence or zero effect resolutions remain Investigate.\n']
    (out/'README.md').write_text('\n'.join(lines)+'\n')
    return report


def package(out, qs):
    archive=out/'plant-catalog-screen-evidence.tgz'
    with tarfile.open(archive,'w:gz') as tf:
        for name in ('summary.json','index.csv','README.md'):
            tf.add(out/name,arcname=name)
        for p in sorted((out/'questions').glob('*.json')):tf.add(p,arcname='questions/'+p.name)
        for q in qs:
            result=find_result(q)
            if result is not None:
                for name in ('paired-findings.json','question-plan.json'):
                    p=result/name
                    if p.is_file():tf.add(p,arcname=f'cards/{q["question_id"]}/{name}')
    with tarfile.open(archive,'r:gz') as tf:
        if len(tf.getmembers())<3:raise RuntimeError('archive lacks report')
    dest=Path.home()/'Downloads';dest.mkdir(parents=True,exist_ok=True)
    copied=dest/archive.name;shutil.copy2(archive,copied)
    if hashlib.sha256(copied.read_bytes()).digest()!=hashlib.sha256(archive.read_bytes()).digest():
        raise RuntimeError('copied archive checksum mismatch')
    print('UPLOAD THIS FILE: '+str(copied),flush=True)


def main(argv=None):
    p=argparse.ArgumentParser(description=__doc__)
    mode=p.add_mutually_exclusive_group(required=True)
    mode.add_argument('--plan',action='store_true');mode.add_argument('--run',action='store_true');mode.add_argument('--report',action='store_true')
    p.add_argument('--template',type=Path,default=DEFAULT_TEMPLATE)
    p.add_argument('--output',type=Path,default=DEFAULT_OUT)
    p.add_argument('--limit',type=int,default=36,help='Pilot first N cards; default entire 36-card catalog')
    p.add_argument('--no-build',action='store_true')
    opts=p.parse_args(argv)
    if not 1<=opts.limit<=36:p.error('--limit must be 1..36')
    try:
        all_questions=questions(opts.template)
        qs=all_questions[:opts.limit]
        if opts.plan:
            print(json.dumps({'schema':'plant-catalog-screen-v1','total_catalog':36,'selected':len(qs),
                 'questions':[{'id':q['question_id'],'card':q['target']['title'],'grove':q['grove']} for q in qs],
                 'scope':'two-player paired frozen; no automatic balance verdict'},indent=2))
            return 0
        files=materialize(qs,opts.output/'questions')
        if opts.run:
            # Compile once, never per card. Existing paired runner owns stage-level checkpoints.
            if not opts.no_build:
                subprocess.run(['./gradlew','writeSimulationRuntimeClasspath'],cwd=ROOT,check=True)
            start=time.monotonic()
            for i,(q,file) in enumerate(zip(qs,files),1):
                info=inspect(q)
                if info['status']=='EXPLORATORY_COMPLETE':
                    print(f'[{i}/{len(qs)}] {info["card"]}: verified checkpoint; skip',flush=True)
                    continue
                print(f'[{i}/{len(qs)}] {q["target"]["title"]}: paired screen (elapsed {time.monotonic()-start:.0f}s)',flush=True)
                logdir=opts.output/'logs';logdir.mkdir(exist_ok=True)
                with (logdir/(q['question_id']+'.log')).open('a') as log:
                    r=subprocess.run([sys.executable,str(ROOT/'bin/plant_question_pair.py'),str(file),'--run','--no-build'],
                                     cwd=ROOT,stdout=log,stderr=subprocess.STDOUT)
                if r.returncode:
                    write_report(qs,opts.output)
                    raise RuntimeError(f'FAILED {q["question_id"]}: log {logdir/(q["question_id"]+".log")} (exit {r.returncode})')
                if inspect(q)['status']!='EXPLORATORY_COMPLETE':
                    write_report(qs,opts.output)
                    raise RuntimeError('stage finished but did not produce verified paired evidence: '+q['question_id'])
                write_report(qs,opts.output)
        report=write_report(qs,opts.output)
        print(f'REPORT: {opts.output/"README.md"} ({report["completed"]}/{len(qs)} complete, {report["invalid"]} invalid)',flush=True)
        package(opts.output,qs)
        return 0
    except (ValueError,RuntimeError,OSError,subprocess.CalledProcessError) as e:
        p.error(str(e))

if __name__=='__main__':sys.exit(main())
