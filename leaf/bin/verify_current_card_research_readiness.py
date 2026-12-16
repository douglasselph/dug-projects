#!/usr/bin/env python3
"""NC-27: fail-closed mechanical-to-research v38 verification.

Uses the existing two-question v38 launcher (which compiles once, then uses
isolated Java processes); validates the results with the existing evidence
reader. This is a FUNCTIONAL gate, never a certification of card balance.
"""
from __future__ import annotations

import argparse
from datetime import datetime
import importlib.machinery
import importlib.util
import io
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'bin'))
import audit_authoritative_cards as card_audit
import plant_question_evidence as evidence
from lib import research_ruleset_provenance as provenance

SUITES = ('test', 'integrationTest', 'simulationTest')
PILOT = ROOT / 'bin/verify_v38_question_runner'


class ReadinessError(ValueError):
    pass


def archive_entries(path: Path) -> dict[str, bytes]:
    try:
        return evidence.entries(path.read_bytes())
    except (OSError, tarfile.TarError, ValueError) as exc:
        raise ReadinessError(f'cannot read {path}: {exc}') from exc


def archive_member(members: dict[str, bytes], suffix: str) -> bytes:
    matches = [value for name, value in members.items() if name.lstrip('./') == suffix]
    if len(matches) != 1:
        raise ReadinessError(f'expected exactly one {suffix!r}, found {len(matches)}')
    return matches[0]


def parse_properties(raw: bytes) -> dict[str, str]:
    result = {}
    for line in raw.decode('utf8').splitlines():
        if '=' in line:
            key, value = line.split('=', 1)
            result[key] = value
    return result


def validate_mechanical(path: Path, root: Path = ROOT) -> dict:
    """Read-only verification of a *completed* NC-25/26 archive.

    The archive demonstrates a test result for its recorded Git state and
    inputs; it cannot establish equality of uncommitted Kotlin files.
    """
    members = archive_entries(path)
    run = parse_properties(archive_member(members, 'run.txt'))
    if run.get('overall_status') != 'PASS' or run.get('catalog_audit_status') != '0' or run.get('gradle_exit_status') != '0':
        raise ReadinessError('mechanical gate did not report PASS for catalog and Gradle')
    if set(run.get('gradle_tasks', '').split()) != set(SUITES):
        raise ReadinessError('mechanical gate did not run the required three suites')
    manifest = json.loads(archive_member(members, 'card-catalog-manifest.json'))
    current = card_audit.build_manifest(root)
    if manifest.get('catalog_set_fingerprint') != current['catalog_set_fingerprint'] or manifest.get('catalog_sha256') != current['catalog_sha256']:
        raise ReadinessError('mechanical gate used stale/different official card CSVs; rerun it')
    totals = {}
    import xml.etree.ElementTree as ET
    for suite in SUITES:
        prefix = f'test-results/{suite}/TEST-'
        suite_files = [(name, raw) for name, raw in members.items() if name.lstrip('./').startswith(prefix) and name.endswith('.xml')]
        if not suite_files:
            raise ReadinessError(f'mechanical gate archive has no {suite} JUnit XML')
        counts = {'tests': 0, 'failures': 0, 'errors': 0, 'skipped': 0}
        for name, raw in suite_files:
            try:
                document = ET.fromstring(raw)
                for key in counts:
                    counts[key] += int(document.get(key, '0'))
            except (ET.ParseError, ValueError) as exc:
                raise ReadinessError(f'invalid JUnit XML {name}: {exc}') from exc
        if counts['tests'] == 0 or counts['failures'] or counts['errors']:
            raise ReadinessError(f'{suite} has missing/failing tests: {counts}')
        totals[suite] = counts
    git_head = run.get('git_head', 'unavailable')
    try:
        current_head = subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=root, text=True,
                                      stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        current_head = None
    if current_head and git_head != 'unavailable' and current_head != git_head:
        raise ReadinessError('mechanical gate Git HEAD differs from checkout; rerun it')
    return {
        'status': 'PASS_MECHANICAL_ONLY', 'verification_id': run.get('verification_id'),
        'git_head_at_test': git_head, 'git_dirty_at_test': run.get('git_dirty'),
        'current_git_head': current_head, 'catalog_set_fingerprint': current['catalog_set_fingerprint'],
        'suites': totals,
        'limitation': 'Uncommitted source parity and individual effect coverage are NOT proven by a green suite.',
    }


def plan_check() -> list[dict]:
    loader = importlib.machinery.SourceFileLoader('v38_question_pilot', str(PILOT))
    spec = importlib.util.spec_from_loader(loader.name, loader)
    module = importlib.util.module_from_spec(spec)
    loader.exec_module(module)
    return module.plan_check()


