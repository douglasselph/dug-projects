# Card-play guide · how a sensible human uses each card

R-07, 16 Dec 2026. One section per official card: the printed text, how a sensible human buys, activates and targets it, and the status of the Human Baseline and its tests. The batches R-08 to R-17 in `TASKS.md` fill these sections in order. What the Human Baseline does *today* is generated in [CARD_PLAY_INVENTORY.md](CARD_PLAY_INVENTORY.md).

## How a section is completed

1. Claude drafts **Human use** in a few lines (buy, activate, target, avoid), from the card text, the rules and common sense.
2. Claude asks the designer only what does not simply make sense: one question at a time, each with a recommended default, usually no more than three per card. "Makes sense" accepts the draft.
3. Claude changes the Human Baseline to match, adds the tests below, and sets **Status**.

**Tests per card.**
- *Decision unit tests* with `CardPlayTable` (`src/test/.../v35/cardplay/`): in a set-up position, the real Human Baseline buys, activates or targets as agreed and avoids the agreed mistakes. Effect mechanics stay in the `V39*Test` classes.
- *One integration test* with `CardPlayGame` (`src/integration/.../support/`): in a fixed-seed Full game with a forced Grove, the card is offered, bought, activated and resolves with real output, with no wasted use. `CardPlayGame.findSeed` picks the seed once; the test pins it.

**Status values:** *Not started* · *Agreed* (human use settled, Human Baseline not yet changed) · *Done* (Human Baseline matches; tests pass).

**v38 notes** point to still-valid positions in `doc/rules/CARD_EFFECT_SCENARIOS.md` (v38-era) that can seed the decision tests, and flag stale ones.

## Roots

### Root Double Down · `Root_05_01` · R-09

**Text.** Raise x2 one die. If its max, draw 1 die. (cost 5)

**Human use.** *To agree in R-09.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Four More · `Root_05_02` · R-09

**Text.** Raise any die by 1, four times (same die allowed). (cost 5)

**Human use.** *To agree in R-09.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root on a Roll · `Root_05_03` · R-10

**Text.** Reroll a die until it rolls 3+. Ignore Roll Rewards. (cost 5)

**Human use.** *To agree in R-10.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Well · `Root_05_04` · R-09

**Text.** Gain 1 Water. You may reroll up to 2 dice when using Water. [battle] Playing a Water costs no Support Action. (cost 5)

**Human use.** *To agree in R-09.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Awakening · `Root_07_01` · R-10

**Text.** Upgrade 1 die by 2 steps if it shows 3; otherwise, 1 step. Use the new die now. (cost 7)

**v38 notes.** Reuse: `upgrade-shows-three`, `upgrade-replace-open-row`. Check against v39 "otherwise, 1 step" before reusing `upgrade-final-unavailable` and `upgrade-beyond-d20`.

**Human use.** *To agree in R-10.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Appreciation · `Root_07_02` · R-10

**Text.** Gain 1 worm. Each worm [worm] is worth 1 more this round. [battle] Playing a Worm costs no Support Action. (cost 7)

**v38 notes.** Reuse as starting positions: `free-worm-after-two`, `free-worm-both-uses`, `free-multiple-activations`, `free-expires-and-locks`, `free-sunlight-still-paid`.

**Human use.** *To agree in R-10.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Transplant · `Root_07_03` · R-08

**Text.** Swap a grafted card for one costing 2 more. Place the new card face up. (cost 7)

**Known gap.** The replacement choice takes the first legal option.

**Human use.** *To agree in R-08.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Kindred · `Root_07_04` · R-09

**Text.** Set a die to match the value of another (cost 7)

**Human use.** *To agree in R-09.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root & Scoot · `Root_09_01` · R-08

**Text.** You may discard up to 3 dice from your Dice Supply. [battle] Withdraw all your dice from one Strike Square. You no longer participate in that strike. (cost 9)

