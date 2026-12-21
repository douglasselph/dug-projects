# PG-07b.1: opening measurements checked against PG-07a

**Scope.** This publication checks and extends the PG-07a measurements of the 60 original PG-07 games (`output/playground/pg07-a`, 10 seed pairs × 2 seat orders × 3 matchups on `frozen-v39-02`). It is observational. No player, weight, rule, setting or roster changed. The source publications are untouched and remain the record of what was reported at the time:
- [PG-07/short-round-robin](../../../PG-07/short-round-robin/manifest.json): the games;
- [PG-07a/observational-diagnostics](../../../PG-07a/observational-diagnostics/files/REPORT.md): the first diagnostics.

Measured tables: [opening-tables.md](opening-tables.md). Data and command: [provenance.md](provenance.md).

## Replay

All 60 games were replayed once, in one batch, and each matched its recorded row: players, seats, both seeds, scores, win shares, rounds and winner (`replay-verification.csv`). The replayed chronicles of games 0 and 59 are byte-identical to those published with PG-07. All changes are in the observer, which reads the finished game's record. No engine code, frozen input, player hash or replay behavior changed. `scripts/check_pg06` still matches all 484 reference inputs.

## Corrections to PG-07a

| # | PG-07a statement | Correct value | Where |
|---|---|---|---|
| 1 | `growth-pop-events.csv`: award rows give `creature_size` 4 (first Pop) and 7 (second Pop) | 5 and 8: the size immediately after the Graft that earned the award, in all 221 awards | [growth-pop-events.csv](growth-pop-events.csv), [awards.csv](awards.csv) |
| 2 | REPORT.md, item 5 of the learned-buyer section ("The gap is Strike VP: 7.9 against 17.4"), and the same figure in `doc/playground/OBSERVATIONS.md` and the PG-07a entry in TASKS.md | LB-v39-02-A 7.85, its opponents in the same 40 games 19.25. 17.4 was HB-v39-02-C's average over all its games. PG-07a's own matchup table already showed 19.3. | [strike-vp-reconciliation.csv](strike-vp-reconciliation.csv) |

No other PG-07a figure depended on these values. Award rounds, milestone timing, use counts and the below-milestone flags of uses were already correct.

**Why the award size was off.** The engine records an award inside the Creature's size-change report, which happens before the Graft entry is written. PG-07a read the Creature size at the award entry, so it took the size before the Graft.

**How it is reconciled now.** Each award is matched to the one Graft of the same player that crossed its milestone, in whichever order the two entries appear. That Graft's size is recorded before and after. No milestone value, end-of-round count or blind +1 is substituted.
- In all 221 awards (120 first, 101 second), the award entry immediately precedes its Graft, with no entry between.
- The size after that Graft is exactly the milestone.
- There are no duplicate awards, no crossings without an award, and no unresolved cases.
- No award came in a Battle round.
- In 5 player-games the Creature was Snipped below 5 after the first award and later grafted back past 5. None of them received a second award.

## Strike VP, Battle VP and final scores

| | Strike VP | Battle-round VP | Accumulated VP | Plant VP | Wisp VP | Final VP |
|---|---:|---:|---:|---:|---:|---:|
| LB-v39-02-A (40 games) | 7.85 | 8.20 | 8.20 | 20.80 | 1.15 | 30.15 |
| Its opponents, same games | 19.25 | 19.28 | 19.30 | 22.75 | 1.68 | 43.73 |

- Strike VP from the Strike results equals the game summary's Battle Strike VP in all 120 player-games.
- Battle-round VP exceeds Strike VP in 10 player-Battles, by 16 VP in total. Those same Battles resolved 16 "gain one VP" effects from the Battle card Swell Bloom.
- **Accumulated VP** is the VP held when play ends. It equals the final score's "existing" VP in all 120 player-games.
- **The final score** adds end-of-game Plant VP and unplayed Wisp VP to the accumulated VP.

## Openings

