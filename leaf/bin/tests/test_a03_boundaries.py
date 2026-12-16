#!/usr/bin/env python3
"""A03 scope checker: enforce explicit approval for protected source/data changes."""
import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import a03_verify_boundaries as a03


class A03BoundaryChecks(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.files = {
            'src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/card/RootScore.kt': 'base = 58',
            'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt': 'draw 2',
            'src/main/kotlin/dugsolutions/leaf/v35/player/decision/learned/buy/BuyLearner.kt': 'learned',
            'src/main/kotlin/dugsolutions/leaf/v35/player/decision/context/DecisionContext.kt': 'context',
            'data/Cultivation_Cards - Root.csv': 'card,cost,effect\n',
            'data/research/resync/resync-current.csv': 'override\n',
            'data/ai/4p/buy-policy-v1.weights': 'weights',
            'bin/r3b1_effect_isolation': 'launcher',
            'bin/tests/test_example.py': 'a test',
            'build.gradle.kts': 'build',
        }
        for path, content in self.files.items():
            self.write(path, content)
        self.original = a03.protected_hashes(self.root)
        self.manifest = {'format': a03.MANIFEST_FORMAT,
                         'protected_files': self.original, 'basis_archive': 'fixture'}
        self.manifest_path = self.root / a03.MANIFEST_PATH
        self.write(a03.MANIFEST_PATH, json.dumps(self.manifest))

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, path, content):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(content)

    def run_cli(self, *args):
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf), contextlib.redirect_stderr(buf):
            code = a03.main(['--root', str(self.root), *args])
        return code, buf.getvalue()

    def test_no_changes_passes(self):
        rc, txt = self.run_cli()
        self.assertEqual(rc, 0, txt)
        self.assertIn('Protected changes: 0', txt)

    def test_baseline_scoring_change_is_allowed(self):
        self.write('src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/card/RootScore.kt', 'base = 0')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 0, txt)
        self.assertIn('Protected changes: 0', txt)

    def test_canonical_card_data_is_protected(self):
        self.write('data/Cultivation_Cards - Root.csv', 'card,cost,effect\nRoot X,9,Gain 200 VP\n')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('BLOCKED MODIFIED [canonical game data]', txt)

    def test_research_override_is_protected(self):
        self.write('data/research/resync/resync-current.csv', 'another override')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('research overrides/inputs', txt)

    def test_weights_are_protected(self):
        self.write('data/ai/4p/buy-policy-v1.weights', 'new weights')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('trained/frozen policy weights', txt)

    def test_learned_policy_is_protected(self):
        self.write('src/main/kotlin/dugsolutions/leaf/v35/player/decision/learned/buy/BuyLearner.kt', 'new learner')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('learned decision policies', txt)

    def test_context_and_mechanics_are_protected(self):
        self.write('src/main/kotlin/dugsolutions/leaf/v35/player/decision/context/DecisionContext.kt', 'different')
        self.write('src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt', 'draw 200')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('BLOCKED MODIFIED', txt)
        self.assertIn('DrawEffectHandler.kt', txt)
        self.assertIn('DecisionContext.kt', txt)

    def test_launcher_is_protected(self):
        self.write('bin/r3b1_effect_isolation', 'run something else')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('research launchers and tools', txt)

    def test_added_protected_file_is_caught(self):
        self.write('src/main/kotlin/dugsolutions/leaf/v35/player/decision/learned/secret.kt', 'new')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('BLOCKED ADDED', txt)

    def test_removed_protected_file_is_caught(self):
        (self.root / 'data/ai/4p/buy-policy-v1.weights').unlink()
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        self.assertIn('BLOCKED REMOVED', txt)

    def test_unrelated_docs_and_tests_remain_mutable(self):
        self.write('doc/new_calibration_plan.md', 'new document')
        self.write('bin/tests/test_example.py', 'another test')
        self.write('src/test/kotlin/dugsolutions/leaf/v35/BaselineTest.kt', 'test')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 0, txt)

    def test_explicit_exact_path_with_reason_can_be_approved(self):
        target = 'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt'
        self.write(target, 'intentional rule correction')
        rc, txt = self.run_cli('--approve-path', target, '--reason', 'Owner-reviewed Sunlight/Draw correction')
        self.assertEqual(rc, 0, txt)
        self.assertIn('APPROVED MODIFIED', txt)

    def test_approvals_cannot_mask_unlisted_changes(self):
        target = 'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt'
        self.write(target, 'intentional rule correction')
        self.write('data/ai/4p/buy-policy-v1.weights', 'unapproved')
        rc, txt = self.run_cli('--approve-path', target, '--reason', 'Intentional mechanic change')
        self.assertEqual(rc, 1, txt)
        self.assertIn('BLOCKED MODIFIED', txt)

    def test_no_reason_or_approving_unchanged_file_fails(self):
        target = 'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt'
        self.write(target, 'change')
        rc, txt = self.run_cli('--approve-path', target)
        self.assertEqual(rc, 2, txt)
        rc, txt = self.run_cli('--approve-path', 'data/ai/4p/buy-policy-v1.weights',
                               '--reason', 'Unchanged file should fail')
        self.assertEqual(rc, 2, txt)

    def test_approval_rejects_globs_paths_and_traversal(self):
        for name in ['../../data/evil.csv', '/data/file.csv', 'src/main/**/*.kt', 'data/../data/x.csv']:
            with self.subTest(name=name):
                with self.assertRaises(ValueError):
                    a03.validate_path(name)

    def test_build_gradle_change_detected_and_explicit_approval_works(self):
        self.write('build.gradle.kts', 'changed')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)
        rc, txt = self.run_cli('--approve-path', 'build.gradle.kts', '--reason', 'Review intentional build update')
        self.assertEqual(rc, 0, txt)

    def test_proposal_does_not_overwrite_baseline(self):
        target = 'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt'
        self.write(target, 'intentional rule correction')
        proposal = self.root / 'doc/a03-proposed-baseline.json'
        rc, txt = self.run_cli('--approve-path', target, '--reason', 'Approved code correction',
                               '--propose-baseline', str(proposal))
        self.assertEqual(rc, 0, txt)
        self.assertTrue(proposal.is_file())
        self.assertEqual(a03.read_manifest(self.manifest_path)['protected_files'][target], self.original[target])
        self.assertNotEqual(a03.read_manifest(proposal)['protected_files'][target], self.original[target])
        self.assertEqual(a03.read_manifest(proposal)['approved_protected_paths'], [target])

    def test_approval_is_review_only_without_proposal(self):
        target = 'src/main/kotlin/dugsolutions/leaf/v35/effect/handler/DrawEffectHandler.kt'
        self.write(target, 'intentional change')
        rc, txt = self.run_cli('--approve-path', target, '--reason', 'Explicit review only')
        self.assertEqual(rc, 0, txt)
        rc, txt = self.run_cli()
        self.assertEqual(rc, 1, txt)

    def test_symlink_cannot_hide_protected_file(self):
        target = self.root / 'data/Cultivation_Cards - Root.csv'
        target.unlink()
        target.symlink_to(self.root / 'bin/tests/test_example.py')
        rc, txt = self.run_cli()
        self.assertEqual(rc, 2, txt)
        self.assertIn('symlink', txt)


if __name__ == '__main__':
    unittest.main()
