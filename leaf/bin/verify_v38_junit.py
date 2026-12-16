#!/usr/bin/env python3
"""Strict JUnit evidence gate for the adopted v38 full-game regression.

The six required dynamic cases, plus all ordinary tests, must pass. Only the
explicitly opt-in 3,000-game memory stress test may be skipped in the full
simulationTest group; no other skipped test is accepted.
"""

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MATRIX = {
    (players, structure)
    for players in (2, 3, 4)
    for structure in ("THREE_ENGAGEMENTS", "LEGACY_WHOLE_BATTLE")
}
CASE_RE = re.compile(
    r"^([234]) players / (THREE_ENGAGEMENTS|LEGACY_WHOLE_BATTLE) / standard 3-2-2$"
)
TARGET_CLASS = "V38BattleStructureFullGameRegressionTest"
OPT_IN_SKIP = (
    "dugsolutions.leaf.simulation.v35.experiment.baseline.BaselineLongRunMemoryTest",
    "three thousand successive games do not demonstrate unbounded retained heap()",
)


def load_cases(directory):
    """Return individual JUnit test cases, not counters taken on faith from XML."""
    directory = Path(directory)
    paths = sorted(directory.rglob("*.xml")) if directory.is_dir() else []
    if not paths:
        raise ValueError(f"No JUnit XML reports found in {directory}")
    cases = []
    for path in paths:
        try:
            tree = ET.parse(path)
        except ET.ParseError as exc:
            raise ValueError(f"Invalid JUnit XML at {path}: {exc}") from exc
        for case in tree.getroot().iter("testcase"):
            problems = [child.tag for child in case if child.tag in ("failure", "error", "skipped")]
            cases.append({
                "class": case.get("classname", ""),
                "name": case.get("name", ""),
                "status": "FAIL" if any(x in problems for x in ("failure", "error")) else
                          "SKIP" if "skipped" in problems else "PASS",
                "problems": problems,
                "xml": str(path),
            })
    if not cases:
        raise ValueError(f"No JUnit testcase elements in {directory}")
    return cases


def evaluate(targeted_dir, full_dir):
    errors = []
    counts = {}
    matrix = {}
    for label, path in (("targeted", targeted_dir), ("test", full_dir / "test"),
                        ("integrationTest", full_dir / "integrationTest"),
                        ("simulationTest", full_dir / "simulationTest")):
        try:
            cases = load_cases(path)
        except ValueError as exc:
            errors.append(f"{label}: {exc}")
            continue
        allowed_skip = lambda c: (
            label == "simulationTest" and c["status"] == "SKIP" and
            (c["class"], c["name"]) == OPT_IN_SKIP
        )
        counts[label] = {
            "cases": len(cases),
            "passed": sum(c["status"] == "PASS" for c in cases),
            "expected_stress_skipped": sum(allowed_skip(c) for c in cases),
            "failed_or_unexpected_skipped": sum(c["status"] != "PASS" and not allowed_skip(c) for c in cases),
        }
        for case in cases:
            if case["status"] != "PASS" and not allowed_skip(case):
                errors.append(f"{label}: {case['class']}.{case['name']} is {case['problems']} ({case['xml']})")
        if label == "targeted":
            v38 = [c for c in cases if TARGET_CLASS in c["class"]]
            for case in v38:
                match = CASE_RE.fullmatch(case["name"])
                if match is None:
                    errors.append(f"Unexpected v38 test name: {case['name']!r}")
                    continue
                key = (int(match.group(1)), match.group(2))
                if key in matrix:
                    errors.append(f"Duplicate v38 case: {key}")
                matrix[key] = case["status"]
            for missing in sorted(MATRIX - matrix.keys()):
                errors.append(f"Missing required v38 case: {missing}")
            for extra in sorted(matrix.keys() - MATRIX):
                errors.append(f"Unexpected v38 case: {extra}")
            if len(v38) != 6:
                errors.append(f"Expected 6 v38 JUnit cases; found {len(v38)}")
    return {
        "gate": "PASS" if not errors else "FAIL",
        "counts": counts,
        "matrix": [
            {"players": p, "structure": s, "status": matrix.get((p, s), "NOT_RUN")}
            for p, s in sorted(MATRIX)
        ],
        "errors": errors,
    }


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--targeted-dir", type=Path, required=True)
    parser.add_argument("--full-dir", type=Path, required=True)
    parser.add_argument("--json", type=Path)
    args = parser.parse_args(argv)
    report = evaluate(args.targeted_dir, args.full_dir)
    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print(f"V38 regression gate: {report['gate']}")
    for label, c in report["counts"].items():
        print(f"  {label}: {c['passed']}/{c['cases']} passing, "
              f"{c['expected_stress_skipped']} opt-in stress skipped, "
              f"{c['failed_or_unexpected_skipped']} failed/unexpected skipped")
    for case in report["matrix"]:
        print(f"  {case['players']} players / {case['structure']}: {case['status']}")
    if report["errors"]:
        print("Failures and missing evidence:", file=sys.stderr)
        for error in report["errors"]:
            print(f"  - {error}", file=sys.stderr)
    return 0 if report["gate"] == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
