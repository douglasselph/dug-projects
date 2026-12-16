#!/usr/bin/env python3
"""Validate and summarize v38 generic Plant-question pilot evidence.

Consumes the *single* archive produced by verify_v38_question_runner, not
individual untracked result files. Does not run Kotlin, train policies, or
produce statistical balance verdicts. Standard output is machine-readable JSON
plus a human-readable Markdown summary and a verified archive in ~/Downloads.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import sys
import tarfile
from collections import Counter
from pathlib import Path

EVIDENCE_SCHEMA = 'plant-question-evidence-v1'
EXPECTED_STAGES = ('paired-frozen', 'adapted-countersearch')
REQUIRED_COLUMNS = {
    'matchup', 'sample', 'role', 'seat', 'win_share', 'final_vp',
    'strike_vp', 'plant_vp', 'target_purchases', 'target_grafted',
    'target_cultivation_resolutions', 'target_battle_resolutions',
    'target_other_resolutions', 'output_resolutions', 'output_immediate_vp',
    'output_die_raise_pips', 'output_drawn_dice', 'output_drawn_pips',
}
OUTPUT_COLUMNS = ('output_resolutions', 'output_immediate_vp',
                  'output_die_raise_pips', 'output_drawn_dice', 'output_drawn_pips')
MECHANICAL_COLUMNS = tuple(x for x in OUTPUT_COLUMNS if x != 'output_resolutions')


class EvidenceError(ValueError):
    """Incomplete, mismatched or unverifiable research output."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def entries(data: bytes) -> dict[str, bytes]:
    out: dict[str, bytes] = {}
    with tarfile.open(fileobj=io.BytesIO(data), mode='r:gz') as archive:
        for member in archive:
            if not member.isfile():
                continue
            if member.name in out:
                raise EvidenceError(f'duplicate archive entry: {member.name}')
            stream = archive.extractfile(member)
            if stream is None:
                raise EvidenceError(f'unreadable archive entry: {member.name}')
            out[member.name] = stream.read()
    return out


def single_suffix(files: dict[str, bytes], suffix: str) -> bytes:
    matches = [value for key, value in files.items() if key.endswith(suffix)]
    if len(matches) != 1:
        raise EvidenceError(f'expected exactly one {suffix}; found {len(matches)}')
    return matches[0]


def read_json(files: dict[str, bytes], filename: str):
    if filename not in files:
        raise EvidenceError(f'missing {filename}')
    return json.loads(files[filename])


def read_tsv(files: dict[str, bytes], suffix: str) -> list[dict[str, str]]:
    data = single_suffix(files, suffix).decode('utf-8-sig')
    reader = csv.DictReader(io.StringIO(data), delimiter='\t')
    if not REQUIRED_COLUMNS.issubset(set(reader.fieldnames or [])):
        raise EvidenceError(f'{suffix}: missing required columns')
    result = list(reader)
    if not result or any(None in row or any(v is None for v in row.values()) for row in result):
        raise EvidenceError(f'{suffix}: empty, truncated or malformed TSV')
    keys = [(r['matchup'], r['sample'], r['role'], r['seat']) for r in result]
    if len(set(keys)) != len(keys):
        raise EvidenceError(f'{suffix}: duplicate sample/role/seat keys')
    return result


def selected(rows, matchup='targeted_vs_unrestricted', role='targeted'):
    out = [r for r in rows if r['matchup'] == matchup and r['role'] == role]
    if not out:
        raise EvidenceError(f'missing {matchup}/{role} observations')
    return out


def numeric_sum(rows, name):
    try:
        return sum(float(row[name]) for row in rows)
    except (ValueError, KeyError) as exc:
        raise EvidenceError(f'non-numeric value in {name}: {exc}') from exc


