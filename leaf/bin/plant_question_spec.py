#!/usr/bin/env python3
"""A declarative, fail-closed Plant research question validator (no game execution).

Schemas v1 and v2 are defined in doc/research/experiments/card-balance/PLANT_QUESTION_SPECIFICATION.md.
v2 (Playground PG-08) adds named roster players, required controls and an exact Grove; v1 is unchanged.
"""
import argparse
import csv
import hashlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'bin'))
import plant_question_roster as rosters
import r0_audit_inputs as audit
from lib import research_ruleset_provenance as ruleset_provenance

EFFECT_SOURCE = ROOT / 'src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffect.kt'
RULES = {'THREE_ENGAGEMENTS', 'LEGACY_WHOLE_BATTLE'}
STAGES = {'targeted_discovery', 'unrestricted_discovery', 'frozen_comparison',
          'adapted_comparison', 'heldout_evaluation', 'countersearch'}
SCOPES = {'all_players', 'target_seat'}
CONDITION_KINDS = {'official', 'suppressed', 'effect_override', 'plant_override'}
SLOTS = tuple(audit.SLOTS)
SUPPRESSION = 'RESEARCH_NO_EFFECT'
POSITIVE_CONTROLS = ('RESEARCH_GAIN_TWENTY_VP', 'RESEARCH_RAISE_DIE_PLUS_20', 'RESEARCH_DRAW_FOUR_DICE')
HOLDOUT_OFFSET = 1_000_000  # R3APlantScreenMain.HOLDOUT_OFFSET

class QuestionError(ValueError):
    pass


def need(test, message):
    if not test:
        raise QuestionError(message)


def fields(obj, required, optional, where):
    need(isinstance(obj, dict), f'{where} must be an object')
    missing = set(required) - set(obj)
    extra = set(obj) - set(required) - set(optional)
    need(not missing, f'{where} missing: {", ".join(sorted(missing))}')
    need(not extra, f'{where} unknown keys: {", ".join(sorted(extra))}')


def nonempty(value, where):
    need(isinstance(value, str) and bool(value.strip()), f'{where} must be nonempty text')
    return value.strip()


def integer(value, where, minimum=0):
    need(type(value) is int and value >= minimum, f'{where} must be integer >= {minimum}')
    return value


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def catalog():
    cards, slots = {}, {}
    for rel in audit.DATA_FILES[:2]:
        with (ROOT / rel).open(newline='', encoding='utf-8-sig') as handle:
            for item in csv.DictReader(handle):
                cid = item['name'].removeprefix('z')
                entry = {'id': cid, 'title': item['title'], 'type': item['type'],
                         'cost': int(item['cost']), 'effect_text': item['effect'],
                         'quantity': int(item['quantity'])}
                need(cid not in cards, f'duplicate canonical card ID {cid}')
                cards[cid] = entry
                slots.setdefault((entry['type'], entry['cost']), []).append(cid)
    need(len(cards) == 36 and set(slots) == set(SLOTS) and
         all(len(items) == 4 for items in slots.values()), 'canonical 36-card/9-slot catalog mismatch')
    return cards


def fingerprint(card):
    blob = json.dumps(card, sort_keys=True, ensure_ascii=False, separators=(',', ':'))
    return hashlib.sha256(blob.encode('utf-8')).hexdigest()


def relative_file(value, where):
    name = nonempty(value, where)
    path = (ROOT / name).resolve()
    need(path.is_relative_to(ROOT.resolve()), f'{where} must remain within repository')
    need(path.is_file(), f'{where} does not exist: {name}')
    return {'path': str(path.relative_to(ROOT)), 'sha256': sha(path)}


def validate_override_file(name, cards, where):
    source = relative_file(name, where)
    with (ROOT / source['path']).open(newline='', encoding='utf-8-sig') as handle:
        rows = list(csv.DictReader(line for line in handle if not line.lstrip().startswith('#')))
    allowed = {'card_id', 'type', 'cost', 'available', 'scoring', 'effect'}
    with (ROOT / source['path']).open(encoding='utf-8-sig') as handle:
        header = next(csv.reader(handle), [])
    need(set(header) == allowed and len(header) == len(allowed),
         f'{where}: override CSV must have exact {sorted(allowed)} columns')
    need(bool(rows), f'{where}: override CSV is empty')
    seen = set()
    for row in rows:
        cid = row['card_id'].strip()
        need(cid in cards, f'{where}: unknown Plant override ID {cid}')
        need(cid not in seen, f'{where}: duplicate override ID {cid}')
        seen.add(cid)
        if row['type'].strip():
            need(row['type'].strip() in ('Root','Vine','Flower'), f'{where}: unknown Plant type')
        if row['cost'].strip():
            need(row['cost'].strip().isdigit() and int(row['cost']) > 0, f'{where}: invalid cost')
        if row['available'].strip():
            need(row['available'].strip().lower() in ('true','false'), f'{where}: invalid available')
        if row['effect'].strip():
            valid = set(re.findall(r'^\s*([A-Z][A-Z0-9_]+)\s*[,;]', EFFECT_SOURCE.read_text(), re.M))
            need(row['effect'].strip() in valid - {'UNKNOWN'}, f'{where}: unknown executable GameEffect')
        if row['scoring'].strip():
            need(bool(re.fullmatch(r'(FIXED:[0-9]+|PER_GRAFTED_VINE|PER_GRAFTED_FLOWER|PER_BUTTERFLY|PER_OWNED_D4)', row['scoring'].strip())),
                 f'{where}: unknown scoring rule')
    return source


