#!/usr/bin/env python3
"""Report for the PG-07b.3 matched opening competition (doc/playground/OPENING_COMPETITION_PROTOCOL.md).

Reads the competition's seed shards (each a challenge run and its observation), checks that together they are exactly the
schedule of one dry run, and writes:
  <out>/merged/*.csv   the shards' tables with the game and pair numbers of the single schedule
  <out>/tables.md      reconciliation, primary analysis and the descriptive secondary tables
  <out>/summary.json   the primary numbers

  python3 bin/opening_competition_report.py --run R0 R1 ... --observe O0 O1 ... --schedule-digest SHA256 --out DIR

Observational only: never plays, edits or selects a player.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
import statistics
import sys
from collections import Counter, defaultdict
from pathlib import Path

DF, GF, HB = "DF-v39-02-C", "GF-v39-02-A", "HB-v39-02-C"
LABEL = {DF: "Dice First", GF: "Growth First", HB: "Balanced"}
MATCHUPS = [(DF, GF), (DF, HB), (GF, HB)]
MERGED = ["awards.csv", "battle-dice.csv", "battle-summary.csv", "die-purchases.csv", "game-player-results.csv", "groves.csv",
          "growth-pop-events.csv", "opening-player-results.csv", "plant-purchases.csv", "replay-verification.csv",
          "round-dice.csv", "round-player-results.csv", "strike-vp-reconciliation.csv"]
TIMINGS = ["early", "between", "later", "never"]


class ReportError(Exception):
    pass


def rows(path: Path, delimiter=",") -> list[dict[str, str]]:
    with path.open(newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter=delimiter))


def num(text: str) -> float | None:
    return float(text) if text not in ("", None) else None


def mean(values) -> float:
    values = [v for v in values if v is not None]
    return statistics.fmean(values) if values else float("nan")


def t_critical(df: int, confidence: float = 0.95) -> float:
    """Two-sided Student t quantile, by bisection on a Simpson integral of the density."""
    c = math.exp(math.lgamma((df + 1) / 2) - math.lgamma(df / 2)) / math.sqrt(df * math.pi)

    def inside(t: float, steps: int = 2000) -> float:
        h = t / steps
        f = lambda x: c * (1 + x * x / df) ** (-(df + 1) / 2)
        return 2 * h / 3 * (f(0) + f(t) + sum((4 if i % 2 else 2) * f(i * h) for i in range(1, steps)))
    low, high = 0.0, 1000.0 if df < 3 else 50.0
    for _ in range(60):
        mid = (low + high) / 2
        low, high = (mid, high) if inside(mid) < confidence else (low, mid)
    return (low + high) / 2


def interval(per_pair: list[float]) -> tuple[float, float]:
    """Mean and 95% half-width with the seed pair as the unit."""
    n = len(per_pair)
    if n < 2:
        return mean(per_pair), float("nan")
    return statistics.fmean(per_pair), t_critical(n - 1) * statistics.stdev(per_pair) / math.sqrt(n)


def merged_schedule(runs: list[Path]) -> tuple[str, list[dict[str, str]], list[tuple[int, int]]]:
    """The shards' schedules as one, renumbered; (text, rows, per-shard game and pair offsets)."""
    header, lines, parsed, offsets = None, [], [], []
    game_offset = pair_offset = 0
    for run in runs:
        text = (run / "schedule.tsv").read_text(encoding="utf-8").splitlines()
        if header not in (None, text[0]):
            raise ReportError(f"{run}: schedule header differs")
        header = text[0]
        columns = header.split("\t")
        offsets.append((game_offset, pair_offset))
        pairs = set()
        for line in text[1:]:
            row = dict(zip(columns, line.split("\t")))
            pairs.add(int(row["pair"]))
            row["game"] = str(int(row["game"]) + game_offset)
            row["pair"] = str(int(row["pair"]) + pair_offset)
            parsed.append(row)
            lines.append("\t".join(row[c] for c in columns))
        game_offset += len(text) - 1
        pair_offset += len(pairs)
    return "\n".join([header] + lines) + "\n", parsed, offsets


def matches_digest(text: str, digest: str) -> bool:
    return digest in (hashlib.sha256(t.encode()).hexdigest() for t in (text, text.rstrip("\n")))


