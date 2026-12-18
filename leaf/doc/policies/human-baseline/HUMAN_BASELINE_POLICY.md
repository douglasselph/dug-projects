# Human Baseline Policy and Tuning Knobs

This document describes the shared, experiment-friendly policy layer used by the canonical **Human Baseline** strategy.

The implementation is:

```text
src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/HumanBaselinePolicy.kt
```

The central design rule is:

```text
companion-object default
        ↓
overridable HumanBaselinePolicy method
        ↓
strategy / scorer
```

Production strategy code should not scatter copies of the same threshold or read the companion defaults directly. It should ask the injected `HumanBaselinePolicy` for the behavior it needs.

This gives two useful tuning levels:

1. **Simple experiments** can construct `HumanBaselinePolicy` with different constructor values.
2. **Context-sensitive experiments** can subclass `HumanBaselinePolicy` and override one method without changing production strategy code.

The canonical policy can be supplied through:

```kotlin
DecisionDirector.humanBaseline(policy = ...)
```

so simulation experiments can alter Human Baseline assumptions while leaving the game engine and mechanical RNG untouched.

## Resource personalities (configuration only)

`HumanBaselinePolicy` now optionally accepts an immutable `resourcePersonality` setting. Each player may use a distinct named or custom Water/Sunlight/Mulch profile through `DecisionDirector.humanBaseline(policy = ...)`. It is **not** an expert weight or a replacement for any existing reserve/priority calculation in the current changeset. For configuration, examples and future behavioral acceptance, see [Resource Personalities — Configuration and Wiring](RESOURCE_PERSONALITIES_CONFIGURATION.md).

## 0. One value scale and the weights file (R-12, 17 Dec 2026)

**Principle (designer).** Every Human Baseline choice is driven by its measured expected gain, on the scale of drawing a die (worth its average roll). In Cultivation a choice scores **35 + 4 points per expected pip**: a D4 Draw 45, a D6 49, a D10 57. Done, after both Main Actions, is 35. A Support scores 35 plus the pips it gains, less what it spends. In Battle the measure is each Strike Square's total and what it does to the Strike.

**Weights.** An effect with no direct pip value gets a weight in pips, kept in one editable file: [`data/ai/human-baseline-pip-equivalents.properties`](../../../data/ai/human-baseline-pip-equivalents.properties). The Human Baseline reads it at start-up. Every key is required and an unknown key is an error (`PipEquivalentsTest`). The file names, for each weight, the designer scenarios that set it. Each scenario is a test named "designer scenario: ..." in `DesignerScenarioTest`.

| Weight | Pips | Set by |
|---|---|---|
| `vp` / `vp.last_cultivation_round` | 5 / 12 | Scenarios: 1 VP beats a D6 Draw and is about even with a D10; in the last Cultivation round it beats any Draw ; in Battle (R-13) a VP outside a Strike is 5 points at 1 per pip of margin: above a +4 Raise that changes nothing, below a Raise that secures, ties or flips a Strike |
| `buy.new_cost_reached` | 3 | Scenarios at 12 and 15 with a wanted Flower in reach; counted once per choice; Draw gets it weighted by its chance |
| `water` / `water.last` | 7 / 8 | Scenarios: D8@2 not rerolled; D20@3 rerolled with 2 Water; last Water needs D20@2 |
| `mulch.battle_premium` | 3 | Scenario: a stored D8 is kept after the Main Actions |
| `butterfly` / `butterfly.refresh_due` | 3 / 0 | Scenarios: D10@3 not rerolled mid-cycle; rerolled when a Refresh is due |
| `sunlight` (+ `battle_next`, `per_held`, `surplus`) | 4 (+0.5, −0.25, floor 1) | Scenarios: first and second token beat a D6 Draw |
| `refresh.last_ready` (+ restored share, max) | 3 (+1 per 100, max 5) | Scenario: a +1 Kindred as the last Ready Plant beats a D6 Draw; only *other* Spent Plants count |
| `hold_for_battle.max` | 7.5 | Scenario: with Battle next, Draw a D6 rather than spend Four More for +4. R-14 (designer): the full cap is the hold cost of every on-scale card, before the existing reductions; off-scale cards keep 30% of their Battle base, capped. Scenario: last Cultivation round, Draw a D6 rather than pay a Worm for Vine and Dine's +5 |
| `upgrade.*` | 0.25 per power behind (max 2.25); 0.75 per later round (max 5) | Scenario: a lasting upgrade gaining 1.5 now beats a D4 Draw; applies to Root Awakening too |
| `worm.flip_cost`, `reserve.per_unit` | 6.25, 3.75 | Converted from the old numbers; the designer was unsure (keeping the Worms is fine) |
| `transplant.spent_swap`, `transplant.itself_last` | 7.5, 3.75 | Converted from the old numbers (R-08 agreed play) |
| `shift.ready_later_share` | 0.85 (a share) | R-13 scenarios: Shift Happens readying Root Four More for later is a toss-up with a D6 Draw; Root on a Roll loses; strong cards win |
| `wound.snip_battle` | 450 (Battle points) | R-14 scenarios: a Snip beats a +4 Raise that changes nothing; a +4 Raise that wins a Strike beats a Snip |
| `deny.share` | 0.75 (a share) | R-14: they can often get the same swing another way; also applies to Shift Happens's denial |