def checked_summary(rows):
    matched = selected(rows)
    total = len(matched)
    sample_counts = Counter(r['seat'] for r in matched)
    return {
        'observations': total,
        'distinct_samples': len({r['sample'] for r in matched}),
        'seat_observations': dict(sorted(sample_counts.items())),
        'mean_win_share': numeric_sum(matched, 'win_share') / total,
        'mean_final_vp': numeric_sum(matched, 'final_vp') / total,
        'mean_strike_vp': numeric_sum(matched, 'strike_vp') / total,
        'mean_target_purchases': numeric_sum(matched, 'target_purchases') / total,
        'mean_target_grafted': numeric_sum(matched, 'target_grafted') / total,
        'target_effect_resolutions': int(numeric_sum(matched, 'output_resolutions')),
        'target_cultivation_resolutions': int(numeric_sum(matched, 'target_cultivation_resolutions')),
        'target_battle_resolutions': int(numeric_sum(matched, 'target_battle_resolutions')),
        'measured_output': {c: numeric_sum(matched, c) for c in OUTPUT_COLUMNS},
        'target_acquisition_observations': sum(float(r['target_purchases']) > 0 for r in matched),
        'target_activation_observations': sum(float(r['output_resolutions']) > 0 for r in matched),
    }


def check_pair(official, suppressed):
    key = lambda r: (r['matchup'], r['sample'], r['role'], r['seat'])
    a = {key(r): r for r in official}
    b = {key(r): r for r in suppressed}
    if a.keys() != b.keys() or len(a) != len(official) or len(b) != len(suppressed):
        raise EvidenceError('paired frozen official/suppressed keys differ')
    controls = [k for k in a if k[0] == 'unrestricted_vs_baseline']
    if not controls or any(a[k] != b[k] for k in controls):
        raise EvidenceError('unaffected controls differ across frozen intervention')
    affected = [r for r in suppressed if r['matchup'].startswith('targeted_vs_') and r['role'] == 'targeted']
    # RESEARCH_NO_EFFECT may still resolve (and be counted as a resolution);
    # it must not change mechanical state via these output counters.
    if not affected or any(numeric_sum(affected, c) != 0 for c in MECHANICAL_COLUMNS):
        raise EvidenceError('suppressed targeted player has nonzero mechanical effect output')
    diffs = {}
    for column in ('win_share', 'final_vp', 'strike_vp', 'plant_vp'):
        keys = [k for k in a if k[0] == 'targeted_vs_unrestricted' and k[2] == 'targeted']
        diffs[column] = sum(float(b[k][column])-float(a[k][column]) for k in keys)/len(keys)
    return {'pair_keys_match': True, 'untreated_control_identical': True,
            'suppressed_mechanical_output_zero': True,
            'suppressed_noop_resolution_count': int(numeric_sum(affected, 'output_resolutions')),
            'suppressed_minus_official_targeted_vs_unrestricted': diffs}


