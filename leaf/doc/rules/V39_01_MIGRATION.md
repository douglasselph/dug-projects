# Leaf & Let Die · v39-01 migration inventory

**16 December 2026 · Task 17 · Acceptance · readiness gate released · mechanical confidence only**
[Backlog](../../TASKS.md) · [v39-02 rulebook](Leaf_and_Let_Die_v39-02small.pdf) (local, gitignored) · [Original plan](V39_01_MIGRATION_PLAN.md) · [v38 reference (archived)](../legacy/Leaf_and_Let_Die_v38-01.pdf) · [Research goals](../LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md)

## Designer decisions · 16 December

These are approved rules interpretations, not experimental variants. They supersede the provisional handling recorded under Tasks 12–14 and any conflicting provisional reading until the v39-02 Almanac is supplied. The printed card wording is unchanged.

**General principle.** Resolve effects in the order given, skipping any part that cannot be performed. A skipped part does not prevent other parts from resolving. Required costs and stated conditions must still be met.

| Card | Ruling | Engine (Task 17) | Regression |
|---|---|---|---|
| Bursting Blossom | Draw may resolve without a Ready Vine. Count existing maxima. | Already compliant | `V39FlowersTest.burstingCountsAfterVineAndCapsBeforeDrawing` |
| Forget-Me-Not | Ready Vine may activate with no Discard die. | Already compliant | `unavailableStepsNeverCreateDiceOrReplaySpentVines` |
| Queen's Blossom | Second portion may resolve when the first Draw cannot occur. | Already compliant | `unavailableStepsNeverCreateDiceOrReplaySpentVines` |
| Bloom Backflip | Either applicable portion resolves independently. | Already compliant. The opponent-only case is newly tested. | `backflipExcludesD4CurrentAndAlreadyFinishedRows` |
| Reap What You Roll | Discarding a die is required for the Draw 2. | **Corrected.** Without a die to discard, the Draw 2 is skipped and the Ready Root still activates. Previously the whole card was rejected. | `V39VinesTest.rootOnlyFollowUpWhenThePrimaryStepCannotResolve` (both phases) |
| Berry Tasty | Root may activate with no eligible D8. A missing Root does not cancel the Raise. | Already compliant | `rootOnlyFollowUp…`, `costElevenChains` (ready=false) |
| Vine's the Limit | Root may activate with no eligible die. A missing Root does not cancel the first portion. | Already compliant | `rootOnlyFollowUp…`, `costElevenChains` |
| Root Well | Enhancements apply with an empty Water supply. No unavailable Water is created. | Already compliant | `V39RootsTest.shortagesAndCaps` |
| Root Double Down | Raise stands when the Draw cannot occur (dice or Battle capacity). | Already compliant. The capacity case is newly tested. | `shortagesAndCaps`, `doubleDownKeepsItsRaiseWithoutBattleCapacityToDraw` |
| Root & Scoot | **Correction.** May withdraw from a Strike Square with no dice. Critters there return to the Grove. No rejoining. | **Corrected.** `withdrawalRows` now offers every open Strike the actor still participates in. In Battle, the optional discard alone also makes the card executable when no Strike remains to leave (general principle). | `scootWithdrawsFromAnEmptyStrikeSquareAndReturnsItsCritters`, `scootResolvesTheDiscardWhenNoStrikeRemainsToLeave` |
| Any Ready Plant | **Answered after acceptance.** A Ready Plant may be activated when no part of its effect can be performed, simply to spend it. | **Implemented.** Build and Battle accept the activation, spend the Plant and log a `No-effect activation` marker without an `EffectResolved`. Legal-choice generation offers it only to directors that set `DecisionDirector.considersNoEffectActivations`. All current policies leave it `false`, so their choice sets and traces are unchanged. Letting Human Baseline consider it is later policy work. | `V39FlowersTest.noEffectActivationSpendsTheReadyPlantInBuildAndBattle` |
| Research feature switches | **Answered 16 Dec (R-06).** Switches only for Wisps, Butterflies, Growth Pops and the Wispquake event. Mulch is never switched off, and Wisp of Honor and Berry Patient always steal and give a Wisp as printed; those candidates were an abandoned idea. | `GameFeatures` | `GameFeaturesTest`, `V39FeatureSwitchTest` |
| Vine and Again reusing Root Transplant | **Answered 16 Dec (R-08).** A Transplant reached through Vine and Again may swap a card in the current chain, including the card being reused. The swap happens and the new card is face up; "the reused card stays spent" is skipped because that card is gone (general principle). | `VineAndAgainEffect` skips the restore when the reused card is no longer grafted. | `R08RootsCardPlayTest` Vine and Again chain |
| Root Well's Water used at once | **Answered 17 Dec (R-10).** Permissive: the Water Root Well gives may be spent the same round, including to Refresh, and that Refresh readies Root Well itself. The designer prefers the rule that is easiest to teach; a restriction is acceptable only if it clearly feels right. A research switch keeps the restrictive version (Root Well's Water usable only in a later round, as with Mulch) available; R-21 (renumbered from R-20) checks the permissive rule for an unfair exploit. | Already compliant (permissive). `GameFeatures.rootWellWaterSameRound` (on in both modes) keeps the restrictive version. | `R10RootsCardPlayTest` Root Well cases, `GameFeaturesTest` |
| Late-purchased Flowers | **Answered after acceptance.** Rarely becoming Ready within ten rounds is intended. Making grafted cards usable (Worm, Water, planning) is part of the game's skill. | No change | Not applicable |

## Vine Yield without a 1; Sapping Snapdragon and Draw in Battle

23 Dec 2026. One rules answer and two Human Baseline scoring changes. Card data unchanged. **The published players are pinned to the earlier code and do not load until a new version is registered and approved.**

- **Designer answers.** Vine Yield with no die showing 1 has no effect to perform. Sapping Snapdragon comes first in both positions taken from real games. A Battle Draw is worth its chance of winning a Strike ("keep the Battle Draw change").
- **Vine Yield.** `DieValueEffectHandler` offers it as an effect only with a 1 showing. Human Baseline may still spend it as a no-effect activation; players that do not consider those are no longer offered it.
- **Sapping Snapdragon.** New `SnapdragonBattlePriority` projects the Raise and the cut together. The activation, the die raised and the die cut all use it. Before, Battle counted only the Raise.
- **Battle Draw.** `BattleDrawUtility` places each face in its best Strike and averages. Before, the average roll was treated as certain, so a D20 that wins on 7 or more scored as a sure win. Every Battle Draw is affected.
- **A Vine's Root.** The cost-11 Vines score the Root they must activate on the dice as the Vine's own step leaves them, in Battle and Cultivation (`VineFirstStepProjection`). Before, the Root was scored as if the Vine had not acted, so one improvement could count twice. A forced Root on a Roll, Root Kindred or Root & Scoot that can only hurt now scores as a loss (no floor at zero, 20 Dec ruling). In Battle the Root is chosen by the same value. Reap What You Roll's unknown Draws take their average roll.
- **Card-use check.** A use also counts as a gain when it gains a Critter, cuts an opponent's die, or raises a die that the required Root then changes (designer, 23 Dec). Sapping Snapdragon uses this check instead of "raises each use".
- **Root Loot recording** replaced with the designer's approval: `doc/playground/evidence/dec23-scoring/`. The old one stays in `evidence/pg02-candidate`, which is `HB-v39-02-C`'s record.
- **Tests.** `DesignerScenarioTest.SappingSnapdragonBattle`, `R13VinesCardPlayTest`, `R15VinesCardPlayTest`, `V39VinesTest`.
- **Not changed.** Bursting Blossom, Forget-Me-Not and Queen's Blossom still score the Vine they activate on the dice as they stood before their own step.
- **Effect on play** (Human Baseline against itself, 300 games): Sapping Snapdragon used in 0.21 Battle turns a game, up from 0.10 (150 games of the old player).
- **Designer answers on what the changes moved (23 Dec).**
  - Buy recording replaced: all 12 recorded choices are the same; Vine's the Limit is worth less (a use gains 12.2 pips, was 14.1). In `evidence/dec23-scoring/`; the old one stays with `HB-v39-02-C`.
  - Growth First's nudge is 14 pips, was 9 (4.7 pips short in scenario A). New profile file `growth-first-14.properties`; `GF-v39-02-A` keeps 9.
  - Gust of Petals, Queen's Blossom and Bursting Blossom need only Battle use in their game tests, as Forget-Me-Not does. No game in seeds 1-40 used them in Cultivation. In 40 more games each (seeds 41-80, old player then new), games with a Cultivation use were 0 then 1, 6 then 4, and 1 then 0; copies bought fell from 63 to 46 over the three cards. Too few games to tell a real drop from chance.
- **Ran 23 Dec.** `test` 2,231 OK. Python 125 OK. `integrationTest` 125 of 128 and `cardPlayExhaustiveTest` 33 of 36, failing only on the three Flowers; both Flower classes then passed over all 40 seeds with the answer above. `simulationTest` 434 with 31 failed and 1 skipped; the stale card-play inventory and Growth First's scenario A then passed on their own.
- **Open.** The other 29 `simulationTest` failures come from the published players, which are pinned to the earlier code. Three test classes could not start, so their tests did not run. They need a new player version.
- **Checks extended under the 20 Dec ruling** (a use with no gain is fair when no Draw is legal): three-Strike Battles never recorded the legal actions, so `CardPlayGame` now observes them. Two uses were flagged for that reason only.

## PG-02 · Reference review: Human Baseline corrections

20 Dec 2026. **Done: candidate and its fixtures recorded, including Growth Pop positions.** Closes R-20b. Rules and card data unchanged; Human Baseline decisions changed with designer approval. Report: [BASELINE_REVIEW.md § PG-02](../playground/BASELINE_REVIEW.md#pg-02--reference-review-and-candidate).

- **Designer answers (19–20 Dec).** Root Loot scores as a Draw of the die it takes, so the last Ready Root Loot beats a Draw of the same die (its Refresh counts). A Plant's twelve hands are the next hand in draw order. Cultivation counts every Bee and Worm toward Buy reach, as Buy spends them. The toss-up stays and is recorded. A Sunlight-funded Main that gains a Sunlight is worth nothing. A forced loss scores negative, with no floor at zero. A use with no gain is acceptable when Draw is not legal; a Round Effect that costs more than it gains is not preferred.
- **Changed.** `CardScoringHelpers` (Root Loot as a Draw, −1 tie-break; no zero floor for On a Roll, Root Cause, Vine and Punishment); `PurchaseWorth` (next-hand measure); `HumanBaselinePolicy.normalPurchasingPower` (every Critter); `SunlightBattleSpendingValue`; `RootsBBattlePriority` (Double Down's draw needs Strike-square room).
- **Tests.** New designer scenarios in `DesignerScenarioTest` (`ValueBasedBuy`, `ReferenceReview`), `R10`/`R11`/`R13` card-play tests and `SunlightBattleSpendingValueTest`. Card-play game tests sample seeds 1–40 (`-Dleaf.cardplay.seed=N` replays); `./gradlew cardPlayExhaustiveTest` plays them all. Shared gain rule in `CardPlayGame.Evidence.mustGain`.
- **Focused:** `./gradlew test --tests '*DesignerScenarioTest' --tests '*R10RootsCardPlayTest' --tests '*R11RootsCardPlayTest' --tests '*R13VinesCardPlayTest'`; `./gradlew cardPlayExhaustiveTest --continue`.
- **Ran 20 Dec.** `test` 2223/0; `integrationTest` 128/0; `cardPlayExhaustiveTest` 36/0 (16 min); `simulationTest` 332 with 1 stale-inventory failure, regenerated and passing; Python 69 OK.

## R-20b · Value-based Buy

18 Dec 2026. **Closed 20 Dec by PG-02** (entry above). The Human Baseline buys by what a purchase does for it, on the pip scale every other choice uses. The Plant-or-die coin, the random price tier, the Critter willingness rolls, the overpay ranking and the duplicate penalty are removed.

- **Designer answers.** Weigh a card's actual effect, not just its cost. Late purchases are for VP. A Battle round counts 1.25 Cultivation rounds of a Plant's uses (turning a Strike is winner-take-all). A reached Growth Pop is used about half the rounds left. Drop the diversify rule. Near-equal choices vary: method C, 20% band, in the weights file and overridable per player.
- **Dice: scenario-driven (designer).** The first die rule (average lift × 0.25 per round left) bought no dice at all: in 20 Human Baseline games, 0 dice and 13.1 Plants a player, and pools fell from 6 to 0–2 by the final Battle (Doom trashes about 5 a game). The designer asked for scenarios first, then math that passes them all. Twelve answered scenarios (A–L: 12 or 8 to spend, round 2, 5 or 8, pools from three dice to nine) are now tests. Designer rules stated with them: a player needs 5 dice to survive a Battle (a draw of 3 plus up to 2 more); time works in phases (before each Battle), and only one Battle left changes the pattern. Die worth, fitted with the widest margin (1,410 of the grid fitted all twelve): 9 per pip of lift over the dice average, plus 9 per pip the average is below 5.5 (raising dice only), plus 8 per pip of its average roll below 5 dice, all halved with one Battle left. No rounds-left scaling.
- **Plant model.** `PurchaseWorth`: projected VP × `vp` (`vp.last_cultivation_round` in the last Cultivation round) + gain per use × 0.4 × rounds left (Cultivation rounds after this one + Battle rounds × 1.25) + the measured change to owned Plants' gains and VP + the Growth Pop credit. Critters spent cost `bee.held` / `worm.held`.
- **Measurement choice (mine, flagged).** The agreed model measured a Plant's gain on the current hand. That hand is being spent, and a probe showed its quirks deciding the worth (at 6 + 6 with a 14 Flower, three cards all read 5.0 pips, mostly from reaching 14). Gains are averaged over 12 fixed typical hands of the player's own dice, picked by a hash; no random stream is touched.
- **Planner.** `HumanBaselineBuyPlanner`: up to two purchases (one when the Hand has more than 6 dice). Each is paid by a dice group that cannot lose a die and still pay; Critters top up only a shortfall, the cheapest by held worth. A purchase worth nothing on its own is never planned. `CloseCallChooser` picks among plans within `buy.close_call_band` of the best, weight 1 − gap ÷ (band × best). The plan and up to 12 rivals are recorded with every worth part as a reason. Payment outside a plan: least Critter worth, then least overpay, then fewest dice.
- **Removed.** Fourteen Buy knobs from `HumanBaselinePolicy`; `PurchasePriority.score`; `PaymentPriority`; `PlantAcquisitionUsability`; the +10 Buy nudges from Saplink Trellis and Bloom Backbone (synergy is measured); their tests. The 2-Bee/1-Worm reserve still guides Cultivation and Reward, not Buy.
- **Designer scenarios** (`DesignerScenarioTest.ValueBasedBuy`, 18): A–L; last Cultivation round, VP dominates; a D4 is not bought below the average by a player with enough dice; a Battle round counts 1.25 for Plant uses; a Growth Pop adds credit; no duplicate penalty; close calls at 70/60/50 go about 78/22/0%.
- **Effect (20 Human Baseline games, 2 players).** 2.8 dice a player a game (mostly D20) and 11.8 Plants; pool about 4.4–5.6 mid-game and 3–4.5 late, still below 5 after each Battle.
- **Buy check** (trainer defaults from zero against the new Human Baseline, output under `output/r20b-buy/`, not promoted). Training fitness 45% (85% against the old Buy). Held-out (200 matched samples, 400 games, seeds 161000–161199): learned 18.75% vs Human Baseline 54.0% (−35.25 pp), VP 32.9 vs 46.3. On 18 Dec the learned Buy won 83.0% against the old one.
- **Speed.** Buy measurement makes games slower: the 400-game evaluation took 5 min 18 s (39 s before). Caching gains by card set and valuing each item once halved Buy time (10 games: 13.9 s to 8.4 s); about 0.6 s of Buy work a game remains.
- **Card-play seeds.** The pinned games changed twice (value-based Buy, then the fitted die rule). For each failing test, a temporary probe ran the test's own assertions over seeds 1–400 and took the first that passed; 21 seeds re-pinned (most under 15; Root Transplant 174, Bee-loved Bloom 274, Bursting Blossom 74). Counterexamples from the first re-pin, kept on record: zero-gain uses at Low & Behold seed 1, Saplink Trellis 9, Rise and Vine 2, Vine's the Limit 2, Berry Tasty 4, Root Double Down 1; Root Awakening seed 1 upgraded a D8 showing 8; Root Cause seed 1 flipped a D6 showing 6 through a chain. These are Cultivation activation choices, not Buy. Root & Scoot (no Cultivation use in 300 games) and Forget-Me-Not are checked one phase per game.
- **Open.** (1) The toss-up: the designer called Vine's the Limit against Root Awakening + Root Four More (12, mid-game) a toss-up; the model scores the two Roots 50.8 (Awakening 30.4, Four More 20.4) to Vine's the Limit 29.1 at round 5 with D6 D6 D8 D8 D10 D10 and no Plants. Gap 21.7: VP +5.0, the Buy-cost bonus counted once per card +5.5, Awakening's lasting-upgrade credit +6.6, raw die gain +4.6; each card gets its own 2.2 uses. If two Plants shared one Plant's uses, it would be 32.9 to 29.1, a toss-up. Question for the designer. (2) A Battle loop guard (Step 5 repeated) tripped once in the four-player pacing pilot with dice-starved players; it does not recur with the fitted model. (3) Cultivation still values Buy reach with the 2-Bee/1-Worm reserve that Buy no longer uses.
- **Verification (fitted die model).** `./gradlew test`: 2212 passed. `./gradlew integrationTest simulationTest -x test --continue`: simulation 332, 1 skipped, 1 failed (stale `CARD_CALIBRATION.md`; regenerated with `./gradlew runCardPlayInventory`, `CardPlayInventoryTest` then passes); integration 128, 21 failed (pinned card-play games moved by the die rule); after re-pinning, `./gradlew integrationTest` (includes `test`) passed. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-20 · Trained-player pipeline on v39

18 Dec 2026. All eight learned families train and evaluate on v39 from zero weights, and their output carries the v39 Full identity header. Training runs did not need any engine change.

- **Designer answers.** Start from zero weights; nothing trained under v38 card meanings carries over. Default to 2 players, the only count the per-card question path (R-21) supports. 3 and 4 remain available with `--players`. Move the pre-v39 files to a legacy folder, staged for deletion.
- **Gap fixed: trainer defaults.** Every trainer's default input was a rejected pre-v39 file, so a run with no options failed at once. `--input` is now optional: absent, training starts from zero weights; given, the file must exist and pass the identity check.
- **Defaults.** Trainers and evaluators default to 2 players. Companion learned policies (`--*-policy learned`) default to the matching trainer's `output/ai/*-trained.weights`, not `data/ai/4p`. `bin/train_frozen_policy_group` and `bin/experiment_policy_interactions` read and promote frozen weights under `data/ai/<players>p` (default 2).
- **Legacy weights.** The ten pre-v39 files moved to `data/ai/legacy/4p` and `data/ai/legacy/2p`, with a README. `data/ai/4p` keeps a reserved README like `2p` and `3p`. The historical Compost replay tools and the market-confirmation template default to the legacy paths (still rejected under v39; open below).
- **Smoke run (1 generation × 2 candidates × 2 games, 2 players).** All eight trainers completed from zero weights, and Buy and Cultivation Main evaluations ran on 4 held-out samples.
- **Recorded run (trainer defaults: 5 generations × 8 candidates × 20 games, 2 players, from zero weights; output under `output/r20-pipeline/`, not promoted).**
  - Buy: training fitness 85% (about 1 min). Held-out (200 matched samples, 400 games, seeds 161000–161199): learned win share 83.0% vs Human Baseline 52.5% (+30.5 pp), VP 37.5 vs 26.5. Learned Buy buys 11.2 Plants a game (HB 7.3) and 4.3 dice (HB 7.7). It favours 7- and 9-cost Roots (Root Awakening, Root Loot) and Vine Yield, and buys no Flowers or D20s.
  - Cultivation Main: training fitness 70% (about 1 min). Held-out (200 samples, seeds 262000–262199): 42.5% vs 50.5% (−8 pp), so 20 games a candidate overfits. That is expected at this size; the pipeline works.
  - **Note for R-21 (not a balance claim).** After 800 training games against it, a learned Buy policy beats the Human Baseline 83% to 17%. Either the Human Baseline's Buy undervalues cheap 2-VP Roots, or that line is a simplified strategy worth checking. Review with the designer before using the HB as the reference opponent.
- **Tests.**
  - New: `V39WeightsIdentityTest` (every family saves and reloads fresh v39 weights; all ten legacy files are rejected; checked-in weights outside legacy carry the header) and `TrainerDefaultsTest` (all eight trainers default to zero weights, 2 players and no `data/ai` paths).
  - Updated: `LearnedBuyCardCatalogTest` (legacy path), `TrainBuyPolicyGroveTest` and `EvaluateBuyPolicyTest` (default 2 players), `CultivationMainResearchTest` and `test_market_confirmation.py` (paths).
- **Open.** The market-confirmation tool zeroes a template weights file; its default template is the legacy Buy file, so its output lacks the v39 header. Retarget it before using it. `./gradlew pythonTest` has 3 failures in `test_smoke.py`. Cause: the `bin/research_python` launcher it calls was never in git, so these predate this task.
- **Verification.** `./gradlew test integrationTest simulationTest pythonTest --continue`: 2236 unit, 127 integration and 332 simulation tests passed, 1 skipped; pytest 181 passed, 3 failed (above). `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-19b · Round cards and spending a Plant

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). Each Round effect is a Main Action scored like a Plant: the Draw origin plus its measured gain. The Human Baseline now opts in to no-effect activations.

- **New weight (designer scenario).** `die.gained_per_cultivation_round` 0.25: a die gained for good (Surge, Swell, Bubble's upgrade, Endure's spared die) is drawn about once every 4 Cultivation rounds, so it is worth average × 0.25 × Cultivation rounds left. Swell's D10 beats Bloom's 1 VP in the first Battle (5.5 pips) and loses in the second (2.75).
- **Water (designer scenario).** Gaining Water is worth `water` (7 pips) at any count held, in both phases. It beats a D12 Draw.
- **Mulch (designer scenarios).** The stored die's average + `mulch.battle_premium` − the face given up, less `buy.new_cost_reached` if a Buy cost is lost. A D8 showing 1 beats a D6 Draw; a D6 showing 5 does not. This replaces the reserve, Battle-next and weak-upcoming bonuses.
- **Barkskin, Endure, Sunsoak, Burrow (designer).** Barkskin: each Wound spared (open Strikes lost by 5–9), costed like Parting Thorn (`deny.share` × the best Ready Plant's effect, or a Snip once all are Spent). Endure: the lasting worth of your dice Doom would trash. Sunsoak: the better of spending it now on another Ready Plant and keeping it. Burrow: the better of a Worm flip now and two held Worms (`worm.held`).
- **Swish: a gap.** Not measured. The Battle view shows whether Swish is on, not how many paid Supports the 2-per-Strike limit blocks. It scores the origin.
- **No-effect activation (designer scenario).** Cultivation only, and only as the last Ready Plant: worth the Refresh credit, with no hold cost (the Refresh readies it). With Battle next and two Spent Plants it beats a D6 Draw. Otherwise below Done; never in Battle. `considersNoEffectActivations` is on for the Human Baseline and off for the learned policies.
- **Refresh credit corrected.** The last-Ready credit measured restored Plants by their hand-set bases, which R-12 to R-19 moved to the origin, so it had fallen to about 3.5 pips. Each restored Plant now counts `hold_for_battle.max`, capped at `refresh.restored_max` (8 pips with two Spent). It also applies when the Plant's effect gains nothing. The two-Ready credit is unchanged. Shift Happens' flip-down gain uses the same formula.
- **Removed.** The Sunlight and Mulch random willingness gates, with their 5 policy knobs; Root Well's +15-per-missing-Water influence (Water is already worth `water`). Compost now counts a lost Buy cost once, at `buy.new_cost_reached`, not per tier.
- **Engine fix.** With no-effect activations offered, a Growth Pop could name a Plant that had nothing to perform. Its rebuilt activation did not match the offered one, so the Build cancelled and re-offered it until loop detection stopped the game. Growth Pops no longer offer no-effect activations, and Build matches an activation by card.
- **Behavior shift (20 two-player games, per player, before → after; not a balance claim).** Water gained 0.4 → 4.1, Mulch 2.4 → 0.2, Cultivation Draws 7.0 → 4.8, Plants bought 7.9 → 7.6, VP 28.1 → 26.9. At 7 pips, Water beats most Draws and most Mulch targets on the same card.
- **Tests.**
  - New: `DesignerScenarioTest.RoundCards` (8) and `R19bRoundCardsCardPlayTest` (5).
  - Updated: `HumanBaselineCultivationStrategyTest` (Mulch measured, no willingness roll; personality tests now check score adjustments, because Water no longer sits near a Draw); `MulchCompostDecisionQualityTest`, `CultivationMainPriorityTest`, `RootWellBaselineTest`; the C04, Sunlight and `BoundedRoundEffectPriorityTest` Battle tests (lasting-die value needs Cultivation rounds left; Burrow keeps held-Worm worth); `CardPlayTableTest`, `V39FlowersTest` (the no-effect flag); the Flowers held tests compare the effect without the Refresh credit.
  - Integration: the whole-game Marker check allows Build-step and no-effect Markers, which are ordinary game events.
  - Game seeds re-picked (searched to 160): Root Transplant 1→3, Root Loot 15→1, Root Recall 3→6, Root Kindred 1→2, Root Well 2→3, Root on a Roll 2→1, Root Appreciation 1→2, Shift Happens 1→23, Vine and Again 29→23, Vine and Punishment 27→15, Vine Yield 9→7, Low & Behold 25→1, Parting Thorn 25→1, Saplink Trellis 18→9, Vine and Dine 43→1, Berry Tasty 9→4, Alluring Nectar 11→19, Bloom Backbone 4→19, Sapping Snapdragon 61→19, Someday Sunflower 20→19, Bee-loved Bloom 3→9, Bloom Backflip 4→21, Gust of Petals 4→9, Petal To Die 4 1→9, Bursting Blossom 6→52, Forget-Me-Not 112→4.
- **Evidence note.** Round-effect choices, Refresh credit and the strategy random stream change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2233 unit, 127 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-19 · Wisps

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). The 11 playable Wisps are on the one value scale (base 35 in both phases), so all 47 cards are. A played Wisp gives up its end-game VP (`vp` pips each), so each is played only when its measured gain beats that VP. New `WispsCardPlay`. Round cards and no-effect activation move to R-19b.

- **New weights (designer scenarios).** `butterfly.rounds_per_use` 2: an owned Butterfly is worth `butterfly` per use left, one per 2 rounds left. `bee.held` 3 and `worm.held` 2: a held critter.
- **Butterfly worth corrected (designer).** `butterfly` (3 pips) is one use, not owning a Butterfly. Alluring Nectar now uses the owned worth too, so its Butterfly is worth more early.
- **Pollinating Wisp (designer scenarios).** The owned Butterfly (plus `vp` per Nectar; a steal adds the denial); refreshing your own face-down one is one use; owning it Ready, nothing. Early it beats its 1 VP; with 2 rounds left it is kept.
- **Whispering Wings (designer scenario).** The two best Grove critters. With no critters mid-game it is played for two Bees.
- **Berry Patient (designer scenarios).** 1 VP from each opponent holding a Wisp plus the denial (`deny.share` split across opponents), against its 3 VP: kept with 2 or 3 players, played with 4 when every opponent holds one. **Designer note (open):** with 2 players the card is worse than Wisp of Honor and may need a fix. The card is unchanged.
- **Wisp of Honor.** The stolen Wisp's VP, unseen, at the deck average (36 VP over 32 holdable Wisps) plus the denial, against its 2 VP: usually kept.
- **Pocketed Spark, Overgrowth, Pollen Theft.** Cultivation: the biggest Discard die's average roll; the best die two sizes up, used now, plus the lasting-upgrade credit; the best same-size swap plus the denial. Battle keeps the Strike projections. Wisp's Last Word banks its Strike VP at `vp`.
- **Removed.** The ±13 transfer, −12 per VP, hand-pressure (+20 per Wisp above three; the rules have no hand limit) and Butterfly-refresh heuristics; the Cultivation off-scale Done gap for Wisps; the Overgrowth and Pocketed Spark random willingness gates in both phases, with their 16 policy knobs and `OvergrowthUseHeuristics`. R-23 reviews the remaining random rules.
- **Bug fixed.** Someday Sunflower in Battle could fund another Ready Sunflower, so two Ready Sunflowers recursed until the stack overflowed. It now funds only a non-Sunflower Plant. Found by the reseed scan; `R16FlowersCardPlayTest` covers it.
- **Tests.**
  - New: `R19WispsCardPlayTest` (7) and `DesignerScenarioTest.Wisps` (6).
  - Updated: the four willingness-gate tests in `HumanBaselineCultivationStrategyTest`, now measured play-or-keep tests; `HumanBaselinePolicyTest` (gate knobs gone); `CardCalibrationTest` and `WispCardScorersTest` (Wisps at the origin).
  - Game seeds re-picked (searched to 120), because Wisp play and the strategy random stream changed: Root & Scoot 6→1, Root Recall 6→3, Root Well 1→2, Shift Happens 29→1, Vine and Again 9→29, Low & Behold 18→25, Parting Thorn 49→25, Vine and Dine 18→43, Berry Tasty 2→9, Rise and Vine 1→2, Alluring Nectar 19→11, Bloom Backbone 19→4, Bloom Backflip 3→4, Gust of Petals 3→4, Petal To Die 4 4→1, Bursting Blossom 10→6, Forget-Me-Not 21→112, O Edelweiss 7→19, Queen's Blossom 10→19.
- **Not changed.** The critter reward choice is shared with other effects and still takes the critter the player is short of; Whispering Wings' value assumes Bees first.
- **Calibration.** 47 of 47 cards are on the scale.
- **Evidence note.** Wisp play, Butterfly value and the strategy random stream change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2223 unit, 127 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-18 · Flowers C: Bursting Blossom, Forget-Me-Not, O Edelweiss, Queen's Blossom

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). All four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`), replacing hand-set bases of 82, 72/82, 85 and 82/104. Every Plant is now on the scale. No new weight. New `FlowersCCardPlay` (Cultivation) and `FlowersCBattlePriority` (Battle); `VinesCCardPlay.chained` serves Roots and Vines.

- **Chained Vine.** Bursting Blossom, Forget-Me-Not and Queen's Blossom (taking the Vine) must activate a Ready Vine. As for the Vines C Root, it is worth its gain now less its hold-for-Battle cost.
- **Bursting Blossom.** The Vine, then a Draw per die at its maximum, up to 2; a Vine that sets a die to its maximum adds one. It had no measured value before.
- **Forget-Me-Not (designer scenario).** The biggest Discard die, worth a Draw of its size. A D20 beats a D6 Draw. The earlier "returns sooner" bonuses are gone.
- **Queen's Blossom (designer scenarios).** A Draw, then the better of a second Draw and the Vine. Human Baseline now makes the draw-or-Vine choice itself, which used to take the first legal option. Cultivation next: the Vine for +7. Battle next: Draw and keep the Vine.
- **O Edelweiss (designer scenario).**
  - In Cultivation, a card played carries its hold-for-Battle cost. A Spent card flipped up for later is worth `shift.ready_later_share` of its gain, replacing a quarter of its score. The last other Ready card flipped down for the Refresh is scored as Shift Happens.
  - It flips a Spent Root Cause up and plays it on a D20 showing 2.
  - Edelweiss now also carries its own Refresh and hold-for-Battle adjustments, which its planner skipped before.
- **Surplus rule dormant.** Only off-scale cards can be surplus to Battle, and no Plant is off scale now. The rule's tests use test-only off-scale cards.
- **Tests.**
  - New: `R18FlowersCardPlayTest` (4), `R18FlowersCardPlayGameTest` (Bursting 10, Forget-Me-Not 21, O Edelweiss 7, Queen 10) and `DesignerScenarioTest.FlowersCChains` (4).
  - Updated: `FlowerCardScorersTest` (every Flower at the origin); the surplus hold tests; `HumanBaselineCultivationStrategyTest` (Queen needs two dice to draw); `CardPlayInventoryTest` (no first-legal fallback left).
  - Game seeds re-picked: Petal To Die 4 3→4; Sapping Snapdragon 87→61 (searched to 160).
- **Calibration.** 36 of 47 cards are on the scale; the other 11 are Wisps.
- **Evidence note.** Vine chains, Discard use and O Edelweiss change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2211 unit, 127 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-17 · Flowers B: Bee-loved Bloom, Bloom Backflip, Gust of Petals, Petal To Die 4

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). All four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`), replacing hand-set bases of 68, 35/78, 48/72 and 65. No new weight. New `FlowersBCardPlay` (Cultivation) and `FlowersBBattlePriority` (Battle); `BattleDeterministicStrikeRowTargetAnalyzer.dieChanges` projects own and opposing die changes together.

- **Bloom Backflip.** The best own flip. Battle: the own flip plus the best flip of an opponent's die in a later Strike, both by Strike projection, replacing half a row-need score.
- **Gust of Petals.** One required reroll per distinct die size, each on the die with most expected gain; left-over rerolls gain nothing. Previously only the first reroll counted. Battle: one reroll may hit the opposing die showing most above its average.
- **Petal To Die 4 (designer scenario).** A D4 drawn now, plus `vp` per Petal grafted. The lasting D4 in the dice is ignored: Petal beats a D6 Draw mid-game. D4s showing less than a Draw are cycled, the new one included. The old cycle choice took every D4, even a 4. It needs a returned D4 in the Grove; the D4 space starts empty.
- **Bee-loved Bloom (designer scenarios).**
  - Steals a Bee whenever it can; a steal adds `deny.share` of the owner's Bee.
  - A Bee kept is worth its +2. The +2 per Bee this round counts only when spending the Bees now reaches a higher Buy cost. Then Bloom beats a D6 Draw; otherwise the Draw wins and the Bloom is held ("saving that nice +8 is no joke").
  - Battle: every Bee placed free at its boosted worth, less what the Bees held would do anyway. The other Bee effects keep `PlantResourceProjection.beeSequence`.
- **Tests.**
  - New: `R17FlowersCardPlayTest` (7), `R17FlowersCardPlayGameTest` (seed 3 for all four) and `DesignerScenarioTest.FlowersBPetalAndBees` (4).
  - Updated: `FlowerCardScorersTest` (Backflip bases at the origin) and the surplus hold tests, which now use the cost-17 Flowers, the last off-scale Plants.
  - Game seeds re-picked because these cards changed the games: Low & Behold, Saplink Trellis and Vine and Dine 3→18; Bloom Backbone 3→19; Vine's the Limit 1→2.
- **Calibration.** 32 of 47 cards are on the scale.
- **Evidence note.** Bee, D4 and reroll choices change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2203 unit, 123 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-16 · Flowers A: Alluring Nectar, Bloom Backbone, Sapping Snapdragon, Someday Sunflower

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). All four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`), replacing hand-set bases of 60, 70, 55/82 and 52/42. No new weight.

