# Observational diagnostics (PG-07a)

**21 December 2026 · v39-02.** `bin/playground_challenge observe` replays every recorded game of a finished challenge, checks each replay against its recorded result, and reads the replayed games' structured chronicles into measurements. These are exploratory observations: there are no interventions, no causal claims and no balance verdict.

Code:
- `src/simulation/.../playground/observe/`: `GameObservation`, `ChallengeObserver`, `ObservationReport` and `ObservationTables`;
- in `playground/challenge/`: `ChallengeSession` (the one place challenge games are built, shared by run, replay and observe), `ReplayCheck` and `ObserveCommand`.

## Command

```bash
./gradlew writeSimulationRuntimeClasspath
bin/playground_challenge observe --out output/playground/pg07-a --into output/playground/pg07a-observe [--games 0,59]
```

- `--out`: a finished challenge directory. It is only read.
- `--into`: a separate output directory.
- `--games`: limits the replay to some games.
- The command refuses a roster, schedule or participant that differs from what the run recorded. Exit status 1 if any game disagreed or had no recorded result.
- 60 games take about 110 s in one JVM.

## How it works

1. The run's identity rebuilds the recorded schedule. Every game is replayed with the same roster member, seat and both seeds, in one shared session.
2. Each replay is compared with its recorded row: players, seeds, both scores, win shares, winner and rounds. A game that disagrees is written to `replay-verification.csv` as `mismatch`, left out of every table, and printed. It is never replaced or re-seeded.
3. Each finished game's `GameEntry` list is read. Observation happens after the game; nothing is added to play.
   - The chronicles of PG-07 games 0 and 59 replay byte-identical to the published ones.
   - A test plays a game, observes it and plays it again in the same session, with identical results.
4. Games that played out move for move the same are listed: same seeds and seat order, identical chronicle once player names are replaced by seats. These are one observation each.

## Outputs

- `measured-tables.md`: player, matchup, Growth Pop, learned-player and representative-game tables.
- `measurement-definitions.md`: boundaries, attribution, the owned / available / legal / used distinction, and what is not measured.
- Per-game and per-event CSVs:
  - `game-player-results` (one row per player per game);
  - `round-player-results`, `growth-pop-events`, `plant-purchases`, `die-purchases`, `plant-activations`, `battle-summary`;
  - `player-summary`, `matchup-summary`, `replay-verification`, `identical-games`.
- `chronicles/game-NNN.txt`: every game (bulky; publish only the representative games).

## Limits of the chronicle

These are not recorded, and the tool reports them as gaps rather than estimating them:
- Ready, Spent and Dormant Plant states;
- legal Growth Pop offers in Battle;
- Water acquired;
- whether a Support action displaced another;
- the Grove.

## First use: PG-07 round robin (21 Dec 2026)

Published as [PG-07a/observational-diagnostics](../../data/research/2p/results/PG-07a/observational-diagnostics/files/REPORT.md).

- 60/60 games replayed to their recorded results.
- **Growth Pops:**
  - all 120 player-games earned the first Pop and 101 earned both;
  - Pops caused 40% of Plant activations;
  - owned Pops were used in 87% of Battle rounds and 51% of Cultivation rounds;
  - between C and D, the player who reached 5 Plants first won 11 of 16 games.
- **`LB-v39-02-A`:**
  - it buys almost no dice (0.6 a game against 3.4), and its pool falls to 2.6 dice before Battle 3 (against 6.4);
  - it ends 13 of 40 games with no dice;
  - it falls further behind in each Battle (Strike VP 7.9 against 17.4), while its Plant VP is close. *Corrected 21 Dec 2026 (PG-07b.1): the opponents' Strike VP in the same games is 19.25; 17.4 was C's average over all its games.*
- Games 8 = 10 and 9 = 11 were identical: C and D made the same choices against LB on seed pair 1.

## Opening measurements (PG-07b.1, 21 Dec 2026)

`observe` also writes:
- `awards.csv`: each Growth Pop award matched to the Graft that earned it, with sizes before and after;
- `strike-vp-reconciliation.csv`: Strike VP against Battle-round VP and VP effects;
- `opening-player-results.csv`, `battle-openings.csv`, `dice-events.csv` and `round-dice.csv`;
- `opening-tables.md`.

The engine records an award before its Graft entry. PG-07a therefore gave award sizes one short; the corrected values are in [PG-07b/opening-measurements](../../data/research/2p/results/PG-07b/opening-measurements/files/REPORT.md). Dice are split by location, and the next draw is predicted from the engine's rule: the lowest in Supply first, Discard only once Supply is empty, never stored Mulch. All 360 Battle opening draws in the PG-07 games matched that prediction.

**Added 22 Dec 2026 (PG-07b.3).** `observe` also writes `battle-dice.csv`, one row per player and Battle (dice owned, dice the opening draw can reach, every die drawn, Strike totals), and `groves.csv`, the nine Plant stacks of each game. Average roll there is the mean of (sides + 1) / 2.
