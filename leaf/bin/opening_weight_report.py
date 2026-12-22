#!/usr/bin/env python3
"""Report for the PG-07b.2 opening dice-development weight sweep (doc/playground/OPENING_WEIGHT_PROTOCOL.md).

Reads the sweep folder made by `bin/opening_profile.py sweep` (candidates.tsv), each weight's observation in
<sweep>/run-<label>-observe, and the reused C vs GF-A reference block's observation. Writes:
  weights.md            per-weight table, matched comparison against 1.00, three-way B1-B5, first differing purchases
  weights.csv           the per-weight table as CSV
  first-differences.csv every matched opening whose purchases before Battle 1 differ from 1.00's

  python3 bin/opening_weight_report.py --sweep output/playground/pg07b2-weights \
      --reference output/playground/pg07b2-moderate-observe --out output/playground/pg07b2-weights/report

Observational only: never plays, edits or selects by VP or wins.
"""
from __future__ import annotations

import argparse
import csv
import statistics
import sys
from collections import Counter, defaultdict
from pathlib import Path

C = "HB-v39-02-C"
GF = "GF-v39-02-A"
REFERENCE_MATCHUP = f"{GF}-vs-{C}"
OPENING_ROUNDS = {1, 2, 3}
SIZES = [4, 6, 8, 10, 12, 20]
DICE_MINIMUM = 5