def summarize_one(question, stage_archives):
    qid = question['id']
    paired = entries(stage_archives['paired-frozen'])
    adapted = entries(stage_archives['adapted-countersearch'])
    paired_manifest = read_json(paired, 'manifest.json')
    adapted_manifest = read_json(adapted, 'manifest.json')
    plan = read_json(paired, 'question-plan.json')
    findings = read_json(paired, 'paired-findings.json')
    if plan['question_id'] != qid or adapted_manifest['question_id'] != qid:
        raise EvidenceError(f'{qid}: question identity mismatch')
    if plan['fingerprint'] != question['plan_fingerprint'] or adapted_manifest['plan_fingerprint'] != question['plan_fingerprint']:
        raise EvidenceError(f'{qid}: question plan fingerprint mismatch')
    p_prov = paired_manifest['ruleset_provenance']
    a_prov = adapted_manifest['ruleset_provenance']
    comparable = lambda v: {k: x for k, x in v.items() if k != 'git'}
    if comparable(p_prov) != comparable(a_prov) or comparable(p_prov) != comparable(plan['ruleset_provenance']):
        raise EvidenceError(f'{qid}: mismatch in ruleset provenance')
    if p_prov['battle_structure'] != 'THREE_ENGAGEMENTS' or p_prov['game_revision'] != 'v38-01':
        raise EvidenceError(f'{qid}: not a v38 THREE_ENGAGEMENTS cohort')
    if adapted_manifest.get('status') != 'EXPLORATORY_NO_BALANCE_VERDICT' or adapted_manifest.get('scope') != 'BUY_POLICY_ONLY':
        raise EvidenceError(f'{qid}: scope or status unexpectedly changed')
    if set(adapted_manifest.get('stages', [])) != {'adapted_training','adapted_evaluation','countersearch_training','countersearch_evaluation'}:
        raise EvidenceError(f'{qid}: expected adapted/countersearch stages missing')
    grove_ids = [x['id'] for x in plan['grove']]
    if len(grove_ids) != 9 or len(set(grove_ids)) != 9 or paired_manifest['selection'][0]['grove'] != grove_ids:
        raise EvidenceError(f'{qid}: actual nine-card Grove differs from plan')
    if plan['target']['id'] not in paired_manifest.get('selected_cards', {}):
        raise EvidenceError(f'{qid}: selected card missing from R3A manifest')
    official = read_tsv(paired, '/context-00/holdout/holdout.tsv')
    suppressed = read_tsv(paired, 'paired-suppressed/holdout.tsv')
    adapted_s = read_tsv(adapted, 'stages/adapted_evaluation/holdout.tsv')
    counter = read_tsv(adapted, 'stages/countersearch_evaluation/holdout.tsv')
    budget = plan['units'][0]['budget']['holdout_games']
    for label, rows in (('official', official), ('suppressed', suppressed),
                        ('adapted', adapted_s), ('countersearch', counter)):
        if len(selected(rows)) != budget or len(rows) != 6 * budget:
            raise EvidenceError(f'{qid}: {label} sample coverage does not match held-out budget')
        if set(r['seat'] for r in selected(rows)) != {'0', '1'}:
            raise EvidenceError(f'{qid}: {label} seat rotation missing')
    pair_check = check_pair(official, suppressed)
    if findings.get('untreated_control') != 'PASS' or findings.get('suppressed_output') != 'PASS':
        raise EvidenceError(f'{qid}: original pair findings did not pass')
    for col, delta in pair_check['suppressed_minus_official_targeted_vs_unrestricted'].items():
        expected = findings['matched_targeted_vs_unrestricted'][col]['paired_mean_delta']
        if abs(delta - expected) > 1e-9:
            raise EvidenceError(f'{qid}: original paired effect delta mismatch ({col})')
    for c in MECHANICAL_COLUMNS:
        if numeric_sum(selected(adapted_s), c) != 0:
            raise EvidenceError(f'{qid}: adapted suppressed target has nonzero mechanical output {c}')
    summaries = {
        'official_frozen': checked_summary(official),
        'suppressed_frozen': checked_summary(suppressed),
        'adapted_suppressed': checked_summary(adapted_s),
        'official_countersearch': checked_summary(counter),
    }
    warnings = []
    if summaries['official_frozen']['target_effect_resolutions'] == 0:
        warnings.append('Official effect not exercised in primary held-out matchup')
    if summaries['official_countersearch']['target_effect_resolutions'] == 0:
        warnings.append('Official effect not exercised during countersearch held-out matchup')
    if summaries['official_frozen']['observations'] < 50:
        warnings.append('Tiny pilot: no precision/uncertainty or card-balance conclusion justified')
    if set(summaries['official_frozen']['seat_observations']) != {'0','1'}:
        warnings.append('Missing a two-player seat in primary matchup')
    return {
        'question_id': qid,
        'target': {'title': plan['target']['title'], 'id': plan['target']['id']},
        'grove': [{'name': c['title'], 'id': c['id']} for c in plan['grove']],
        'plan_fingerprint': plan['fingerprint'],
        'ruleset_fingerprint': p_prov['fingerprint'],
        'policy_scope': 'Buy-only trained; other decisions use existing Human/companion policies',
        'comparison': pair_check,
        'stages': summaries,
        'checks': {'stage_manifests_consistent': True, 'nine_card_grove_identical': True,
                   'paired_suppression_isolated': True, 'adapted_suppression_mechanical_output_zero': True,
                   'countersearch_stage_present': True},
        'assessment': 'INVESTIGATE_INSUFFICIENT_EVIDENCE',
        'warnings': warnings,
    }


