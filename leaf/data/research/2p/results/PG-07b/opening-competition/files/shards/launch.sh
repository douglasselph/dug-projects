#!/usr/bin/env bash
# PG-07b.3: four seed shards in parallel; each is played, then observed (which replays every game).
set -u
R=data/players/rosters/opening-competition-v39-02.properties; O=output/playground/pg07b3
export JAVA_OPTS=-Xmx2g
shard() {
  LEAF_SIM_LOG=$O/run-$1.log bin/playground_challenge run --roster $R --pairs $3 --seed $((290000+$2)) --strategy-seed $((390000+$2)) --out $O/run-$1 >/dev/null 2>&1 || { echo "run $1 failed"; return 1; }
  LEAF_SIM_LOG=$O/observe-$1.log bin/playground_challenge observe --out $O/run-$1 --into $O/observe-$1 >/dev/null 2>&1 || { echo "observe $1 failed"; return 1; }
  echo "shard $1 done $(date +%T)"
}
shard 0 0 13 & sleep 2; shard 1 13 13 & sleep 2; shard 2 26 12 & sleep 2; shard 3 38 12 &
wait
