#!/usr/bin/env python3
"""Check exact selected JUnit suite evidence, rather than trusting Gradle exit alone."""
from __future__ import annotations
import argparse
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

EXPECTED = {
    'test': {'dugsolutions.leaf.v35.game.round.V38MainOnlyRuntimeTest': 2},
    'simulationTest': {
        'dugsolutions.leaf.simulation.v35.experiment.battlepacing.BattleStructureRoutingTest': 4,
        'dugsolutions.leaf.simulation.v35.experiment.battlepacing.V38DefaultFullGameRoutingTest': 1,
        'dugsolutions.leaf.simulation.v35.experiment.battlepacing.V38BattleStructureFullGameRegressionTest': 6,
        'dugsolutions.leaf.simulation.v35.experiment.battlepacing.ThreeEngagementBattleTest': 7,
    },
}


def assessment(result_root: Path, exit_codes: dict[str, int]) -> tuple[bool, list[str]]:
    problems = []
    lines = []
    for task, expected in EXPECTED.items():
        suite_root = result_root / task
        found = {}
        for xml_file in suite_root.glob('TEST-*.xml'):
            try:
                suite = ET.parse(xml_file).getroot()
            except ET.ParseError as exc:
                problems.append(f'{task}: invalid JUnit XML {xml_file}: {exc}')
                continue
            name = suite.get('name', '')
            if name in found:
                problems.append(f'{task}: duplicate JUnit suite {name}')
            found[name] = suite
        if exit_codes.get(task) != 0:
            problems.append(f'{task}: Gradle returned {exit_codes.get(task)}')
        for name, minimum in expected.items():
            suite = found.get(name)
            if suite is None:
                problems.append(f'{task}: missing suite {name}')
                continue
            tests = int(suite.get('tests', 0))
            failures = int(suite.get('failures', 0))
            errors = int(suite.get('errors', 0))
            skipped = int(suite.get('skipped', 0))
            lines.append(f'{task} {name}: {tests} cases, {failures} failures, {errors} errors, {skipped} skipped')
            if tests < minimum or failures or errors or skipped:
                problems.append(f'{task}: failed/incomplete {name}')
    lines += problems
    return (not problems), lines


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('results', type=Path)
    parser.add_argument('--test-exit', type=int, required=True)
    parser.add_argument('--simulation-exit', type=int, required=True)
    args = parser.parse_args()
    passed, lines = assessment(args.results, {'test': args.test_exit, 'simulationTest': args.simulation_exit})
    for line in lines:
        print(line)
    print('V38-6 main-only runtime verification: ' + ('PASS' if passed else 'FAIL'))
    return 0 if passed else 1


if __name__ == '__main__':
    sys.exit(main())
