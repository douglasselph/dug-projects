#!/usr/bin/env bash
# Run the official-card Human Baseline balance studies sequentially.
# Run from the leaf repository root after the 4-player study has completed.
set -Eeuo pipefail

if [[ ! -x bin/human_baseline_resync_card_balance ]]; then
  echo 'ERROR: Run this script from the leaf repository root.' >&2
  exit 1
fi

mkdir -p "$HOME/Downloads"

for players in 3 2; do
  log="$HOME/Downloads/official-human-resync-${players}p.log"
  echo "[$(date '+%Y-%m-%d %H:%M:%S %Z')] Starting ${players}-player Human Baseline study: 4800 games (chunk size 50)"
  echo "Log: $log"

  # pipefail means a simulation failure fails the script even though tee succeeds.
  PLAYERS="$players" GAMES=4800 CHUNK=50 \
    bin/human_baseline_resync_card_balance |& tee -a "$log"

  echo "[$(date '+%Y-%m-%d %H:%M:%S %Z')] Completed ${players}-player study"
done

echo "[$(date '+%Y-%m-%d %H:%M:%S %Z')] All overnight studies completed successfully."