**Human use.** *To agree in R-08.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Cause · `Root_09_02` · R-10

**Text.** Flip one of your dice to its opposite face (cost 9)

**Human use.** *To agree in R-10.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Loot · `Root_09_03` · R-08

**Text.** Draw any die from your Dice Supply (cost 9)

**Human use.** *To agree in R-08.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Root Recall · `Root_09_04` · R-08

**Text.** Mulch any die from your Dice Discard Bin. (cost 9)

**Human use.** *To agree in R-08.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

## Vines

### Shift Happens · `Vine_07_01` · R-11

**Text.** Flip one of your cards, [battle] or, flip 1 opponent's Root or Vine card. (cost 7)

**Human use.** *To agree in R-11.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Vine and Again · `Vine_07_02` · R-11

**Text.** Use the effect of another spent Root or Vine (cost 7)

**Human use.** *To agree in R-11.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Vine and Punishment · `Vine_07_03` · R-11

**Text.** [cultivation] Reroll 1 die. On a 3, draw a die. [battle] Choose 1 Strike row. Reduce all opponent dice there by 3. (cost 7)

**Human use.** *To agree in R-11.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Vine Yield · `Vine_07_04` · R-11

**Text.** Gain 1 VP if you have a die showing a 1. With a Flower, gain 1 more VP for a second 1. (cost 7)

**Known gap.** Human Baseline never bought it at official strength in R-05 (0 of 6 games); pinned in `V39ResearchControlTest.KNOWN_UNBOUGHT`.

**v38 notes.** Stale: `raise-vine-yield-single` is the v38 raise; v39 gains VP for 1s.

**Human use.** *To agree in R-11.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Low & Behold · `Vine_09_01` · R-12

**Text.** Set a die showing your lowest value to its maximum (cost 9)

**Human use.** *To agree in R-12.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Parting Thorn · `Vine_09_02` · R-12

**Text.** [cultivation] May flip 1 of your Plant cards. [battle] Choose 1 opponent. They suffer 1 Wound; you choose the card. (cost 9)

**Human use.** *To agree in R-12.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Saplink Trellis · `Vine_09_03` · R-12

**Text.** For each Root or Vine, Raise 2 dice +1 (cost 9)

**v38 notes.** Reuse: `raise-two-distinct`, `raise-only-one`.

**Human use.** *To agree in R-12.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Vine and Dine · `Vine_09_04` · R-12

**Text.** Spend a worm or bee to Raise any die by 5 (cost 9)

**Human use.** *To agree in R-12.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Reap What You Roll · `Vine_11_01` · R-13

**Text.** Discard 1 die; draw 2. Activate 1 Ready Root. (cost 11)

**Human use.** *To agree in R-13.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Berry Tasty · `Vine_11_02` · R-13

**Text.** Raise all your D8s +4. Activate 1 Ready Root. (cost 11)

**Human use.** *To agree in R-13.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Rise and Vine · `Vine_11_03` · R-13

**Text.** Raise all your dice +2. Activate 1 Ready Root. (cost 11)

**Human use.** *To agree in R-13.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Vine's the Limit · `Vine_11_04` · R-13

**Text.** Set a die up to a D12 to its maximum value. Activate 1 Ready Root. (cost 11)

**Human use.** *To agree in R-13.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

## Flowers

### Alluring Nectar · `Flower_11_01` · R-14

**Text.** Gain or steal a Butterfly. Turn all your Butterflies face up. [battle] Using a Butterfly costs no Support Action. (cost 11)

**v38 notes.** Reuse: `free-bee-butterfly-resource`, `free-expires-and-locks`.

**Human use.** *To agree in R-14.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Bloom Backbone · `Flower_11_02` · R-14

**Text.** Raise all your dice by 2 per grafted Flower (cost 11)

**v38 notes.** Stale: `raise-grafted-count` counted Vines and Flowers; v39 raises 2 per grafted Flower.

