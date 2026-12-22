# Two-player challenge (PG-07)

**21 December 2026 · v39-02.** `bin/playground_challenge` schedules, plays, reconciles, compares and replays a two-player challenge on a frozen roster, or on an experimental one (PG-07b.2: digest-pinned, provisional members allowed, see [OPENING_PROFILES.md](OPENING_PROFILES.md)). An exploratory roster is refused. It is a plumbing check: it gives no balance verdict. Code: `src/simulation/.../playground/challenge/`.

## Commands

```bash
./gradlew writeSimulationRuntimeClasspath           # after any source change
bin/playground_challenge dry-run                     # frozen-v39-02, round robin, 10 seed pairs
bin/playground_challenge run --out output/playground/<run>
bin/playground_challenge report --out output/playground/<run> [--compare output/playground/<other>]
bin/playground_challenge replay --out output/playground/<run> --game N [--chronicle FILE]
bin/playground_challenge observe --out output/playground/<run> --into output/playground/<dir> [--games N,N]
```

`observe` replays and verifies every recorded game and writes observational diagnostics; see [OBSERVATIONS.md](OBSERVATIONS.md). Run, replay and observe build games through one `ChallengeSession`, so they cannot drift apart.

Options for `dry-run` and `run`:
- `--roster PATH` (default `data/players/rosters/frozen-v39-02.properties`);
- `--format round-robin|challenge`, with `--candidate NAME` for a challenge;
- `--pairs N` (default 10);
- `--seed N` and `--strategy-seed N` (defaults 270000 and 370000);
- `--mirrors`;
- `--chunk N` (default 10 games).

Every run writes a log under `output/logs/` and prints its `tail -f` command first. The challenge runs only through direct Java: `build.gradle.kts` is a recorded input of every reference player, so adding a Gradle task for it would change all their identities.

## Schedule (dry run)

- **Matchups.** A round robin pairs every two competitive members: M × (M − 1) / 2 matchups. A challenge pairs the candidate with each other member: M − 1. Mirrors are added only with `--mirrors` and reported separately. Diagnostics and unfilled slots are listed as exclusions and never scheduled.
- **Pairing unit.** One seed pair (mechanical seed + strategy seed) played in both seat orders. Every matchup uses the same seed pairs. Games are ordered pair by pair across matchups, so a partial run covers every matchup evenly.
- **Refusals.** The schedule is refused, with every reason listed, for:
  - a roster that isn't frozen;
  - a player count other than 2;
  - overlapping mechanical and strategy seed ranges;
  - seeds that overlap a learned member's recorded training seeds;
  - a bad candidate, or fewer than one pair.
- **Checks printed:** pair count, games, seat rotation, matched seeds, exclusions and roster digest. The schedule's SHA-256 identifies it.

## Run, resume and identity

The runner reuses the chunked experiment runner (progress with ETA) and its crash-safe chunk files:
- `sample-XXXXXX-XXXXXX.tsv`, one row per game;
- a `.complete` marker, written last;
- a per-chunk `.log`.

An interrupted chunk is replayed from its first game; committed chunks are skipped.

`challenge.properties` records the roster name and digest, the schedule digest, the seeds, the chunk size, each member's identity (candidate, personality, weights digest, family, status), the revision and a fingerprint. The fingerprint also covers the challenge code. Resuming with any of these changed is refused, and the message names what differs. A game that throws is recorded as an error row; the run goes on.

## Report

`report.md` contains:
- **Reconciliation:** scheduled, completed, OK, ties, errors, missing games, and rows that disagree with the schedule. Only chunks with a valid marker count.
- **Each matchup:** the first-named player's win share (a tie counts half), a 95% interval with the seed pair as the unit, average VP of each player, and win share by seat.
- **Mirrors**, separately.
- **Families:** equal weight per matchup against other families. Within-family matchups are listed as relatives, not as independent confirmation.

`--compare` checks another run on the same roster game by game. It refuses runs on a different roster, because new opposition is reported separately.

## Short authorized run (21 Dec 2026)

Round robin on `frozen-v39-02` (`e8b10fd9…`), 10 seed pairs (mechanical 270000–270009, strategy 370000–370009), 60 games, chunks of 10. Schedule `eb2471e8…`. Evidence: [`data/research/2p/results/PG-07/short-round-robin/`](../../data/research/2p/results/PG-07/short-round-robin/). Revision `f1bcd8ee` plus the then-uncommitted challenge code.

| Step | Command | Result |
|---|---|---|
| Interrupt | `run --out output/playground/pg07-a`, SIGINT after chunk 2 | chunks 1–2 committed; chunk 3 left uncommitted |
| Partial report | `report --out output/playground/pg07-a` | 60 scheduled, 20 completed, 40 missing |
| Resume | the same `run` command | chunks 1–2 skipped, 40 games played (1m31s); 60/60 OK, 0 errors, 0 missing, 0 disagreeing |
| Uninterrupted | `run --out output/playground/pg07-b` | 60 games (1m53s) |
| Compare | `report --out …/pg07-a --compare …/pg07-b` | identical schedules; 60 games in both, 60 identical |
| Replay | `replay --game 0` and `--game 59` | both match the recorded rows; chronicles kept |

**Matchups** (first-named player's win share; ± is a 95% interval over 10 seed pairs):

| Matchup | Win share | ± | VP | First in seat 1 / seat 2 |
|---|---:|---:|---:|---:|
| `HB-v39-02-C` vs `HB-v39-02-D` (relatives) | 50.0% | 14.6 | 38.1 / 33.5 | 40% / 60% |
| `HB-v39-02-C` vs `LB-v39-02-A` | 90.0% | 13.1 | 44.5 / 29.8 | 90% / 90% |
| `HB-v39-02-D` vs `LB-v39-02-A` | 85.0% | 15.0 | 43.0 / 30.5 | 90% / 80% |

Families against other families: human-baseline 87.5%, learned-buy 12.5%. No ties and no errors.

**Observation, not a verdict.** `LB-v39-02-A` lost to C 90% here, against parity (53.4% vs 51.7%) in its held-out evaluation. The two differ in Grove:
- the evaluator gives every game the fixed `FirstGameDefault` Grove, the only Grove the learned buyer was trained on;
- a challenge game uses the normal Full setup, which draws its Grove from the mechanical seed.

The learned buyer is therefore being measured outside its training environment. 10 seed pairs is small, and this run doesn't show the Grove is the cause. Challenge rows don't yet record the Grove, and the challenge has no option to fix it. PG-08 (22 Dec 2026): `observe` now writes the Grove to `groves.csv`; fixing a challenge's Grove is assigned to PG-10a ([inventory](STUDY_PATH_INVENTORY.md)). The question runner plays an exact Grove.

## Verification

- `./gradlew simulationTest --tests '*ChallengeScheduleTest' --tests '*ChallengeRunTest'`
  - schedule counts, rotation, seeds, digests and refusals;
  - a run interrupted inside a chunk reports the missing games, then resumes to games identical to an uninterrupted run;
  - a changed participant, schedule or chunk size refuses to resume;
  - a recorded game replays to the same result;
  - a tampered chunk counts as missing.