**Calibration table.** [CARD_CALIBRATION.md](CARD_CALIBRATION.md), generated with the inventory, lists each card's Cultivation base, whether it is on the scale, and the pips it must gain to beat a D6 Draw. The twelve Roots are on the scale. Each later batch (R-13 to R-19) moves its own cards. Until then, Wisps and off-scale Plants used as Growth Pops keep their old comparison with Done (the 20-point gap from 55 to 35 is subtracted).

## 1. Why this layer exists

Milestone-2 review found that several cross-cutting Human Baseline assumptions were starting to live in different places. The clearest example was Critter reserve behavior:

- certified Buy behavior protects 2 Bees and 1 Worm;
- Cultivation purchase-threshold calculations historically counted all Critters as purchasing power;
- generic reserve helpers had separate neutral defaults.

The policy layer separates **what Human Baseline wants** from **the lower-level mathematics used to measure it**.

For example:

```text
HumanBaselinePolicy
    protectedCritterReserve(...)
        ↓
ResourceReserveHeuristics
    computes surplus / deficit / spend penalty
```

`ResourceReserveHeuristics`, `DevelopmentTargetHeuristics`, and similar helpers remain reusable neutral math. `HumanBaselinePolicy` supplies the Human Baseline assumptions that should be shared across decision areas.

## 2. PriorityScore tuning scale

Human Baseline scores are relative preference points, not percentages and not game values. Final scores may exceed 100 after adjustments.

For cross-cutting tuning, use this approximate interpretation:

| Adjustment | Intended meaning |
|---:|---|
| 1–4 | tiny preference / tie influence |
| 5–9 | modest nudge |
| 10–19 | meaningful preference |
| 20–29 | strong preference |
| 30+ | usually decision-dominating |

This scale is intentionally approximate. Its purpose is to make a constant such as `+9` understandable to a human reviewer.

## 3. Current canonical defaults

The current shared defaults are:

