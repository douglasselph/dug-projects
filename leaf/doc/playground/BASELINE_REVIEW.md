# Human Baseline readiness review (PG-01) and reference review (PG-02)

**19 December 2026 · v39-02 · characterization only.** No runtime code, weights or behavior changed. Evidence is in [evidence/pg01/](evidence/pg01/) (hashes in `SHA256SUMS`). Contract: [DESIGN.md](DESIGN.md#readiness-decision).

## Disposition: **Wiring or evidence gap**

The current Human Baseline reproduces exactly: the same seeds give a byte-identical game, and turning traces on changes no decision. No decision has to change to make it a reference or to analyze it offline. What blocks a stamp is the recovery path and the trace evidence, not behavior:

1. The candidate script would not capture the player. It leaves out the weights file and the four card CSVs (see Blockers).
2. Traces show each chosen score but not the alternatives or the strategy-random draws, so a parity check can't point to the first divergent decision.
3. The R-20b questions still stand (PG-02).

Isolating settings per player is **not** needed for the first stamp, because both seats use the defaults. It is needed before any A/B variant (PG-05).

## Provenance

| Item | Value |
|---|---|
| Checkout | `leaf/` in `dug-projects`, branch `card_experiment`, HEAD `8f9f6384e14b884a79a8230cc7286644afbbc107`, clean before this review |
| December snapshot | `~/Downloads/leaf.tgz`, SHA-256 `2b9e319d…4eec8b`, which matches DESIGN.md. Its source and data are identical to the checkout. Only `CLAUDE.md`, `README.md` and `TASKS.md` differ, plus `doc/playground/`, which is new. The archive also lacks untracked local files (`.venv`, `.vscode`, `pom.xml`, …). **Checkout = December source.** |
| Rules | v39-02 PDF `61b6b882c9f4a7a4…48e25` (matches CLAUDE.md) |
| Card data | `Cultivation_Cards - Root.csv` `172a8343…17a5`, `- VF.csv` `46b9ebfe…587957`, `Round_Cards.csv` `551f6fd6…25cf`, `Wisp_Cards.csv` `5860e1a4…09f7f1` |
| Weights | `data/ai/human-baseline-pip-equivalents.properties` `e360c7a2…b2ed` (matches DESIGN.md); 42 keys |
| Other runtime input | `data/research/resync/game-rules-current.properties` `05cbb927…639f` (`GameConfig.battleStructure` default) |
| Not used by HB games | `human-scoring.properties` `2099dc4a…d3`, `decision-experiment.properties` `6d895e8f…7fed3`. They are read only when a caller sets `GameConfig.decisionExperiment`/`humanScoring`, which only the Compost sweep/counterfactual runners do. Exclude them from the reference; record them for those runners. |
| Toolchain | OpenJDK 11.0.33.1, Gradle 8.13, Kotlin 2.0.21 |

## Live construction path

`StrategyProfile.humanBaseline()` → `PlayerDecisionFactory.humanBaseline()` → `GameFactory`, which gives each seat its own `StrategyRandomizer` seeded from `StrategySeedStreams(strategySeed, seat, DECISIONS)`, a reasoning sink and a fresh director. → `HumanBaseline.createDirector` → `HumanBaselineDecisionDirector`. It builds one score engine, one card-scorer registry, one influence registry and one `HumanBaselinePolicy()` per seat, and wires 13 director fields; the plant-effect and Mulch-target wrappers take their defaults.

**Bypass:** `PlayerDecisionFactory.humanBaseline()` takes no policy and no `PurchaseScoreModifier`. A non-default `HumanBaselinePolicy`, including any `ResourcePersonality`, therefore cannot reach a game through the profile path. Only direct construction works: `PlannedBaselineStrategy`, `ShadowBuyStrategy`, `LearnedBuy`, `LearnedCultivationMain` and tests do this.

## Effective inputs by decision area

| Area | Implementation | Inputs, defaults and units | Scope | Overrides that actually reach it | Hard-coded logic and fallbacks |
|---|---|---|---|---|---|
| Cultivation Main/Support | `HumanBaselineCultivationStrategy` with Draw, Plant, Support and resource priorities | Pip weights (water, sunlight, mulch, refresh, upgrade, hold_for_battle, reserve, worm.flip_cost, buy.new_cost_reached); policy reserves 2 Bee/1 Worm/1 Water/1 Mulch, Done = origin 35 | Weights: process. Policy: seat | Policy only by direct construction; weights none | Weak-Plant swing ±8 pts plus an 8-pt nudge (random, not in the weights file). `chooseSunlightMain` = never (interface default; Sunlight is banked for Battle per the Sunlight policy docs). `objectToShortage` = always. Replacement = same chooser. `cultivationMain`/`cultivationSupport` are pass-throughs of HB's reference action. |
| Battle | `HumanBaselineBattleStrategy` with about 55 analyzers | Pip weights (vp, deny.share, wound.snip_battle, worm.held, water, die.gained…, shift.ready_later_share); policy Battle thresholds (close 4, secured 10, hopeless 10, min VP gain 2, Water refresh 2 steps, immediate-resolve lead 5 / support 3, transition scale 100) | Same | Policy reaches the top level only. **About 43 sub-analyzer constructions omit `policy` and make a fresh default** (`BattleMainPriority.plantScore`, `CardScoringHelpers`, `PetalAcquisitionProjection`, `BattleWithdrawalActivationPriority`, …) | `battleMain`/`battleSupport` pass-throughs. Constants in the policy companion. |
| Buy plan and payment | `HumanBaselineBuyStrategy` → `HumanBaselineBuyPlanner` → `PurchaseWorth` | 12 `buy.*` weights, `vp`, `vp.last_cultivation_round`, bee.held, worm.held; policy close-call band (default read from weights) | Planner caches per decision; planned steps per seat | Band through policy; `PurchaseScoreModifier` through direct construction | Up to 2 purchases for hands of 6 dice or fewer, 1 above that. **A hand over 10 dice buys nothing.** 12 typical hands, at least 3 dice, picked by a fixed hash. A Flower taking the last slot is bought only in the final Cultivation round. Payment outside a plan: fewest held-Critter pips, then least overpay, then fewest dice. If the context is empty, it falls back to `MechanicalBuyStrategy`. |
| Effects (Plant, Round, Wisp choices) | `HumanBaselineEffectStrategy` (overrides all 25 choosers) wrapped by `HumanPlantEffectPolicy` (records only) and `HumanMulchTargetPolicy` (delegates) | Card scorers; weights as above | Seat | Policy at top level; same sub-analyzer gap | Interface defaults (`first()`) for DrawOrVine/Shift/Transplant are all overridden by HB. |
| Wisp play | `HumanWispPlayPolicy` | Reference card, otherwise the first legal | — | — | Pass-through |
| Critter reward | `HumanBaselineRewardStrategy` | Reserve 2 Bee/1 Worm; after that a Bee with p = 2/3 | Seat RNG | Policy | p drawn from strategy RNG |
| Wound, Graft placement, Support | `HumanBaselineWoundStrategy`, `…CreaturePlacementStrategy` (adequate growth slots 3), `HumanBaselineSupportStrategy` | Policy plus card scorers | Seat | Policy | — |
| No-effect activation | Director flag `considersNoEffectActivations = true` | Designer 17 Dec | — | — | — |
| Resource personality | `ResourcePersonality` in policy; affects only Cultivation resource acquisition | NEUTRAL by default; 4 named | Seat | **Unreachable through the profile path** | — |
| Score engine and RNG | `BaselineScoreEngine` (ties), `CloseCallChooser` (Buy), reward Bee roll, weak-Plant swing | One `StrategyRandomizer` per seat, separate from mechanical RNG | Seat | Seed via `strategySeed` | Any extra draw shifts every later strategy choice in that seat. Scoring the weak-Plant swing consumes RNG even when the option loses. `StrategyRandomizer.create()` with no seed (default arguments) is non-reproducible. GameFactory always seeds. |
| Shared pip loader | `PipEquivalents.current`: lazy, read once per JVM from a **path relative to the working directory** | 42 required keys, strict parse; `with()` copy exists | **Process** | None. Nothing accepts an injected instance except a defaulted `PurchaseWorth` parameter. 21 production files read `current` directly, and 5 policy defaults read it when a `HumanBaselinePolicy` is constructed. | — |

## Weight coverage map

All 42 keys have production readers, so none are dead. Each key's readers are listed below.

- **Buy** (`PurchaseWorth`):
  - `buy.plant_uses_per_round`, `buy.battle_round_factor`, `buy.growth_pop_use_share`
  - `buy.die_per_lift_pip`, `buy.die_per_pip_below_target`, `buy.die_target_average`, `buy.dice_minimum`, `buy.die_short_per_pip`, `buy.die_last_battle_share`
  - `buy.close_call_band` → policy
- **Value of VP:**
  - `vp`: Buy, card helpers, Battle utility, Flowers/Vines Battle, Wisps.
  - `vp.last_cultivation_round`: Buy and card helpers.
- **Buy reach in Cultivation:** `buy.new_cost_reached` → Draw, Support, Mulch, Compost and card helpers.
- **Resources:**
  - `water`: Cultivation and Water priority.
  - `water.last`: Support.
  - `mulch.battle_premium`: Mulch.
  - `sunlight*`: Sunlight priority.
  - `butterfly*`: Support, Flowers A, Wisps.
  - `bee.held`, `worm.held`: Buy, payment, Wisps, Round effects.
- **Timing:**
  - `refresh.*`, `hold_for_battle.max`: context values, Vines A, policy.
  - `shift.ready_later_share`: Vines A, O Edelweiss.
- **Development:**
  - `upgrade.per_power_behind`, `upgrade.behind_max`: policy.
  - `upgrade.per_later_round`, `upgrade.later_rounds_max`: card helpers.
  - `die.gained_per_cultivation_round`: Round effects.
- **Costs:**
  - `worm.flip_cost`, `reserve.per_unit`
  - `transplant.*`: card helpers.
  - `wound.snip_battle`: Round effects, Vines B.
  - `deny.share`: six readers.

**Constants that set behavior but are not in the weights file:**

- Policy companion values: reserves, Bee probability, Battle thresholds, and hold-for-Battle percentages (30 / 0 / 50).
- Weak-Plant swing (±8, +8).
- Buy search limits (6, 10, 12, 3).
- Card-specific constants beside each scorer.

These are part of the code identity. They do not need to be pulled out for a stamp.

## Blockers for a recoverable stamp

1. **`bin/human_baseline_freeze_candidate` omits effective inputs.** *Resolved 21 Dec (PG-03): the script now writes a full candidate record through `bin/human_baseline_candidate.py`; see TASKS.md.*
   - It hashes only `*.kt|*.csv|*.weights|*.json` under `src/…`, `data/research` and `data/ai`.
   - It therefore misses `human-baseline-pip-equivalents.properties`, `game-rules-current.properties` and the **four official CSVs in `data/`**.
   - It names a stale "5B.12" tag.
   - It records resync CSVs that v39 HB games don't use.
   - It checks only tracked-file cleanliness. (PG-03)
2. **The loads depend on the working directory.** Both `PipEquivalents.FILE` and the `battleStructure` default resolve relative to the working directory. A run from anywhere other than `leaf/` fails or reads different files. (PG-03)
3. **No alternatives or RNG draws in traces.** The chronicle prints the selected score and its parts. The sink receives alternatives, but `ChronicleTextRenderer` drops them, and strategy draws are never logged. Parity therefore stops at "same outcome". (PG-02/03 tracing; observing them must not add draws.)

## Gaps that don't block the first stamp

- **Policy and personality can't vary per seat.** This is because of the profile bypass and the ~43 sub-analyzers that build a fresh default policy. With default settings they behave identically. A non-default policy would reach only part of the player. (PG-05)
- **Pip weights are one per JVM.** Two different weight sets can't coexist in one process. (PG-05: separate processes, or pass an immutable instance.)
- **Offline analysis needs no live change.**
  - Every scorer and strategy takes an injected `StrategyRandomizer` and a `DecisionContext`, and the reasoning sink is public.
  - The constraint is visibility: `src/simulation` is not associated with `main`, so `internal` classes (`HumanBaselineBuyPlanner`, `PurchaseWorth`, director fields) are hidden from an analysis runner there.
  - The fix is either a public read-only seam or putting the analysis entry point in `main`. Neither changes decisions. (PG-11)
  - An analysis must pass its own randomizer, because scoring can consume strategy RNG.

## Known strategic quirks (findings, not defects)

- **The twelve-hand measure depends on zone order.** The same dice in a different Supply order give different worths: Root Four More 20.40 vs 19.12, Vine's the Limit 29.07 vs 27.60. Moving dice into the Hand changes them too: the toss-up pair is 50.75 with an empty hand vs 48.00 with D8:7 D6:5 in hand. This explains the R-20b figures and is not code drift. The recorded 30.35 / 20.40 / 29.07 reproduce exactly with Supply order D6 D6 D8 D8 D10 D10. A convention is needed in PG-02.
- **Toss-up:** both Roots beat Vine's the Limit by 21 pips or more, which is outside the close-call band, so the pair is always bought. With 3 or 4 Plants already grafted, Vine's the Limit rises to 41.4 (weight 0.32) but the pair still wins. The designer preferred both Roots; per contract this was not forced.
- **Critter top-up spends the whole reserve.** With 10 in dice plus 2 Bees and a Worm, the plan buys Root Awakening twice using all three Critters (worth 51.97 net of their 8 held pips). Cultivation still values Buy reach as if 2 Bees and 1 Worm were kept (R-20b open item 3).
- **Early three-way near-tie:**

  | Plan | Worth |
  |---|---|
  | Root Four More ×2 | 54.33 |
  | D6 + Root Four More | 54.17 |
  | D12 | 54.00 |

  The band picked the D6 with this seed. Buying a D6 into an average-3.0 pool is the fitted dice rule working as designed.
- **Final Cultivation, 12 to spend:**

  | Plan | Worth |
  |---|---|
  | Root Four More ×2 | 30.25 |
  | Vine's the Limit | 28.0 |
  | Root Loot | 27.8 |
  | Low & Behold | 27.6 |
  | Root Awakening | 27.1 |

  These are all within the band, so the late purchase is close to random by design.
- **Sunlight is never spent on an extra Cultivation Main**, consistent with the Sunlight policy docs.
- **A Buy with more than 10 Hand dice purchases nothing.** This is a guard and was not observed in play.

## Characterization evidence

| Fixture (contract) | Captured | Where |
|---|---|---|
| Round 5 toss-up, 7 and 5 spendable, D6/D8/D10 ×2, no Plants | Yes: hand, legal plans, worths, every part, payment, band weights, RNG draw; plus a three-die hand variant | `buy-fixture-traces.txt` |
| Three and four existing Plants, Vine vs pair | Yes (second step visible in plan parts) | same |
| Seven-die hand, last Cultivation, close call, nonpositive plan, Critter payment | Yes | same |
| Twelve designer die scenarios A–L | Reused: `DesignerScenarioTest` passes | `./gradlew test` |
| Root Loot Ready vs Spent (Cleanup, refill, Root target) | Yes. One real 2-player game on the first-game Grove (seeds 4 / 5): 44 choices by Root Loot owners (34 Ready, 10 Spent), every scored option, the die drawn, the state after each Cleanup. An observe-only wrapper; the same seeds unwrapped give the same purchases and final scores (P1 49, P2 43). | `root-loot-traces.txt` |
| A player who already holds a Growth Pop; both branches crossing five | **Not captured.** | Deferred to PG-02 |
| Full games | Acceptance replay matrix passes. One 2-player pilot-Grove game (seeds 19121 / 29121) run twice: identical chronicle SHA `8f846b96…`. The same game without detail has the same purchases, grafts and final score (P1 44, P2 50). | `chronicle-…`, `summary-…` |

### Root Loot in play (seed 4)

Both players grafted Root Loot (P1 in round 2; P2 in rounds 3, 8 and 9). Counting each Cultivation choice an owner faced:

| Root Loot | Supply | Choices | Root Loot score | Taken |
|---|---|---|---|---|
| Ready, no Main Action left | any | 15 | not legal | — |
| Ready | empty | 7 | −65 | never |
| Ready | two sizes or more | 4 | 53–58 (draws the biggest: +18 to +26, less hold for Battle) | never; a Plant, Growth Pop or Round effect scored higher |
| Ready | one size | 8 | 20–67 (no draw credit; only Refresh credit or hold cost) | never |
| Spent | any | 10 | not legal | — |

- **Root Loot was never activated on its own in Cultivation.** Both Cultivation uses came through Vine's the Limit activating it as its Root (rounds 8 and 9). The target was the biggest Supply die each time (D12; D20 over D12). Three Battle uses drew a D20, the only size in Supply.
- **Cleanup:** a Spent Root Loot came back Ready only through the all-Spent Refresh (P1 round 3, P2 round 4). The Supply was often empty after Cleanup. Root Loot is then still offered, at −65.
- **Candidate defect, for the designer (PG-02): the last Ready Root Loot loses to a Draw of the same die.** Round 6, the Cultivation right before a Battle: P2 has 1 of 6 Plants Ready (Root Loot), Supply D20 D20. Draw scores 89 (a D20). Root Loot scores 67: origin 35 plus Refresh credit 32, with no credit for the D20 it draws. Activating it would draw the same D20 and also Refresh five Spent Plants, so it is strictly better, yet a Draw was taken. The same happened with the second Main Action (Supply D20).
  - Cause: R-12 scores Root Loot as "a Draw of the biggest Supply die" only when the biggest beats the smallest. With one size it adds nothing, on the agreed rule "avoid it when a plain Draw does the same".
  - Not changed: fixing it changes decisions.

The traces are produced by new tests: `src/integration/kotlin/dugsolutions/leaf/integration/v35/playground/RootLootCharacterizationCaptureTest.kt` (writes `build/playground/pg01-root-loot-traces.txt`), and `src/test/kotlin/dugsolutions/leaf/v35/playground/BaselineCharacterizationCaptureTest.kt`. It writes `build/playground/pg01-buy-fixture-traces.txt` and asserts only that two captures match.

### Commands run (19 Dec 2026, from `leaf/`)

| Command | Result |
|---|---|
| `./gradlew test --tests '*BaselineCharacterizationCaptureTest'` | Passed: two captures identical |
| `bin/baseline-game --detail --players 2 --grove 213414324 19121 29121` (×2) and without `--detail` | Completed; chronicles identical; no-detail outcome identical |
| `./gradlew simulationTest --tests '*V39AcceptanceGameReplayTest'` | BUILD SUCCESSFUL, 30 tests, 0 failures |
| `./gradlew test` | BUILD SUCCESSFUL, 2213 tests, 0 failures, 0 skipped |
| `./gradlew integrationTest -x test --tests '*RootLootCharacterizationCaptureTest'` | Passed: two captures identical, parity with the unwrapped game |
| `./gradlew integrationTest` (includes `test`) | BUILD SUCCESSFUL: unit 2213, integration 129, 0 failures |
| Not run | full `simulationTest`, Python suites, catalog audit. No runtime code changed. |

## Next (PG-02 inputs)

- Choose the twelve-hand convention: order-independent or as is.
- Capture the Growth Pop fixture.
- Decide the Root Loot last-Ready case below.
- Decide the toss-up uses question and the Critter reserve.
- Make alternatives and strategy draws observable without changing draws.

---

# PG-02 · Reference review and candidate

**20 December 2026 · v39-02 · approved behavior changes.** The original (PG-01) stays in [evidence/pg01/](evidence/pg01/) as evidence only. The corrected player is a separately identified **candidate**: source `74315462` (branch `card_experiment`), weights `e360c7a2…b2ed` (unchanged), card CSVs and rules properties unchanged. Its fixtures are in [evidence/pg02-candidate/](evidence/pg02-candidate/) (hashes in `SHA256SUMS`). No identity is stamped here (PG-03).

## R-20b disposition: **closed**

Every open R-20b question now has a designer answer, a classification and a named test. The table also covers the other items PG-02 asked to inspect.

| Item | Class | Designer answer (date) | Candidate behavior | Test |
|---|---|---|---|---|
| Root Loot reversal: last Ready Root Loot lost to a Draw of the same D20 (89 vs 67) | **Defect, fixed** | Credit the die (19 Dec) | Root Loot always scores as a Draw of the die it takes, minus 1 point so a plain Draw wins a tie. As the last Ready Plant the Refresh credit (+32) makes it beat the Draw. Not last Ready, one Supply size: the Draw still wins. | `DesignerScenarioTest.ReferenceReview` (2), `R08RootsCardPlayTest` "Loot scores as a Draw of the die it takes…" |
| Twelve-hand measure depended on zone order | **Defect, fixed** (convention chosen) | Next hand only (19 Dec) | All 12 hands are the next dice in draw order (Supply, then Discard); they differ only in hashed faces. The same dice in any Supply order give the same worth (Root Four More 20.40, Vine's the Limit 26.68 in all three orders). | `DesignerScenarioTest.ValueBasedBuy` "…measured on the next hand…", "…different order give a Plant the same worth" |
| Reserve difference: Buy spent every Critter, Cultivation judged reach with 2 Bees and 1 Worm held back | **Defect, fixed** | Cultivation like Buy (19 Dec) | Cultivation counts every Bee and Worm toward reachable Buy costs, as Buy spends them. | `ReferenceReview` "Cultivation counts every Bee and Worm…", `HumanBaselinePolicyTest` |
| Empty-Creature toss-up (round 5, 7 and 5 spendable, no Plants): pair beats Vine's the Limit outside the band | **Recorded disagreement** | Keep, record it (19 Dec) | Unchanged: Root Awakening + Root Four More 47.82; Vine's the Limit 26.68. The designer called it a toss-up; per contract no tie was forced. | Buy fixture |
| Historical four-player loop: in a final Battle HB spent a Sunlight on an extra Main that gained a Sunlight, forever | **Defect, fixed** | Fix HB scoring (19 Dec) | A Sunlight-funded Main that gains a Sunlight funds nothing and is never chosen. The rule is unchanged. | `SunlightBattleSpendingValueTest` designer scenario; `BattlePacingABBatchTest` 4/4 |
| Growth Pop: three and four Plants, both branches crossing five, a player already holding one | **As designed** | Growth Pop credit (18 Dec) | Captured 20 Dec with Growth Pops on, as in Full games (the earlier fixtures had the switch off). Four Plants, none earned: every Plant gets the credit on the step reaching five; the pair 65.37 still beats Vine's the Limit 61.77, now inside the band (weight 0.725). Three Plants: only a pair's second purchase reaches five (pair 68.03; Vine's the Limit 41.08, no credit). Five already earned and held: no credit, worths equal the switch-off fixture (47.82 / 41.08). Seven Plants, five held: the purchase reaching eight gets the credit (Vine's the Limit 36.91). | Buy fixture (four Growth Pop sections) |
| Fitted dice rule | **As designed** | Scenarios A–L (18 Dec) | Unchanged; all twelve pass. The early three-way near-tie now picks D12 (54.00) over Root Four More + D6 (53.88), inside the band. | `DesignerScenarioTest.ValueBasedBuy` |
| Unproductive activations (card-play sweep, 72 failing games over 40 seeds) | Mostly **test too strict**; three **defects, fixed** | 17 Dec rules; 19–20 Dec answers below | See *Card play* below. | `cardPlayExhaustiveTest` 36/36 |

## Card play: sampled seeds and the exhaustive check

Fixed per-card seeds were replaced (designer, 19 Dec, "seed range"): a normal run starts each card test at a random seed in 1–40 and moves forward until the card has been bought and used; every use found is checked. A failure names its seed; `-Dleaf.cardplay.seed=N` replays it. `./gradlew cardPlayExhaustiveTest` plays all 40 seeds for every card and writes `build/playground/cardplay-exhaustive/<card>.txt`. No seed was chosen to make a test pass.

**Defects found and fixed (changed decisions):**
- **Double Down's bonus draw** was valued in Battle when no Strike Square had room, so the engine drew nothing. It now counts only with room.
- **Forced losses scored zero** (designer, 20 Dec: "should evaluate negatively; it should not bottom out at zero"). On a Roll, Root Cause and Vine and Punishment now score their real expected change. On a Roll with only a D6 showing 6 scores −1.5 pips. Root Cause with a D6 showing 6 and a D10 showing 7 scores −3 pips (seed 32, where HB had activated it as "no loss").
- **Battle Double Down** was judged by raw pips in the test; by the Strikes, doubling a D8 showing 3 in a tied Strike beats a D20 showing 12 in a Strike already won. HB was right; test corrected (designer, 19 Dec).

**When a use need not gain** (one shared rule, `CardPlayGame.Evidence.mustGain`):
- the last Ready Plant spent to trigger a Refresh (17 Dec rule; Vine Yield confirmed 19 Dec);
- a free Growth Pop activation (designer allowed it for Vine Yield; **applied to every card by me**);
- a use chained from another card, which is judged by that card's choice (**mine**);
- a Main Action taken when Draw was not legal (designer, 20 Dec). In Double Down seed 5 the Supply was empty and every die at its max: Double Down for nothing (35) beat Mulch (29) and Upgrade (4). The card-play test cannot see Round Effect scores, so the designer scenario guards that case.

**Also extended by me, flagged for review:** the Refresh exemption covers a card whose effect ran but gained nothing, not only one with no performable part; Root Awakening no longer has to gain on the face now (its lasting bigger die is weighed by the 17 Dec rule), but still has to pick the best target. Berry Tasty, Rise and Vine and Vine's the Limit must gain something each use (a raise, a new die, or Mulch stored by the Root they activate). An activation made only to spend a card must be followed by a Refresh.

**Limitations kept:** Forget-Me-Not and Root & Scoot are covered by Battle use only (Forget-Me-Not was used in Cultivation in 0 of 40 seeds; designer, 19 Dec). The card-play checks see outputs, not alternatives.

**Adverse examples kept:** the 72 games of the first exhaustive run, by card and seed, and the probes above (Low & Behold seed 26, 67 vs Draw 59; Saplink Trellis seed 14, 67 vs 51; On a Roll seed 19, 67 vs 51; Root Cause seed 32; Double Down seed 5) are listed in this section and the completion record. The final run's reports show 0 failing games.

## Original vs candidate

| Fixture | Result |
|---|---|
| Buy fixtures | Same selections in every position but one: the early three-way near-tie picks D12 instead of Root Four More ×2 (both inside the band). Selected worths move by up to 3.3 (Critter top-up: 51.97 → 48.67, Root Awakening ×2 still chosen). The largest change is an unselected plan: Root Loot in the seven-die hand, 10.0 → 23.15, now that its die counts. |
| Root Loot game (seeds 4/5) | Recaptured. The capture still matches the same game without the observe-only wrapper. |
| Pilot game (seeds 19121/29121) | Two runs give an identical chronicle (`c5ff6c4c…`); without detail, the same outcome. **First changed line:** round 1, P2's Draw scores 59 instead of 61 (the Bee just gained now counts toward Buy reach); same choice. **First changed decision:** round 3, P1 with 11 to spend buys Low & Behold instead of Vine's the Limit. Final: P1 59, P2 33 (original P1 44, P2 50). |

## Remaining limits

- With Growth Pops on, the four-Plant toss-up becomes a real close call (Vine's the Limit weight 0.725), so the designer's toss-up view and HB now partly agree there; with three Plants or Pops off, the pair wins outright.
- Chronicles still omit alternatives and strategy-random draws. The Buy fixtures show both (PG-03 tracing).
- Cultivation's Buy-reach credit does not deduct the held worth of the Critters it counts (Buy does). Reported, not changed.
- The Root Loot −1 point tie-break is mine; its size is not from a designer scenario.

### Commands run (20 Dec 2026, from `leaf/`)

| Command | Result |
|---|---|
| `./gradlew test` | 2223 tests, 0 failures; after adding the Growth Pop positions, 2224, 0 failures |
| `./gradlew integrationTest --continue` | 4m38s: unit 2223, integration 128, 0 failures (sampled seeds) |
| `./gradlew cardPlayExhaustiveTest --continue` | 16m07s: 36 tests, 0 failures; every report "failing games: 0" |
| `./gradlew simulationTest --continue` | 10m02s: 332 tests, 1 failed (`CardPlayInventoryTest`: inventory stale), 1 skipped; includes `V39AcceptanceGameReplayTest` |
| `./gradlew runCardPlayInventory`, then `simulationTest --tests '*CardPlayInventoryTest'` | Only the *Logic* column changed (`SunlightBattleSpendingValue` now names the Sunlight effect); 4/4 pass |
| `python3 -m unittest discover -s bin/tests -p 'test_*.py'` | 69 tests, OK |
| `bin/baseline-game --detail --players 2 --grove 213414324 19121 29121` (×2) and without `--detail` | Identical chronicles; same outcome |
| `sha256sum -c SHA256SUMS` in `evidence/pg01` and `evidence/pg02-candidate` | All OK |
