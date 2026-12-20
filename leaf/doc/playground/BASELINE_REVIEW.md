# Human Baseline readiness review (PG-01)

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

1. **`bin/human_baseline_freeze_candidate` omits effective inputs.**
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
