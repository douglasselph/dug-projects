#!/usr/bin/env python3
"""Summarize observed Build choices from two immutable Human Baseline snapshot archives.

This compares *recorded choices*; it is not a same-state causal experiment.
The original and changed strategies can diverge after the first different action,
including changes to random-number consumption and future state.
"""
from __future__ import annotations

import argparse
import collections
import csv
import io
import json
import tarfile
from pathlib import Path

COMPOST = "UPGRADE_DIE_FROM_HAND"
SLOTS = {"ROUND_EFFECT_1": "first_effect", "ROUND_EFFECT_2": "second_effect"}
CATEGORIES = ("DRAW", "COMPOST", "PLANT", "WATER", "SUNLIGHT", "MULCH", "OTHER_ROUND", "SUPPORT_OR_DONE")


class InvalidEvidence(ValueError):
    pass


def archive_member(archive: tarfile.TarFile, filename: str) -> bytes:
    matches = [entry for entry in archive.getmembers() if entry.isfile() and entry.name.lstrip("./").endswith("report/" + filename)]
    if len(matches) != 1:
        raise InvalidEvidence(f"Expected exactly one report/{filename}, found {len(matches)}")
    stream = archive.extractfile(matches[0])
    assert stream is not None
    return stream.read()


def read_evidence(path: Path) -> dict:
    if not path.is_file():
        raise InvalidEvidence(f"Missing snapshot archive: {path}")
    with tarfile.open(path, "r:gz") as archive:
        texts = {name: archive_member(archive, name).decode("utf-8-sig") for name in (
            "manifest.txt", "build-choices.tsv", "scored-main-candidates.tsv", "official-plant-scorer-inventory.tsv"
        )}
        status = [x for x in archive.getmembers() if x.isfile() and x.name.lstrip("./").endswith("status.txt")]
        if len(status) != 1:
            raise InvalidEvidence(f"Missing/ambiguous status.txt in {path}")
        status_text = archive.extractfile(status[0]).read().decode()
    if "PASS_OBSERVATION_ONLY" not in status_text:
        raise InvalidEvidence(f"Snapshot did not pass observation capture: {path}: {status_text.strip()}")
    manifest = {}
    for line in texts["manifest.txt"].splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            if key not in manifest: manifest[key] = value
    def read_tsv(value: str) -> list[dict]:
        return list(csv.DictReader(io.StringIO(value), delimiter="\t"))
    return {
        "path": str(path), "manifest": manifest,
        "decisions": read_tsv(texts["build-choices.tsv"]),
        "scored": read_tsv(texts["scored-main-candidates.tsv"]),
        "inventory": texts["official-plant-scorer-inventory.tsv"]
    }


def check_manifest(before: dict, after: dict) -> None:
    a, b = before["manifest"], after["manifest"]
    keys = ["rules", "round_setup", "grove", "games", "players", "base_seed", "strategy_seed"]
    keys += sorted(set(k for k in a if k.startswith("catalog_sha256.")) | set(k for k in b if k.startswith("catalog_sha256.")))
    mismatches = [(key, a.get(key), b.get(key)) for key in keys if a.get(key) != b.get(key)]
    if mismatches:
        raise InvalidEvidence("Not comparable: manifest input mismatch:\n" + "\n".join(f"{k}: {x!r} != {y!r}" for k,x,y in mismatches))
    if not any(k.startswith("catalog_sha256.") for k in a):
        raise InvalidEvidence("Snapshot manifest has no catalog fingerprints")
    if before["inventory"] != after["inventory"]:
        raise InvalidEvidence("Official card/scorer inventory changed; cannot attribute difference to Compost alone")
    if a.get("policy") == b.get("policy"):
        # Old snapshot labels are not trustworthy after updating the implementation.
        # Never use a matching string as proof of source equivalence.
        pass


