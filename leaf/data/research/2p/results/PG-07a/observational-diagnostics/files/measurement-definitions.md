# Measurement definitions (PG-07a observational diagnostics)

Source: each recorded challenge game replayed with the recorded roster, schedule and seeds, verified against its recorded result, then read from the finished game's structured chronicle (`GameEntry` values). Observation happens after the game; nothing is added to play.

## Boundaries and attribution
- **Round.** Events belong to the most recently revealed round. Standard Full: Cultivation 1–3, Battle 4, Cultivation 5–6, Battle 7, Cultivation 8–9, Battle 10.
- **Round state** is the `RoundCompleted` snapshot, after that round's cleanup.
- **Before Battle b** is the snapshot of the round immediately before that Battle round, i.e. rounds 3, 6 and 9.
- **Battle VP b** is the VP in the Battle round's snapshot minus that in the round before.
- **Seat** 1 or 2 is the game's player order. Events are attributed by the player id they name.

## Plant Creature
- **Plants** are grafted Plant cards in the round snapshot, by type.
- **Creature size during a round** is a running count: +1 per Graft, −1 per Snip. It is checked against every round snapshot; a disagreement is listed in `replay-verification.csv` notes and the snapshot value is used.
- **Max creature** is the largest running count.
- **Ready, Spent and Dormant Plants: not available.** The chronicle does not record Plant states.

## Growth Pops
- **Award.** A Growth Pop entry without a target, recorded when 5 or 8 grafted Plants is first reached.
- **First round 5 / 8** is the round of that award. Unreached milestones have no round; they are counted as never reached.
- **Reached before Battle b:** awarded in a round before the Battle round.
- **Owned:** from its award to game end; a shrinking Creature does not remove it.
- **Available:** owned and not yet used this round. Each Pop is used at most once per round; uses reset at round cleanup.
- **Use.** A Growth Pop entry with a target, recorded after the activation it paid for. **Below milestone:** the creature size at the use is below that Pop's milestone, which happens after a Snip.
- **Pop-rounds owned** for a round: Pops owned at its start plus Pops awarded during it. **Pop-rounds used:** distinct milestones used in it. **Unused** is the difference. An unused Pop-round is not necessarily a missed opportunity.
- **Legal opportunity** is observed in Cultivation only: a milestone counts as legal in a round if any Cultivation Support decision that round listed it. Battle legal offers are not recorded, so Battle has no legal-opportunity measure.
- **Support consumed by a Pop.** In Battle a Pop use is a Battle Support action (`battle_growth_pop`). This shows a Support was spent, not that another useful Support was displaced.
- **Support limit lifted** if the player resolved `IGNORE_SUPPORT_LIMIT_THIS_ROUND` (Swish) that round; otherwise the normal limit of 2 Support Actions per Strike applied.

## Activations
- **Plant activation:** each resolved Plant effect (`EffectResolved`, source PLANT). Its source is its direct parent in the chronicle:
  - `main`: a Main Action Activate Plant;
  - `growth_pop`: a Growth Pop Support;
  - `chained`: inside another Plant's effect, e.g. a Vine activating a Root;
  - `other`: anything else, with the parent's type named.
- **Refreshes:** Refresh entries. **Water refresh / reroll:** Support actions of those kinds.

## Purchases and dice
- **Purchases:** Purchase entries, with printed cost and amount paid. **Inexpensive Root:** a Root with printed cost 5 or 7; costs 5, 7 and 9 are also reported separately.
- **Multi-Plant buy:** a round with two or more Plant purchases by the player.
- **Dice owned** at a boundary: supply + discard + stored Mulch dice in the snapshot. Hand and grid are empty after cleanup, so no die is counted twice. **Mean die size** is the average number of sides.
- **Doom lost:** dice named in Doom entries for the player. Upgrades, Dice gained (non-Buy effects) and Trash entries are counted as recorded.
- **Mulch used:** Mulch Support actions. **Mulch stored:** Mulch-stored entries.
- **Water held** is in the snapshot. **Water acquired: not measured;** only uses (Supports) and holdings are.
- **Sunlight:** gained and spent token entries.

## Results
- **Win share:** 1 for a win, split equally on a tie, 0 for a loss. **Margin:** own final VP minus the opponent's.
- **Strike VP:** VP per winner of each Strike the player won (from Strike results).
- **Pairing.** The two players of a game share its seeds, and each seed pair is played in both seat orders. Game-level comparisons count games, not player-games. Player-level averages pool games from different matchups and are labelled with their denominators.