def load(runs: list[Path], observes: list[Path], digest: str):
    if len(runs) != len(observes):
        raise ReportError("one observation per run")
    text, schedule, offsets = merged_schedule(runs)
    if not matches_digest(text, digest):
        raise ReportError("the shards together are not the scheduled competition (schedule digest differs)")
    results = []
    for run, (g0, p0) in zip(runs, offsets):
        for tsv in sorted(run.glob("sample-*.tsv")):
            if not tsv.with_suffix(".complete").exists():
                raise ReportError(f"{tsv} has no completion marker")
            for r in rows(tsv, "\t"):
                results.append({**r, "game": str(int(r["game"]) + g0), "pair": str(int(r["pair"]) + p0)})
    by_game = {r["game"]: r for r in results}
    if len(by_game) != len(results):
        raise ReportError("a game was recorded twice")
    keys = ("matchup", "pair", "order", "seat1", "seat2", "mechanical_seed", "strategy_seed")
    disagree = [s["game"] for s in schedule if s["game"] in by_game and any(by_game[s["game"]][k] != s[k] for k in keys)]
    tables = {}
    for name in MERGED:
        out = []
        for folder, (g0, p0) in zip(observes, offsets):
            for r in rows(folder / name):
                r["game"] = str(int(r["game"]) + g0)
                if "pair" in r:
                    r["pair"] = str(int(r["pair"]) + p0)
                out.append(r)
        tables[name] = out
    identical = [run.name for run in runs if member_lines(run) != member_lines(runs[0])]
    if identical:
        raise ReportError(f"shards played different participants or code: {identical}")
    return schedule, by_game, disagree, tables


def member_lines(run: Path) -> list[str]:
    return sorted(line for line in (run / "challenge.properties").read_text(encoding="utf-8").splitlines()
                  if line.startswith(("member.", "roster.", "provenance.revision")))


class Games:
    """Player-game rows keyed for matching; a focal player's values averaged over a seed pair's two games."""

    def __init__(self, tables):
        self.t = tables
        self.pg = {(r["game"], r["seat"]): r for r in tables["game-player-results.csv"]}
        self.op = {(r["game"], r["seat"]): r for r in tables["opening-player-results.csv"]}
        self.buys = defaultdict(list)
        for name in ("die-purchases.csv", "plant-purchases.csv"):
            for r in tables[name]:
                if int(r["round"]) <= 3:
                    self.buys[(r["game"], r["seat"])].append((int(r["round"]), int(r["index_in_round"]), r["item"], r["paid"]))
        self.dice = {(r["game"], r["seat"], r["battle"]): r for r in tables["battle-dice.csv"]}

    def of(self, player: str, opponent: str | None = None):
        return [r for r in self.pg.values() if r["player"] == player and opponent in (None, r["opponent"])]

    def per_pair(self, player: str, opponent: str, field: str) -> dict[str, float]:
        values = defaultdict(list)
        for r in self.of(player, opponent):
            values[r["pair"]].append(float(r[field]))
        incomplete = [p for p, v in values.items() if len(v) != 2]
        if incomplete:
            raise ReportError(f"{player} vs {opponent}: pairs without both seat orders: {incomplete}")
        return {p: statistics.fmean(v) for p, v in values.items()}

    def opening(self, r) -> tuple:
        return tuple(sorted(self.buys[(r["game"], r["seat"])]))

    def timing(self, r) -> str:
        return self.op[(r["game"], r["seat"])]["first_pop_timing"]

    def other(self, r):
        return self.pg[(r["game"], "2" if r["seat"] == "1" else "1")]


def pct(x: float) -> str:
    return f"{100 * x:.1f}%"


def verdict(m: float, h: float, zero: float) -> str:
    if math.isnan(h):
        return "n/a"
    return "inconclusive" if m - h <= zero <= m + h else ("higher" if m > zero else "lower")


