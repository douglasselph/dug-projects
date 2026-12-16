"""NC-27 preflight and evidence fail-closed tests (no Gradle or JVM)."""
import importlib.util
import io
import json
from pathlib import Path
import tarfile
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('current_card_readiness', ROOT/'bin/verify_current_card_research_readiness.py')
r = importlib.util.module_from_spec(spec)
spec.loader.exec_module(r)


def archive(files):
    out = io.BytesIO()
    with tarfile.open(fileobj=out, mode='w:gz') as tar:
        for name, data in files.items():
            payload = data if isinstance(data, bytes) else data.encode()
            item = tarfile.TarInfo(name)
            item.size = len(payload)
            tar.addfile(item, io.BytesIO(payload))
    return out.getvalue()


def fixture(suite_status=None, fingerprint=None):
    suite_status = suite_status or {}
    manifest = r.card_audit.build_manifest(ROOT)
    if fingerprint is not None:
        manifest['catalog_set_fingerprint'] = fingerprint
    files = {
        './run.txt': ('overall_status=PASS\ncatalog_audit_status=0\ngradle_exit_status=0\n'
                      'gradle_tasks=test integrationTest simulationTest\n'
                      'verification_id=smoke\ngit_head=unavailable\ngit_dirty=yes-or-unavailable\n'),
        './card-catalog-manifest.json': json.dumps(manifest),
    }
    for suite in r.SUITES:
        status = suite_status.get(suite, {})
        files[f'./test-results/{suite}/TEST-Foo.xml'] = (
            f'<testsuite tests="1" failures="{status.get("failures", 0)}" '
            f'errors="{status.get("errors", 0)}" skipped="{status.get("skipped", 0)}"/>')
    return archive(files)


class CurrentCardResearchReadinessTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.path = Path(self.tmp.name)/'mechanical.tgz'

    def test_mechanical_pass_checks_actual_junit_and_catalog(self):
        self.path.write_bytes(fixture({'simulationTest': {'skipped': 1}}))
        result = r.validate_mechanical(self.path, ROOT)
        self.assertEqual(result['status'], 'PASS_MECHANICAL_ONLY')
        self.assertEqual(result['suites']['simulationTest']['skipped'], 1)
        self.assertEqual(set(result['suites']), set(r.SUITES))

    def test_cannot_pass_with_failing_junit(self):
        self.path.write_bytes(fixture({'integrationTest': {'failures': 1}}))
        with self.assertRaisesRegex(r.ReadinessError, 'missing/failing'):
            r.validate_mechanical(self.path, ROOT)

    def test_cannot_pass_with_old_catalog(self):
        self.path.write_bytes(fixture(fingerprint='obsolete'))
        with self.assertRaisesRegex(r.ReadinessError, 'stale/different'):
            r.validate_mechanical(self.path, ROOT)

    def test_missing_suite_fails_closed(self):
        self.path.write_bytes(fixture())
        self.path.write_bytes(archive({k: v for k, v in r.archive_entries(self.path).items()
                                       if '/simulationTest/' not in k}))
        with self.assertRaisesRegex(r.ReadinessError, 'no simulationTest'):
            r.validate_mechanical(self.path, ROOT)

    def test_research_pilot_must_exercise_official_effect(self):
        current = {'fingerprint': 'current'}
        assessment = {'target': {'title': 'Root Four More'}, 'stages':
            {'official_frozen': {'target_acquisition_observations': 1, 'target_effect_resolutions': 0}}}
        self.path.write_bytes(b'pilot fake bytes')
        with patch.object(r.evidence, 'analyze', return_value={
            'ruleset_fingerprint': 'current', 'assessments': [assessment]}):
            with self.assertRaisesRegex(r.ReadinessError, 'not purchased/resolved'):
                r.validate_pilot(self.path, current)
            assessment['stages']['official_frozen']['target_effect_resolutions'] = 2
            self.assertEqual(r.validate_pilot(self.path, current)['assessments'][0], assessment)
        with patch.object(r.evidence, 'analyze', return_value={
            'ruleset_fingerprint': 'old', 'assessments': [assessment]}):
            with self.assertRaisesRegex(r.ReadinessError, 'ruleset does not match'):
                r.validate_pilot(self.path, current)


if __name__ == '__main__':
    unittest.main()
