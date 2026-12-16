#!/usr/bin/env python3
"""Replay a saved v38 competitive cohort to see ACTUAL alternatives to suppressed Root Four More.

This is a diagnostic, not an effect-only causal comparison or a new balance result.
The archived official Buy weights are reused; only a small fresh, targeted-
suppression evaluation is run, with opt-in Human Baseline Main Action tracing.
"""
from __future__ import annotations

import argparse
from collections import Counter
import csv
from datetime import datetime
import hashlib
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import tarfile

ROOT = Path(__file__).resolve().parents[1]
MAIN = "dugsolutions.leaf.simulation.v35.experiment.card.R3APlantScreenMainKt"
TARGET = "Root_05_02"
PREFIX = "TRACE_SUPPRESSED_MAIN"
COLUMNS = ("matchup", "sample", "targetSeat", "seed", "player", "round", "remaining",
           "selected", "selectedScore", "suppressedScore", "drawScore", "nextDie",
           "expectedDrawPips", "possibleOfficialRaisePips", "allMainScores")
WEIGHTS = ("stages/official-targeted-train/champion.weights",
           "stages/official-unrestricted-train/champion.weights")


def load_reference(archive: Path):
    """Read only named members; never extract arbitrary tar paths."""
    with tarfile.open(archive, "r:gz") as tf:
        def read(name):
            member = tf.getmember(name)
            if not member.isfile() or member.size > 2_000_000:
                raise ValueError(f"Invalid archive member: {name}")
            return tf.extractfile(member).read()

        manifest = json.loads(read("manifest.json"))
        stage = json.loads(read("stages/frozen-suppressed/stage-identity.json"))
        weights = [read(name) for name in WEIGHTS]
    if manifest.get("schema") != "v38-competitive-sensitivity-v1":
        raise ValueError("Not a v38 competitive-sensitivity archive")
    if manifest.get("options", {}).get("battle_structure") != "THREE_ENGAGEMENTS":
        raise ValueError("Archive does not use v38 Three Engagements")
    cmd = stage.get("command", [])
    flags = {s.split("=", 1)[0]: s.split("=", 1)[1] for s in cmd[2:] if "=" in s}
    if (cmd[:2] != ["bin/lib/run_simulation_java", MAIN] or
        flags.get("--phase") != "evaluate" or
        flags.get("--target-id") != TARGET or
        flags.get("--effect-variant") != "effect:RESEARCH_NO_EFFECT" or
        flags.get("--effect-audience") != "targeted" or
        flags.get("--battle-structure") != "THREE_ENGAGEMENTS" or
        flags.get("--grove", "").split(",").count(TARGET) != 1):
        raise ValueError("Archived stage is not one-sided suppressed Root Four More evaluation")
    if not all(weights):
        raise ValueError("Empty archived Buy-policy weights")
    return manifest, cmd, weights


def replay_command(original, folder: Path, games: int) -> list[str]:
    if games < 1 or games > 256:
        raise ValueError("Diagnostic games must be between 1 and 256")
    new = {"--output-dir": str(folder), "--targeted": str(folder / "targeted.weights"),
           "--unrestricted": str(folder / "unrestricted.weights"), "--holdout-games": str(games),
           "--fingerprint": hashlib.sha256((str(folder) + str(games)).encode()).hexdigest()}
    args = []
    for arg in original[2:]:
        key = arg.split("=", 1)[0]
        args.append(f"{key}={new[key]}" if key in new else arg)
    if any(not any(arg.startswith(key + "=") for arg in args) for key in new):
        raise ValueError("Archived command is missing required replay arguments")
    return [str(ROOT / "bin/lib/run_simulation_java"), MAIN, *args]


def parse_trace(lines: list[str]) -> list[dict]:
    current_game = {}
    records = []
    for line in lines:
        if line.startswith("TRACE_SUPPRESSED_GAME\t"):
            current_game = parse_fields(line)
        elif line.startswith(PREFIX + "\t"):
            if not current_game:
                raise ValueError("Suppressed action record lacks game marker")
            fields = parse_fields(line)
            row = {key: fields.get(key, current_game.get(key, "")) for key in COLUMNS}
            if not row["selected"] or not row["suppressedScore"]:
                raise ValueError("Incomplete suppressed-action trace")
            records.append(row)
    return records


def parse_fields(line):
    return dict(part.split("=", 1) for part in line.rstrip("\n").split("\t")[1:] if "=" in part)