def primary(g: Games, schedule, by_game, disagree):
    out, data = [], {}
    ok = sum(1 for r in by_game.values() if r["status"] == "ok")
    replays = Counter(r["status"] for r in g.t["replay-verification.csv"])
    out += ["## 1. Reconciliation", "", "| Scheduled | Recorded | OK | Errors | Missing | Disagree with schedule | Ties | Replays that match |",
            "|---:|---:|---:|---:|---:|---:|---:|---:|",
            f"| {len(schedule)} | {len(by_game)} | {ok} | {len(by_game) - ok} | {len(schedule) - len(by_game)} | {len(disagree)} | "
            f"{sum(1 for r in by_game.values() if r['winner'] == 'tie')} | {replays['match'] + replays['match-with-notes']} |", ""]
    data["reconciliation"] = {"scheduled": len(schedule), "recorded": len(by_game), "ok": ok, "disagree": len(disagree), "replays": dict(replays)}
    out += ["## 2. Primary: each matchup, by assigned personality", "",
            "Mean ± 95% t interval with the seed pair as the unit. Intervals are not adjusted for multiplicity.", "",
            "| Matchup (first vs second) | Games | First W / T / L | First's win share | Against 50% | VP first / second | Margin | Seat 1 / seat 2 win share |",
            "|---|---:|---:|---:|---|---:|---:|---:|"]
    data["matchups"] = {}
    for a, b in MATCHUPS:
        rs = g.of(a, b)
        share, sh = interval(list(g.per_pair(a, b, "win_share").values()))
        margin, mh = interval(list(g.per_pair(a, b, "margin").values()))
        w = Counter("T" if 0 < float(r["win_share"]) < 1 else "W" if float(r["win_share"]) == 1 else "L" for r in rs)
        seats = [mean(float(r["win_share"]) for r in rs if r["seat"] == s) for s in "12"]
        out.append(f"| {LABEL[a]} vs {LABEL[b]} | {len(rs)} | {w['W']} / {w['T']} / {w['L']} | {pct(share)} ± {100 * sh:.1f} | {verdict(share, sh, 0.5)} | "
                   f"{mean(float(r['final_vp']) for r in rs):.1f} / {mean(float(r['opponent_vp']) for r in rs):.1f} | {margin:+.2f} ± {mh:.2f} | {pct(seats[0])} / {pct(seats[1])} |")
        data["matchups"][f"{a} vs {b}"] = {"games": len(rs), "wins": w["W"], "ties": w["T"], "losses": w["L"], "win_share": share,
                                           "win_share_half_width": sh, "margin": margin, "margin_half_width": mh, "seat1": seats[0], "seat2": seats[1]}
    out += ["", "**Matched contrasts** (same seeds, seat and opponent; what replacing C's opening does):", "",
            "| Focal, opponent | Win share: focal | C | Difference (points) | | Margin difference |", "|---|---:|---:|---:|---|---:|"]
    data["contrasts"] = {}
    for focal, opponent in ((DF, GF), (GF, DF)):
        cells = {}
        for field in ("win_share", "margin"):
            mine, base = g.per_pair(focal, opponent, field), g.per_pair(HB, opponent, field)
            cells[field] = (mean(mine.values()), mean(base.values()), *interval([mine[p] - base[p] for p in sorted(mine, key=int)]))
        a, b, d, h = cells["win_share"]
        _, _, md, mdh = cells["margin"]
        out.append(f"| {LABEL[focal]} in place of Balanced, against {LABEL[opponent]} | {pct(a)} | {pct(b)} | {100 * d:+.1f} ± {100 * h:.1f} | {verdict(d, h, 0)} | {md:+.2f} ± {mdh:.2f} |")
        data["contrasts"][f"{focal} for {HB} against {opponent}"] = {"difference": d, "half_width": h, "margin": md, "margin_half_width": mdh}
    return out + [""], data


