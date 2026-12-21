# Provenance

- **Source games:** `output/playground/pg07-a`, published as `data/research/2p/results/PG-07/short-round-robin`.
  - Roster `frozen-v39-02` (`e8b10fd99196…`), schedule `eb2471e8cc02…`.
  - Seeds 270000–270009 / 370000–370009.
- **Corrects:** `data/research/2p/results/PG-07a/observational-diagnostics`, which is unchanged.
- **Code:** commit `4319d31f` plus the uncommitted observer changes:
  - `GameObservation` (award reconciliation, dice locations, Battle opening draws, dice events, VP effects);
  - the new `OpeningReport`;
  - `ObserveCommand`, which writes it.
  - No change to `src/main`, `build.gradle.kts`, card data, weights, players or the roster.
- **Command,** run 21 Dec 2026. One batch replay of the 60 games, 115 s, one JVM:

      ./gradlew writeSimulationRuntimeClasspath
      bin/playground_challenge observe --out output/playground/pg07-a --into output/playground/pg07b1-observe

  Console output: `observe-console.log`. During development the same command also ran on games 0, 6 and 7 and on all 60 games; only the output of this final run is published.
- **Verification:**
  - `replay-verification.csv`: 60/60 match.
  - The chronicles of games 0 and 59 are byte-identical to the PG-07 publication.
- **Files:**
  - `REPORT.md` and `opening-tables.md`.
  - `awards.csv`: 221 awards matched to their Grafts.
  - `growth-pop-events.csv`: the full PG-07a event list with corrected award sizes.
  - `strike-vp-reconciliation.csv`: one row per player per Battle, 360 rows.
  - `opening-player-results.csv`: 120 rows, covering opening purchases and upgrades by round, dice by location and size before each Battle, next draw against actual opening draw, Doom, replenishment, Pop timing and uses, Strike and Battle VP, accumulated and final VP, and the result.
  - `battle-openings.csv`: 360 rows.
  - `dice-events.csv`: buys, upgrades, gains, Doom, other trash and Mulch storage.
  - `round-dice.csv`: Supply, Discard, Mulch and next draws, per player per round.
  - `plant-purchases.csv`: type, printed cost and amount paid.
  - `replay-verification.csv`.
  - `chronicles/game-006.txt` and `game-007.txt`.
- **Not published:** the other 58 chronicles, kept in `output/playground/pg07b1-observe/chronicles/`. The command regenerates them.
