# RS-01 pilot: three cards and the Root Well rule

**Plan, fixed 22 December 2026, before any pilot game.** Long run not yet approved. [Contract](DESIGN.md#pilot-contract) ·
[Tasks](../../TASKS.md) · [What is measured](STUDY_PATH_INVENTORY.md)

## Questions

1. **Root Four More, Vine Yield, Sapping Snapdragon:** does each contribute too much or too little to winning?
2. **Root Well:** does spending its Water in the same round give its owner an unfair advantage?

## Three cards

| | |
|---|---|
| Game | Two players, Full, v39-02, the first-game Grove, seats rotated |
| Buyers trained per card | One pushed to use the card, one free to choose. Each: 20 generations × 16 candidates × 40 games, the budget that brought `LB-v39-02-A` level with `HB-v39-02-C` |
| Plays everything but Buy | `HB-v39-02-C`, also the training opponent |
| Never seen in training | `HB-v39-02-D` and `LB-v39-02-A`. Buyer against buyer is also played |
| Held out | 7 matchups × 400 games on fresh seeds, for the real card and each of four controls |
| Controls, on the trained player's card only | No effect; +20 VP; raise a die by 20; draw four dice |
| Question files | `rs01-root-four-more.json`, `rs01-vine-yield.json`, `rs01-sapping-snapdragon.json` in [questions](../research/experiments/card-balance/questions/) |

**Main measure per card:** change in the trained player's win share when the card does nothing, against each opponent, on the same
seeds. 5 percentage points deserves attention, 10 is serious.

**Before any verdict:**

- The trained buyers must be competitive with `HB-v39-02-C`. PG-08's, at 5–15% wins, were not. If they are not, the card is
  **Investigate**, whatever the numbers.
- At least the +20 VP control must move win share. "+20 to a die" may not for Root Four More, which already raises up to 4 pips.
- A card seldom used is reported with its opportunities: never legal, or legal and declined.

## Root Well

`HB-v39-02-C` plays both seats on the same seeds with the rule on and off, in the first-game Grove with Root Well replacing Root
Four More. 1,000 games each.

- **Measure:** win share of the player who bought Root Well when the opponent did not. The effect of the rule is on minus off.
- **Alert:** 5 percentage points or more. It asks for a review and does not prove an exploit.
- **Precision:** the 100-game smoke run gave ± 10.8 points, so 1,000 games should give about ± 3.4. A result near 5 would stay
  unsettled.

## Cost

Measured on this computer, 22 December: about 0.3 seconds a game overall with three jobs at once. More jobs were no faster.

| Part | Games | Time |
|---|---:|---:|
| Root Well | 2,000 | 10–15 minutes |
| Training, three cards | 76,800 | 6–7 hours |
| Held out, three cards | 42,000 | 3.5–4 hours |
| **Total** | **120,800** | **10–12 hours** |

`bin/rs01_pilot` shows the plan and `bin/rs01_pilot run` plays or resumes it, at low priority. Changing the engine, the simulation
code or the question tools during the run restarts the study.

## Smoke run: the tools, not the cards

All three cards and Root Well completed at a tiny budget, with the no-effect control detected each time. Card buyers trained for 2
generations of 4 × 12 games, 10 held-out games a matchup. Early signs about measurement:

- **Vine Yield:** Human Baseline C bought it in 5 of 20 games, and could activate it in 2 Cultivations and 9 Strikes.
- **Sapping Snapdragon:** most of Human Baseline's activations come through other cards or Growth Pops, not a direct choice.
- **Root Well:** activated twice in one round about 0.23 times per owner with the rule on, 0.10 with it off.

## Not covered

Countersearch and retraining around a changed card (their tools exist), price or VP changes, other Groves, three or four players.