def openings(g: Games):
    out = ["## 3. Openings (descriptive)", "", "200 player-games per personality over both its matchups, before Battle 1 unless stated.", "",
           "| Measure | " + " | ".join(LABEL[p] for p in (HB, DF, GF)) + " |", "|---|---:|---:|---:|"]
    lines = [("Dice bought", lambda r, o: float(o["opening_die_buys"])), ("Plants bought", lambda r, o: float(o["opening_plant_buys"])),
             ("Upgrades", lambda r, o: float(o["opening_upgrades"])),
             ("Dice owned at Battle 1", lambda r, o: float(o["dice_before_b1"]))]
    for title, f in lines:
        out.append(f"| {title} | " + " | ".join(f"{mean(f(r, g.op[(r['game'], r['seat'])]) for r in g.of(p)):.2f}" for p in (HB, DF, GF)) + " |")
    out.append("| Bought at least one Plant / one die | " + " | ".join(
        f"{sum(int(g.op[(r['game'], r['seat'])]['opening_plant_buys']) > 0 for r in g.of(p))} / {sum(int(g.op[(r['game'], r['seat'])]['opening_die_buys']) > 0 for r in g.of(p))}"
        for p in (HB, DF, GF)) + " |")
    out.append("| First Pop early / between / later / never | " + " | ".join(
        " / ".join(str(Counter(g.timing(r) for r in g.of(p))[t]) for t in TIMINGS) for p in (HB, DF, GF)) + " |")
    for b in (2, 3):
        out.append(f"| Plants before Battle {b} | " + " | ".join(f"{mean(num(r[f'plants_before_b{b}']) for r in g.of(p)):.2f}" for p in (HB, DF, GF)) + " |")
    out.append("| Final Plants | " + " | ".join(f"{mean(num(r['final_plants']) for r in g.of(p)):.2f}" for p in (HB, DF, GF)) + " |")
    out += ["", "**Is the behavior distinct?** Openings compared with Balanced's in the same seat, seeds and opponent:", ""]
    data = {}
    for focal, opponent in ((DF, GF), (GF, DF)):
        base = {(r["mechanical_seed"], r["seat"]): r for r in g.of(HB, opponent)}
        pairs = [(r, base[(r["mechanical_seed"], r["seat"])]) for r in g.of(focal, opponent)]
        same = [(r, c) for r, c in pairs if g.opening(r) == g.opening(c)]
        diff = [(r, c) for r, c in pairs if g.opening(r) != g.opening(c)]
        delta = lambda ps: 100 * mean(float(r["win_share"]) - float(c["win_share"]) for r, c in ps) if ps else float("nan")
        out.append(f"- {LABEL[focal]} against {LABEL[opponent]}: {len(diff)}/{len(pairs)} openings differ from Balanced's. Win-share difference where they "
                   f"differ {delta(diff):+.1f} points; where they are the same {delta(same):+.1f} ({len(same)} games).")
        data[focal] = {"differ": len(diff), "of": len(pairs)}
    return out + [""], data


def pops(g: Games):
    out = ["## 4. First Growth Pop timing and results (associations, not effects)", "",
           "| Matchup (first vs second) | Early: both | First only | Second only | Neither | First's wins when only first early | when only second early | when neither | when both |",
           "|---|---:|---:|---:|---:|---:|---:|---:|---:|"]
    for a, b in MATCHUPS:
        groups = defaultdict(list)
        for r in g.of(a, b):
            groups[(g.timing(r) == "early", g.timing(g.other(r)) == "early")].append(float(r["win_share"]))
        cell = lambda k: f"{sum(groups[k]):g}/{len(groups[k])}" if groups[k] else "-"
        out.append(f"| {LABEL[a]} vs {LABEL[b]} | {len(groups[(True, True)])} | {len(groups[(True, False)])} | {len(groups[(False, True)])} | {len(groups[(False, False)])} | "
                   f"{cell((True, False))} | {cell((False, True))} | {cell((False, False))} | {cell((True, True))} |")
    out += ["", "**By the player's own first Pop** (wins/games over both its matchups; mean final VP):", "",
            "| Personality | " + " | ".join(TIMINGS) + " |", "|---|" + "---:|" * 4]
    for p in (HB, DF, GF):
        cells = []
        for t in TIMINGS:
            rs = [r for r in g.of(p) if g.timing(r) == t]
            cells.append(f"{sum(float(r['win_share']) for r in rs):g}/{len(rs)} ({mean(float(r['final_vp']) for r in rs):.1f})" if rs else "-")
        out.append(f"| {LABEL[p]} | " + " | ".join(cells) + " |")
    late = [r for r in g.of(DF) if int(g.op[(r["game"], r["seat"])]["opening_die_buys"]) >= 2 and g.timing(r) == "between"]
    out += ["", f"**The design question's path** (Dice First, at least two dice bought before Battle 1, first Pop between Battles 1 and 2): {len(late)}/{len(g.of(DF))} "
            f"player-games, won {sum(float(r['win_share']) for r in late):g}. Against Growth First: "
            f"{sum(float(r['win_share']) for r in late if r['opponent'] == GF):g}/{sum(r['opponent'] == GF for r in late)}.", ""]
    return out, {"path_games": len(late), "path_wins": sum(float(r["win_share"]) for r in late)}


