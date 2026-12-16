#!/usr/bin/env python3
"""Deterministic, read-only inventory of authoritative card catalogs.

This audits raw CSV structure and identity, not GameEffectConverter support.
Unimplemented effect mechanics are verified separately.
"""
import argparse
import csv
import hashlib
import json
import re
import subprocess
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOGS = (
    'data/Cultivation_Cards - Root.csv',
    'data/Cultivation_Cards - VF.csv',
    'data/Wisp_Cards.csv',
    'data/Round_Cards.csv',
)
OBSOLETE_ROUND = 'data/Turn_Cards.csv'
ROUND_LOADER = 'src/main/kotlin/dugsolutions/leaf/v35/common/CardDataFiles.kt'
SLOTS = tuple((kind, cost) for kind, costs in
              (('Root', (5, 7, 9)), ('Vine', (7, 9, 11)),
               ('Flower', (11, 14, 17))) for cost in costs)
REQUIRED = {
    CATALOGS[0]: ('quantity', 'name', 'title', 'type', 'cost', 'vp_icon', 'effect'),
    CATALOGS[1]: ('quantity', 'name', 'title', 'type', 'cost', 'vp_icon', 'effect'),
    CATALOGS[2]: ('quantity', 'name', 'title', 'count', 'effect', 'vp_icon'),
    CATALOGS[3]: ('quantity', 'name', 'title', 'effect_1_title', 'effect_1_text',
                  'effect_2_title', 'effect_2_text'),
}


def check(ok, detail):
    if not ok:
        raise ValueError(f'Authoritative card catalog audit: {detail}')


def sha256(raw):
    return hashlib.sha256(raw).hexdigest()


def json_fingerprint(value):
    return sha256(json.dumps(value, sort_keys=True, ensure_ascii=False,
                             separators=(',', ':')).encode('utf-8'))


def git_status(root):
    try:
        def run(*args):
            return subprocess.run(['git', *args], cwd=root, check=True,
                                  capture_output=True, text=True).stdout.strip()
        return {'head': run('rev-parse', '--verify', 'HEAD'),
                'dirty': bool(run('status', '--porcelain', '--untracked-files=all'))}
    except (OSError, subprocess.CalledProcessError):
        return {'head': None, 'dirty': None,
                'note': 'Source archive has no accessible Git checkout; record HEAD on Ubuntu'}


def parse_csv(root, relative):
    path = root / relative
    check(path.is_file(), f'missing required input: {relative}')
    with path.open(newline='', encoding='utf-8-sig') as f:
        reader = csv.DictReader(f, restkey='__extra__', restval=None)
        fields = reader.fieldnames or []
        check(len(fields) == len(set(fields)), f'duplicate CSV columns: {relative}')
        check(set(REQUIRED[relative]).issubset(fields),
              f'missing required CSV columns in {relative}: {set(REQUIRED[relative]) - set(fields)}')
        rows = []
        for line, row in enumerate(reader, start=2):
            check('__extra__' not in row and all(value is not None for value in row.values()),
                  f'malformed CSV row starting at line {line}: {relative}')
            if not any(v.strip() for v in row.values()):
                continue
            for field in REQUIRED[relative]:
                # Wispquake deliberately has blank VP icon; only field presence matters.
                if field != 'vp_icon':
                    check(bool(row[field].strip()), f'blank {field}: {relative}:{line}')
            rows.append(row)
    return rows


def normalize_plant_id(card):
    original = card['name'].strip()
    normalized = original.removeprefix('z') if original.startswith('zFlower_') else original
    check(re.fullmatch(r'(Root|Vine|Flower)_\d{2}_\d{2}', normalized) is not None,
          f'bad Plant ID {original!r}')
    return normalized