| Knob | Default | Intent |
|---|---:|---|
| `DEFAULT_PROTECTED_BEE_RESERVE` | 2 | normally preserve 2 Bees on the way into Battle |
| `DEFAULT_PROTECTED_WORM_RESERVE` | 1 | normally preserve 1 Worm on the way into Battle/Flip flexibility |
| `DEFAULT_PROTECTED_WATER_RESERVE` | 1 | soft Cultivation reserve for Water |
| `DEFAULT_PROTECTED_MULCH_RESERVE` | 1 | soft Cultivation reserve for stored Mulch |
| `DEFAULT_GRAFT_ADEQUATE_GROWTH_SLOTS` | 3 | 3+ future Vine-growth slots count as ADEQUATE rather than accumulating value per raw slot |
| `DEFAULT_CULTIVATION_DICE_DEFICIT_POINTS_PER_POWER` | 1 | one score point per missing dice-power point (weights file `upgrade.per_power_behind`, 0.25 pips) |
| `DEFAULT_CULTIVATION_DICE_DEFICIT_MAX_BONUS` | 9 | cap development need at a modest nudge (weights file `upgrade.behind_max`, 2.25 pips) |
| `DEFAULT_CULTIVATION_DONE_SCORE` | 35 | benchmark remaining Support opportunities must beat: the Draw origin (55 before R-12) |
| `DEFAULT_CULTIVATION_RESERVE_SPEND_PENALTY_PER_UNIT` | 15 | penalty for spending a protected Worm (weights file `reserve.per_unit`, 3.75 pips); Water and Mulch carry their worth instead |
| `DEFAULT_LOW_PLANT_PRIORITY_PERCENTAGE` | 90 | when below the low-Plant floor, prefer the Plant category 90% of the time |
| `DEFAULT_LOW_PLANT_FLOOR` | 2 | state-based Plant-count safety floor; applies regardless of round/Battle history |
| `DEFAULT_BUY_PLANT_EQUIVALENT_DICE_POWER_PER_CARD` | 15 | Buy balance treats one grafted Plant as 15 die-side development points |
| `DEFAULT_BUY_BALANCE_DIFFERENCE_FOR_85_PERCENT` | 3.0 | a 3-point Buy imbalance gives the weaker category an 85% preference |
| `DEFAULT_BUY_PLANT_COST_TIER_EXPONENTIAL_BASE` | 1.89 | raw Plant-tier preference is roughly 2/4/7/13/25/48% across six standard tiers |
| `DEFAULT_BUY_BEE_ODDS_MULTIPLIER_PER_ADDITIONAL_BEE` | 2.0 | each additional owned Bee doubles Buy tier-step odds |
| `DEFAULT_BUY_DIE_BEE_D4_BASE_ODDS` | `1/24` | one Bee gives D4→D6 about 4% starting probability |
| `DEFAULT_BUY_DIE_BEE_ODDS_GROWTH_PER_TIER` | ~2.8845 | each higher die tier increases one-Bee upgrade odds, reaching 50% at D10→D12 |
| `DEFAULT_BUY_PLANT_BEE_BASE_ODDS` | 0.25 | one Bee gives an eligible Plant bridge 20% probability |
| `DEFAULT_BUY_WORM_BASE_ODDS_AT_TWO_WORMS` | `1/19` | two Worms give an exact one-point Buy bridge about 5% probability |
| `DEFAULT_BUY_WORM_ODDS_MULTIPLIER_PER_ADDITIONAL_WORM` | 2.0 | each Worm beyond the second doubles Worm-bridge odds |
| `DEFAULT_BUY_PLANT_NORMAL_VP_POINTS_PER_VP` | 1 | ordinary Plant buying keeps VP secondary to reusable effect value |
| `DEFAULT_BUY_PLANT_END_GAME_VP_POINTS_PER_VP` | 5 | end-game Plant-buying window strongly emphasizes projected VP |
| `DEFAULT_BUY_PLANT_DIVERSITY_PENALTY_BASE` | 10.0 | maximum per-owned-copy diversification pressure for a very weak current purchase |
| `DEFAULT_BUY_PLANT_DIVERSITY_VALUE_SCALE` | 15.0 | exponential scale that makes duplicate pressure fade as current purchase value rises |
| `DEFAULT_BATTLE_TRANSITION_SCALE` | 100 | spacing between named Battle Swing transition tiers |
| `DEFAULT_BATTLE_CLOSE_MARGIN` | 4 | Live-Threat margin defining a close Battle contest |
| `DEFAULT_BATTLE_SECURED_LEAD` | 10 | Live-Threat lead treated as secured-for-now |
| `DEFAULT_BATTLE_HOPELESS_DEFICIT` | 10 | Score-Benchmark deficit treated as potentially hopeless |
| `DEFAULT_BATTLE_MINIMUM_MEANINGFUL_VP_GAIN` | 2 | default VP gate for substantial Support commitment |
| `DEFAULT_BATTLE_WATER_REFRESH_MIN_IMPROVEMENT_STEPS` | 2 | minimum improvement steps for Battle Water Refresh |
| `DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_LEAD` | 5 | minimum lead for the immediate-Strike-resolution Wisp |
| `DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_OPPONENT_SUPPORT` | 3 | minimum live-contender Support capacity for that Wisp |
| `DEFAULT_HOLD_FOR_BATTLE_PERCENT_OF_BATTLE_VALUE` | 30 | holding cost of spending a Ready Plant in Cultivation before Battle, as a share of its Battle base score (see §3b) |
| `DEFAULT_HOLD_FOR_BATTLE_MAX_PENALTY` | 30 | cap on that holding cost (weights file `hold_for_battle.max`, 7.5 pips) |
| `DEFAULT_HOLD_FOR_BATTLE_TWO_ROUNDS_AWAY_PERCENT` | 0 | share of the holding cost kept when Battle is two rounds away. Designer, 17 Dec (R-15): none, "a lot can happen in a full extra round" (was 50). Scenario: Rise and Vine chained into Root Four More beats a D6 Draw two rounds out |
| `DEFAULT_HOLD_FOR_BATTLE_WITH_WATER_PERCENT` | 50 | share kept while holding Water, which can Refresh |
| `DEFAULT_GROWTH_POP_PLANT_PRIORITY_PERCENTAGE` | 90 | when a Plant purchase would reach 5 or 8 grafted Plant cards (a Growth Pop), buy a Plant rather than dice 90% of the time |

