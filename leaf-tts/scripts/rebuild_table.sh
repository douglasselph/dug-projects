#!/usr/bin/env bash
# Stage the approved Flex Table, preserving current game pieces and hand zones.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
source "$ROOT/config/tts_workflow.conf"
TTS_SAVES_DIR="${TTS_SAVES_DIR/#\~/$HOME}"
cd "$ROOT"
STAGED="$ROOT/output/$TTS_SAVE_NAME"
ACTIVE="$TTS_SAVES_DIR/$TTS_SAVE_NAME"
if [[ ! -f "$STAGED" ]]; then
  if [[ ! -f "$ACTIVE" ]]; then echo 'No staged or published TTS save available' >&2; exit 2; fi
  mkdir -p "$ROOT/output"
  cp "$ACTIVE" "$STAGED"
fi
python3 scripts/apply_flex_table.py --save "$STAGED"
echo 'Flex Table staged. Run ./scripts/publish.sh after other changes.'