def category(row: dict) -> str:
    selected = row["selected_main"]
    if selected == "DRAW": return "DRAW"
    if selected == "ACTIVATE_PLANT": return "PLANT"
    if selected in SLOTS:
        effect = row[SLOTS[selected]]
        return ({COMPOST:"COMPOST", "GAIN_WATER_TOKEN":"WATER", "GAIN_SUNLIGHT_TOKEN":"SUNLIGHT", "MULCH_DIE_FROM_HAND":"MULCH"}.get(effect,"OTHER_ROUND"))
    return "SUPPORT_OR_DONE"


def is_offered(row: dict) -> bool:
    legal = set(row["legal_main_actions"].split("|"))
    return any(row[col] == COMPOST and action in legal and row["first_executable" if action == "ROUND_EFFECT_1" else "second_executable"].lower() == "true"
               for action, col in SLOTS.items())


def decision_index(rows: list[dict]) -> dict:
    # Sequence is deliberately NOT a join key: other action types can alter event numbering.
    # Within each game/round/player, Build opportunities are numbered in observed order.
    counts: dict[tuple, int] = collections.defaultdict(int)
    out = {}
    for row in rows:
        base = (int(row["game"]), int(row["round"]), row["player"])
        counts[base] += 1
        key = (*base, counts[base])
        if key in out: raise InvalidEvidence(f"Duplicate decision key: {key}")
        out[key] = row
    return out



def scored_compost_diagnostics(e: dict) -> dict:
    """Scorer-only margins, not the full engine-legal offer population."""
    slots = {}
    for r in e["decisions"]:
        key = (r["game"],r["round"],r["player"])
        pair=(r["first_effect"],r["second_effect"])
        if key in slots and slots[key] != pair:
            raise InvalidEvidence(f"Round effect list changes within game/round/player: {key}")
        slots[key] = pair
    groups = collections.defaultdict(list)
    for r in e["scored"]:
        groups[(r["game"],r["sequence"],r["round"],r["player"])].append(r)
    total_with_compost=0; comparable=[];chosen=0
    for (game,seq,round_num,player),rows in groups.items():
        effects=slots.get((game,round_num,player))
        if effects is None: continue
        compost_slots = [f"Main(RoundEffect{i+1}" for i,effect in enumerate(effects) if effect == COMPOST]
        compost_entries=[r for r in rows if any(r["candidate"].startswith(slot) for slot in compost_slots)]
        if not compost_entries: continue
        total_with_compost+=1
        if any(r["candidate_selected"].lower()=="true" for r in compost_entries):chosen+=1
        draws=[r for r in rows if r["candidate"].startswith("Main(Draw")]
        if draws:
            try:
                margins=[float(r["candidate_score"])-float(draws[0]["candidate_score"]) for r in compost_entries]
            except (ValueError,TypeError) as exc:
                raise InvalidEvidence(f"Invalid scored candidate numbers at {game}:{seq}") from exc
            comparable.append(max(margins))
    return {"scored_compost_events":total_with_compost,"scored_compost_selected":chosen,
            "compost_vs_draw_scored_events":len(comparable),
            "compost_above_draw_scored_events":sum(x>0 for x in comparable),
            "compost_equal_draw_scored_events":sum(x==0 for x in comparable),
            "compost_below_draw_scored_events":sum(x<0 for x in comparable),
            "average_compost_minus_draw_score":round(sum(comparable)/len(comparable),2) if comparable else None}

def tally(e: dict) -> dict:
    counted = collections.Counter(category(r) for r in e["decisions"])
    offered = [r for r in e["decisions"] if is_offered(r)]
    return {"decisions": len(e["decisions"]), "offered_compost":len(offered),
            "chosen_compost":sum(category(r)=="COMPOST" for r in offered),
            "counts":dict(counted),"scored_compost_diagnostics":scored_compost_diagnostics(e),
            "scored_round_candidates":sum("RoundEffect" in r["candidate"] for r in e["scored"])}