The approved Critter Reward contract adds one additional shared tuning knob during R1-C:

| Knob | Approved default | Intent |
|---|---:|---|
| post-reserve Bee probability | `2.0 / 3.0` | once the protected Bee/Worm minimums are both satisfied, choose Bee with 2/3 probability and Worm with 1/3 probability in the otherwise-neutral case |

R1-C must expose this as a companion-object default plus overridable `HumanBaselinePolicy` access. The existing protected Bee/Worm defaults already supply the approved 2-Bee/1-Worm minimum and must likewise be consumed through policy access rather than copied into the reward scorer. The exact production identifier/signature should follow the existing policy conventions when R1-C is implemented.

These values are strategy defaults, not game rules.

Card-specific and action-specific values do **not** belong here. For example, the base score of Queen's Blossom or the low-roll bonus inside `MulchPriority` should remain beside those scorers. `HumanBaselinePolicy` is intentionally limited to assumptions that several decision areas may need to share.

## 3b. Hold or use a Ready Plant; Growth Pop buys (17 Dec 2026)

Designer direction: a spent Plant stays spent until the all-Spent Refresh or Water, so a sensible human keeps the Plants the coming Battle will use, unless spending one now is clearly worth it. Detailed planning of a particular Battle sequence across turns is left to trained players.

- **Where:** `PhasePreservationValue` (`baseline/context/HumanBaselineContextValues.kt`), applied by `PlantActivationPriority` to Cultivation activations as the adjustment "Hold for Battle".
- **When it applies:** Battle is next, and this activation does not itself Refresh the Creature (two rounds away the share is 0 since R-15). An on-scale card is never treated as surplus to Battle's Main Actions: its Battle base is the shared origin.
- **Surplus Plants cost nothing:** Battle can activate only so many Plants: 2 Main Actions, plus held Sunlight, earned Growth Pops and chain links (other Ready Plants whose effect activates a Root or Vine; O Edelweiss counts 2). A Plant is surplus when at least that many other Ready Plants are worth as much or more in Battle.
- **Reductions:** holding Water halves it; a two-action Refresh opportunity halves it again.
- **Using it anyway:** the card's own score already includes what this use gains now (for example a better Buy tier), so a strong use still wins.
- **Growth Pops:** both Buy paths (`HumanBaselineBuyStrategy` and the look-ahead `HumanBaselineBuyPlanner`) choose the Plant category at `DEFAULT_GROWTH_POP_PLANT_PRIORITY_PERCENTAGE` when a Plant purchase would reach a threshold not yet earned (`PurchasePriority.reachedGrowthPop`), and only when the Growth Pop switch is on (`GroveView.growthPopsEnabled`).

