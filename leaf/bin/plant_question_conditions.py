#!/usr/bin/env python3
"""Resolve validated Plant question conditions into immutable, fail-closed execution inputs.

This is a planning/validation adapter, not an experiment launcher. No files are written.
"""
import argparse
import csv
import hashlib
import json
from pathlib import Path

import plant_question_spec as spec


class ConditionError(spec.QuestionError):
    pass


def resolve(question):
    """Return condition inputs for existing PlantExperimentConfig and seat-effect mechanisms."""
    validated = spec.validate(question)
    if validated['schema_version'] == 2:
        question = spec.as_v1(question)
    cards = {card['id']: card for card in validated['grove']}
    target = validated['target']['id']
    results = []
    for condition in question['conditions']:
        name, kind, scope = (condition[k] for k in ('name', 'kind', 'scope'))
        overrides = {}
        if kind == 'suppressed':
            overrides[target] = {'effect': 'RESEARCH_NO_EFFECT'}
        elif kind == 'effect_override':
            overrides[target] = {'effect': condition['effect']}
        elif kind == 'plant_override':
            source = spec.relative_file(condition['override_file'], 'override_file')
            with (spec.ROOT / source['path']).open(newline='', encoding='utf-8-sig') as f:
                rows = csv.DictReader(line for line in f if not line.lstrip().startswith('#'))
                for row in rows:
                    cid = row['card_id'].strip()
                    changes = {k: v.strip() for k, v in row.items() if k != 'card_id' and v and v.strip()}
                    if changes:
                        if cid not in cards:
                            raise ConditionError(f'{name}: override for {cid} outside the nine-card Grove')
                        overrides[cid] = changes
        if scope == 'target_seat':
            if any(cid != target or set(v) != {'effect'} for cid, v in overrides.items()):
                raise ConditionError(f'{name}: target_seat supports target effect overrides only; cost/type/scoring/availability require all_players')
        effective = {cid: {'type': card['type'], 'cost': card['cost'], 'available': True}
                     for cid, card in cards.items()}
        for cid, changes in overrides.items():
            if 'type' in changes:
                effective[cid]['type'] = changes['type'].capitalize()
            if 'cost' in changes:
                effective[cid]['cost'] = int(changes['cost'])
            if 'available' in changes:
                effective[cid]['available'] = changes['available'].lower() == 'true'
        slots = [(c['type'], c['cost']) for c in effective.values() if c['available']]
        if len(slots) != 9 or set(slots) != set(spec.SLOTS) or len(set(slots)) != 9:
            raise ConditionError(f'{name}: override breaks legal nine-slot Grove; supply compensating substitutions or keep type/cost/availability canonical')
        if scope == 'target_seat':
            global_overrides = {}
            seat_effects = {target: overrides[target]['effect']} if target in overrides else {}
        else:
            global_overrides = overrides
            seat_effects = {}
        # No implicit effect-ID mapping from specific card names. Exactly the declared enum is passed through.
        output = {'name': name, 'kind': kind, 'scope': scope,
                  'global_plant_overrides': global_overrides,
                  'target_role_effects': seat_effects,
                  'effective_grove': [{'id': cid, **effective[cid]} for cid in question['grove']],
                  'execution_status': 'RESOLVED_NOT_EXECUTED'}
        if kind == 'plant_override':
            output['override_file'] = spec.relative_file(condition['override_file'], 'override_file')
        output['fingerprint'] = hashlib.sha256(json.dumps(output, sort_keys=True, separators=(',', ':')).encode()).hexdigest()
        results.append(output)
    return {'question_id': validated['question_id'], 'conditions': results,
            'status': 'CONDITIONS_RESOLVED_NOT_EXECUTED'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('question_file', type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(resolve(json.loads(args.question_file.read_text())), indent=2, sort_keys=True))
    except (spec.QuestionError, OSError, ValueError) as exc:
        parser.error(str(exc))


if __name__ == '__main__':
    main()