def analyze(raw: bytes):
    bundle = entries(raw)
    verification = json.loads(single_suffix(bundle, 'verification/verification.json'))
    if verification.get('status') != 'PASS_TWO_V38_QUESTION_COHORTS_EXPLORATORY_ONLY':
        raise EvidenceError('source verification did not pass all stages')
    if len(verification.get('questions', [])) != 2 or any(step.get('exit_code') != 0 for step in verification['steps']):
        raise EvidenceError('verification questions/stages incomplete')
    all_stages = {}
    hashes = {item['filename']: item['sha256'] for item in verification.get('archives', [])}
    for q in verification['questions']:
        q_archives = {}
        for suffix in EXPECTED_STAGES:
            filename = f"{q['id']}-{suffix}.tgz"
            path = 'stage-archives/' + filename
            if path not in bundle or filename not in hashes or sha256(bundle[path]) != hashes[filename]:
                raise EvidenceError(f'missing or checksum-mismatched stage archive: {filename}')
            q_archives[suffix] = bundle[path]
        all_stages[q['id']] = q_archives
    reports = [summarize_one(q, all_stages[q['id']]) for q in verification['questions']]
    if len({x['target']['id'] for x in reports}) != 2:
        raise EvidenceError('pilot did not test two distinct Plant identities')
    if any(x['ruleset_fingerprint'] != verification['ruleset_provenance']['fingerprint'] for x in reports):
        raise EvidenceError('central verification ruleset fingerprint does not match stages')
    return {
        'schema': EVIDENCE_SCHEMA,
        'verification': 'PASS_TWO_DISTINCT_V38_PLANT_QUESTIONS',
        'ruleset': 'v38-01 / THREE_ENGAGEMENTS',
        'ruleset_fingerprint': verification['ruleset_provenance']['fingerprint'],
        'source_verification_sha256': sha256(raw),
        'interpretation': 'Engineering path proven; NOT card balance, causal adequacy, or expert counterplay verification',
        'assessments': reports,
        'known_limits': [
            'Two-player, one Grove, eight held-out games per matchup; no confident effect sizes',
            'Only Buy policy was searched; Plant activation and tactical policy competence are not established',
            'Effect outputs measure supported mechanical counters, not full downstream causal influence',
            'Only official-versus-target-seat-suppressed effects; pricing, candidates and other player counts not tested',
            'Adapted suppressed search and countersearch completed mechanically, not competitively certified',
            'Prior legacy-rule results remain separate from these v38 cohorts',
        ],
    }


def fmt(n):
    return f'{n:.2f}' if isinstance(n, float) else str(n)


