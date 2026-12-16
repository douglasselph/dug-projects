#!/usr/bin/env python3
"""B08 static guard for official Sunlight, executed from any working directory.

This is a source-path and CSV parity check, NOT a runtime game simulation.
"""
import csv
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
MAIN = ROOT / 'src/main/kotlin'
SIM = ROOT / 'src/simulation/kotlin'
LEGACY = 'RAISE_DIE_PLUS_3'
EXPECTED = {'Resource_Sunlight_Compost', 'Resource_Sunlight_Mulch', 'Resource_Sunlight_Water'}
ALLOWED_LEGACY = {
    'src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffect.kt',
    'src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffectDecisionRequirements.kt',
    'src/main/kotlin/dugsolutions/leaf/v35/effect/DefaultGameEffectExecutor.kt',
    'src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/cultivation/HumanBaselineCultivationStrategy.kt',
    'src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/round/RoundExperimentConfigLoader.kt',
}

def audit(root=ROOT):
    failures = []
    def need(condition, reason):
        if not condition:
            failures.append(reason)
    def source(relative):
        path = root / relative
        if not path.is_file():
            failures.append(f'missing required source: {relative}')
            return ''
        return path.read_text(encoding='utf-8')

    with (root / 'data/Round_Cards.csv').open(newline='', encoding='utf-8-sig') as f:
        cards = list(csv.DictReader(f))
    sunlights = []
    for card in cards:
        for slot in ('effect_1', 'effect_2'):
            name, value = card.get(f'{slot}_title', '').strip(), card.get(f'{slot}_text', '').strip()
            if name.casefold() == 'sunlight':
                sunlights.append((card['name'], card.get('title'), value))
            need(not re.search(r'raise\s+(?:a|any)?\s*die\s*\+\s*3\b', value, re.I), f"obsolete Raise +3 CSV: {card['name']} {slot}")
    need(len(sunlights) == 3, f'expected exactly three Sunlight entries; got {len(sunlights)}')
    need({x[0] for x in sunlights} == EXPECTED, f'incorrect Sunlight card IDs: {sunlights}')
    need(all(phase == 'Cultivation' and effect == 'Gain Sunlight token' for _, phase, effect in sunlights), 'Sunlight Round text/phase differs from official token gain')

    converter = source('src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffectConverter.kt')
    need('register("""Gain Sunlight token""", GameEffect.GAIN_SUNLIGHT_TOKEN)' in converter, 'converter lacks explicit Sunlight token mapping')
    need('retiredSunlightTexts' in converter and 'throw IllegalArgumentException' in converter, 'converter lacks fail-closed obsolete input detection')
    executor = source('src/main/kotlin/dugsolutions/leaf/v35/effect/DefaultGameEffectExecutor.kt')
    need('require(effective.effect != GameEffect.RAISE_DIE_PLUS_3)' in executor, 'executor must reject retired Raise +3')
    need('GameEffect.GAIN_SUNLIGHT_TOKEN' in executor and 'resourceEffects' in executor, 'executor missing token resource routing')
    handler = source('src/main/kotlin/dugsolutions/leaf/v35/effect/handler/ResourceEffectHandler.kt')
    need('request.game.grove.tokens.hasSunlight' in handler and 'gainSunlight(request)' in handler, 'resource handler must guard supply and resolve token gain')
    token = source('src/main/kotlin/dugsolutions/leaf/v35/game/operation/SunlightTokenResolver.kt')
    need('game.grove.tokens.pull(Token.SUNLIGHT)' in token and 'player.tokens.add(token)' in token, 'token gain must transfer from Grove to player')
    need('player.tokens.pull(Token.SUNLIGHT)' in token and 'game.grove.tokens.add(token)' in token, 'token spend must return to Grove')
    requirements = source('src/main/kotlin/dugsolutions/leaf/v35/effect/GameEffectDecisionRequirements.kt')
    # The retired identity may share a grouped `when` arm with other
    # intentionally unsupported effects. It must still appear only in a
    # `-> null` arm, never a choice-producing decision contract.
    null_arms = re.findall(
        r'((?:\s*GameEffect\.[A-Z0-9_]+\s*,?)+)\s*->\s*null',
        requirements,
    )
    retired_is_null = (
        requirements.count('GameEffect.RAISE_DIE_PLUS_3') == 1
        and any('GameEffect.RAISE_DIE_PLUS_3' in arm for arm in null_arms)
    )
    need(retired_is_null, 'retired effect must not require a targeting decision')
    cultivation = source('src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/cultivation/HumanBaselineCultivationStrategy.kt')
    need(re.search(
        r'GameEffect\.GAIN_SUNLIGHT_TOKEN\s*->\s*ResourceAcquisitionPreference\.apply\(\s*'
        r'score\s*=\s*SunlightTokenPriority\.score\(context\)\s*,',
        cultivation
    ) is not None, 'Cultivation should score token acquisition')
    need('require(request.roundCard.firstEffect.effect != GameEffect.RAISE_DIE_PLUS_3' in cultivation, 'Cultivation must reject stale Round effects')
    override = source('src/simulation/kotlin/dugsolutions/leaf/simulation/v35/experiment/round/RoundExperimentConfigLoader.kt')
    need('require(effect != GameEffect.RAISE_DIE_PLUS_3)' in override, 'research resync must reject legacy effect')
    need(not (root / 'src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/cultivation/resource/SunlightPriority.kt').exists(), 'obsolete SunlightPriority scorer still exists')
    for relative_dir in ('src/main/kotlin', 'src/simulation/kotlin'):
        for path in (root / relative_dir).rglob('*.kt'):
            rel = path.relative_to(root).as_posix()
            body = path.read_text(encoding='utf-8')
            if LEGACY in body and rel not in ALLOWED_LEGACY:
                failures.append(f'legacy enum in unexpected production/simulation source: {rel}')
            if rel in ALLOWED_LEGACY and LEGACY in body:
                lines = [line.strip() for line in body.splitlines() if LEGACY in line]
                if rel.endswith('GameEffect.kt'):
                    need(len(lines) == 1 and lines[0] == 'RAISE_DIE_PLUS_3,', f'unexpected legacy enum implementation: {rel}')
                elif rel.endswith('GameEffectDecisionRequirements.kt'):
                    need(retired_is_null, f'legacy decision now executable: {rel}')
                elif rel.endswith('DefaultGameEffectExecutor.kt'):
                    need(all('require(effective.effect !=' in line for line in lines), f'legacy executor path reintroduced: {rel}')
                elif rel.endswith('HumanBaselineCultivationStrategy.kt'):
                    need(all('require(' in line or 'request.roundCard.secondEffect.effect !=' in line for line in lines), f'legacy Cultivation selection reintroduced: {rel}')
                elif rel.endswith('RoundExperimentConfigLoader.kt'):
                    need(all('require(effect !=' in line or 'Obsolete Sunlight' in line for line in lines), f'legacy research resync reintroduced: {rel}')
    return failures

if __name__ == '__main__':
    problems = audit()
    if problems:
        for problem in problems:
            print('FAIL:', problem)
        print('Sunlight rule parity: FAIL')
        sys.exit(1)
    print('Verified: three official Sunlight cards; token conversion and resource transfer; supply guards; obsolete-input rejection; no active Raise +3 path.')
    print('Sunlight rule parity: PASS')
