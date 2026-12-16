#!/usr/bin/env python3
"""Fail-closed, content-addressed provenance for v38 and historical research cohorts.

The fingerprint uses repository-relative files, *not* wall-clock time or an
optional Git installation.  Git commit/dirty state is additional evidence.
No previous v37 result is silently relabeled as a v38 result.
"""
import hashlib
import json
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ('THREE_ENGAGEMENTS', 'LEGACY_WHOLE_BATTLE')
# v38-era provenance tool. The v38-01 rulebook was archived on 16 Dec 2026 when v39-01
# became authoritative (same file bytes; v39 research is not supported by this tool).
RULEBOOK = 'doc/legacy/Leaf_and_Let_Die_v38-01.pdf'
# The explicit code surface is intentionally conservative: changing a
# shared executor, policy, card converter or RNG source must invalidate runs.
CODE_TREES = ('src/main/kotlin', 'src/simulation/kotlin')
RESEARCH_TOOLS = (
    'bin/r3a_plant_screen', 'bin/plant_question', 'bin/plant_question_spec.py',
    'bin/plant_question_conditions.py', 'bin/plant_question_pair.py',
    'bin/plant_question_adapt.py', 'bin/r0_audit_inputs.py',
    'bin/lib/research_ruleset_provenance.py', 'bin/audit_authoritative_cards.py',
)
INPUTS = (
    'data/Cultivation_Cards - Root.csv',
    'data/Cultivation_Cards - VF.csv',
    'data/Round_Cards.csv',
    'data/Wisp_Cards.csv',
    'data/research/resync/resync-current.csv',
    'data/research/resync/round-resync-current.csv',
    'data/research/resync/game-rules-current.properties',
)

def checksum(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()

def fingerprint(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':'), ensure_ascii=False).encode()).hexdigest()

def git_revision(root=ROOT):
    try:
        head = subprocess.run(['git', 'rev-parse', '--verify', 'HEAD'], cwd=root,
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                              text=True, check=True).stdout.strip()
        dirty = bool(subprocess.run(['git', 'status', '--porcelain', '--untracked-files=all'],
                                    cwd=root, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                                    text=True, check=True).stdout.strip())
        return {'head': head, 'dirty': dirty}
    except (OSError, subprocess.CalledProcessError):
        return {'head': None, 'dirty': None}

def collect(battle_structure, root=ROOT):
    if battle_structure not in RULES:
        raise ValueError(f'Unsupported Battle structure: {battle_structure!r}')
    root = Path(root).resolve()
    paths = [RULEBOOK, 'build.gradle.kts', 'settings.gradle.kts', *INPUTS, *RESEARCH_TOOLS]
    paths.extend(str(p.relative_to(root)) for tree in CODE_TREES
                 for p in (root / tree).rglob('*.kt'))
    paths = sorted(set(paths))
    missing = [x for x in paths if not (root / x).is_file()]
    if missing:
        raise FileNotFoundError(f'Cannot establish ruleset provenance: missing {missing}')
    hashes = {x: checksum(root / x) for x in paths}
    identity = {
        'schema': 'leaf-ruleset-provenance-v1',
        'battle_structure': battle_structure,
        'game_revision': 'v38-01' if battle_structure == 'THREE_ENGAGEMENTS' else 'pre-v38-Battle-on-v38-01-data',
        'round_pattern': [3, 2, 2],
        'rulebook': {'path': RULEBOOK, 'sha256': hashes[RULEBOOK]},
        'inputs_sha256': {x: hashes[x] for x in INPUTS},
        'source_sha256': fingerprint({x: hashes[x] for x in paths if x not in INPUTS and x != RULEBOOK}),
    }
    identity['fingerprint'] = fingerprint(identity)
    return {**identity, 'git': git_revision(root)}

def compatible(recorded, current):
    """Reject missing/legacy manifests and incompatible loaded rules explicitly."""
    if not isinstance(recorded, dict) or recorded.get('schema') != 'leaf-ruleset-provenance-v1':
        raise ValueError('Missing supported ruleset provenance (historical/unverified cohort)')
    if recorded.get('fingerprint') != current.get('fingerprint') or recorded.get('battle_structure') != current.get('battle_structure'):
        raise ValueError('Ruleset fingerprint mismatch: cannot reuse a different rules/card/source cohort')
    return True