def validate_pilot(path: Path, current_ruleset: dict) -> dict:
    report = evidence.analyze(path.read_bytes())
    if report['ruleset_fingerprint'] != current_ruleset['fingerprint']:
        raise ReadinessError('two-question pilot ruleset does not match current Kotlin/data source; rerun pilot')
    for assessment in report['assessments']:
        primary = assessment['stages']['official_frozen']
        if primary['target_acquisition_observations'] == 0 or primary['target_effect_resolutions'] == 0:
            raise ReadinessError(
                f"{assessment['target']['title']}: official effect not purchased/resolved in "
                'the held-out pilot; evidence insufficient to verify effect exercise')
    return report


def run_pilot(logfile: Path) -> Path:
    """Existing runner is the sole owner of Gradle build and isolated JVMs."""
    command = [sys.executable, str(PILOT)]
    archive = None
    with logfile.open('w', encoding='utf8') as log:
        with subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE,
                              stderr=subprocess.STDOUT, text=True, bufsize=1) as proc:
            for line in proc.stdout:
                print(line, end='', flush=True)
                log.write(line)
                if line.startswith('UPLOAD THIS FILE: '):
                    archive = Path(line.removeprefix('UPLOAD THIS FILE: ').strip())
            rc = proc.wait()
    if rc != 0:
        raise ReadinessError(f'two-question runner failed (exit {rc}); see pilot.log')
    if archive is None or not archive.is_file():
        raise ReadinessError('two-question runner did not provide a verified output archive')
    return archive


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mechanical-archive', type=Path,
                        help='previous PASS archive from bin/verify_current_card_mechanics')
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument('--plan-only', action='store_true')
    modes.add_argument('--run', action='store_true')
    modes.add_argument('--pilot-archive', type=Path,
                       help='validate existing v38 two-question pilot without rerunning games')
    opts = parser.parse_args(argv)
    downloads = Path.home() / 'Downloads'
    downloads.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(prefix='leaf-card-research-', dir=downloads))
    result = {'schema': 'leaf-current-card-research-readiness-v1',
              'status': 'FAIL_INCOMPLETE',
              'scope': 'Functional v38 research verification, NOT an effect-balance verdict'}
    code = 1
    try:
        result['mechanical'] = validate_mechanical(opts.mechanical_archive) if opts.mechanical_archive else None
        if opts.mechanical_archive:
            result['mechanical_sha256'] = evidence.sha256(opts.mechanical_archive.read_bytes())
            if not opts.plan_only:
                shutil.copy2(opts.mechanical_archive, folder / 'source-mechanical.tgz')
        if not opts.plan_only and not result['mechanical']:
            raise ReadinessError('--mechanical-archive is required for a research acceptance run')
        plans = plan_check()
        result['plans'] = [{'question_id': p['question_id'], 'target': p['target']['title'],
                            'fingerprint': p['fingerprint']} for p in plans]
        current = provenance.collect('THREE_ENGAGEMENTS')
        result['ruleset_provenance'] = current
        if opts.plan_only:
            result['status'] = 'PREFLIGHT_ONLY_NOT_RESEARCH_VERIFIED'
            code = 0
        else:
            source = opts.pilot_archive if opts.pilot_archive else run_pilot(folder / 'pilot.log')
            report = validate_pilot(source, current)
            (folder / 'evidence.json').write_text(json.dumps(report, indent=2, sort_keys=True) + '\n')
            (folder / 'ASSESSMENT.md').write_text(evidence.markdown(report))
            shutil.copy2(source, folder / 'source-pilot.tgz')
            result['pilot_sha256'] = evidence.sha256(source.read_bytes())
            result['assessments'] = [{'card': q['target']['title'], 'status': q['assessment'],
                                      'effect_resolutions': q['stages']['official_frozen']['target_effect_resolutions']}
                                     for q in report['assessments']]
            result['status'] = 'PASS_FUNCTIONAL_RESEARCH_ONLY_NO_BALANCE_VERDICT'
            code = 0
    except (ReadinessError, evidence.EvidenceError, OSError, ValueError, KeyError, json.JSONDecodeError) as exc:
        result['error'] = str(exc)
        print('RESEARCH READINESS FAIL: ' + str(exc), file=sys.stderr)
    (folder / 'readiness.json').write_text(json.dumps(result, indent=2, sort_keys=True) + '\n')
    dest = downloads / f'leaf-current-card-research-readiness-{datetime.now().strftime("%Y%m%d-%H%M%S")}.tgz'
    with tarfile.open(dest, 'w:gz') as tar:
        for path in folder.iterdir():
            tar.add(path, arcname=path.name)
    with tarfile.open(dest, 'r:gz') as tar:
        if 'readiness.json' not in tar.getnames():
            print('archive verification failed', file=sys.stderr)
            return 1
    print(f'NC-27 RESEARCH READINESS: {result["status"]}')
    print(f'UPLOAD THIS FILE: {dest}')
    shutil.rmtree(folder)
    return code


if __name__ == '__main__':
    raise SystemExit(main())