These are best guesses; they are the settings a later Tuned Baseline would search (`TASKS.md`, R-22).

## 3a. Graft Placement topology threshold

Graft Placement obtains its bounded topology threshold through:

```kotlin
policy.graftAdequateGrowthSlots(context)
```

The canonical default is `3`, producing the approved bands: `BOXED IN` at 0 future Vine-growth slots, `CONSTRAINED` at 1-2, and `ADEQUATE` at 3 or more. The placement scorer assigns value to the band, not to every raw slot, so 5 open positions do not outrank 4 merely because the count is larger. Experiments can change the constructor value or override the policy method for a particular player/context without changing Creature legality.

## 4. Protected Critter reserve

The canonical method is:

```kotlin
policy.protectedCritterReserve(context)
```

The default returns:

```text
2 Bees
1 Worm
```

Buy now obtains its reserve from this method rather than from Buy-local constants. `PaymentPriority` does the same.

The `DecisionContext` parameter is deliberate even though the default policy is currently constant. A simulation can override the reserve contextually, for example:

```kotlin
object : HumanBaselinePolicy() {
    override fun protectedCritterReserve(context: DecisionContext) =
        if (context.progress.isFinalCultivationRound) {
            ResourceReserveTargets(bees = 1, worms = 0)
        } else {
            ResourceReserveTargets(bees = 2, worms = 1)
        }
}
```

That experiment changes Human Baseline strategy assumptions only. It does not change the rules of the game.

## 5. Normal purchasing power

The canonical method is:

```kotlin
policy.normalPurchasingPower(context)
```

It represents what Human Baseline should normally think of as spendable during Cultivation:

```text
current Hand dice
+
Bee value above protected Bee reserve
+
Worm value above protected Worm reserve
```

Protected Critters are therefore not casually counted as ordinary purchasing power.

The Buy planner makes the reserve deliberately soft in two narrow ways. First, a Bee may be spent from inside the normal two-Bee reserve when a shared probability gate approves a one-tier purchase bridge. This is not generic extra purchasing power: it is a specific D4→D6 / D6→D8 / D8→D10 / D10→D12 bridge, or a Plant bridge where +2 reaches the next legal standard Plant price tier. Second, if at least two Worms are owned, a much lower-probability Worm gate may spend one Worm when the desired purchase is exactly one point above the dice-group budget. One shared Bee willingness roll and one shared Worm willingness roll are reused across every candidate grouping in the same planning pass.

Buy still has no special protected-Critter exception for D20 or cost-17 Flower. Premium prices compete through the same development, two-purchase grouping, and overpay rules as other purchases.

Plant selection within a chosen cost tier now also uses policy-controlled time-sensitive VP and diversification. `buyPlantVpPointsPerProjectedVp(context)` contributes 1 point per projected VP during ordinary engine building and 5 during the end-game Plant-buying window. That window is defined publicly and structurally: the current phase is Cultivation and `battleRoundsRemaining == 1`; it can span multiple Cultivation rounds in the final block before the last Battle. `buyPlantDiversityPenaltyPerOwnedCopy(context, currentPurchaseValue)` applies a per-copy preference for variety, but the penalty decays exponentially as the card's current effect+VP purchase value grows. This allows a weak high-VP card to be a plausible one-of early, discourages repetitive early copies, and then makes repeated copies reasonable when final scoring or a genuinely powerful effect makes the card compelling.

