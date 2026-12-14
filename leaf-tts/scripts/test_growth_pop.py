"""Regression tests for the optional Growth Pop setup builder (no TTS required)."""
import copy
from collections import Counter
from pathlib import Path
import tempfile
import unittest

from PIL import Image

from build_growth_pop import apply_growth_pop, BAG_GUID, TOKEN_GUIDS


class GrowthPopTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.tokens = self.root / 'assets/tokens'
        self.tokens.mkdir(parents=True)
        for threshold in (5, 8, 11):
            Image.new('RGBA', (512, 512), (255, 255, 255, 0)).save(
                self.tokens / f'Token_Growth_Pop_{threshold}.png')
        self.original = {'ObjectStates': [{'Name': 'Bag', 'GUID': '123456',
                                           'Nickname': 'Game Box Sack', 'ContainedObjects': []}]}
        self.data = copy.deepcopy(self.original)

    def test_add_and_rebuild(self):
        apply_growth_pop(self.data, self.root)
        self.assertEqual(self.data['ObjectStates'][:-1], self.original['ObjectStates'])
        bag = self.data['ObjectStates'][-1]
        self.assertEqual((bag['GUID'], bag['Name'], bag['Nickname']), (BAG_GUID, 'Bag', 'Growth Pop'))
        pieces = bag['ContainedObjects']
        self.assertEqual(Counter(o['Nickname'] for o in pieces),
                         {'Growth Pop 5+': 4, 'Growth Pop 8+': 4, 'Growth Pop 11+': 1})
        self.assertEqual({o['GUID'] for o in pieces}, set(TOKEN_GUIDS))
        for o in pieces:
            self.assertEqual(o['Name'], 'Custom_Tile')
            img = o['CustomImage']
            self.assertEqual(img['ImageURL'], img['ImageSecondaryURL'])
            self.assertTrue(img['CustomTile']['Stackable'])
            self.assertEqual(img['CustomTile']['Type'], 3)
            self.assertAlmostEqual(o['Transform']['scaleX'], o['Transform']['scaleZ'], places=4)
            self.assertTrue(Path(img['ImageURL'][2:]).is_file())
        bag['Transform']['posX'] = 12
        expected = copy.deepcopy(self.data)
        apply_growth_pop(self.data, self.root)
        self.assertEqual(self.data, expected)


    def test_upgrades_existing_cutout_tokens(self):
        apply_growth_pop(self.data, self.root)
        bag = self.data['ObjectStates'][-1]
        for piece in bag['ContainedObjects']:
            piece['Name'] = 'Custom_Token'
            piece['CustomImage'] = {
                'ImageURL': piece['CustomImage']['ImageURL'],
                'ImageSecondaryURL': piece['CustomImage']['ImageSecondaryURL'],
                'ImageScalar': 1.0,
                'WidthScale': 0.0,
                'CustomToken': {'Thickness': 0.1, 'MergeDistancePixels': 2.0,
                                'StandUp': False, 'Stackable': True},
            }
        apply_growth_pop(self.data, self.root)
        bag = self.data['ObjectStates'][-1]
        self.assertTrue(all(o['Name'] == 'Custom_Tile' for o in bag['ContainedObjects']))

    def test_7_requires_matching_art(self):
        with self.assertRaisesRegex(ValueError, 'Token_Growth_Pop_7.png'):
            apply_growth_pop(self.data, self.root, middle=7)
        self.assertEqual(self.data, self.original)
        Image.new('RGBA', (512, 512), (255, 255, 255, 0)).save(
            self.tokens / 'Token_Growth_Pop_7.png')
        apply_growth_pop(self.data, self.root, middle=7)
        self.assertEqual(Counter(o['Nickname'] for o in self.data['ObjectStates'][-1]['ContainedObjects']),
                         {'Growth Pop 5+': 4, 'Growth Pop 7+': 4, 'Growth Pop 11+': 1})

    def test_no_duplicate_if_token_removed(self):
        apply_growth_pop(self.data, self.root)
        self.data['ObjectStates'].append(self.data['ObjectStates'][-1]['ContainedObjects'].pop())
        expected = copy.deepcopy(self.data)
        with self.assertRaisesRegex(ValueError, 'outside their sack'):
            apply_growth_pop(self.data, self.root)
        self.assertEqual(self.data, expected)

    def test_guid_collision(self):
        self.data['ObjectStates'][0]['GUID'] = TOKEN_GUIDS[0]
        expected = copy.deepcopy(self.data)
        with self.assertRaisesRegex(ValueError, 'collision'):
            apply_growth_pop(self.data, self.root)
        self.assertEqual(self.data, expected)


if __name__ == '__main__':
    unittest.main()
