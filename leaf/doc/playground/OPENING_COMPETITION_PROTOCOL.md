# Matched opening competition: protocol (PG-07b.3)

Protocol version 1, written 22 Dec 2026 **before any evaluation game was played**. A change to it after outcomes are seen
is a new version with its reason; version 1 stays as written.

## Question

Can a player that invests in dice before Battle 1 compete with one that builds toward five Plants early? This compares
**assigned opening personalities**. It does not measure the causal effect of Growth Pops: the personalities differ in dice,
Plants, spending and timing together. Growth Pop removal and threshold experiments belong to PG-10 and RS-02 to RS-04.

## Players

Experimental roster `opening-competition-v39-02` (digest `f7743fa0caf2…`), fixed before evaluation:

| Personality | Player | Definition |
|---|---|---|
| Balanced | `HB-v39-02-C` | the published reference, unchanged |
| Dice First | `DF-v39-02-C` | C with dice development × 1.10 before Battle 1 |
| Growth First | `GF-v39-02-A` | C with +9 pips per Plant toward five before Battle 1 |

From Battle 1 on all three buy as C. They are one family: relatives, never independent confirmation. No setting changes
because of a result here.

## Games

Two-player Full, official Growth Pops, no mirrors. 50 seed pairs × 2 seat orders × 3 matchups = 300 games. Mechanical seeds
290000–290049, strategy seeds 390000–390049: disjoint from development (280000/380000), smoke (285000/385000), PG-07
(270000/370000) and LB-v39-02-A's training seeds. The mechanical seed draws the Grove, so every matchup and seat order of a
pair has the same Grove and quantities.

**Shards.** The schedule is played as four runs with consecutive seed ranges (13, 13, 12 and 12 pairs), in parallel. A game
depends only on its seeds, seats and players, so this changes no result. The report refuses unless the shards together are
exactly the 300 scheduled games of the single 50-pair dry run, each once.

## Primary analysis

Every scheduled game counts under its assigned personality, whether or not the player got its preferred opening. For each
matchup separately: coverage, errors, ties, wins, seat split, and the mean win share (a tie is half) and VP margin, each with
a 95% t interval over the 50 seed pairs. The unit is the seed pair: its two games are averaged first. The three intervals
are not adjusted for multiplicity.

- An interval that excludes 50% is a measured difference between these two profiles; otherwise the comparison is
  inconclusive at this size. An inconclusive result is not evidence of equality.
- The three matchups reuse the same seeds and are never pooled.
- **Matched contrast:** (Dice First vs Growth First) − (Balanced vs Growth First), and (Growth First vs Dice First) −
  (Balanced vs Dice First), by seed pair and seat. Each shows what replacing C's opening does against the same opponent.

## Secondary analysis (descriptive)

1. **Openings:** dice bought, Plants bought, dice owned and average roll before Battle 1; how often Dice First's opening
   purchases equal C's in the same seat, seeds and opponent.
2. **First Pop:** early (before Battle 1), between Battles 1 and 2, later, never; games with both, one or neither player
   early; catch-up after a late start.
3. **Dice quality against dice drawn, at Battles 1, 2 and 3** (`battle-dice.csv`). Average roll is the mean of
   (sides + 1) / 2, so quality is separate from luck:
   - *owned*: Supply, Discard and stored Mulch before the Battle;
   - *available*: what the opening draw can reach. Supply, plus Discard only when Supply is smaller than the draw;
   - *opening draw*: the dice drawn to open the Battle, and their rolled total;
   - *whole Battle*: every die drawn during it, their total, and the final Strike dice totals and Strike VP.
4. **Grove dependence:** the primary matchup split by each Plant in the Grove. Exploratory: many small overlapping
   subgroups, so no interval is read as a finding.
5. **Counterexamples:** games where a personality won after missing its preferred opening, and where the other side won
   after getting its own.

Outcome splits by what happened in a game (for example early Pop against late) are associations, not effects.

## Integrity

0 errors or every error listed; every game replayed to its recorded result; resume refuses configuration drift. Smoke run:
2 pairs (12 games) on the smoke seeds, interrupted and resumed, compared with an uninterrupted copy, then replayed.
