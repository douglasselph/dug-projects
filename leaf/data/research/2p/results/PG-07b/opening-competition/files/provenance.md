# Provenance

- **Games:** 22 Dec 2026, revision 90c2708bfc794bf33412ec28ee29fe55e4eb9abb+uncommitted. Uncommitted at the time: the DF-v39-02-C registration and roster, and observer-only measurement code (battle-dice.csv, groves.csv).
- **Protocol:** written before the games; aa4fbeced5d5b8a6dbfa5d0f018a250f08ee1e4469ccc6fb2da3683d19b9d746 (protocol/protocol-v1.md).
- **Schedule:** one dry run of 50 seed pairs, digest 463c8799c61ef1c0e37a5b0e4cbd1e3094e37470beedd492f99b24f847737ce6 (protocol/dry-run.txt). Played as four shards of 13, 13, 12 and 12 pairs in parallel (shards/launch.sh). The shards, joined and renumbered, reproduce that digest exactly; the report refuses otherwise. merged/ uses the single schedule's game and pair numbers.
- **Observation:** `bin/playground_challenge observe` replayed 300/300 games to their recorded results.
- **Report:** `python3 bin/opening_competition_report.py --run output/playground/pg07b3/run-{0,1,2,3} --observe output/playground/pg07b3/observe-{0,1,2,3} --schedule-digest 463c8799… --out output/playground/pg07b3/report`. Written and tested on the smoke run before the results were read.
- **Cross-check:** win shares, margins and intervals recomputed from the raw shard rows by separate code; identical.
- **Smoke** (seeds 285000/385000, 12 games, smoke/): one run interrupted by SIGINT after its first chunk and resumed (1 chunk skipped, 2 played), 12/12 identical to an uninterrupted run; resume with a changed schedule refused; 12/12 replays match. A first attempt at the interruption failed to start (two launches in the same second race on the latest-log link) and played nothing.
- **Working evidence** (all 300 chronicles and per-shard tables, 33 MB): output/playground/pg07b3, not published.