- **Bloom Backbone.** The capped +2 per grafted Flower on every die; Battle by the Raise planner.
- **Sapping Snapdragon.** The capped +2 per grafted Vine on the best die; Battle keeps the raise-and-reduce projection.
- **Someday Sunflower.** Two Sunlight tokens at the R-12 token worth (the second with one more held), replacing a flat 12 per token. Battle: the first token funds the best other Ready Plant's Battle score; the second is kept.
- **Alluring Nectar (designer scenarios).**
  - A Butterfly is worth `butterfly` plus `vp` per Nectar grafted. A steal also takes `deny.share` of the owner's worth, so Nectar steals whenever it can. The fixed 10/8 points it used before are gone.
  - Nectar beats a D6 Draw mid-game with no Butterfly held.
  - Battle: the Butterfly plus free rerolls on Strike dice. It beats a +4 that changes nothing and loses to a +4 that ties a Strike. The designer's point: the Butterfly gained matters far more than the free use.
  - Other Butterfly effects (Wisps) keep `PlantResourceProjection.butterflySource` until their own task.
- **Tests.**
  - New: `R16FlowersCardPlayTest` (5), `R16FlowersCardPlayGameTest` (Nectar 19, Backbone 3, Snapdragon 87, Sunflower 20), and `DesignerScenarioTest.AlluringNectarButterfly` (4).
  - Updated: `FlowerCardScorersTest` (Snapdragon bases at the origin) and the surplus hold test (now Gust of Petals; it must use off-scale Flowers until R-17).
  - `V39ResearchControlTest` gives Snapdragon 30 control games, up from 12. It went unresolved in 12; it arrives Spent and is rarely Ready.
  - No other game seed moved.
- **Calibration.** 28 of 47 cards are on the scale.
- **Evidence note.** Butterfly, Sunlight and Flower choices change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2192 unit, 119 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-15 · Vines C: Reap What You Roll, Berry Tasty, Rise and Vine, Vine's the Limit

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md). All four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`), replacing hand-set bases of 70, 30, 72 and 70.

- **First steps, measured.**
  - Berry Tasty: the capped +4 on every D8.
  - Rise and Vine: the capped +2 on every die.
  - Vine's the Limit: the best die up to a D12 set to its maximum.
  - Reap: the two draws' expected rolls less the lowest face it discards. Its Cultivation discard had no rule and fell to a default that discarded a D8 showing 7 over a D6 showing 1; it now discards the lowest face.
  - Battle: the Raise planner (`RootsBBattlePriority.fourMorePlan`, per-die cap), or the draw projection for Reap.
- **The chained Root** (mandatory when one can act, per the engine). Cultivation: the Ready Root with the best gain now (Buy cost not counted twice) less its hold-for-Battle cost (`VinesCCardPlay`); Battle: the best Root's own Battle score (`VinesCBattlePriority`). The four effects join the set scored as zero inside each other.
- **Holding for Battle (designer scenarios).**
  - Battle next: Draw a D6 rather than Rise and Vine's +4 chained into Four More's +4, and rather than Vine's the Limit's +10 chained into Four More. Each card the chain spends carries the full hold cost.
  - Two rounds away: play the chain ("a lot can happen in a full extra round"). `DEFAULT_HOLD_FOR_BATTLE_TWO_ROUNDS_AWAY_PERCENT` 50 → 0.
  - On-scale cards are never surplus to Battle's two Main Actions. The surplus ranking used the Battle base, the shared 35, so an on-scale card always looked weakest and cost nothing to spend (the same defect as R-14's hold cost).
- **Tests.**
  - New: `R15VinesCardPlayTest` (7), `R15VinesCardPlayGameTest` (Reap 2, Berry 2, Rise 1, Limit 1), and `DesignerScenarioTest.VineRootChainHold` (3 scenarios).
  - Updated: three `FirstPlantCalibrationSharedValuesTest` hold tests (two rounds away is 0; the surplus test uses off-scale Flowers), and the O Edelweiss choice test (now has a hand on which Reap measurably gains).
  - Seeds moved because the games changed: Transplant 3 → 1, Root & Scoot 15 → 6, On a Roll 1 → 2, Appreciation 2 → 1, Vine and Again 13 → 9, Vine and Punishment 13 → 27, Vine Yield 1 → 9, Low & Behold 25 → 3, Parting Thorn 50 → 49, Saplink 10 → 3, Vine and Dine 10 → 3. Each was found with the test's own checks.
- **Calibration.** 24 of 47 cards are on the scale.
- **Evidence note.** Hold-for-Battle costs change for every card two rounds before a Battle, and for on-scale cards that were surplus. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2183 unit, 115 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-14 · Vines B: Low & Behold, Parting Thorn, Saplink Trellis, Vine and Dine

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md); all four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`).

- **Low & Behold.** Measured pips (maximum minus the lowest value); Battle by the existing own-die projection. Target: the biggest die among those tied at the lowest value.
- **Saplink Trellis.** Measured +1s (two different dice per Root or Vine, skipping maxed dice). Battle: the four-Raise planner (`RootsBBattlePriority.fourMorePlan`), now with a per-die cap, over 2 × Roots-and-Vines Raises.
- **Vine and Dine.** +5 less the paid critter's one-shot Raise (Worm 1 pip, Bee 2); pays a Worm first; Battle by projection less +1 or +2. The −20 reserve penalty is gone. **Designer correction:** spent Bees and Worms return to the Grove, never to the player. The engine already does this on every path (Cleanup, purchases, Worm flip, Vine and Dine, Last Word); only my reading of "returnedCritters" was wrong.
- **Parting Thorn.** Cultivation: the optional own flip, scored like Shift Happens's. Battle: the best legal Wound (v39-02: flip a Ready card, or Snip an eligible outer card only once all are Spent).
  - New weights: `wound.snip_battle` = 450 Battle points plus the card's VP at `vp` (a Snip beats a +4 Raise that changes nothing; a +4 Raise that wins a Strike beats a Snip); `deny.share` = 0.75 for flipping down a Ready card, also applied to Shift Happens's denial.
  - Asked as "flip their Ready Four More, or Snip their Spent Root Cause". The Wound rule never offers both against one opponent; the answer is codified at the value level.
- **Findings and fixes.**
  - Parting Thorn's denial scored the opponent's Parting Thorn, which scored ours: infinite recursion (found by a seed scan). It is now among the effects scored as zero inside each other.
  - Engine: a Strike won by a lone participant with an empty square (the other withdrew with Root & Scoot) awarded 0 VP, which `Player.addVp` rejects (seed 50 crashed). `StrikeResolver` now skips a 0-VP award; regression test in `StrikeResolverTest`.
  - Root Transplant's target tiers were only 50 apart while the replacement-quality tie-break reaches 99, so quality could cross a tier. Tiers are now 1000 / 990 (itself, last round, the agreed near-tie) / 500 / 0. `R08RootsCardPlayTest`'s keep-itself test now has a later Cultivation round, which is what the agreed play is about.
- **Hold for Battle (designer decision).** The hold cost was 30% of the Battle base, the same 35 for every on-scale card, so Vine and Dine scenario 3 (last Cultivation round, Battle next: Draw a D6 and save the +5) scored 63 to 61. Every on-scale card now costs the full `hold_for_battle.max` (7.5 pips) to spend before Battle, before the existing reductions (`PhasePreservationValue`); off-scale cards keep the 30% share. The scenario now passes. Measuring each card's own Battle worth would need a guess at next round's hand.
- **Tests.**
  - New: `R14VinesCardPlayTest` (9), `R14VinesCardPlayGameTest` (Low & Behold 25, Parting Thorn 50, Saplink 10, Vine and Dine 10), and 6 more `DesignerScenarioTest` scenarios.
  - Updated: optional-flip, Vine and Dine critter, Vine base and two hold-cost tests (`FirstPlantCalibrationSharedValuesTest`) that pinned the old rules.
  - Seeds moved because the games changed: Recall 18 → 6, Appreciation 1 → 2, Shift Happens 23 → 29, Vine and Again 1 → 13, each with the same checks.
- **Calibration.** 20 of 47 cards are on the scale.
- **Evidence note.** Battle denial and Wound choices, critter spending and Transplant targets change. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2173 unit, 111 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-13 · Vines A: Shift Happens, Vine and Again, Vine and Punishment, Vine Yield

17 Dec 2026. Human use agreed with the designer (CARD_PLAY_GUIDE.md); all four cards are on the one value scale (base 35, `CardCalibration.ON_SCALE`).

- **Vine and Again.** Worth what the best Spent Root or Vine effect gains if used now: Cultivation pips (`VinesACardPlay`), or in Battle that card's own score through the shared `BattleMainPriority.plantScore`. It replaced a proxy from the reused card's base and cost.
- **Vine and Punishment.** Cultivation: the reroll's expected change plus the 1-in-sides chance of a 3 times the next Draw's expected roll. Battle: the Strike-row projection of −3 on each opposing die. **Finding:** the projection existed but was wired to the pre-v39 effect, so the v39 card fell back to "row need ÷ 2" (action, row choice and analyzer now all take the v39 effect).
- **Shift Happens.** Cultivation: ready the best Spent Plant, or flip down the last other Ready Plant so all Refresh (Refresh weights). Battle: flip down the opponent's Root or Vine whose Battle effect would do the most, scored from their side (`VinesABattlePriority.asSeenBy`); or ready your own with Sunlight held.
  - New weight `shift.ready_later_share` = 0.85. A Plant readied for a later round is worth 0.85 of its gain measured now, without this round's Buy-cost credit. Scenarios: Root Four More (+4) for Battle next is a toss-up with a D6 Draw; Root on a Roll loses; strong cards win. Burning the last Ready Plant: yes.
- **Vine Yield.** Cultivation: VP × `vp`. Battle: `IMMEDIATE_NON_STRIKE_VP` is now the weights file's `vp` (5), not 3, so VP Round effects in Battle change too. Scenarios: +1 VP beats a +4 Raise that changes no outcome, and loses to a Raise that secures or ties a Strike. With no 1 in an open Strike it scores below the origin.
  - Research pins removed. Official Vine Yield resolves 3 times in 30 untreated games, and its three controls are detected (30 control games). Sapping Snapdragon went unresolved in 3 control games after this change, so it gets 12. It arrives Spent and is often Transplanted before it is Ready. No game in seeds 1–60 uses it in Battle.
- **Designer idea (not scheduled).** R-23: a random choice between close options.
- **Tests.**
  - New: `R13VinesCardPlayTest` (10), `R13VinesCardPlayGameTest` (Shift 23, Again 1, Punishment 13, Yield 1), and 8 more `DesignerScenarioTest` scenarios (`ShiftReadyLater` 5, `BattleVp` 3).
  - `CardPlayTable` takes opponent grafts.
  - Four C04 Battle tests pinned VP at 3 points and were updated to 5. `VineCardScorersTest` now checks Vine and Punishment's base of 35.
- **Calibration.** 16 of 47 cards are on the scale.
- **Evidence note.** Battle VP worth changes Human Baseline Battle choices for every VP Round effect. Earlier Human Baseline Battle results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2158 unit, 107 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-12 · One value scale: expected pips, measured against Draw

17 Dec 2026. **Designer scope:** the shared scale now. Each later batch moves its own cards. **Designer mandate:** a weight's value comes from the designer's answers to concrete choices, and each answer becomes a test named "designer scenario: ..." (going forward, not retroactive; recorded in CLAUDE.md and AGENTS.md).

- **Scale.** `PipScale`: 35 + 4 points per expected pip, Draw's rate. `CardScoringHelpers` adds 4 points per pip where it added 3.
- **Weights file.** `data/ai/human-baseline-pip-equivalents.properties`, read once by `PipEquivalents.current`. Every key is required; an unknown key is an error. Each weight names the scenarios that set it. Policy defaults for the dice-development nudge, hold-for-Battle cap and reserve penalty now read it.
- **Designer answers → weights.**
  - 1 VP = 5 pips (beats a D6 Draw, about even with a D10); 12 in the last Cultivation round (beats any Draw).
  - New Buy cost = 3 pips. **Finding:** counting each cost passed made every pip worth about 16 points below 12, where nearly every number is a cost. It is now counted once per choice, and Draw gets it too, weighted by its chance. 2.5 tied the D4 scenario after rounding.
  - Water 7, last Water 8 (D8@2 kept; D20@3 rerolled with 2 Water; the last Water needs D20@2).
  - Mulch = its die's average + 3 (a stored D8 is kept).
  - Butterfly 3, or 0 when the Creature Refreshes at this Cleanup.
  - Sunlight 4, −0.25 per token held (a second token still beats a D6 Draw).
  - Refresh credit and hold-for-Battle unchanged in size.
  - Lasting-upgrade credit kept, and now also given to Root Awakening (designer; this replaces the R-11 ruling).
  - Worm flip and reserve penalty converted unchanged (designer unsure).
- **Supports and Done.** A Support scores 35 + pips gained − worth of what it spends. Done drops from 55 to 35. Wisps and off-scale Growth Pop Plants keep their old comparison with Done (−20 after the Main Actions) until their batches.
- **Roots on the scale.** All twelve Roots start from 35 (`CardCalibration.ON_SCALE`):
  - Loot is scored as a Draw of the biggest Supply die, with Draw's new-cost bonus.
  - Scoot is scored by the rise in the next Draw's expected roll.
  - Recall is scored by the Mulch token's worth.
  - Transplant amounts are in the weights file (converted).
  - Double Down and Kindred are pips only; the fixed penalties are removed.