**Human use.** *To agree in R-14.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Sapping Snapdragon · `Flower_11_03` · R-14

**Text.** Raise one die by 2 per grafted Vine. [battle] Reduce any die by 2 per grafted Vine. (cost 11)

**Human use.** *To agree in R-14.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Someday Sunflower · `Flower_11_04` · R-14

**Text.** Gain 2 Sunlight (cost 11)

**Human use.** *To agree in R-14.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Bee-loved Bloom · `Flower_14_01` · R-15

**Text.** Gain or Steal a Bee [bee]. Each of your bees is worth 2 more this round. [battle] Using a Bee costs no Support Action. (cost 14)

**v38 notes.** Reuse: `free-bee-butterfly-resource`, `free-expires-and-locks`.

**Human use.** *To agree in R-15.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Bloom Backflip · `Flower_14_02` · R-15

**Text.** Flip one of your dice. [battle] Flip an opponent's die in a later strike. (cost 14)

**Human use.** *To agree in R-15.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Gust of Petals · `Flower_14_03` · R-15

**Text.** Reroll 1 die per distinct die size in your Dice Hand. [battle] One reroll may instead target an opposing die of your choice. (cost 14)

**Human use.** *To agree in R-15.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Petal To Die 4 · `Flower_14_04` · R-15

**Text.** Gain a D4. Use it now. Then discard any number of D4's. Draw a die for each D4 discarded. (cost 14)

**v38 notes.** Reuse: `now-petal-in-order`, `now-no-space`.

**Human use.** *To agree in R-15.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Bursting Blossom · `Flower_17_01` · R-16

**Text.** Activate 1 Ready Vine. Draw 1 die for each die showing its maximum value, up to 2 dice. (cost 17)

**Human use.** *To agree in R-16.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Forget-Me-Not · `Flower_17_02` · R-16

**Text.** Choose any 1 die from your Discard. Use it now. Activate 1 Ready Vine. (cost 17)

**v38 notes.** Reuse: `now-forget-me-not`, `now-no-space`, `now-locked-row`.

**Human use.** *To agree in R-16.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### O Edelweiss · `Flower_17_03` · R-16

**Text.** Twice you may play another face-up card or flip another card (cost 17)

**Human use.** *To agree in R-16.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Queen's Blossom · `Flower_17_04` · R-16

**Text.** Draw 1 die. Draw 1 more die or activate 1 Ready Vine. (cost 17)

**Known gap.** The draw-or-Vine choice takes the first legal option.

**Human use.** *To agree in R-16.*
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

## Wisps

### Wisp of Honor · `Wisp_Award_VP` · R-17

**Text.** Choose 1 player with Wisps. Look at their Wisps, then Steal 1 of your choice. (2 copies, 2 VP)

**v38 notes.** Stale: `wisp-honor-*` describe the v38 trash version; v39 steals a chosen Wisp.

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Berry Patient · `Wisp_Award_VP2` · R-17

**Text.** Each player with Wisps must give you 1 Wisp of their choice. (1 copy, 1 VP)

**v38 notes.** Stale: `wisp-patient-*` describe the v38 trash version; v39 each player gives you a Wisp.

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Whispering Wings · `Wisp_Gain_Critters` · R-17

