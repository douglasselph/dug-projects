#!/usr/bin/env python3
"""A2: force matched legal Root Four More activations, never a balance verdict.

Compiles simulation classes ONCE, then invokes ONE direct-Java experiment JVM.
Creates one upload-ready archive under ~/Downloads (also on verification failure).
"""

import argparse
import csv
import datetime as dt
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tarfile

ROOT = Path(__file__).resolve().parent.parent
SCENARIOS = {
    "raise4_turns_loss_to_win": (2, 5),
    "only_raise20_turns_loss_to_win": (2, 9),
    "raise20_forces_tie": (2, 20),
    "capped_raises_no_value": (20, 19),
}
CONDITIONS = {
    "OFFICIAL": "RAISE_DIE_PLUS_4",
    "SUPPRESSED": "RESEARCH_NO_EFFECT",
    "RAISE_20": "RESEARCH_RAISE_DIE_PLUS_20",
}
COLUMNS = [
    "scenario", "condition", "pre_state", "before", "after", "effect",
    "resolutions", "actual_pips", "own_total", "opposing_total", "winner",
    "strike_vp", "wounded_opponents", "actor_wounded", "immediate_vp",
]


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def validate(rows):
    """Validate the recorded *actual* effect/Strike outputs, not the policy's intentions."""
    if len(rows) != len(SCENARIOS) * len(CONDITIONS):
        raise ValueError(f"Expected exactly 12 records, found {len(rows)}")
    observed = {}
    for row in rows:
        scenario, condition = row["scenario"], row["condition"]
        if scenario not in SCENARIOS or condition not in CONDITIONS:
            raise ValueError(f"Unexpected scenario/condition: {scenario}/{condition}")
        key = (scenario, condition)
        if key in observed:
            raise ValueError(f"Duplicate record: {key}")
        observed[key] = row
        own, opposing = SCENARIOS[scenario]
        target = min(20, own + (4 if condition == "OFFICIAL" else 20 if condition == "RAISE_20" else 0))
        expected_pips = target - own
        if row["effect"] != CONDITIONS[condition]:
            raise ValueError(f"Wrong effective effect: {key}: {row['effect']}")
        for field, expected in {
            "before": own, "after": target, "resolutions": 1,
            "actual_pips": expected_pips, "own_total": target,
            "opposing_total": opposing, "immediate_vp": 0,
        }.items():
            if int(row[field]) != expected:
                raise ValueError(f"{key}: {field}={row[field]} (expected {expected})")
        # The rules' every-player-tied exception is handled for this two-player cohort.
        wins = target > opposing
        if row["winner"].lower() != str(wins).lower():
            raise ValueError(f"Wrong winner: {key}")
        wounded = 1 if wins and (target - opposing >= 5) else 0
        vp = (2 + wounded) if wins else 0
        actor_wounded = not wins and (opposing - target >= 5)
        if row["actor_wounded"].lower() != str(actor_wounded).lower():
            raise ValueError(f"Wrong actor Wound: {key}")
        if int(row["wounded_opponents"]) != wounded or int(row["strike_vp"]) != vp:
            raise ValueError(f"Wrong wound/Strike VP: {key}")
    for name in SCENARIOS:
        group = [observed[(name, kind)] for kind in CONDITIONS]
        if len({r["pre_state"] for r in group}) != 1:
            raise ValueError(f"State is not paired: {name}")
        if not group[0]["pre_state"].startswith("v38|Root_05_02|"):
            raise ValueError(f"State fingerprint isn't current v38: {name}")
    if observed[("raise4_turns_loss_to_win", "OFFICIAL")]["winner"] != "true":
        raise ValueError("Official effect failed to flip the controlled loss to win")
    if observed[("only_raise20_turns_loss_to_win", "RAISE_20")]["winner"] != "true":
        raise ValueError("Amplified non-VP effect failed to flip the controlled loss to win")
    if int(observed[("capped_raises_no_value", "RAISE_20")]["actual_pips"]) != 0:
        raise ValueError("Capped die gained unexpected pips")
    return {
        "status": "PASS_MECHANICAL_MATCHED_STATE_ONLY",
        "rows": len(rows), "scenarios": len(SCENARIOS),
        "interpretation": "Forced local effect and immediate Strike consequences only; no full-game win probabilities, buy valuation, or dominance claim",
    }