FIXED_VP = {f"{{{{ images.{'_'.join(['victory'] * n)}.url }}}}": n for n in (1, 2, 3)}
VARIABLE_VP = {
    '{{ images.victory_per_flower2.url }}': 'PER_GRAFTED_FLOWER',
    '{{ images.victory_per_flower.url }}': 'PER_GRAFTED_FLOWER',
    '{{ images.victory_per_vine.url }}': 'PER_GRAFTED_VINE',
    '{{ images.victory_per_butterfly.url }}': 'PER_BUTTERFLY',
    '{{ images.victory_per_D4.url }}': 'PER_OWNED_D4',
}


def entries(rows, kind):
    result = []
    seen = set()
    for row in rows:
        original = row['name'].strip()
        identity = normalize_plant_id(row) if kind == 'Plant' else original
        check(identity.casefold() not in seen, f'duplicate normalized {kind} ID: {identity}')
        seen.add(identity.casefold())
        qty = int(row['quantity'])
        check(qty > 0, f'bad quantity: {identity}: {qty}')
        if kind == 'Plant':
            check(qty == 6, f'expected six copies: {identity}')
            check(row['vp_icon'].strip() in FIXED_VP.keys() | VARIABLE_VP.keys(),
                  f'unknown Plant VP icon: {identity}')
        if kind == 'Wisp':
            reference = identity == 'Wisp_Quake'
            check(reference == (row['title'].strip() == 'Wispquake'),
                  f'Wispquake reference identity mismatch: {identity}')
            count = int(row['count'])
            check((qty == 1 and count == 0) if reference else count == qty,
                  f'bad Wisp print/play counts: {identity}: {qty}/{count}')
            icon = row['vp_icon'].strip()
            check(not icon if reference else icon in FIXED_VP, f'bad Wisp VP icon: {identity}')
        item = {
            'id': identity,
            'csv_id': original,
            'title': row['title'].strip(),
            'quantity': qty,
            'definition_fingerprint': json_fingerprint(row),
            'definition': row,
        }
        if kind == 'Plant':
            card_type = row['type'].strip()
            cost = int(row['cost'])
            check(identity.startswith(f'{card_type}_{cost:02d}_'),
                  f'ID/type/cost mismatch: {identity}: {card_type} {cost}')
            icon = row['vp_icon'].strip()
            item.update(type=card_type, cost=cost, vp_icon=icon,
                        scoring=VARIABLE_VP.get(icon) or f'FIXED:{FIXED_VP[icon]}')
        elif kind == 'Round':
            check(row['title'] in ('Battle', 'Cultivation'),
                  f'bad Round type {identity}: {row["title"]}')
            item.update(type=row['title'], effects=[row['effect_1_text'], row['effect_2_text']])
        else:
            item.update(vp_icon=icon, end_game_vp=FIXED_VP.get(icon, 0),
                        playable_count=count, reference_only=reference)
        result.append(item)
    return result