def battles(g: Games):
    out = ["## 5. Dice owned against dice available and drawn", "",
           "Average roll is the mean of (sides + 1) / 2, so it measures quality, not luck. *Available*: what the opening draw can reach. "
           "The opening draw takes the lowest die in Supply first.", "",
           "| Battle | Personality | Dice owned | Avg roll owned | Dice available | Avg roll available | Avg roll drawn (opening) | Opening total rolled | Dice drawn, whole Battle | Avg roll drawn (whole) | Total rolled (whole) | Strike dice total | Strikes won | Strike VP |",
           "|---:|---|" + "---:|" * 12]
    fields = [("owned_count", 2), ("owned_avg_roll", 2), ("available_count", 2), ("available_avg_roll", 2), ("opening_avg_roll", 2), ("opening_total", 1),
              ("all_count", 2), ("all_avg_roll", 2), ("all_total", 1), ("strike_dice_total", 1), ("strikes_won", 2), ("strike_vp", 2)]
    data = {}
    for b in "123":
        for p in (HB, DF, GF):
            rs = [r for r in g.dice.values() if r["player"] == p and r["battle"] == b]
            values = {f: mean(num(r[f]) for r in rs) for f, _ in fields}
            data[f"{p} B{b}"] = values
            out.append(f"| {b} | {LABEL[p]} | " + " | ".join(f"{values[f]:.{d}f}" for f, d in fields) + " |")
    out += ["", "**Matched differences from Balanced** (same seeds, seat and opponent; mean over 100 games ± 95% interval by seed pair):", "",
            "| Focal, opponent | Battle | Avg roll owned | Avg roll available | Avg roll drawn (opening) | Avg roll drawn (whole) | Strike dice total | Strike VP |",
            "|---|---:|" + "---:|" * 6]
    for focal, opponent in ((DF, GF), (GF, DF)):
        base = {(r["mechanical_seed"], r["seat"]): r for r in g.of(HB, opponent)}
        for b in "123":
            cells = []
            for f in ("owned_avg_roll", "available_avg_roll", "opening_avg_roll", "all_avg_roll", "strike_dice_total", "strike_vp"):
                per = defaultdict(list)
                for r in g.of(focal, opponent):
                    c = base[(r["mechanical_seed"], r["seat"])]
                    x, y = num(g.dice[(r["game"], r["seat"], b)][f]), num(g.dice[(c["game"], c["seat"], b)][f])
                    if x is not None and y is not None:
                        per[r["pair"]].append(x - y)
                m, h = interval([statistics.fmean(v) for v in per.values()])
                cells.append(f"{m:+.2f} ± {h:.2f}")
                data[f"{focal} for {HB} against {opponent} B{b} {f}"] = [m, h]
            out.append(f"| {LABEL[focal]}, against {LABEL[opponent]} | {b} | " + " | ".join(cells) + " |")
    out += ["", "**Battle VP and VP through the game:**", "", "| Personality | Battle 1 | Battle 2 | Battle 3 | Strike VP | Plant VP | Final VP |", "|---|" + "---:|" * 6]
    for p in (HB, DF, GF):
        rs = g.of(p)
        out.append(f"| {LABEL[p]} | " + " | ".join(f"{mean(num(r[f]) for r in rs):.2f}" for f in
                   ("battle_vp_b1", "battle_vp_b2", "battle_vp_b3", "strike_vp", "plant_vp", "final_vp")) + " |")
    return out + [""], data


