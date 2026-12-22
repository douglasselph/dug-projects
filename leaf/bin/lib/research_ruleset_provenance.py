#!/usr/bin/env python3
"""Fail-closed, content-addressed provenance for current (v39-02) and historical research cohorts.

The fingerprint uses repository-relative files, *not* wall-clock time or an
optional Git installation.  Git commit/dirty state is additional evidence.
No earlier result is silently relabeled as a current one: v38 cohorts carry
game_revision v38-01 in their recorded manifests and so never match.
"""
import hashlib
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RULES = ('THREE_ENGAGEMENTS', 'LEGACY_WHOLE_BATTLE')
# The rules edition and approved catalog digest come from the Kotlin research identity,
# so the Python tools cannot drift from the engine's own label.
IDENTITY_SOURCE = 'src/main/kotlin/dugsolutions/leaf/v35/common/ResearchIdentity.kt'
CATALOG_EXPORTS = (
    'data/Cultivation_Cards - Root.csv',
    'data/Cultivation_Cards - VF.csv',
    'data/Wisp_Cards.csv',
    'data/Round_Cards.csv',
)
# Rulebook PDFs under doc/rules/ are gitignored, so the identity records the
# expected hash. A local copy, when present, must match it.
RULEBOOK = 'doc/rules/Leaf_and_Let_Die_v39-02small.pdf'
RULEBOOK_SHA256 = '61b6b882c9f4a7a43b3282395ae8c1917b30e20a653a8eaad1584dc63fc48e25'
# Machine-local facts. Callers drop these before hashing plans or run manifests.
LOCAL_FIELDS = ('git', 'rulebook_check')
# The explicit code surface is intentionally conservative: changing a
# shared executor, policy, card converter or RNG source must invalidate runs.
CODE_TREES = ('src/main/kotlin', 'src/simulation/kotlin')
RESEARCH_TOOLS = (
    'bin/r3a_plant_screen', 'bin/plant_question', 'bin/plant_question_spec.py',
    'bin/plant_question_conditions.py', 'bin/plant_question_pair.py',
    'bin/plant_question_adapt.py', 'bin/plant_question_roster.py',
    'bin/plant_question_report.py', 'bin/r0_audit_inputs.py',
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

def research_identity(root=ROOT):
    """Edition and catalog digest, checked against the Kotlin ResearchIdentity."""
    root = Path(root)
    text = (root / IDENTITY_SOURCE).read_text(encoding='utf-8')
    edition = re.search(r'const val EDITION = "([^"]+)"', text)
    approved = re.search(r'APPROVED = "([0-9a-f]{64})"', text)
    if not edition or not approved:
        raise ValueError(f'Cannot read edition and approved catalog digest from {IDENTITY_SOURCE}')
    value = hashlib.sha256()
    for name in CATALOG_EXPORTS:
        value.update(hashlib.sha256((root / name).read_bytes()).digest())
    digest = value.hexdigest()
    if digest != approved.group(1):
        raise ValueError(f'Unsupported research catalog for {edition.group(1)}: {digest}')
    return edition.group(1), digest

def rulebook_status(root=ROOT):
    """Return whether the local rulebook was checked; reject a mismatching copy."""
    local = Path(root) / RULEBOOK
    if not local.is_file():
        return 'absent-locally'
    actual = checksum(local)
    if actual != RULEBOOK_SHA256:
        raise ValueError(f'Rulebook {RULEBOOK} has SHA-256 {actual}, expected {RULEBOOK_SHA256}')
    return 'verified'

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
    paths = ['build.gradle.kts', 'settings.gradle.kts', *INPUTS, *RESEARCH_TOOLS]
    paths.extend(str(p.relative_to(root)) for tree in CODE_TREES
                 for p in (root / tree).rglob('*.kt'))
    paths = sorted(set(paths))
    missing = [x for x in paths if not (root / x).is_file()]
    if missing:
        raise FileNotFoundError(f'Cannot establish ruleset provenance: missing {missing}')
    hashes = {x: checksum(root / x) for x in paths}
    edition, catalog = research_identity(root)
    checked = rulebook_status(root)
    identity = {
        'schema': 'leaf-ruleset-provenance-v1',
        'battle_structure': battle_structure,
        'game_revision': edition if battle_structure == 'THREE_ENGAGEMENTS' else f'pre-v38-Battle-on-{edition}-data',
        'round_pattern': [3, 2, 2],
        'rulebook': {'path': RULEBOOK, 'sha256': RULEBOOK_SHA256},
        'catalog_digest': catalog,
        'inputs_sha256': {x: hashes[x] for x in INPUTS},
        'source_sha256': fingerprint({x: hashes[x] for x in paths if x not in INPUTS}),
    }
    identity['fingerprint'] = fingerprint(identity)
    # Local-only facts stay outside the fingerprint so it is the same on every checkout.
    return {**identity, 'rulebook_check': checked, 'git': git_revision(root)}

def reproducible(provenance):
    """The provenance without machine-local facts, for plan and manifest identity."""
    return {k: v for k, v in provenance.items() if k not in LOCAL_FIELDS}

def compatible(recorded, current):
    """Reject missing/legacy manifests and incompatible loaded rules explicitly."""
    if not isinstance(recorded, dict) or recorded.get('schema') != 'leaf-ruleset-provenance-v1':
        raise ValueError('Missing supported ruleset provenance (historical/unverified cohort)')
    if recorded.get('fingerprint') != current.get('fingerprint') or recorded.get('battle_structure') != current.get('battle_structure'):
        raise ValueError('Ruleset fingerprint mismatch: cannot reuse a different rules/card/source cohort')
    return True
