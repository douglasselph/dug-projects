#!/usr/bin/env python3
"""Stage a finite Growth Pop sack in an existing local TTS setup save."""
import argparse
from collections import Counter
import json
import os
from pathlib import Path
import tempfile

ROOT = Path(__file__).resolve().parent.parent
BAG_GUID = 'f0e100'
TOKEN_GUIDS = [f'{0xf0e101 + i:06x}' for i in range(9)]
MANAGED = {BAG_GUID, *TOKEN_GUIDS}


def walk(objects):
    for obj in objects:
        yield obj
        yield from walk(obj.get('ContainedObjects', []))
        yield from walk(obj.get('States', {}).values())


def transform(x=0, y=1.2, z=0, scale=1):
    return dict(posX=x, posY=y, posZ=z, rotX=0, rotY=180, rotZ=0,
                scaleX=scale, scaleY=1, scaleZ=scale)


def base_object(kind, guid, name, description):
    return dict(Name=kind, GUID=guid, Nickname=name, Description=description,
                GMNotes='', Transform=transform(),
                ColorDiffuse=dict(r=1.0, g=1.0, b=1.0), Locked=False,
                Grid=True, Snap=True, LuaScript='', LuaScriptState='', XmlUI='')


def apply_growth_pop(data, root=ROOT, middle=8):
    if middle not in (7, 8):
        raise ValueError('Middle threshold must be 7 or 8')
    counts = {5: 4, middle: 4, 11: 1}
    urls = {}
    for threshold in counts:
        path = root / 'assets' / 'tokens' / f'Token_Growth_Pop_{threshold}.png'
        if not path.is_file():
            raise ValueError(f'Missing artwork: {path}')
        urls[threshold] = 'Z:' + path.resolve().as_posix()

    objects = data['ObjectStates']
    all_objects = list(walk(objects))
    managed = [obj for obj in all_objects if obj.get('GUID', '').lower() in MANAGED]
    existing = next((obj for obj in objects if obj.get('GUID') == BAG_GUID), None)
    # A rebuild is for a setup save, not a game with tokens distributed among players.
    # Refuse collisions, duplicates, or moved-out tokens instead of duplicating pieces.
    if managed:
        if (existing is None or existing.get('Name') != 'Bag'
                or existing.get('Nickname') != 'Growth Pop'
                or Counter(obj.get('GUID') for obj in managed) != Counter(MANAGED)
                or Counter(obj.get('GUID') for obj in existing.get('ContainedObjects', [])) != Counter(TOKEN_GUIDS)
                or any(obj.get('Name') != 'Custom_Token' or not obj.get('Nickname', '').startswith('Growth Pop ')
                       for obj in existing.get('ContainedObjects', []))):
            raise ValueError('Growth Pop GUID collision or tokens outside their sack; restore the setup save before rebuilding.')
    if any(obj.get('Nickname') == 'Growth Pop' and obj is not existing for obj in all_objects):
        raise ValueError('Another Growth Pop sack already exists; refusing to create a duplicate.')

    bag = base_object('Bag', BAG_GUID, 'Growth Pop',
                      f'Growth Pop tokens: four 5+, four {middle}+, one 11+. Take the appropriate token for play.')
    bag['Transform'] = existing['Transform'].copy() if existing else transform(-17.0, 1.1, -9.4)
    bag['Bag'] = {'Order': 0}
    bag['ContainedObjects'] = []
    guids = iter(TOKEN_GUIDS)
    for threshold, quantity in counts.items():
        for _ in range(quantity):
            token = base_object('Custom_Token', next(guids), f'Growth Pop {threshold}+',
                                f'Growth Pop token — {threshold}+ Plant cards.')
            token['Transform'] = transform(scale=0.87)
            token['Hands'] = False
            token['CustomImage'] = {
                'ImageURL': urls[threshold], 'ImageSecondaryURL': urls[threshold],
                'ImageScalar': 1.0, 'WidthScale': 0.0,
                'CustomToken': {'Thickness': 0.1, 'MergeDistancePixels': 2.0,
                                'StandUp': False, 'Stackable': True},
            }
            bag['ContainedObjects'].append(token)
    if existing is None:
        objects.append(bag)
    else:
        objects[objects.index(existing)] = bag
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--save', type=Path, required=True, help='Existing setup save to read')
    parser.add_argument('--output', type=Path, required=True, help='Staged save to write')
    parser.add_argument('--middle', type=int, choices=(7, 8), default=8,
                        help='Middle threshold; matching PNG must exist (default: 8)')
    args = parser.parse_args()
    data = json.loads(args.save.read_text(encoding='utf-8'))
    try:
        counts = apply_growth_pop(data, middle=args.middle)
    except ValueError as exc:
        parser.exit(2, f'ERROR: {exc}\n')
    args.output.parent.mkdir(parents=True, exist_ok=True)
    # Write atomically, including when --save and --output are identical.
    temp = None
    try:
        with tempfile.NamedTemporaryFile('w', encoding='utf-8', dir=args.output.parent,
                                         prefix='.growth-pop-', delete=False) as fh:
            temp = Path(fh.name)
            json.dump(data, fh, ensure_ascii=False, indent=2)
            fh.write('\n')
        os.replace(temp, args.output)
    finally:
        if temp is not None:
            temp.unlink(missing_ok=True)
    print('Growth Pop staged: ' + ', '.join(f'{n} × {k}+' for k, n in counts.items()))
    print(f'Save: {args.output}')


if __name__ == '__main__':
    main()
