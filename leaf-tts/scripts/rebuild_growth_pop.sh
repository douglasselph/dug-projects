#!/usr/bin/env bash
# Add or rebuild the Growth Pop sack in the staged setup save.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
source "$ROOT/config/tts_workflow.conf"
TTS_SAVES_DIR="${TTS_SAVES_DIR/#\~/$HOME}"
cd "$ROOT"
STAGED="$ROOT/output/$TTS_SAVE_NAME"
ACTIVE="$TTS_SAVES_DIR/$TTS_SAVE_NAME"
if [[ "${1:-}" == --help || "${1:-}" == -h ]]; then
  echo 'Usage: ./scripts/rebuild_growth_pop.sh [--middle 7|8] (default: 8)'
  echo 'The matching PNGs must exist in assets/tokens/. Stages only; publish separately.'
  exit 0
fi
if [[ -f "$STAGED" ]]; then
  SAVE="$STAGED"
elif [[ -f "$ACTIVE" ]]; then
  SAVE="$ACTIVE"
else
  echo 'Missing active or staged save; publish or stage a setup save first.' >&2; exit 2
fi
# Accept only the intended option; do not allow overriding save/output paths.
if (($#)) && { (($# != 2)) || [[ "$1" != --middle || ! "$2" =~ ^[78]$ ]]; }; then
  echo 'Usage: ./scripts/rebuild_growth_pop.sh [--middle 7|8]' >&2; exit 2
fi
python3 scripts/build_growth_pop.py --save "$SAVE" --output "$STAGED" "$@"
echo 'Review, then run ./scripts/publish.sh and reload the Generated save in TTS.'