def rows(path: Path) -> list[dict[str, str]]:
    with path.open(newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def mean(values) -> float:
    values = list(values)
    return statistics.fmean(values) if values else float("nan")


def avg_roll(row: dict[str, str]) -> float:
    counts = {s: int(row[f"d{s}_before_b1"] or 0) for s in SIZES}
    total = sum(counts.values())
    return sum(n * (s + 1) / 2 for s, n in counts.items()) / total if total else float("nan")


class Observation:
    """One observed run: per player-game opening rows plus purchases, keyed by (game, seat)."""

    def __init__(self, folder: Path, matchup: str | None = None):
        self.folder = folder
        opening = rows(folder / "opening-player-results.csv")
        self.opening = [r for r in opening if matchup is None or r["matchup"] == matchup]
        games = {r["game"] for r in self.opening}
        self.purchases: dict[tuple[str, str], list[dict[str, str]]] = defaultdict(list)
        for name in ("die-purchases.csv", "plant-purchases.csv"):
            for r in rows(folder / name):
                if r["game"] in games:
                    self.purchases[(r["game"], r["seat"])].append(r)
        for key in self.purchases:
            self.purchases[key].sort(key=lambda r: (int(r["round"]), int(r["index_in_round"])))
        self.round_dice = {(r["game"], r["seat"], r["round"]): r for r in rows(folder / "round-dice.csv") if r["game"] in games}
        self.replay = [r for r in rows(folder / "replay-verification.csv") if r["game"] in games]
        self.game_results = {(r["game"], r["seat"]): r for r in rows(folder / "game-player-results.csv") if r["game"] in games}

    def player(self, name: str) -> list[dict[str, str]]:
        return [r for r in self.opening if r["player"] == name]

    def opening_purchases(self, row: dict[str, str]) -> list[dict[str, str]]:
        return [p for p in self.purchases[(row["game"], row["seat"])] if int(p["round"]) in OPENING_ROUNDS]

    def buys(self, row: dict[str, str]) -> dict[int, list[dict[str, str]]]:
        out: dict[int, list[dict[str, str]]] = defaultdict(list)
        for p in self.opening_purchases(row):
            out[int(p["round"])].append(p)
        return out

    def shortage_buys(self, row: dict[str, str]) -> int:
        """Opening Buys entered with fewer than DICE_MINIMUM dice: end-of-round dice minus that round's die purchases."""
        count = 0
        for rnd in OPENING_ROUNDS:
            snapshot = self.round_dice.get((row["game"], row["seat"], str(rnd)))
            if snapshot is None:
                continue
            bought = sum(1 for p in self.opening_purchases(row) if int(p["round"]) == rnd and p["kind"] == "DIE")
            if int(snapshot["dice_owned"]) - bought < DICE_MINIMUM:
                count += 1
        return count


def measures(obs: Observation, players: list[dict[str, str]]) -> dict[str, object]:
    n = len(players)
    plants = [int(r["opening_plant_buys"]) for r in players]
    dice = [int(r["opening_die_buys"]) for r in players]
    sizes = Counter()
    mixed = 0
    for r in players:
        for p in obs.opening_purchases(r):
            if p["kind"] == "DIE":
                sizes[int(p["item"].lstrip("D"))] += 1
        mixed += sum(1 for buy in obs.buys(r).values() if {p["kind"] for p in buy} == {"DIE", "PLANT"})
    timing = Counter(r["first_pop_timing"] for r in players)
    distribution = Counter(min(p, 5) for p in plants)
    rounds_5_6 = []
    for r in players:
        rounds_5_6.append(sum(1 for p in obs.purchases[(r["game"], r["seat"])] if p["kind"] == "PLANT" and p["round"] in ("5", "6")))
    results = [obs.game_results[(r["game"], r["seat"])] for r in players]
    return {
        "openings": n,
        "dice_bought": mean(dice),
        **{f"d{s}_bought": sizes[s] / n for s in SIZES},
        "avg_roll": mean(avg_roll(r) for r in players),
        "dice_owned": mean(int(r["dice_before_b1"]) for r in players),
        "upgrades": mean(int(r["opening_upgrades"]) for r in players),
        "plants_bought": mean(plants),
        "with_plant": sum(1 for p in plants if p > 0),
        **{f"plants_{k}": distribution[k] for k in range(6)},
        "mixed_buys": mixed / n,
        "draw_expected_b1": mean(sum((int(d.lstrip("d")) + 1) / 2 for d in r["next_draw_before_b1"].split())
                                 for r in players if r["next_draw_before_b1"]),
        "draw_actual_b1": mean(float(r["opening_draw_total_b1"]) for r in players if r["opening_draw_total_b1"]),
        "pop_early": timing["early"], "pop_between": timing["between"], "pop_later": timing["later"],
        "pop_never": timing["never"],
        "plants_before_b2": mean(int(g["plants_before_b2"]) for g in results),
        "dice_b1_to_b2": mean(int(r["dice_bought_or_gained_b1_to_b2"]) for r in players),
        "plants_rounds_5_6": mean(rounds_5_6),
        "shortage_buys": sum(obs.shortage_buys(r) for r in players),
    }


def purchase_label(p: dict[str, str]) -> str:
    return f"r{p['round']} {p['title']} ({p['paid']})"


def matched_key(row: dict[str, str]) -> tuple[str, str, str]:
    return (row["opponent"], row["pair"], row["order"])


def fmt(value, digits=2) -> str:
    if isinstance(value, float):
        return f"{value:.{digits}f}"
    return str(value)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--sweep", type=Path, required=True)
    parser.add_argument("--reference", type=Path, required=True, help="observation holding the C vs GF-A block")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)

    candidates = rows_tsv(args.sweep / "candidates.tsv")
    reference = Observation(args.reference, REFERENCE_MATCHUP)
    if len(reference.opening) != 40:
        print(f"error: reference block has {len(reference.opening)} player rows, expected 40", file=sys.stderr)
        return 1
    ref_ok = sum(1 for r in reference.replay if r["status"] == "match")

    per_weight = []
    observations = {}
    for c in candidates:
        label = f"{round(float(c['weight']) * 100):03d}"
        folder = args.sweep / f"run-{label}-observe"
        if not folder.is_dir():
            print(f"error: missing observation {folder}", file=sys.stderr)
            return 1
        obs = Observation(folder)
        observations[c["weight"]] = (c, obs)
    neutral_weight = min(observations, key=float)
    neutral_c, neutral_obs = observations[neutral_weight]
    neutral_rows = {matched_key(r): r for r in neutral_obs.player(neutral_c["name"])}

    differences = []
    lines = ["# Opening dice-development weight sweep (PG-07b.2)", "",
             "Protocol: doc/playground/OPENING_WEIGHT_PROTOCOL.md (version 1). Development seeds 280000-280009 / "
             "380000-380009; each weight plays C and GF-A in both seat orders (40 candidate openings). "
             f"Reference C vs GF-A block: {REFERENCE_MATCHUP} in {args.reference} ({ref_ok}/20 replays match), counted once.",
             "", "Values per opening (player-game) before Battle 1 unless stated. VP and wins are not used.", ""]

    for weight, (c, obs) in sorted(observations.items(), key=lambda kv: float(kv[0])):
        name = c["name"]
        cand = obs.player(name)
        c_rows = obs.player(C) + reference.player(C)
        gf_rows = obs.player(GF) + reference.player(GF)
        m_cand = measures(obs, cand)
        m_c = measures_multi([(obs, obs.player(C)), (reference, reference.player(C))])
        m_gf = measures_multi([(obs, obs.player(GF)), (reference, reference.player(GF))])
        replay_ok = sum(1 for r in obs.replay if r["status"] == "match")
        games = len(obs.replay)
        # Matched comparison with 1.00.
        changed = 0
        deltas = defaultdict(list)
        for r in cand:
            base = neutral_rows[matched_key(r)]
            mine = [purchase_label(p) for p in obs.opening_purchases(r)]
            theirs = [purchase_label(p) for p in neutral_obs.opening_purchases(base)]
            for key, f in (("dice", lambda x: int(x["opening_die_buys"])), ("plants", lambda x: int(x["opening_plant_buys"])),
                           ("roll", avg_roll)):
                deltas[key].append(f(r) - f(base))
            if mine != theirs:
                changed += 1
                i = next((k for k in range(max(len(mine), len(theirs)))
                          if k >= len(mine) or k >= len(theirs) or mine[k] != theirs[k]), 0)
                differences.append({"weight": f"{float(weight):.2f}", "candidate": name, "opponent": r["opponent"], "pair": r["pair"],
                                    "order": r["order"], "game": r["game"], "seat": r["seat"], "index": i,
                                    "this_purchase": mine[i] if i < len(mine) else "(none)",
                                    "neutral_purchase": theirs[i] if i < len(theirs) else "(none)",
                                    "this_opening": " | ".join(mine), "neutral_opening": " | ".join(theirs)})
        by_opponent = {opp: mean(r_d for r_d, r in zip(deltas["dice"], cand) if r["opponent"] == opp) for opp in (C, GF)}
        b = {
            "B1": m_cand["dice_bought"] >= m_c["dice_bought"] + 0.5 and m_cand["dice_bought"] >= m_gf["dice_bought"] + 1.0,
            "B2": m_cand["avg_roll"] >= m_c["avg_roll"] + 0.10 and m_cand["avg_roll"] >= m_gf["avg_roll"] + 0.25,
            "B3": m_cand["with_plant"] >= 36 and m_cand["plants_bought"] >= 2.0,
            "B4": (m_cand["pop_early"] / 40) <= (m_c["pop_early"] / 40) - 0.10 and (m_gf["pop_early"] / 40) >= (m_c["pop_early"] / 40) + 0.15,
            "B5": games == 40 and replay_ok == 40,
        }
        per_weight.append({"weight": f"{float(weight):.2f}", "candidate": name, **{f"cand_{k}": v for k, v in m_cand.items()},
                           **{f"c_{k}": v for k, v in m_c.items()}, **{f"gf_{k}": v for k, v in m_gf.items()},
                           "matched_changed": changed, "matched_dice": mean(deltas["dice"]),
                           "matched_plants": mean(deltas["plants"]), "matched_roll": mean(deltas["roll"]),
                           "matched_dice_vs_C": by_opponent[C], "matched_dice_vs_GF": by_opponent[GF],
                           "games": games, "replays_match": replay_ok, **b})

    # Per-weight table.
    cols = [("Dice bought", "dice_bought"), ("D4/D6/D8", None), ("D10/D12/D20", None), ("Average roll", "avg_roll"),
            ("Dice owned", "dice_owned"), ("Upgrades", "upgrades"), ("Plants bought", "plants_bought"),
            ("Plants 0/1/2/3/4/5+", None), ("A Plant bought", "with_plant"), ("Mixed Buys", "mixed_buys"),
            ("B1 draw expected / actual", None), ("First Pop early/between/later/never", None),
            ("Plants before Battle 2", "plants_before_b2"), ("Dice Battle 1→2", "dice_b1_to_b2"),
            ("Plants bought rounds 5–6", "plants_rounds_5_6"), ("Shortage fallbacks", "shortage_buys")]
    header = "| Before Battle 1 | " + " | ".join(p["weight"] for p in per_weight) + " | C (40) | GF-A (40) |"
    lines += ["## Per weight (candidate's 40 openings; C and GF-A at weight 1.00's three-way pool)", "", header,
              "|---|" + "---:|" * (len(per_weight) + 2)]
    first = per_weight[0]
    for title, key in cols:
        def cell(prefix, p):
            g = lambda k: p[f"{prefix}_{k}"]
            if title == "D4/D6/D8":
                return "/".join(fmt(g(f"d{s}_bought")) for s in (4, 6, 8))
            if title == "D10/D12/D20":
                return "/".join(fmt(g(f"d{s}_bought")) for s in (10, 12, 20))
            if title == "Plants 0/1/2/3/4/5+":
                return "/".join(str(g(f"plants_{k}")) for k in range(6))
            if title == "B1 draw expected / actual":
                return f"{fmt(g('draw_expected_b1'), 1)} / {fmt(g('draw_actual_b1'), 1)}"
            if title == "First Pop early/between/later/never":
                return "/".join(str(g(f"pop_{k}")) for k in ("early", "between", "later", "never"))
            return fmt(g(key))
        lines.append(f"| {title} | " + " | ".join(cell("cand", p) for p in per_weight) +
                     f" | {cell('c', first)} | {cell('gf', first)} |")
    lines += ["", "C and GF-A columns are their 40 openings in the 1.00 run's three-way pool (20 against the 1.00 "
              "candidate, which plays as C, plus the 20-game reference block); each weight's own pool is used for its B tests.", ""]

    lines += ["## Matched against 1.00 (same seeds, seat and opponent)", "",
              "| Weight | Openings changed | Δ dice bought | Δ Plants bought | Δ average roll | Δ dice vs C | Δ dice vs GF-A |",
              "|---:|---:|---:|---:|---:|---:|---:|"]
    for p in per_weight:
        lines.append(f"| {p['weight']} | {p['matched_changed']}/40 | {p['matched_dice']:+.2f} | {p['matched_plants']:+.2f} | "
                     f"{p['matched_roll']:+.2f} | {p['matched_dice_vs_C']:+.2f} | {p['matched_dice_vs_GF']:+.2f} |")

    lines += ["", "## Three-way goals B1–B5 (candidate 40 / C 40 / GF-A 40)", "",
              "| Weight | B1 dice (cand, C, GF-A) | B2 roll | B3 Plant in / mean | B4 early Pop (cand, C, GF-A) | B5 games, replays | Passes |",
              "|---:|---|---|---|---|---|---|"]
    for p in per_weight:
        passes = [k for k in ("B1", "B2", "B3", "B4", "B5") if p[k]]
        lines.append(
            f"| {p['weight']} | {p['cand_dice_bought']:.2f}, {p['c_dice_bought']:.2f}, {p['gf_dice_bought']:.2f} {mark(p['B1'])} | "
            f"{p['cand_avg_roll']:.2f}, {p['c_avg_roll']:.2f}, {p['gf_avg_roll']:.2f} {mark(p['B2'])} | "
            f"{p['cand_with_plant']}/40, {p['cand_plants_bought']:.2f} {mark(p['B3'])} | "
            f"{p['cand_pop_early']}, {p['c_pop_early']}, {p['gf_pop_early']} /40 {mark(p['B4'])} | "
            f"{p['games']}, {p['replays_match']} {mark(p['B5'])} | {','.join(passes) or '-'} |")
    selected = next((p for p in per_weight if float(p["weight"]) > 1.0 and all(p[k] for k in ("B1", "B2", "B3", "B4", "B5"))), None)
    lines += ["", "Decision rule (protocol v1): the smallest weight above 1.00 meeting B1–B5: "
              + (f"**{selected['weight']} ({selected['candidate']})**." if selected else "**none**; PG-07b.2 stays open."), ""]

    lines += ["## First differing purchase against 1.00 (up to 3 per weight)", "",
              "| Weight | Opponent | Pair/order | Game, seat | This weight | At 1.00 |", "|---:|---|---|---|---|---|"]
    for p in per_weight:
        for d in [d for d in differences if d["weight"] == p["weight"]][:3]:
            lines.append(f"| {d['weight']} | {d['opponent']} | {d['pair']}/{d['order']} | {d['game']}, {d['seat']} | "
                         f"{d['this_purchase']} | {d['neutral_purchase']} |")

    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "weights.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    with (args.out / "weights.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(per_weight[0].keys()))
        w.writeheader()
        w.writerows(per_weight)
    with (args.out / "first-differences.csv").open("w", newline="", encoding="utf-8") as f:
        fields = ["weight", "candidate", "opponent", "pair", "order", "game", "seat", "index", "this_purchase",
                  "neutral_purchase", "this_opening", "neutral_opening"]
        w = csv.DictWriter(f, fieldnames=fields)
        w.writeheader()
        w.writerows(differences)
    print((args.out / "weights.md").read_text(encoding="utf-8"))
    return 0


def mark(ok: bool) -> str:
    return "✓" if ok else "✗"


def measures_multi(parts) -> dict[str, object]:
    """Measures over player rows drawn from several observations (counts add; means weight by openings)."""
    each = [(measures(obs, players), len(players)) for obs, players in parts if players]
    total = sum(n for _, n in each)
    out = {}
    for key in each[0][0]:
        values = [(m[key], n) for m, n in each]
        if key in ("openings", "with_plant", "pop_early", "pop_between", "pop_later", "pop_never", "shortage_buys") \
                or key.startswith("plants_") and key[7:].isdigit():
            out[key] = sum(v for v, _ in values)
        else:
            out[key] = sum(v * n for v, n in values) / total
    return out


def rows_tsv(path: Path) -> list[dict[str, str]]:
    with path.open(newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t"))


if __name__ == "__main__":
    sys.exit(main())
