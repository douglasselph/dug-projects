# Opening dice-development weight: calibration protocol (PG-07b.2)

Protocol version 1, written 21 Dec 2026 **before any sweep game was played**. It follows the designer's direction
(`PG-07b.2_Personality_Design.md`, sections 6–8, in commit `6f0faaf9`). A change to it after outcomes are seen is a new version with its reason;
version 1 stays as written.

## What is varied

One number, the dice-development weight *m*: HB-v39-02-C's Buy in Cultivation before Battle 1 with
`buy.die_per_lift_pip` and `buy.die_per_pip_below_target` multiplied by *m* (9 → 9*m*). Everything else is C's.
A Buy that starts with fewer than `buy.dice_minimum` (5) dice owned uses C unchanged. Weights swept: **1.00, 1.05, 1.10,
1.15, 1.20, 1.25, 1.30, 1.35**. 1.00 is the parity fixture: it must play exactly as C.

## Candidates and rosters

All from one command; nothing under `data/` changes:

```
python3 bin/opening_profile.py sweep --weights 1.00,1.05,1.10,1.15,1.20,1.25,1.30,1.35 --dir output/playground/pg07b2-weights
```

Candidates `ODW-v39-02-A` … `-H` (weights in that order) are provisional, parent HB-v39-02-C, in the development registry
`output/playground/pg07b2-weights/development-registry.properties`. Each has an experimental roster of three: the candidate, HB-v39-02-C and
GF-v39-02-A. `candidates.tsv` lists weight, name, profile file and SHA-256.

## Games

Per weight: `--format challenge --candidate <name> --pairs 10 --seed 280000 --strategy-seed 380000`. That is the
candidate against C and against GF-A, on the original development seed pairs 280000–280009 / 380000–380009, each pair in
both seat orders. This gives 40 games and 40 candidate openings per weight, and 320 games in all. The Grove, rules, seed
pair and seat are matched across weights. PG-07b.3 seeds (290000/390000) are not used.

The C vs GF-A reference block is reused, not replayed as new evidence. It is the 20 games of matchup
`GF-v39-02-A-vs-HB-v39-02-C` in `output/playground/pg07b2-moderate`, which used the same seeds, rules and members (C and GF-A
unchanged). It is re-verified by replay in its observation and counted once.

Every run is then observed (`bin/playground_challenge observe --out RUN --into RUN-observe`), which replays every game and
writes the measurement CSVs. Layout: weight 1.15 (label `115`) runs into `output/playground/pg07b2-weights/run-115` and is observed into
`output/playground/pg07b2-weights/run-115-observe`:

```
bin/playground_challenge run --roster output/playground/pg07b2-weights/rosters/opening-dice-115-v39-02.properties \
  --registry output/playground/pg07b2-weights/development-registry.properties --format challenge --candidate ODW-v39-02-D \
  --pairs 10 --seed 280000 --strategy-seed 380000 --out output/playground/pg07b2-weights/run-115
bin/playground_challenge observe --out output/playground/pg07b2-weights/run-115 --into output/playground/pg07b2-weights/run-115-observe
```

The eight dry-run schedules (40 games each, all checks ok) were saved before any game was played, in
`output/playground/pg07b2-weights/dry-run.txt`.

## Parity checks (before reading any comparison)

1. The 1.00 candidate's games are identical to C's own games on the same seeds and seats: against GF-A, the same rows
   as the reference block, apart from player names; against C, a C mirror.
2. Every run completes with 0 errors and every game replays to its recorded result.
3. The shortage safeguard's frequency is reported. It is derived as dice owned at the end of an opening round minus
   that round's die purchases.

## Measures (before Battle 1 unless stated; per player-game)

- **Dice bought**, by size: die purchases in rounds 1–3.
- **Average roll**: mean (sides + 1) / 2 over all dice owned in the round-3 snapshot.
- **Plants bought**: their distribution, including zero.
- **Mixed Buys**: a Buy with both a die and a Plant.
- **Upgrades.**
- **First draw at Battle 1**: the expected total and the actual total.
- **First Pop timing**: early (before Battle 1), between, later, never.
- **Recovery by Battle 2**: Plants, dice bought or gained between Battles 1 and 2, and Plants bought in rounds 5–6.
- **Shortage fallbacks.**

## Comparisons

- **Matched:** each weight against the 1.00 candidate in the same seat, against the same opponent, on the same seeds
  (40 matched openings). Report the mean difference and how many openings changed at all. Report the first differing
  purchase in representative cases. Full games are not expected to change monotonically once they diverge.
- **Three-way (the original goals):** the candidate's 40 openings against C's and GF-A's 40 each. C's 40 are 20 against
  the candidate plus 20 from the reference block; GF-A's are the same way. These are the denominators of the original
  DF-B evaluation.
  - B1: candidate dice bought ≥ C + 0.5 and ≥ GF-A + 1.0.
  - B2: candidate average roll ≥ C + 0.10 and ≥ GF-A + 0.25.
  - B3: candidate buys at least one Plant in ≥ 36/40 openings, with a mean of ≥ 2.0 Plants.
  - B4: candidate early first Pop ≤ C − 10 points, and GF-A early ≥ C + 15 points.
  - B5: 40/40 complete, 0 errors, all games replay; recovery in rounds 5–6 reported.

## Decision rule

Select the **smallest weight above 1.00 meeting B1–B5**. Show whether the matched comparison points the same way, and flag
a result carried by one opponent or a few seeds. If none passes, report the trade-off and keep PG-07b.2 open. A weight
that raises quality without +0.5 dice goes to the designer, and B1 is not changed. **VP and wins are never used to choose
or tune.** Ten seed pairs are a development sample, not a balance result. The selected weight, if any, is registered as a
provisional `data/players/opening/` profile under a new name, with parent HB-v39-02-C. It is not promoted.

## Report

`python3 bin/opening_weight_report.py --sweep output/playground/pg07b2-weights --reference output/playground/pg07b2-moderate-observe --out <dir>`
writes the per-weight table, the matched and three-way comparisons, and the first differing purchases.
