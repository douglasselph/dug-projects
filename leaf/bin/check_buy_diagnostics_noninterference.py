#!/usr/bin/env python3
"""D10: fail-closed comparison of the same evaluator with diagnostics off/on.

Compares the full market JSON documents (which carry matched win/outcome and
market-telemetry counts), and normalizes stdout by removing only opt-in
progress lines and the diagnostics-related argument-free startup messages.
"""
import json
import pathlib
import re
import sys

root = pathlib.Path(sys.argv[1])
a = json.loads((root/'off/market.json').read_text())
b = json.loads((root/'on/market.json').read_text())
errors = []
if a != b:
    errors.append('market.json differs (game outcomes or telemetry changed)')

def result_lines(where):
    text = (root/where/'evaluation.log').read_text()
    # Gradle task noise may vary; the evaluator's report begins here.
    marker = 'Held-out result'
    if marker not in text:
        raise ValueError(f'{where}: missing evaluator report marker {marker!r}')
    lines = text.split(marker, 1)[1].splitlines()
    return [ln.rstrip() for ln in lines if not re.match(r'^BUILD SUCCESSFUL|^BUILD FAILED|^> Task |^\d+ actionable tasks?', ln.strip())]

try:
    off = result_lines('off')
    on = result_lines('on')
    if off != on:
        mismatch = next(((i, x, y) for i, (x, y) in enumerate(zip(off, on)) if x != y), None)
        errors.append(f'evaluation report differs; first different line: {mismatch or "length differs"}')
except Exception as exc:
    errors.append(str(exc))

required = ['overall-disagreement.tsv', 'card-disagreement.tsv',
            'purchase-substitutions.tsv', 'development-players.tsv',
            'development-plants.tsv', 'development-dice.tsv']
for name in required:
    f = root/'on/diagnostics'/name
    if not f.is_file() or f.stat().st_size == 0:
        errors.append(f'missing/empty diagnostic report: {name}')

verdict = {'passed': not errors, 'errors': errors,
           'checks': ['full market JSON equivalence', 'printed held-out report equivalence', 'required diagnostic files']}
(root/'verdict.json').write_text(json.dumps(verdict, indent=2)+'\n')
print(json.dumps(verdict, indent=2))
if errors:
    raise SystemExit(1)