B2 passes this value into Cultivation Plant activation scoring and the Compost, Mulch, and Sunlight Round Effect scorers. B6 also injects the same policy into `HumanBaselineEffectStrategy`, so downstream Cultivation die-target choices use the same reserve-aware Buy-threshold assumptions. Their reasoning therefore agrees with certified Buy about which Critters are normally spendable.

## 6. Dice-development nudge

The approved Cultivation principle is:

> Development deficits should be modest nudges, not strong priorities.

The canonical method is:

```kotlin
policy.cultivationDiceDevelopmentBonus(context)
```

The default behavior (weights file `upgrade.per_power_behind` = 0.25 pips, `upgrade.behind_max` = 2.25 pips, since R-12) is:

```text
1 missing dice-power point  → +1
3 missing                   → +3
6 missing                   → +6
9 or more missing           → +9 maximum
```

Since R-12 it also applies to Root Awakening, whose upgraded die is kept (designer, 17 Dec).

Because `+9` is the top of the documented **modest nudge** range, development need can break close decisions without making a mediocre Draw or Compost beat an obviously better immediate action.

B2 now applies this bonus to Compost, where the action permanently improves dice-pool power. Draw intentionally does not receive this bonus because it only moves an existing die into Hand and does not improve the long-term dice-power measurement.

## 7. `Done` as a Support benchmark

The approved Support philosophy is:

> Use a Support when it has clear current value; conserve it when the value is marginal. A worthwhile Support may beat `Done` even after the second Main Action.

The canonical method is:

```kotlin
policy.cultivationDoneScore(context)
```

The default is:

```text
35   (the Draw origin, since R-12; it was 55)
```

A Support now scores the origin plus the pips it gains, less the worth of what it spends (see section 0), so it beats Done only when it gains more than it costs.

Once Support actions receive real action-specific scores, this becomes an intuitive master tuning knob:

```text
lower Done score  → more willing to spend/use Supports
higher Done score → more conservative about Supports
```

For example, an experiment could create:

```kotlin
HumanBaselinePolicy(cultivationDoneScoreValue = 45)
```

without modifying the production Cultivation strategy.

## 8. Reserve-spend penalty

The canonical method is:

```kotlin
policy.cultivationReserveSpendPenaltyPerUnit(context, resource)
```

The initial default is:

```text
15 points per protected unit consumed
```

On the shared tuning scale, `15` is a **meaningful preference**, not an absolute prohibition.

This is intended to support behavior such as:

```text
very valuable Water reroll
    benefit 72
    reserve penalty -15
    effective 57
    Done 55
    → use Water

marginal Water reroll
    benefit 62
    reserve penalty -15
    effective 47
    Done 55
    → conserve Water
```

B4 now defines the initial Cultivation Support reserves explicitly: 1 Water and 1 stored Mulch, while Worm uses the same protected Critter reserve already shared with Buy. `protectedCultivationResourceReserve(context)` exposes the combined targets through an overridable method. These are soft reserves: the scorer applies `cultivationReserveSpendPenaltyPerUnit(...)`, and a strong immediate Support may still spend below them.

## 9. Constructor tuning versus overrides

Use constructor values when an experiment changes a simple global knob:

```kotlin
val policy = HumanBaselinePolicy(
    cultivationDiceDeficitMaxBonusValue = 5,
    cultivationDoneScoreValue = 65
)
```

Use an override when the behavior depends on context:

```kotlin
val policy = object : HumanBaselinePolicy() {
    override fun cultivationDoneScore(context: DecisionContext): Int =
        if (context.progress.isFinalCultivationRound) 45 else 60
}
```

The public factory accepts the policy:

```kotlin
val director = DecisionDirector.humanBaseline(policy = policy)
```

This is the intended seam for future simulation experiments.

## 10. Cultivation A3 decisions captured by this policy

The following designer decisions are now considered approved for the Cultivation behavior contract:

