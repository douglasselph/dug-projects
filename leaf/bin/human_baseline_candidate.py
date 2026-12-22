#!/usr/bin/env python3
"""Human Baseline candidate records: bind a player to everything that decides how it plays.

Three commands, run from anywhere (paths resolve from this file's checkout):

  record   Write an immutable candidate record for the clean checkout.
  compare  Recompute the current checkout's identity and list what differs from a record.
  verify   Rebuild the identity from a clean copy of the record's revision, optionally replaying a game there.

Identity versus metadata. ``identity.json`` holds only what decides play: decision code, build files, runtime
assets, resolved settings, the card catalog, the per-area wiring and the randomness rules. Its SHA-256 is the
candidate ID, so unchanged inputs give the same ID on any day and from any commit that holds the same content.
``record.json`` adds what locates and describes it (revision, creation time, evidence, compatibility, status); it is
written once and never overwritten. Nothing here approves, tags or promotes a candidate.

Fails visibly on: uncommitted or untracked inputs, a missing input file, a missing, unknown, duplicated or
non-numeric weight, a missing Battle-structure selection (the runtime would silently default it), card data that
differs from the committed catalog, and per-area wiring that no longer matches the director source.
"""
from __future__ import annotations

import argparse
import datetime as _dt
import hashlib
import io
import json
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

SCHEMA = "leaf.human-baseline-candidate/1"
TOOL_VERSION = 1
DEFAULT_ROOT = Path(__file__).resolve().parents[1]

CODE_DIRS = ("src/main",)
BUILD_FILES = ("build.gradle.kts", "settings.gradle.kts", "gradle.properties",
               "gradle/wrapper/gradle-wrapper.properties", "gradle/wrapper/gradle-wrapper.jar", "gradlew")
CARD_FILES = ("data/Cultivation_Cards - Root.csv", "data/Cultivation_Cards - VF.csv",
              "data/Wisp_Cards.csv", "data/Round_Cards.csv")
PIP_FILE = "data/ai/human-baseline-pip-equivalents.properties"
BATTLE_FILE = "data/research/resync/game-rules-current.properties"
RUNTIME_ASSETS = CARD_FILES + (PIP_FILE, BATTLE_FILE)
CATALOG = "doc/rules/V39_01_CATALOG.json"
PIP_SOURCE = "src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/scoring/PipEquivalents.kt"
BATTLE_SOURCE = "src/main/kotlin/dugsolutions/leaf/v35/game/BattleStructure.kt"
DIRECTOR_SOURCE = "src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/HumanBaselineDecisionDirector.kt"
RULES_EDITION = "v39-02"

# Each decision area and the class the director builds for it (PG-01 review). Checked against the director source.
DECISION_AREAS = {
    "reward": "HumanBaselineRewardStrategy",
    "wound": "HumanBaselineWoundStrategy",
    "placement": "HumanBaselineCreaturePlacementStrategy",
    "cultivation": "HumanBaselineCultivationStrategy",
    "cultivationMain": "HumanCultivationMainPolicy",
    "cultivationSupport": "HumanCultivationSupportPolicy",
    "battle": "HumanBaselineBattleStrategy",
    "battleMain": "HumanBattleMainPolicy",
    "battleSupport": "HumanBattleSupportPolicy",
    "wispPlay": "HumanWispPlayPolicy",
    "buy": "HumanBaselineBuyStrategy",
    "support": "HumanBaselineSupportStrategy",
    "effect": "HumanBaselineEffectStrategy",
}
DIRECTOR_FACTS = {
    "policy": "internal val policy: HumanBaselinePolicy = HumanBaselinePolicy.active()",
    "considersNoEffectActivations": "considersNoEffectActivations = true",
}
# Read only when a caller opts in, so not part of a Human Baseline game (PG-01 review).
EXCLUDED = {
    "data/ai/human-scoring.properties": "read only when GameConfig.humanScoring is set (Compost sweep runners)",
    "data/ai/decision-experiment.properties": "read only when GameConfig.decisionExperiment is set",
    "data/research/resync/resync-current.csv": "pre-v39 resync data; not read by v39 Human Baseline games",
    "data/research/resync/round-resync-current.csv": "pre-v39 resync data; not read by v39 Human Baseline games",
}
PLAYER = {
    "name": "Human Baseline",
    "family": "human-baseline",
    "entry": "StrategyProfile.humanBaseline() -> PlayerDecisionFactory.humanBaseline() -> "
             "DecisionDirector.humanBaseline() -> HumanBaselineDecisionDirector.createDirector()",
    "policy": "HumanBaselinePolicy defaults (HumanBaselinePolicy.active() outside per-seat settings); "
              "ResourcePersonality NEUTRAL; no PurchaseScoreModifier",
    "inherited_companions": "none: every decision area is Human Baseline's own",
    "randomness": "one StrategyRandomizer per seat from StrategySeedStreams(strategySeed, seat, DECISIONS), "
                  "separate from mechanical RNG; ties by BaselineScoreEngine; Buy close calls by CloseCallChooser",
    "search_budget": "none: one-ply scoring; Buy plans at most two purchases (one above six Hand dice)",
}


