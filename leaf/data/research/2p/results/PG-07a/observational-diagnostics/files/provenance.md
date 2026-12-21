# Provenance

- Source run: `output/playground/pg07-a`, the 60-game round robin published as `data/research/2p/results/PG-07/short-round-robin`. The rerun `pg07-b` is not used.
  - Roster `frozen-v39-02`, digest `e8b10fd99196…`. Schedule `eb2471e8cc02…`.
  - Mechanical seeds 270000–270009, strategy seeds 370000–370009.
- Code: commit `b59bc10c` plus the uncommitted observation code:
  - `src/simulation/.../playground/observe/`;
  - `ChallengeSession`, `ReplayCheck` and `ObserveCommand` in `playground/challenge/`.
  - No change to `src/main`, `build.gradle.kts`, card data, weights or player definitions. `scripts/check_pg06` still matches.
- Command, run 21 Dec 2026, 60 games in 111 s, one JVM:

      ./gradlew writeSimulationRuntimeClasspath
      bin/playground_challenge observe --out output/playground/pg07-a --into output/playground/pg07a-observe

  Console output: `observe-console.log`.
- Verification: `replay-verification.csv`, 60/60 match. The replayed chronicles of games 0 and 59 are byte-identical to `PG-07/short-round-robin/files/pg07-a/replay-game-{0,59}.txt`.
- Not published: chronicles of the other 53 games (4.7 MB; `output/playground/pg07a-observe/chronicles/`). Rerunning the command reproduces them.
- Files:
  - `REPORT.md`: interpretation. `measured-tables.md`: generated tables. `measurement-definitions.md`: definitions.
  - `game-player-results.csv`: 120 rows. `round-player-results.csv`: one row per player per round.
  - `growth-pop-events.csv`, `plant-purchases.csv`, `die-purchases.csv`, `plant-activations.csv`, `battle-summary.csv`.
  - `player-summary.csv`, `matchup-summary.csv`, `replay-verification.csv`, `identical-games.csv`, `examples.tsv`.
  - `chronicles/game-NNN.txt` for the representative games.
