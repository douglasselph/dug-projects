"""Install the exact Flex Table scene from config/flex_table.json into any TTS save.

This adds ONLY ten table objects (4 legs, 4 sides, top, Lua control). It does
NOT import the Workshop/Additive Load hand or layout zones, which were duplicated
in the captured TS_Save_14.json. Existing game pieces, player hands, placement
and Lua scripts on those pieces are untouched.
"""
import copy
import json
from pathlib import Path

TEMPLATE = Path(__file__).resolve().parent.parent / 'config/flex_table.json'
EXPECTED = {
    'afc863': 'Custom_Assetbundle',
    'c8edca': 'Custom_Assetbundle',
    '393bf7': 'Custom_Assetbundle',
    '12c65e': 'Custom_Assetbundle',
    'bd69bd': 'Chinese_Checkers_Piece',
    'f938a2': 'Custom_Assetbundle',
    '9f95fd': 'Custom_Assetbundle',
    '35b95f': 'Custom_Assetbundle',
    '5af8f2': 'Custom_Assetbundle',
    '4ee1f2': 'Custom_Model',
}


def all_guids(objects):
    for obj in objects:
        if obj.get('GUID'):
            yield obj['GUID']
        yield from all_guids(obj.get('ContainedObjects', []))


def apply_flex_table(data, template_path=TEMPLATE):
    """Add missing table objects idempotently. Preserve any existing edits to them.

    Returns the number of new objects added; raises before changes to the game
    if the template is invalid or a GUID collides with a different object.
    """
    template = json.loads(Path(template_path).read_text(encoding='utf-8'))
    scene = template['objects']
    if len(scene) != len(EXPECTED):
        raise ValueError('Flex Table template must have exactly ten objects')
    scene_by_id = {o['GUID']: o for o in scene}
    if set(scene_by_id) != set(EXPECTED):
        raise ValueError('Flex Table template has missing/extra/duplicate GUIDs')
    if any(scene_by_id[g]['Name'] != name for g,name in EXPECTED.items()):
        raise ValueError('Flex Table template has mismatched object types')
    script = scene_by_id['bd69bd'].get('LuaScript','')
    if not all(g in script for g in EXPECTED):
        raise ValueError('Flex Table control Lua does not reference all ten object GUIDs')
    if not scene_by_id['4ee1f2'].get('CustomMesh',{}).get('MeshURL'):
        raise ValueError('Flex Table surface mesh missing')

    objects = data['ObjectStates']
    existing = list(all_guids(objects))
    if len(existing) != len(set(existing)):
        raise ValueError('Duplicate existing TTS GUIDs; refusing to install Flex Table')
    current = {o['GUID']: o for o in objects if o.get('GUID')}
    for guid, name in EXPECTED.items():
        if guid in existing:
            obj = current.get(guid)
            if obj is None or obj.get('Name') != name:
                raise ValueError(f'Flex Table GUID {guid} collides with a different existing object')
    # Add table parts before game pieces, just as in the approved Workshop save.
    missing = [copy.deepcopy(scene_by_id[g]) for g in EXPECTED if g not in current]
    data['ObjectStates'] = missing + objects
    data['Table'] = template['table']
    data['GameMode'] = template['game_mode']
    if not data.get('Note'):
        data['Note'] = template['note']
    return len(missing)
