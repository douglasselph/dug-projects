#!/usr/bin/env python3
"""File-driven opening personalities (Playground PG-07b.2): make a v3 profile from a dice-development weight.

A v3 profile is HB-v39-02-C whose ordinary dice development (buy.die_per_lift_pip and buy.die_per_pip_below_target)
counts `dice_development_weight` times as much in Cultivation before the first Battle. Only that number changes play.
See doc/playground/OPENING_PROFILES.md. Commands (run from leaf/):

  bin/opening_profile.py create --weight 1.15 --out data/players/opening/opening-dice-115.properties
      Write one profile, binding the current v3 sources by SHA-256. Never overwrites a file. Register a selected one
      with: python3 bin/human_baseline_candidate.py register <NAME> <C's record> --parent HB-v39-02-C --opening <file>

  bin/opening_profile.py sweep --weights 1.00,1.05,1.10 --dir output/playground/<sweep>
      A development sweep in one new folder: a profile per weight, a development registry (provisional candidates
      ODW-<rules>-A, -B, ... in weight order, parent HB-v39-02-C) and one experimental roster per weight with the
      candidate, HB-v39-02-C and GF-v39-02-A. Nothing under data/ changes. Prints the challenge commands.

A second strength needs no code change: another weight is another file, read by the same loader.
"""
from __future__ import annotations

import argparse
import datetime as _dt
import hashlib
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = "src/simulation/kotlin/dugsolutions/leaf/simulation/v35/playground/opening/"
# Must equal OpeningProfileV3.CODE, in order.
CODE = [SOURCE + "OpeningProfileV3.kt", SOURCE + "OpeningBuyRouter.kt"]
SCOPE = "cultivation-before-first-battle"
REGISTRY = "data/players/reference-players.properties"
PARENT = "HB-v39-02-C"
OPPONENTS = ["HB-v39-02-C", "GF-v39-02-A"]
DEV_PREFIX = "ODW"


class ProfileError(Exception):
    pass


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def parse_weight(text: str) -> float:
    try:
        weight = float(text)
    except ValueError:
        raise ProfileError(f"weight {text!r} is not a number") from None
    if not math.isfinite(weight) or weight <= 0:
        raise ProfileError(f"weight must be finite and positive, not {text}")
    return weight


def weight_label(weight: float) -> str:
    """1.15 -> '115', 0.9 -> '090'."""
    return f"{round(weight * 100):03d}"


def read_registry(root: Path, path: str = REGISTRY) -> dict[str, dict[str, str]]:
    entries: dict[str, dict[str, str]] = {}
    for raw in (root / path).read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        key, _, value = line.partition("=")
        name, _, field = key.strip().partition(".")
        entries.setdefault(name, {})[field] = value.strip()
    return entries


def profile_text(root: Path, weight: float, rules: str, profile_id: str, description: str) -> str:
    hashes = []
    for source in CODE:
        file = root / source
        if not file.is_file():
            raise ProfileError(f"source {source} not found")
        hashes.append(sha256(file))
    return "\n".join([
        f"# leaf-opening-profile-v3 rules={rules}",
        f"# Opening personality (PG-07b.2): {PARENT} with ordinary dice development x {weight:g} in Cultivation before",
        "# the first Battle (buy.die_per_lift_pip and buy.die_per_pip_below_target only). Written by",
        "# bin/opening_profile.py; never edit: a new weight is a new file. See doc/playground/OPENING_PROFILES.md.",
        f"id={profile_id}",
        f"description={description}",
        f"scope={SCOPE}",
        f"dice_development_weight={weight:g}",
        "code=" + ",".join(CODE),
        "code_sha256=" + ",".join(hashes),
        "",
    ])


def create(root: Path, weight: float, out: Path, profile_id: str | None = None, description: str | None = None,
           rules: str | None = None) -> Path:
    out = out if out.is_absolute() else root / out
    try:
        out.resolve().relative_to(root.resolve())
    except ValueError:
        raise ProfileError(f"the profile must live inside the checkout: {out}") from None
    if out.exists():
        raise ProfileError(f"{out} exists; a profile file is never overwritten (choose a new file and name)")
    rules = rules or read_registry(root)[PARENT]["rules"]
    label = weight_label(weight)
    text = profile_text(root, weight, rules, profile_id or f"opening-dice-{label}",
                        description or f"Opening Buy with {weight:g} relative dice development")
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    return out