**Definitions.**
- **Opening:** the Cultivations before Battle 1 (rounds 1–3).
- **First-Pop timing:** one of
  - *early*: awarded before the Battle 1 round;
  - *between*: from the Battle 1 round to before the Battle 2 round;
  - *later*: from the Battle 2 round on;
  - *never*.
- **Inventory:** the end-of-round snapshot, split into Supply, Discard and stored Mulch.
- **Next draw:** what the following draws would take if nothing changed. The engine draws the lowest die in Supply each time, moves Discard to Supply only when Supply is empty, and never draws stored Mulch dice.
- **Drawn:** the dice and values actually drawn to open each Battle.

**The PG-07a split reproduces.**
- Games by the number of players who earned their first Pop early: 24 neither, 27 one, 9 both.
- In the 27 one-early games the later player won 15. By matchup:

  | Matchup | One-early games | Later player won |
  |---|---:|---:|
  | C vs D | 5 | 2 |
  | C vs LB | 11 | 6 |
  | D vs LB | 11 | 7 |

  In 17 of the 22 one-early games against LB, the early player was LB.

**First-Pop timing (player-games).**

| Player | Early | Between | Later | Never |
|---|---:|---:|---:|---:|
| C | 12 | 26 | 2 | 0 |
| D | 10 | 24 | 6 | 0 |
| LB | 23 | 17 | 0 | 0 |

- 49 of 120 player-games bought at least two dice before Battle 1. None of them earned the first Pop early.
- 43 bought at least two dice and earned the first Pop between Battles 1 and 2: C 22, D 17, LB 4.

**Two openings for the Human Baseline players.** Both C and D play both openings, depending on circumstances.

| Opening | Player-games | Plants bought | Dice bought | Dice before Battle 1 | First-Pop round | Win share |
|---|---:|---:|---:|---:|---:|---:|
| Early: Plants first | 22 | 5.3 | 0.3 | 6.3 | before Battle 1 | 0.77 |
| At least two dice, Pop between Battles 1 and 2 | 39 | 2.5 | 2.6 | 8.6 | between Battles 1 and 2 | 0.74 |

- Between C and D only, the "two dice, Pop between" player-games won 12 of 19 and the early ones won 6 of 11.
- LB rarely buys dice in either case: 4 of 40.
- This is observed behavior, not an assigned preference. These are associations, not causal effects of the Pop timing.

**The opening draws.**
- All 360 Battle opening draws took the declared number of dice.
- In all 360, the dice drawn are exactly the next draw predicted from the pre-Battle snapshot.
- So the dice that open a Battle are the lowest dice in Supply, not the best dice owned. A large die bought in Cultivation goes to Discard and is not drawn until Supply runs out.

**Paired example: games 6 and 7.** Seed pair 270001/370001, C and D in swapped seats. The first four rounds are identical seat by seat, whichever player sits there, so circumstances, not the player, set the opening here.
- **Seat 1, Plants first:** bought Root_07_01, then two Vine_11_01, then Root_07_01 and Flower_11_04 with two upgrades. First Pop in round 3; 6 dice before Battle 1.
- **Seat 2, dice:** bought Root_07_01, then a D8 and Vine_11_01, then Root_05_02 and a D20. First Pop in round 5; 7 dice before Battle 1, with a D20 in Discard.
- The seat-2 dice opening won both games: game 6, D 33–29; game 7, C 52–25.
- The full dice history by location and every opening draw are in opening-tables.md §5. The chronicles of both games are included.

## Unavailable

- Ready, Spent and Dormant Plant states.
- Legal Growth Pop offers in Battle.
- Water acquired.
- The hand between draws. Only Battle opening draws are exported; later draws are in the chronicles.
- The Grove of each game.

## Limits

- 60 games, 20 per matchup. C and D are relatives. Games 8 = 10 and 9 = 11 are identical (see PG-07a).
- Every opening split here is observational and within small groups (n = 2–26). It does not separate the effect of an opening from the position that led to it. PG-07b.2 and PG-07b.3 address that with assigned buying profiles.