def build_manifest(root=ROOT):
    root = Path(root).resolve()
    check(not (root / OBSOLETE_ROUND).exists(),
          f'obsolete canonical Round file must not coexist: {OBSOLETE_ROUND}')
    check((root / ROUND_LOADER).is_file(), f'missing Kotlin data source: {ROUND_LOADER}')
    kotlin = (root / ROUND_LOADER).read_text(encoding='utf-8')
    check(re.search(r'\bROUND_CARD_LIST\s*=\s*"Round_Cards\.csv"', kotlin) is not None,
          f'{ROUND_LOADER} must select Round_Cards.csv (no fallback)')
    rows_by_path = {p: parse_csv(root, p) for p in CATALOGS}
    plants = entries(rows_by_path[CATALOGS[0]] + rows_by_path[CATALOGS[1]], 'Plant')
    wisps = entries(rows_by_path[CATALOGS[2]], 'Wisp')
    rounds = entries(rows_by_path[CATALOGS[3]], 'Round')
    check(len(plants) == 36 and len(rows_by_path[CATALOGS[0]]) == 12 and
          len(rows_by_path[CATALOGS[1]]) == 24,
          f'expected 12 Roots + 24 Vines/Flowers, got {len(plants)} Plants')
    check(all(p['type'] == 'Root' for p in plants[:12]) and
          all(p['type'] in ('Vine', 'Flower') for p in plants[12:]), 'wrong Plant source file')
    counts = Counter((p['type'], p['cost']) for p in plants)
    check(set(counts) == set(SLOTS) and all(counts[s] == 4 for s in SLOTS),
          f'expected 4 definitions in each legal Plant slot, got {dict(counts)}')
    for slot in SLOTS:
        kind, cost = slot
        expected = {f'{kind}_{cost:02d}_{n:02d}' for n in range(1, 5)}
        actual = {p['id'] for p in plants if (p['type'], p['cost']) == slot}
        check(actual == expected, f'missing/extra Plant IDs at {slot}: {actual ^ expected}')
    check(len(wisps) == 12, f'expected 12 Wisp definitions, got {len(wisps)}')
    playable = sum(w['playable_count'] for w in wisps)
    check(sum(w['reference_only'] for w in wisps) == 1, 'missing Wisp_Quake reference')
    check(playable == 32, f'expected 32 playable Wisps, got {playable}')
    check(len(rounds) == 12, f'expected 12 Round definitions, got {len(rounds)}')
    round_counts = Counter((r['type'], r['quantity']) for r in rounds)
    check(round_counts == {('Battle', 1): 6, ('Cultivation', 2): 6},
          f'expected 6 Battle ×1 and 6 Cultivation ×2, got {dict(round_counts)}')
    check(len(set(r['id'] for r in rounds)) == len(rounds), 'duplicate Round IDs')
    csv_hashes = {p: sha256((root / p).read_bytes()) for p in CATALOGS}
    return {
        'schema': 'leaf-authoritative-card-inventory-v1',
        'source_of_truth': list(CATALOGS),
        'round_loader': {'path': ROUND_LOADER,
                         'constant': 'ROUND_CARD_LIST',
                         'value': 'Round_Cards.csv',
                         'sha256': sha256((root / ROUND_LOADER).read_bytes())},
        'obsolete_round_file_present': False,
        'catalog_sha256': csv_hashes,
        'catalog_set_fingerprint': json_fingerprint(csv_hashes),
        'git': git_status(root),
        'summary': {
            'plant_definitions': len(plants),
            'plant_physical_copies': sum(p['quantity'] for p in plants),
            'plant_slots': [{'type': k, 'cost': c, 'definitions': counts[(k, c)]} for k, c in SLOTS],
            'wisp_definitions': len(wisps),
            'wisp_physical_copies': playable,
            'wisp_printed_copies': sum(w['quantity'] for w in wisps),
            'wisp_reference_copies': 1,
            'wisp_playable_definitions': len(wisps) - 1,
            'plant_counts': dict(Counter(p['type'] for p in plants)),
            'round_definitions': len(rounds),
            'round_physical_copies': sum(r['quantity'] for r in rounds),
            'round_counts': {'Battle': 6, 'Cultivation': 6},
        },
        'cards': {'Plant': plants, 'Wisp': wisps, 'Round': rounds},
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', help='write canonical inventory JSON to this path (stdout by default)')
    args = parser.parse_args()
    try:
        data = build_manifest()
    except (ValueError, OSError) as exc:
        parser.exit(1, f'FAIL: {exc}\n')
    payload = json.dumps(data, ensure_ascii=False, sort_keys=True, indent=2) + '\n'
    if args.out:
        path = Path(args.out).expanduser()
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(payload, encoding='utf-8')
        print(f'PASS: {data["summary"]["plant_definitions"]} Plants, '
              f'{data["summary"]["wisp_definitions"]} Wisps, '
              f'{data["summary"]["round_definitions"]} Round definitions')
        print(f'CATALOG FINGERPRINT: {data["catalog_set_fingerprint"]}')
        print(f'MANIFEST: {path}')
    else:
        print(payload, end='')


if __name__ == '__main__':
    main()