def sweep(root: Path, weights: list[float], folder: Path, today: str | None = None) -> list[dict[str, str]]:
    folder = folder if folder.is_absolute() else root / folder
    rel = folder.resolve().relative_to(root.resolve()).as_posix()
    if folder.exists() and any(folder.iterdir()):
        raise ProfileError(f"{rel} is not empty; a sweep starts in a new folder")
    if len(set(weights)) != len(weights):
        raise ProfileError("each weight once")
    if len(weights) > 26:
        raise ProfileError("at most 26 weights per sweep")
    official = read_registry(root)
    parent = official[PARENT]
    rules = parent["rules"]
    today = today or _dt.date.today().isoformat()
    registry_lines = ["# Development registry (PG-07b.2 opening-weight sweep), written by bin/opening_profile.py sweep.",
                      f"# Read beside {REGISTRY} with --registry; provisional candidates only, never published.", ""]
    made = []
    for index, weight in enumerate(weights):
        label = weight_label(weight)
        name = f"{DEV_PREFIX}-{rules}-{chr(ord('A') + index)}"
        profile = create(root, weight, folder / "profiles" / f"opening-dice-{label}.properties", rules=rules)
        profile_rel = profile.resolve().relative_to(root.resolve()).as_posix()
        digest = sha256(profile)
        entry = {"candidate": parent["candidate"], "record": parent["record"], "revision": parent["revision"],
                 "family": "human-baseline", "implementation": "opening-profile", "status": "provisional",
                 "rules": rules, "players": "2", "parent": PARENT,
                 "purpose": f"Development sweep candidate: {PARENT} with dice development x {weight:g} before Battle 1",
                 "registered": today, "opening": profile_rel, "opening_sha256": digest}
        registry_lines += [f"{name}.{k}={v}" for k, v in entry.items()] + [""]
        roster_name = f"opening-dice-{label}-{rules}"
        roster = [f"# Development roster (PG-07b.2 sweep): {name} (dice development x {weight:g}) against {' and '.join(OPPONENTS)}.",
                  "# Written by bin/opening_profile.py sweep; resolve with --registry. Experimental: provisional members allowed.",
                  f"roster.name={roster_name}", f"roster.rules={rules}", "roster.players=2", "roster.mode=FULL",
                  "roster.status=experimental", f"roster.note=Sweep weight {weight:g}", "",
                  f"member.{name}.role=competitive", f"member.{name}.candidate={parent['candidate']}",
                  f"member.{name}.family=human-baseline", f"member.{name}.opening_sha256={digest}",
                  f"member.{name}.relative={PARENT}", ""]
        for opponent in OPPONENTS:
            o = official[opponent]
            roster += [f"member.{opponent}.role=competitive", f"member.{opponent}.candidate={o['candidate']}",
                       f"member.{opponent}.family={o['family']}"]
            if "opening_sha256" in o:
                roster.append(f"member.{opponent}.opening_sha256={o['opening_sha256']}")
            if opponent != PARENT:
                roster.append(f"member.{opponent}.relative={PARENT}")
            roster.append("")
        roster_path = folder / "rosters" / f"{roster_name}.properties"
        roster_path.parent.mkdir(parents=True, exist_ok=True)
        roster_path.write_text("\n".join(roster), encoding="utf-8")
        made.append({"weight": f"{weight:g}", "name": name, "profile": profile_rel, "profile_sha256": digest,
                     "roster": roster_path.resolve().relative_to(root.resolve()).as_posix()})
    (folder / "development-registry.properties").write_text("\n".join(registry_lines), encoding="utf-8")
    index_lines = ["weight\tname\tprofile\tprofile_sha256\troster"] + [
        "\t".join(m[k] for k in ("weight", "name", "profile", "profile_sha256", "roster")) for m in made]
    (folder / "candidates.tsv").write_text("\n".join(index_lines) + "\n", encoding="utf-8")
    return made


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", type=Path, default=ROOT)
    sub = parser.add_subparsers(dest="command", required=True)
    c = sub.add_parser("create", help="write one v3 profile from a weight")
    c.add_argument("--weight", required=True)
    c.add_argument("--out", type=Path, required=True)
    c.add_argument("--id")
    c.add_argument("--description")
    s = sub.add_parser("sweep", help="profiles, development registry and rosters for several weights")
    s.add_argument("--weights", required=True, help="comma-separated, e.g. 1.00,1.05,1.10")
    s.add_argument("--dir", type=Path, required=True)
    args = parser.parse_args(argv)
    root = args.root.resolve()
    try:
        if args.command == "create":
            out = create(root, parse_weight(args.weight), args.out, args.id, args.description)
            print(f"Wrote {out} (sha256 {sha256(out)})")
        else:
            made = sweep(root, [parse_weight(w) for w in args.weights.split(",")], args.dir)
            rel = (args.dir if not args.dir.is_absolute() else args.dir.relative_to(root)).as_posix()
            for m in made:
                print(f"{m['weight']}\t{m['name']}\t{m['roster']}")
            print(f"\nDevelopment registry: {rel}/development-registry.properties. For each roster:")
            print(f"  bin/playground_challenge run --roster <roster> --registry {rel}/development-registry.properties "
                  "--format challenge --candidate <name> --pairs 10 --seed 280000 --strategy-seed 380000 --out <dir>")
    except ProfileError as e:
        print(f"error: {e}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
