# RS-01 pilot: three cards and the Root Well rule

**Plan fixed 22 December 2026, before any pilot game. Run 23 December at `fb4ba323`; [results](#results-23-december-2026) await the designer's review.** [Contract](DESIGN.md#pilot-contract) ·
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

## Results, 23 December 2026

**All three cards: Investigate, by the rule above.** The card-pushing buyers won only 11–13% against `HB-v39-02-C`, though they
bought their card in effectively every game. Root Well was unsettled at 1,000
games and is below the alert after [4,000 more](#root-well-extension-23-december-2026).

**Follow-up, chosen after seeing that result:** the same controls on the *free* buyers (`bin/free_buyer_controls.py`; same plan,
weights and budget, exchanged roles). Win-share points gained from the card's effect, i.e. minus the change when it does nothing:

| Card | Free buyer's wins vs C, two sets of 400 | vs C | vs D | vs LB-A | Mean of the three | Activations per game |
|---|---|---:|---:|---:|---:|---:|
| Root Four More | 63.5%, 59.0% | -0.8 ± 4.2 | +1.8 ± 4.3 | +3.2 ± 4.1 | +1.4 ± 2.4 | 1.5–1.8 |
| Sapping Snapdragon | 47.0%, 42.4% | +0.2 ± 2.0 | +2.1 ± 1.7 | +1.0 ± 1.4 | +1.1 ± 1.0 | 0.4–0.5 |
| Vine Yield | 37.0%, 40.9% | -0.2 ± 0.9 | -0.5 ± 1.2 | -1.0 ± 1.0 | -0.6 ± 0.6 | 0.04–0.07 |

- **Sensitivity:** +20 VP moved win share by 13–26 points against all three named players, for every card. The smaller controls
  mostly showed no change in win share.
- **Limits:** one trained buyer per card, one Grove. `HB-v39-02-C` decides every activation, so low use may be its judgement rather
  than the card's worth. The buyer still buys and pays for a card that does nothing, so price and printed VP are not tested. The
  mean of three was not planned, and no interval is adjusted for the number of comparisons.
- **Root Well:** +2.4 ± 3.4 points for the owner in 1,000 games a side; activations per owner 2.10 against 1.61.
- **Raw output:** `output/playground/rs01/`, `output/playground/rs01-free-buyers/` and
  `output/experiments/plant-questions/rs01-*/` (not in git, not yet published).

## Root Well extension, 23 December 2026

4,000 fresh games a side, judged alone on the pilot's measure and alert, as fixed before any game. Seeds start 1,000 after the pilot's.

**Same-round Water is worth +3.0 ± 1.5 points of win share to a sole owner: below the 5-point alert, and above zero.** The two
independent halves gave +2.0 ± 2.1 and +4.1 ± 2.3.

- Sole owners won 50.5% with the rule and 47.4% without it. Owning Root Well is no visible advantage overall.
- Activations per owner: 2.08 against 1.63. Rounds activated twice or more, per owner: 0.25 against 0.17.
- **Limits:** one player in both seats, one Grove. A player who builds around the rule could gain more; that was not tested.
- Output: `output/playground/rs01-root-well-4000/` (not in git, not yet published).

## Why two cards are declined, 23 December 2026

300 fresh games, `HB-v39-02-C` against itself and against `LB-v39-02-A`; every activation is Human Baseline's choice. Positions with
each option's score: `output/playground/rs01-activation-positions/` (not in git), made by `DeclinedActivationCaptureTest`.

- **Sapping Snapdragon: a gap in Human Baseline.** In Battle it is scored only as "raise one die". The cut to the opponent's die and
  the Strike result are left out: `RAISE_AND_REDUCE_TWO_PER_VINE` has no Battle scorer and falls back to the general card score. In 124
  of 205 declined Battle turns the card alone would have swung a Strike from lost to won (or two by half a step). It scored 24-91
  there; options credited with winning a Strike score about 500. Its low use, and so its small measured effect, is not evidence of a weak card.
- **Vine Yield: mostly nothing to gain.** 577 of 681 recorded Battle decisions and 486 of 582 in Cultivation had no die showing 1. The
  engine still offers those as having an effect, so the pilot's "legal" counts for this card are too high. Its scoring follows the agreed
  scenarios; with a 1 showing it loses mainly to stronger plays.
- **Designer answers, 23 December:** Sapping Snapdragon comes first in both positions shown; Vine Yield with no 1 has no effect. Both are
  now in the code and tests, with a Battle Draw valued by its chance of winning ([record](../rules/V39_01_MIGRATION.md#vine-yield-without-a-1-sapping-snapdragon-and-draw-in-battle)).
  The changed Human Baseline uses Sapping Snapdragon in 0.21 Battle turns a game against itself, up from 0.10. **The pilot's Sapping
  Snapdragon result describes `HB-v39-02-C` only; the question should be re-run once a new version is approved.**
- **Limits:** the Strike arithmetic ignores the opponent's replies. Activations made through a Growth Pop count as declined here.