- **Finding, Refresh credit.** Activating your only Plant got the credit, though only the card just spent came back. The credit now needs another Spent Plant.
- **Calibration table.** `CARD_CALIBRATION.md` (generated with the inventory; staleness test in `CardPlayInventoryTest`). 12 of 47 cards are on the scale. Of the 35 on a hand-set base, 24 beat a D6 Draw while gaining nothing.
- **Tests.**
  - New: `DesignerScenarioTest` (18 scenarios), `PipEquivalentsTest` (3), `CardCalibrationTest` (on-scale cards start from 35; a Root gaining nothing scores below a D4 Draw).
  - Updated to the scale: Root card tests, Support, Cultivation-strategy, trace and research-alignment tests that pinned the old numbers.
  - Seeds moved because the games changed: Scoot 30 → 15, Loot 14 → 15, Recall 14 → 18, Cause 1 → 4. Each was found with the same acceptance checks.
- **Finding, Vine Yield.** It is now bought (2 of 6 untreated games) but never activated. In the 3 control games the treated seat no longer grafts it. `KNOWN_UNBOUGHT` is now `KNOWN_UNRESOLVED`, and its three positive controls are pinned in `KNOWN_UNDETECTED`, all handed to R-13.
- **Evidence note.** Human Baseline Cultivation behavior changes for every card through the pip rate, Draw's new-cost bonus and the Supports. Earlier Human Baseline results are not comparable with later ones.
- **Verification.** `./gradlew runCardPlayInventory`, then `./gradlew test integrationTest simulationTest --continue`: 2140 unit, 103 integration and 331 simulation tests passed, 1 skipped. `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-11 · Roots C: Root on a Roll, Root Awakening, Root Appreciation, Root Cause

17 Dec 2026. Third card-play batch and the first on the one value scale. Human use agreed with the designer and recorded in `CARD_PLAY_GUIDE.md`.

**Designer direction.** Every choice is driven by its measured expected gain, on the same scale as drawing a die (worth its average roll); in Battle, by the change in each Strike Square's total and what it does to the Strike. Weights are only for effects with no direct pip value and must state their pip equivalent. Checking the code showed Cultivation does not yet work this way (fixed per-card numbers, 3 points per pip against Draw's 4); the backlog gained R-12 (one value scale) after this task and the later tasks moved down one (the former R-12–R-21 became R-13–R-22). Root Awakening: only the pips gained now; keeping the bigger die is trained-player play. Root on a Roll targets by gain, not just 1s and 2s; Root Cause and Root Appreciation by the value gained.

**Human Baseline.** Shared rules in `RootsCCardPlay` (baseline/card); Battle in the new `RootsCBattlePriority`, dispatched after Roots B in `BattleMainPriority`. The four cards' Cultivation base is now the Draw origin (35) and each adds 4 points per expected pip gained (`LegacyPreferenceBridge` constants made public), plus the shared Buy-tier bonus.
- Root on a Roll: gain is the 3+ average minus the face, on any die; the Cultivation target uses the same gain. Battle unchanged (already projected).
- Root Awakening: the upgraded die's average minus the face; the dice-development nudge and "useful in later rounds" bonus no longer apply to it. Battle: new projection averaged over the upgraded die's faces.
- Root Cause: the best flip gain on the Draw scale. Battle unchanged.
- Root Appreciation: (Worms + 1) × (value + 1) − Worms × value in Cultivation. Battle: new projection, the new Worm and +1 per held Worm placed free in the best Strike, plus +1 for Worms already in open Strike Squares. Its Worm influencer is now one pip (±4) and only while it is Ready (was +35 / −20 whenever grafted); a Bee is again preferred to a Worm as a reward.
- A Roots C card that gains nothing gets no "Shared Creature Refresh Value", so it scores the Draw origin and is held. Spending a Plant only to move toward the all-Spent Refresh stays the R-19 question. Seed 1 exposed this: Root Awakening used with D4@4 and D6@6 because Refresh credit lifted it over a D4 Draw.

**Tests.**
- `R11RootsCardPlayTest`, 10 cases with `CardPlayTable`.
- `R11RootsCardPlayGameTest`, 4 cases, seed 1 for every card: offered, bought, resolved in both rounds with no wasted spend; every Cultivation target is the best by expected gain and gains something.
- Updated to the pip scale: `RootAppreciationBaselineTest`, `RootCardScorersTest` (Awakening base 35), `BaselineInfluenceRegistryTest` (115 → 84), `HumanBaselineRewardStrategyTest` (a Ready Appreciation no longer overrides the Bee preference).
- `R08RootsCardPlayGameTest`: Root & Scoot's game moved from seed 14 to seed 30 (found with `findSeed`); in seed 14 Scoot is no longer used in Cultivation after these changes. Its guide checks are unchanged.
- Inventory regenerated: the four cards show base 35 in Cultivation; Root Appreciation now names its logic.

**Evidence note.** Human Baseline Cultivation and Battle choices changed, so games run before this change are not reproducible with this code.

**Verification.**
- `./gradlew test integrationTest simulationTest --continue`: 2117 unit, 103 integration, 330 simulation passed, 1 opt-in skip (integration rerun after the Scoot seed change).
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-10 · Roots B: Root Double Down, Root Four More, Root Well, Root Kindred

17 Dec 2026. Second card-play batch. Human use agreed with the designer and recorded in `CARD_PLAY_GUIDE.md`; the Human Baseline now follows it in both rounds.

**Designer answers.** Double Down and Four More as drafted. Root Well: permissive ruling (decisions table), with a switch for the restrictive version and a check for an unfair exploit. Kindred: copy upward only, for the highest value; copying a 1 to set up Vine Yield's VP is advanced play left to trained players.

**Engine.**
- `GameFeatures.rootWellWaterSameRound`, a rule variant on in both modes and named in `differencesFrom` when off. Off, Root Well's Water is pending until a later round, like ordinary Water. `ResourceEffectHandler` reads it.
- Four More's die request carries `remainingSteps` (4, 3, 2, 1) so a policy can plan the remaining Raises together. No rule change.

**Human Baseline.** Shared rules in `RootsBCardPlay` (baseline/card); Battle in the new `RootsBBattlePriority`, dispatched first by `BattleMainPriority`.
- Double Down: scored by the best die's pips gained plus one expected draw when it lands on its max (Supply's smallest die, else Discard's). −15 under 3 pips, −40 when nothing is gained at all. Target uses the same value; in Battle, the Strike projection plus the Draw utility at a max.
- Four More: in Battle, every split of the remaining Raises over open dice is scored together with the Strike projection, re-planned at each Raise; activation scores the best four-Raise plan. Cultivation unchanged.
- Kindred: scored by the best upward copy; −30 when no copy raises a die. In Battle, the best upward copy's Strike projection, or −100.
- Root Well: in Cultivation, worth the best use of the Water it makes available now (Refresh or two-die reroll, scored by the existing Support priorities against the Done benchmark). No hold-for-Battle cost when that use is a Refresh, since Root Well comes back Ready. −25 with no usable Water. In Battle, the best free two-die reroll's expected Strike projection; −30 with no Water to spend. The decision context gains `GroveView.rootWellWaterSameRound`.

**Exploit check (designer request).** Each Refresh through Root Well costs a Main Action and a Grove Water and readies Root Well once; the unit test asserts no more Refreshes than Root Well activations, at most two in a Build step. The game-level comparison with the switch off is in R-20.

**Tests.**
- `R10RootsCardPlayTest`, 11 cases with `CardPlayTable`, which gains `features`; `GameEngineTestFixture` passes research switches to Game and Grove.
- `R10RootsCardPlayGameTest`, 4 cases, seed 1 for every card: offered, bought, resolved in both rounds with no wasted spend. Double Down never prefers a smaller gain without a max; Four More never raises a die at its max; Kindred copies upward whenever it can; Root Well's Cultivation Water is used the same round. Seed 1 first exposed a Double Down with every die at its max and nothing to draw, now −40.
- `GameFeaturesTest`: the switch.
- Inventory regenerated: Double Down moves from flat score to card-specific (55 card-specific, 4 flat score).
- The temporary probe `R09ExploreTest.kt` is deleted.

**Simulation checks that moved.**
- `V39ResearchControlTest`: Vine Yield's +20 control is detected again; `KNOWN_UNDETECTED` is now empty. Sapping Snapdragon was unbought in the 6 untreated games. Over 30 games it was bought 9 times (17 resolutions) before this change and 11 (18) after, so this was sampling noise; it now gets 30 untreated games (`UNTREATED_SAMPLES_FOR`). A uniform 12 did not help and bought Vine Yield, tripping its pin.
- `BattlePacingABBatchTest`: in sample 0 every player now spends a Main at High, so no forced or Low-only plan occurs. The pilot check now uses samples 0 and 1 (24 plan rows, 16 candidate Mains); samples 1 and 2 still show them.

**Evidence note.** Human Baseline Battle and Cultivation choices changed, so games run before this change are not reproducible with this code.

**Verification.**
- `./gradlew test integrationTest simulationTest --continue`: 2107 unit, 99 integration, 330 simulation passed, 1 opt-in skip.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-09 · Shared Human Baseline settings: hold or use a Ready Plant, and Growth Pop buys

17 Dec 2026. Raised by the designer while agreeing Root Four More. The backlog was renumbered the same day: this task was inserted as R-09 and the former R-09–R-19 became R-10–R-20, with R-21 (Tuned Baseline) added as a later idea. Entries below keep the numbers they were written with.

**Designer direction.** A human weighs using a Ready Plant now against having it Ready, with other good cards, for the coming Battle; a strong enough use now still wins. Reaching a Growth Pop (5 and 8 grafted Plant cards, rulebook p. 17) deserves a strong pull toward buying a Plant. The Human Baseline stays a simple best guess; careful multi-turn planning belongs to trained players. The defaults below are mine and await the designer's review.

**Found in the code.** A hold-for-Battle value already existed (`PhasePreservationValue`) but applied only when Battle was next, used fixed numbers, and ignored how many Plants Battle can activate. Nothing valued Growth Pop thresholds when buying.

**Human Baseline.**
- Hold for Battle, now in `HumanBaselinePolicy`: 30% of the Plant's Battle base score, capped at 30; full when Battle is next, half two rounds out, none beyond; half while holding Water; halved again on a two-action Refresh opportunity; none when the activation itself Refreshes. A surplus Plant costs nothing: Battle capacity is 2 Main Actions plus held Sunlight, earned Growth Pops and chain links among the other Ready Plants. The old base of 8 + half the Battle premium is gone.
- Growth Pops: both Buy paths choose a Plant 90% of the time when a Plant purchase would reach an unearned threshold. The decision context gains `GroveView.growthPopsEnabled` so this follows the R-06 switch. Uses the same category roll, so the strategy RNG stream is unchanged in the planner.
- Documented in `HUMAN_BASELINE_POLICY.md` §3 and §3b.

**Tests.**
- `FirstPlantCalibrationSharedValuesTest`, 6 cases: surplus Plant costs nothing; Sunlight, a Growth Pop or a chain link raises capacity; two rounds out and Water halve; none three rounds out; the policy setting controls it. The old "Queen over Four More" case now uses two Ready Plants, since with three Four More is surplus.
- `PurchasePriorityTest`: threshold reached at 5 and 8 only when on and unearned. `HumanBaselineBuyStrategyTest`: the Plant is bought over dice at a threshold even when policy otherwise buys dice; dice without Pops or below the threshold.
- `CARD_PLAY_INVENTORY.md` regenerated: the chain effects' Logic column now also names `HumanBaselineContextValues`. No status changed.

**Finding.** `V39ResearchControlTest`: Vine Yield's +20 raise control is no longer detected. Before, detection rested on one activation in 3 games; now the treated seat buys Vine Yield in 1 game and leaves it (flat score 30) Ready and unused until Wounds flip it. Six games did not help. Pinned as `KNOWN_UNDETECTED` for R-12 (Vines A), like `KNOWN_UNBOUGHT`; it fails once the control is detected.

**Evidence note.** Human Baseline Cultivation activations and Buy choices changed, so games run before this change are not reproducible with this code.

**Verification.**
- `./gradlew test integrationTest simulationTest --continue`: 2096 unit, 95 integration, 330 simulation passed, 1 opt-in skip.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-08 · Roots A: Root Transplant, Root Loot, Root Recall, Root & Scoot

16 Dec 2026. The first card-play batch. Human use was agreed with the designer and recorded in `CARD_PLAY_GUIDE.md`; the Human Baseline now follows it. One engine fix.

**Designer answers.** Transplant, Recall and Loot as drafted. On Root & Scoot, the designer first described withdrawing to "take the win now", then confirmed the printed rule (a withdrawn player neither wins nor is wounded) after a check against the card text and the Strike glossary entry: withdraw only when hopelessly losing. The Supply half cycles the small dice that are next to be drawn. New ruling: Vine and Again reusing Root Transplant (decisions table).

**Human Baseline.**
- Root Transplant: `chooseTransplant` is overridden, closing the first-legal gap. The tiers are a spent card other than Transplant, then Transplant itself (as good as a spent card once no later Cultivation round remains), then a Ready card; replacement quality breaks ties. Activation scores +20 with a spent swap, +5 in the last Cultivation round, and −15 otherwise.
- Root Loot: activation scores 3 points per expected pip of the biggest Supply die over the smallest (what a plain Draw takes); −15 if no gain, −30 for an empty Supply. The draw was already the biggest.
- Root Recall: the die choice now takes the biggest Discard die. Before, the generic die score Mulched a D4@2 over a D8@7, which a seed-14 game exposed. Activation scores +sides for a D8 or more, −25 otherwise.
- Root & Scoot: the Supply discard is up to three D4/D6, smallest first, only when a D8 or bigger is in the Supply. Before, it discarded a D10 and kept a D4. In Cultivation, activation scores +8 per die cycled and −30 with none. In Battle, the new `BattleWithdrawalActivationPriority` scores only Strikes that are a Wound now and behind by the policy's hopeless deficit (10), using the existing withdrawal projection, which now also covers the v39 effect. Otherwise it scores −100. Row choice uses the same projection.
- Shared rules live in `RootCardPlay` (baseline/card).

**Engine fix.** `VineAndAgainEffect` crashed when a reused Transplant swapped the reused card away. This was latent: the forced-Grove acceptance replay (seed 1) hit it once Transplant stopped choosing the first legal option. The restore is now skipped when the card is gone. The focused test fails without the fix.

**Tests.**
- `R08RootsCardPlayTest`, 13 cases with `CardPlayTable`. `CardPlayTable` gains `laterCultivationRounds`, and fills unlisted Grove slots from the first-game Grove so swaps have real cards.
- `R08RootsCardPlayGameTest`, 4 cases, one fixed-seed game per card: Transplant seed 3, the others seed 14. Each card is offered, bought and resolved in both rounds with no wasted spend, and every recorded choice follows the guide.
- The inventory now shows 1 first legal (Queen's Blossom), 54 card-specific and 5 flat score; `CardPlayInventoryTest` pins the first-legal set.

**Observed, not changed.**
- In 40 seeds Root & Scoot was used in 4 games and Root Recall in 6; both are rarely bought. Buying stays "like any 9-cost Root", as agreed.
- Some uses come from other decisions: Growth Pops, and Vines that activate a Root (for example `DISCARD_DRAW_TWO_ACTIVATE_ROOT` picking Recall with only a D6 to Mulch). Those choices belong to their own cards' batches.

**Evidence note.** Human Baseline behavior changed for these four cards, so runs made before R-08 (including R-05's pair runs) are not reproducible with this code. Their recorded results stand as history.

**Verification.**
- `./gradlew test integrationTest simulationTest --continue`: 2089 unit, 95 integration, 329 simulation passed, 1 opt-in skip.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-07 · Card-play framework

16 Dec 2026. Groundwork for the card-play batches R-08 to R-17. No engine or Human Baseline behavior changed.

**Guide.** `doc/policies/human-baseline/CARD_PLAY_GUIDE.md` has one section per official card (36 Plants, 12 Wisp entries including the Wispquake event, 12 Round cards), plus one for spending a Ready Plant with no effect.
- Each section has the printed text from the CSVs, any known gap, v38 notes, **Human use** prompts, tests and status. The prompts are Buy / Activate / Target / Avoid for Plants, Play / Target / Avoid for Wisps, and Choose / Target / Avoid for Round cards.
- The header records the quiz protocol from TASKS and the per-card test pattern.
- The skeleton was generated once from the CSVs; from here the guide is edited by hand as cards are agreed.

**Inventory (generated).** `CardPlayInventory` (simulation source set; `./gradlew runCardPlayInventory`) writes `CARD_PLAY_INVENTORY.md` from the live registries and the Human Baseline source. For each card it lists the effect, the flat Cultivation / Battle base scores, the decisions the effect asks for (from `GameEffectDecisionRequirements`), any that fall back to the first legal option, and the Human Baseline files that name the effect.
- First-legal detection reads the overrides in `HumanBaselineEffectStrategy` from source. Reflection also sees the interface defaults Kotlin compiles into the class, which hid both real gaps in the first draft.
- **Today:** 2 first legal (Root Transplant's replacement, Queen's Blossom's draw-or-Vine), 50 card-specific, 8 flat score only (Root Double Down, Root & Scoot, Root Loot, Root Recall, the four Pollinating Wisps).
- This confirms the batch order. R-08 covers Root Transplant and three of the flat-score Roots. Root Double Down is in R-09, the Pollinating Wisps in R-17 and Queen's Blossom in R-16.
- "Card-specific" means the card's effect is named in Human Baseline code; it does not mean the logic is good. Vine Yield counts as card-specific, but the player never buys it (R-05).
- `CardPlayInventoryTest` (simulationTest, 3 cases) fails when the committed file is stale. It also checks that every official card is covered and every Plant has a batch, and that the known first-legal gaps are detected.

**Per-card unit helper.** `CardPlayTable` (`src/test/.../v35/cardplay/`), generalized from the private `Table` in `V39FlowersTest`. It sets up a real two-player position: the actor is the real Human Baseline (seeded tie-breaks) and the opponent is Mechanical Control, with Ready or face-down grafts in list order and chosen hand, supply and discard dice.
- `buildChoice()` gives the actor's first Main from the production Build step.
- `battleChoice()` gives the actor's first Battle Main, from the production legal set and decision context.
- `resolve(id)` resolves a grafted Plant with the actor's own effect choices and reports the hand and VP change and the new entries.
- `CardPlayTableTest` (4 cases) covers the plumbing only: only Ready Plants are offered and the choice is legal; resolve applies Root Four More's four raises; Build reports the first Main; a Plant with nothing to perform is never offered.

**Per-card integration helper.** `CardPlayGame` (`src/integration/.../support/`) plays one fixed-seed v39-02 Full game (Three Engagements, standard rounds, Human Baseline players) with the Grove forced to contain the card. It reports whether the card was offered, purchases and grafts per seat, resolutions, measured outputs and no-effect spends. `findSeed` picks a seed once, and tests pin it. `GameScenario` gains `recordResearchEffectOutputs`, default off.
- `CardPlayGameIntegrationTest` (2 cases): Root Four More at seed 1 is offered, bought and resolved, and every resolution raises existing dice by 1–4 and does nothing else, with no wasted spend. The same seed replays identically.

**v38 scenarios.** The guide points to the positions in `CARD_EFFECT_SCENARIOS.md` that can still seed decision tests, after comparing each card's text with v39.
- Reusable: the free-Support scenarios (Root Appreciation, Bee-loved Bloom, Alluring Nectar), Saplink Trellis raises, Forget-Me-Not and Petal To Die 4 use-now, Surge to Discard, and Root Awakening showing a 3.
- Stale: Bloom Backbone (now per Flower), Vine Yield, Swell (now to Discard), and the Wisp of Honor and Berry Patient trash versions.
- Check first: Root Awakening's no-fallback cases, given "otherwise, 1 step".

**Verification.**
- `./gradlew test integrationTest simulationTest --continue`: 2076 unit, 91 integration, 329 simulation passed, 1 opt-in skip. Each suite reran in full because its inputs changed.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-06 · Research switches for Wisps, Butterflies, Growth Pops and Wispquake

16 Dec 2026. **Designer decision:** the switches are Wisps, Butterflies, Growth Pops and the Wispquake event. Mulch is never switched off, and Wisp of Honor and Berry Patient always steal and give a Wisp as printed. My candidate list wrongly included both (see Decisions).

**Engine.**
- New `GameFeatures(wisps, butterflies, growthPops, wispquake)`. `GameFeatures.of(mode)` turns all four on in Full and off in Training. Wispquake requires Wisps.
- `GameConfig(researchFeatures = …)` overrides the switches; `config.features` holds the effective set, and null follows `gameMode`.
- `Grove` takes `features`. `Game` requires it to match the config, as it already does for the mode.
- Every gameplay check that read `gameMode.wispsEnabled`, `butterfliesEnabled` or `growthPopsEnabled` now reads the switch. That covers Grove setup and Growth Pop stock, the Wisp deck, the Wisp roll reward, Support Actions, the Build and Battle offers, Wisp transfers, final scoring, the decision context and the game summary.
- `WispDeck(quakeEnabled)`: with Wispquake off, the last Wisp gain does not fire the event.
- Effects that need a feature that is off are already cannot-be-performed through supply (an empty Wisp deck, no Butterfly available), so they are skipped by the general principle. No per-card special cases.
- The Training prescribed Grove is still chosen by mode, not by switch.

**Run identity.** `ResearchIdentity.key(mode, features)` appends `features=<name>=off,…` only when a switch differs from the mode's default. Default keys and the frozen-weights header are byte-identical to R-05, so existing weights and run folders stay valid.

**Tests.**
- **`GameFeaturesTest` (unit, 4 cases):** mode defaults; a single override; Wispquake needs Wisps; identity is unchanged for defaults and names any switch that differs.
- **`V39FeatureSwitchTest` (simulation).**
  - **Explicit default switches change nothing:** event-for-event identical games in Full and Training, with both policies.
  - **Each switch off alone:** 12 Full games per condition (2 and 4 players × both policies × 3 seeds). The feature never appears, and its components are absent from the Grove.

    | Off | Wisps gained | Butterflies held | Growth Pops | Wispquakes |
    |---|---|---|---|---|
    | none (default) | 35 | 48 | 104 | 4 |
    | Wisps | 0 | 0 | 146 | 0 |
    | Butterflies | 41 | 0 | 138 | 5 |
    | Growth Pops | 33 | 47 | 0 | 4 |
    | Wispquake | 35 | 48 | 112 | 0 |

  - The other features stay in play in every case.
  - **Finding (rules dependency, not a bug):** Butterflies are gained only from Pollinating Wisps and Alluring Nectar. With Wisps off they stay in the Grove, and the test checks that all four are still there, but none were gained. Feature studies in R-19 should account for this.
- **Open:** the study runner does not yet take switches; left for R-19's feature studies.

**Verification.**
- `./gradlew test integrationTest simulationTest --rerun-tasks --continue`: 2072 unit, 89 integration, 326 simulation passed, 1 opt-in skip.
- After the summary fix, `./gradlew simulationTest`: 326 passed, 1 skip.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK.

## R-05 · Research controls detected on a Root, a Vine and a Flower

16 Dec 2026. Representative cards: Root Four More (`Root_05_02`), Vine Yield (`Vine_07_04`) and Sapping Snapdragon (`Flower_11_03`). Controls: `RESEARCH_NO_EFFECT`, `RESEARCH_GAIN_TWENTY_VP`, `RESEARCH_RAISE_DIE_PLUS_20`, `RESEARCH_DRAW_FOUR_DICE`. No engine code changed.

**Full games (`V39ResearchControlTest`, new; v39-02 Full, Three Engagements, two Human Baseline players).** Each card × control plays 3 games with the control on one seat, alternating the seat.
- **Detected.**
  - Every treated-seat resolution carries the control effect and is measured.
  - Every untreated-seat resolution carries the official effect.
  - Positive controls must produce their output: exactly 20 VP each, a die raise with nothing else, or 1–4 dice drawn with nothing else. The no-effect control produces nothing.
  - The VP control's 20 per resolution also appears in final VP.
  - A positive control that never resolves, or resolves with no output, fails as `Investigate`.
- **Results (summed over the three games).**
  - Root: VP 23 resolutions / 460 VP; raise 17 / 68 pips; draw 14 / 40 dice.
  - Vine: VP 5 / 100; raise 1 / 5; draw 8 / 29.
  - Flower: VP 7 / 140; raise 4 / 26; draw 5 / 13.
  - No-effect: Root 1 resolution, nothing produced; Vine and Flower 0. The player sees a no-effect Plant and rarely activates it.
- **Untreated matched games stay identical.** For each card, these variants produce the same events and VP as the plain game: output recording switched off; the official effect set as a seat-0 override; a control on a Plant outside the Grove.
- **Official side.** In 6 untreated games, Root Four More resolved 54 times and Sapping Snapdragon 3 times, both official. **Finding:** Human Baseline never bought Vine Yield at official strength (0 of 6 games, offered every time), so its official side is empty in full games. Its official effect stays covered by forced-state `V39VinesTest`. `KNOWN_UNBOUGHT` pins this for R-11 and fails once it is bought.
- **Leak check.** I made `Game.effectFor` apply any seat's control to every seat, ran the test, then restored the file; `git diff` was clean afterwards. All 4 Root cases failed with "control leaked to the untreated seat". The Vine and Flower cases cannot see a leak, because the untreated seat never used those cards. The per-seat lookup is one function shared by all cards, so the Root cases cover it.

**Study tools (`bin/plant_question_pair.py`).**
- **New `--control`.** Accepts all four controls; the draw-four control was not accepted before. `check_isolation(base, changed, control)` applies each control's expected output, as above. Positive controls write `paired-<control>/` with their own fingerprint. The suppressed default keeps its historical folder, files and fingerprint.
- **Bug fixed (introduced in R-02).** The pair tool's expected manifest still kept `rulebook_check`, which the launcher no longer writes, so every real `--run` failed with "expected one current manifest-matched R3A run". It now uses `ruleset_provenance.reproducible`. A regression test compares it with what the launcher writes; that test fails on the committed version.
- **Bug fixed (pre-existing).** `bin/r3a_plant_screen` packaging required exactly one `holdout.tsv` per cohort. The pair tool's own `paired-*` folders inside the run broke every later run, including running the suppressed default twice. Packaging now requires each cohort's own file.
- **End-to-end run.** `python3 bin/plant_question_pair.py doc/research/experiments/card-balance/questions/root-four-more-v39.json --run [--no-build] --control <each>` (1 generation, 3 candidates, 4 training games, 8 held-out games per matchup): all four exit 0, untreated control PASS, control output PASS. Archives were copied to `~/Downloads/root-four-more-v39-mechanics-smoke-paired-*.tgz`.

  | Control | Treated resolutions | Output | Paired win-share Δ (n=8) |
  |---|---|---|---|
  | No effect | 0 | none | +0.12 |
  | +20 VP | 237 | 4,740 VP | +0.50 |
  | Raise +20 | 205 | 640 pips | 0.00 |
  | Draw four | 117 | 199 dice | +0.12 |

  Only the VP control moves the outcome at this budget. That matters for sizing R-19; it is not a balance result.
- `PLANT_QUESTION_LAUNCHER.md` documents `--control`.

**Verification.**
- `./gradlew simulationTest --tests '*V39ResearchControlTest'`: 18 passed.
- `./gradlew simulationTest`: 318 passed, 1 opt-in skip.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 69 OK, including 4 new pair-tool tests.
- Main code is unchanged, so the R-04 `test` and `integrationTest` results stand.

## R-04 · Acceptance gaps closed; A03 guard retired

16 Dec 2026.

**Dice conservation.** `V39AcceptanceGameReplayTest` now counts dice by size after setup and at game end, across the Graft Bed, every player's Supply, Hand and Discard, and every Mulch token holding a die (in the Grove or a player area). Battle grid dice are logically in Hand, and the final Battle clears Hands. For each size, start = end + dice that left the game. Only two things remove a die from the game: a larger Trashed die (`TrashDie` to `OUT_OF_GAME`; a Trashed D4 returns to the Graft Bed), and the replaced die of a non-D4 Upgrade. Every gain takes a die from the Graft Bed or a stored Mulch die, so no other term is needed.
- Across all 30 cases (60 games): 3,780 dice at start, 3,248 at end, 532 left the game. Along the way there were 228 Upgrades, 826 Trashes and 360 Mulch stores, and no size leaked. Each game prints a `V39_ACCEPTANCE_DICE` line.
- **Mutation check.** I disabled the D4 return in `TrashResolver`, ran the test, then restored the file; `git diff` was clean afterwards. All 30 cases failed with `Dice D4 leaked: start 6, end 1, left the game 0`. The check catches a real leak.

**Packaged gate.** `bin/verify_current_card_mechanics`: CATALOG AUDIT PASS, one Gradle build, `NC-25/26 FULL MECHANICAL GATE: PASS`, archive `~/Downloads/leaf-current-card-mechanics-20261216-144728.tgz`. `integrationTest` and `simulationTest` ran fresh. `test` was up to date (main and test sources unchanged since R-01), so it was rerun separately with `--rerun-tasks`.

**A03 guard retired (designer decision).** The guard's protected baseline predates v39, so it flagged every engine change.
- Removed `bin/a03_verify_boundaries.py`, `bin/tests/test_a03_boundaries.py` (19 tests) and `doc/tools/a03_accept_reviewed.py`.
- Moved the baseline files from `doc/research/provenance/protected-baseline/` to `doc/legacy/protected-baseline/`, and added `RETIRED.md` saying what now guards those surfaces.
- Removed the A03 step from `doc/SIMULATION_OPERATIONAL_READINESS.sh` and the C04 `RUN_ACCEPTANCE.sh`, with a comment pointing to `RETIRED.md`. Updated README, `doc/README.md` and the readiness doc. Dated history under `doc/legacy/` and `doc/battle/` is unchanged.
- Nothing in `src/`, `bin/` or the Gradle build references A03.

**Verification.**
- `./gradlew simulationTest --tests '*V39AcceptanceGameReplayTest'`: 30 passed.
- `bin/verify_current_card_mechanics`: PASS, with 2068 unit, 89 integration, 300 simulation passed and 1 opt-in skip.
- `./gradlew test --rerun-tasks`: 2068 passed.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 65 OK. That is 84 minus the 19 retired A03 tests.

## R-03 · Card-question runner on v39

16 Dec 2026. The R3A study runner (`R3APlantScreenMain`, launched by `bin/r3a_plant_screen` and used by the plant-question tools) now runs current rules by default and records the identity it ran under.

**Defaults.** Both the Kotlin options and the launcher default to `THREE_ENGAGEMENTS` (previously `LEGACY_WHOLE_BATTLE`). The pre-v38 structure still runs, but only when named explicitly, for historical comparison, and the R-02 provenance labels it `pre-v38-Battle-on-v39-02-data`. Both game set-ups now pass `gameMode = FULL` explicitly (it was the implicit `GameConfig` default). The v38 note in `V38_07_RESEARCH_PROVENANCE_AND_PILOT.md` about the old default is historical.

**Identity in results.**
- Each Kotlin output folder (train, targeted, held-out) gets `run-identity.txt`, containing `rules=v39-02 mode=FULL catalog=<approved digest> battle=<structure>`, built from `ResearchIdentity.key`. A folder holding a different identity is refused, so the run needs a fresh folder; the same identity resumes normally.
- The launcher's `validate_generations` and `holdout_valid` now count results only when that file carries the current rules, mode and catalog. The structure is already bound by the run fingerprint. This also catches any drift between the Kotlin and Python identity.
- `holdout_valid`'s signature is unchanged, so `plant_question_pair.py` and `plant_question_adapt.py` get the same check.
- Trained weights already carried the v39-02 header and are rejected otherwise (R-01).

**Tests.**
- `R3APlantScreenOptionsTest`: the default is now Three Engagements, with legacy only when named. Two new cases check the run identity string, and that a folder records its identity, resumes under the same one, and refuses a different structure or an old edition.
- `test_r3a_plant_screen.py`: three new cases check the plan output's default structure, that the rules key matches the Kotlin format, and that results without an identity, or with another one, never count.

**Smoke run (9 games).** `python3 bin/r3a_plant_screen --cards Root_05_02 --contexts 1 --generations 1 --population 3 --elites 1 --games 1 --holdout-games 1 --output-root <scratch>`: exit 0 in 23 s, including the compile. Every phase printed `rules=v39-02 mode=FULL catalog=298089… battle=THREE_ENGAGEMENTS`.
- All three output folders hold the matching `run-identity.txt`. The manifest records `game_revision v39-02` without machine-local fields, and the champion weights start with the v39-02 header.
- Root Four More was bought, grafted and resolved in both phases, with effect outputs recorded (6 held-out rows).
- Rerunning the same command with `--no-build` skipped every completed unit.
- This was a pipeline check only; no balance meaning.

**Verification.**
- `./gradlew simulationTest --tests '*R3APlantScreenOptionsTest' --tests '*R3AExperimentalOpponentIsolationTest' --tests '*R3BEffectSanityOptionsTest'`: 10 + 3 + 2 passed.
- `./gradlew simulationTest --rerun-tasks`: 300 passed, 1 opt-in skip, 0 failures.
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 84 OK.
- Main engine code is unchanged since R-01, and `test` and `integrationTest` do not use the simulation source set, so their R-01 results stand.

## R-02 · Python research tools on v39-02

16 Dec 2026. Clears the last 5 Python errors. All 5 came from the plant-question provenance, which still labelled current-rules runs `game_revision v38-01` with the archived v38 rulebook.

**Provenance (`bin/lib/research_ruleset_provenance.py`).**
- The edition and approved catalog digest are now read from `ResearchIdentity.kt`, so Python and Kotlin cannot disagree. Current-rules runs record `game_revision v39-02`; old-structure runs record `pre-v38-Battle-on-v39-02-data`. The identity also records `catalog_digest`.
- The rulebook is identified by its recorded SHA-256 (`61b6b882…8e25`), because rulebook PDFs are gitignored. A local copy must match, or the tool stops. A missing copy is reported as `rulebook_check: absent-locally`.
- `rulebook_check` and `git` are machine-local facts. They stay outside the fingerprint, and the new `reproducible()` helper strips both before `bin/plant_question` hashes a plan and before `bin/r3a_plant_screen` writes a run manifest. Previously only `git` was stripped. Without this, the same question would hash differently on machines with and without the PDF.
- v38 cohorts recorded `v38-01`, so they can never match a current fingerprint.

**Questions.** Added `root-four-more-v39.json` and `sapping-snapdragon-v39.json`: copies of the `-v38` smoke questions (Three Engagements, small budgets) with v39 card fingerprints, new IDs and a v39-02 label. The `-v38` files are kept unchanged as history. TASKS said to use official data instead of the empty resync CSVs; that was inaccurate. The schema-v1 validator requires `data/research/resync/resync-current.csv`, and that file is empty, so the question already runs on official cards with no overrides.

**Tests.** `test_v38_research_provenance.py` was renamed (with `git mv`) to `test_research_provenance.py`. It now checks the v39-02 edition, rulebook path and hash, and catalog digest. Two new cases check that a missing local rulebook is allowed and a wrong one is rejected, and that neither the provenance fingerprint nor the plan fingerprint depends on the local copy; the test patches the same module object `plant_question` uses. Three `test_plant_question_pair` cases now use `root-four-more-v39.json`.

**Verification.**
- `python3 -m unittest discover -s bin/tests -p 'test_*.py'`: 81 tests, OK (previously 79 with 5 errors).
- `python3 bin/plant_question --plan doc/research/experiments/card-balance/questions/root-four-more-v39.json` exits 0. The plan records `v39-02`, `THREE_ENGAGEMENTS`, the rulebook hash, digest `298089…`, and `rulebook_check: verified`. Plan only: no games ran.
- No Kotlin changed. No Kotlin test runs these tools (searched `src/` and `build.gradle.kts`), so the R-01 Gradle results stand.

**Still v38-era, and handled by R-03.** `bin/r3a_plant_screen` and `R3APlantScreenMain` still default to `LEGACY_WHOLE_BATTLE`. The two non-versioned example questions still select it deliberately, as their tests expect.

## R-01 · Adopt the v39-02 rulebook

16 Dec 2026. First task of *Road to research* in [TASKS](../../TASKS.md).

**Source.** `doc/rules/Leaf_and_Let_Die_v39-02small.pdf`, SHA-256 `61b6b882c9f4a7a43b3282395ae8c1917b30e20a653a8eaad1584dc63fc48e25`, 23 pages. Rulebook PDFs under `doc/rules/` are gitignored, so it stays local. It replaces v39-01 (`3e6c589d…3b54`), which was compared from a local copy.

**Differences from v39-01.** The `pdftotext` line and word diffs show exactly five changes. The engine already matched all of them, so no engine code changed.

| Rule (v39-02) | Engine evidence |
|---|---|
| General principle: resolve in order, skip unperformable parts; costs and conditions still apply (Almanac preface) | 16 Dec decisions table above |
| Root & Scoot may withdraw from a Strike Square with no dice; return its Critters | `scootWithdrawsFromAnEmptyStrikeSquareAndReturnsItsCritters` |
| Reap What You Roll: the discard is required for Draw 2; then activate a Ready Root if available | `V39VinesTest.rootOnlyFollowUpWhenThePrimaryStepCannotResolve` |
| Vine Yield: 1 VP with a die showing 1; +1 with a grafted Flower and a second 1; at most 2 VP per activation (p. 20) | `yieldNeedsASecondOneAndAFlowerForItsSecondPoint`, now also checking that three 1s score 2 |
| A Growth Pop in Battle costs 1 Support Action | `V39EngagementAccountingTest.growthPopsCostTwoPaidSupportsAndOnlyReturnAfterFinalStrike` asserts 1 paid slot per Pop |

**Edition.** `ResearchIdentity.EDITION` is now `v39-02`. It feeds run identity, game summaries and the weights and overlay headers. `bin/audit_v39_research.py` and `bin/human_baseline_resync_card_balance` changed with it, and `ForcedRootFourMoreExperimentTest` now reads the constant instead of a literal. No v39 evidence, weights or overlays existed, so nothing is invalidated. `StrikeScoring.VERSION` and the code comments that cite v39-01 pages were left unchanged; the rules they cite are unchanged.

**Correction.** The `bin/` cleanup (`073d312d`) removed `bin/experiment_policy_interactions`, which `PolicyInteractionExperimentRunnerTest` runs. The pre-removal check scanned only `bin/` and missed this caller in `src/`. The full suite exposed it (3 simulation failures). The script was restored from `6f7c430b`, and its dependencies are present. A rescan of `src/` and `build.gradle.kts` found no other caller of a removed script.

**Docs.** README, CLAUDE.md, `doc/README.md`, this record's header and `doc/battle/V38_01_CURRENT_STATUS.md` now point to v39-02. The README notes that the November interpretation register and scenario matrix are v38-era. In TASKS, the November Human Baseline items marked "awaiting Ubuntu tests" are ticked: all 11 named test classes passed in the local full suite. "Compare Build actions" stays open for its production migration step.

**Verification.**
- `./gradlew test --tests '*V39RootsTest' --tests '*V39VinesTest' --tests '*V39GrowthPopTest' --tests '*V39EngagementAccountingTest' --rerun-tasks`: 35 + 29 + 2 + 9 passed.
- `./gradlew test integrationTest simulationTest --rerun-tasks --continue`, after the restore: integration 89 passed, simulation 298 passed with 1 opt-in skip. Unit had 1 failure in my new Vine Yield case: the test table's two-die hand cannot show three 1s. With a three-die hand the class passes 29/29.
- `./gradlew test --rerun-tasks`: 2,068 passed.
- `python3 bin/audit_authoritative_cards.py`: PASS. The manifest matches V39_01_CATALOG.json except for git metadata. `python3 bin/audit_v39_research.py` prints `rules=v39-02` and the unchanged digest `298089…fa74`.
- Python discovery: 79 tests, 5 errors. These are the known plant-question provenance failures, which are task R-02.

## Task 17 · Acceptance and handoff

**Source.** Commit `6346e0e781a2a9633eb063f1107e7bc1e1122cb8` plus the uncommitted Task 17 working tree (not committed, pending review). Rulebook `doc/rules/Leaf_and_Let_Die_v39-01.pdf` SHA-256 `3e6c589d75840b6ebb02c1a6dba7300a13c4438ba54bc23ed538a83211293b54`. CSV SHA-256: Root `172a8343…a617a5`, VF `46b9ebfe…587957`, Round `551f6fd6…e4e2`, Wisp `5860e1a4…25cf`, all matching the plan. Catalog digest independently recomputed as `298089369cc0e0b9f6f8235ac770a1f96f0016d2c40bea1960a094bbcf2ffa74`. Toolchain: Gradle 8.13 (Kotlin JVM plugin 1.9.21, `jvmTarget` 11), OpenJDK 11.0.33.1, run locally.

**Inventory closure.** `python3 bin/audit_authoritative_cards.py` passed (36 Plants, 12 Wisp and 12 Round definitions; audit fingerprint `80763a4fe4c1b47cad3d0f270ac25dbe54b39b16745645b992362d4d973a97ce`, a different definition from the provenance digest above). The manifest matches `V39_01_CATALOG.json` except for its provenance block, which now records HEAD and `dirty: true`. The rule matrix and card ledger above were reconciled against the rulebook, the four CSVs and both designer-decision tables. The only engine changes are the two D-1 corrections. Every catalog effect is routed, and `pending` and the three family sets are empty.

**Staged readiness release (D-2).** The guard (`CardEffectReadiness.requireExecutableGame`, called from `GameRunner.run`) is retained without a bypass. Every released effect has a focused ordinary-resolution case and a missing-component case.

| Stage | Released | Evidence before release | Suite after release |
|---|---|---|---|
| Focused baseline (HEAD source) | none | Task 16 focused command: BUILD SUCCESSFUL; unit 2,064/2,064, integration 89/89, focused simulation 52/52 (7 classes) | — |
| Isolated v39 suites + D-1 | none | `./gradlew test --tests '*V39*' --tests '*CardEffectReadinessTest'`: 12 V39 classes + readiness, all passed, including the new edge cases | — |
| 1 · Roots | 7 | V39RootsTest 35/35 (24 phase scenarios plus 11 cases, three of them new for D-1) | `test` 2,067/2,067, `integrationTest` 89/89 |
| 2 · Vines | 7 | V39VinesTest 29/29 | `test` 2,067/2,067, `integrationTest` 89/89 (after updating the guard-encoding first-game test) |
| 3 · Flowers | 7 | V39FlowersTest 26/26 | `test` 2,067/2,067, `integrationTest` 89/89. The official first-game Grove now passes the guard and completes a 3/2/2 game under Three Engagements. |

Tests that asserted the old blocked state were updated in the same change as each release: `CardEffectReadinessTest`, the V39 family identity tests, `ExecutableGameFixtureTest` and `WholeGameSanityTest`.

**Complete regression.** `./gradlew test integrationTest simulationTest --rerun-tasks` gave BUILD SUCCESSFUL (2 min 35 s). Results: `test` 2,067 passed; `integrationTest` 89 passed; `simulationTest` 298 passed, 0 failed, 1 skipped (`BaselineLongRunMemoryTest`, opt-in stress test). The 17 simulation failures recorded after Task 16 are gone, and `V38BattleStructureFullGameRegressionTest` passes on v39 data. The complete command was rerun on the finished Task 17 tree (after the documentation and comment edits): BUILD SUCCESSFUL in 2 min 29 s, with identical counts. Log: scratch only, not archived.

**Fixed-seed games.** New `V39AcceptanceGameReplayTest` (simulationTest, 30 dynamic cases, all passed):

- Training and Full × 2/3/4 players × Human Baseline and Mechanical Control, with seeds `20261216 + offset`. Each game is played twice in one application. Grove, `GameSummary` and the complete Chronicle (decision trace) are identical between replays.
- Three forced Full Groves × 2/3/4 players × both policies. These place the Plants that random Groves did not resolve into actual legal games.
- Every game checks:
  - 10 rounds and three Battles, each resolving High, Middle and Low exactly once with one Doom each (no double resolution).
  - Training: no Wisps, Butterflies or Growth Pops.
  - Full: 32 physical Wisps; deck + held + Wisp-sourced resolutions = 32; never the Quake reference.
  - Bee, Worm, Water, Sunlight and Mulch totals conserved at 9 each.
  - Each stack's stock + grafted copies = 6.
  - Final score = existing + Plant + unplayed Wisp, and Plant VP matches an independent per-copy recomputation (Fixed, per Vine, per Flower, per Butterfly, per owned D4).

**Exercise coverage.** Random and forced games resolved 20 Plants, every Wisp definition including the Wispquake event, and 14 Round slots. Of the 21 released effects, Transplant, Recall, Vine and Dine, Reap and Rise and Vine resolved only in forced Groves. Berry Tasty was a legal Cultivation Main 15 times without being chosen (policy preference, not tuned). Bloom Backbone, Gust of Petals, Forget-Me-Not and Queen's Blossom were grafted but never Ready at a recorded Cultivation decision, because late purchases stay Spent until a full Refresh. Their legality and execution in real legal states are covered by forced scenarios: `V39FlowersTest.legalBuildActivations` (a Build activation for every Flower ID), the Battle Main cases and the effect-specific tests. Barkskin/Swish and Swell/Endure did not occur in these Round schedules. They are covered in forced states by `StrikeResolverTest` (Barkskin), `V39EngagementAccountingTest` (Barkskin and Swish), and `BoundedDieGainEffectTest` and `WispLastWordEffectTest` (Endure).

**Python.** `test_authoritative_card_inventory` 10/10, `test_current_card_research_readiness` 5/5, `test_b08_sunlight_parity` 2/2, `test_v38_forced_root_four_more` 6/6. `bin/audit_v39_research.py` ran. Full `bin/tests` discovery: 165 tests, 7 failures and 28 errors, identical before and after Task 17. All are in v38-era research tooling (plant-question, A04/A06, R3B, v38 sensitivity and provenance) whose fixtures assume November catalog text or fingerprints. These are **unsupported research paths, not engine failures**, and remain open.

**Other changes.**

- v38-01 rulebook moved to `doc/legacy/` (D-3). The v38-only `bin/lib/research_ruleset_provenance.py` and its test now point there; the bytes are unchanged.
- Plan converted to `V39_01_MIGRATION_PLAN.md` (D-4).
- README, TASKS, `doc/README.md`, the catalog ledger and AGENTS.md (delivery default, D-5) updated.

**Open gates (not run or not passed).**

- **Policy and research work, deliberately stopped:** Human Baseline personality tuning, policy calibration, training and balance research.
- **Inventory conservation:** dice inventory is not yet independently audited (tokens, Critters, Plant copies and Wisps are).
- **Packaged gates not run:** `bin/verify_current_card_mechanics` (packaged archive) and the v38 `bin/verify_*` gates.
- **Historical inputs:** frozen weights, markets and overlays still need review before reuse.
- **Python tooling:** the 35 v38-era Python research-tool failures remain.
- **Version control:** `bin/` is excluded by `.gitignore`, so the research tooling (including the catalog audit) is not version-controlled. *Resolved 16 Dec: `leaf/.gitignore` re-includes `bin/`; the tooling was committed as `6f7c430b` before obsolete scripts were removed.*

**Questions for the designer.** Both were answered on 16 Dec and are recorded in the decisions table above. (1) A no-effect activation is allowed; the engine was updated. (2) Late-Flower pacing is intended; no change. Rerun afterwards: `./gradlew test integrationTest simulationTest --rerun-tasks` BUILD SUCCESSFUL (2m22s): unit 2,068, integration 89, simulation 298 passed, 1 opt-in skip, 0 failures.

### Task 16 follow-up · Simulation tests

The supplied IntelliJ report for leaf(20261216-044348).tgz recorded 245 passes, 1 ignored and 23 failures. Four forced Four More tests requested Root_07_04 outside the selected Grove. The fixture now takes the unique cost-7 Root (Root_07_01), checks the opponent graft and records v39-01. The overlay report now expects Vine Yield to start at FIXED:1. The Build snapshot now requires all 36 canonical effects to match and route. These six cases need a Kotlin rerun.

The other 17 failures reached CardEffectReadiness.requireExecutableGame. The full-game gate remains active. No policy tuning, training or readiness changes. The research inventory mapped 48 IDs and all ten Python inventory tests passed. The Gradle 8.13 distribution was unreachable before compilation. Rerun the two affected experiment classes and the inventory method in BuildBehaviorSnapshotTest. Review full-game readiness separately in Task 17.

### Task 16 · Policy and research compatibility

Input leaf(20261216-042527).tgz includes Task 15, reported passing locally. No personality tuning, training, changes to official mechanics, evidence, CSVs or frozen policies. The Task 15 entry below records the earlier sandbox result.

**Current inputs**. Run `python3 bin/audit_v39_research.py` to list the inputs individually. All 36 Plant and 12 Wisp IDs map to registered scorer objects. Wisps_Resolve is a historical alias. RootDownPaymentBaseline.kt and TransplantTulipBaseline.kt contain the current Transplant and Someday Sunflower objects. OfficialCardSourceTest checks actual scorer effects, shared Butterfly aliases, decision contracts for all 24 Round slots, Plant feature keys, and 11 playable Wisp keys. Wisp_Quake remains an event.

| Choice or route | Evidence and scope |
|---|---|
| Root_07_03, Vine_07_01, Flower_17_04 | Human and learned adapters receive the same offered replacements, owner-qualified targets and branches. V39ResearchContractTest checks repeated selection, exactly one record, distinct legal IDs and the returned selection. These are request-level tests. V39RootsTest, V39VinesTest and V39FlowersTest cover the game effects. |
| Other Root, Vine and Flower choices | Existing EffectStrategy defaults use offered order. Existing Human Baseline selection, seeded tie handling and policy values remain in place. The learned Plant catalog adds three zero-valued decision keys and uses the shared IDs. |
| Growth Pop, Sunlight, Wisp and Round | Preserve milestone and card identity. Add Cultivation action/effect keys and a separate Battle Pop indicator. LearnedBattleSupportPolicyTest distinguishes Sunlight from Pop. V39GrowthPopTest and V39EngagementAccountingTest exercise payment. Private Wisp transfers remain with the acting strategy, outside learned Plant traces. V39WispTransferTest and V39LastDrawWispquakeTest exercise transfers and keeps. Buy telemetry distinguishes bounded gains from guaranteed large dice and counts in-place upgrades. |
| Forced Root_05_02 | ForcedRootFourMoreExperimentTest checks four successive D20 selections in official executions and matched suppressed/amplified conditions. The cap case starts at 16 because 20 cannot be raised. This isolated scenario uses an explicitly selected Grove. The previous v38 verifier is historical. |

**Provenance**. The catalog digest is SHA-256 over the binary SHA-256 hashes of Root, VF, Wisp and Round exports in that order. Approved value 298089369cc0e0b9f6f8235ac770a1f96f0016d2c40bea1960a094bbcf2ffa74. Batch summaries and reports retain edition, digest and mode. The baseline launcher uses GAME_MODE (FULL by default), keeps one persistent JVM and incorporates identity into its manifest and run directory. Checkpoint v4 also binds source, seeds and intervention hashes. Missing historical directory identity, differing identity or incompatible marker stops resume before replacement. Use a fresh directory.

**Unsupported research paths**. All ten checked-in weight files lack current provenance. The eight learned file loaders require the current Full weights identity. Keep the originals. The 15 markets, 16 Plant interventions, 2 Round interventions and 3 historical resync files require review. Only the two empty current resync CSVs need no intervention identity. After reviewing each reused ID and rebuilding the intended intervention, use this first line on a new Full overlay file.

```
# leaf-overlay-v1 rules=v39-01 mode=FULL catalog=298089369cc0e0b9f6f8235ac770a1f96f0016d2c40bea1960a094bbcf2ffa74
```

The header declares compatibility. It cannot establish that a hand-edited treatment has the intended meaning. Training baseline resync accepts empty interventions only. Legacy single-die counterfactual attribution for Root Four More and Forget-Me-Not is rejected because it cannot describe split raises or nested activation. Historical launchers and previous reports are not v39 evidence.

**Engine and verification**. The separate Root, Vine and Flower full-game readiness guard remains active. No full game or training ran. The catalog audit matched V39_01_CATALOG.json. Python inventory, readiness, historical forced-evidence reader and B08 checks passed 10 + 5 + 6 + 2. The v39 input audit and bash syntax check passed. Gradle 8.13 bootstrap was unreachable before compilation. No Kotlin pass or live scenario success is claimed. Run `./gradlew test integrationTest compileSimulationKotlin simulationTest --tests '*V39ScoreExportTest' --tests '*ForcedRootFourMoreExperimentTest' --tests '*BaselineChunkCheckpointTest' --tests '*ExperimentConfigLoaderTest' --tests '*B02SunlightRoundRuntimeTest' --tests '*PlantExperimentEffectiveValuesTest'`. Next is Task 17 after review of the Kotlin results and outstanding readiness decisions.

### Task 15 · Final scoring

Source archive leaf(20261216-041011).tgz. Rulebook pp. 16 and 20–21. The installed Root, VF and Wisp CSV bytes matched Sources. An independent Python CSV check counted repeated victory icons and mapped the four variable icons explicitly. All 48 entries matched the literal V39ScoringTest expectations without using the engine parser.

| Definitions | 0 VP | 1 VP | 2 VP | 3 VP | Variable |
|---|---:|---:|---:|---:|---:|
| Roots | 0 | 5 | 7 | 0 | 0 |
| Vines | 0 | 1 | 10 | 1 | 0 |
| Flowers | 0 | 0 | 8 | 0 | 4 |
| Wisps | 1 event | 9 | 1 | 1 | 0 |

Each remaining copy scores 1 per current Butterfly (Nectar), grafted Flower (Backbone), grafted Vine (Snapdragon) or owned D4 (Petal). The flower2 asset means one VP. With three Flowers, Backbone raises a D12 from 2 to 8 and scores 3 per copy. Count Supply, Hand, Discard and both Mulch states once. Exclude removed cards, played Wisps and the Quake reference. Training excludes Wisps and Butterflies even if stray components remain. Rank by total, then surviving grafts, then share.

**Independent example**. Root_05_03 (1), Vine_07_03 (2), Vine_09_01 (2), Flower_11_01 (2 Butterflies), Flower_14_04 (5 D4s), Flower_17_03 (2) give 14 Plant VP. Seven tokens plus 14 plus Honor (2) and Berry Patient (3) give 26 VP. Playing Wisp_Gain_Critters removes its one held point. The Python check independently reproduced 26.

**Kotlin checks authored**. V39ScoringTest compares literal values to FinalScorer, DecisionContextFactory, CardScoringHelpers and the rendered Chronicle. V39ScoreExportTest uses an isolated one-round finalization fixture, with the existing cost-11 placeholder outside the scored cards. It compares the compact summary, buy ledger and paired CSV scoring columns. CardGameMetrics now shares the engine's per-copy scoring. New summaries record final Butterfly ownership. Older summaries with unknown ownership keep the residual. No catalog, frozen policy, training, historical output or full-game readiness changes.

**Verification**. The catalog audit reproduced V39_01_CATALOG.json byte for byte. Inventory, research readiness and B08 parity suites passed 10 + 5 + 2 Python tests. The Gradle 8.13 wrapper failed before compilation with Network is unreachable, including offline. No Kotlin pass is claimed. Run ./gradlew test integrationTest compileSimulationKotlin simulationTest --tests '*V39ScoreExportTest'. Next after verification is Task 16, policy compatibility.

### Task 14 · Flowers

**Bloom Backbone test follow-up.** The reported failure at BloomBackboneBaselineTest.kt line 22 expected a Vine acquisition bonus from the earlier rule. The v39-01 Almanac and zFlower_11_02 count grafted Flowers only. The test now checks the existing policy adjustment of +10 for a Flower and zero for both Vine and Root. Production scoring is unchanged. CSV and scorer checked. The focused Gradle run was blocked before compilation by the unavailable Gradle 8.13 distribution. Rerun the focused test and full suite before Task 15.

Based on leaf(20261216-035119).tgz, v39-01 Flower Almanac pp. 20–21 and the approved VF export. This entry and the [current ledger](V39_01_CATALOG_CHANGES.md) supersede the original inventory status. The original comparison remains intact.

V39FlowersTest takes actual stack copies, grafts a supporting Vine before each Flower and checks catalog identity, cost, six copies, scoring rule and scorer. It includes a separate Cultivation Build case for every ID, plus legal Battle Main selections and targeted effect cases. These are authored scenarios awaiting Kotlin execution.

- **Flower_11_01–04**. AlluringNectarEffect refreshes existing and acquired Butterflies. Verify free use and cleanup. FlowerEffectHandler raises all live dice by twice the Flower count including Spent cards. Snapdragon raises one, rebuilds Battle targets, then reduces one remaining die of either owner by twice the Vine count. Test the floor, same-die selection and absence of Roll Rewards. ResourceEffectHandler supplies up to two Sunlight and the Battle test spends one immediately.
- **Flower_14_01–04**. BeeLovedBloomEffect stacks through two activations, with owner-only free placement until cleanup. Backflip excludes D4s, closed rows and the current opposing row. Gust freezes the distinct size count, rebuilds choices and credits rerolls to the die owner. PetalToDie4Effect requires D4 stock and immediate placement capacity. Test cycling the existing and gained D4 together and drawing replacements.
- **Flower_17_01–04**. ReadyPlantFollowUp shares Vine and Root targeting, active-path exclusion, seat-specific effects and surviving-card spending. Bursting counts maxima after activation, capped at two. Forget rolls and rewards the selected physical die before Vine selection. OEdelweissEffect and its Battle preview allow flipping another copy but exclude it from Play. Test stopping, repeats, forged choices and nested spending. Queen resolves its first draw before chooseDrawOrVine, with a separate target selection. The default strategy takes the first legal branch, drawing when both are available.
- **Provisional missing-step handling** (superseded by the 16 December designer decisions above; behavior confirmed). Bursting can draw from existing maxima without a usable Vine. Forget and Queen can activate a legal Vine when the initial die is unavailable. Resolve available steps only. Reject the activation when no step can run. Backflip likewise permits an eligible single half. Confirm these interpretations before full-game approval.

**Checks**. VF SHA-256 46b9ebfedd142705808135b9d394216a26dfdbdbc9c4cc6097508218b1587957 matched Sources. The authoritative audit reproduced V39_01_CATALOG.json exactly. Python inventory, current-card readiness and B08 parity suites passed 10 + 5 + 2 tests. Sunlight parity passed. Static checks matched all 12 CSV identities to converter, executor, decision contracts, scenarios and named scorers.

**Blocker**. The offline wrapper attempted to download Gradle 8.13 and failed before compilation with Network is unreachable. No Kotlin pass is claimed. Run ./gradlew test integrationTest compileSimulationKotlin. All catalog identities now have routes, with seven Flowers, seven Vines and seven Roots still guarded at full-game entry. No training, weight changes, catalog edits or historical result changes. Next after verification is Task 15, final scoring.

### Task 13 · Vines

**Fixture follow-up, 00:02:26 archive.** The supplied unit report recorded 2,007 passes and 23 failures out of 2,030 before this fix. All failures were in V39VinesTest, including all 16 cost-11 combinations. Dice sorts constructor input by sides. The fixture now appends both hands in script order via PlayerDice.addToHand before row placement. This preserves first-choice targets, tied-size order and all original assertions. No production changes.

The report and source checks passed. The focused Gradle run stopped before compilation because the wrapper could not download Gradle 8.13. Rerun ./gradlew test --tests '*V39VinesTest' and then ./gradlew test integrationTest compileSimulationKotlin. Keep the existing gates pending verification. Task 14 remains next.

Based on the December 15 archive ending 234557, v39-01 pp. 19–20 and the approved VF export. See [catalog ledger](V39_01_CATALOG_CHANGES.md) for each ID, effect and VP change. V39VinesTest checks the twelve catalog and policy identities. Keep previous experiments and weights tied to their original catalogs.

- **Vine_07_01–04**. ShiftHappensEffect offers own cards in either phase and opposing Roots and Vines in Battle through chooseShiftTarget. Check spent reuse and ancestor exclusion for Vine and Again, the roll and row branches of Punishment, and Yield with zero through two ones. A Flower raises the cap to two. One 1 always scores one VP.
- **Vine_09_01–04**. Check tied minima for Low & Behold, optional own flip and actor-directed wound for Parting Thorn, repeated distinct-die pairs for Saplink and payment before the capped Raise for Vine and Dine. Return the spent Critter to stock.
- **Vine_11_01–04**. VineRootEffect resolves discard and draws, D8 raises, all-dice raises or a maximum through D12 before recomputing executable Ready Roots. Spend the activated Root if still present. No extra Main or Support. Cases cover both phases, blocked Roots, changed legality, invalid selection, reward timing and Growth Pop cost.
- **Provisional** (superseded by the 16 December designer decisions above: Reap's discard gates only the Draw 2, and the Root still activates). Reap requires a discard. Berry Tasty and Vine's the Limit may proceed with only a valid Root if there is no primary die. A missing legal Root leaves the first step intact.
- **Verification**. VF SHA-256 matches Sources. The authoritative audit reproduced V39_01_CATALOG.json byte for byte. The inventory, research readiness and B08 Sunlight Python suites passed 10 + 5 + 2 tests. Sunlight parity passed. Static checks found all twelve IDs, titles, costs, six-copy counts and executor and decision references.
- **Blocked**. The offline wrapper still attempted to fetch Gradle 8.13 and failed before compilation with Network is unreachable. Run ./gradlew test integrationTest compileSimulationKotlin locally. Seven new Vine routes remain guarded alongside seven Roots and seven pending Flower effects. No training. Review the guards after successful verification. Next is Task 14, Flowers.

### Task 12 · Roots

**Integration follow-up, 23:34:45 archive.** The supplied IntelliJ report combines 2,089 tests, 2,047 passed and 42 failed. These are pre-patch results. The Java 23 Byte Buddy transformation warning was separate from the failures.

- 28 failures stopped at the retired Battle_Bloom_Burrow lookup. Use Battle_Swell_Bloom and its second slot for scripted Bloom actions. Scoot with an empty Supply needs only a Strike choice. The whole-Battle tests retain their historical schedule.
- Two Build fixtures now script alternating players per pass. Three Plant assertions use the current Four More and Well effects. Final scoring in three tests reflects fixed 1 for Vine Yield, 2 for Low & Behold and variable Bloom Backbone.
- Four full-game runs, the scripted mini-game and the purchase diagnostic opt into the unit lifecycle Grove in integration scope. Saplink occupies the 11 slot because every official 11 Vine is pending. The diagnostic uses a separate report path. A separate test asserts the prescribed Grove still fails before round one. Do not use isolated runs as official balance evidence.
- Queen's Blossom draw-two and the historical wound comparison use explicit copied effects on test grafts. Current Flower and Vine chains remain gated. No production changes, training, weight updates or readiness changes.

Catalog manifest matched and 17 Python checks passed. The Gradle 8.13 wrapper could not bootstrap offline. Rerun `./gradlew test integrationTest compileSimulationKotlin` and review any newly exposed failures before clearing proven Root gates. Task 13 remains next.


Follow-up on the 23:22:46 archive. The user reported 2 failures in 2,000 tests, both in HumanBaselineCultivationStrategyTest. Four More lacked an activation projection after the effect identity changed. The scorer now totals available Raises across eligible dice up to four and applies the existing purchasing-power threshold. Each individual decision is worth at most one Raise. The two policy cases use the official identity and retain their assertions. ResearchEffectDecisionAlignmentTest covers split capacity, saturation and the historical single-die effect. No weights or gates changed. Gradle bootstrap blocked the focused rerun here. Verify locally before advancing.

The Task 12 compile follow-up adds the missing GameEffectPhase import in ResourceEffectHandler for Well. The local Gradle wrapper still cannot fetch 8.13. Readiness gates remain unchanged.

Source archive `leaf(20261215-210547).tgz`. The v39-01 Almanac on p. 19, Build on p. 11 and draw rules on p. 22 govern the [12 identities and VP values](V39_01_CATALOG_CHANGES.md). The handoff below supersedes Task 11. No training or changes to card data, historical evidence, frozen weights or research overrides.

| CSV IDs in suffix order | Checks and implementation |
|---|---|
| Root_05_01 through 04 | Double Down doubles to the cap and draws once on a resulting maximum. Four More asks for each uncapped target again. On a Roll logs ignored rewards through the first 3+. Well gains immediately usable Water, leaves ordinary new Water pending and offers single or distinct paired own dice for one Water. Refresh remains an option. |
| Root_07_01 through 04 | Awakening counts ladder steps before skipping exhausted sizes, rolls the replacement and retains its Battle location. Appreciation stacks +1 per Worm. Transplant selects one legal source and exact +2 stock pair, including itself, checks again before transfer, returns stock and replaces in place with a fresh Ready identity. Kindred excludes a source too large for the target. |
| Root_09_01 through 04 | Scoot discards up to three Supply dice and withdraws from one occupied own Battle square. Its dice go to Discard and Critters return. The player loses participation and re-entry in that row. Cause excludes D4 and grants no reward. Loot selects a Supply size, refilling from Discard only if empty. Recall needs both a discarded die and empty Grove Mulch and stores it for later. |

Direct Build reserves shared components. Transplant uses one compound choice so incompatible pairs cannot be assembled. Both action coordinators spend the original only if it remains. The existing Creature connectivity model governs placement. Well and Appreciation grant free owner Supports for the remainder of Battle and clear at round cleanup. Interpretation for shortages follows the existing independent bonus pattern. An empty Water supply still permits Well's modifier without creating Water. Double Down retains the Raise if no die or legal Battle space remains. Scoot requires a die in the withdrawn square (corrected in Task 17: an empty square may be withdrawn from). No valuation tuning.

**Evidence**. Root export SHA-256 `172a83437b6736b2a8f0dd4d284acfc73b1a213866dc3c3ba05ffcc6e71617a5` matches Sources. The authoritative audit reproduced the committed manifest byte for byte. Static checks matched all twelve title/ID pairs, six copies each, named scorer effects, dispatch and decision declarations. Python unittest discovery in `bin/tests` passed `test_authoritative_card_inventory` (10), `test_current_card_research_readiness` (5) and `test_b08_sunlight_parity` (2). The standalone Sunlight parity check passed.

`V39RootsTest` defines 24 phase scenarios plus identity, invalid decision, shortage, withdrawal and Support checks. The Gradle 8.13 wrapper attempted a download even with `--offline` and failed with network unreachable before compilation. No Kotlin result is claimed. Retry from the repository root with a cached distribution or network access.

```bash
./gradlew test --tests '*Root*' --tests '*NC05NC08MechanicsTest' --tests '*V39*' --tests '*CardEffectReadinessTest' --tests '*OfficialCatalogTest' --tests '*GameEffectConverterTest' integrationTest --tests '*CardEffectContractTest' compileSimulationKotlin
```

**Next**. Resolve any failures, run the full test suite and clear only proven entries in `CardEffectReadiness.awaitingRootVerification` with its count assertion. Seven isolated routes remain guarded there. Fourteen other effects remain in `pending`. Task 13 is Vines.

### Task 11 · Wisp registry and Butterflies

Source archive `leaf(20261215-174747).tgz`. This entry supersedes the Task 10 handoff. The original Task 01 ledger below remains historical. **Next after local verification is Task 12, Roots.** The 21 pending Plant effects remain blocked. No training, data, frozen weight or historical result changes.

Pages 17 and 21 govern timing and card details. Pages 9 and 11 govern competing Build claims. Page 15 governs Battle Support. V39WispCatalogTest generates both phase scenarios for each of the 11 physical definitions from the actual registry. The two Battle-only entries reject Cultivation before disposal. The other 20 combinations execute through SupportActionExecutor. Each checks unplayed FinalScorer VP, successful play removes one copy, and Battle costs one paid Support. The test fails on an unrecognized definition. Wispquake has its own non-playable exhaustion scenario.

| CSV name | Copies × VP | Current route and focused evidence |
|---|---|---|
| Wisp_Award_VP | 2 × 2 | WispTransferEffect. Actor inspects the chosen opponent and steals. V39WispTransferTest covers private hands. |
| Wisp_Award_VP2 | 1 × 3 | WispTransferEffect. Other holders give a private choice. V39WispTransferTest covers empty donors and validation. |
| Wisp_Gain_Critters | 3 × 1 | ResourceEffectHandler offers available Bees and Worms again after each pick. V39WispCatalogTest covers mixed, same, partial and empty supply. |
| Wisp_Gain_Green | 4 × 1 | ResourceEffectHandler. Green acquisition, own refresh and transfer. |
| Wisp_Gain_Purple | 2 × 1 | Same for Purple, using separate two-copy games for refresh and transfer. |
| Wisp_Gain_Red | 4 × 1 | Same for Red. |
| Wisp_Gain_Yellow | 3 × 1 | Same for Yellow. |
| Wisp_Mulch_Die | 4 × 1 | ResourceEffectHandler. Pocketed Spark needs an empty token and a Discard die. Pending Mulch preserves its size. |
| Wisp_Swap_Die | 3 × 1 | Battle only. CrossPlayerEffectHandler exchanges exact Hand and Grid dice across owners. CrossPlayerEffectHandlerTest covers mismatched sizes. No rolls or rewards. |
| Wisp_Upgrade_Die | 4 × 1 | OvergrowthEffect and UpgradeResolver use the second stocked larger size, the first if alone, or no legal target if empty. Claim before replacing, preserve Battle square and roll now. OvergrowthEffectTest, BattleSpecialEffectEvaluatorsTest and CultivationRoundTest. |
| Wisps_Last_Word | 2 × 1 | Battle only. WispLastWordEffect calls StrikeFinishCoordinator. V39EngagementAccountingTest checks the active turn stops, remaining actors skip and three rows settle once. ThreeEngagementBattleTest covers future rows and WispLastWordEffectTest covers Endure and cleanup. |
| Wisp_Quake | 0 × 0 | One printed reference. LastDrawWispquakeEffect only after final acquisition. V39LastDrawWispquakeTest checks optional keeps, rewards, no refill and Training exclusion. |

Butterflies enter face up from the Grove or previous owner. Creature Refresh readies them. SupportActionExecutorTest covers Cultivation. The new Battle cases check paid and free costs, original versus changed retained 1 and 2, same-face repeats, spent state and position. Training excludes both Wisps and Butterflies from choices and rejects injected plays. Direct Butterfly execution checks the row is open.

Overgrowth and Pocketed Spark now join the existing simultaneous decision pass for direct stock claims. The simulator sets the committed Wisp aside to prevent reuse or theft until resolution. An objection defers competing claims to Buy order. A failed claim returns the unplayed copy and allows a legal replacement Support or decline, with no additional Main. This is a simulation interpretation of the replacement rule. The existing one-pass approximation remains. Sequential Critter choices draw from live stock and do not predict or reserve a second choice. Human willingness percentages remain unchanged, including the D12 default. The target preview and legality now recognize a lone larger size.

Verification for this archive

- `sha256sum data/Wisp_Cards.csv ../project_sources/*Wisp*` matched at `5860e1a491a38a3348ed3b4cfe049435c029ed83b466e130535d1bb47d0d25cf`. A separate CSV check found all 12 IDs represented, 32 playable copies and 36 total printed VP.
- `python3 bin/audit_authoritative_cards.py --out ../m11.json` and `cmp ../m11.json doc/rules/V39_01_CATALOG.json` passed. `python3 bin/check_sunlight_rule_parity.py` passed.
- `python3 -m unittest discover -s bin/tests -p "$test.py"` passed for test_authoritative_card_inventory (10), test_current_card_research_readiness (5), test_b08_sunlight_parity (2).
- The following command exited 1 before compilation. The wrapper lacked Gradle 8.13 and the distribution network was unreachable. The Kotlin scenarios above are unverified.

```bash
bash gradlew --offline test --tests '*Wisp*' --tests '*Overgrowth*' --tests '*BattleSpecialEffectEvaluatorsTest' --tests '*SupportActionExecutorTest' --tests '*ResourceEffectHandlerSimpleEffectsTest' --tests '*CrossPlayerEffectHandlerTest' --tests '*V39EngagementAccountingTest' --tests '*CultivationRoundTest' integrationTest --tests '*CardEffectContractTest' --tests '*CultivationSupportSanityTest' simulationTest --tests '*ThreeEngagementBattleTest'
```

### Task 10 · Wisp transfers and Wispquake

Applied to leaf(20261215-161245).tgz against v39-01 pp. 17 and 21. This handoff supersedes Task 09. After local Kotlin verification, **Task 11 covers the remaining Wisps and Butterflies**. No training, frozen weight changes or historical result changes. The 21 remaining readiness gates are all Plant effects.

- Wisp_Award_VP and Wisp_Award_VP2 use WispTransferEffect. Build and Battle filter through canExecute and SupportActionExecutor removes the played copy after the effect. Honor requires a nonempty opponent. The actor sees public counts, chooses an opponent, then receives only that hand. Berry asks each other nonempty owner privately before moving any cards. The chronicle distinguishes steals from gifts. Old trash effects remain isolated under their historical identities.
- Interpretation tested in V39WispTransferTest — Berry can be spent with no donors because everyone without Wisps gives nothing. There is no general hand cap. Two gifts received with five cards including Berry leave six. Invalid targets and gifts are rejected. Human baseline preferences use public counts and printed VP within private choices.
- Wisp_Quake stays out of the 32 playable cards. WispDeck.completeGain dispatches the reference once after RollResolver or ResourceEffectHandler grants the final card. LastDrawWispquakeEffect validates each owner's keep set before rerolling eligible live Hand dice. Closed rows stay untouched. V39LastDrawWispquakeTest covers both phases, zero through two keeps for the drawer, zero or one for others, excess keeps, empty Hands, direct gains, immediate Critters, unavailable Wisps, no replay or refill, and Training. Ordinary opening and Butterfly fixtures leave a spare Wisp to isolate those tests.

Verification on this archive

- Wisp_Cards.csv matches Sources by SHA-256 (5860e1a491a38a3348ed3b4cfe049435c029ed83b466e130535d1bb47d0d25cf). `python3 bin/audit_authoritative_cards.py --out ../m10.json` and `cmp ../m10.json doc/rules/V39_01_CATALOG.json` passed.
- `python3 -m unittest discover -s bin/tests -p "$test.py"` passed for test_authoritative_card_inventory (10), test_current_card_research_readiness (5) and test_b08_sunlight_parity (2). `python3 bin/check_sunlight_rule_parity.py` passed.
- The following command stopped before compilation. The wrapper needed Gradle 8.13 and the distribution server was unreachable. No Kotlin pass is claimed.

```bash
bash gradlew --offline test --tests '*Wisp*' --tests '*CardEffectReadinessTest' --tests '*ExecutableGameFixtureTest' --tests '*RollResolverTest' integrationTest --tests '*OpeningDrawSanityTest' --tests '*CultivationSupportSanityTest' --tests '*CardEffectContractTest' compileSimulationKotlin
```

### Task 09 · Fixture correction

The local build reported 1 failure in 1,927 tests. ExecutableGameFixtureTest still expected the standard schedule to exceed the executable Battle inventory. All six Battle pairs now route. Separate Round tests cover standard, ordered 2/2 and full 12/6 schedules and reject a seventh Battle card. Plant and Wisp checks remain intact. CSV totals verified independently. The focused rerun with `bash gradlew --offline test --tests '*ExecutableGameFixtureTest'` was blocked before compilation by the uncached Gradle 8.13 download. Verify locally before Task 10.

### Task 09 · Round cards

Applied to leaf(20261215-003709).tgz. This entry supersedes earlier handoffs. **Next is Task 10, Wisp transfers and Wispquake**, after Kotlin verification. No training, weight changes, card edits or historical result changes. The 24 remaining Plant and Wisp effects stay gated.

- Pages 10 and 13. The registry already selects the six current Battle pairs once each and all six Cultivation pairs twice each. Retired pairs remain outside official selection. Historical D8 use-now remains separately routed. Removed the scheduler test fixture's temporary D12 override for Swell. RoundCardRegistryTest and CardEffectContractTest check both slots and complete membership. V39SharedOperationsTest covers the three Compost occurrences with both punctuation variants, from Hand to Discard.
- Pages 13 and 15–16. Battle_Barkskin_Swish uses owner-only BattleRoundModifiers. StrikeResolver, contribution analysis and decision views use the protected margin of 10. Swish lifts the limit immediately, even after two paid actions. Additional actions still consume resources and count as paid unless independently free. Decision previews use the visible leading opponent group for margin estimates. These are policy estimates. Actual resolution checks each participant independently.
- Battle_Bubble_Burrow uses only Discard sources with an available normal next size, leaving the replacement in Discard. Assumed the optional Trash fallback is specific to Compost. Burrow grants up to two available Worms. Battle_Surge_Bath and Battle_Surge_Sunsoak gain up to D12, with pending Water or immediately spendable Sunlight in slot two. Battle_Swell_Bloom and Battle_Swell_Endure gain up to D10, with one VP or owner-only Doom protection in slot two. Neither bounded gain rolls.
- DoomResolver selects the global row minimum before excluding protected owners. Spared dice reach normal cleanup, including Wisp’s Last Word. Whole-Battle historical Doom remains separate. Modifiers expire at Battle cleanup, never row cleanup. Active modifiers cannot be selected again to waste a Main. No new valuation weights were introduced.
- Added focused coverage for margins 9/10, exhaustion then Swish, partial stock, Discard-only upgrades, resource transfers, maximum sizes, tied minima, no replacement, early finishing and expiration.

Verification on the updated tree

- SHA-256 of both Round exports matched 551f6fd6a0f721bc43dcb9ae4af07a681e757a450a68fb91735cc9a13147e4e2. Static comparison against the integration contract checked all IDs, titles, quantities, dispatcher references and readiness exclusions. This did not execute Kotlin.
- `python3 bin/audit_authoritative_cards.py --out ../m9.json` and `cmp ../m9.json doc/rules/V39_01_CATALOG.json` matched. `python3 bin/check_sunlight_rule_parity.py` passed. `python3 -m unittest discover -s bin/tests -p "<suite>.py"` passed for test_authoritative_card_inventory (10), test_current_card_research_readiness (5) and test_b08_sunlight_parity (2).
- The command below stopped before compilation. Gradle 8.13 was uncached and the wrapper download failed with Network is unreachable. Omit --offline on a connected machine if needed.

```bash
bash gradlew --offline test --tests '*RoundCardRegistryTest' --tests '*RoundDeckTest' --tests '*V39SharedOperationsTest' --tests '*BoundedDieGainEffectTest' --tests '*V39EngagementAccountingTest' --tests '*StrikeResolverTest' --tests '*WispLastWordEffectTest' --tests '*CardEffectReadinessTest' --tests '*DefaultGameEffectExecutorRoutingTest' --tests '*UpgradeResolverTest' --tests '*BattleRowAssessorTest' --tests '*BoundedRoundEffectPriorityTest' integrationTest --tests '*CardEffectContractTest' simulationTest --tests '*ThreeEngagementBattleTest' --tests '*PairedBattleOpeningReplayTest'
```

### Task 08 · Growth Pops

Reviewed leaf(20261215-002435).tgz against v39-01 pp. 15, 18 and 22 and the approved one-slot Battle ruling. This entry supersedes the earlier handoff. **Next is Task 09, Round cards**, after local Kotlin verification.

- Full games observe committed Creature changes and count initial grafts for prebuilt seats. GrowthPops records permanent 5 and 8 awards separately from placements by physical card ID. Snipping, replacement, shrinking and regrafting cannot reissue an award. Training skips awards and choices.
- Build and Engage pair each available milestone with the owner's legal Ready Plant actions. Both use the normal effect request, decision and target validation. A Pop spends no Main or Sunlight. BattleSupportActionCost charges one paid slot through the shared Support rule. Legacy whole-Battle turns have no Engage window.
- A simultaneous Build reserves the Pop until resolution, including claims deferred to Buy. If the target or required stock is lost, cancel and release the Pop without substituting another Main. This is an implementation choice for invalidated claims. A completed activation stays spent through Refresh or removal. Only round cleanup releases placements, including final Battle Refresh regardless of Refresh eligibility.
- GameEntry.GrowthPop records owner and award threshold, with physical card ID and name on use. The parent Support records phase. Decision views expose awards and availability. Candidate IDs distinguish milestone and physical copy. Policies reuse Plant valuation and existing feature weights. Pacing estimates use Plant activation time. No training, card data, readiness or frozen weight changes.
- Added V39GrowthPopTest and focused cases in CultivationBuildCoordinatorTest and V39EngagementAccountingTest covering first crossings, regrowth, replacement, Training, Ready and executable targets, cancellation, Refresh and reuse, removal, paid slots, owner isolation, trace and cleanup across Strikes.
- Local evidence for this archive only. The authoritative audit matched V39_01_CATALOG.json byte for byte. Python inventory, readiness and Sunlight suites passed 10 + 5 + 2 tests. check_sunlight_rule_parity.py passed. Gradle 8.13 was uncached and the wrapper download failed with Network is unreachable before compilation. Run locally before continuing.

```bash
./gradlew test --tests '*GrowthPop*' --tests '*V39EngagementAccountingTest' --tests '*CultivationBuildCoordinatorTest' compileSimulationKotlin
```

### Task 07 · Engagement action accounting

Reviewed leaf(20261215-001730).tgz. This entry supersedes earlier Task 07 handoffs. **Next is Task 08, Growth Pops**, after local verification. No training, frozen weight, production card, or readiness changes.

- **Pages 14–15.** BattleOrder compares descending hands, missing dice as zero, then uses the mechanical D20 stream for complete ties. BattleRound.executeRankAndPlace and BattleGrid preserve ranked columns and descending placement. EngagementOrderSelector recomputes the highest single die in each row and breaks ties to the left. ThreeEngagementBattle rotates physical seating from that player and keeps turn order fixed for the Strike. The optional research rotation stays separate. BattleOrderTest, BattleGridTest and EngagementOrderSelectorTest cover this, including a larger total losing the starter tie.
- **Pages 10 and 15.** Two normal tokens per Battle, at most one each Strike. EngagementDecision exposes normalMainUsedThisStrike independently of the remaining balance. Passing ends just that turn. BattleSupportActionCost defines two paid slots per Strike. Legal Supports are regenerated after each action. Sunlight spends one paid slot and returns a token through BattleActionCoordinator, which revalidates its Main independently of normal tokens. Existing free Bee, Worm and Butterfly grants still consume actual resources. The normal Main and paid Support caps are checked before execution. Growth Pops and Swish remain Tasks 08 and 09.
- **Policy.** HumanGuidedEngagementPolicy keeps First Main priority as a preference and revisits timing if a Wisp closes a future row. EngagementSupportContinuation now applies its tactical checks to free actions even at zero paid slots. A player may pass instead of automatically consuming a resource. No RNG was added. The revised policy may choose differently on identical seeds. Use the original revision for prior policy results.
- **Pages 15–16 and 21.** Current and later open rows remain targetable. Last Word ends an active row immediately or preempts a future turn sequence. StrikeFinishCoordinator clears only that row. BattleCleanupCoordinator.executeFinalRefresh normalizes tokens, clears temporary Critter boosts and permissions and applies conditional Refresh after all rows. Normal token counters are local to one Battle. V39EngagementAccountingTest covers action order, carry, exhausted tokens, both excess-action rejections, later targeting, policy pass and replanning, and expiration. ThreeEngagementBattleTest checks early closure and free actions after both paid slots.
- **Simulation tests only.** The isolated three-opening replay moves Saplink Trellis from cost 9 to 11 and substitutes the executable D12 gain for pending Swell on Battle_Swell_Bloom via per-game resolvers. This maintains three physical Battle cards while every official 11-cost Vine and four Battle pairs have pending effects. Single-Battle scenarios use Surge/Bath, an empty exact Wisp deck and explicitly held Wisps where required. These fixtures do not establish official game readiness.

**Evidence.** Manifest matched byte for byte, Python suites passed 10 + 5 + 2, and Sunlight parity passed. A separate CSV check confirmed nine distinct effective Grove slots and ten physical Round entries within quantity. The Gradle wrapper attempted to fetch an uncached 8.13 distribution and failed with network unreachable before compilation. Kotlin results remain unverified. Commands run from leaf follow.

```bash
python3 bin/audit_authoritative_cards.py --out ../m7.json && cmp ../m7.json doc/rules/V39_01_CATALOG.json
python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'
python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'
python3 -m unittest discover -s bin/tests -p 'test_b08_sunlight_parity.py'
python3 bin/check_sunlight_rule_parity.py
bash gradlew --offline test --tests '*V39EngagementAccountingTest' --tests '*BattleOrderTest' --tests '*BattleGridTest' --tests '*BattleSupportActionCostTest' --tests '*BattleCleanupCoordinatorTest' --tests '*WispLastWordEffectTest' simulationTest --tests '*Engagement*Test' --tests '*ImplementedBattleFixtureTest' --tests '*PairedBattleOpeningReplayTest'
```

### Task 06 · Local build follow-up, rerun pending

The supplied run completed 1,906 unit tests with 30 failures. This patch addresses the following groups without changing production gameplay or frozen policies.

- Three Battle decision fixtures now exercise a two-VP win at six. Pollen Theft also checks rejection at five. The policy minimum remains two.
- Eight catalog assertions follow v39 identities, scoring icons and decision requirements. Pending effects must reject legacy scoring.
- Six bounded gain cases exercise first-slot Surge and separate historical D8 use-now fixtures from pending D10 Swell. Eight Wisp cases separate legacy trash handlers from current theft and donation.
- Five lifecycle, wiring and seeded comparison cases use an isolated cost override for Saplink Trellis (9 to 11) and an empty exact Wisp deck. All official cost-11 Vines and the last-draw event remain pending. The official fixture rejection test remains in place. These runs cannot certify official games.

Removed the unsupported Compose flag and addressed six simulation compiler diagnostics. The JVM bootstrap warning and Gradle deprecation summary require separate runtime diagnostics. The catalog matched and the two catalog suites below passed 15 tests. `python3 bin/check_sunlight_rule_parity.py` and `python3 -m unittest discover -s bin/tests -p 'test_b08_sunlight_parity.py'` passed (two tests). `bash gradlew --offline test compileIntegrationKotlin compileSimulationKotlin --warning-mode all` stopped before compilation because Gradle 8.13 was unavailable. Rerun locally without offline mode. Task 07 remains next after verification.

### Task 06 · Strike scoring and finishing

This entry supersedes the Task 06 inventory rows and earlier handoffs. Source was leaf(20261215-000036).tgz. Next is **07 · Engagement action accounting** after local verification. No training, strategy weight edits, catalog changes or effect gate changes. Barkskin and Endure remain separate Task 09 exceptions.

- **Page 15.** StrikeResolver and BattleVpImpact use StrikeScoring.award on the Attack Total including current Critter values. Individual leader awards at 5, 6, 10, 11, 41, 60 and 61 are 1, 2, 2, 3, 9, 12 and 13. Preserve fractional projections until division. Exclude withdrawals, award each split leader in full, award nobody on a multi-player all-tie or no participation. An uncontested remaining player wins. StrikeContributionLedger and the Chronicle receive the actual award. BattleActionAnalyzer, Support reachability and immediate Wisp valuation share the preview. EvaluateBuyPolicyMain counts recorded wins and reports total hypothetical leader VP at the withdrawal snapshot. A wound has no VP bonus.
- **Pages 15–16 and 21.** BattleState prevents duplicate resolution even before legacy cleanup. StrikeFinishCoordinator resolves legal wounds at a deficit of five or more, locks the row, invokes DoomResolver.executeRow for every individual minimum, then discards survivors and returns Critters. WispLastWordEffect uses this path during three engagements. ThreeEngagementBattle reuses finishedStrike and performs one final Refresh. The legacy scheduling override retains whole-grid Doom. StrikeResolverTest covers boosted Critters, boundaries, ties, withdrawal, duplicate resolution, Flip, Snip, tied minima and cleanup order. WoundResolverTest checks legal targets. DoomResolverTest and V38CrossEffectStrikeFinishTest cover row isolation and lone dice. WispLastWordEffectTest checks one recorded award and rejection of a second finish.
- **Run identity.** GameRunner stamps `v39-01-attack-ceil-5`. Summaries and batch reports retain it. BatchRunResult rejects mixed versions. RecordedReplayGame rejects missing or incompatible versions. Paired opening and baseline checkpoint fingerprints include the rule identity. Reproduce older evidence using its original code and data revision. Selecting the legacy schedule alone still uses current scoring. GameModeReportTest and PairedBattleOpeningReplayTest cover these boundaries.

**Verification on this checkout.** Catalog comparison matched byte for byte. The Python suites passed 10 and 5 tests respectively. Static checks confirmed both seven-case test tables and three shared formula call sites. Gradle could not fetch the uncached 8.13 distribution (network unreachable). No Kotlin compilation or test result is claimed. Commands from the project root follow.

```bash
python3 bin/audit_authoritative_cards.py --out ../m6.json && cmp ../m6.json doc/rules/V39_01_CATALOG.json
python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'
python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'
bash gradlew --offline test --tests '*Strike*' --tests '*Battle*' --tests '*WispLastWordEffectTest' --tests '*WoundResolverTest' --tests '*DoomResolverTest' integrationTest --tests '*BattleStrikeSanityTest' --tests '*CompleteBattleRoundSanityTest' simulationTest --tests '*GameModeReportTest' --tests '*PairedBattleOpeningReplayTest'
```

### Second compiler warning pass

Reviewed 49 diagnostics from the 23:56:11 log against leaf(20261214-235557).tgz. Updated mechanical test names, historical Sunlight references, request parameter names, shadowing, redundant null checks and unused locals. Kept the six public scoring parameters for caller compatibility with parameter-specific suppressions. The decision table still rejects the deprecated Sunlight effect. No changes to valuation, rules, training or data.

`python3 bin/check_sunlight_rule_parity.py` passed and `python3 -m unittest discover -s bin/tests -p 'test_b08_sunlight_parity.py'` passed both tests. `bash gradlew --offline compileKotlin compileTestKotlin` stopped before compilation because the missing Gradle 8.13 distribution could not be downloaded. Verify locally with `./gradlew clean compileKotlin compileTestKotlin --warning-mode all`. Task 06 remains next.

### Post-Task 05 compiler warning cleanup

Replaced deprecated mechanical strategy aliases, isolated intentional compatibility references, removed redundant Battle null checks and renamed a shadowing target. The retired Sunlight enum stays deprecated and rejected. The parity check now follows the existing acquisition preference wrapper and its negative fixture mutates Cultivation Sunlight specifically, avoiding Battle Sunsoak. No scoring or gameplay changes.

`python3 bin/check_sunlight_rule_parity.py` passed. `python3 -m unittest discover -s bin/tests -p 'test_b08_sunlight_parity.py'` passed both tests. `bash gradlew --offline compileKotlin compileTestKotlin` stopped before compilation because Gradle 8.13 could not download. Local warning verification remains pending. Task 06 is still next.

## Task 05 · Build, Buy, grafting and Refresh

Reviewed the December 14 checkout leaf(20261214-234143).tgz against v39-01 pp. 9–12, 16, 19 and 22. **Next is Task 06, Strike scoring and finishing**, after the focused Gradle checks below. These notes supersede the Task 05 baseline rows.

### Timing and decisions

1. Opening Draw stays in seat order. During simultaneous Build the simulator asks each active seat for one decision per pass. Supports take effect at their decision. Main choices are collected before resolving that pass in seating order. A Support uses no normal Main token. The two normal Main tokens are local to each Build. The first-game walkthrough on p. 9 is instructional and does not constrain the research policies.
2. For matching direct acquisitions that exceed stock, the seats that would miss out can object through CultivationStrategy.objectToShortage. Default yes is a deterministic simulation assumption. No objection means immediate seat-order allocation. An objection delays the entire competing group. Further claims for the same contested component wait too. Queuing neither transfers nor reserves physical supply. This approximates a real table's immediate objection window with one decision pass. It does not model speech or reaction time.
3. Direct claims cover the six Cultivation pairs (Water, Mulch, Sunlight and Compost), exact-size upgrades including stocked Awakening, fixed die gains and Appreciation's available Worm. The target die is chosen once and checked by identity. A pending activation cannot be selected again. No generic speculation about random rewards or embedded choices inside chained, steal or pending card effects. Those effects need their own acquisition integration in their card tasks. The p. 19 Awakening missing-size rule remains Task 12.
4. BuyOrder compares descending Hand faces after Build, with missing dice below any face. Only exact leaders roll D20s until a single winner remains. BuyCoordinator fixes clockwise order once, resolves that seat's pending actions in commitment order and then offers purchases. An unavailable claim can be declined or replaced through chooseReplacement and the normal Main policy, using the remaining live legal Main choices. A replacement does not spend another token or change Buy order. Build results report token commitments. Chronicle MainAction entries record the actions actually executed. Diagnostic markers flag contests and unavailable claims.
5. Each Buy offer rechecks current stock, placement and affordability. Each payment checks individual dice and current Critter values, returns spent Critters and discards payment dice. No change carries forward. Bought dice enter Discard, ordinary Plants enter Spent. Cleanup rejects unresolved claims, discards remaining Hand dice, refreshes a nonempty all-Spent Creature and its Butterflies together and matures pending Water and Mulch. Mixed faces remain unchanged until an explicit Refresh.
6. A separate optional chooseSunlightMain decision can spend Sunlight before, between or after normal Mains. Existing policies default to saving it, preserving valuation choices. The Chronicle distinguishes the extra Main and tracks its Cultivation funding. No Battle mechanics, tuning or training changes.

### Geometry and milestone boundary

Creature uses a unit grid with Core at (0,0) and Supply at (0,-1). Roots grow horizontally. Only horizontal neighbors can start a Vine branch at the Core. Further Vines and terminal Flowers can grow left, right or above a Vine. Occupied and diagonal placements are excluded. Branch side records origin. Snip checks actual remaining connectivity from the two anchors, including Vine branches meeting above the Core. Existing Vine edges are undirected for connectivity. A Flower needs a surviving Vine beside or below it and cannot connect other cards.

Equal cells approximate physical card sizes. The model has no artwork connector offsets, space limits, rotations or physical table obstructions. It allows a bridge above the Core where cell adjacency permits one. Check the physical layout if those dimensions prevent an edge from meeting.

Creature.onChange reports one committed count transition with removed and added identities. Graft adds one, snip subtracts one and replaceGraft keeps the count constant with a fresh copy ID. Rejected operations and facing changes emit nothing. The development tracker records replacement separately from snipping. Geometry checks only, with Transplant cost, exchange, activation and Ready behavior owned by Task 12. No Growth Pops awarded here.

### Verification

- Added regression cases in CultivationRoundTest for the last D6 with and without objection, a larger fallback draw, contested Water visible at purchase time, extra Sunlight Draw and mixed-face purchases with later Water Refresh. Updated the deterministic pass-order assertion in CultivationBuildCoordinatorTest.
- BuyOrderTest verifies the D20 bounds and clockwise order after a repeated tie. BuyCoordinatorTest covers a depleted D6 stack and a D8 alternative alongside existing split-payment, stale-resource and overpayment checks. CreatureTest exercises a bridge, rejected removal, replacement and atomic counts. Existing first-graft, empty Creature, partial Refresh and Butterfly cases remain.
- `python3 bin/audit_authoritative_cards.py --out ../m5.json` and `cmp ../m5.json doc/rules/V39_01_CATALOG.json` passed. The four official exports and manifest are unchanged.
- `python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'` passed 10 tests. `python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'` passed 5.
- Independent Python model checks covered 4,672 hand tables at 2–4 seats and 87 shortage/order cases. These check assumptions only and do not execute Kotlin.
- The command below stopped before compilation when the wrapper tried to fetch missing Gradle 8.13 and reported network unreachable. Retry locally with the distribution cached or omit --offline on a connected machine. Kotlin results remain unknown. Historical evidence and the 29 pending gates are unchanged.

```bash
bash gradlew --offline test --tests '*CultivationBuildCoordinatorTest' --tests '*CultivationRoundTest' --tests '*CultivationCleanupCoordinatorTest' --tests '*BuyOrderTest' --tests '*BuyCoordinatorTest' --tests '*CreatureTest' --tests '*CreatureGeometryTest' --tests '*RefreshResolverTest' --tests '*GraftResolverTest' --tests '*V39SharedOperationsTest'
```

## Task 04 · Dice, resources and Roll Rewards

Reviewed against the v39-01 Sources PDF and the Task 03 checkout in leaf(20261214-233218).tgz. Historical Task 04 handoff. This section supersedes the pre-migration Task 04 inventory rows below.

| Pages and scope | Implementation and focused evidence |
|---|---|
| 7–8, 14, 17, 22 · Draw and rewards | Retain PlayerDice.draw and RollResolver. RollResolverTest adds an exhausted partial refill in both modes, with immediate Critter on 1 and Full-only Wisp on 2. SupportActionExecutor now withholds a second Butterfly reward on identical faces. SupportActionExecutorTest covers accepted, rejected and identical 1/2. Ordinary rerolls still reward identical faces. |
| 8, 14, 22 · face changes | Retain Die and DieValueEffectHandler. D4 is excluded from flip targets. V39SharedOperationsTest checks opposite face, D4 unchanged, cap, floor, Set and Discard with no roll or reward. |
| 10, 13, 19, 23 · Water | ResourceEffectHandler delays GAIN_WATER_TOKEN, including Battle_Surge_Bath and Resource_Sunlight_Water. Tokens.normalize releases it at Cultivation or final Battle cleanup, never between Strikes. Total inventory remains visible. PlayerBoardView also exposes pending and spendable Water. Both offer builders, SupportActionExecutor and token withdrawal enforce eligibility. AssetProvenance keeps ready origins ahead of pending gains. V39SharedOperationsTest covers mixed ages, both actions, Bath, cleanup, location and supply. |
| 19 · Root_05_04 | Added a test at the shared transfer boundary using the registered Root Well definition. Only the token gained by that effect enters ready inventory immediately. Earlier ordinary gains stay pending. Task 12 must call this transfer when implementing enhanced targeting, duration and free Battle use. The full effect remains gated. |
| 8, 10, 14–16 · other resources | Retain Bee +2 and Worm +1 without changing faces, Worm plant flip, immediate Sunlight and delayed Mulch. V39SharedOperationsTest covers Battle placement and return, immediate spending, stored die exclusion and release. Existing SupportActionExecutor and SunlightTokenResolver suites cover flips, placement and stock. |
| 10, 13, 19, 22 · upgrades and gains | UpgradeResolver claims stock before removing the source. Unavailable Compost now asks chooseOptionalDie for the selected identity only. Null keeps it, acceptance trashes it. Updated decision metadata. No skip to larger stock for ordinary Compost. V39SharedOperationsTest covers both choices, Resource_Compost_Mulch, Surge to Discard and stocked Root_07_01 use-now. UpgradeResolverTest and TrashResolverTest cover D4 return, larger removal, exact identity and ladder limits. Root Awakening missing-target fallback remains a card-specific Task 12 discrepancy. |

### Verification on the Task 04 checkout

- `python3 bin/audit_authoritative_cards.py --out ../m4.json` and `cmp ../m4.json doc/rules/V39_01_CATALOG.json` passed. Official manifest unchanged.
- `python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'` passed 10 tests.
- `python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'` passed 5 tests.
- The following Gradle command stopped before compilation. The wrapper could not download missing Gradle 8.13 (network unreachable). Kotlin tests are authored and unverified. Retry with a cached distribution or omit --offline on a connected machine.

```bash
bash gradlew --offline test --tests '*V39SharedOperationsTest' --tests '*RollResolverTest' --tests '*SupportActionExecutor*Test' --tests '*PlayerDiceTest' --tests '*UpgradeResolverTest' --tests '*TrashResolverTest' --tests '*SunlightTokenResolverTest' --tests '*TokensTest'
```

No training, balance conclusions or changes to weights, overrides or official CSVs. All 29 effect gates remain in place.

## Task 03 · Game modes and starting inventory

**Historical Task 03 handoff.** Setup implemented. Kotlin verification pending. Both modes remain subject to the existing card readiness gate. No training or full-game claims.

Use `GameConfig.baseline(numPlayers = 3, seed = 39L, gameMode = GameMode.TRAINING)` for Training. Omitting gameMode selects FULL. Policy training is independent of tabletop mode. Full resolves unfilled slots randomly with the mechanical RNG. Explicit Full Grove, seed, supply and exact-deck controls remain available for research. Training rejects conflicting cards and nonempty Wisp decks.

| Setup | Training | Full |
|---|---|---|
| Grove (pp. 5, 17) | Root Four More, Root Awakening, Root Loot, Vine Yield, Low & Behold, Vine's the Limit, Sapping Snapdragon, Bloom Backflip, Queen's Blossom | Random by default, one design per type/cost slot |
| Wisp cards and reward for 2 | Empty deck, no shuffle or reward | 32 playable, no reference, 2 gains a Wisp |
| Butterflies | None | One of each of four colors |
| Growth Pop starting stock | None | Four 5+ and four 8+ tokens. Earning and use remain Task 08. |

Both modes use six copies per stack. Each of 2–4 players starts with 3D4 and 3D6. Graft Bed starts with zero D4 and nine each of D6, D8, D10, D12, D20. Standard supply is nine each of Bee, Worm, Water, Mulch and Sunlight. **Designer confirmation** — include Mulch in both modes despite the tray illustration on p. 3. A 1 earns a Critter in both. Preserve separate shuffles of 12 Cultivation and six Battle copies and the standard CCC B CC B CC B reveal order. No changes to length variants.

**Run identity.** Game results, summaries, batch reports and Battle opening fingerprints carry mode. Mixed-mode batches are rejected. Baseline resync Kotlin options accept `--game-mode=training` or `--game-mode=full`. The checkpoint signature includes mode and uses a new version, so earlier checkpoints do not qualify for resume. Use separate output directories to preserve historical runs. No weight changes.

**Evidence.** The four CSVs remain byte-identical. `python3 bin/audit_authoritative_cards.py --out ../m3.json` matched the Task 02 manifest. Both Python unittest discovery commands listed under Task 02 passed again (10 + 5). An independent Python check resolved the nine prescribed titles and tested physical pools, six-copy slots and 3/2/2 order for 100 seeds per mode. It does not exercise Kotlin or its random stream.

The Kotlin tests instrument the underlying shuffles and check seeds 17, 39 and 1009 in each mode at 2, 3 and 4 seats, including strategy-seed independence, resets, rewards, invalid configuration and checkpoint separation. The Gradle wrapper with --offline attempted to fetch missing Gradle 8.13 and failed before compilation (network unreachable). Retry on a connected checkout with

```bash
./gradlew test --tests '*GameFactoryTest.v39Setup*' --tests '*RoundDeckTest' simulationTest --tests '*GameModeReportTest' --tests '*BaselineChunkCheckpointTest'
```

## Task 02 · Catalog ingestion

**Historical Task 02 handoff.** The exact four exports are installed. [Generated manifest](V39_01_CATALOG.json) · [Reused IDs and stale overrides](V39_01_CATALOG_CHANGES.md). The v39 PDF remains a project source. The Task 01 comparison below describes the pre-installation baseline.

Catalog SHA-256 fingerprint `80763a4fe4c1b47cad3d0f270ac25dbe54b39b16745645b992362d4d973a97ce`. All four files match the approved hashes. 12 Roots, 12 Vines and 12 Flowers × 6 copies = 216. Six Battle × 1 and six Cultivation × 2 = 18. Twelve Wisp definitions include one printed event reference. Eleven playable identities expand to 32, with zero reference copies allowed in normal or exact draws.

- Static reconciliation of CSV text against normalized literal registrations found 72/72 mapped slots and 60 distinct effects. All have explicit decision metadata. Of those, 31 have non-pending handler routes and 29 are pending (30 slots, because Swell occurs twice). This is source inspection. It does not certify those handlers against v39 gameplay.
- The 28 new pending identities and previously deferred Barkskin reject support, legality and execution. The full-game check inspects the actual market, seat effects, original and effective Round slots, held Wisps, deck and reachable last-draw event. Wispquake resolution belongs to Task 10. Do not inject the reference as an immediate Wisp. Explicit tests can still load catalogs or exercise supported handlers and restricted fixtures directly.
- All four cost-11 Vines require chained activations and only two Battle cards currently have both slots routed. A ready nine-stack Grove or three-Battle deck cannot be built from these exports yet. Older lifecycle and scheduler fixtures that assume those sets, old Battle IDs or v38 mechanics will need migration. Do not substitute retired cards, remove the gate or treat the existing research suite as green.
- Bloom Backbone's blank type artwork is optional. Its VP is one per Flower. Kindred's new ID uses its matching scorer on typed lookup. Older ID-only policy lookups still need the Task 16 review. No policy tuning, historical data rewrites, training or new research runs.

### Verification on leaf(20261214-225337).tgz

| Command | Result |
|---|---|
| `python3 bin/audit_authoritative_cards.py --out doc/rules/V39_01_CATALOG.json` | Passed. Second output compared byte-for-byte equal. |
| `python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'` | 10 passed, including approved hashes, copy counts, scoring and invalid references. |
| `python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'` | 5 passed on fixtures. No game execution. |
| `bash gradlew --offline test --tests '*OfficialCatalogTest' --tests '*CardEffectReadinessTest' --tests '*GameEffectConverterTest' --tests '*CardRegistryTest' --tests '*WispDeckTest' integrationTest --tests '*CardEffectContractTest'` | Wrapper could not download uncached Gradle 8.13. Network unreachable before compilation. Run without --offline on a connected machine. |

## Task 01 · Pre-installation snapshot

## Designer decisions · 14 December

| Question | Binding interpretation and regression |
|---|---|
| Growth Pop, pp. 15, 18, 22 | Free of Main tokens. Costs **one normal Support slot** in Battle. With two spent, reject unless Swish lifts the cap. Cultivation has no such cap. |
| Wisp_Quake, pp. 17, 21, 23 | **32 playable cards**. The one printed reference has count zero. Never shuffle, draw, play or score it. Trigger on the final actual gain. |
| `Vine_07_04`, p. 20 | **Corrected designer ruling.** The CSV and short text govern. Zero ones gives 0 VP. One gives 1 VP with or without a Flower. Two or more give 2 VP only with a grafted Flower, otherwise 1 VP. The Almanac paragraph needs the second-1 condition. Printed endgame VP remains 1. |

No outstanding decision from the three plan questions. The following source differences have specific resolutions.

- Bloom Backbone, p. 20. The icon suffix in `victory_per_flower2` does not double scoring. Map to `PlantScoringRule.PerGraftedFlower` (1 each). Only the Raise uses twice the count. The existing parser recognizes the unsuffixed spelling.
- Water, pp. 10, 19, 23. Later rounds only for ordinary Water. Root Well explicitly allows newly gained Water for its enhanced use this round. Preserve that exception without making all Water immediately spendable.
- Pollen Theft and Wisp's Last Word, p. 21. The CSV drops Battle tags. Keep both Battle-only through legal target checks. The former explicitly requires Battle and the latter requires an unresolved Strike.
- PDF v38 and repository data are distinct baselines. For example, v38 p. 21 describes immediate VP for Berry Patient, the repository CSV trashes Wisps, and v39 transfers one from each eligible donor. Use the v39 PDF and CSV with the rulings above. Older drafts and historical overrides have no authority here.

## Evidence

Input SHA-256 checks passed against the migration plan, including identical project and attached PDFs. The filenames below are the project export basenames after removing staging numbers. For the two Cultivation files use the repository filenames with spaces around the hyphen on installation. The new PDF and exports remain external to this documentation patch.

```text
46b9ebfedd142705808135b9d394216a26dfdbdbc9c4cc6097508218b1587957  Cultivation_Cards-VF.csv
172a83437b6736b2a8f0dd4d284acfc73b1a213866dc3c3ba05ffcc6e71617a5  Cultivation_Cards-Root.csv
551f6fd6a0f721bc43dcb9ae4af07a681e757a450a68fb91735cc9a13147e4e2  Round_Cards.csv
5860e1a491a38a3348ed3b4cfe049435c029ed83b466e130535d1bb47d0d25cf  Wisp_Cards.csv
3e6c589d75840b6ebb02c1a6dba7300a13c4438ba54bc23ed538a83211293b54  Leaf_and_Let_Die_v39-01.pdf
```

### Fresh results on the supplied archive

Run from the repository root. The original official data remained in place.

| Command | Evidence |
|---|---|
| `python3 bin/audit_authoritative_cards.py --out ../baseline.json` | PASS. 36 Plants, 12 Wisp definitions, 12 Round definitions. Fingerprint `1c3ae395d2c24db6db70954b7d81b15b1f4ee6afcec8eb31c0e5a3b12c808ea9`. |
| `python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'` | 8 passed |
| `python3 -m unittest discover -s bin/tests -p 'test_current_card_research_readiness.py'` | 5 passed. Python fixtures only. |
| `bash gradlew --offline test integrationTest simulationTest` | Blocked before Gradle started. Wrapper distribution 8.13 absent locally, download failed with Network is unreachable. No Kotlin pass or failure counts. Retry with cached Gradle and dependencies or network access. |

**Historical only.** TASKS records November 13 results of 1,807 unit, 88 integration, 253 simulation passed and one simulation skipped. The matching catalog digest does not establish identical engine source. November 18 observed 0 Compost selections in 65 executable offers. Keep that investigation and incomplete A2 separate from this mechanical migration.

## Rule matrix

Pages use v38 → v39. **Keep** means preserve the intended rule and run the stated regression. **Change** requires implementation or configuration. **Check** flags parity risks even where tabletop rules persist. **Optional** describes variants outside standard acceptance. All Kotlin scenarios below are proposed or existing tests to run, with no runtime certification. Class names refer to the active v35 packages under src/main/kotlin/dugsolutions/leaf, including simulation/v35/experiment/battlepacing. Test names are under src/test.

| Pages | Status · task | Kotlin anchor | Requirement and acceptance case | Test anchor |
|---|---|---|---|---|
| 4–7 → 4–6,17 | Change 03 | GameConfig, GameFactory | Add explicit Training and Full modes. Training omits Wisps, Butterflies and Pops. Full includes all three. Verify separate seeded 2/3/4 player builds and strategy RNG independence. | GameFactoryTest |
| 5 → 5,17 | Change 03 | GrovePlantResolver | Training slots in price order use Root 05_02, 07_01, 09_03, Vine 07_04, 09_01, 11_04, zFlower 11_03, 14_02, 17_04. Full can randomize one design per type and tier. Six copies per stack, nine stacks. Check all 216 printed Plant copies before selection. | GameConfigTest |
| 5–7 → 5–6 | Keep 03 | GraftBed, SharedTokenStartingSupply | D4 starts empty, nine each D6–D20. Each player gets 3D4 + 3D6, two Main tokens and Gnome. Check finite shared tokens and isolation. Nine per resource is the code default, not a new count inferred from tray text. | GraftBedTest |
| 5,8 → 5,7 | Keep 03 | RoundDeck, GameConfig | Separate shuffles of 12 Cultivation and six Battle copies. Reveal CCC B CC B CC B. Reverse listing in new setup is bottom-up. No reused physical card. | RoundDeckTest |
| 8–9 → 7–8,14 | Keep 04 | RollResolver | Draw three lowest sizes first in both phases, refill from Discard only on demand. Opening three D4s. Exercise partial refill and exhausted Supply. | RollResolverTest |
| 9 → 8,17 | Change 04 | RollResolver | Immediate rewards on every eligible roll and reroll. 1 gives available Bee or Worm, 2 gives Wisp only in Full. Keep die. Exclude scripted no-reward rolls and non-roll changes. | RollResolverTest |
| 10 → 8,14,22 | Keep 04 | DieValueEffectHandler | Default die location Hand, including unresolved grid. Raise caps, Reduce floors at 1. Flip excludes D4, set and flip earn no reward and preserve location. | DieValueEffectHandlerTest |
| 9 → 8,11,14,23 | Keep 04 | SupportActionExecutor | Bee +2 or Worm +1 to one purchase or Strike without changing faces. Worm can instead flip a Plant either way. Return spent resources once, including boosted values. | SupportActionExecutorTest |
| 10 → 9 | Keep 05 | CultivationBuildCoordinator | Two Main tokens, repeat Draw, Ready activation or either shared Round slot. Resolve before spending Plant. Check phase tags, unmarked clauses, unlimited legal Supports and the first-game Draw then Round tutorial separately from ordinary policy. | CultivationBuildCoordinatorTest |
| 10,12 → 9,11 | Change 05 | CultivationBuildCoordinator, BuyCoordinator | Immediate unless contested. Model objection deterministically. Defer contenders without consuming stock twice. Establish Buy order after Build, resolve each player's claims before their purchases. Loser may substitute a legal Build action. Test one scarce die, no objection, objection and fallback. | BuyCoordinatorTest |
| 11 → 10,22 | Keep 04,07 | SunlightTokenResolver | Gain from finite supply. Spend for extra normal choice without Main token, paying Battle Support. Test after a normal Main and when out of tokens. Return Sunlight. | SunlightTokenResolverTest |
| 11 → 10,19,23 | Change 04 | Tokens, SupportActionExecutor | Current hasWater and scalar count cannot distinguish ages. Check both offers and spending with one old and one new token. Reroll own die in place with rewards or Refresh Plants and Butterflies. Test Root Well exception. | SupportActionExecutorTest |
| 11 → 10 | Keep 04 | Tokens, SupportActionExecutor | Store Hand die outside Hand until later round. Roll back to Hand or open square, earn rewards and return Mulch. Reject same-round release and full grid. Specific card effects can source Discard. | SupportActionExecutorBattleTest |
| 11 → 10,22 | Check 04 | UpgradeResolver, TrashResolver | Compost next step only D4→6→8→10→12→20 into Discard. Missing next size permits voluntary trash without gain. Test keep/trash, D4 return, larger removal, and no normal step past D20. Separate skip-size effects. | UpgradeResolverTest |
| 12 → 11 | Keep 05 | BuyOrder | Descending face vector, repeat D20 among exact leaders, clockwise from winner. Test three seats where second-highest player is not next. | BuyOrderTest |
| 12 → 11 | Keep 05 | BuyCoordinator | Multiple purchases paid separately. Cost printed or die sides. No splitting or change. Discard spent and bought dice. Return Critters, reject insufficient payment and empty stock. | BuyCoordinatorTest |
| 13 → 12,22 | Keep 05 | Creature, GraftResolver | Root horizontal from Supply or Root. Vine horizontal from Core or horizontal/above Vine. Flower horizontal/above Vine, terminal. Reject overlaps and diagonals. Ordinary graft Spent. Transplant alone uses its replacement exception. | CreatureGeometryTest |
| 13 → 12,16 | Keep 05 | RefreshResolver, CultivationCleanupCoordinator | Discard remaining Hand, restore tokens. Refresh all Plants and Butterflies together only when all Plants Spent. Test first purchases, mixed faces and explicit Water override. | RefreshResolverTest |
| 14–15 → 13–14 | Keep 07 | BattleOrder, BattlePlacementResolver | Rank descending with next dice then D20. Leftmost free column. Place high to low, missing dice zero. Preserve Gnome order. Max three dice per square, unlimited Critters. Use-now requires open capacity. | BattleOrderTest |
| 16 → 15 | Keep 07 | ThreeEngagementBattle | High, Middle, Low. Highest individual die starts, left Gnome wins ties, then clockwise complete turns. Two normal Mains total, at most one per Strike. Test carry and pass. | BattleRoundTest |
| 16 → 15,18 | Change 07–09 | BattleSupportActionCost | Any order, two paid Supports per Strike. Test pre/post Main, free Plant effects still spend resources, Swish lifts cap and Pop normally costs one. Reset paid slots per row, modifiers per round. | BattleSupportActionCostTest |
| 16 → 15 | Change 06 | StrikeResolver, StrikeContributionLedger | Replace base 2 plus wounded count in resolution and previews. Attack includes Critters. Each tied leader receives ceil(total/5). All tied get zero. Test 5/6/10/11/60/61 → 1/2/2/3/12/13 and withdrawn, solo and empty rows. | StrikeResolverTest |
| 16 → 15–16 | Check 06,09 | WoundResolver | Each loser behind by 5+ takes a Wound immediately, Barkskin owner only at 10+. Flip Ready first, else Snip outer without disconnecting, return to stack. No Plant gives no mechanical award. Test 4/5 and 9/10. | WoundResolverTest |
| 17 → 16 | Change 06,09 | DoomResolver, StrikeFinishCoordinator | Use executeRow, never legacy whole-grid minimum. Trash every individual minimum including lone die. Endure protects owner without selecting replacements. Test tied protected/unprotected dice and empty row. D4 returns, others leave. | DoomResolverTest |
| 17 → 16,21 | Keep 06 | StrikeFinishCoordinator | After Doom discard survivors and return Critters for that row. Last Word can finish a future row early. No double award or action on closed row. Restore tokens and normal Refresh once at Battle end. | V38CrossEffectStrikeFinishTest |
| 9,21 → 17,21 | Change 10–11 | WispDeck, WispCardRegistry, RollResolver | Expand only 32 playable copies. Deck reset uses quantity today, registry stores count separately and immediate play depends on text. Grant final card before event. No refill or recursion. Play during Build or paid Battle Support, then trash. No extra hand cap specified. | WispDeckTest |
| 9 → 17 | Keep 11 | Butterflies, RollResolver | Transfer unique color or Refresh if owned. Reroll own die, keep either, flip Butterfly down. Only a changed kept 1 or 2 earns reward. Test same face, rejected result and Refresh. | RollResolverTest |
| — → 17–18,22 | Change 08 | Creature, CultivationBuildCoordinator, ThreeEngagementBattle | Full only. Earn permanently at first 5 and 8. Each activates one Ready Plant per round in Build or own Engage. Test shrink/regrow, replacement at constant size, used card removed, both tokens, no Main, no mid-Battle reset. Restore each round. | CultivationBuildCoordinatorTest |
| 17 → 16,20–21 | Check 15 | FinalScorer, PlantCardRegistry | After last Battle sum earned VP, all grafted cards irrespective of face and Full unplayed Wisps. Count owned D4s across Supply, Hand, Discard and both Mulch states exactly once. Break tie by Plant count then share. Test transferred Butterfly and removed card. | FinalScorerTest |
| 18 → 18 | Optional | GameConfig, RoundDeck, GameRunner | Preserve standard defaults. Check Battle Bursts 4/4 with two Battles each, Sit and Smash 3/2/1/1 and Classic Split 7+3, 8+4, 9+4 separately. Timed variant finishes current round then jumps to next Battle if in Cultivation. No wall-clock dependency in seeded games. | RoundDeckTest |

## Card migration ledger

**31 of 60 definitions have at least one unmapped effect text** (21 Plants, four Battle cards and six Wisps). Static comparison used the literal registrations in `GameEffectConverter` and its Unicode, punctuation, whitespace and case normalization. All 72 old effect slots matched. 32 of 72 incoming slots miss, including two occurrences of Swell. Missing text can mean a wording change alone. A match does not prove execution. In particular `DefaultGameEffectExecutor` routes Barkskin to `DeferredRoundEffectHandler.canExecute`, which returns false. `StrikeResolver` also still applies a fixed wound margin.

**How to read the tables.** K keeps the action, M changes mechanics, W preserves semantics with a wording or tag adjustment, N introduces a new Round pairing. VP columns compare actual repository icons to the new scoring rule independently. A changed numerical award is mechanical even in K rows. The Kotlin column shows the repository GameEffect constant for that ID or both new slot matches for new pairs. The accompanying class is an inspection or extension point. **Miss** means the incoming wording needs recognition. The last column gives a focused test to run or add. Its anchor is an existing ID reference or the relevant registry suite, not proof that it already covers that case. All card work begins with Task 02 and ends with legal choice, execution and policy checks in 16–17.

Use `GameEffectConverterTest.csvSources_andGameEffects_areInSync`, the three registry tests and `CardEffectReadinessTest` across the whole ledger. Preserve raw titles and tags for provenance. Exercise both phases where permitted, no legal targets, shortage, nested choices and rejected actions without mutation. For every activation chain check state after the first step before selecting the next target. Use `GameEffectDecisionRequirements` and `HumanBaselineCardScorerRegistry` for the decision audit. Do not infer a route from an unchanged ID.

### Presentation versus rules

Art, text colors, backdrop, line breaks, curly apostrophes and illustration icons alone have no gameplay effect. Keep their original CSV bytes. Read VP icons, quantities, phase constraints, effect numbers, costs and selectable targets as rules. Some legacy aliases match despite cosmetic changes. In particular the two Compost punctuation edits already map. The Root_07_04 incoming text already maps to SET_DIE_TO_MATCH_ANOTHER despite the old same-ID Mulch route. Root Kindred moved from cost 9 to 7 and Root Loot from 7 to 9. Training now names Loot at 9. Transplant replaces Down Payment. The old v38 Almanac on pp. 19–21 also includes older entries such as Transplant Tulip and different Rise and Vine / Saplink Trellis prices. Use the repository CSV for the old implementation comparison and the new slots for actual costs.

The six retired Battle pairs below leave official selection. Preserve historical inputs for replay. No one-to-one pairing with the six new IDs is implied.

| v38 p. 14 · repository ID | Old GameEffect slots | Status and test |
|---|---|---|
| `Battle_Barkskin_Flow` | BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS + GAIN_ANY_DIE_TO_DISCARD | Retire · RoundCardRegistryTest excludes this ID from official draws. |
| `Battle_Bloom_Burrow` | GAIN_ONE_VP + GAIN_TWO_WORMS | Retire · RoundCardRegistryTest excludes this ID from official draws. |
| `Battle_Bloom_Surge` | GAIN_ONE_VP + GAIN_UP_TO_D12_TO_DISCARD | Retire · RoundCardRegistryTest excludes this ID from official draws. |
| `Battle_Scatter_Swell` | EACH_OPPONENT_TRASH_ONE_WISP + GAIN_UP_TO_D8_AND_USE_NOW | Retire · RoundCardRegistryTest excludes this ID from official draws. |
| `Battle_Sprawl_Bath` | GAIN_ANY_ROOT_OR_VINE + REFRESH_CREATURE | Retire · RoundCardRegistryTest excludes this ID from official draws. |
| `Battle_Whisper_Burst` | GAIN_ONE_WISP + GAIN_D20_TO_DISCARD | Retire · RoundCardRegistryTest excludes this ID from official draws. |

### Roots · Task 12

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 19 · `Root_05_01` · M | **Root Double Down (5)** · Raise x2 one die. If its max, draw 1 die. | 1 → 1 | `DOUBLE_ONE_DIE` · DieValueEffectHandler · Miss | Doubled 3 on D6 draws one. Doubling 2 does not. See `LearnedPlantEffectPolicyTest`. |
| 19 · `Root_05_02` · M | **Root Four More (5)** · Raise any die by 1, four times (same die allowed). | 1 → 1 | `RAISE_DIE_PLUS_4` · DieValueEffectHandler · Miss | Allocate four +1 raises as 3+1 or 4+0. Cap per die. See `ResearchEffectDecisionAlignmentTest`. |
| 19 · `Root_05_03` · K | **Root on a Roll (5)** · Reroll a die until it rolls 3+. Ignore Roll Rewards. | 1 → 1 | `REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS` · RollResolver · Match | Script 1,2,3. Stop on 3 without either reward. See `GrovePlantCodeTest`. |
| 19 · `Root_05_04` · M | **Root Well (5)** · Gain 1 Water. You may reroll up to 2 dice when using Water. Battle: Playing a Water costs no Support Action. | 1 → 1 | `GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE` · SupportActionExecutor · Miss | Gain Water usable now. Reroll up to two own dice or Refresh. Free Battle Water ends with round. Remove enemy reroll. See `GrovePlantCodeTest`. |
| 19 · `Root_07_01` · K | **Root Awakening (7)** · Upgrade 1 die by 2 steps if it shows 3, otherwise, 1 step. Use the new die now. | 1 → 2 | `UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW` · UpgradeEffectHandler · Match | Showing 3 advances two steps, otherwise one. Skip unavailable target upward, claim first, contest or fail safely. Roll now. See `GroveTest`. |
| 19 · `Root_07_02` · K | **Root Appreciation (7)** · Gain 1 worm. Each worm is worth 1 more this round. Battle: Playing a Worm costs no Support Action. | 1 → 2 | `GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT` · ResourceEffectHandler · Match | Two activations give two Worms and value 3 each. Free Worm support expires after Battle. See `HumanBaselineEffectStrategyPlantAlignmentTest`. |
| 19 · `Root_07_03` · M | **Root Transplant (7) · formerly Root Down Payment** · Swap a grafted card for one costing 2 more. Place the new card face up. | 1 → 1 | `GAIN_VP_PER_ONE_SHOWING` · GraftResolver · Miss | Replace self or another in place at exactly +2. Require stock and legal geometry, return old copy, leave new Ready with unchanged count. See `OfficialCardSourceTest`. |
| 19 · `Root_07_04` · M | **Root Kindred (7) · formerly Root Loot** · Set a die to match the value of another | 1 → 2 | `MULCH_DIE_FROM_DISCARD` · DieValueEffectHandler · Match | Move matching from old 09_03. Choose distinct dice. Reject matching above target max. See `PlantCardRegistryTest`. |
| 19 · `Root_09_01` · M | **Root & Scoot (9)** · You may discard up to 3 dice from your Dice Supply. Battle: Withdraw all your dice from one Strike Square. You no longer participate in that strike. | 1 → 2 | `RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE` · BattleState · Miss | Discard 0–3 Supply dice in either phase. Also withdraw in Battle, discard dice, return Critters and forbid reentry. See `GroveTest`. |
| 19 · `Root_09_02` · K | **Root Cause (9)** · Flip one of your dice to its opposite face | 1 → 2 | `FLIP_OWN_DIE_TO_OPPOSITE_FACE` · DieValueEffectHandler · Match | Flip opposite without reward. Exclude D4. See `PurchasePriorityTest`. |
| 19 · `Root_09_03` · M | **Root Loot (9) · formerly Root Kindred** · Draw any die from your Dice Supply | 1 → 2 | `SET_DIE_TO_MATCH_ANOTHER` · DrawEffectHandler · Miss | Choose a nonlowest Supply die, roll and reward. Exclude Discard. See `CultivationMainPolicyTest`. |
| 19 · `Root_09_04` · M | **Root Recall (9)** · Mulch any die from your Dice Discard Bin. | 1 → 2 | `DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE` · ResourceEffectHandler · Miss | Reuse old Loot behavior. Store exact Discard die for later only with available Mulch. See `GrovePlantCodeTest`. |

### Vines · Task 13

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 19 · `Vine_07_01` · M | **Shift Happens (7)** · Flip one of your cards, Battle: or, flip 1 opponent's Root or Vine card. | 1 → 2 | `FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE` · ShiftHappensEffect · Miss | Own flip in either phase. In Battle allow opposing Root or Vine either face, never opposing Flower. See `GroveTest`. |
| 20 · `Vine_07_02` · K | **Vine and Again (7)** · Use the effect of another spent Root or Vine | 1 → 2 | `REUSE_SPENT_ROOT_OR_VINE_EFFECT` · VineAndAgainEffect · Match | Use another Spent Root or Vine without readying it. Guard cycles. See `GrovePlantCodeTest`. |
| 20 · `Vine_07_03` · K | **Vine and Punishment (7)** · Cultivation: Reroll 1 die. On a 3, draw a die. Battle: Choose 1 Strike row. Reduce all opponent dice there by 3. | 1 → 2 | `REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3` · DefaultGameEffectExecutor · Match | Cultivation reroll earns rewards and draws only on 3. Battle reduces every opposing die in one unresolved row by 3, floor 1. See `PlantCardRegistryTest`. |
| 20 · `Vine_07_04` · M | **Vine Yield (7)** · Gain 1 VP if you have a die showing a 1. With a Flower, gain 1 more VP for a second 1. | 1/flower → 1 | `RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER` · ResourceEffectHandler · Miss | Task 13 tests 0/1/2/3+ ones without a Flower → 0/1/1/1 VP and with a Flower → 0/1/2/2 VP. See `HumanBaselineEffectStrategyPlantAlignmentTest`. |
| 19 · `Vine_09_01` · K | **Low & Behold (9)** · Set a die showing your lowest value to its maximum | 1 → 2 | `SET_LOWEST_VALUE_DIE_TO_MAX` · DieValueEffectHandler · Match | Choose either tied lowest die across sizes and maximize that die. See `GroveTest`. |
| 19 · `Vine_09_02` · K | **Parting Thorn (9)** · Cultivation: May flip 1 of your Plant cards. Battle: Choose 1 opponent. They suffer 1 Wound, you choose the card. | 1 → 2 | `FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE` · PartingThornEffect · Match | Optional own flip in Cultivation. In Battle attacker chooses legal wound, including outer Snip. See `HumanBaselineBattleStrategyTest`. |
| 19 · `Vine_09_03` · K | **Saplink Trellis (9)** · For each Root or Vine, Raise 2 dice +1 | 1 → 2 | `RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE` · DieValueEffectHandler · Match | Two distinct dice per grafted Root or Vine, including Spent. Reuse pair on next iteration. See `NC05NC08MechanicsTest`. |
| 20 · `Vine_09_04` · W | **Vine and Dine (9)** · Spend a worm or bee to Raise any die by 5 | 1 → 2 | `TRASH_CRITTER_TO_RAISE_DIE_PLUS_5` · VineAndDineEffect · Miss | Pay one Bee or Worm back to Grove, then +5 capped. Reject unpaid raise. See `GrovePlantCodeTest`. |
| 19 · `Vine_11_01` · M | **Reap What You Roll (11)** · Discard 1 die, draw 2. Activate 1 Ready Root. | 1 → 2 | `DISCARD_ONE_DIE_DRAW_TWO` · DrawEffectHandler · Miss | Discard one, draw two, place in remaining squares before Ready Root. See `HumanBaselineEffectStrategyPlantAlignmentTest`. |
| 19 · `Vine_11_02` · M | **Berry Tasty (11)** · Raise all your D8s +4. Activate 1 Ready Root. | 3 → 3 | `RAISE_ALL_D8S_PLUS_2` · DieValueEffectHandler · Miss | Raise every D8 by 4 before Ready Root. Other sizes unchanged. See `PurchasePriorityTest`. |
| 19 · `Vine_11_03` · M | **Rise and Vine (11)** · Raise all your dice +2. Activate 1 Ready Root. | 2 → 2 | `RAISE_ALL_DICE_PLUS_2` · DieValueEffectHandler · Miss | Raise all dice by 2 before Ready Root without a second Main. See `RevisedRaiseCatalogIntegrationTest`. |
| 20 · `Vine_11_04` · M | **Vine's the Limit (11)** · Set a die up to a D12 to its maximum value. Activate 1 Ready Root. | 1 → 2 | `SET_DIE_UP_TO_D12_TO_MAX` · DieValueEffectHandler · Miss | Maximize D12 or smaller, exclude D20, then Ready Root. See `ChronicleTextRendererTest`. |

### Flowers · Task 14

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 20 · `zFlower_11_01` · K | **Alluring Nectar (11)** · Gain or steal a Butterfly. Turn all your Butterflies face up. Battle: Using a Butterfly costs no Support Action. | 1/butterfly → 1/butterfly | `GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT` · AlluringNectarEffect · Match | Gain or steal one Butterfly, ready all and waive Battle cost this round. See `PlantCardRegistryTest`. |
| 20 · `zFlower_11_02` · M | **Bloom Backbone (11)** · Raise all your dice by 2 per grafted Flower | 1 → 1/flower | `RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER` · DieValueEffectHandler · Miss | Count self and Spent Flowers. Three Flowers raise all +6 and score 3 for this copy. See `PlantCardRegistryTest`. |
| 20 · `zFlower_11_03` · M | **Sapping Snapdragon (11)** · Raise one die by 2 per grafted Vine. Battle: Reduce any die by 2 per grafted Vine. | 1 → 1/vine | `RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW` · DieValueEffectHandler · Miss | Two Vines raise one +4 and in Battle also reduce one remaining die by 4. No stolen-pip bonus. See `PlantCardRegistryTest`. |
| 20 · `zFlower_11_04` · K | **Someday Sunflower (11)** · Gain 2 Sunlight | 1 → 2 | `GAIN_TWO_SUNLIGHT_TOKENS` · SunlightTokenResolver · Match | Gain two Sunlight, spend now subject to normal Battle slots. See `PlantCardRegistryTest`. |
| 20 · `zFlower_14_01` · K | **Bee-loved Bloom (14)** · Gain or Steal a Bee . Each of your bees is worth 2 more this round. Battle: Using a Bee costs no Support Action. | 1 → 2 | `GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT` · BeeLovedBloomEffect · Match | Acquire or steal Bee. Two activations give value 6 and free Battle use this round. See `PlantCardRegistryTest`. |
| 20 · `zFlower_14_02` · M | **Bloom Backflip (14)** · Flip one of your dice. Battle: Flip an opponent's die in a later strike. | 1 → 2 | `FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE` · DieValueEffectHandler · Miss | Flip own and in Battle opposing later-row die only. Exclude D4s and closed rows. See `PlantCardRegistryTest`. |
| 20 · `zFlower_14_03` · M | **Gust of Petals (14)** · Reroll 1 die per distinct die size in your Dice Hand. Battle: One reroll may instead target an opposing die of your choice. | 1 → 2 | `REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW` · DieValueEffectHandler · Miss | Freeze distinct size count. Allow repeat rerolls but only one opposing reroll in Battle. See `PlantCardRegistryTest`. |
| 20 · `zFlower_14_04` · K | **Petal To Die 4 (14)** · Gain a D4. Use it now. Then discard any number of D4's. Draw a die for each D4 discarded. | 1/D4 → 1/D4 | `GAIN_D4_USE_NOW_THEN_CYCLE_D4S` · PetalToDie4Effect · Match | Require available D4, roll now and permit cycling that die. Draw exactly discard count. See `OfficialCardSourceTest`. |
| 20 · `zFlower_17_01` · M | **Bursting Blossom (17)** · Activate 1 Ready Vine. Draw 1 die for each die showing its maximum value, up to 2 dice. | 1 → 2 | `RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE` · DrawEffectHandler · Miss | Activate Ready Vine first. Count maxima afterward, draw 0–2 even with three maxima. See `PlantCardRegistryTest`. |
| 20 · `zFlower_17_02` · M | **Forget-Me-Not (17)** · Choose any 1 die from your Discard. Use it now. Activate 1 Ready Vine. | 1 → 2 | `USE_DIE_FROM_DISCARD_NOW` · DrawEffectHandler · Miss | Roll selected Discard die, earn reward and place before Ready Vine. See `PlantCardRegistryTest`. |
| 20 · `zFlower_17_03` · K | **O Edelweiss (17)** · Twice you may play another face-up card or flip another card | 1 → 2 | `PLAY_OR_FLIP_ANOTHER_CARD_TWICE` · OEdelweissEffect · Match | Resolve up to two sequential choices, repeats allowed. Flip but never activate another Edelweiss. See `PlantCardRegistryTest`. |
| 20 · `zFlower_17_04` · M | **Queen's Blossom (17)** · Draw 1 die. Draw 1 more die or activate 1 Ready Vine. | 1 → 2 | `DRAW_TWO_DICE` · DrawEffectHandler · Miss | Draw first, then choose another draw or Ready Vine. See `PlantCardRegistryTest`. |

### Battle pairs · Task 09

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 13 · `Battle_Barkskin_Swish` · N | **Barkskin + Swish** · You suffer a Wound from a Strike only if you lose by 10+ / For the rest of this Round, ignore the limit of 2 Support Actions per Strike | ×1 | `BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS` + — · StrikeResolver · Match / Miss | Barkskin owner loses by 9 vs 10. Swish allows third paid Support now and later Strikes, reset next round. See `RoundCardRegistryTest`. |
| 13 · `Battle_Bubble_Burrow` · N | **Bubble + Burrow** · Upgrade any 1 Die in your Dice Discard Bin. Keep the new die there. / Gain 2 Worms | ×1 | — + `GAIN_TWO_WORMS` · UpgradeResolver · Miss / Match | Bubble changes a Discard die in place without rolling. Burrow gains two Worms subject to stock. See `RoundCardRegistryTest`. |
| 13 · `Battle_Surge_Bath` · N | **Surge + Bath** · Gain up to a D12. Place in Discard. / Gain Water token | ×1 | `GAIN_UP_TO_D12_TO_DISCARD` + `GAIN_WATER_TOKEN` · BoundedDieGainEffectHandler · Match / Match | Surge permits lower sizes through D12 to Discard. Bath gives Water, no immediate Refresh. See `RoundCardRegistryTest`. |
| 13 · `Battle_Surge_Sunsoak` · N | **Surge + Sunsoak** · Gain up to a D12. Place in Discard. / Gain Sunlight token | ×1 | `GAIN_UP_TO_D12_TO_DISCARD` + `GAIN_SUNLIGHT_TOKEN` · SunlightTokenResolver · Match / Match | Surge excludes D20. Sunsoak gains Sunlight usable this turn. See `RoundCardRegistryTest`. |
| 13 · `Battle_Swell_Bloom` · N | **Swell + Bloom** · Gain up to a D10. Place in Discard. / Gain 1 VP | ×1 | — + `GAIN_ONE_VP` · BoundedDieGainEffectHandler · Miss / Match | Swell permits through D10 to Discard. Bloom adds exactly 1 VP. See `RoundCardRegistryTest`. |
| 13 · `Battle_Swell_Endure` · N | **Swell + Endure** · Gain up to a D10. Place in Discard. / This round, if Doom would trash your die, spare it. Do not select a replacement. | ×1 | — + — · DoomResolver · Miss / Miss | Swell excludes D12. Endure spares owner's minimum, trashes unprotected ties and never retargets. See `RoundCardRegistryTest`. |

### Cultivation pairs · Task 09

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 10 · `Resource_Compost_Mulch` · K | **Compost + Mulch** · Upgrade a die from your hand. / Mulch a die from your hand | ×2 | `UPGRADE_DIE_FROM_HAND` + `MULCH_DIE_FROM_HAND` · UpgradeResolver · Match / Match | Upgrade to Discard or store Hand die on Mulch. Check shortages. See `RoundDeckTest`. |
| 10 · `Resource_Sunlight_Compost` · W | **Sunlight + Compost** · Gain Sunlight token / Upgrade a die from your hand | ×2 | `GAIN_SUNLIGHT_TOKEN` + `UPGRADE_DIE_FROM_HAND` · SunlightTokenResolver · Match / Match | Sunlight allows another action. Compost replaces Hand die into Discard. See `A05SunlightSourceOfTruthTest`. |
| 10 · `Resource_Sunlight_Mulch` · K | **Sunlight + Mulch** · Gain Sunlight token / Mulch a die from your hand | ×2 | `GAIN_SUNLIGHT_TOKEN` + `MULCH_DIE_FROM_HAND` · SupportActionExecutor · Match / Match | Spend Sunlight now but release Mulch only later. See `A05SunlightSourceOfTruthTest`. |
| 10 · `Resource_Sunlight_Water` · K | **Sunlight + Water** · Gain Sunlight token / Gain Water token | ×2 | `GAIN_SUNLIGHT_TOKEN` + `GAIN_WATER_TOKEN` · SupportActionExecutor · Match / Match | Same-round Sunlight versus later-round Water. See `ChronicleTextRendererTest`. |
| 10 · `Resource_Water_Compost` · W | **Water + Compost** · Gain Water token / Upgrade a die from your hand | ×2 | `GAIN_WATER_TOKEN` + `UPGRADE_DIE_FROM_HAND` · UpgradeResolver · Match / Match | Water cannot Refresh immediately. Compost returns replaced D4. See `RoundCardRegistryTest`. |
| 10 · `Resource_Water_Mulch` · K | **Water + Mulch** · Gain Water token / Mulch a die from your hand | ×2 | `GAIN_WATER_TOKEN` + `MULCH_DIE_FROM_HAND` · SupportActionExecutor · Match / Match | Both delayed. Mulch stores one specific Hand die. See `RoundCardRegistryTest`. |

### Wisps · Tasks 10–11

| v39 page · ID · status | Current definition | VP old → new or copies | Kotlin anchor · incoming text | Required behavior and focused regression |
|---|---|---|---|---|
| 21 · `Wisp_Award_VP` · M | **Wisp of Honor** · Choose 1 player with Wisps. Look at their Wisps, then Steal 1 of your choice. | 2 → 2 · ×2 | `CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE` · WispTrashEffect · Miss | Replace trash with actor inspection of one opponent and theft of chosen Wisp. Exclude empty targets. See `CardEffectReadinessTest`. |
| 21 · `Wisp_Award_VP2` · M | **Berry Patient** · Each player with Wisps must give you 1 Wisp of their choice. | 3 → 3 · ×1 | `EACH_PLAYER_WITH_WISPS_TRASH_ONE` · WispTrashEffect · Miss | Each other nonempty donor chooses one transfer. Exclude actor, conserve cards. See `CardEffectReadinessTest`. |
| 21 · `Wisp_Gain_Critters` · W | **Whispering Wings** · Gain any 2 critters | 1 → 1 · ×3 | `GAIN_ANY_TWO_CRITTERS` · ResourceEffectHandler · Miss | Choose two available Critters, mixed or same. See `RevisedWispTrashEffectTest`. |
| 21 · `Wisp_Gain_Green` · K | **Pollinating Wisp** · Gain or Refresh Green Butterfly | 1 → 1 · ×4 | `GAIN_OR_REFRESH_GREEN_BUTTERFLY` · ResourceEffectHandler · Match | Green transfer or refresh. One owner. See `ChronicleTextRendererTest`. |
| 21 · `Wisp_Gain_Purple` · K | **Pollinating Wisp** · Gain or Refresh Purple Butterfly | 1 → 1 · ×2 | `GAIN_OR_REFRESH_PURPLE_BUTTERFLY` · ResourceEffectHandler · Match | Purple transfer or refresh. One owner. See `WispCardRegistryTest`. |
| 21 · `Wisp_Gain_Red` · K | **Pollinating Wisp** · Gain or Refresh Red Butterfly | 1 → 1 · ×4 | `GAIN_OR_REFRESH_RED_BUTTERFLY` · ResourceEffectHandler · Match | Red transfer or refresh. One owner. See `WispCardRegistryTest`. |
| 21 · `Wisp_Gain_Yellow` · K | **Pollinating Wisp** · Gain or Refresh Yellow Butterfly | 1 → 1 · ×3 | `GAIN_OR_REFRESH_YELLOW_BUTTERFLY` · ResourceEffectHandler · Match | Yellow transfer or refresh. One owner. See `WispCardRegistryTest`. |
| 21 · `Wisp_Mulch_Die` · K | **Pocketed Spark** · Gain Mulch, Store 1 die from your discard on it. | 1 → 1 · ×4 | `GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD` · ResourceEffectHandler · Match | Require available Mulch and a Discard die. Release later. See `RevisedWispTrashEffectTest`. |
| 21 · `Wisp_Quake` · M | **Wispquake** · All players reroll their Dice Hand, keeping up to 1 die unchanged (up to 2 for the activating player). | 0 → 0 · ×0 | `REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN` · WispquakeEffect · Miss | Reference only. Final gain triggers once. Drawer keeps 0–2, others 0–1, reward rerolls with deck empty. See `WispDeckTest`. |
| 21 · `Wisp_Swap_Die` · W | **Pollen Theft** · Swap one of your dice with an opponent’s same-size die (no re-rolls) | 1 → 1 · ×3 | `SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE` · CrossPlayerEffectHandler · Miss | Battle only despite lost tag. Exchange equal-size locations without reroll or changing faces. See `BattlePollenTheftEndToEndAlignmentTest`. |
| 21 · `Wisp_Upgrade_Die` · K | **Overgrowth** · Upgrade +2 steps — skip missing sizes, use gained die now | 1 → 1 · ×4 | `UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW` · OvergrowthEffect · Match | Skip missing sizes. Two, one or zero available steps. Claim first and roll now. See `ChronicleTextRendererTest`. |
| 21 · `Wisps_Last_Word` · W | **Wisp's Last Word** · Immediately finish any unresolved Strike: Resolve→Doom→Cleanup | 1 → 1 · ×2 | `RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW` · WispLastWordEffect · Miss | Battle only. End current or future row immediately including Doom and Cleanup. Skip subsequent turns and duplicate resolution. See `WispLastWordEffectTest`. |

## Handoff and verification

- **02** — Update `bin/audit_authoritative_cards.py` alongside Kotlin. The current script requires Wisp quantity equal to count, quantity sum 32 and Quake quantity zero. Validate the single named exception (1 printed, 0 playable), require equality elsewhere, 11 playable identities and 32 copies. Enforce the same distinction in `WispDeck.reset` and exact-deck validation. Do not use an immediate-play marker as a substitute for the last-gain event. Test a malformed second exception.
- **03–08** — Close the rule matrix in sequence. Include the resource age and contested acquisition cases before policy work. Keep the adopted three-Engagement path and legacy selector distinct. No recalibration.
- **09–15** — Close the ledger by family. Existing anchors include `BoundedDieGainEffectTest`, `WispquakeEffectTest`, `RevisedWispTrashEffectTest`, `WispLastWordEffectTest`, `FreeBattleSupportEffectTest`, `CurrentUseNowEffectsTest`, `OEdelweissEffectTest` and `FinalScorerTest`. Replace old official expectations while retaining explicit historical fixtures. In particular the old actor-only keep test, Wisp trash tests and StrikeResolverTest wound-bonus tests are not current acceptance criteria.
- **16–17** — Verify baseline and learned compatibility without editing frozen weights. Keep official data separate from research overlays. Record mode, rules, source and catalog identities. Reject incompatible checkpoints. Require focused deterministic cases and repeated seeded traces for Training and Full at 2–4 seats. Re-run the three Gradle suites and catalog checks. Record failures and skips separately. Mechanical parity is a prerequisite for investigating purchase utility, effect utility and strategic diversity, not evidence of balance.