def compare(before: dict, after: dict) -> tuple[dict, list[dict]]:
    check_manifest(before, after)
    a, b = decision_index(before["decisions"]), decision_index(after["decisions"])
    transitions = collections.Counter()
    rows = []
    same_offers = 0
    for key in sorted(set(a) & set(b)):
        old, new = a[key], b[key]
        old_cat, new_cat = category(old), category(new)
        same = (old["round_card"], old["first_effect"], old["second_effect"], old["legal_main_actions"], old["legal_plants"]) == (new["round_card"],new["first_effect"],new["second_effect"],new["legal_main_actions"],new["legal_plants"])
        if same: same_offers += 1
        transitions[(old_cat,new_cat)] += 1
        rows.append({"game":key[0], "round":key[1], "player":key[2], "within_round":key[3],
                     "same_legal_offers":same,"old_action":old_cat,"new_action":new_cat,
                     "old_plant":old["selected_plant"], "new_plant":new["selected_plant"],
                     "old_compost_offered":is_offered(old),"new_compost_offered":is_offered(new),
                     "old_round_card":old["round_card"],"new_round_card":new["round_card"]})
    grouped = collections.defaultdict(list)
    for r in rows: grouped[r["game"]].append(r)
    first_difference = {}
    for game, chunk in grouped.items():
        diff = next((r for r in chunk if r["old_action"] != r["new_action"] or r["old_plant"] != r["new_plant"] or not r["same_legal_offers"]),None)
        if diff: first_difference[game] = f"round {diff['round']} player {diff['player']} opportunity {diff['within_round']}"
    result = {"before":tally(before),"after":tally(after),"matched_positions":len(rows),
              "unmatched_before":len(a)-len(rows),"unmatched_after":len(b)-len(rows),
              "same_offer_positions":same_offers,"changed_actions":sum(r["old_action"]!=r["new_action"] for r in rows),
              "first_recorded_differences":first_difference,
              "transitions":[{"before":u,"after":v,"count":n} for (u,v),n in sorted(transitions.items())]}
    return result, rows