def validate(question):
    """Resolve a question of either schema."""
    if isinstance(question, dict) and question.get('schema_version') == 2:
        return validate_v2(question)
    return validate_v1(question)


def as_v1(question):
    """The v1 question a v2 one extends: same card, Grove, rules, conditions, stages and budgets."""
    seeds, policies = question['seeds'], question['policies']
    return {**question, 'schema_version': 1,
            'policies': {'search_family': policies['search_family'], 'companion': 'human_baseline',
                         'frozen_weights': [], 'seat_rotation': policies['seat_rotation']},
            'seeds': {'market': 0, 'mechanical': seeds['mechanical'], 'strategy': seeds['strategy'],
                      'holdout': seeds['evolution']}}


def validate_v2(question):
    """v1's checks, plus named roles, a negative and a positive control, and stated game seeds."""
    need('policies' in question and 'seeds' in question, 'question missing: policies or seeds')
    policies = question['policies']
    fields(policies, ('search_family', 'roster', 'companion', 'held_out', 'seat_rotation'), (), 'policies')
    need(policies['search_family'] == 'buy', 'schema v2 supports Buy discovery only')
    need(policies['seat_rotation'] == 'all', 'schema v2 rotates seats (seat_rotation: all)')
    fields(question['seeds'], ('mechanical', 'strategy', 'evolution'), (), 'seeds')
    result = validate_v1(as_v1(question))
    need(question['player_counts'] == [2], 'schema v2 supports two players only')
    need(question['rules']['battle_structure'] == 'THREE_ENGAGEMENTS',
         'schema v2 plays the current Three Engagements rules only')
    need(question['budgets']['population'] >= 3 and question['budgets']['elites'] < question['budgets']['population'],
         'population must be at least 3 and larger than elites')
    cards = catalog()
    need([(cards[c]['type'], cards[c]['cost']) for c in question['grove']] == [tuple(s) for s in SLOTS],
         'grove must list its Plants in slot order: Root 5/7/9, Vine 7/9/11, Flower 11/14/17')
    controls = control_conditions(question)
    try:
        edition = ruleset_provenance.research_identity(ROOT)[0]
        roster = rosters.resolve(policies['roster'], policies['companion'], policies['held_out'], edition)
    except ValueError as exc:
        raise QuestionError(str(exc)) from exc
    return {**result, 'schema_version': 2, 'policies': policies, 'seeds': question['seeds'],
            'roster': roster, 'controls': controls,
            'game_seeds': game_seeds(question, len(roster['held_out']))}


def control_conditions(question):
    """The declared controls by effect; a question without both kinds cannot tell 'no effect' from 'not measured'."""
    declared = {}
    for c in question['conditions']:
        if c['kind'] == 'official':
            need(c['scope'] == 'all_players' and c['name'] == 'official',
                 f'{c["name"]}: the official condition is named official and plays for all_players')
            continue
        effect = SUPPRESSION if c['kind'] == 'suppressed' else c.get('effect')
        need(c['kind'] in ('suppressed', 'effect_override') and c['scope'] == 'target_seat' and
             effect in (SUPPRESSION, *POSITIVE_CONTROLS),
             f'{c["name"]}: schema v2 runs suppressed and {", ".join(POSITIVE_CONTROLS)} on the target_seat only')
        need(effect not in declared, f'{c["name"]}: {effect} is declared twice')
        need(c['kind'] != 'suppressed' or c['name'] == 'suppressed', f'{c["name"]}: name the suppressed condition suppressed')
        declared[effect] = c['name']
    need(SUPPRESSION in declared, 'missing negative control: declare a suppressed target_seat condition')
    need(any(e in declared for e in POSITIVE_CONTROLS),
         'missing positive control: declare a target_seat effect_override of ' + ' or '.join(POSITIVE_CONTROLS))
    return declared


