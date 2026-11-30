#!/usr/bin/env python3
"""Offline regression tests for the approved Flex Table import; run python3 scripts/test_flex_table.py."""
import copy
import json
import tempfile
import unittest
from pathlib import Path

from flex_table import apply_flex_table, EXPECTED, TEMPLATE


class FlexTableTests(unittest.TestCase):
    def example(self):
        return {
            'ObjectStates': [
                {'GUID': 'player1', 'Name': 'HandTrigger', 'FogColor': 'Red', 'Transform': {'posX': 13}},
                {'GUID': 'zone1', 'Name': 'LayoutZone', 'Transform': {'posZ': 11}},
                {'GUID': 'dice1', 'Name': 'Die_4', 'Nickname': 'D4', 'Locked': False},
            ],
            'Table': 'Table_RPG',
            'GameMode': 'Old game',
        }

    def test_add_preserves_game_and_does_not_duplicate_zones(self):
        data=self.example()
        original=copy.deepcopy(data['ObjectStates'])
        self.assertEqual(apply_flex_table(data), 10)
        self.assertEqual(data['Table'], 'Table_None')
        self.assertEqual(data['GameMode'], 'Flex Table')
        self.assertEqual(data['ObjectStates'][10:], original)
        self.assertEqual({o['GUID'] for o in data['ObjectStates'][:10]},set(EXPECTED))
        self.assertEqual(sum(o['Name']=='HandTrigger' for o in data['ObjectStates']),1)
        self.assertEqual(sum(o['Name']=='LayoutZone' for o in data['ObjectStates']),1)
        surface=next(o for o in data['ObjectStates'] if o['GUID']=='4ee1f2')
        self.assertEqual((surface['Transform']['scaleX'], surface['Transform']['scaleZ']), (2.0,1.5))
        self.assertIn('function click_applyScale',next(o for o in data['ObjectStates'] if o['GUID']=='bd69bd')['LuaScript'])

    def test_idempotent_preserves_manual_resize(self):
        data=self.example()
        apply_flex_table(data)
        surface=next(o for o in data['ObjectStates'] if o['GUID']=='4ee1f2')
        surface['Transform']['scaleX']=3.0
        self.assertEqual(apply_flex_table(data),0)
        self.assertEqual(len(data['ObjectStates']),13)
        self.assertEqual(surface['Transform']['scaleX'],3.0)

    def test_guid_collision_fails_without_change(self):
        data=self.example()
        data['ObjectStates'].append({'GUID':'bd69bd','Name':'Custom_Tile'})
        original=copy.deepcopy(data)
        with self.assertRaisesRegex(ValueError,'collides'):
            apply_flex_table(data)
        self.assertEqual(data,original)

    def test_corrupt_template_fails_without_change(self):
        data=self.example()
        original=copy.deepcopy(data)
        template=json.loads(TEMPLATE.read_text(encoding='utf-8'))
        template['objects'].pop()
        with tempfile.TemporaryDirectory() as tmp:
            template_file=Path(tmp)/'flex.json'
            template_file.write_text(json.dumps(template),encoding='utf-8')
            with self.assertRaisesRegex(ValueError,'exactly ten'):
                apply_flex_table(data,template_file)
        self.assertEqual(data,original)


if __name__=='__main__':
    unittest.main(verbosity=2)
