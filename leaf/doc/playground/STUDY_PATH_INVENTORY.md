# What the study tools can measure today

**PG-08 · 22 December 2026 · v39-02.** What a Section E study can already tell apart, what it cannot, and which task adds it.
[Task list](../../TASKS.md) · [Studies](STUDIES.md) · [Question schema](../research/experiments/card-balance/PLANT_QUESTION_SPECIFICATION.md)

Two runners play research games:

- **Question runner** (`bin/plant_question`): one card, controls on one seat, trained Buy policies.
- **Challenge runner** (`bin/playground_challenge`): named players against each other. Its `observe` replays games into tables.

## The largest gap: Battle choices are not recorded

The current Three Engagements Battle records what a player **did**, never what they **could have done**. In four ordinary
games there were 189 Plant activations on offer in Cultivation and none recorded in Battle, although Plants were activated
there. The same holds for Round effects, Wisps and Sunlight in Battle. The older whole-Battle code still records them.

Until this is added, a low Battle activation count cannot be read as "unattractive": the card may never have been Ready or
legal. Tables built from these events read zero for Battle, which is a missing measurement and not a true zero.
`StudyTelemetryInventoryTest` pins both sides of this list, so an added measurement will show up there.

The recording code is in `src/main`, which every reference player is frozen against. **Add it as an observer in
`src/simulation`** (a wrapper around the seat's decisions, as PG-01 did), so that no player identity changes.

## From "in the Grove" to "won the game"

✓ recorded in every game · ◐ partly · ✗ missing.

| Element | Available | Legal opportunity | Selected | Realized effect | Missing, and who adds it |
|---|---|---|---|---|---|
| Plant: buying | ✓ stock at each Buy | ✓ affordable, graftable, legal | ✓ | ✓ cost, payment, final VP | In the question runner for its target card. All cards: **PG-10b** |
| Plant: activating | ◐ Ready counts, not by card | ◐ Cultivation only | ✓ | ◐ see below | Battle opportunity in the question runner for its target card. All cards: **PG-10b** |
| Growth Pops | ✓ awards by milestone | ◐ Cultivation only | ✓ use and target | ◐ activation, not its worth | Battle opportunity, unused Pops: **PG-10b** |
| Round effects | ✓ card revealed | ◐ Cultivation only, with contention | ✓ | ◐ activation only | Battle opportunity and size of effect: **RS-10** |
| Wisps | ✓ acquired, held, unplayed VP | ◐ Cultivation only | ✓ | ◐ activation only | Battle opportunity and size of effect: **RS-09** |
| Butterflies | ✗ Grove stock | ✗ | ✓ use | ◐ state after effects | Stock, opportunity, reroll gain: **RS-11** |
| Wispquake | ✗ | ✗ | event, not a choice | ◐ | How often it can fire and what it changes: **RS-11** |
| Dice | ✓ owned, available, drawn | ✗ upgrade options | ✓ buys, upgrades, losses | ✓ Strike totals | Upgrade options: **RS-12**, **PG-14a** |
| Mulch, Water, Sunlight | ✓ tokens per round | ◐ Cultivation Support only | ✓ | ◐ stores and rerolls, not their gain | Storage length and what was given up: **RS-13**, **PG-14a** |

**Realized Plant effects** cover VP gained at once, pips raised on dice in Hand, and dice drawn. They do not cover:

- changes to an opponent's dice, tokens, Refresh, upgrades, or chained activations credited to the first card;
- what the effect was worth at the Strike.

For the pilot cards, that covers Root Four More and Vine Yield. Sapping Snapdragon also acts on the opponent's
dice, which schema v2 now reports.

**Competitive outcome** is recorded everywhere: win share, ties, final, Strike and Plant VP, by game and seat.

## Setting up a comparison

| Need | Today | Added by |
|---|---|---|
| Named players and roles | Question schema v2: companion, held-out opponents, frozen roster only | — |
| An exact Grove | Question schema v2. The challenge runner draws its Grove from the seed and reports it only after `observe` | **PG-10a**. Matters for `LB-v39-02-A`, which was trained on one Grove and lost 90% to `HB-v39-02-C` on random ones |
| Root Well's same-round Water, on or off | The engine switch exists and is tested. `bin/root_well_rule.py` runs both, reading the setting back from the built game | — |
| Growth Pops, Butterflies, Wisps, Wispquake on or off | The same: engine switches only | **PG-10a** |
| Five-Plant Pop without the eight-Plant one | No switch. It needs a separate research condition | **RS-03** |
| Price, VP or availability changes | Engine overrides exist. The question runner refuses them | **RS-08** |
| Search for anything but Buy | Refused | **PG-14** |
| Companion with a resource personality or opening profile | Refused: the Buy search builds on the plain Human Baseline | **PG-14** |
| Three or four players | Refused | **PG-15** |

**Reading settings back.** Each question output folder records rules, mode, catalog, Battle structure and, in v2, roster and
roles. The Grove and seeds are in the plan and manifest. These come from what was requested. Reading them back from the built
game, including feature switches, is **PG-10a**.

**Resuming.** Neither runner mixes runs with different code, inputs, roster, seeds or budget: the challenge runner refuses, and the
question runner starts a separate folder. Feature switches must join that
identity when they are exposed (**PG-10a**).

## Added for PG-09 (22 December 2026)

Questions in schema v2, and the Root Well comparison, now also report for **their one target card**:

- Buy rounds, and those where the card was in stock and legal to buy;
- Cultivations and Strikes where activating it was legal and would do something, and where it was chosen;
- pips taken from opponents' dice by Sapping Snapdragon.

`TargetCardObserver` does this from `src/simulation`. An observed game is identical to the ordinary game, entry for entry.
The plan and budget are in [RS01_PILOT.md](RS01_PILOT.md). Still missing: the same for all Plants, Growth Pops, Round effects
and Wisps in Battle (owners in the table above).