def run_logged(cmd, log):
    with Path(log).open("a", encoding="utf-8") as out:
        out.write("COMMAND: " + " ".join(map(str, cmd)) + "\n")
        out.flush()
        proc = subprocess.run(cmd, cwd=ROOT, stdout=out, stderr=subprocess.STDOUT, check=False)
        out.write(f"EXIT: {proc.returncode}\n")
        if proc.returncode != 0:
            raise RuntimeError(f"Command failed ({proc.returncode}): {' '.join(map(str, cmd))}; see {log}")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--plan", action="store_true", help="Print the exact 12-row controlled matrix")
    mode.add_argument("--run", action="store_true", help="Compile once and run direct Java; archive evidence")
    args = ap.parse_args(argv)
    if args.plan:
        print("A2 forced v38 Root Four More: 4 fixed Battle states x 3 target-seat effects")
        for name, (own, opponent) in SCENARIOS.items():
            print(f"  {name}: own D20={own}, opposing D20={opponent} -> {', '.join(CONDITIONS)}")
        print("Only the single target Plant activation is forced. Other dice, positions and decisions are fixed.")
        print("No full-game matchups, strategy search, confidence interval or balance verdict.")
        return 0

    now = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d-%H%M%S-%f")
    work = ROOT / "output" / "experiments" / "v38-forced-root-four-more" / now
    work.mkdir(parents=True, exist_ok=False)
    log, tsv = work / "run.log", work / "matched_effects.tsv"
    assessment = {"status": "FAIL_INCOMPLETE", "reason": "Not run"}
    try:
        run_logged(["./gradlew", "--no-daemon", "simulationTest", "--tests",
                    "*ForcedRootFourMoreExperimentTest", "writeSimulationRuntimeClasspath"], log)
        run_logged([
            "bin/lib/run_simulation_java",
            "dugsolutions.leaf.simulation.v35.experiment.cardbalance.ForcedRootFourMoreMainKt",
            "--out", str(tsv),
        ], log)
        with tsv.open(newline="", encoding="utf-8") as f:
            reader = csv.DictReader(f, delimiter="\t")
            if reader.fieldnames != COLUMNS:
                raise ValueError(f"TSV contract mismatch: {reader.fieldnames}")
            assessment = validate(list(reader))
    except Exception as exc:
        assessment = {"status": "FAIL_INCOMPLETE", "reason": str(exc)}
    finally:
        (work / "assessment.json").write_text(json.dumps(assessment, indent=2, sort_keys=True) + "\n")
        sources = [
            ROOT / "data" / "Cultivation_Cards - Root.csv",
            ROOT / "data" / "Cultivation_Cards - VF.csv",
            ROOT / "data" / "Round_Cards.csv",
            ROOT / "data" / "Wisp_Cards.csv",
            ROOT / "src" / "simulation" / "kotlin" / "dugsolutions" / "leaf" / "simulation" / "v35" / "experiment" / "cardbalance" / "ForcedRootFourMoreMain.kt",
        ]
        def git(*cmd):
            p = subprocess.run(["git", *cmd], cwd=ROOT, capture_output=True, text=True, check=False)
            return p.stdout.strip() if p.returncode == 0 else "unavailable"
        manifest = {
            "timestamp_utc": now,
            "git_head": git("rev-parse", "HEAD"),
            "git_status": git("status", "--porcelain"),
            "battle_structure": "THREE_ENGAGEMENTS",
            "round_setup": "3/2/2",
            "policy": "forced first Hand die, no action selection/learning",
            "provenance_sha256": {str(p.relative_to(ROOT)): sha(p) for p in sources if p.exists()},
        }
        (work / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n")
        downloads = Path.home() / "Downloads"
        downloads.mkdir(parents=True, exist_ok=True)
        archive = downloads / f"leaf-v38-forced-root-four-more-{now}.tgz"
        with tarfile.open(archive, "w:gz") as tf:
            for file in sorted(work.iterdir()):
                tf.add(file, arcname=file.name)
        print(f"STATUS: {assessment['status']}")
        print(f"UPLOAD THIS FILE: {archive}")
    return 0 if assessment["status"] == "PASS_MECHANICAL_MATCHED_STATE_ONLY" else 1


if __name__ == "__main__":
    sys.exit(main())