class CandidateError(Exception):
    """An input that cannot be bound to a recoverable identity."""


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    return sha256_bytes(path.read_bytes())


def canonical(value) -> bytes:
    return (json.dumps(value, sort_keys=True, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def _require(root: Path, rel: str) -> Path:
    path = root / rel
    if not path.is_file():
        raise CandidateError(f"Missing input file: {rel}")
    return path


def code_files(root: Path) -> dict[str, str]:
    files = {}
    for directory in CODE_DIRS:
        base = root / directory
        if not base.is_dir():
            raise CandidateError(f"Missing code directory: {directory}")
        for path in sorted(p for p in base.rglob("*") if p.is_file()):
            files[path.relative_to(root).as_posix()] = sha256_file(path)
    if not files:
        raise CandidateError("No decision code found under " + ", ".join(CODE_DIRS))
    return files


def parse_properties(text: str, source: str) -> dict[str, str]:
    """Simple key=value / key: value properties. A repeated key is an error: java.util.Properties keeps the last."""
    values: dict[str, str] = {}
    for number, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if not line or line[0] in "#!":
            continue
        if line.endswith("\\"):
            raise CandidateError(f"{source}:{number}: line continuations are not supported")
        match = re.match(r"([^=:\s]+)\s*[=:]\s*(.*)$", line)
        if not match:
            raise CandidateError(f"{source}:{number}: not a key=value line: {raw!r}")
        key, value = match.group(1), match.group(2).strip()
        if key in values:
            raise CandidateError(f"{source}:{number}: duplicate key {key!r} (the runtime would silently keep the last)")
        values[key] = value
    return values


def pip_keys(root: Path) -> list[str]:
    text = _require(root, PIP_SOURCE).read_text(encoding="utf-8")
    block = re.search(r"val KEYS: List<String> = listOf\((.*?)\n\s*\)", text, re.S)
    if not block:
        raise CandidateError(f"Cannot find the required weight keys (KEYS) in {PIP_SOURCE}")
    return re.findall(r'"([^"]+)"', block.group(1))


def resolve_pips(root: Path) -> dict[str, str]:
    values = parse_properties(_require(root, PIP_FILE).read_text(encoding="utf-8"), PIP_FILE)
    keys = pip_keys(root)
    missing = [k for k in keys if k not in values]
    unknown = sorted(set(values) - set(keys))
    if missing or unknown:
        raise CandidateError(f"{PIP_FILE}: missing keys {missing}, unknown keys {unknown}")
    for key, value in values.items():
        try:
            float(value)
        except ValueError:
            raise CandidateError(f"{PIP_FILE}: {key}={value!r} is not a number") from None
    return {k: values[k] for k in keys}


def resolve_battle_structure(root: Path) -> str:
    allowed = re.search(r"enum class BattleStructure \{([^}]*)\}", _require(root, BATTLE_SOURCE).read_text(encoding="utf-8"))
    if not allowed:
        raise CandidateError(f"Cannot find enum BattleStructure in {BATTLE_SOURCE}")
    options = [o.strip() for o in allowed.group(1).split(",") if o.strip()]
    values = parse_properties(_require(root, BATTLE_FILE).read_text(encoding="utf-8"), BATTLE_FILE)
    value = values.get("battle.structure", "")
    if not value:
        raise CandidateError(f"{BATTLE_FILE}: battle.structure is not set; the runtime would silently default it, "
                             "so a candidate must state it")
    if value not in options:
        raise CandidateError(f"{BATTLE_FILE}: unsupported battle.structure {value!r} (supported: {options})")
    return value


def resolve_catalog(root: Path) -> dict:
    committed = json.loads(_require(root, CATALOG).read_text(encoding="utf-8"))
    expected = committed.get("catalog_sha256") or {}
    actual = {rel: sha256_file(_require(root, rel)) for rel in CARD_FILES}
    if set(expected) != set(CARD_FILES):
        raise CandidateError(f"{CATALOG} lists {sorted(expected)}, expected {sorted(CARD_FILES)}")
    changed = [rel for rel in CARD_FILES if expected[rel] != actual[rel]]
    if changed:
        raise CandidateError(f"Unsupported catalog change: {changed} differ from {CATALOG}. Audit and record the "
                             "catalog (bin/audit_authoritative_cards.py) before recording a candidate")
    return {"edition": RULES_EDITION, "catalog_set_fingerprint": committed.get("catalog_set_fingerprint"),
            "catalog_sha256": actual}


def resolve_wiring(root: Path) -> dict:
    text = _require(root, DIRECTOR_SOURCE).read_text(encoding="utf-8")
    for area, cls in DECISION_AREAS.items():
        if not re.search(rf"internal val {re.escape(area)}\b[^=\n]*= {re.escape(cls)}\(", text):
            raise CandidateError(f"{DIRECTOR_SOURCE}: decision area {area!r} is no longer built as {cls}; "
                                 "update DECISION_AREAS after review")
        if not re.search(rf"\b{re.escape(area)} = {re.escape(area)}\b", text):
            raise CandidateError(f"{DIRECTOR_SOURCE}: decision area {area!r} is not passed to the DecisionDirector")
    for name, fact in DIRECTOR_FACTS.items():
        if fact not in text:
            raise CandidateError(f"{DIRECTOR_SOURCE}: expected {fact!r} ({name}); update DIRECTOR_FACTS after review")
    return {"decision_areas": DECISION_AREAS, "director": {k: v for k, v in DIRECTOR_FACTS.items()}}


def build_identity(root: Path) -> dict:
    return {
        "schema": SCHEMA,
        "player": PLAYER | resolve_wiring(root),
        "rules": resolve_catalog(root),
        "settings": {"pip_equivalents": resolve_pips(root), "battle.structure": resolve_battle_structure(root)},
        "inputs": {
            "build": {rel: sha256_file(_require(root, rel)) for rel in BUILD_FILES},
            "runtime_assets": {rel: sha256_file(_require(root, rel)) for rel in RUNTIME_ASSETS},
            "code": code_files(root),
        },
    }


def candidate_id(identity: dict) -> str:
    return sha256_bytes(canonical(identity))


# --- git ---------------------------------------------------------------------------------------------------------

def git(root: Path, *args: str, binary: bool = False):
    result = subprocess.run(["git", *args], cwd=root, capture_output=True)
    if result.returncode != 0:
        raise CandidateError(f"git {' '.join(args)} failed: {result.stderr.decode(errors='replace').strip()}")
    return result.stdout if binary else result.stdout.decode().strip()


def require_clean(root: Path, extra: tuple[str, ...] = ()) -> None:
    """Every input must be committed: tracked, unmodified, with nothing untracked or ignored beside it."""
    if git(root, "rev-parse", "--is-inside-work-tree") != "true":
        raise CandidateError("A Git checkout is required")
    tracked = git(root, "status", "--porcelain", "--untracked-files=no", "--", ".")
    if tracked:
        raise CandidateError("Tracked files have uncommitted changes. Commit or revert before recording:\n" + tracked)
    paths = list(CODE_DIRS) + list(BUILD_FILES) + list(RUNTIME_ASSETS) + [CATALOG] + list(extra)
    stray = git(root, "status", "--porcelain", "--untracked-files=all", "--ignored", "--", *paths)
    if stray:
        raise CandidateError("Inputs not recoverable from the revision (untracked or ignored):\n" + stray)


def recovery(root: Path) -> dict:
    prefix = git(root, "rev-parse", "--show-prefix")
    commit = git(root, "rev-parse", "HEAD")
    return {"commit": commit, "path_in_repository": prefix or "./",
            "tree": git(root, "rev-parse", f"HEAD:{prefix}" if prefix else "HEAD^{tree}"),
            "branch": git(root, "branch", "--show-current") or "(detached)"}


def extract(root: Path, commit: str, prefix: str, target: Path) -> None:
    tree = f"{commit}:{prefix}" if prefix not in ("", "./") else commit
    # From a subfolder git archive keeps only that subfolder's paths, so run it from the repository top.
    top = Path(git(root, "rev-parse", "--show-toplevel"))
    data = git(top, "archive", "--format=tar", tree, binary=True)
    if not data.strip(b"\0"):
        raise CandidateError(f"git archive of {tree} produced no files")
    with tarfile.open(fileobj=io.BytesIO(data)) as archive:
        archive.extractall(target, filter="data") if sys.version_info >= (3, 12) else archive.extractall(target)


# --- commands ----------------------------------------------------------------------------------------------------

def evidence_reference(root: Path, evidence: str | None) -> dict | None:
    if not evidence:
        return None
    sums = _require(root, f"{evidence}/SHA256SUMS")
    files = dict(reversed(line.split(None, 1)) for line in sums.read_text().splitlines() if line.strip())
    return {"folder": evidence, "sha256sums_sha256": sha256_file(sums),
            "replay": {"command": ["bin/baseline-game", "--detail", "--players", "2", "--grove", "213414324",
                                   "19121", "29121"],
                       "chronicle": "output/smoke/human-baseline/2-player-mechanical-19121-strategy-29121/chronicle.txt",
                       "chronicle_sha256": files.get("chronicle-2p-pilot-19121-29121.txt")}}


def toolchain() -> dict:
    """Not part of the identity: the Gradle wrapper and Kotlin version (build files) are; the JDK is noted here."""
    try:
        result = subprocess.run(["java", "-version"], capture_output=True, text=True)
        java = (result.stderr or result.stdout).splitlines()[0].strip() if result.returncode == 0 else "unavailable"
    except OSError:
        java = "unavailable"
    return {"java": java, "python": sys.version.split()[0]}


def record(root: Path, out: Path, evidence: str | None, now: _dt.datetime | None = None) -> tuple[Path, bool]:
    require_clean(root, (evidence,) if evidence else ())
    identity = build_identity(root)
    cid = candidate_id(identity)
    folder = out / cid
    identity_bytes = canonical(identity)
    if (folder / "identity.json").exists():
        if (folder / "identity.json").read_bytes() != identity_bytes:
            raise CandidateError(f"{folder}/identity.json exists with different content; a record is never rewritten")
        return folder, False
    folder.mkdir(parents=True, exist_ok=False)
    created = (now or _dt.datetime.now(_dt.timezone.utc)).strftime("%Y-%m-%dT%H:%M:%SZ")
    meta = {
        "candidate_id": cid,
        "status": "draft",
        "created_utc": created,
        "tool_version": TOOL_VERSION,
        "toolchain": toolchain(),
        "recovery": recovery(root),
        "excluded_inputs": EXCLUDED,
        "compatibility": {"rules": [RULES_EDITION], "modes": ["FULL", "TRAINING"], "player_counts_verified": [2],
                          "player_counts_unverified": [3, 4]},
        "known_weaknesses": "doc/playground/BASELINE_REVIEW.md (strategic quirks; PG-02 remaining limits)",
        "runtime_note": "the weights and Battle-structure files load relative to the working directory: run from the "
                        "reconstructed leaf/ root",
        "evidence": evidence_reference(root, evidence),
    }
    (folder / "identity.json").write_bytes(identity_bytes)
    (folder / "record.json").write_bytes(canonical(meta))
    return folder, True


def differences(expected: dict, actual: dict, path: str = "") -> list[str]:
    out: list[str] = []
    for key in sorted(set(expected) | set(actual)):
        where = f"{path}.{key}" if path else key
        if key not in actual:
            out.append(f"removed {where}")
        elif key not in expected:
            out.append(f"added {where}")
        elif isinstance(expected[key], dict) and isinstance(actual[key], dict):
            out += differences(expected[key], actual[key], where)
        elif expected[key] != actual[key]:
            out.append(f"changed {where}: {expected[key]!r} -> {actual[key]!r}")
    return out


def load_record(folder: Path) -> tuple[dict, dict]:
    for name in ("identity.json", "record.json"):
        if not (folder / name).is_file():
            raise CandidateError(f"Not a candidate record: {folder / name} is missing")
    identity = json.loads((folder / "identity.json").read_text(encoding="utf-8"))
    meta = json.loads((folder / "record.json").read_text(encoding="utf-8"))
    if candidate_id(identity) != meta["candidate_id"] or folder.name != meta["candidate_id"]:
        raise CandidateError(f"{folder}: identity.json does not hash to its candidate ID; the record was altered")
    return identity, meta


def compare(root: Path, folder: Path) -> list[str]:
    identity, _ = load_record(folder)
    return differences(identity, build_identity(root))


def verify(root: Path, folder: Path, replay: bool, keep: bool = False) -> dict:
    identity, meta = load_record(folder)
    rec = meta["recovery"]
    work = Path(tempfile.mkdtemp(prefix="leaf-candidate-"))
    report = {"candidate_id": meta["candidate_id"], "commit": rec["commit"], "location": str(work),
              "checked_utc": _dt.datetime.now(_dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")}
    try:
        tree = git(root, "rev-parse", f"{rec['commit']}:{rec['path_in_repository']}"
                   if rec["path_in_repository"] != "./" else f"{rec['commit']}^{{tree}}")
        if tree != rec["tree"]:
            raise CandidateError(f"Revision {rec['commit']} no longer has tree {rec['tree']}")
        extract(root, rec["commit"], rec["path_in_repository"], work)
        diffs = differences(identity, build_identity(work))
        report["identity_matches"] = not diffs
        report["identity_differences"] = diffs
        if replay and not diffs:
            report["replay"] = run_replay(work, meta.get("evidence"))
    finally:
        if not keep:
            shutil.rmtree(work, ignore_errors=True)
    report["verified"] = report.get("identity_matches", False) and (not replay or report.get("replay", {}).get("matches", False))
    return report


def run_replay(work: Path, evidence: dict | None) -> dict:
    if not evidence or not evidence.get("replay", {}).get("chronicle_sha256"):
        raise CandidateError("The record names no replay reference; record it with --evidence")
    spec = evidence["replay"]
    result = subprocess.run(spec["command"], cwd=work, capture_output=True, text=True)
    if result.returncode != 0:
        raise CandidateError(f"Replay failed in {work}:\n{result.stdout[-2000:]}\n{result.stderr[-2000:]}")
    chronicle = work / spec["chronicle"]
    actual = sha256_file(chronicle) if chronicle.is_file() else None
    return {"command": spec["command"], "expected_chronicle_sha256": spec["chronicle_sha256"],
            "actual_chronicle_sha256": actual, "matches": actual == spec["chronicle_sha256"]}

# --- named references (registry) -----------------------------------------------------------------------------------

REGISTRY = "data/players/reference-players.properties"
REGISTRY_FIELDS = ("candidate", "record", "revision", "family", "implementation", "status", "rules", "players",
                   "parent", "purpose", "registered", "approval", "archived", "personality", "weights",
                   "weights_sha256", "opening", "opening_sha256")
# Named ResourcePersonality ids other than neutral (ResourcePersonality.NAMED in Kotlin; a Kotlin test keeps these equal).
PERSONALITIES = ("water-keeper", "battle-preparer", "water-mulch-no-sunlight")
STATUSES = ("provisional", "published", "archive-only", "retired")
NAME_PATTERN = re.compile(r"^[A-Za-z][A-Za-z0-9-]*$")
REGISTRY_HEADER = """# Named reference players. Written by bin/human_baseline_candidate.py register|publish; read by
# ReferencePlayerRegistry (src/simulation). A name is bound to one candidate forever: never edit an entry to point
# elsewhere. Status: provisional (awaiting designer approval), published, archive-only (replays only at its
# revision), retired (kept for historical replay). Not a player input: adding a name changes no candidate identity.
"""


def read_registry(root: Path) -> dict[str, dict[str, str]]:
    path = root / REGISTRY
    if not path.exists():
        return {}
    entries: dict[str, dict[str, str]] = {}
    for key, value in parse_properties(path.read_text(encoding="utf-8"), REGISTRY).items():
        name, _, field = key.partition(".")
        if field not in REGISTRY_FIELDS:
            raise CandidateError(f"{REGISTRY}: unknown field {key!r}")
        entries.setdefault(name, {})[field] = value
    return entries


def write_registry(root: Path, entries: dict[str, dict[str, str]]) -> None:
    lines = [REGISTRY_HEADER]
    for name in sorted(entries):
        lines += [f"{name}.{field}={entries[name][field]}" for field in REGISTRY_FIELDS if field in entries[name]]
        lines.append("")
    path = root / REGISTRY
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines), encoding="utf-8")


def register(root: Path, name: str, folder: Path, status: str, purpose: str, parent: str | None,
             players: str, today: str | None = None, personality: str | None = None,
             weights: Path | None = None, opening: Path | None = None) -> bool:
    """Bind [name] to the record in [folder]. Returns False when the identical entry already exists.

    With [weights], a trained learned Buy weights file inside the checkout, the name is a learned-buy player: the
    record's code in every area except Buy, which the weights decide. The file is bound by its SHA-256.

    With [opening], an opening profile file under data/players/opening/, the name is an opening-profile player: the
    record's Human Baseline with that profile's Buy preference before Battle 1 (Playground PG-07b.2). The file is bound
    by its SHA-256, and it binds its own source files; ReferencePlayerRegistry checks both on every load.
    """
    if not NAME_PATTERN.match(name):
        raise CandidateError(f"Invalid name {name!r}: letters, digits and '-' only, starting with a letter")
    if personality is not None and personality not in PERSONALITIES:
        raise CandidateError(f"Unknown resource personality {personality!r}; named: {', '.join(PERSONALITIES)} "
                             "(leave it out for the unmodified, neutral player)")
    if status not in ("provisional", "archive-only"):
        raise CandidateError("A new name starts provisional or archive-only; publishing needs the designer's approval")
    identity, meta = load_record(folder)
    rules = identity["rules"]["edition"]
    if not re.fullmatch(rf"[A-Za-z]+-{re.escape(rules)}-[A-Z]+", name):
        raise CandidateError(f"Invalid name {name!r}: a reference name carries its rules version and a letter, "
                             f"e.g. HB-{rules}-A")
    try:
        record_path = folder.resolve().relative_to(root.resolve()).as_posix()
    except ValueError:
        raise CandidateError(f"The record must live inside the checkout: {folder}") from None
    if not (root / record_path / "identity.json").is_file():
        raise CandidateError(f"Record not found in the checkout: {record_path}")
    weights_path = weights_sha = None
    if weights is not None:
        if personality is not None:
            raise CandidateError("A learned buyer takes no personality; the personality acts only on the baseline")
        try:
            weights_path = weights.resolve().relative_to(root.resolve()).as_posix()
        except ValueError:
            raise CandidateError(f"The weights file must live inside the checkout: {weights}") from None
        if weights_path.startswith("output/"):
            raise CandidateError(f"Copy the weights under data/ first: output/ is not tracked ({weights_path})")
        content = (root / weights_path).read_bytes()
        text = content.decode("utf-8")
        header = text.splitlines()[0] if text else ""
        if not header.startswith("# leaf-weights-v1 ") or f" rules={rules} " not in header + " ":
            raise CandidateError(f"{weights_path} is not a {rules} weights file (header: {header!r})")
        if "policy=buy-v1" not in text.splitlines() or "trainingStatus=trained" not in text.splitlines():
            raise CandidateError(f"{weights_path} is not a trained learned Buy policy")
        weights_sha = hashlib.sha256(content).hexdigest()
    opening_path = opening_sha = None
    if opening is not None:
        if personality is not None or weights is not None:
            raise CandidateError("An opening profile takes no personality or weights; it plays the record's Human Baseline")
        try:
            opening_path = opening.resolve().relative_to(root.resolve()).as_posix()
        except ValueError:
            raise CandidateError(f"The opening profile must live inside the checkout: {opening}") from None
        if not opening_path.startswith("data/players/opening/"):
            raise CandidateError(f"An opening profile lives under data/players/opening/, not {opening_path}")
        content = (root / opening_path).read_bytes()
        header = content.decode("utf-8").splitlines()[0] if content else ""
        if header.strip() not in (f"# leaf-opening-profile-v{v} rules={rules}" for v in (1, 2, 3)):
            raise CandidateError(f"{opening_path} is not a {rules} opening profile (header: {header!r})")
        if header.startswith("# leaf-opening-profile-v3 ") and not parent:
            raise CandidateError("A v3 opening profile reweights its parent's Buy: give --parent (e.g. HB-v39-02-C)")
        opening_sha = hashlib.sha256(content).hexdigest()
    if identity["player"]["family"] != "human-baseline" and opening_sha:
        raise CandidateError("An opening profile plays a Human Baseline record")
    entries = read_registry(root)
    for other, entry in entries.items():
        if (other != name and entry.get("candidate") == meta["candidate_id"]
                and entry.get("personality") == personality and entry.get("weights_sha256") == weights_sha
                and entry.get("opening_sha256") == opening_sha):
            settings = f" with personality {personality}" if personality else ""
            settings += f" with weights {weights_sha[:12]}" if weights_sha else ""
            settings += f" with opening profile {opening_sha[:12]}" if opening_sha else ""
            raise CandidateError(f"Candidate {meta['candidate_id'][:12]}{settings} is already registered as {other}")
    if parent and parent not in entries:
        raise CandidateError(f"Unknown parent {parent!r}")
    entry = {"candidate": meta["candidate_id"], "record": record_path, "revision": meta["recovery"]["commit"],
             "family": identity["player"]["family"], "implementation": identity["player"]["family"],
             "status": status, "rules": rules, "players": players, "purpose": purpose}
    if weights_sha:
        entry["family"] = entry["implementation"] = "learned-buy"
    if opening_sha:
        entry["implementation"] = "opening-profile"
    if parent:
        entry["parent"] = parent
    if personality:
        entry["personality"] = personality
    if weights_sha:
        entry["weights"] = weights_path
        entry["weights_sha256"] = weights_sha
    if opening_sha:
        entry["opening"] = opening_path
        entry["opening_sha256"] = opening_sha
    existing = entries.get(name)
    if existing is not None:
        same = {k: v for k, v in existing.items() if k != "registered"} == entry
        if same:
            return False
        if existing.get("candidate") != entry["candidate"]:
            raise CandidateError(f"{name} is already bound to candidate {existing.get('candidate', '?')[:12]}; "
                                 "a name is never reused for different contents")
        raise CandidateError(f"{name} already exists with different details; registry entries are not edited")
    entry["registered"] = today or _dt.date.today().isoformat()
    entries[name] = entry
    write_registry(root, entries)
    return True


def publish(root: Path, name: str, approval: str) -> None:
    """Publish a provisional name. Run only on the designer's explicit approval, which is recorded verbatim."""
    entries = read_registry(root)
    entry = entries.get(name)
    if entry is None:
        raise CandidateError(f"Unknown name {name!r}")
    if entry["status"] != "provisional":
        raise CandidateError(f"{name} is {entry['status']}; only a provisional name can be published")
    if not approval.strip():
        raise CandidateError("Publishing needs the designer's approval text")
    entry["status"] = "published"
    entry["approval"] = approval.strip().replace("\n", " ")
    write_registry(root, entries)


def archive(root: Path, name: str, reason: str) -> None:
    """Mark a provisional or published name archive-only: it then replays only at its own revision. The reason is
    recorded verbatim; the candidate binding is never changed."""
    entries = read_registry(root)
    entry = entries.get(name)
    if entry is None:
        raise CandidateError(f"Unknown name {name!r}")
    if entry["status"] not in ("provisional", "published"):
        raise CandidateError(f"{name} is {entry['status']}; only a provisional or published name can be archived")
    if not reason.strip():
        raise CandidateError("Archiving needs a reason")
    entry["status"] = "archive-only"
    entry["archived"] = reason.strip().replace("\n", " ")
    write_registry(root, entries)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT, help="leaf/ checkout (default: this one)")
    sub = parser.add_subparsers(dest="command", required=True)
    rec = sub.add_parser("record", help="write an immutable record for the clean checkout")
    rec.add_argument("--out", type=Path, default=Path("build/reports/human-baseline-candidates"))
    rec.add_argument("--evidence", default="doc/playground/evidence/pg02-candidate",
                     help="fixture folder with SHA256SUMS whose chronicle is the replay reference ('' for none)")
    cmp_ = sub.add_parser("compare", help="list how the current checkout differs from a record")
    cmp_.add_argument("record", type=Path)
    ver = sub.add_parser("verify", help="rebuild the identity from a clean copy of the record's revision")
    ver.add_argument("record", type=Path)
    ver.add_argument("--replay", action="store_true", help="also build and replay the reference game there")
    ver.add_argument("--keep", action="store_true", help="keep the clean copy for inspection")
    ver.add_argument("--report", type=Path, help="write the verification report here (never into the record)")
    reg = sub.add_parser("register", help="bind a name to a record (provisional or archive-only)")
    reg.add_argument("name")
    reg.add_argument("record", type=Path)
    reg.add_argument("--status", default="provisional", choices=("provisional", "archive-only"))
    reg.add_argument("--purpose", required=True)
    reg.add_argument("--parent")
    reg.add_argument("--players", default="2", help="comma-separated player counts the evidence supports")
    reg.add_argument("--personality", choices=PERSONALITIES,
                     help="play the record's code with this named resource personality (a separate player)")
    reg.add_argument("--weights", type=Path,
                     help="a trained learned Buy weights file under data/: a learned-buy player on the record's code")
    reg.add_argument("--opening", type=Path,
                     help="an opening profile under data/players/opening/: the record's Human Baseline with that "
                          "profile's Buy preference before Battle 1")
    pub = sub.add_parser("publish", help="publish a provisional name, on the designer's approval only")
    pub.add_argument("name")
    pub.add_argument("--approval", required=True, help="who approved, when, and what")
    arc = sub.add_parser("archive", help="mark a name archive-only (replays only at its revision)")
    arc.add_argument("name")
    arc.add_argument("--reason", required=True, help="why, when, and who decided")
    args = parser.parse_args(argv)
    root = args.root.resolve()
    try:
        if args.command == "record":
            out = args.out if args.out.is_absolute() else root / args.out
            folder, created = record(root, out, args.evidence or None)
            meta = json.loads((folder / "record.json").read_text())
            print(f"{'Recorded' if created else 'Already recorded'} candidate {folder.name}")
            print(f"  folder:  {folder}")
            print(f"  status:  {meta['status']} (nothing approved, tagged or promoted)")
            print(f"  commit:  {meta['recovery']['commit']}  created {meta['created_utc']}")
        elif args.command == "register":
            changed = register(root, args.name, args.record.resolve(), args.status, args.purpose, args.parent,
                               args.players, personality=args.personality,
                               weights=args.weights, opening=args.opening)
            print(f"{'Registered' if changed else 'Already registered'} {args.name} ({args.status}) in {REGISTRY}")
        elif args.command == "publish":
            publish(root, args.name, args.approval)
            print(f"Published {args.name} in {REGISTRY}")
        elif args.command == "archive":
            archive(root, args.name, args.reason)
            print(f"Archived {args.name} (archive-only) in {REGISTRY}")
        elif args.command == "compare":
            diffs = compare(root, args.record.resolve())
            print("No differences: same identity" if not diffs else "\n".join(diffs))
            return 0 if not diffs else 1
        else:
            report = verify(root, args.record.resolve(), args.replay, args.keep)
            text = json.dumps(report, indent=2)
            if args.report:
                args.report.parent.mkdir(parents=True, exist_ok=True)
                args.report.write_text(text + "\n")
            print(text)
            return 0 if report["verified"] else 1
    except CandidateError as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
