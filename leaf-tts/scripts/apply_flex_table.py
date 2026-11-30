#!/usr/bin/env python3
"""Apply the approved resizable Flex Table scene to a local TTS save in-place.

Run from the project root: python3 scripts/apply_flex_table.py --save output/TS_Save_latest.json
"""
import argparse
import json
import os
import tempfile
from pathlib import Path
from flex_table import apply_flex_table, TEMPLATE


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--save', type=Path, default=Path('output/TS_Save_latest.json'))
    p.add_argument('--template', type=Path, default=TEMPLATE)
    args = p.parse_args()
    data = json.loads(args.save.read_text(encoding='utf-8'))
    count = apply_flex_table(data, args.template)
    # Atomic write only after all validation succeeded.
    with tempfile.NamedTemporaryFile('w', encoding='utf-8', dir=args.save.parent,
                                     prefix='.flex-', suffix='.json', delete=False) as fh:
        temp = Path(fh.name)
        json.dump(data, fh, ensure_ascii=False, indent=2)
        fh.write('\n')
    try:
        os.replace(temp, args.save)
    finally:
        temp.unlink(missing_ok=True)
    print(f'Flex Table: added {count} scene objects; Table_None / Flex Table. Save: {args.save}')


if __name__ == '__main__':
    main()
