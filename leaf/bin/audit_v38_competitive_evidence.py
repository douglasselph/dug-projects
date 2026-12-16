#!/usr/bin/env python3
"""Audit saved v38 competitive-pilot evidence without retraining or local checkpoints.

The study runner intentionally fingerprints its own source. This independent,
read-only audit can assess an already exported `.tgz` after the runner changes.
It verifies archive-contained stage identities, checkpoint markers, and held-out
rows, then distinguishes an executed search from a *new* or effective policy.
It does not certify balance, expert play, or current-source provenance.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import math
from pathlib import Path
import tarfile

METRICS = ("win_share", "final_vp", "strike_vp", "plant_vp",
           "output_resolutions", "output_die_raise_pips", "output_immediate_vp",
           "target_purchases", "target_grafted")
PAIRS = (("targeted_vs_unrestricted", "targeted", "unrestricted"),
         ("targeted_vs_baseline", "targeted", "baseline"),
         ("unrestricted_vs_baseline", "unrestricted", "baseline"))
CHAMPIONS = {
    "official-specialist": "official-targeted-train",
    "original-generalist": "official-unrestricted-train",
    "adapted-suppressed": "adapted-suppressed-train",
    "adapted-raise20": "adapted-raise20-train",
    "counter-official": "counter-official-train",
    "counter-raise20": "counter-raise20-train",
}
EFFECT_BY_EVAL = {
    "official-eval": "official",
    "frozen-suppressed": "effect:RESEARCH_NO_EFFECT",
    "frozen-raise20": "effect:RESEARCH_RAISE_DIE_PLUS_20",
    "frozen-vp20": "effect:RESEARCH_GAIN_TWENTY_VP",
    "adapted-suppressed-eval": "effect:RESEARCH_NO_EFFECT",
    "adapted-raise20-eval": "effect:RESEARCH_RAISE_DIE_PLUS_20",
    "counter-official-eval": "official",
    "counter-raise20-eval": "effect:RESEARCH_RAISE_DIE_PLUS_20",
}
EVALS = tuple(EFFECT_BY_EVAL)


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def require(condition: bool, message: str):
    if not condition:
        raise ValueError(message)


def read_archive(path: Path):
    """Read only named data, with no extraction or directory traversal."""
    with tarfile.open(path, "r:gz") as archive:
        entries = [m for m in archive.getmembers() if m.isfile()]
        require(len({m.name for m in entries}) == len(entries), "duplicate archive file entries")
        names = {m.name: m for m in entries}
        for member in entries:
            require(member.size <= 32_000_000, f"oversized archive entry: {member.name}")
        require(sum(m.size for m in entries) <= 128_000_000,
                "oversized total research archive")
        # Load bytes before the tarfile closes. Archives are bounded and small;
        # no extraction, path traversal, or reliance on the user's directories.
        blobs = {name: archive.extractfile(member).read() for name, member in names.items()}
    def get(name):
        require(name in blobs, f"missing archive evidence: {name}")
        return blobs[name]
    manifest = json.loads(get("manifest.json"))
    status = json.loads(get("run-status.json"))
    assessment = json.loads(get("assessment.json"))
    return manifest, status, assessment, get


def champ_from_argument(argument: str) -> str:
    """Resolve only the advertised in-archive stage champion reference."""
    require("/stages/" in argument, "weight path not under staged research output")
    relative = argument.split("/stages/", 1)[1]
    parts = Path(relative).parts
    require(len(parts) == 2 and parts[1] == "champion.weights" and parts[0] in CHAMPIONS.values(),
            f"unknown stage champion reference: {relative}")
    return "stages/" + relative


def stage_rows(name, get, n):
    base = "stages/" + name + "/"
    identity = json.loads(get(base + "stage-identity.json"))
    cmd = identity["command"]
    def arg(key):
        options = [part.split("=", 1)[1] for part in cmd if part.startswith(key + "=")]
        require(len(options) == 1, f"{name}: missing/duplicate {key}")
        return options[0]
    require(arg("--battle-structure") == "THREE_ENGAGEMENTS", f"{name}: legacy ruleset")
    require(arg("--phase") == "evaluate", f"{name}: not an evaluation")
    require(arg("--objective") == "targeted", f"{name}: unexpected evaluation objective")
    require(arg("--target-id") == "Root_05_02", f"{name}: unexpected target")
    require(arg("--effect-variant") == EFFECT_BY_EVAL[name], f"{name}: wrong effect condition")
    require(arg("--effect-audience") == "targeted", f"{name}: effect may leak into controls")
    require(int(arg("--holdout-games")) == n, f"{name}: holdout budget mismatch")
    expected = ":".join((identity["fingerprint"],
                         sha(get(champ_from_argument(arg("--targeted")))),
                         sha(get(champ_from_argument(arg("--unrestricted")))),
                         sha(get(base + "holdout.tsv"))))
    require(get(base + "holdout.tsv.complete").decode().strip() == expected,
            f"{name}: altered or incomplete checkpoint marker")
    raw = get(base + "holdout.tsv").decode("utf8")
    reader = csv.DictReader(io.StringIO(raw), delimiter="\t")
    rows = list(reader)
    require(len(rows) == 6*n, f"{name}: expected {6*n} held-out rows; got {len(rows)}")
    required = {(matchup, str(sample), role, str(seat))
                for matchup, a, b in PAIRS for sample in range(n)
                for role, seat in ((a, sample % 2), (b, 1 - sample % 2))}
    actual = [(r["matchup"], r["sample"], r["role"], r["seat"]) for r in rows]
    require(len(set(actual)) == len(rows) and set(actual) == required,
            f"{name}: incomplete or duplicate matchup/sample/seat coverage")
    for row in rows:
        for key in METRICS:
            require(math.isfinite(float(row[key])), f"{name}: nonfinite {key}")
    return rows, (arg("--seed"), arg("--strategy-seed"))


def selected(rows):
    return sorted((r for r in rows if r["matchup"] == "targeted_vs_unrestricted"
                   and r["role"] == "targeted"), key=lambda r: int(r["sample"]))


def deltas(a, b, key):
    first, second = selected(a), selected(b)
    diffs = [float(y[key]) - float(x[key]) for x, y in zip(first, second)]
    n = len(diffs)
    avg = sum(diffs) / n
    std = math.sqrt(sum((x - avg)**2 for x in diffs)/(n-1)/n) if n > 1 else None
    return {"mean": avg, "approx_95_ci": [avg-1.96*std, avg+1.96*std] if std is not None else None}


def discovery(sha_map, comparisons):
    """Do not count an identical policy as a newly discovered counterstrategy."""
    generalist = sha_map["original-generalist"]
    specialist = sha_map["official-specialist"]
    findings = {}
    for variant in ("suppressed", "raise20"):
        findings["adapted-"+variant] = {
            "distinct_from_official_specialist": sha_map["adapted-"+variant] != specialist,
            "distinct_weights": sha_map["adapted-"+variant] != specialist,
        }
    for variant in ("official", "raise20"):
        key = "counter-"+variant
        new = sha_map[key] != generalist
        delta = comparisons[key]["win_share"]
        # A lower specialist win share on paired held-outs means this challenger
        # was better against it, but a cautious gate requires the upper CI < 0.
        improves = delta["mean"] < 0
        ci = delta["approx_95_ci"]
        findings[key] = {"distinct_from_original_generalist": new,
                         "specialist_win_share_delta": delta,
                         "observed_challenge_improvement": new and improves,
                         "confirmed_challenge_improvement": new and ci is not None and ci[1] < 0}
    return findings


def audit(path):
    path = Path(path)
    manifest, status, prior, get = read_archive(path)
    require(status["status"] == "COMPLETE_EXPLORATORY_NOT_BALANCE_CERTIFIED",
            "archive does not contain a completed study")
    require(prior["ruleset"] == "THREE_ENGAGEMENTS", "assessment does not use v38 rules")
    n = manifest["options"]["holdout_games"]
    require(manifest["options"]["battle_structure"] == "THREE_ENGAGEMENTS", "study not v38")
    sha_map = {name: sha(get("stages/"+stage+"/champion.weights"))
               for name, stage in CHAMPIONS.items()}
    stage_data = {name: stage_rows(name, get, n) for name in EVALS}
    rows = {name: data[0] for name, data in stage_data.items()}
    schedules = {name: data[1] for name, data in stage_data.items()}
    require(len(set(schedules.values())) == 1,
            "held-out seed and strategy-seed schedules differ across stages")
    comparisons = {}
    mapping = {
        "frozen-suppressed": ("official-eval", "frozen-suppressed"),
        "frozen-raise20": ("official-eval", "frozen-raise20"),
        "frozen-vp20": ("official-eval", "frozen-vp20"),
        "adapted-suppressed": ("official-eval", "adapted-suppressed-eval"),
        "adapted-raise20": ("official-eval", "adapted-raise20-eval"),
        "counter-official": ("official-eval", "counter-official-eval"),
        "counter-raise20": ("adapted-raise20-eval", "counter-raise20-eval"),
    }
    for key, (old, new) in mapping.items():
        comparisons[key] = {metric: deltas(rows[old], rows[new], metric)
                            for metric in ("win_share", "final_vp", "output_die_raise_pips")}
        # Original research report must agree with recalculated paired outcomes.
        for metric, value in comparisons[key].items():
            reported = prior["comparisons"][key]["paired_delta"][metric]["mean_delta"]
            require(math.isclose(reported, value["mean"], abs_tol=1e-12),
                    f"{key}: report {metric} does not match held-out rows")
    # Frozen intervention must not affect completely untreated games.
    for variant in ("frozen-suppressed", "frozen-raise20", "frozen-vp20",
                    "adapted-suppressed-eval", "adapted-raise20-eval"):
        untreated = lambda rs: sorted((r for r in rs if r["matchup"] == "unrestricted_vs_baseline"),
                                      key=lambda r: (int(r["sample"]), r["role"]))
        require(untreated(rows[variant]) == untreated(rows["official-eval"]),
                f"{variant}: untreated control mismatch")
    # Effect output positive and negative controls remain exact.
    suppressed = selected(rows["frozen-suppressed"])
    require(all(float(r["output_die_raise_pips"]) == 0 and
                float(r["output_immediate_vp"]) == 0 for r in suppressed),
            "suppressed effect produced output")
    vp = selected(rows["frozen-vp20"])
    require(all(float(r["output_immediate_vp"]) == 20*float(r["output_resolutions"]) for r in vp),
            "20-VP calibration did not deliver exact VP per activation")
    return {
        "schema": "v38-competitive-evidence-audit-v1",
        "archive": path.name, "status": "EVIDENCE_VERIFIED_RESEARCH_LIMITED",
        "holdout_games_per_matchup": n,
        "ruleset": "THREE_ENGAGEMENTS", "heldout_seeds": list(next(iter(schedules.values()))),
        "comparisons": comparisons,
        "policy_discovery": discovery(sha_map, comparisons),
        "actual_resolutions": {key: sum(float(r["output_resolutions"]) for r in selected(rows[stage]))
                               for key, stage in (("official", "official-eval"),
                                                  ("suppressed", "frozen-suppressed"),
                                                  ("raise20", "frozen-raise20"),
                                                  ("vp20", "frozen-vp20"))},
        "limitations": ["Buy-policy adaptation only; other policies remain Human Baseline",
                        "Same Buy weights do not guarantee identical gameplay decisions",
                        "Only one Grove, two players, one training seed per condition",
                        "Competitive adaptation/countersearch requires distinct and effective held-out policies",
                        "Archive provenance verified internally, not against the user's current Git HEAD"],
    }


def markdown(result):
    d = result["policy_discovery"]
    c = result["comparisons"]
    lines = ["# v38 Root Four More — archived competitive evidence audit", "",
             f"**Status: {result['status']}**", "",
             f"Verified {result['holdout_games_per_matchup']} held-out games per comparison under THREE_ENGAGEMENTS.", "",
             "| Comparison | Win-share difference (pp) | VP/game difference |",
             "|---|---:|---:|"]
    for k, v in c.items():
        lines.append(f"| {k} | {100*v['win_share']['mean']:+.1f} | {v['final_vp']['mean']:+.2f} |")
    lines += ["", "## Policy-discovery acceptance", "",
              f"- Suppressed adaptation saved distinct Buy weights: **{d['adapted-suppressed']['distinct_weights']}**",
              f"- Raise +20 adaptation saved distinct Buy weights: **{d['adapted-raise20']['distinct_weights']}**",
              f"- Official countersearch beat its reference on held-out games: **{d['counter-official']['observed_challenge_improvement']}**",
              f"- Raise +20 countersearch beat its reference on held-out games: **{d['counter-raise20']['observed_challenge_improvement']}**",
              "", "Different weights alone do not establish different behavior; a completed search does not prove an effective counterstrategy.",
              "", "## Boundaries", ""]
    lines += ["- " + limitation for limitation in result["limitations"]]
    lines += ["", "**No card-balance verdict.** This audit performs no new games or training.", ""]
    return "\n".join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--markdown-out", type=Path)
    parser.add_argument("--json-out", type=Path)
    args = parser.parse_args(argv)
    try:
        result = audit(args.archive)
    except (ValueError, KeyError, IndexError, OSError, tarfile.TarError, json.JSONDecodeError) as e:
        parser.error(str(e))
    rendered = markdown(result)
    print(rendered)
    if args.markdown_out:
        args.markdown_out.write_text(rendered + "\n")
    if args.json_out:
        args.json_out.write_text(json.dumps(result, indent=2) + "\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