1. **Development deficits are modest nudges, not commands.**
2. **Normal purchasing-power reasoning respects the same 2-Bee/1-Worm protected Critter reserve used by certified Buy.**
3. **The 2-Bee/1-Worm baseline lives in one shared policy location rather than being copied into decision areas.**
4. **Strategies call overridable policy methods rather than directly reading the companion defaults.**
5. **Support resources should be used for clear current value and conserved when marginal.**
6. **Useful Supports may beat `Done` after the second Main Action.**
7. **The willingness to continue using Supports should be tunable through a common `Done` benchmark and reserve-spend penalty.**
8. **Cross-cutting tuning belongs in `HumanBaselinePolicy`; card/action-specific scoring remains local to its scorer.**

This established the shared A4/B1 policy foundation. B2 connected it to threshold-sensitive Cultivation Main Action scorers, and B4 subsequently applied the same policy to action-specific Support scoring.

## 11. Current wiring status

At this checkpoint:

```text
HumanBaselineDecisionDirector
    owns one HumanBaselinePolicy
            ↓
    passes it to Buy
    passes it to Cultivation
```

Buy uses it for:

```text
protected Critter reserve
payment reserve evaluation
state-based low-Plant safety tendency (<2 Plants by default)
round-independent Plant-vs-dice development balance
```

Cultivation consumes:

```text
normal purchasing power      -> Plant activation, Compost, Mulch, Sunlight, aligned Effect targets
dice-development nudge       -> Compost and qualifying permanent die-development Plants
Done benchmark               -> Done
protected Support reserves   -> Water, Mulch, Worm conservation
reserve-spend penalty        -> Water, Mulch, Worm Support scoring
```

B4 connected the Support layer, and B6 passes the same policy into downstream Effect target/branch decisions where Cultivation action value depends on them. These defaults remain experimental knobs and may be calibrated later without changing the scoring architecture.

## 11. Battle Stage-A policy decisions

Battle designer review (A1–A6) established a second group of cross-cutting Human Baseline knobs. B1 adds the policy seam only; later Battle checkpoints consume these values.

The canonical overridable methods are:

```kotlin
policy.battleTransitionScale(context)
policy.battleCloseMargin(context)
policy.battleSecuredLead(context)
policy.battleHopelessDeficit(context)
policy.battleMinimumMeaningfulVpGain(context)
policy.battleWaterRefreshMinImprovementSteps(context)
policy.battleImmediateResolveMinLead(context)
policy.battleImmediateResolveMinOpponentSupport(context)
```

The defaults are:

```text
transition scale                          100
close Live-Threat margin                   4
secured Live-Threat lead                  10
potentially hopeless Score-Benchmark gap  10
minimum meaningful Strike-VP gain          2
Water Refresh improvement steps            2
immediate-resolve Wisp minimum lead        5
immediate-resolve opponent Support         3
```

These values are strategy assumptions, not rules. The actual Wound margin and legal effect timing remain engine/game-rule facts.

The Battle transition scale intentionally lives in the hundreds. The planned Battle Swing system uses named transitions such as `WIN_FLIPPED`, `TIE_ACHIEVED`, and `WOUND_PREVENTED`, then adds raw margin movement as fine detail. A scale of 100 ensures ordinary die-size movement cannot accidentally reverse the intended transition hierarchy.

The minimum meaningful VP gain is a separate resource-commitment gate. It does not replace Battle Swing. Human Baseline may still make individually useful Wound-prevention or other tactical plays; the +2 VP default primarily answers whether committing several Supports to a longer fight is worthwhile.

The pre-Battle 2-Bee/1-Worm reserve should not be interpreted as a Battle reserve. Its purpose is largely to carry useful Critters into Battle. During Battle, the approved baseline is willing to spend them on the current fight when their Battle use is worthwhile.

The complete approved Battle behavior is documented in [`HUMAN_BASELINE_BATTLE.md`](HUMAN_BASELINE_BATTLE.md), and the implementation sequence is tracked in [`HUMAN_BASELINE_BATTLE_PLAN.md`](HUMAN_BASELINE_BATTLE_PLAN.md).

