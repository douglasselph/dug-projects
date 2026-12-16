#!/usr/bin/env python3
"""Merge resumable D9 chunk outputs without averaging percentage columns."""
import csv
from pathlib import Path
import sys
from collections import defaultdict

root = Path(sys.argv[1])
chunks = sorted(p for p in (root/'chunks').iterdir() if (p/'.complete').is_file())
if not chunks:
    raise SystemExit('No completed chunks')
out = root/'combined'
out.mkdir(exist_ok=True)

def read(name):
    for chunk in chunks:
        with (chunk/'diagnostics'/name).open(newline='') as f:
            yield from csv.DictReader(f, delimiter='\t')

def write(name, columns, rows):
    with (out/name).open('w', newline='') as f:
        w=csv.DictWriter(f,fieldnames=columns,delimiter='\t',lineterminator='\n')
        w.writeheader(); w.writerows(rows)

def percent(a,b):
    return f'{100*a/b:.2f}' if b else ''

# Reconstruct denominators and percentages from summed counts, never means of percentages.
name='overall-disagreement.tsv'
keys=['players','round','buy_position']
counts=['decisions','same_item','different_item','expert_buys_baseline_done','baseline_buys_expert_done','both_done','disagreements']
groups=defaultdict(lambda:defaultdict(int))
for r in read(name):
    dest=groups[tuple(r[k] for k in keys)]
    for k in counts: dest[k]+=int(r[k])
rows=[]
for k,v in sorted(groups.items()):
    rows.append(dict(zip(keys,k)) | dict(v) | {'disagreement_pct':percent(v['disagreements'],v['decisions'])})
write(name,keys+counts+['disagreement_pct'],rows)

name='card-disagreement.tsv'
keys=['players','card_name','current_ids']
counts=['decisions','both','baseline_only','expert_only','neither','baseline_recommendations','expert_recommendations','either_recommends']
groups=defaultdict(lambda:defaultdict(int))
for r in read(name):
    dest=groups[tuple(r[k] for k in keys)]
    for k in counts:dest[k]+=int(r[k])
rows=[]
for k,v in sorted(groups.items()):
    rows.append(dict(zip(keys,k)) | dict(v) | {
      'disagreement_when_either_pct':percent(v['baseline_only']+v['expert_only'],v['either_recommends']),
      'expert_rejection_given_baseline_pct':percent(v['baseline_only'],v['baseline_recommendations']),
      'expert_only_given_expert_pct':percent(v['expert_only'],v['expert_recommendations'])})
write(name,keys+counts+['disagreement_when_either_pct','expert_rejection_given_baseline_pct','expert_only_given_expert_pct'],rows)

name='purchase-substitutions.tsv'
keys=['players','baseline_choice','expert_choice']
groups=defaultdict(int)
for r in read(name):groups[tuple(r[k] for k in keys)]+=int(r['decisions'])
den=defaultdict(int)
for k,v in groups.items():den[k[0]]+=v
rows=[]
for k,v in sorted(groups.items()):rows.append(dict(zip(keys,k))|{'decisions':v,'of_all_disagreements_pct':percent(v,den[k[0]])})
write(name,keys+['decisions','of_all_disagreements_pct'],rows)

# Raw per-player and asset rows remain joinable by prefixed chunk IDs.
for name in ['development-players.tsv','development-plants.tsv','development-dice.tsv']:
    rows=[]
    for chunk in chunks:
        with (chunk/'diagnostics'/name).open(newline='') as f:
            for r in csv.DictReader(f,delimiter='\t'):
                r['game_id']=chunk.name+'-'+r['game_id']
                rows.append(r)
    if rows:write(name,list(rows[0]),rows)
print(f'Merged {len(chunks)} chunks into {out}')