**Text.** Gain any 2 critters (3 copies, 3 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pollinating Wisp · `Wisp_Gain_Green` · R-17

**Text.** Gain or Refresh Green Butterfly (4 copies, 4 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pollinating Wisp · `Wisp_Gain_Purple` · R-17

**Text.** Gain or Refresh Purple Butterfly (2 copies, 2 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pollinating Wisp · `Wisp_Gain_Red` · R-17

**Text.** Gain or Refresh Red Butterfly (4 copies, 4 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pollinating Wisp · `Wisp_Gain_Yellow` · R-17

**Text.** Gain or Refresh Yellow Butterfly (3 copies, 3 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pocketed Spark · `Wisp_Mulch_Die` · R-17

**Text.** Gain Mulch; Store 1 die from your discard on it. (4 copies, 4 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Wispquake (event, fires on the last Wisp gain) · `Wisp_Quake` · R-17

**Text.** All players reroll their Dice Hand, keeping up to 1 die unchanged (up to 2 for the activating player). (1 copy, 0 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Pollen Theft · `Wisp_Swap_Die` · R-17

**Text.** Swap one of your dice with an opponent’s same-size die (no re-rolls) (3 copies, 3 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Overgrowth · `Wisp_Upgrade_Die` · R-17

**Text.** Upgrade +2 steps — skip missing sizes; use gained die now (4 copies, 4 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Wisp's Last Word · `Wisps_Last_Word` · R-17

**Text.** Immediately finish any unresolved Strike: Resolve→Doom→Cleanup (2 copies, 2 VP)

**Human use.** *To agree in R-17.*
- Play:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

## Round cards

### Barkskin / Swish · `Battle_Barkskin_Swish` · R-17

**Text.** Barkskin: You suffer a Wound from a Strike only if you lose by 10+ — Swish: For the rest of this Round, ignore the limit of 2 Support Actions per Strike (Battle, 1 copy)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Bubble / Burrow · `Battle_Bubble_Burrow` · R-17

**Text.** Bubble: Upgrade any 1 Die in your Dice Discard Bin. Keep the new die there. — Burrow: Gain 2 Worms (Battle, 1 copy)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Surge / Bath · `Battle_Surge_Bath` · R-17

**Text.** Surge: Gain up to a D12. Place in Discard. — Bath: Gain Water token (Battle, 1 copy)

**v38 notes.** Reuse: `now-surge-discard`.

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Surge / Sunsoak · `Battle_Surge_Sunsoak` · R-17

**Text.** Surge: Gain up to a D12. Place in Discard. — Sunsoak: Gain Sunlight token (Battle, 1 copy)

**v38 notes.** Reuse: `now-surge-discard`.

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Swell / Bloom · `Battle_Swell_Bloom` · R-17

**Text.** Swell: Gain up to a D10. Place in Discard. — Bloom: Gain 1 VP (Battle, 1 copy)

**v38 notes.** Stale: `now-swell-in-open-row` (v39 Swell goes to the Discard).

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Swell / Endure · `Battle_Swell_Endure` · R-17

**Text.** Swell: Gain up to a D10. Place in Discard. — Endure: This round, if Doom would trash your die, spare it. Do not select a replacement. (Battle, 1 copy)

**v38 notes.** Stale: `now-swell-in-open-row` (v39 Swell goes to the Discard).

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Compost / Mulch · `Resource_Compost_Mulch` · R-17

**Text.** Compost: Upgrade a die from your hand. — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Sunlight / Compost · `Resource_Sunlight_Compost` · R-17

**Text.** Sunlight: Gain Sunlight token — Compost: Upgrade a die from your hand (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Sunlight / Mulch · `Resource_Sunlight_Mulch` · R-17

**Text.** Sunlight: Gain Sunlight token — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Sunlight / Water · `Resource_Sunlight_Water` · R-17

**Text.** Sunlight: Gain Sunlight token — Water: Gain Water token (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Water / Compost · `Resource_Water_Compost` · R-17

**Text.** Water: Gain Water token — Compost: Upgrade a die from your hand (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

### Water / Mulch · `Resource_Water_Mulch` · R-17

**Text.** Water: Gain Water token — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *To agree in R-17.*
- Choose:
- Target:
- Avoid:

**Tests.** None yet.

**Status.** Not started.

## Spending a Ready Plant with no effect (R-17)

The designer allows activating a Ready Plant only to spend it (16 Dec). The engine offers it only to players that opt in (`DecisionDirector.considersNoEffectActivations`); the Human Baseline does not yet. R-17 decides when a sensible human would do it.

**Status.** Not started.
