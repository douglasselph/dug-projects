#!/usr/bin/env python3
"""R0 audit-only preflight. No game execution, training, or state changes.

Outputs SHA256 inputs and the nine concrete FirstGameDefault Plant titles.
For an optional frozen Buy weights file, validates its recorded titles and
embedded catalog provenance. Kotlin LearnedBuyCardCatalog.prepare remains the
source of truth for checking effect/cost fingerprint compatibility.
"""
import argparse
import csv
import hashlib
import json
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA_FILES = (
    "data/Cultivation_Cards - Root.csv",
    "data/Cultivation_Cards - VF.csv",
    "data/Round_Cards.csv",
    "data/Wisp_Cards.csv",
)
RESEARCH_FILES = (
    "data/research/resync/resync-current.csv",
    "data/research/resync/round-resync-current.csv",
)
SLOTS = (
    ("Root", 5), ("Root", 7), ("Root", 9),
    ("Vine", 7), ("Vine", 9), ("Vine", 11),
    ("Flower", 11), ("Flower", 14), ("Flower", 17),
)


def require(condition, message):
    if not condition:
        raise SystemExit(f"R0 input audit failed: {message}")


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def source_digest():
    digest = hashlib.sha256()
    paths = [ROOT / "build.gradle.kts", ROOT / "settings.gradle.kts"]
    for tree in ("src/main", "src/simulation"):
        paths.extend(p for p in (ROOT / tree).rglob("*") if p.is_file())
    for path in sorted(paths):
        relative = path.relative_to(ROOT).as_posix().encode()
        digest.update(relative + b"\0" + path.read_bytes() + b"\0")
    return digest.hexdigest()


def rows(path):
    with path.open(newline="", encoding="utf-8-sig") as source:
        return list(csv.DictReader(source))


def validate_catalog_slots(cards):
    """Fail closed unless the complete canonical Plant catalog is legal 4 x 9.

    Research resyncs may deliberately change effective card tiers, and must be
    validated separately by bin/validate_plant_slot_market after overrides.
    """
    require(len(cards) == 36, f"Expected 36 Plants, got {len(cards)}")
    counts = Counter((row["type"].strip().title(), int(row["cost"])) for row in cards.values())
    require(set(counts) == set(SLOTS), f"Unexpected/missing canonical Grove slots: {counts}")
    for slot in SLOTS:
        require(counts[slot] == 4, f"Expected four candidates for {slot}, got {counts[slot]}")
    # Stable canonical Grove codes assume alternatives 01 through 04 in every slot.
    expected_ids = {
        f"{kind}_{cost:02d}_{number:02d}"
        for kind, cost in SLOTS for number in range(1, 5)
    }
    require(set(cards) == expected_ids, "Canonical Plant IDs do not cover 01..04 in every Grove slot")
    return counts


def get_weights(path, cards):
    text = path.read_text(encoding="utf-8")
    properties = {}
    for line in text.splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.split("=", 1)
            properties[k.strip()] = v.strip()
    require(properties.get("policy") == "buy-v1", f"Not Buy weights: {path}")
    require(properties.get("trainingStatus") == "trained", f"Not trained Buy weights: {path}")
    card_ids = {k[5:-6] for k in properties if k.startswith("card.") and k.endswith(".title")}
    require(card_ids == set(cards), f"Frozen Buy catalog IDs mismatch: {sorted(card_ids ^ set(cards))}")
    for cid, row in cards.items():
        require(properties.get(f"card.{cid}.title") == row["title"], f"Card title mismatch for {cid}")
        require(properties.get(f"card.{cid}.fingerprint"), f"Missing fingerprint for {cid}")
    require(properties.get("cardCatalogFingerprint"), "Missing saved catalog fingerprint")
    return {
        "path": str(path),
        "sha256": sha256(path),
        "player_count_trained": properties.get("trainingPlayerCount"),
        "trained_grove": properties.get("trainedGrove"),
        "card_catalog_fingerprint_from_weights": properties["cardCatalogFingerprint"],
        "validation_scope": "Recorded titles, card coverage and provenance only; evaluator checks current effect/cost fingerprint",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--weights", action="append", default=[], metavar="FILE",
                        help="Optional frozen trained Buy weights to identify and check for title/ID mismatch")
    parser.add_argument("--out", metavar="FILE", help="Optional JSON output path (default: stdout)")
    args = parser.parse_args()

    path_map = {p: ROOT / p for p in DATA_FILES + RESEARCH_FILES}
    for name in DATA_FILES:
        require(path_map[name].is_file(), f"Missing canonical input: {name}")
    cards = {}
    for name in DATA_FILES[:2]:
        for card in rows(path_map[name]):
            cid = card["name"].removeprefix("z")
            require(cid not in cards, f"Duplicate Plant ID: {cid}")
            cards[cid] = card
    catalog_slots = validate_catalog_slots(cards)
    require(len(rows(path_map[DATA_FILES[2]])) == 12, "Expected 12 Round definitions")
    require(len(rows(path_map[DATA_FILES[3]])) == 12, "Expected 12 Wisp definitions")
    defaults_text = (ROOT / "src/main/kotlin/dugsolutions/leaf/v35/common/FirstGameDefault.kt").read_text()
    default_ids = re.findall(r'"((?:Root|Vine|Flower)_\d{2}_\d{2})"', defaults_text)
    require(len(default_ids) == 9 and len(set(default_ids)) == 9, "FirstGameDefault must select nine distinct Plants")
    grove = []
    for cid, (kind, cost) in zip(default_ids, SLOTS):
        require(cid in cards, f"Missing default Grove card: {cid}")
        card = cards[cid]
        require((card["type"], int(card["cost"])) == (kind, cost), f"Wrong Grove slot: {cid}")
        grove.append({"slot": f"{kind} {cost}", "card_id": cid, "title": card["title"]})
    sapping = cards["Flower_11_03"]
    require((sapping["title"], sapping["type"], int(sapping["cost"])) == ("Sapping Snapdragon", "Flower", 11), "Canonical Sapping title/type/cost changed")
    require("Raise any die +2" in sapping["effect"] and "In its Strike Row" in sapping["effect"], "Unexpected Sapping wording")
    report = {
        "audit": "R0 research-input inventory (read-only)",
        "source_sha256": source_digest(),
        "input_sha256": {name: sha256(path) if path.is_file() else None for name, path in path_map.items()},
        "official_plant_count": len(cards),
        "catalog_slots": [
            {"type": kind, "cost": cost, "candidates": catalog_slots[(kind, cost)]}
            for kind, cost in SLOTS
        ],
        "research_round_structure": "3/2/2",
        "official_round_definition_count": 12,
        "official_wisp_definition_count": 12,
        "grove": {"selection": "FirstGameDefault", "cards": grove},
        "sapping": {"id": "Flower_11_03", "title": sapping["title"], "cost": 11, "canonical_effect_text": sapping["effect"]},
        "frozen_buy_weights": [get_weights((ROOT / name).resolve(), cards) for name in args.weights],
    }
    output = json.dumps(report, indent=2, ensure_ascii=False) + "\n"
    if args.out:
        path = Path(args.out)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(output, encoding="utf-8")
        print(f"R0 input audit: {path}")
    else:
        print(output, end="")


if __name__ == "__main__":
    main()
