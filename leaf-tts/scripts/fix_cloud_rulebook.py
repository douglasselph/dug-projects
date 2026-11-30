#!/usr/bin/env python3
"""Repair just the v38.01 rulebook's URL in an existing cloud-backed TTS save.

Run from your leaf-tts project directory:
    python3 scripts/fix_v38_cloud_rulebook.py --url 'https://steamusercontent-a.akamaihd.net/ugc/.../.../'

Does not upload anything, change the original save, or update Steam Workshop.
"""
import argparse
import json
import re
import sys
from pathlib import Path
from urllib.parse import urlsplit

RULE_GUID = 'f0d002'
EXPECTED_VERSION = '38.01'
ASSET_KEYS = {'FaceURL', 'BackURL', 'ImageURL', 'ImageSecondaryURL',
              'MeshURL', 'DiffuseURL', 'NormalURL', 'ColliderURL', 'PDFUrl'}


def active_folder():
    return (Path.home() / 'snap/steam/common/.local/share/Steam/steamapps/'
            'compatdata/286160/pfx/drive_c/users/steamuser/Documents/'
            'My Games/Tabletop Simulator/Saves/Active')


def load_json(path):
    with path.open('r', encoding='utf-8-sig') as handle:
        return json.load(handle)


def pdfs_in(item):
    if isinstance(item, dict):
        if item.get('Name') == 'Custom_PDF':
            yield item
        for v in item.values():
            yield from pdfs_in(v)
    elif isinstance(item, list):
        for v in item:
            yield from pdfs_in(v)


def find_cloud_source(folder):
    if not folder.is_dir():
        raise ValueError(f'Active saves folder not found: {folder}')
    candidates = []
    for path in sorted(folder.glob('*.json')):
        try:
            data = load_json(path)
        except (OSError, UnicodeError, json.JSONDecodeError):
            continue
        title = data.get('SaveName', '')
        if ('38.01' in title and 'cloud' in title.lower()
                and 'rulebook fixed' not in title.lower()
                and any(p.get('GUID') == RULE_GUID for p in pdfs_in(data))):
            candidates.append((path, title))
    if len(candidates) != 1:
        details = ('\n'.join(f'  {p.name} : {name}' for p, name in candidates)
                   if candidates else '  (none)')
        raise ValueError(f'Expected exactly one v38.01 Cloud save; found {len(candidates)}.\n'
                         f'{details}\nSpecify --source /full/path/to/save.json to choose explicitly.')
    return candidates[0][0]


def validate_url(value):
    value = value.strip()
    # Do NOT silently remove punctuation: a period after the final slash is
    # not part of the URL Steam Cloud Manager normally copies.
    parsed = urlsplit(value)
    if (parsed.scheme != 'https' or parsed.netloc.lower() not in
            ('steamusercontent-a.akamaihd.net', 'steamusercontent.com')
            or not parsed.path.endswith('/') or parsed.query or parsed.fragment):
        raise ValueError('Expected a Steam Cloud HTTPS asset URL ending with /. '
                         'Copy it from Cloud Manager without a trailing period.')
    return value


def local_asset_warnings(data):
    problems=[]
    def walk(item):
        if isinstance(item, dict):
            for key, value in item.items():
                if key in ASSET_KEYS and isinstance(value, str) and value:
                    if not value.startswith('https://'):
                        problems.append((key, value))
                else:
                    walk(value)
        elif isinstance(item, list):
            for child in item:
                walk(child)
    walk(data)
    return problems


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--url', required=True, help='Exact Steam Cloud URL copied from Cloud Manager')
    ap.add_argument('--source', type=Path, help='Source cloud save JSON (auto-detected if omitted)')
    ap.add_argument('--active-dir', type=Path, default=active_folder())
    ap.add_argument('--output', type=Path, help='Output JSON; must not already exist')
    args = ap.parse_args()

    url = validate_url(args.url)
    source = args.source.expanduser().resolve() if args.source else find_cloud_source(args.active_dir)
    data = load_json(source)
    title = data.get('SaveName', '')
    if EXPECTED_VERSION not in title or 'cloud' not in title.lower():
        raise ValueError(f'This is not identified as a v38.01 Cloud save: {title!r}')
    pdfs = [p for p in pdfs_in(data) if p.get('GUID') == RULE_GUID]
    if len(pdfs) != 1:
        raise ValueError(f'Expected one rulebook PDF GUID {RULE_GUID}, found {len(pdfs)}')
    pdf = pdfs[0]
    if EXPECTED_VERSION not in pdf.get('Nickname', ''):
        raise ValueError(f'Rulebook is not labeled v38.01: {pdf.get("Nickname")!r}')
    old = pdf.get('CustomPDF', {}).get('PDFUrl', '')
    pdf['CustomPDF']['PDFUrl'] = url
    data['SaveName'] = 'Leaf & Let Die - Blind Playtest v38.01 (Cloud) - Rulebook Fixed'

    target = (args.output.expanduser().resolve() if args.output else
              args.active_dir / 'Leaf_and_Let_Die_Blind_Playtest_v38_01_Cloud_Rulebook_Fixed.json')
    target.parent.mkdir(parents=True, exist_ok=True)
    if source == target:
        raise ValueError('Refusing to overwrite the source save.')
    with target.open('x', encoding='utf-8') as handle:
        json.dump(data, handle, indent=2, ensure_ascii=False)
        handle.write('\n')
    print('Source preserved:', source)
    print('New save:', target)
    print('Rulebook GUID:', RULE_GUID)
    print('Old PDF URL:', old)
    print('New PDF URL:', url)
    remaining = local_asset_warnings(data)
    if remaining:
        print(f'WARNING: {len(remaining)} other non-HTTPS asset reference(s) remain. Examples:')
        for key, value in remaining[:8]:
            print(f'  {key}: {value[:140]}')
        print('This save may still have other locally hosted assets.')
    else:
        print('All nonempty TTS asset URLs are HTTPS.')
    print('Next: load the NEW save in TTS, test the PDF, then Update Workshop (not New Upload).')
    return 0


if __name__ == '__main__':
    try:
        sys.exit(main())
    except (ValueError, OSError, json.JSONDecodeError) as exc:
        sys.exit(f'ERROR: {exc}')
