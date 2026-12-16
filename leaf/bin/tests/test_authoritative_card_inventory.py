"""Validate canonical CSV structure independently of effect execution."""
import csv
import importlib.util
import json
import shutil
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location('card_inventory', ROOT/'bin/audit_authoritative_cards.py')
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class AuthoritativeCardInventoryTest(unittest.TestCase):
    def test_real_catalogs_have_expected_counts_and_hashes(self):
        manifest = MODULE.build_manifest()
        self.assertEqual(36, manifest['summary']['plant_definitions'])
        self.assertEqual(9, len(manifest['summary']['plant_slots']))
        self.assertEqual(12, manifest['summary']['wisp_definitions'])
        self.assertEqual(32, manifest['summary']['wisp_physical_copies'])
        self.assertEqual(12, manifest['summary']['round_definitions'])
        self.assertEqual(18, manifest['summary']['round_physical_copies'])
        self.assertEqual(60, sum(map(len, manifest['cards'].values())))
        self.assertIn('data/Round_Cards.csv', manifest['catalog_sha256'])
        self.assertNotIn('data/Turn_Cards.csv', manifest['catalog_sha256'])
        self.assertEqual('Round_Cards.csv', manifest['round_loader']['value'])
        s = manifest['catalog_set_fingerprint']
        self.assertEqual(64, len(s))
        self.assertEqual(s, MODULE.build_manifest()['catalog_set_fingerprint'])
        for group in manifest['cards'].values():
            for card in group:
                self.assertEqual(64, len(card['definition_fingerprint']))
                self.assertTrue(card['definition'])

    def test_v39_approved_files_and_scoring(self):
        result = MODULE.build_manifest(self.root)
        summary = result['summary']
        self.assertEqual({'Root': 12, 'Vine': 12, 'Flower': 12}, summary['plant_counts'])
        self.assertEqual(216, summary['plant_physical_copies'])
        self.assertEqual({'Battle': 6, 'Cultivation': 6}, summary['round_counts'])
        self.assertEqual(11, summary['wisp_playable_definitions'])
        self.assertEqual(33, summary['wisp_printed_copies'])
        self.assertEqual(1, summary['wisp_reference_copies'])
        plants = {c['id']: c['scoring'] for c in result['cards']['Plant']}
        self.assertEqual('PER_GRAFTED_FLOWER', plants['Flower_11_02'])
        self.assertEqual('PER_GRAFTED_VINE', plants['Flower_11_03'])
        self.assertEqual('FIXED:1', plants['Vine_07_04'])
        self.assertEqual({
            'data/Cultivation_Cards - Root.csv': '172a83437b6736b2a8f0dd4d284acfc73b1a213866dc3c3ba05ffcc6e71617a5',
            'data/Cultivation_Cards - VF.csv': '46b9ebfedd142705808135b9d394216a26dfdbdbc9c4cc6097508218b1587957',
            'data/Round_Cards.csv': '551f6fd6a0f721bc43dcb9ae4af07a681e757a450a68fb91735cc9a13147e4e2',
            'data/Wisp_Cards.csv': '5860e1a491a38a3348ed3b4cfe049435c029ed83b466e130535d1bb47d0d25cf',
        }, result['catalog_sha256'])

    def test_invalid_card_data(self):
        for index, identity, field, bad, message in [
            (0, 'Root_05_01', 'quantity', '5', 'six copies'),
            (1, 'zFlower_11_02', 'vp_icon', 'unknown', 'Plant VP'),
            (2, 'Wisp_Quake', 'name', 'Wisp_Extra', 'reference identity'),
            (2, 'Wisp_Quake', 'count', '1', 'print/play'),
            (2, 'Wisp_Quake', 'quantity', '2', 'print/play'),
            (2, 'Wisp_Award_VP', 'count', '0', 'print/play'),
            (2, 'Wisp_Award_VP', 'vp_icon', '', 'Wisp VP'),
            (2, 'Wisp_Quake', 'vp_icon', '{{ images.victory.url }}', 'Wisp VP'),
        ]:
            with self.subTest(identity=identity, field=field, bad=bad):
                path = MODULE.CATALOGS[index]
                with (ROOT/path).open(newline='', encoding='utf-8') as src:
                    rows = list(csv.DictReader(src))
                next(r for r in rows if r['name'] == identity)[field] = bad
                with (self.root/path).open('w', newline='', encoding='utf-8') as dest:
                    writer = csv.DictWriter(dest, fieldnames=rows[0].keys())
                    writer.writeheader()
                    writer.writerows(rows)
                with self.assertRaisesRegex(ValueError, message):
                    MODULE.build_manifest(self.root)
                shutil.copyfile(ROOT/path, self.root/path)

    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        for p in (*MODULE.CATALOGS, MODULE.ROUND_LOADER):
            destination = self.root/p
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT/p, destination)

    def test_missing_round_is_an_error_not_a_fallback(self):
        (self.root/'data/Round_Cards.csv').unlink()
        with self.assertRaisesRegex(ValueError, 'missing required input.*Round_Cards'):
            MODULE.build_manifest(self.root)

    def test_old_round_file_is_a_conflict(self):
        shutil.copyfile(ROOT/'data/Round_Cards.csv', self.root/'data/Turn_Cards.csv')
        with self.assertRaisesRegex(ValueError, 'obsolete canonical Round file'):
            MODULE.build_manifest(self.root)

    def test_kotlin_loader_must_use_new_filename(self):
        path=self.root/MODULE.ROUND_LOADER
        path.write_text(path.read_text().replace('Round_Cards.csv', 'Turn_Cards.csv'))
        with self.assertRaisesRegex(ValueError, 'must select Round_Cards'):
            MODULE.build_manifest(self.root)

    def test_duplicate_normalized_flower_ids_rejected(self):
        path = self.root/MODULE.CATALOGS[1]
        text = path.read_text()
        self.assertIn('zFlower_11_03', text)
        # Replace the other Flower ID with same normalized ID.
        text = text.replace('zFlower_11_04', 'Flower_11_03', 1)
        path.write_text(text)
        with self.assertRaisesRegex(ValueError, 'duplicate normalized Plant ID'):
            MODULE.build_manifest(self.root)

    def test_wrong_round_quantities_rejected(self):
        path = self.root/'data/Round_Cards.csv'
        text = path.read_text()
        self.assertIn('1,Battle_Bubble_Burrow',text)
        path.write_text(text.replace('1,Battle_Bubble_Burrow', '2,Battle_Bubble_Burrow', 1))
        with self.assertRaisesRegex(ValueError, 'expected 6 Battle'):
            MODULE.build_manifest(self.root)

    def test_source_effect_change_changes_fingerprint(self):
        first = MODULE.build_manifest(self.root)
        path = self.root/'data/Round_Cards.csv'
        path.write_text(path.read_text().replace('Gain up to a D12.', 'Gain up to a D10.', 1))
        second = MODULE.build_manifest(self.root)
        self.assertNotEqual(first['catalog_set_fingerprint'], second['catalog_set_fingerprint'])

    def test_round_identity_and_exact_effect_texts_preserved(self):
        cards = {card['id']:card for card in MODULE.build_manifest(self.root)['cards']['Round']}
        surge = cards['Battle_Surge_Bath']['effects'][0]
        swell = cards['Battle_Swell_Endure']['effects'][0]
        self.assertIn('up to a D12', surge)
        self.assertIn('Place in Discard', surge)
        self.assertIn('up to a D10', swell)
        self.assertIn('Place in Discard', swell)


if __name__ == '__main__':
    unittest.main()
