#!/usr/bin/env python3
"""Stage a finite Growth Pop sack in an existing local TTS setup save.

The first implementation used transparent cutout Custom_Token objects. Those
looked visually wrong in TTS for the supplied PNGs, because the transparent
background remained visible as a floating cutout. Rebuild these as the same
opaque, rounded Custom_Tile token style used by the player Main Action tokens.
"""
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

# Match the Main Action token physical footprint and rounded token shape.
CARD_LONG_UNITS = 3.06
PLANT_CARD_HEIGHT_IN = 3.5
DICE_REFERENCE_CORRECTION = 1.67
TILE_BASE_UNITS = 2.0
UNITS_PER_INCH = CARD_LONG_UNITS / PLANT_CARD_HEIGHT_IN * DICE_REFERENCE_CORRECTION
MAIN_ACTION_SIZE_IN = (1.1875, 1.1875)
MAIN_ACTION_TILE_TYPE = 3
MAIN_ACTION_THICKNESS = 0.10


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


def tile_scales(width_in, height_in, image_aspect):
    """Mirror tools/build_tts_save.py scaling for Custom_Tile pieces."""
    if image_aspect <= 0:
        raise ValueError('Invalid image aspect ratio')
    return (round(width_in * UNITS_PER_INCH / TILE_BASE_UNITS / image_aspect, 6),
            round(height_in * UNITS_PER_INCH / TILE_BASE_UNITS, 6))


def growth_pop_tile(url, guid, nickname, description, png_path):
    from PIL import Image

    with Image.open(png_path) as img:
        iw, ih = img.size
    scale_x, scale_z = tile_scales(*MAIN_ACTION_SIZE_IN, iw / ih)

    token = base_object('Custom_Tile', guid, nickname, description)
    token['Transform'] = transform()
    token['Transform'].update(scaleX=scale_x, scaleY=1.0, scaleZ=scale_z)
    token['Hands'] = False
    token['CustomImage'] = {
        'ImageURL': url, 'ImageSecondaryURL': url,
        'ImageScalar': 1.0, 'WidthScale': 0.0,
        'CustomTile': {
            'Type': MAIN_ACTION_TILE_TYPE,
            'Thickness': MAIN_ACTION_THICKNESS,
            'Stackable': True,
            'Stretch': True,
        },
    }
    return token


def apply_growth_pop(data, root=ROOT, middle=8):
    if middle not in (7, 8):
        raise ValueError('Middle threshold must be 7 or 8')
    counts = {5: 4, middle: 4, 11: 1}
    artwork = {}
    for threshold in counts:
        path = root / 'assets' / 'tokens' / f'Token_Growth_Pop_{threshold}.png'
        if not path.is_file():
            raise ValueError(f'Missing artwork: {path}')
        artwork[threshold] = (path, 'Z:' + path.resolve().as_posix())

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
                or any(obj.get('Name') not in ('Custom_Token', 'Custom_Tile') or not obj.get('Nickname', '').startswith('Growth Pop ')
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
        png_path, url = artwork[threshold]
        for _ in range(quantity):
            token = growth_pop_tile(
                url, next(guids), f'Growth Pop {threshold}+',
                f'Growth Pop token — {threshold}+ Plant cards.', png_path)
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