def markdown(result:dict, before:dict, after:dict) -> str:
    old, new = result["before"], result["after"]
    def pct(n,d): return "n/a" if not d else f"{100*n/d:.1f}%"
    out = ["# Human Baseline Build: saved legacy versus forecast-based Compost", "",
        "**Evidence:** observed v38 Build choice snapshots using matched input seeds and official catalogs. **Not a same-state causal comparison.**",
        "", f"- Before: `{before['path']}`", f"- After: `{after['path']}`",
        f"- Games / players: {before['manifest'].get('games')} / {before['manifest'].get('players')}",
        f"- Mechanical / strategy base seeds: {before['manifest'].get('base_seed')} / {before['manifest'].get('strategy_seed')}",
        "", "## Observed choices", "",
        "| Measure | Saved pre-change | New forecast |", "|---|---:|---:|",
        f"| Build events | {old['decisions']} | {new['decisions']} |",
        f"| Legal Compost offers | {old['offered_compost']} | {new['offered_compost']} |",
        f"| Compost chosen | {old['chosen_compost']} | {new['chosen_compost']} |",
        f"| Compost use / legal offer | {pct(old['chosen_compost'], old['offered_compost'])} | {pct(new['chosen_compost'], new['offered_compost'])} |"]
    for cat in CATEGORIES:
        out.append(f"| {cat} selected | {old['counts'].get(cat,0)} | {new['counts'].get(cat,0)} |")
    a=old["scored_compost_diagnostics"];b=new["scored_compost_diagnostics"]
    out += ["", "## Scored Compost compared with scored Draw", "",
        "These counts exclude legal choices removed by the legacy willingness gate before scoring.", "",
        "| Diagnostic | Before | After |", "|---|---:|---:|",
        f"| Compost appeared in a scored Main decision | {a['scored_compost_events']} | {b['scored_compost_events']} |",
        f"| Compost and Draw both scored | {a['compost_vs_draw_scored_events']} | {b['compost_vs_draw_scored_events']} |",
        f"| Compost scored higher than Draw | {a['compost_above_draw_scored_events']} | {b['compost_above_draw_scored_events']} |",
        f"| Compost scored lower than Draw | {a['compost_below_draw_scored_events']} | {b['compost_below_draw_scored_events']} |",
        f"| Mean Compost minus Draw (legacy priority points) | {a['average_compost_minus_draw_score']} | {b['average_compost_minus_draw_score']} |",
        ""]
    out += ["", "## Alignment and limitations", "",
        f"- Comparable ordinal positions: {result['matched_positions']} (same reported legal offers: {result['same_offer_positions']}).",
        f"- Unmatched ordinal positions: old {result['unmatched_before']}, new {result['unmatched_after']}.",
        f"- Different action kinds at matching ordinal positions: {result['changed_actions']}.",
        "- **Critical:** Equal seeds and legal offers do not establish equal dice, Hand state, token state, or RNG state. Later positions can be different because preceding decisions changed the game. Treat shifts as observed behavior, not independent paired causal effects.",
        "- The legacy willingness gate may suppress an engine-legal Compost action before scoring; compare legal offers, not merely scored alternatives.",
        "- A sensible-decision judgment additionally needs the *actual Hand/Discard/Supply*, prospective upgraded die, remaining rounds, relative scores and Buy thresholds at the moment of decision. These are not in the historical decision TSV.",
        "", "## First recorded divergence per game (Build evidence only)", ""]
    for game in sorted(result["first_recorded_differences"]):
        out.append(f"- Game {game}: {result['first_recorded_differences'][game]}")
    if not result["first_recorded_differences"]: out.append("- No differences in the recorded Build choices/offers.")
    out += ["", "## Observed action transitions (ordinal alignment, not same-state)", "",
            "| Old | New | Count |", "|---|---|---:|"]
    for x in result["transitions"]: out.append(f"| {x['before']} | {x['after']} | {x['count']} |")
    out += ["", "## Interpretation / next verification", "",
            "A behavior change is **not automatically an improvement**. Specifically inspect each Compost choice and refusal against actual forecast score breakdown and alternatives. Use deterministic same-state strategy fixtures to establish whether the legacy vs new choice difference is attributable to valuation rather than downstream state divergence. Resource-acquisition personality is not part of the Compost arithmetic; test it independently.", ""]
    return "\n".join(out)


def write_report(before:dict, after:dict, output_dir:Path)->tuple[Path,Path,Path]:
    result, rows = compare(before,after)
    output_dir.mkdir(parents=True,exist_ok=True)
    md=output_dir/"comparison.md"; js=output_dir/"comparison.json"; tsv=output_dir/"aligned-build-choices.tsv"
    md.write_text(markdown(result,before,after),encoding="utf-8")
    js.write_text(json.dumps(result,indent=2)+"\n",encoding="utf-8")
    with tsv.open("w",newline="",encoding="utf-8") as file:
        writer=csv.DictWriter(file,fieldnames=list(rows[0]) if rows else ["game","round","player","within_round"],delimiter="\t")
        writer.writeheader();writer.writerows(rows)
    return md,js,tsv


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--before",type=Path,required=True)
    parser.add_argument("--after",type=Path,required=True)
    parser.add_argument("--output-dir",type=Path,required=True)
    args=parser.parse_args()
    try:
        paths=write_report(read_evidence(args.before),read_evidence(args.after),args.output_dir)
    except (InvalidEvidence, OSError, tarfile.TarError) as err:
        parser.exit(2,f"COMPARISON INCOMPLETE: {err}\n")
    for path in paths: print(f"WROTE: {path}")
    print("STATUS: OBSERVED_CHOICE_COMPARISON_ONLY (not same-state causal proof)")


if __name__=="__main__": main()
