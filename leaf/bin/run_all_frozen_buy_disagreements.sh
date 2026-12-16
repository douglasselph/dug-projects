#!/usr/bin/env bash
# Run all 15 frozen official-market Buy learners using the existing D9 launcher.
# Run from the root of the leaf git repository; safe to rerun after interruption.
set -Eeuo pipefail

if [[ ! -x bin/evaluate_buy_disagreements ]]; then
  echo 'ERROR: Run from leaf repository root (missing bin/evaluate_buy_disagreements).' >&2
  exit 2
fi
if [[ -n "$(git status --porcelain --untracked-files=no)" ]]; then
  echo 'ERROR: Tracked source changes are uncommitted; commit or stash first.' >&2
  exit 2
fi

: "${GAMES:=2500}"
: "${CHUNK:=50}"
: "${SEED:=661000}"
: "${STRATEGY_SEED:=761000}"
BASE="output/experiments/human-expert-resync/63c984cf7eeb-plant-c64b7f237909-round-0f7e49ddc5f9/expert-buy-current-market"
RUN_ROOT="$(pwd)"
LOG_DIR="$HOME/Downloads/leaf-frozen-buy-logs"
BUNDLE_DIR="$HOME/Downloads/leaf-frozen-buy-upload"
mkdir -p "$LOG_DIR" "$BUNDLE_DIR/archives"

# Check ALL inputs before starting hours of simulation.
for players in 2 3 4; do
  for learner in 1 2 3 4 5; do
    weights="$BASE/${players}p/weights/learner-${learner}.weights"
    [[ -s "$weights" ]] || { echo "ERROR: Missing weights: $weights" >&2; exit 2; }
  done
done

manifest="$BUNDLE_DIR/manifest.tsv"
printf 'players\tlearner\tweights_sha256\tarchive_file\n' > "$manifest"
index=0
for players in 2 3 4; do
  for learner in 1 2 3 4 5; do
    index=$((index + 1))
    weights="$RUN_ROOT/$BASE/${players}p/weights/learner-${learner}.weights"
    sha="$(sha256sum "$weights" | cut -d' ' -f1)"
    rev="$(git rev-parse HEAD)"
    out="$RUN_ROOT/output/experiments/buy-disagreement/${rev:0:12}-${sha:0:12}-${players}p"
    log="$LOG_DIR/${players}p-learner-${learner}.log"
    echo "[$(date '+%Y-%m-%d %H:%M:%S')] EXPERT $index/15: ${players}p learner-${learner}; games=$GAMES; log=$log"
    WEIGHTS="$weights" PLAYERS="$players" GAMES="$GAMES" CHUNK="$CHUNK" \
      SEED="$SEED" STRATEGY_SEED="$STRATEGY_SEED" OUT_DIR="$out" \
      bin/evaluate_buy_disagreements 2>&1 | tee -a "$log"
    [[ -s "$out/upload-ready-results.tgz" ]] || { echo "ERROR: no archive: $out" >&2; exit 3; }
    name="${players}p-learner-${learner}.tgz"
    cp "$out/upload-ready-results.tgz" "$BUNDLE_DIR/archives/$name"
    printf '%s\t%s\t%s\t%s\n' "$players" "$learner" "$sha" "archives/$name" >> "$manifest"
  done
done

bundle="$HOME/Downloads/leaf-all-15-buy-disagreement-results.tgz"
tmp="$bundle.tmp"
tar -czf "$tmp" -C "$BUNDLE_DIR" manifest.tsv archives
mv "$tmp" "$bundle"
tar -tzf "$bundle" >/dev/null
printf '\nALL 15 COMPLETE\nUPLOAD THIS FILE: %s\n' "$bundle"
