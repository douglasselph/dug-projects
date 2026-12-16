#!/usr/bin/env python3
"""Task 11: paired JVM-launch comparison for the baseline resync simulator.

Build is measured separately; each experiment uses identical compiled bytecode,
inputs, game numbers and seeds. Produces machine-readable evidence and fails
closed on any differing report rows.
"""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
from datetime import datetime, timezone

ROOT = Path(__file__).resolve().parents[1]
LEGACY = 'dugsolutions.leaf.simulation.v35.experiment.baseline.BaselineResyncCardBalanceMainKt'
PERSISTENT = 'dugsolutions.leaf.simulation.v35.experiment.baseline.BaselineResyncCardBalanceChunkedMainKt'
PLANT = ROOT / 'data/research/resync/resync-current.csv'
ROUND = ROOT / 'data/research/resync/round-resync-current.csv'


def sha256(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for block in iter(lambda: f.read(1024 * 1024), b''):
            h.update(block)
    return h.hexdigest()


def invoke(command, log, time_file, cwd=ROOT):
    began = time.monotonic()
    with log.open('w') as out:
        result = subprocess.run(['/usr/bin/time', '-v', '-o', str(time_file), *command],
                                cwd=cwd, stdout=out, stderr=subprocess.STDOUT, check=False)
    metrics = {'elapsed_seconds': round(time.monotonic() - began, 4), 'exit_code': result.returncode}
    for line in time_file.read_text(errors='replace').splitlines():
        if 'Maximum resident set size (kbytes):' in line:
            metrics['max_rss_kib'] = int(line.rsplit(':', 1)[-1].strip())
        if 'User time (seconds):' in line:
            metrics['user_cpu_seconds'] = float(line.rsplit(':', 1)[-1].strip())
        if 'System time (seconds):' in line:
            metrics['system_cpu_seconds'] = float(line.rsplit(':', 1)[-1].strip())
    if result.returncode:
        raise RuntimeError(f'Command failed (exit {result.returncode}); see {log}')
    return metrics


def normalize(paths, expected_games, expected_start):
    # Sort by sample plus complete row values, NOT by file/iteration ordering.
    # This makes results independent of chunk-size and per-chunk naming.
    records, header = [], None
    file_hashes = {}
    for p in sorted(paths):
        file_hashes[p.name] = sha256(p)
        with p.open(newline='') as f:
            reader = csv.reader(f, delimiter='\t')
            this_header = next(reader, None)
            if not this_header or 'sample' not in this_header:
                raise AssertionError(f'Missing TSV header or sample column: {p}')
            if header is None:
                header = this_header
            if this_header != header:
                raise AssertionError(f'TSV header differs: {p}')
            for row in reader:
                if len(row) != len(header):
                    raise AssertionError(f'Invalid TSV row width: {p}: {row}')
                records.append(row)
    if not records:
        raise AssertionError('No TSV data')
    sample_idx = header.index('sample')
    counts = {}
    for row in records:
        index = int(row[sample_idx])
        counts[index] = counts.get(index, 0) + 1
    if sorted(counts) != list(range(expected_start, expected_start + expected_games)):
        raise AssertionError('Missing or extraneous global sample indices')
    records.sort(key=lambda r: (int(r[sample_idx]), tuple(r)))
    digest = hashlib.sha256()
    for row in [header, *records]:
        digest.update(('\t'.join(row) + '\n').encode('utf-8'))
    return {'header': header, 'records': records, 'sha256': digest.hexdigest(),
            'rows': len(records), 'samples': len(counts), 'files': file_hashes,
            'rows_per_sample_min': min(counts.values()), 'rows_per_sample_max': max(counts.values())}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--games', type=int, default=1000)
    p.add_argument('--chunk', type=int, default=100)
    p.add_argument('--players', type=int, default=4)
    p.add_argument('--start', type=int, default=0)
    p.add_argument('--seed', type=int, default=120000)
    p.add_argument('--strategy-seed', type=int, default=220000)
    p.add_argument('--grove-seed', type=int, default=320000)
    p.add_argument('--output-root', type=Path, default=ROOT/'output/benchmarks/persistent-jvm-comparison')
    p.add_argument('--skip-build', action='store_true')
    p.add_argument('--memory-sample-every', type=int, default=100)
    p.add_argument('--memory-retained-every', type=int, default=500)
    args = p.parse_args()
    if args.games <= 0 or args.chunk <= 0 or args.start < 0 or args.players not in (2, 3, 4):
        p.error('games/chunk must be positive; start >= 0; players 2..4')
    if not Path('/usr/bin/time').exists():
        p.error('Requires /usr/bin/time (GNU time)')
    stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    dest = args.output_root.resolve()/f'{stamp}-pid{os.getpid()}'
    dest.mkdir(parents=True)
    (dest/'legacy').mkdir()
    (dest/'persistent').mkdir()
    run_args = [f'--players={args.players}', f'--seed={args.seed}',
                f'--strategy-seed={args.strategy_seed}', f'--grove-seed={args.grove_seed}',
                f'--plant-overrides={PLANT}', f'--round-overrides={ROUND}']
    details = {'configuration': vars(args).copy(), 'created_utc': stamp,
               'plant_sha256': sha256(PLANT), 'round_sha256': sha256(ROUND),
               'methodology': 'Sequential legacy JVM per chunk vs one persistent JVM, compiled bytecode identical; build separate.',
               'measurement_caveats': ['Max RSS is process RSS, not Java heap',
                  'Per-chunk peak RSS values cannot be summed to describe peak concurrent memory',
                  'Diagnostic retained heap is post-GC, not peak heap',
                  'First execution may be affected by disk/JIT warmup; repeat paired runs and reverse order for confidence']}
    details['configuration']['output_root'] = str(args.output_root)
    try:
        if not args.skip_build:
            details['build'] = invoke(['./gradlew', '--no-daemon', 'writeSimulationRuntimeClasspath'],
                        dest/'build.log', dest/'build.time')
        cpfile = ROOT/'build/simulation-runtime-classpath.txt'
        if not cpfile.is_file():
            raise RuntimeError(f'Missing {cpfile}: build with ./gradlew writeSimulationRuntimeClasspath')
        classpath = cpfile.read_text().strip()
        if not classpath:
            raise RuntimeError('Simulation runtime classpath is empty')
        java_opts = os.environ.get('JAVA_OPTS', '').split()
        java = ['java', *java_opts, '-cp', classpath]
        details['java_version'] = subprocess.run(['java', '-version'], capture_output=True, text=True).stderr.strip()
        details['git_revision'] = subprocess.run(['git', 'rev-parse', 'HEAD'], cwd=ROOT,
                               capture_output=True, text=True).stdout.strip() or 'archive-without-git'
        # Measure minimal JVM launch overhead separately. This is a lower bound,
        # not the full simulator startup (classpath/Koin/catalog loading).
        startup = []
        for n in range(5):
            startup.append(invoke(['java', '-version'], dest/f'jvm-startup-{n}.log',
                                  dest/f'jvm-startup-{n}.time'))
        details['jvm_startup_probe'] = {
            'minimal_java_version_seconds': [r['elapsed_seconds'] for r in startup],
            'mean_seconds': sum(r['elapsed_seconds'] for r in startup)/len(startup),
            'note': 'Only a minimal JVM-launch lower-bound proxy; does not include simulator initialization.'}
        legacy_runs = []
        for index, first in enumerate(range(args.start, args.start + args.games, args.chunk)):
            count = min(args.chunk, args.start + args.games - first)
            stem = f'sample-{first:06d}-{first+count-1:06d}'
            out = dest/'legacy'/f'{stem}.tsv'
            print(f'Legacy JVM {index+1}: {count} games, first sample {first}', flush=True)
            metrics = invoke([*java, LEGACY, *run_args, f'--start={first}', f'--games={count}', f'--output={out}'],
                             dest/'legacy'/f'{stem}.log', dest/'legacy'/f'{stem}.time')
            legacy_runs.append({'stem': stem, 'games': count, **metrics})
        details['legacy'] = {'chunks': legacy_runs,
            'elapsed_seconds': round(sum(r['elapsed_seconds'] for r in legacy_runs), 4),
            'max_observed_process_rss_kib': max(r['max_rss_kib'] for r in legacy_runs),
            'java_launches': len(legacy_runs)}
        memory_args = []
        if args.memory_sample_every > 0:
            memory_args.append(f'--memory-sample-every={args.memory_sample_every}')
        if args.memory_retained_every > 0:
            memory_args.append(f'--memory-retained-every={args.memory_retained_every}')
        print(f'Persistent JVM: {args.games} games, chunk={args.chunk}', flush=True)
        persist_metrics = invoke([*java, PERSISTENT, *run_args, f'--start={args.start}',
                        f'--games={args.games}', f'--chunk={args.chunk}',
                        f'--output-dir={dest / "persistent"}',
                        f'--source-identity=task11-{stamp}', *memory_args],
                        dest/'persistent.log', dest/'persistent.time')
        details['persistent'] = {**persist_metrics, 'java_launches': 1}
        old = normalize((dest/'legacy').glob('sample-*.tsv'), args.games, args.start)
        new = normalize((dest/'persistent').glob('sample-*.tsv'), args.games, args.start)
        equivalent = old['header'] == new['header'] and old['records'] == new['records']
        details['correctness'] = {'equivalent': equivalent, 'legacy_normalized_sha256': old['sha256'],
            'persistent_normalized_sha256': new['sha256'], 'header': old['header'],
            'legacy_rows': old['rows'], 'persistent_rows': new['rows'],
            'samples': old['samples'], 'per_chunk_legacy_sha256': old['files'],
            'per_chunk_persistent_sha256': new['files']}
        if not equivalent:
            raise AssertionError('Legacy and persistent TSV results DIFFER; no equivalence claim possible')
        details['comparison'] = {'legacy_games_per_second': args.games/details['legacy']['elapsed_seconds'],
            'persistent_games_per_second': args.games/persist_metrics['elapsed_seconds'],
            'speedup_ratio': details['legacy']['elapsed_seconds']/persist_metrics['elapsed_seconds'],
            'time_saved_seconds': details['legacy']['elapsed_seconds']-persist_metrics['elapsed_seconds'],
            'avoided_java_launches': len(legacy_runs)-1,
            'note': 'Time saved includes repeat JVM startup and repeat per-JVM catalog/setup/JIT costs; not pure JVM startup.'}
        mem_file = dest/'persistent'/'memory-diagnostics.tsv'
        if mem_file.exists():
            with mem_file.open(newline='') as f:
                rows = list(csv.DictReader(f, delimiter='\t'))
            retained = [(int(r['completed_games']), int(r['retained_heap_bytes'])) for r in rows
                        if r.get('retained_heap_bytes')]
            details['memory'] = {'retained_heap_checkpoints': retained,
                 'retained_change_bytes': retained[-1][1]-retained[0][1] if len(retained)>1 else None,
                 'heap_sample_count': len(rows)}
        details['status'] = 'PASS: exact normalized report equivalence'
    except Exception as exc:
        details['status'] = 'FAILED or INCOMPLETE'
        details['error'] = str(exc)
        print(f'FAILED: {exc}', file=sys.stderr)
    finally:
        report = dest/'comparison.json'
        report.write_text(json.dumps(details, indent=2, default=str)+'\n')
        lines = ['# Legacy vs persistent JVM baseline comparison', '',
                 f"Status: **{details['status']}**", '',
                 f"Games: {args.games}; chunk: {args.chunk}; players: {args.players}.",
                 f"Research inputs: Plant `{details['plant_sha256']}`, Round `{details['round_sha256']}`.", '']
        if 'comparison' in details:
            c=details['comparison']
            lines += [f"Legacy JVM: {details['legacy']['elapsed_seconds']:.2f}s ({c['legacy_games_per_second']:.2f} games/s)",
                f"Persistent JVM: {details['persistent']['elapsed_seconds']:.2f}s ({c['persistent_games_per_second']:.2f} games/s)",
                f"Speedup: **{c['speedup_ratio']:.3f}x**; avoided JVM launches: {c['avoided_java_launches']}",
                f"Minimal JVM startup probe: {details['jvm_startup_probe']['mean_seconds']:.3f}s on average (not full initialization).",
                'Normalized TSV SHA-256 identical: **yes**.', '']
        lines += ['The test compares the same engine, rules, AI, and reporting code with the same global sample seeds.',
                  'This establishes outcome equivalence for tested samples, not a formal proof for every game state.',
                  'See comparison.json and the per-run *.time/*.log files for detailed memory and timing evidence.', '']
        (dest/'comparison.md').write_text('\n'.join(lines))
        print(f'Comparison report: {report}', flush=True)
    return 0 if details['status'].startswith('PASS') else 1

if __name__ == '__main__':
    sys.exit(main())
