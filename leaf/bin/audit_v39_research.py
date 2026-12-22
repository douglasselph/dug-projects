"""Read-only v39 input audit. Incompatible research inputs are not engine failures."""
import argparse
import hashlib
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
KOTLIN = ROOT / "src/main/kotlin/dugsolutions/leaf/v35"
DATA = ROOT / "data"
EXPORTS = ("Cultivation_Cards - Root.csv", "Cultivation_Cards - VF.csv",
           "Wisp_Cards.csv", "Round_Cards.csv")


def digest():
    value = hashlib.sha256()
    for filename in EXPORTS:
        value.update(hashlib.sha256((DATA / filename).read_bytes()).digest())
    result = value.hexdigest()
    if f'APPROVED = "{result}"' not in (KOTLIN / "common/ResearchIdentity.kt").read_text():
        raise ValueError(f"Unsupported research catalog for v39-02: {result}")
    return result


def inventory():
    cards = json.loads((ROOT / "doc/rules/V39_01_CATALOG.json").read_text())["cards"]
    definitions = {item["id"] for group in ("Plant", "Wisp") for item in cards[group]}
    baseline = KOTLIN / "player/decision/baseline/card"
    registry = (baseline / "HumanBaselineCardScorerRegistry.kt").read_text()
    mapping = {}
    for path in sorted(baseline.rglob("*Baseline.kt")):
        text = path.read_text()
        names = re.search(r'cardNames\s*=\s*setOf\(([^)]+)\)', text)
        scorer = re.search(r'object\s+(\w+)\s*:', text)
        if not names or not scorer or scorer[1] not in registry:
            continue
        for name in re.findall(r'"([^"]+)"', names[1]):
            if name in mapping:
                raise ValueError(f"Duplicate scorer for {name}")
            mapping[name] = scorer[1]
    if definitions - mapping.keys():
        raise ValueError(f"Missing baseline scorers: {sorted(definitions - mapping.keys())}")
    print(f"{len(definitions)} Plant/Wisp IDs mapped. Historical aliases: {sorted(mapping.keys() - definitions)}")
    print(f"{len(cards['Round'])} Round definitions handled by slot effects")
    return definitions | {item["id"] for item in cards["Round"]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--digest", action="store_true")
    args = parser.parse_args()
    current = digest()
    if args.digest:
        print(current)
        return
    print(f"rules=v39-02 mode=FULL catalog={current}")
    ids = inventory()
    for kind, folder, suffix in (("weights", "ai", "*.weights"), ("overlay", "research", "*.csv")):
        expected = f"# leaf-{kind}-v1 rules=v39-02 mode=FULL catalog={current}"
        for path in sorted((DATA / folder).rglob(suffix)):
            # Published evidence is a record of past runs, never a live input.
            if re.match(r"research/[234]p/results/", path.relative_to(DATA).as_posix()):
                continue
            lines = path.read_text().splitlines()
            body = [line.split("#")[0].strip() for line in lines if line.split("#")[0].strip()]
            status = "identity matches" if lines[:1] == [expected] else "unsupported"
            if kind == "overlay" and len(body) <= 1 and not any(s.startswith("# leaf-") for s in lines):
                status = "empty"
            if kind == "overlay":
                unknown = {row.split(",")[0].strip('" ') for row in body[1:]} - ids
                if unknown:
                    status = f"unsupported IDs {sorted(unknown)}"
            print(f"{path.relative_to(ROOT)}: {status}")


if __name__ == "__main__":
    main()