def run(args):
    archive = args.archive.resolve()
    manifest, original, weight_data = load_reference(archive)
    current_grove = [card.strip() for card in next(
        flag.split("=", 1)[1] for flag in original if flag.startswith("--grove=")).split(",")]
    if args.plan:
        print(json.dumps({"status": "PLAN_ONLY", "archive": str(archive),
                          "games_per_matchup": args.games, "ruleset": "THREE_ENGAGEMENTS",
                          "target": TARGET, "grove": current_grove,
                          "outputs": ["selected Main actions", "competing scores", "Draw expected pips"],
                          "causal_claim": "NONE"}, indent=2))
        return 0

    if not args.no_build:
        subprocess.run(["./gradlew", "--no-daemon", "writeSimulationRuntimeClasspath"],
                       cwd=ROOT, check=True)
    elif not (ROOT / "build/simulation-runtime-classpath.txt").is_file():
        raise RuntimeError("Missing classpath; run without --no-build first")

    stamp = datetime.now().strftime("%Y%m%d-%H%M%S-%f")
    run_id = hashlib.sha256(archive.read_bytes()).hexdigest()[:12]
    folder = ROOT / "output/experiments/v38-suppressed-alternatives" / f"{run_id}-{stamp}"
    folder.mkdir(parents=True)
    for name, content in zip(("targeted.weights", "unrestricted.weights"), weight_data):
        (folder / name).write_bytes(content)
    command = replay_command(original, folder, args.games)
    (folder / "diagnostic-identity.json").write_text(json.dumps({
        "source_archive_sha256": hashlib.sha256(archive.read_bytes()).hexdigest(),
        "source_manifest": manifest, "command": command,
        "label": "OBSERVATIONAL_DIAGNOSTIC_NOT_CAUSAL_EVIDENCE"
    }, indent=2) + "\n")
    env = dict(os.environ)
    env["LEAF_TRACE_SUPPRESSED_PLANT_ALTERNATIVES"] = TARGET
    print(f"REPLAY {args.games} games per matchup under suppressed {TARGET}", flush=True)
    with (folder / "console.log").open("w") as output:
        proc = subprocess.Popen(command, cwd=ROOT, env=env, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, text=True, bufsize=1)
        lines = []
        for line in proc.stdout:
            print(line, end="", flush=True)
            output.write(line)
            if line.startswith((PREFIX + "\t", "TRACE_SUPPRESSED_GAME\t")):
                lines.append(line)
        exit_code = proc.wait()
    observations = parse_trace(lines)
    with (folder / "alternatives.tsv").open("w", newline="") as f:
        out = csv.DictWriter(f, delimiter="\t", fieldnames=COLUMNS)
        out.writeheader()
        out.writerows(observations)
    counts = dict(sorted(Counter(row["selected"] for row in observations).items()))
    overview = {"status": "OBSERVATIONAL_DIAGNOSTIC" if exit_code == 0 else "REPLAY_FAILED",
                "source_archive": archive.name, "exit_code": exit_code,
                "games_per_matchup": args.games, "suppressed_opportunities_with_main_choice": len(observations),
                "actual_substitute_action_counts": counts,
                "note": "Counts reflect situations where suppressed Root Four More was a legal Main choice; "
                        "they do not identify counterfactual official-state action replacements."}
    (folder / "summary.json").write_text(json.dumps(overview, indent=2) + "\n")
    dest = Path.home() / "Downloads"
    dest.mkdir(exist_ok=True)
    result = dest / f"leaf-v38-root-four-more-alternatives-{run_id}-{stamp}.tgz"
    with tarfile.open(result, "w:gz") as tf:
        for name in ("diagnostic-identity.json", "console.log", "holdout.tsv", "alternatives.tsv", "summary.json"):
            path = folder / name
            if path.exists():
                tf.add(path, arcname=name)
    print(json.dumps(overview, indent=2), flush=True)
    print("UPLOAD THIS FILE: " + str(result), flush=True)
    return 0 if exit_code == 0 else 1


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--archive", required=True, type=Path,
                   help="Completed 128-game A2 competitive-sensitivity evidence archive")
    p.add_argument("--games", default=32, type=int, help="Held-out games per matchup (default: 32)")
    p.add_argument("--plan", action="store_true")
    p.add_argument("--no-build", action="store_true")
    args = p.parse_args()
    try:
        return run(args)
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError, RuntimeError) as exc:
        p.error(str(exc))


if __name__ == "__main__":
    raise SystemExit(main())