def groves(g: Games):
    cards = {r["game"]: [v for k, v in r.items() if k.startswith(("root_", "vine_", "flower_"))] for r in g.t["groves.csv"]}
    by_seed = defaultdict(set)
    for r in g.t["groves.csv"]:
        by_seed[r["mechanical_seed"]].add(tuple(cards[r["game"]]))
    if any(len(v) != 1 for v in by_seed.values()):
        raise ReportError("a seed pair was played on more than one Grove")
    share = g.per_pair(DF, GF, "win_share")
    pair_cards = {r["pair"]: cards[r["game"]] for r in g.of(DF, GF)}
    names = {r["item"]: r["title"] for r in g.t["plant-purchases.csv"]}
    table = []
    for card in sorted({c for cs in pair_cards.values() for c in cs}):
        inside = [share[p] for p in share if card in pair_cards[p]]
        outside = [share[p] for p in share if card not in pair_cards[p]]
        table.append((card, inside, outside))
    spread = Counter(share.values())
    out = ["## 6. Grove dependence, Dice First vs Growth First (exploratory)", "",
           f"{len(by_seed)} seed pairs, {len({next(iter(v)) for v in by_seed.values()})} distinct Groves; every matchup and seat order of a pair used one Grove. "
           f"Seed pairs by Dice First's wins of its two games: " + ", ".join(f"{2 * k:g} of 2: {spread[k]}" for k in sorted(spread, reverse=True)) + ".", "",
           "Dice First's win share with each Plant in the Grove. Subgroups are small and overlap; nothing here is a finding.", "",
           "| Plant | Pairs with | Win share with | Win share without |", "|---|---:|---:|---:|"]
    for card, inside, outside in sorted(table, key=lambda x: -mean(x[1])):
        out.append(f"| {names.get(card, card)} ({card}) | {len(inside)} | {pct(mean(inside))} | {pct(mean(outside)) if outside else '-'} |")
    return out + [""], {"pairs_by_df_wins": {str(2 * k): v for k, v in spread.items()}}


def examples(g: Games):
    out = ["## 7. Counterexamples and representative games", "", "Dice First vs Growth First; the first games in schedule order of each kind.", "",
           "| Kind | Count | Games (Dice First VP–Growth First VP) |", "|---|---:|---|"]
    rs = sorted(g.of(DF, GF), key=lambda r: int(r["game"]))
    dice = lambda r: int(g.op[(r["game"], r["seat"])]["opening_die_buys"])
    kinds = [
        ("Dice First won without an early Pop, Growth First had one", lambda r, o: r["win_share"] == "1" and g.timing(r) != "early" and g.timing(o) == "early"),
        ("Dice First lost although Growth First had no early Pop", lambda r, o: r["win_share"] == "0" and g.timing(o) != "early"),
        ("Dice First lost after at least three opening dice", lambda r, o: r["win_share"] == "0" and dice(r) >= 3),
        ("Dice First won after at most one opening die", lambda r, o: r["win_share"] == "1" and dice(r) <= 1),
        ("Dice First got an early Pop itself", lambda r, o: g.timing(r) == "early")]
    picks = {}
    for title, f in kinds:
        hit = [r for r in rs if f(r, g.other(r))]
        picks[title] = [int(r["game"]) for r in hit]
        out.append(f"| {title} | {len(hit)} | " + ", ".join(f"{r['game']} ({r['final_vp']}–{r['opponent_vp']})" for r in hit[:5]) + " |")
    return out + [""], picks


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--run", type=Path, nargs="+", required=True)
    parser.add_argument("--observe", type=Path, nargs="+", required=True)
    parser.add_argument("--schedule-digest", required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        schedule, by_game, disagree, tables = load(args.run, args.observe, args.schedule_digest)
        g = Games(tables)
        lines = ["# Matched opening competition: measured tables (PG-07b.3)", "",
                 "Protocol: doc/playground/OPENING_COMPETITION_PROTOCOL.md. Generated by bin/opening_competition_report.py.", ""]
        summary = {}
        text, summary = primary(g, schedule, by_game, disagree)
        lines += text
        for key, section in (("openings", openings), ("pops", pops), ("battles", battles), ("groves", groves), ("examples", examples)):
            text, summary[key] = section(g)
            lines += text
    except ReportError as e:
        print(f"error: {e}", file=sys.stderr)
        return 1
    merged = args.out / "merged"
    merged.mkdir(parents=True, exist_ok=True)
    for name, data in tables.items():
        fields = list(dict.fromkeys(k for r in data for k in r))
        with (merged / name).open("w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=fields, lineterminator="\n")
            w.writeheader()
            w.writerows(data)
    columns = list(schedule[0])
    (merged / "schedule.tsv").write_text("\n".join(["\t".join(columns)] + ["\t".join(r[c] for c in columns) for r in schedule]) + "\n", encoding="utf-8")
    games = [by_game[k] for k in sorted(by_game, key=int)]
    (merged / "games.tsv").write_text("\n".join(["\t".join(games[0])] + ["\t".join(r.values()) for r in games]) + "\n", encoding="utf-8")
    (args.out / "tables.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    (args.out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {args.out}/tables.md, summary.json and {len(tables) + 2} merged tables")
    return 0


if __name__ == "__main__":
    sys.exit(main())
