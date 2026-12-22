#!/usr/bin/env python3
"""Named players for schema v2 Plant questions: which policy discovers, which plays companion, which is held out.

Reads a frozen roster and the player registry without starting a game, and refuses what the runner cannot represent.
The Kotlin QuestionRoster repeats these checks, and verifies every player's recorded inputs, before the first game.
"""
import hashlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ROSTERS = 'data/players/rosters'
REGISTRY = 'data/players/reference-players.properties'
OTHER_AREAS = 'every decision area except Buy'


def need(test, message):
    if not test:
        raise ValueError(message)


def properties(path):
    result = {}
    for number, line in enumerate(Path(path).read_text(encoding='utf-8').splitlines(), 1):
        line = line.strip()
        if not line or line[0] in '#!':
            continue
        key, equals, value = line.partition('=')
        need(equals, f'{path}:{number}: not a key=value line')
        need(key.strip() not in result, f'{path}:{number}: {key.strip()} is repeated')
        result[key.strip()] = value.strip()
    return result


def grouped(values, prefix):
    result = {}
    for key, value in values.items():
        if key.startswith(prefix):
            name, _, field = key[len(prefix):].rpartition('.')
            result.setdefault(name, {})[field] = value
    return result


def resolve(binding, companion, held_out, edition, root=ROOT):
    """The roster and role of every named policy, or ValueError naming the unsupported combination."""
    root = Path(root).resolve()
    need(isinstance(binding, dict) and set(binding) == {'path', 'sha256'}, 'policies.roster needs exactly path and sha256')
    path = (root / str(binding['path'])).resolve()
    need(path.is_file() and path.parent == root / ROSTERS, f'policies.roster.path must be a file in {ROSTERS}')
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    need(digest == binding['sha256'], f'roster digest is {digest}, not the pinned {binding["sha256"]}')
    values = properties(path)
    roster = {k.removeprefix('roster.'): v for k, v in values.items() if k.startswith('roster.')}
    members, diagnostics = grouped(values, 'member.'), grouped(values, 'diagnostic.')
    name = roster.get('name')
    need(roster.get('status') == 'frozen', f'roster {name} is {roster.get("status")}; a Plant question needs a frozen roster')
    need(roster.get('rules') == edition, f'roster {name} plays rules {roster.get("rules")}, not {edition}')
    need(roster.get('players') == '2' and roster.get('mode') == 'FULL', f'roster {name} is not a two-player Full roster')
    registry = grouped(properties(root / REGISTRY), '')

    def member(player, role):
        need(isinstance(player, str) and player, f'{role} must be a roster member name')
        need(player not in diagnostics, f'{player} is a diagnostic player and cannot be {role}')
        need(player in members, f'{player} is not a member of {name}; members: {sorted(members)}')
        need(player in registry, f'{player} is not a registered player')
        return registry[player]

    entry = member(companion, 'the companion')
    need(entry['implementation'] == 'human-baseline' and 'personality' not in entry,
         f'{companion} cannot be the companion: the Buy search builds on the unmodified Human Baseline '
         f'(implementation {entry["implementation"]}, personality {entry.get("personality", "neutral")})')
    need(isinstance(held_out, list) and held_out and len(set(map(str, held_out))) == len(held_out),
         'policies.held_out must name at least one opponent, each once')
    need(companion not in held_out, f'{companion} is the training opponent, so it is not held out')
    opponents = [(player, member(player, 'a held-out opponent')) for player in held_out]
    return {
        'name': name, 'path': binding['path'], 'sha256': digest, 'companion': companion, 'held_out': held_out,
        'roles': [
            role('targeted Buy search', 'discovers', 'Buy', True, 'trained by this question, seeking the target'),
            role('unrestricted Buy search', 'discovers', 'Buy', True, 'trained by this question'),
            role(companion, 'companion', OTHER_AREAS + ' for both Buy searches; every area as the baseline opponent',
                 True, entry['family'])] +
            [role(player, 'held out', 'every area, as an opponent', False, e['family']) for player, e in opponents],
    }


def role(policy, kind, plays, in_training, source):
    return {'policy': policy, 'role': kind, 'plays': plays, 'in_training': in_training, 'source': source}


V1_ROLES = [
    role('targeted Buy search', 'discovers', 'Buy', True, 'trained by this question, seeking the target'),
    role('unrestricted Buy search', 'discovers', 'Buy', True, 'trained by this question'),
    role('human_baseline', 'companion', OTHER_AREAS + ' for both Buy searches; every area as the baseline opponent',
         True, 'canonical Human Baseline, not a named player'),
]


def render(roles):
    lines = ['| Policy | Role | Plays | Seen in training | Source |', '|---|---|---|---|---|']
    lines += [f'| {r["policy"]} | {r["role"]} | {r["plays"]} | {"yes" if r["in_training"] else "no"} | {r["source"]} |'
              for r in roles]
    if not any(r['role'] == 'held out' for r in roles):
        lines += ['', 'No held-out opponent: schema v1 holds out game seeds only.']
    return '\n'.join(lines)