def markdown(report):
    lines = ['# V38 Plant question pilot — standardized evidence', '',
             '**Status: engineering verification passed; card balance NOT assessed.**', '',
             f"Ruleset: `{report['ruleset']}`; fingerprint: `{report['ruleset_fingerprint']}`", '',
             '| Plant | Official effect resolutions (primary matchup) | Suppressed output | Countersearch effect resolutions | Official matched observations |',
             '|---|---:|---|---:|---:|']
    for q in report['assessments']:
        a=q['stages']
        lines.append(f"| {q['target']['title']} | {a['official_frozen']['target_effect_resolutions']} | Zero mechanical output (checked) | {a['official_countersearch']['target_effect_resolutions']} | {a['official_frozen']['observations']} |")
    for q in report['assessments']:
        lines.extend(['',f"## {q['target']['title']}", '',
          f"- ID: `{q['target']['id']}`; plan fingerprint: `{q['plan_fingerprint']}`.",
          f"- Policy scope: {q['policy_scope']}.",
          '- The nine-card Grove is recorded by name and ID in `evidence.json`.',
          '- Frozen official-versus-suppressed pairing keys, unaffected controls, zero suppressed mechanical output, and adapted suppressed zero mechanical output: **PASS**.',
          '- Paired suppressed-minus-official changes (targeted versus unrestricted only): '+', '.join(
              f"{k} {fmt(v)}" for k,v in q['comparison']['suppressed_minus_official_targeted_vs_unrestricted'].items())+'.',
          '- These changes are descriptive, **not** balance or statistically reliable causal conclusions.',
          '', '| Stage | Target observations | Mean target purchases | Effect resolutions | Mean final VP |',
          '|---|---:|---:|---:|---:|'])
        for label, s in q['stages'].items():
            lines.append(f"| {label.replace('_',' ')} | {s['observations']} | {s['mean_target_purchases']:.2f} | {s['target_effect_resolutions']} | {s['mean_final_vp']:.2f} |")
        lines.append('')
        lines.append('**Assessment: Investigate — insufficient evidence.**')
        for warning in q['warnings']:
            lines.append(f'- {warning}.')
    lines.extend(['', '## Research limits', ''])
    lines.extend('- '+x+'.' for x in report['known_limits'])
    lines.extend(['', 'Next: validate full A1.6 reporting/coverage and broaden A1.5 effect conditions before any 36-card balance run.', ''])
    return '\n'.join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('verification_archive', type=Path)
    parser.add_argument('--output-dir', type=Path, default=None,
                        help='report directory (default: ~/Downloads/leaf-v38-question-evidence)')
    args = parser.parse_args(argv)
    try:
        original = args.verification_archive.read_bytes()
        report = analyze(original)
        short_hash = report['source_verification_sha256'][:12]
        directory = args.output_dir or (Path.home()/'Downloads'/f'leaf-v38-question-evidence-{short_hash}')
        directory.mkdir(parents=True, exist_ok=True)
        (directory/'evidence.json').write_text(json.dumps(report, indent=2, sort_keys=True)+'\n', encoding='utf-8')
        (directory/'ASSESSMENT.md').write_text(markdown(report), encoding='utf-8')
        (directory/'input.sha256').write_text(f"{report['source_verification_sha256']}  source-verification.tgz\n")
        (directory/'source-verification.tgz').write_bytes(original)
        path = directory.parent/f'leaf-v38-question-evidence-{short_hash}.tgz'
        with tarfile.open(path, 'w:gz') as tar:
            for filename in ('evidence.json', 'ASSESSMENT.md', 'input.sha256', 'source-verification.tgz'):
                tar.add(directory/filename, arcname='v38-question-evidence/'+filename)
        if not all(filename in entries(path.read_bytes()) for filename in
                   ('v38-question-evidence/evidence.json','v38-question-evidence/ASSESSMENT.md','v38-question-evidence/input.sha256', 'v38-question-evidence/source-verification.tgz')):
            raise EvidenceError('output archive failed verification')
        print(f"VERDICT: {report['verification']}; BOTH CARDS: INVESTIGATE (tiny pilot)")
        print('READ THIS REPORT: '+str(directory/'ASSESSMENT.md'))
        print('UPLOAD THIS FILE: '+str(path))
        return 0
    except (EvidenceError, OSError, KeyError, json.JSONDecodeError, tarfile.TarError) as exc:
        print('EVIDENCE VERIFICATION FAILED: '+str(exc), file=sys.stderr)
        return 1


if __name__=='__main__':
    raise SystemExit(main())
