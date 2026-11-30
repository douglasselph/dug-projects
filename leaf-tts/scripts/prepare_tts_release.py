#!/usr/bin/env python3
"""Prepare one local Leaf & Let Die TTS release safely.

From the leaf-tts project root:
  python3 scripts/prepare_release.py --rules docs/Leaf_and_Let_Die_v38-01.pdf
  python3 scripts/prepare_release.py --rules docs/Leaf_and_Let_Die_v38-02.pdf --cards

This script stages a local JSON only. Run ./scripts/publish.sh afterwards.
Steam Cloud upload and Workshop publishing are separate operations.
"""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parent.parent
SCRIPTS = ROOT / 'scripts'
sys.path.insert(0, str(SCRIPTS))
from rulebook import update_rulebook
from flex_table import apply_flex_table
from save_release import name_local, revision


def get_settings():
    # Avoid executing arbitrary shell from a Python script; parse the two known
    # project settings in config/tts_workflow.conf.
    values = {}
    for line in (ROOT / 'config/tts_workflow.conf').read_text(encoding='utf-8').splitlines():
        line = line.strip()
        if not line or line.startswith('#') or '=' not in line:
            continue
        key, value = line.split('=', 1)
        values[key.strip()] = value.strip().strip('"').strip("'")
    save_name = values.get('TTS_SAVE_NAME', 'TS_Save_latest.json')
    directory = values.get('TTS_SAVES_DIR', '')
    if not directory:
        raise ValueError('Missing TTS_SAVES_DIR in config/tts_workflow.conf')
    directory = directory.replace('$HOME', str(Path.home())).replace('${HOME}', str(Path.home()))
    return save_name, Path(directory).expanduser()


def run(*argv):
    subprocess.run([sys.executable, *map(str, argv)], cwd=ROOT, check=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--rules', type=Path, required=True, help='Specific rulebook under docs/, e.g. docs/Leaf_and_Let_Die_v38-02.pdf')
    ap.add_argument('--cards', action='store_true', help='Refresh displayed card names/effects from assets/card_data/*.csv')
    ap.add_argument('--source', type=Path, help='Optional input TTS save JSON; defaults to staged output, then Generated')
    args = ap.parse_args()
    os.chdir(ROOT)
    rules_path = (ROOT / args.rules).resolve()
    if not rules_path.is_file() or ROOT / 'docs' not in rules_path.parents:
        ap.error(f'Rulebook must be an existing file inside docs/: {rules_path}')

    save_name, tts_saves = get_settings()
    staged = ROOT / 'output' / save_name
    published = tts_saves / save_name
    source = (ROOT / args.source).resolve() if args.source else next(
        (p for p in (staged, published) if p.is_file()), None)
    if source is None or not source.is_file():
        ap.error(f'No source save found. Expected {staged} or {published}. Use --source if needed.')
    staged.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix='.prepare-release-', dir=staged.parent) as tmp:
        draft = Path(tmp) / 'staged.json'
        shutil.copy2(source, draft)
        if args.cards:
            run(SCRIPTS / 'generate_card_config.py')
            run(SCRIPTS / 'apply_game_box_layout.py', '--save', draft)
            # apply_game_box_layout may choose the most recent PDF; force the
            # *requested* rulebook after all other transformations below.
        data = json.loads(draft.read_text(encoding='utf-8'))
        sacks = [o for o in data.get('ObjectStates', []) if o.get('GUID') == 'b001f3']
        if len(sacks) != 1:
            raise ValueError(f'Expected exactly one Game Box Sack GUID b001f3, found {len(sacks)}')
        update_rulebook(sacks[0], rules_path.relative_to(ROOT))
        apply_flex_table(data)
        data['SaveName'] = name_local(data)
        draft.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
        run(SCRIPTS / 'validate_card_save.py', draft,
            '--config', ROOT / 'config/card_catalog_effects.json')
        os.replace(draft, staged)
    print(f'Prepared LOCAL {revision(data)}: {staged}')
    print('Next: ./scripts/publish.sh')
    print('Then open and check the local release in TTS before creating a cloud release.')
    print('NOTE: Changed image bytes at an existing URL do not automatically update hosted Steam Cloud assets.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        sys.exit(f'ERROR: {exc}')
