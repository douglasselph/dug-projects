# Card-play guide · how a sensible human uses each card

R-07, 16 Dec 2026. One section per official card: the printed text, how a sensible human buys, activates and targets it, and the status of the Human Baseline and its tests. The batches R-08 to R-19 in `TASKS.md` fill these sections in order. What the Human Baseline does *today* is generated in [CARD_PLAY_INVENTORY.md](CARD_PLAY_INVENTORY.md).

## How a section is completed

1. Claude drafts **Human use** in a few lines (buy, activate, target, avoid), from the card text, the rules and common sense.
2. Claude asks the designer only what does not simply make sense: one question at a time, each with a recommended default, usually no more than three per card. "Makes sense" accepts the draft.
3. Claude changes the Human Baseline to match, adds the tests below, and sets **Status**.

**Tests per card.**
- *Decision unit tests* with `CardPlayTable` (`src/test/.../v35/cardplay/`): in a set-up position, the real Human Baseline buys, activates or targets as agreed and avoids the agreed mistakes. Effect mechanics stay in the `V39*Test` classes.
- *One integration test* with `CardPlayGame` (`src/integration/.../support/`): in a Full game with a forced Grove, the card is offered, bought, activated and resolves with real output, with no wasted use. Since 20 Dec (PG-02) `CardPlayGame.sweep` starts at a random seed in 1–40 and moves forward until the card is covered, checking every use; a failure names its seed and `-Dleaf.cardplay.seed=N` replays it. `./gradlew cardPlayExhaustiveTest` checks all 40 seeds (about 16 minutes). Seed numbers in the entries below are historical.
- *A use need not gain* (`CardPlayGame.Evidence.mustGain`) when it is the last Ready Plant spent to trigger a Refresh, a free Growth Pop, a use chained from another card (that card is judged), or a Main Action taken when Draw was not legal. An activation only to spend a card must be followed by a Refresh.

**Status values:** *Not started* · *Agreed* (human use settled, Human Baseline not yet changed) · *Done* (Human Baseline matches; tests pass).

**v38 notes** point to still-valid positions in `doc/rules/CARD_EFFECT_SCENARIOS.md` (v38-era) that can seed the decision tests, and flag stale ones.

## Roots

