"""Small acceptance gate tests; does not require Gradle or the Kotlin runtime."""
import importlib.util
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET

MODULE = Path(__file__).resolve().parents[1] / 'lib' / 'v38_main_runtime_assess.py'
spec = importlib.util.spec_from_file_location('v38_main_runtime_assess', MODULE)
assessor = importlib.util.module_from_spec(spec)
spec.loader.exec_module(assessor)


class MainRuntimeAssessmentTest(unittest.TestCase):
    def write_expected(self, root, skipped=False):
        for task, suites in assessor.EXPECTED.items():
            directory = root / task
            directory.mkdir(parents=True, exist_ok=True)
            for name, tests in suites.items():
                attrs = dict(name=name, tests=str(tests), failures='0', errors='0',
                             skipped='1' if skipped and 'ThreeEngagementBattleTest' in name else '0')
                ET.ElementTree(ET.Element('testsuite', attrs)).write(directory / f'TEST-{name}.xml')

    def test_complete_successful_two_task_matrix_passes(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.write_expected(root)
            passed, _ = assessor.assessment(root, {'test': 0, 'simulationTest': 0})
            self.assertTrue(passed)

    def test_missing_suite_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.write_expected(root)
            target = root / 'test' / 'TEST-dugsolutions.leaf.v35.game.round.V38MainOnlyRuntimeTest.xml'
            target.unlink()
            passed, messages = assessor.assessment(root, {'test': 0, 'simulationTest': 0})
            self.assertFalse(passed)
            self.assertTrue(any('missing suite' in msg for msg in messages))

    def test_unexpected_skip_and_gradle_failure_fail(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.write_expected(root, skipped=True)
            passed, messages = assessor.assessment(root, {'test': 1, 'simulationTest': 0})
            self.assertFalse(passed)
            self.assertTrue(any('skipped' not in msg for msg in messages))

    def test_missing_all_results_does_not_pass(self):
        with tempfile.TemporaryDirectory() as temp:
            passed, _ = assessor.assessment(Path(temp), {'test': 0, 'simulationTest': 0})
            self.assertFalse(passed)


if __name__ == '__main__':
    unittest.main()