def cohort_offset(target, grove):
    """r3a_plant_screen's seed offset for one card and Grove."""
    return int(hashlib.sha256(f'{target}:{",".join(grove)}'.encode()).hexdigest()[:9], 16)


def game_seeds(question, held_out):
    """First and last seed of each stream, as the runner derives them."""
    offset = cohort_offset(question['target']['id'], question['grove'])
    train, held = question['budgets']['train_games'], question['budgets']['holdout_games'] * (3 + 2 * held_out)
    need(train <= HOLDOUT_OFFSET, f'train_games above {HOLDOUT_OFFSET} would reach the held-out seeds')
    result = {}
    for stream in ('mechanical', 'strategy'):
        start = question['seeds'][stream] + offset
        result[stream] = {'training': [start, start + train - 1],
                          'held_out': [start + HOLDOUT_OFFSET, start + HOLDOUT_OFFSET + held - 1]}
    first, second = (range(r['training'][0], r['held_out'][1] + 1) for r in result.values())
    need(first.stop <= second.start or second.stop <= first.start,
         'mechanical and strategy seeds overlap; keep the two streams more than '
         f'{HOLDOUT_OFFSET + held} apart')
    return result


def validate_v1(question):
    fields(question, ('schema_version', 'question_id', 'question', 'hypothesis', 'target',
                      'grove', 'player_counts', 'rules', 'conditions', 'stages',
                      'policies', 'seeds', 'budgets', 'thresholds'), (), 'question')
    need(question['schema_version'] == 1, 'unsupported schema_version (expected 1 or 2)')
    qid = nonempty(question['question_id'], 'question_id')
    need(bool(re.fullmatch(r'[a-z][a-z0-9-]{2,79}', qid)), 'question_id requires lowercase slug')
    nonempty(question['question'], 'question')
    nonempty(question['hypothesis'], 'hypothesis')
    cards = catalog()
    fields(question['target'], ('id', 'title', 'fingerprint'), (), 'target')
    target = question['target']['id']
    need(target in cards, f'unknown/stale target card ID: {target}')
    need(question['target']['title'] == cards[target]['title'], 'target title does not match canonical data')
    need(question['target']['fingerprint'] == fingerprint(cards[target]),
         f'target fingerprint stale for {target}; expected {fingerprint(cards[target])}')
    grove = question['grove']
    need(isinstance(grove, list) and len(grove) == 9, 'grove must contain exactly nine Plant IDs')
    need(all(isinstance(item, str) for item in grove), 'grove entries must be Plant IDs')
    need(len(set(grove)) == 9, 'duplicate Grove Plant ID')
    need(all(item in cards for item in grove), 'unknown Grove Plant ID')
    need({(cards[c]['type'], cards[c]['cost']) for c in grove} == set(SLOTS),
         'Grove must include exactly one card per legal type/cost slot')
    need(target in grove, 'target Plant is absent from Grove')
    counts = question['player_counts']
    need(isinstance(counts, list) and bool(counts) and
         all(type(n) is int and n in (2, 3, 4) for n in counts) and
         len(set(counts)) == len(counts), 'player_counts must be distinct values from 2,3,4')
    rules = question['rules']
    fields(rules, ('round_pattern', 'battle_structure', 'plant_data', 'round_data', 'wisp_data'), (), 'rules')
    need(rules['round_pattern'] == [3, 2, 2], 'round_pattern must be current 3/2/2')
    need(rules['battle_structure'] in RULES, 'unknown battle_structure')
    source_files = {k: relative_file(rules[k], f'rules.{k}') for k in ('plant_data','round_data','wisp_data')}
    # Current v1 only supports the canonical source-layer paths; overrides will be composed in A1.3.
    need(source_files['plant_data']['path'] == 'data/research/resync/resync-current.csv',
         'plant_data must be current research layer in schema v1')
    need(source_files['round_data']['path'] == 'data/research/resync/round-resync-current.csv',
         'round_data must be current research layer in schema v1')
    need(source_files['wisp_data']['path'] == 'data/Wisp_Cards.csv',
         'wisp_data must be canonical Wisp file in schema v1')
    text = EFFECT_SOURCE.read_text()
    effects = set(re.findall(r'^\s*([A-Z][A-Z0-9_]+)\s*[,;]', text, re.M))
    conditions = question['conditions']
    need(isinstance(conditions, list) and len(conditions) >= 2, 'at least two conditions required')
    names = []
    for idx, c in enumerate(conditions):
        place = f'conditions[{idx}]'
        fields(c, ('name','kind','scope'), ('effect', 'override_file'), place)
        name = nonempty(c['name'], place + '.name')
        need(bool(re.fullmatch('[a-z][a-z0-9_-]*', name)), place + '.name must be slug')
        names.append(name)
        need(c['kind'] in CONDITION_KINDS, place + ': unknown condition kind')
        need(c['scope'] in SCOPES, place + ': unknown scope')
        if c['kind'] == 'effect_override':
            need(c.get('effect') in effects and c.get('effect') != 'UNKNOWN', place + ': unknown executable GameEffect')
            need('override_file' not in c, place + ': effect_override cannot use override_file')
        elif c['kind'] == 'plant_override':
            need('override_file' in c, place + ': missing override_file')
            validate_override_file(c['override_file'], cards, place + '.override_file')
            need('effect' not in c, place + ': unexpected effect')
        else:
            need('effect' not in c and 'override_file' not in c, place + ': unexpected override fields')
    need(len(set(names)) == len(names), 'duplicate condition name')
    need(any(c['kind'] == 'official' for c in conditions), 'official condition required')
    fields(question['policies'], ('search_family', 'companion', 'frozen_weights', 'seat_rotation'), (), 'policies')
    stages = question['stages']
    need(isinstance(stages, list) and bool(stages) and len(set(stages)) == len(stages) and
         all(s in STAGES for s in stages), 'stages contain duplicate/unknown stage')
    need('heldout_evaluation' in stages, 'heldout_evaluation stage required')
    if 'frozen_comparison' in stages:
        need('targeted_discovery' in stages or 'unrestricted_discovery' in stages or
             bool(question['policies'].get('frozen_weights')),
             'frozen_comparison requires discovery or frozen_weights')
    if 'countersearch' in stages:
        need('targeted_discovery' in stages, 'countersearch requires targeted_discovery')
    policies = question['policies']
    fields(policies, ('search_family', 'companion', 'frozen_weights', 'seat_rotation'), (), 'policies')
    need(policies['search_family'] == 'buy', 'schema v1 supports Buy discovery only')
    need(policies['companion'] == 'human_baseline', 'schema v1 companion must be human_baseline')
    need(policies['seat_rotation'] in ('all', 'none'), 'unknown seat_rotation')
    need(isinstance(policies['frozen_weights'], list), 'frozen_weights must be list')
    policy_inputs = [relative_file(f, 'frozen_weights') for f in policies['frozen_weights']]
    seeds = question['seeds']
    fields(seeds, ('market', 'mechanical', 'strategy', 'holdout'), (), 'seeds')
    for key, value in seeds.items(): integer(value, f'seeds.{key}')
    need(seeds['holdout'] not in (seeds['mechanical'], seeds['strategy']),
         'holdout seed must differ from mechanical and strategy seed')
    budgets = question['budgets']
    fields(budgets, ('generations', 'population', 'elites', 'train_games', 'holdout_games'), (), 'budgets')
    for key, value in budgets.items(): integer(value, f'budgets.{key}', 1)
    need(budgets['elites'] <= budgets['population'], 'elites exceeds population')
    thresholds = question['thresholds']
    fields(thresholds, ('attention_pp', 'serious_pp'), (), 'thresholds')
    for key, value in thresholds.items():
        need(type(value) in (int, float) and 0 < value <= 100, f'{key} must be percentage points in (0,100]')
    need(thresholds['serious_pp'] > thresholds['attention_pp'], 'serious threshold must exceed attention')
    return {'schema_version': 1, 'question_id': qid, 'question': question['question'],
            'hypothesis': question['hypothesis'], 'target': {**cards[target], 'fingerprint': fingerprint(cards[target])},
            'grove': [{**cards[c], 'fingerprint': fingerprint(cards[c])} for c in grove],
            'player_counts': counts, 'rules': {**rules, 'input_files': source_files,
             'canonical_files': {p: sha(ROOT / p) for p in audit.DATA_FILES[:2]}},
            'conditions': conditions, 'stages': stages,
            'policies': {**policies, 'resolved_weights': policy_inputs}, 'seeds': seeds,
            'budgets': budgets, 'thresholds': thresholds,
            'effect_enum_sha256': sha(EFFECT_SOURCE),
            'status': 'VALIDATED_INPUT_ONLY_NOT_EXECUTED'}


def load(path):
    try:
        return validate(json.loads(path.read_text(encoding='utf-8')))
    except (OSError, json.JSONDecodeError) as exc:
        raise QuestionError(str(exc)) from exc


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('question_file', type=Path)
    parser.add_argument('--output', help='optional resolved JSON manifest path')
    args = parser.parse_args(argv)
    try:
        resolved = load(args.question_file)
        rendered = json.dumps(resolved, indent=2, sort_keys=True, ensure_ascii=False) + '\n'
        if args.output:
            Path(args.output).write_text(rendered, encoding='utf-8')
        print(rendered, end='')
    except QuestionError as exc:
        parser.exit(2, f'Plant question validation FAILED: {exc}\n')


if __name__ == '__main__':
    main()