**One value scale (R-12, 17 Dec 2026).** All twelve Roots now start from the Draw origin (35) and add 4 points per expected pip gained, plus weights from `data/ai/human-baseline-pip-equivalents.properties` for effects with no direct pip value. A Root gaining nothing scores 35, below any Draw, and is held. The fixed amounts in the R-08 and R-10 entries below were replaced: Loot is scored as a Draw of the biggest Supply die; Scoot by the rise in the next Draw's expected roll; Recall by the Mulch token's worth (its die's average plus the Battle premium); Transplant by its weights-file amounts; Double Down and Kindred by their pips alone, with no fixed penalties. The agreed targets are unchanged. [CARD_CALIBRATION.md](CARD_CALIBRATION.md) shows every card against Draw.

### Root Double Down · `Root_05_01` · R-10

**Text.** Raise x2 one die. If its max, draw 1 die. (cost 5)

**Known gap.** Flat score 55 in either round; the die choice was the generic one (seen doubling a D4@1 over a D20@9).

**Human use.** *Agreed 17 Dec (R-10).*
- Buy: like any 5-cost Root.
- Activate: when doubling some die gains well, or lands it on its max so the draw follows.
- Target: the die with the most pips gained plus the draw's value; the draw counts as about one average Supply die (4–5 pips). So D6@3 (+3 and a draw) beats D20@3 (+3), and D20@9 (+9) beats both.
- Avoid: doubling a low die when a big one gains more; activating for +1 or +2 with no draw.
- *PG-02, 19–20 Dec.* Battle is judged by the Strikes: a D8@3 in a tied Strike beats a D20@12 in a Strike already won. The draw counts only when a Strike Square has room for the die. With every die at its max and nothing to draw (Draw not legal), activating for nothing (35) beats a Mulch or Upgrade that costs more than it gains.

**Tests.** `R10RootsCardPlayTest` (D6@3 to its max and the draw over D20@3; D20@9 over D6@3 with a draw; held for +1 with no draw; held when every die is at its max with nothing to draw; Battle doubles onto a max; designer scenarios: the tied-Strike D8, no draw with full Strike squares, Double Down for nothing over a costly Round Effect); `R10RootsCardPlayGameTest` (sampled seeds).

**Status.** Done.

### Root Four More · `Root_05_02` · R-10

**Text.** Raise any die by 1, four times (same die allowed). (cost 5)

**Known gap.** In Battle the raises were chosen one at a time by a generic +1 score, so they could not combine to swing a Strike (seen: behind High by 4, it put one raise on High and three on a won Low). Battle activation used the flat score.

**Human use.** *Agreed 17 Dec (R-10).*
- Buy: like any 5-cost Root.
- Activate: Cultivation, for the pips gained now (the shared hold-for-Battle cost decides timing); Battle, by the best Strike outcome the four raises reach together.
- Target: Battle, plan all remaining raises together to turn a loss into a tie or win, a tie into a win, or keep a close Strike safe, and re-plan after each raise; Cultivation, any uncapped die (the total pays).
- Avoid: raises on a die at its max; spreading raises over safely won Strikes while another is lost.

**Tests.** `R10RootsCardPlayTest` (behind High by 4: all four on High; behind Mid by 2 with Low tied: Mid +3 and Low +1, and chosen as the Battle Main); `R10RootsCardPlayGameTest` (seed 1).

**Status.** Done.

### Root on a Roll · `Root_05_03` · R-11

**Text.** Reroll a die until it rolls 3+. Ignore Roll Rewards. (cost 5)

**Known gap.** Only a die showing 1 or 2 was a target (hand D20@5, D6@2: it rerolled the D6@2); otherwise −30.

**Human use.** *Agreed 17 Dec (R-11), on the one value scale.*
- Buy: like any 5-cost Root (its 1 VP is counted with the card).
- Activate: for the expected pips gained, the 3+ average ((3 + max) / 2) minus the die's current face, on the Draw scale; Battle, by the Strike projection over every face it could land on.
- Target: the die with the biggest expected gain, any face: D20@5 (+6.5) over D6@2 (+2.5).
- Avoid: dice at or above their 3+ average.
- *PG-02, 20 Dec (designer).* The reroll is forced, so a loss counts: a D6@6 alone scores −1.5 pips, below doing nothing.

**Tests.** `R11RootsCardPlayTest` (D20@5 over D6@2; held with every die at or above its average; designer scenario: D6@6 scores a loss); `R11RootsCardPlayGameTest` (seed 2; seed 1 until R-15).

**Status.** Done.

### Root Well · `Root_05_04` · R-10

**Text.** Gain 1 Water. You may reroll up to 2 dice when using Water. [battle] Playing a Water costs no Support Action. (cost 5)

**Ruling (17 Dec).** Permissive: Root Well's Water may be spent the same round, including to Refresh, which readies Root Well itself. A research switch can make that Water usable only in a later round instead.

**Known gap.** Activation used flat scores (40 Cultivation; no Battle projection), ignoring what the gained Water can do now.

**Human use.** *Agreed 17 Dec (R-10).*
- Buy: like any 5-cost Root.
- Activate: Cultivation, for the best use of the gained Water now: a Refresh worth the spent Plants it readies (Root Well comes back Ready too, so no holding cost), or a two-die reroll; Battle, for the free two-die Water rerolls it unlocks on Strikes that matter, counting Water already held.
- Target: Refresh when valuable Plants are spent; otherwise reroll the two dice furthest below their average, in Battle on Strikes that can change.
- Avoid: activating with nothing worth refreshing or rerolling.

**Tests.** `R10RootsCardPlayTest` (Refresh of valuable spent Plants at once, no holding cost, and at most one Refresh per Root Well activation; switched off, no Water to spend); `GameFeaturesTest` (the switch); `R10RootsCardPlayGameTest` (seed 2; 1 until the Wisps: Cultivation Water spent the same round).

**Status.** Done.

### Root Awakening · `Root_07_01` · R-11

**Text.** Upgrade 1 die by 2 steps if it shows 3; otherwise, 1 step. Use the new die now. (cost 7)

**v38 notes.** Reuse: `upgrade-shows-three`, `upgrade-replace-open-row`. Check against v39 "otherwise, 1 step" before reusing `upgrade-final-unavailable` and `upgrade-beyond-d20`.

**Known gap.** Fixed base 75 plus a dice-development nudge: it scored 100 for a D4@4 upgraded to a D6 (−0.5 pips now).

**Human use.** *Agreed 17 Dec (R-11), on the one value scale.*
- Buy: like any 7-cost Root.
- Activate: for the pips gained now, the upgraded die's average minus the current face (the new die is used now), plus the shared lasting-upgrade credit, because the bigger die is kept (designer, 17 Dec, R-12; it replaced the R-11 ruling that left this to trained players); Battle, by the Strike projection over the new die's faces.
- Target: the biggest gain now; a die showing 3 gains two steps.
- Avoid: an upgrade whose loss now outweighs the lasting credit.

**Tests.** `R11RootsCardPlayTest` (D10@3 to a D20; a loss now set against the lasting upgrade; no Refresh credit when it gains nothing; Battle projection); `DesignerScenarioTest` (a lasting upgrade gaining 1.5 now beats a D4 Draw); `R11RootsCardPlayGameTest` (seed 1).

**Status.** Done.

### Root Appreciation · `Root_07_02` · R-11

**Text.** Gain 1 worm. Each worm [worm] is worth 1 more this round. [battle] Playing a Worm costs no Support Action. (cost 7)

**v38 notes.** Reuse as starting positions: `free-worm-after-two`, `free-worm-both-uses`, `free-multiple-activations`, `free-expires-and-locks`, `free-sunlight-still-paid`.

**Known gap.** Flat 60 in either round, ignoring Worms held; a fixed +35 for gaining any Worm while grafted.

**Human use.** *Agreed 17 Dec (R-11), on the one value scale.*
- Buy: like any 7-cost Root.
- Activate: Cultivation, for the purchase value the Worms add: (Worms + 1) × (Worm value + 1) − Worms × Worm value, on the Draw scale; Battle, by the Strike its boosted Worms can swing, placed free (Worms already in a Strike Square also gain +1).
- Target: none.
- Avoid: activating in Battle with every Strike settled. While it is Ready, a Worm is worth one pip more to gain and one pip more to keep; a Bee (2) is still preferred to a Worm.

**Tests.** `R11RootsCardPlayTest` (worth more with Worms held; Battle scored by the Strike it swings); `RootAppreciationBaselineTest`; `R11RootsCardPlayGameTest` (seed 1; seed 2 between R-14 and R-15).

**Status.** Done.

### Root Transplant · `Root_07_03` · R-08

**Text.** Swap a grafted card for one costing 2 more. Place the new card face up. (cost 7)

**Known gap.** Closed in R-08 (the replacement took the first legal option).

**Human use.** *Agreed 16 Dec (R-08).*
- Buy: like any 7-cost Root.
- Activate: when a spent card other than Transplant has a +2 card in stock; in the last Cultivation round, also to swap Transplant itself. Otherwise hold it.
- Target: a spent (face-down) card other than Transplant, so it returns Ready and Transplant is kept; then Transplant itself; best replacement card breaks ties. Once no later Cultivation round remains, swapping Transplant itself is as good as swapping a spent card.
- Avoid: swapping away a Ready card you could still use.

**Ruling (16 Dec).** A Transplant reached through Vine and Again may swap the card being reused; Vine and Again's "stays spent" is then skipped and the new card stays face up.

**Tests.** `R08RootsCardPlayTest` (swap a spent card and keep Transplant; swap Transplant rather than a Ready card; activation scores in the last and a non-last Cultivation round; Vine and Again chain); `R08RootsCardPlayGameTest` (seed 1; seed 3 until R-15).

**Status.** Done.

### Root Kindred · `Root_07_04` · R-10

**Text.** Set a die to match the value of another (cost 7)

**Known gap.** Activation scored positively even when every legal copy lowers a die (seen: D6 set from 5 to 3); Battle activation used the flat score.

**Human use.** *Agreed 17 Dec (R-10).*
- Buy: like any 7-cost Root.
- Activate: only when some copy raises a die usefully (classic: a big die showing low copies a high value, D20@3 copying D8@8 for +5); Cultivation by pips gained, Battle by the best Strike outcome; otherwise hold it.
- Target: the copy with the biggest gain, or in Battle the best Strike result.
- Avoid: lowering a die. Copying a 1 to set up Vine Yield's VP is real advanced play, left to the trained players (designer, 17 Dec).

**Tests.** `R10RootsCardPlayTest` (D20@3 copies D8@8; held in Cultivation and not chosen in Battle when every copy lowers); `R10RootsCardPlayGameTest` (seed 1: copies upward whenever it can).

**Status.** Done.

### Root & Scoot · `Root_09_01` · R-08

**Text.** You may discard up to 3 dice from your Dice Supply. [battle] Withdraw all your dice from one Strike Square. You no longer participate in that strike. (cost 9)

**Human use.** *Agreed 16 Dec (R-08).*
- Buy: like any 9-cost Root.
- Activate: in Cultivation, when small dice (D4, D6) are next in the Supply with a D8 or bigger behind them. In Battle, only when hopelessly losing a Strike (facing a Wound and behind by the hopeless deficit, 10).
- Target: discard up to three of the smallest Supply dice (the next draws), only D4/D6, and only when a bigger die waits. In Battle, withdraw from the Strike where withdrawing helps most.
- Avoid: withdrawing from a Strike you are winning, tied in or only narrowly losing: a withdrawn player earns no win VP.

**Rules check (16 Dec).** Withdrawing does not lock in a win; the designer confirmed the printed rule.

**Tests.** `R08RootsCardPlayTest` (cycles the small front dice; keeps the Supply with nothing big behind; withdraws from a hopeless Strike; not played when narrowly behind); `R08RootsCardPlayGameTest` (seed 1; 6 until the Wisps; seed 14, then 30 after R-11, 15 after R-12, 6 after R-15).

**Status.** Done.

### Root Cause · `Root_09_02` · R-11

**Text.** Flip one of your dice to its opposite face (cost 9)

**Known gap.** A fixed base of 55 kept it above a Draw with no useful flip (scored 69).

**Human use.** *Agreed 17 Dec (R-11), on the one value scale.*
- Buy: like any 9-cost Root.
- Activate: for the pips the best flip gains (opposite face minus current), on the Draw scale; Battle, by the Strike projection.
- Target: the die with the biggest gain (D20@4 to 17); D4s cannot be flipped.
- Avoid: flipping a die down.
- *PG-02, 20 Dec (designer).* The flip is forced, so a loss counts: with only a D6@6 or a D10@7 to flip, it scores −3 pips (seed 32, which had activated it as "no loss").

**Tests.** `R11RootsCardPlayTest` (D20@4 to 17, above a Draw; held with no gain; designer scenario: the forced flip scores a loss); `R11RootsCardPlayGameTest` (seed 4; seed 1 until R-12 changed that game).

**Status.** Done.

### Root Loot · `Root_09_03` · R-08

**Text.** Draw any die from your Dice Supply (cost 9)

**Human use.** *Agreed 16 Dec (R-08).*
- Buy: like any 9-cost Root.
- Activate: scored as a Draw of the die it takes, minus 1 point so a plain Draw wins a tie (*PG-02, designer 19 Dec*). As the last Ready Plant its Refresh credit makes it beat a Draw of the same die.
- Target: the biggest Supply die, in both rounds.
- Avoid: playing it when the Supply holds only one size and it is not the last Ready Plant, where a plain Draw does the same.

**Designer note.** Activating a Plant just so it is spent before a full Plant refresh going into Battle is common; that is a general consideration, not this card's. See the R-19 section.

**Tests.** `R08RootsCardPlayTest` (draws the biggest; scores as a Draw of its die and loses the tie); `DesignerScenarioTest.ReferenceReview` (last Ready Root Loot beats a Draw of the same D20; not last Ready, the Draw wins); `R08RootsCardPlayGameTest` (seed 15; seed 14 until R-12 changed that game).

**Status.** Done.

### Root Recall · `Root_09_04` · R-08

**Text.** Mulch any die from your Dice Discard Bin. (cost 9)

**Human use.** *Agreed 16 Dec (R-08).*
- Buy: like any 9-cost Root.
- Activate: when the Discard holds a D8 or bigger (most often a D12 or D20).
- Target: the biggest Discard die; its showing value does not matter.
- Avoid: Mulching a D4 or D6 just to use the card.

**Designer note.** Mulching a small die to thin the dice that cycle is advanced play; the Human Baseline need not do it.

**Tests.** `R08RootsCardPlayTest` (biggest die even when a small die shows low; activation by size); `R08RootsCardPlayGameTest` (seed 3; 6 until the Wisps; seed 14, then 18 after R-12).

**Status.** Done.

## Vines

### Shift Happens · `Vine_07_01` · R-13

**Text.** Flip one of your cards, [battle] or, flip 1 opponent's Root or Vine card. (cost 7)

**Known gap.** Scored by a rough proxy (card base ÷ 4 + cost ÷ 2) on a base of 55, above a D6 Draw with nothing to flip.

**Human use.** *Agreed 17 Dec (R-13), on the one value scale.*
- Buy: like any 7-cost Vine.
- Activate (Cultivation): the better of two flips. Ready your best Spent Plant: as the last Main Action it waits for a later round and is worth `shift.ready_later_share` (0.85) of what it gains when used, measured now without this round's Buy-cost credit; with a Main Action still to come, the better of that and its gain now less a Draw. Or flip down your last other Ready Plant so every Plant is Spent and all Refresh at Cleanup (the Refresh weights).
- Activate (Battle): flip down the opponent's Ready Root or Vine whose Battle effect would do the most to the Strikes, scored from their side with the same Strike projection; or, with Sunlight held for another Main Action, ready your best Spent Plant by its Strike projection.
- Target: as scored above; never Shift Happens itself.
- Avoid: readying a weak card (Root Four More is a toss-up with a D6 Draw; Root on a Roll loses). Randomness between close options is R-23.

**Tests.** `R13VinesCardPlayTest` (readies Root Cause over Four More; flips down the last other Ready Plant; flips down the opponent's Four More in Battle); `DesignerScenarioTest.ShiftReadyLater` (5 scenarios); `R13VinesCardPlayGameTest` (seed 1; 29 until the Wisps; seed 23 until R-14).

**Status.** Done.

### Vine and Again · `Vine_07_02` · R-13

**Text.** Use the effect of another spent Root or Vine (cost 7)

**Known gap.** Scored by the reused card's base and cost (base 60), not by what its effect would do now.

**Human use.** *Agreed 17 Dec (R-13), on the one value scale.*
- Buy: like any 7-cost Vine.
- Activate: worth exactly what the best Spent Root or Vine effect gains if used now: Cultivation pips, or its Strike projection in Battle. Held with no Spent Root or Vine.
- Target: that card. Shift Happens, Vine and Again and O Edelweiss count as zero inside each other.
- Avoid: reusing a card that gains nothing.

**Tests.** `R13VinesCardPlayTest` (reuses Root Cause on D20@2 over Four More; held with none Spent); `R13VinesCardPlayGameTest` (seed 29; 9 until the Wisps; seed 1, then 13 after R-14).

**Status.** Done.

### Vine and Punishment · `Vine_07_03` · R-13

**Text.** [cultivation] Reroll 1 die. On a 3, draw a die. [battle] Choose 1 Strike row. Reduce all opponent dice there by 3. (cost 7)

**Known gap.** Battle used a rough "row need ÷ 2": the Strike-row projection existed but was wired to an older effect name.

**Human use.** *Agreed 17 Dec (R-13), on the one value scale.*
- Buy: like any 7-cost Vine.
- Activate (Cultivation): the reroll's expected change plus the 1-in-sides chance of a 3 times the next Draw's expected roll. Held when no reroll gains.
- Activate (Battle): the Strike-row projection of −3 on every opposing die in the row (never below 1).
- Target: the die with the most expected gain; in Battle, the row where the reduction does the most to the Strike.
- Avoid: rerolling a die at or above its average.
- *PG-02, 20 Dec (designer).* The reroll is forced, so a loss counts: with every die at its max it scores below zero.

**Tests.** `R13VinesCardPlayTest` (rerolls D20@2 over D6@1; held on high dice; designer scenario: dice at their max score a loss; reduces the row where −3 turns a loss into a win); `R13VinesCardPlayGameTest` (seed 27; seed 13 until R-15).

**Status.** Done.

### Vine Yield · `Vine_07_04` · R-13

**Text.** Gain 1 VP if you have a die showing a 1. With a Flower, gain 1 more VP for a second 1. (cost 7)

**Known gap.** Never bought at official strength in R-05 (0 of 6 games). After R-12 it was bought but never activated, and Battle counted a VP gained outside a Strike as only 3 points. Pinned in `V39ResearchControlTest` until R-13.

**v38 notes.** Stale: `raise-vine-yield-single` is the v38 raise; v39 gains VP for 1s.

**Human use.** *Agreed 17 Dec (R-13), on the one value scale.*
- Buy: like any 7-cost Vine.
- Activate (Cultivation): VP × `vp` (5 pips; 12 in the last Cultivation round). The 1 is not used up, so with a 1 showing it beats a D6 Draw.
- Activate (Battle): each VP worth `vp` at 1 point per pip of Strike margin, the same 5 as Cultivation (designer scenarios): above a +4 Raise that changes no outcome, below a Raise that secures, ties or flips a Strike. The same weight now values VP Round effects in Battle.
- Target: none.
- No 1 showing: no effect; it may still be spent, as any Ready Plant may (designer, 23 Dec).
- Avoid: none; it arrives Spent and is often Transplanted before it is Ready.

**Tests.** `R13VinesCardPlayTest` (beats a D6 Draw with a 1, held without; no effect with no 1; 2 VP from two 1s with a Flower); `DesignerScenarioTest.BattleVp` (3 scenarios); `R13VinesCardPlayGameTest` (seed 9, Cultivation; seed 1 until R-15; every use gains VP; no game in seeds 1–60 uses it in Battle, and with no 1 in a Strike it scores below the origin). Official Vine Yield now resolves in `V39ResearchControlTest` (3 times in 30 games) and its three controls are detected; the pins are removed.

**Status.** Done.

### Low & Behold · `Vine_09_01` · R-14

**Text.** Set a die showing your lowest value to its maximum (cost 9)

**Known gap.** A flat base of 68 beat a D6 Draw while gaining nothing.

**Human use.** *Agreed 17 Dec (R-14), on the one value scale.*
- Buy: like any 9-cost Vine.
- Activate: for the pips gained (maximum minus your lowest showing value); Battle, by the Strike projection.
- Target: among dice tied at the lowest value, the one with the most sides (D20@2 over D6@2).
- Avoid: using it when the lowest die is already at its maximum.

**Tests.** `R14VinesCardPlayTest` (D20@2 over D6@2; held when the lowest die is at max); `R14VinesCardPlayGameTest` (seed 25; 18 until the Wisps; every use raises; seed 25 until R-15, 3 until R-17).

**Status.** Done.

### Parting Thorn · `Vine_09_02` · R-14

**Text.** [cultivation] May flip 1 of your Plant cards. [battle] Choose 1 opponent. They suffer 1 Wound; you choose the card. (cost 9)

**Known gap.** Battle used fixed bases (45 / 80) and a rough denial; Cultivation a base-and-cost proxy.

**Human use.** *Agreed 17 Dec (R-14), on the one value scale.*
- Buy: like any 9-cost Vine.
- Activate (Cultivation): the optional own flip, scored like Shift Happens's: ready your best Spent Plant (`shift.ready_later_share`), or burn your last other Ready Plant so all Refresh. Declined when nothing gains.
- Activate (Battle): the best legal Wound. Normal Wound rules apply: flip a Ready card, or Snip an eligible outer card only once all that opponent's Plants are Spent. A flip is worth `deny.share` (0.75) of what the card would do for its owner; a Snip is worth `wound.snip_battle` (450 Battle points) plus the card's VP at `vp`.
- Target: as scored; never Parting Thorn itself.
- Avoid: flipping a Ready card that does nothing for them while a Snip is available against another opponent.

**Tests.** `R14VinesCardPlayTest` (readies Root Cause; Snips when all are Spent; flips a Ready card); `DesignerScenarioTest.PartingThornWound` (3 scenarios); `R14VinesCardPlayGameTest` (seed 25; 49 until the Wisps; seed 50, the game that found the zero-VP Strike crash, until R-15).

**Status.** Done.

### Saplink Trellis · `Vine_09_03` · R-14

**Text.** For each Root or Vine, Raise 2 dice +1 (cost 9)

**v38 notes.** Reuse: `raise-two-distinct`, `raise-only-one`.

**Known gap.** A flat base of 65 in both phases.

**Human use.** *Agreed 17 Dec (R-14), on the one value scale.*
- Buy: like any 9-cost Vine; it keeps its small credit for buying more Roots and Vines.
- Activate: for the +1s that can actually be placed, two different dice per Root or Vine (itself included), skipping dice at max; Battle, by the best placement's Strike projection (at most one Raise per die per Root or Vine).
- Target: dice with room; in Battle, each +1 by its Strike projection.
- Avoid: counting Raises that would land on maxed dice.

**Tests.** `R14VinesCardPlayTest` (3 real Raises from 2 pairs; played in Battle when its two Raises tie a Strike); `R14VinesCardPlayGameTest` (seed 18; every use raises; seed 10 until R-15, 3 until R-17).

**Status.** Done.

### Vine and Dine · `Vine_09_04` · R-14

**Text.** Spend a worm or bee to Raise any die by 5 (cost 9)

**Known gap.** +5 at a base of 45 less a fixed −20 at "reserve levels".

**Human use.** *Agreed 17 Dec (R-14), on the one value scale.*
- Buy: like any 9-cost Vine.
- Activate: +5 (capped) less what the paid critter would give when used: a Worm 1 pip, a Bee 2. A spent critter goes back to the Grove (designer correction, 17 Dec; the engine does this everywhere). Battle: the best +5 by Strike projection, less the critter's +1 or +2.
- Target: the die with the most room; pay a Worm before a Bee.
- Avoid: paying the only Bee for +5 when a D6 Draw is available (designer scenario).

**Tests.** `R14VinesCardPlayTest` (pays the Worm, D10@3 to 8; held with no critter); `DesignerScenarioTest.VineAndDineCritter` (3 scenarios; the last-round one needed the full hold-for-Battle cap for on-scale cards); `R14VinesCardPlayGameTest` (seed 43; 18 until the Wisps; every use raises; seed 10 until R-15, 3 until R-17).

**Status.** Done.

### Reap What You Roll · `Vine_11_01` · R-15

**Text.** Discard 1 die; draw 2. Activate 1 Ready Root. (cost 11)

**Human use.** Discard the die with the lowest face and draw two: worth the two draws' expected rolls less that face. In Battle, the drawn dice go to the Strikes and are scored by projection. Without a die to discard the Root still activates. Then it must activate one Ready Root that can act (the engine requires it); that Root is Spent. Activate the Root with the best gain now less its hold-for-Battle cost; its Buy cost is not counted twice. Battle: the first step's Strike projection plus the chained Root's own Battle score. The Root is scored on the dice as this card's own step leaves them, and a forced loss counts (designer, 23 Dec).
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R15VinesCardPlayTest`; `R15VinesCardPlayGameTest` (seed 2).

**Status.** Done.

### Berry Tasty · `Vine_11_02` · R-15

**Text.** Raise all your D8s +4. Activate 1 Ready Root. (cost 11)

**Human use.** The capped +4 on every D8; other sizes unchanged. Then it must activate one Ready Root that can act (the engine requires it); that Root is Spent. Activate the Root with the best gain now less its hold-for-Battle cost; its Buy cost is not counted twice. Battle: the first step's Strike projection plus the chained Root's own Battle score. The Root is scored on the dice as this card's own step leaves them, and a forced loss counts (designer, 23 Dec). Holding for Battle: with Battle next, the chain spends two cards and each carries the full hold cost (designer: save both and Draw); two rounds away, no hold cost ("a lot can happen in a full extra round").
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R15VinesCardPlayTest`; `R15VinesCardPlayGameTest` (seed 9; 2 until the Wisps; every use raises).

**Status.** Done.

### Rise and Vine · `Vine_11_03` · R-15

**Text.** Raise all your dice +2. Activate 1 Ready Root. (cost 11)

**Human use.** The capped +2 on every die. Then it must activate one Ready Root that can act (the engine requires it); that Root is Spent. Activate the Root with the best gain now less its hold-for-Battle cost; its Buy cost is not counted twice. Battle: the first step's Strike projection plus the chained Root's own Battle score. The Root is scored on the dice as this card's own step leaves them, and a forced loss counts (designer, 23 Dec). Holding for Battle: with Battle next, the chain spends two cards and each carries the full hold cost (designer: save both and Draw); two rounds away, no hold cost ("a lot can happen in a full extra round").
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R15VinesCardPlayTest`; `DesignerScenarioTest.VineRootChainHold` (2 scenarios); `R15VinesCardPlayGameTest` (seed 2; 1 until the Wisps; every use raises).

**Status.** Done.

### Vine's the Limit · `Vine_11_04` · R-15

**Text.** Set a die up to a D12 to its maximum value. Activate 1 Ready Root. (cost 11)

**Human use.** Set the die with most room, up to a D12 (never a D20), to its maximum. Then it must activate one Ready Root that can act (the engine requires it); that Root is Spent. Activate the Root with the best gain now less its hold-for-Battle cost; its Buy cost is not counted twice. Battle: the first step's Strike projection plus the chained Root's own Battle score. The Root is scored on the dice as this card's own step leaves them, and a forced loss counts (designer, 23 Dec). Holding for Battle: with Battle next, the chain spends two cards and each carries the full hold cost (designer: save both and Draw); two rounds away, no hold cost ("a lot can happen in a full extra round").
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R15VinesCardPlayTest`; `DesignerScenarioTest.VineRootChainHold` (1 scenario); `R15VinesCardPlayGameTest` (seed 2; every use raises; seed 1 until R-17).

**Status.** Done.

## Flowers

### Alluring Nectar · `Flower_11_01` · R-16

**Text.** Gain or steal a Butterfly. Turn all your Butterflies face up. [battle] Using a Butterfly costs no Support Action. (cost 11)

**v38 notes.** Reuse: `free-bee-butterfly-resource`, `free-expires-and-locks`.

**Human use.** Steal a Butterfly whenever an opponent holds one; otherwise take one from the Grove (designer: "no question steal the butterfly"). A gained Butterfly is worth `butterfly` (3 pips) per use left, one use per `butterfly.rounds_per_use` rounds left (Wisps, 17 Dec: it was one use before), plus `vp` per Nectar grafted (1 VP per Butterfly at game end); a steal adds `deny.share` of its worth to the owner. Turning own face-down Butterflies up is worth `butterfly` each, nothing when the Refresh is due anyway. Beats a D6 Draw mid-game with no Butterfly held. Battle: the same Butterfly value plus each Ready Butterfly's free keep-the-better reroll on the own Strike die with most to gain. The Butterfly is what counts (designer): it beats a +4 that changes nothing and loses to a +4 that changes a Strike.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.AlluringNectarButterfly` (4 scenarios); `R16FlowersCardPlayGameTest` (seed 11; 19 until the Wisps).

**Status.** Done.

### Bloom Backbone · `Flower_11_02` · R-16

**Text.** Raise all your dice by 2 per grafted Flower (cost 11)

**v38 notes.** Stale: `raise-grafted-count` counted Vines and Flowers; v39 raises 2 per grafted Flower.

**Human use.** The capped +2 per grafted Flower (itself included) on every die. Battle: the Raise planner over the same Raises.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R16FlowersCardPlayTest` (+4 on each die with two Flowers; held with every die at max; played in Battle when it wins a Strike); `R16FlowersCardPlayGameTest` (seed 4; 19 until the Wisps; every use raises; seed 3 until R-17).

**Status.** Done.

### Sapping Snapdragon · `Flower_11_03` · R-16

**Text.** Raise one die by 2 per grafted Vine. [battle] Reduce any die by 2 per grafted Vine. (cost 11)

**Human use.** *Battle agreed 23 Dec (two designer scenarios).* It arrives Spent and is rarely Ready in Battle.
- Buy:
- Activate (Cultivation): the capped +2 per grafted Vine on the die with most room.
- Activate (Battle): the Raise and the cut together, worth what they do to the Strikes (`SnapdragonBattlePriority`). Until 23 Dec only the Raise was counted. A sure Strike win beats a D20 Draw that wins on 7 or more.
- Target: the Raise that does most with the best cut after it, then the best cut. The same projection scores the card.
- Avoid:

**Tests.** `DesignerScenarioTest.SappingSnapdragonBattle`; `R16FlowersCardPlayTest`; `R16FlowersCardPlayGameTest` (seed 61, searched to 160; every use raises; seed 87 until R-18).

**Status.** Done.

### Someday Sunflower · `Flower_11_04` · R-16

**Text.** Gain 2 Sunlight (cost 11)

**Human use.** Cultivation: two Sunlight tokens at the designer-set token worth (`sunlight.*`), the second with one more held, as many as the Grove holds; nothing once no Battle remains. Battle: the first token funds the best other Ready Plant now (its Battle score above the origin; never another Sunflower, which made two Ready Sunflowers fund each other without end until 17 Dec); the second is kept at the token worth.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R16FlowersCardPlayTest`; `R16FlowersCardPlayGameTest` (seed 20).

**Status.** Done.

### Bee-loved Bloom · `Flower_14_01` · R-17

**Text.** Gain or Steal a Bee [bee]. Each of your bees is worth 2 more this round. [battle] Using a Bee costs no Support Action. (cost 14)

**v38 notes.** Reuse: `free-bee-butterfly-resource`, `free-expires-and-locks`.

**Human use.** Steal a Bee whenever an opponent holds one, otherwise take one from the Grove (as with Nectar's Butterfly); a steal adds `deny.share` of the owner's Bee. A Bee kept is worth its +2 later. The +2 on each Bee this round counts only when spending the Bees now, boosted, reaches a higher Buy cost: then Bloom beats a D6 Draw. Otherwise a D6 Draw wins and the Bloom is held for a round where it matters (designer: "saving that nice +8 is no joke"). Battle: the Bee gained, and every Bee placed free at its boosted worth by the Raise planner, less what the Bees held would do anyway.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.FlowersBPetalAndBees` (steal; beats a D6 Draw reaching a new cost; loses to it otherwise); `R17FlowersCardPlayGameTest` (seed 3).

**Status.** Done.

### Bloom Backflip · `Flower_14_02` · R-17

**Text.** Flip one of your dice. [battle] Flip an opponent's die in a later strike. (cost 14)

**Human use.** The best own opposite-face flip (never a D4); held when no flip gains. Battle: the best own flip plus the best flip of an opponent's die in a later Strike, each by its Strike projection.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R17FlowersCardPlayTest` (D10@2 to 9 over a D6 Draw; held when no flip gains; played in Battle when the flip wins a Strike); `R17FlowersCardPlayGameTest` (seed 4; 3 until the Wisps).

**Status.** Done.

### Gust of Petals · `Flower_14_03` · R-17

**Text.** Reroll 1 die per distinct die size in your Dice Hand. [battle] One reroll may instead target an opposing die of your choice. (cost 14)

**Human use.** One required reroll per distinct die size, each on the die with most expected gain (its average less its face); rerolls left over repeat a rerolled die at no expected change. Held when every die shows above its average. Battle: the same on open Strike dice, by the expected Strike projection; one reroll may instead hit the opposing die showing most above its average.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R17FlowersCardPlayTest` (two sizes, two rerolls worth +6, over a D6 Draw; held on high dice); `R17FlowersCardPlayGameTest` (seed 4; 3 until the Wisps).

**Status.** Done.

### Petal To Die 4 · `Flower_14_04` · R-17

**Text.** Gain a D4. Use it now. Then discard any number of D4's. Draw a die for each D4 discarded. (cost 14)

**v38 notes.** Reuse: `now-petal-in-order`, `now-no-space`.

**Human use.** Needs a returned D4 in the Grove (the D4 space starts empty); it cannot steal. The D4 counts as a D4 drawn now, plus `vp` per Petal grafted (1 VP per owned D4); the lasting D4 in the dice is ignored (designer: Petal beats a D6 Draw). Then each D4 showing less than a Draw is cycled for one, the new D4 included. Battle: the D4 placed in its best Strike, its VP, and low D4s cycled.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.FlowersBPetalAndBees` (beats a D6 Draw mid-game); `R17FlowersCardPlayTest` (nothing with no Grove D4; cycles a D4 showing 1 and the new D4 below a Draw, keeps a 4); `R17FlowersCardPlayGameTest` (seed 1; 4 until the Wisps; seed 3 until R-18).

**Status.** Done.

### Bursting Blossom · `Flower_17_01` · R-18

**Text.** Activate 1 Ready Vine. Draw 1 die for each die showing its maximum value, up to 2 dice. (cost 17)

**Human use.** It must activate a Ready Vine that can act (the engine requires it); the Vine with the best gain now less its hold-for-Battle cost is chosen, and its Buy cost is not counted twice. Then one Draw per die at its maximum, up to 2; a Vine that sets a die to its maximum (Low & Behold, Vine's the Limit) adds one. Battle: the Vine's own Battle score plus the Draws' expected Strike placement.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `R18FlowersCardPlayTest` (Low & Behold, then 2 Draws; held with no Vine and no die at max); `R18FlowersCardPlayGameTest` (seed 6; 10 until the Wisps).

**Status.** Done.

### Forget-Me-Not · `Flower_17_02` · R-18

**Text.** Choose any 1 die from your Discard. Use it now. Activate 1 Ready Vine. (cost 17)

**v38 notes.** Reuse: `now-forget-me-not`, `now-no-space`, `now-locked-row`.

**Human use.** The biggest Discard die, used now and worth a Draw of its size (designer: "gain that 10.5"); no credit for its coming back sooner, since it returns to the Discard. It must activate a Ready Vine that can act (the engine requires it); the Vine with the best gain now less its hold-for-Battle cost is chosen, and its Buy cost is not counted twice. Battle: the die placed in its best Strike, plus the Vine.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.FlowersCChains` (a D20 in the Discard beats a D6 Draw); `R18FlowersCardPlayTest` (takes the D20); `R18FlowersCardPlayGameTest` (seed 112; 21 until the Wisps). *PG-02, designer 19 Dec:* covered by its Battle use only; Human Baseline used it in Cultivation in 0 of 40 seeds (limitation recorded), and any Cultivation use that does occur is checked.

**Status.** Done.

### O Edelweiss · `Flower_17_03` · R-18

**Text.** Twice you may play another face-up card or flip another card (cost 17)

**Human use.** Its two choices are planned together: play a Ready card (its measured gain less its hold-for-Battle cost), flip a Spent card up and play it, or flip a Spent card up for later (`shift.ready_later_share` of its gain, as Shift Happens). Flipping the last other Ready card down to complete the Refresh is scored as Shift Happens does. With a Spent Root Cause and a D20 showing 2, it flips Root Cause up and plays it (designer: saving it is advanced play). It carries its own hold-for-Battle cost. Battle: unchanged (`BattleOEdelweissAnalyzer`).
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.FlowersCChains` (flips Root Cause up and plays it; beats a D6 Draw); `R18FlowersCardPlayGameTest` (seed 19; 7 until the Wisps).

**Status.** Done.

### Queen's Blossom · `Flower_17_04` · R-18

**Text.** Draw 1 die. Draw 1 more die or activate 1 Ready Vine. (cost 17)

**Human use.** A Draw, then the better of a second Draw and the best Ready Vine's gain less its hold-for-Battle cost (designer: the Vine for +7 with Cultivation next; with Battle next, Draw and keep the Vine). The choice is made the same way at resolution. Battle: the first Draw's Strike placement plus the better of the second Draw and the Vine's Battle score.
- Buy:
- Activate:
- Target:
- Avoid:

**Tests.** `DesignerScenarioTest.FlowersCChains` (2 scenarios); `R18FlowersCardPlayTest` (two Draws with no Ready Vine); `R18FlowersCardPlayGameTest` (seed 19; 10 until the Wisps).

**Status.** Done.

## Wisps

A played Wisp gives up its end-game VP (`vp` pips each, more in the last Cultivation round), so it is played only when its measured gain beats that VP; no random willingness gate. Per-card VP below is what the engine parses from the card's VP icon. Wisp effects resolve through the shared effect handlers, so there is no Wisp `CardPlayGame` test; the decision tests cover them.

### Wisp of Honor · `Wisp_Award_VP` · R-19

**Text.** Choose 1 player with Wisps. Look at their Wisps, then Steal 1 of your choice. (2 copies, 2 VP each)

**v38 notes.** Stale: `wisp-honor-*` describe the v38 trash version; v39 steals a chosen Wisp.

**Human use.** The stolen Wisp's VP, unseen until played, at the deck average (36 VP over 32 holdable Wisps) plus the denial (`deny.share` split across opponents); nothing when no opponent holds a Wisp. Against its own 2 VP it is a near miss with one opponent, so it is usually kept.

**Tests.** `R19WispsCardPlayTest`.

**Status.** Done.

### Berry Patient · `Wisp_Award_VP2` · R-19

**Text.** Each player with Wisps must give you 1 Wisp of their choice. (1 copy, 3 VP)

**v38 notes.** Stale: `wisp-patient-*` describe the v38 trash version; v39 each player gives you a Wisp.

**Human use.** 1 VP from each opponent holding a Wisp (each gives its least useful) plus the denial split across opponents, against its own 3 VP. Kept with 2 or 3 players; played with 4 when every opponent holds a Wisp (designer, 17 Dec). Designer note: with 2 players it is worse than Wisp of Honor, so the card may need a fix; not changed here.

**Tests.** `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Whispering Wings · `Wisp_Gain_Critters` · R-19

**Text.** Gain any 2 critters (3 copies, 1 VP each)

**Human use.** The two best critters the Grove holds, a held Bee at `bee.held` and a Worm at `worm.held`. With no critters mid-game it is played for two Bees (designer). Which critter is taken is the shared reward choice (the one the player is short of).

**Tests.** `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Pollinating Wisp · `Wisp_Gain_Green` · R-19

**Text.** Gain or Refresh Green Butterfly (4 copies, 1 VP each)

**Human use.** Gain the Butterfly: worth `butterfly` per use left, one use per `butterfly.rounds_per_use` rounds left (at least one), plus `vp` per Nectar grafted; taken from an opponent, plus `deny.share` of their worth. Owned and face down: one use (Refresh). Owned and Ready: nothing, so it is kept. Early it beats its 1 VP; with about 2 rounds left it is kept.

**Tests.** `R19WispsCardPlayTest`; `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Pollinating Wisp · `Wisp_Gain_Purple` · R-19

**Text.** Gain or Refresh Purple Butterfly (2 copies, 1 VP each)

**Human use.** Gain the Butterfly: worth `butterfly` per use left, one use per `butterfly.rounds_per_use` rounds left (at least one), plus `vp` per Nectar grafted; taken from an opponent, plus `deny.share` of their worth. Owned and face down: one use (Refresh). Owned and Ready: nothing, so it is kept. Early it beats its 1 VP; with about 2 rounds left it is kept.

**Tests.** `R19WispsCardPlayTest`; `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Pollinating Wisp · `Wisp_Gain_Red` · R-19

**Text.** Gain or Refresh Red Butterfly (4 copies, 1 VP each)

**Human use.** Gain the Butterfly: worth `butterfly` per use left, one use per `butterfly.rounds_per_use` rounds left (at least one), plus `vp` per Nectar grafted; taken from an opponent, plus `deny.share` of their worth. Owned and face down: one use (Refresh). Owned and Ready: nothing, so it is kept. Early it beats its 1 VP; with about 2 rounds left it is kept.

**Tests.** `R19WispsCardPlayTest`; `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Pollinating Wisp · `Wisp_Gain_Yellow` · R-19

**Text.** Gain or Refresh Yellow Butterfly (3 copies, 1 VP each)

**Human use.** Gain the Butterfly: worth `butterfly` per use left, one use per `butterfly.rounds_per_use` rounds left (at least one), plus `vp` per Nectar grafted; taken from an opponent, plus `deny.share` of their worth. Owned and face down: one use (Refresh). Owned and Ready: nothing, so it is kept. Early it beats its 1 VP; with about 2 rounds left it is kept.

**Tests.** `R19WispsCardPlayTest`; `DesignerScenarioTest.Wisps`.

**Status.** Done.

### Pocketed Spark · `Wisp_Mulch_Die` · R-19

**Text.** Gain Mulch; Store 1 die from your discard on it. (4 copies, 1 VP each)

**Human use.** The biggest Discard die stored for later, at its average roll: a D20 (10.5) is worth the 1 VP, a D6 (3.5) is not.

**Tests.** `R19WispsCardPlayTest`; `HumanBaselineCultivationStrategyTest`.

**Status.** Done.

### Wispquake (event, fires on the last Wisp gain) · `Wisp_Quake` · R-19

**Text.** All players reroll their Dice Hand, keeping up to 1 die unchanged (up to 2 for the activating player). (1 copy, 0 VP)

**Human use.** Never held. The keep-dice choice is unchanged: keep the dice that reroll worst.

**Tests.** `WispDeckTest` (unchanged).

**Status.** Done.

### Pollen Theft · `Wisp_Swap_Die` · R-19

**Text.** Swap one of your dice with an opponent’s same-size die (no re-rolls) (3 copies, 1 VP each)

**Human use.** Cultivation: the best same-size swap, your gain plus `deny.share` of the opponent's loss. Battle: the existing Strike projection of the best swap.

**Tests.** `R19WispsCardPlayTest`.

**Status.** Done.

### Overgrowth · `Wisp_Upgrade_Die` · R-19

**Text.** Upgrade +2 steps — skip missing sizes; use gained die now (4 copies, 1 VP each)

**Human use.** Cultivation: the best die two sizes up, used now, plus the lasting-upgrade credit (`upgrade.per_later_round`). A D10 showing 2 is worth it; a D4 showing 4 is not. Battle: the existing Strike projection.

**Tests.** `HumanBaselineCultivationStrategyTest`.

**Status.** Done.

### Wisp's Last Word · `Wisps_Last_Word` · R-19

**Text.** Immediately finish any unresolved Strike: Resolve→Doom→Cleanup (2 copies, 1 VP each)

**Human use.** Battle only: the Strike VP banked now at `vp`, through the existing resolve evaluator and its policy gate, against its 1 VP.

**Tests.** `BattleImmediateStrikeResolveEndToEndAlignmentTest`, `WispLastWordEffectTest` (unchanged).

**Status.** Done.

## Round cards

A Round effect is a Main Action, scored like a Plant: the Draw origin plus its measured gain, so it competes directly with Draw and the Plants. Agreed 17 Dec (R-19b):

- **Water** (Water, Bath): `water` (7 pips) at any count held. It beats a D12 Draw but not a D20.
- **Mulch:** the stored die's average roll + `mulch.battle_premium` − the face given up now, less `buy.new_cost_reached` if removing it loses a Buy cost. The best Hand die is stored. A D8 showing 1 (+6.5) beats a D6 Draw; a D6 showing 5 (+1.5) does not.
- **Compost:** the lasting upgrade (`upgrade.*`, R-12); a Buy cost the upgrade loses counts once, at `buy.new_cost_reached`.
- **Sunlight** (Cultivation): the `sunlight.*` token worth (R-12). Sunsoak in Battle: the better of spending it now on the best other Ready Plant and keeping it at the token worth.
- **A die gained for good** (Surge, Swell, Bubble's upgrade, Endure's spared die): average roll × `die.gained_per_cultivation_round` (0.25: drawn about once every 4 Cultivation rounds) × Cultivation rounds left. Nothing in the last Battle.
- **Barkskin:** each Wound it spares (open Strikes lost by 5–9), costed like Parting Thorn: `deny.share` × the best Ready Plant's effect above the origin, or a Snip (`wound.snip_battle` + its VP) once every Plant is Spent.
- **Burrow:** the better of a Worm flip now and two Worms held (`worm.held` each).
- **Bloom:** 1 VP at `vp`.
- **Swish:** not measured. The Battle view shows whether Swish is on, not how many paid Supports the limit of 2 per Strike blocks, so it scores the origin. A known gap.
- **Removed:** the Sunlight and Mulch random willingness gates and their policy knobs; Root Well's +15-per-missing-Water influence (Water is already worth `water`).

### Barkskin / Swish · `Battle_Barkskin_Swish` · R-19b

**Text.** Barkskin: You suffer a Wound from a Strike only if you lose by 10+ — Swish: For the rest of this Round, ignore the limit of 2 Support Actions per Strike (Battle, 1 copy)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Barkskin when an open Strike is lost by 5–9 (each spared Wound); Swish is unmeasured (origin).
- Target: none.
- Avoid: Barkskin with no Strike in the Wound band.

**Tests.** `DesignerScenarioTest.RoundCards` (Barkskin sparing a Snip beats 1 VP; worth nothing with no Strike lost by 5–9).

**Status.** Done.

### Bubble / Burrow · `Battle_Bubble_Burrow` · R-19b

**Text.** Bubble: Upgrade any 1 Die in your Dice Discard Bin. Keep the new die there. — Burrow: Gain 2 Worms (Battle, 1 copy)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Bubble at the lasting difference between the Discard die and its upgrade; Burrow at the better of a Worm flip now and two held Worms.
- Target: the Discard die whose upgrade gains most.
- Avoid: Bubble in the last Battle (no Cultivation round left).

**Tests.** `R19bRoundCardsCardPlayTest` (Bubble); `C04RecoveryOpportunityMatrixTest`, `C04RoundScaleMixedSelectionTest` (Burrow).

**Status.** Done.

### Surge / Bath · `Battle_Surge_Bath` · R-19b

**Text.** Surge: Gain up to a D12. Place in Discard. — Bath: Gain Water token (Battle, 1 copy)

**v38 notes.** Reuse: `now-surge-discard`.

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Surge at a lasting die up to D12 (the biggest the Graft Bed has); Bath at `water`. Early, Surge's D12 (6.5 × 0.25 × 4 = 6.5) is close to Bath's 7; later Bath wins.
- Target: the biggest available die.
- Avoid: Surge in the last Battle.

**Tests.** `BoundedRoundEffectPriorityTest`, `R19bRoundCardsCardPlayTest` (Water in Battle).

**Status.** Done.

### Surge / Sunsoak · `Battle_Surge_Sunsoak` · R-19b

**Text.** Surge: Gain up to a D12. Place in Discard. — Sunsoak: Gain Sunlight token (Battle, 1 copy)

**v38 notes.** Reuse: `now-surge-discard`.

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Surge as above; Sunsoak at the better of spending it now and keeping it.
- Target: the biggest available die.
- Avoid: Surge in the last Battle.

**Tests.** `R19bRoundCardsCardPlayTest` (Sunsoak now against kept), `BoundedRoundEffectPriorityTest`.

**Status.** Done.

### Swell / Bloom · `Battle_Swell_Bloom` · R-19b

**Text.** Swell: Gain up to a D10. Place in Discard. — Bloom: Gain 1 VP (Battle, 1 copy)

**v38 notes.** Stale: `now-swell-in-open-row` (v39 Swell goes to the Discard).

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Swell's D10 in the first Battle (5.5 pips beats Bloom's 5); Bloom in the second (Swell 2.75) and the last.
- Target: the biggest die up to D10.
- Avoid: none.

**Tests.** `DesignerScenarioTest.RoundCards` (Swell beats 1 VP in the first Battle; 1 VP wins in the second).

**Status.** Done.

### Swell / Endure · `Battle_Swell_Endure` · R-19b

**Text.** Swell: Gain up to a D10. Place in Discard. — Endure: This round, if Doom would trash your die, spare it. Do not select a replacement. (Battle, 1 copy)

**v38 notes.** Stale: `now-swell-in-open-row` (v39 Swell goes to the Discard).

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Swell as above; Endure at the lasting worth of your own dice Doom would trash (a row's lowest die in an open Strike).
- Target: none.
- Avoid: Endure with none of your dice lowest in a row.

**Tests.** `R19bRoundCardsCardPlayTest` (Endure).

**Status.** Done.

### Compost / Mulch · `Resource_Compost_Mulch` · R-19b

**Text.** Compost: Upgrade a die from your hand. — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: the higher of Compost's lasting upgrade and Mulch's stored average + premium − face.
- Target: Mulch stores the Hand die with the biggest gain; Compost upgrades by the R-12 rule.
- Avoid: Mulching a die whose face beats its average plus the premium.

**Tests.** `DesignerScenarioTest.RoundCards` (Mulch a D8 showing 1; not a D6 showing 5); `MulchCompostDecisionQualityTest`, `CultivationMainPriorityTest`.

**Status.** Done.

### Sunlight / Compost · `Resource_Sunlight_Compost` · R-19b

**Text.** Sunlight: Gain Sunlight token — Compost: Upgrade a die from your hand (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: the higher of the Sunlight token worth and Compost's lasting upgrade.
- Target: Compost by the R-12 rule.
- Avoid: none.

**Tests.** `SunlightTokenPriority` and Compost tests (unchanged).

**Status.** Done.

### Sunlight / Mulch · `Resource_Sunlight_Mulch` · R-19b

**Text.** Sunlight: Gain Sunlight token — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: the higher of the Sunlight token worth and Mulch.
- Target: as Compost / Mulch.
- Avoid: as Compost / Mulch.

**Tests.** `HumanBaselineCultivationStrategyTest` (Mulch measured, no willingness roll).

**Status.** Done.

### Sunlight / Water · `Resource_Sunlight_Water` · R-19b

**Text.** Sunlight: Gain Sunlight token — Water: Gain Water token (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: usually Water (7 pips); Sunlight only when its token worth is higher.
- Target: none.
- Avoid: none.

**Tests.** `HumanBaselineCultivationStrategyTest` (paired Water and Sunlight personality adjustments).

**Status.** Done.

### Water / Compost · `Resource_Water_Compost` · R-19b

**Text.** Water: Gain Water token — Compost: Upgrade a die from your hand (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: the higher of Water and Compost's lasting upgrade.
- Target: Compost by the R-12 rule.
- Avoid: none.

**Tests.** `DesignerScenarioTest.RoundCards` (Water beats a D12 Draw).

**Status.** Done.

### Water / Mulch · `Resource_Water_Mulch` · R-19b

**Text.** Water: Gain Water token — Mulch: Mulch a die from your hand (Cultivation, 2 copies)

**Human use.** *Agreed 17 Dec (R-19b), on the one value scale.*
- Choose: Water unless the Mulch gain is above 7 pips (a big die showing low).
- Target: as Compost / Mulch.
- Avoid: as Compost / Mulch.

**Tests.** `DesignerScenarioTest.RoundCards`.

**Status.** Done.

## Spending a Ready Plant with no effect (R-19b)

The designer allows activating a Ready Plant only to spend it (16 Dec). The engine offers it only to players that opt in (`DecisionDirector.considersNoEffectActivations`). The Human Baseline opts in from R-19b; the learned policies do not.

**Designer note (R-08).** A common reason to activate a Plant, with or without a useful effect, is that it is then spent before a full Plant refresh going into Battle.

**Human use.** *Agreed 17 Dec (R-19b).*
- Cultivation: only as the last Ready Plant, when spending it Refreshes Spent Plants. It is worth the Refresh credit: `refresh.last_ready` + `hold_for_battle.max` per Plant brought back, capped at `refresh.restored_max` (3 + 5 = 8 pips with two Spent). No hold cost, since the Refresh readies it again. With Battle next and two Spent Plants it beats a D6 Draw.
- Not the last Ready Plant: below Done, never chosen.
- Battle: never chosen.
- The same Refresh credit now applies to a last Ready Plant whose effect gains nothing. Before, such an activation got no Refresh credit.

**Finding.** The Refresh credit measured restored Plants by their hand-set bases, which R-12 to R-19 moved to the origin, so it had fallen to about 3.5 pips. It now counts each restored Plant at `hold_for_battle.max`, for the last Ready Plant only; the two-Ready credit is unchanged.

**Tests.** `DesignerScenarioTest.RoundCards` (last Ready Plant beats a D6 Draw; not the last, below a Draw and Done); `CardPlayTableTest` (offered as a no-effect activation, not chosen in Battle); `V39FlowersTest` (engine spends it in Build and Battle).

**Status.** Done.
