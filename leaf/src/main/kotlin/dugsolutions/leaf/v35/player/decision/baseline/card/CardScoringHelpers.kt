package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.SimpleEffectMagnitude
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleImmediateStrikeResolveEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattlePetalToDie4Analyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattlePollenTheftEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleTwoStepUpgradeEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.RowNeedHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.context.FutureDiceAvailability
import dugsolutions.leaf.v35.player.decision.baseline.projection.PetalAcquisitionProjection
import dugsolutions.leaf.v35.player.decision.baseline.projection.ExpectedDrawProjection
import dugsolutions.leaf.v35.player.decision.baseline.projection.PlantResourceProjection
import dugsolutions.leaf.v35.player.decision.baseline.projection.SharedDieEffectOutcome
import dugsolutions.leaf.v35.player.decision.baseline.projection.CultivationPipOutcome
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import dugsolutions.leaf.v35.player.decision.effect.PetalToDie4Choice
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.wisp.domain.WispCard
import kotlin.math.max
import kotlin.math.roundToInt

/** Shared context math used by individual Plant/Wisp scorers. */
object CardScoringHelpers {
    /** Reasons of the this-round Buy-cost credits; a Plant used in a later round does not earn them. */
    const val BUY_TIER_REASON = "Improves an available Buy tier"
    const val NEW_COST_REASON = "Chance the drawn die reaches a new Buy cost"
    val BUY_COST_REASONS = setOf(BUY_TIER_REASON, NEW_COST_REASON)

    /** R-12: every pip is worth the same points as a pip of a Cultivation Draw. */
    private const val POINTS_PER_VALUE = PipScale.POINTS_PER_PIP

    /** 1 VP in pips (weights file): more in the last Cultivation round, when dice bought are never played. */
    fun vpPips(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double =
        if (RootCardPlay.noLaterCultivation(context)) weights.vpLastCultivationRound else weights.vp

    /** Lasting-upgrade credit for later Cultivation rounds (weights file), in points. */
    fun laterRoundsUpgradeCredit(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Int {
        val rounds = context.progress.cultivationRoundsRemaining ?: 0
        return PipScale.points(minOf(weights["upgrade.later_rounds_max"], rounds * weights["upgrade.per_later_round"]))
    }

    fun playScore(
        context: DecisionContext,
        phase: CardPhase,
        effect: GameEffect,
        @Suppress("UNUSED_PARAMETER") cardName: String,
        base: Int,
        normalPurchasingPower: Int? = null
    ): PriorityScore {
        // Experimental calibration affects the evaluated action, not its printed
        // VP, cost, or its card-specific base. No-op must not retain the normal
        // activation's high base, and +20 VP must count when weighing Main actions.
        if (SimpleEffectMagnitude.isResearchNoOp(effect)) {
            return PriorityScore(-10_000).adjusted(0, "Effect resolves but changes no game state")
        }
        val directVp = SimpleEffectMagnitude.immediateVp(effect)
        if (effect == GameEffect.RESEARCH_GAIN_TWENTY_VP && directVp != null) {
            return PriorityScore(base).adjusted(
                PipScale.points(directVp * vpPips(context)), "${directVp} immediate VP from the effective experimental effect"
            )
        }
        val weights = PipEquivalents.current
        val tierPoints = weights.points("buy.new_cost_reached")
        // VP in Cultivation is on the one value scale (weights file); Battle keeps its own numbers.
        fun vpPoints(vp: Int, legacyPerVp: Int): Int =
            if (phase == CardPhase.CULTIVATION) PipScale.points(vp * vpPips(context, weights)) else vp * legacyPerVp
        var score = PriorityScore(base)
        val dice = context.self.board.hand
        // Revised grouped Raises only affect dice in unresolved Battle rows.
        // Keep existing historical effect scoring unchanged until NC-24.
        val revisedRaiseDice = if (phase == CardPhase.BATTLE && context.battle != null) {
            val openHandIndices = context.battle.rows.filterNot { it.closed }
                .flatMap { row -> row.forPlayer(context.self.id)?.dice.orEmpty() }
                .map { it.handIndex }.toSet()
            dice.filter { it.index in openHandIndices }
        } else dice
        val buyPower = normalPurchasingPower
            ?: PurchaseThresholdHeuristics.purchasingPower(context.self.board)
        val tiers = PurchaseThresholdHeuristics.availableCostTiers(context.grove)

        // Roots C (17 Dec): expected pips on the Cultivation Draw scale, plus the shared Buy-tier bonus.
        fun addPips(pips: Double, reason: String) {
            score = score.adjusted(RootsCCardPlay.points(pips), reason)
            if (phase == CardPhase.CULTIVATION && pips > 0.0) {
                val threshold = PurchaseThresholdHeuristics.newCostBonus(buyPower, buyPower + pips.toInt(), tiers, tierPoints)
                if (threshold != 0) score = score.adjusted(threshold, BUY_TIER_REASON)
            }
        }

        // A die drawn now: its average, plus the chance each face reaches a new Buy cost, as Draw is scored.
        fun addDraw(sides: Int, reason: String) {
            score = score.adjusted(PipScale.points(DieValueHeuristics.expectedRoll(sides)), reason)
            if (phase == CardPhase.CULTIVATION) {
                val newCost = PurchaseThresholdHeuristics.expectedThresholdBonus(buyPower, (1..sides).toList(), tiers, tierPoints)
                    .roundToInt()
                if (newCost != 0) score = score.adjusted(newCost, NEW_COST_REASON)
            }
        }

        fun addBestGain(gain: Int, reason: String) {
            if (gain != 0) score = score.adjusted(gain * POINTS_PER_VALUE, reason)
            if (phase == CardPhase.CULTIVATION && gain > 0) {
                val threshold = PurchaseThresholdHeuristics.newCostBonus(buyPower, buyPower + gain, tiers, tierPoints)
                if (threshold != 0) score = score.adjusted(threshold, BUY_TIER_REASON)
            }
        }

        when (effect) {
            GameEffect.DISTRIBUTE_FOUR_RAISES -> {
                val capacity = revisedRaiseDice.sumOf { (it.sides - it.value).coerceAtLeast(0) }
                addBestGain(minOf(4, capacity), "Four Raises distributed across eligible dice")
            }
            GameEffect.DOUBLE_DIE_DRAW_IF_MAX -> {
                // Roots B (17 Dec): pips doubled plus the bonus draw when the die lands on its max.
                val best = revisedRaiseDice.maxOfOrNull { RootsBCardPlay.doubleDownPips(context, it.sides, it.value) } ?: 0.0
                // R-12: on the Draw origin, a die gaining little scores below a Draw and is held.
                addPips(maxOf(0.0, best), "Best Double Down die (bonus draw at a max counts one expected draw)")
            }
            GameEffect.DOUBLE_ONE_DIE -> addBestGain(
                SharedDieEffectOutcome.bestProjectedPips(effect, dice) ?: 0,
                "Best available doubling gain"
            )
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20 -> {
                val amount = requireNotNull(SimpleEffectMagnitude.raiseAmount(effect))
                addBestGain(SharedDieEffectOutcome.bestProjectedPips(effect, dice) ?: 0, "Best +$amount target (capped by die size)")
            }
            GameEffect.RAISE_ANY_DIE_PLUS_1 -> addBestGain(SharedDieEffectOutcome.bestProjectedPips(effect, dice) ?: 0, "Best +1 target")
            GameEffect.RAISE_D8_PLUS_1 -> addBestGain(
                SharedDieEffectOutcome.bestProjectedPips(effect, dice) ?: 0,
                "Best D8 +1 target"
            )
            GameEffect.RAISE_ALL_D8S_PLUS_1,
            GameEffect.RAISE_ALL_D8S_PLUS_2 -> {
                val amount = if (effect == GameEffect.RAISE_ALL_D8S_PLUS_2) 2 else 1
                val eligible = if (effect == GameEffect.RAISE_ALL_D8S_PLUS_2) revisedRaiseDice else dice
                addBestGain(
                    eligible.filter { it.sides == 8 }.sumOf { DieValueHeuristics.actualRaiseGain(it, amount) },
                    "Total +$amount gain across all D8s"
                )
            }
            GameEffect.RAISE_LOWEST_DIE_PLUS_1 -> {
                val lowest = dice.minOfOrNull { it.value }
                val gain = lowest?.let { value ->
                    dice.filter { it.value == value }.maxOfOrNull { DieValueHeuristics.actualRaiseGain(it, 1) }
                } ?: 0
                addBestGain(gain, "Best lowest-value +1 target")
            }
            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW -> {
                // Battle activation is BattleWithdrawalActivationPriority.
                // R-12: the gain in the next Draw's expected roll once the small dice are cycled away.
                addPips(RootCardPlay.scootGain(context.self.board.supply),
                    "Next Draw's expected roll once small Supply dice are cycled away")
            }
            GameEffect.DRAW_CHOSEN_SUPPLY_DIE -> {
                // Designer, 19 Dec 2026: Loot always scores as a Draw of the die it takes (the biggest Supply die),
                // so as the last Ready Plant its Refresh credit lets it beat a plain Draw of the same die. When the
                // Supply holds one size a plain Draw does the same (R-08: avoid Loot then), so Loot loses the tie.
                val gain = RootCardPlay.lootGain(context.self.board.supply)
                val biggest = context.self.board.supply.maxOfOrNull { it.sides }
                if (gain != null && biggest != null) {
                    addDraw(biggest, if (gain > 0.0) "Draws the biggest Supply die instead of the smallest" else "Draws a Supply die")
                    if (gain <= 0.0) score = score.adjusted(-1, "A plain Draw takes the same die; keep Root Loot (ties go to the Draw)")
                }
            }
            GameEffect.MULCH_CHOSEN_DISCARD_DIE -> {
                // R-12: a Mulch token is worth its die's average plus the Battle premium (weights file).
                val target = RootCardPlay.recallTarget(context.self.board.discard)
                if (target != null) score = score.adjusted(
                    PipScale.points(DieValueHeuristics.expectedRoll(target) + weights.mulchBattlePremium),
                    "Mulch a D$target from the Discard (its average plus the Battle premium)"
                )
            }
            GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY -> {
                // R-12 weights file: transplant.spent_swap, transplant.itself_last; otherwise held.
                score = when {
                    RootCardPlay.transplantHasSpentSwap(context) ->
                        score.adjusted(weights.points("transplant.spent_swap"), "A spent card comes back Ready as a +2 card")
                    RootCardPlay.noLaterCultivation(context) ->
                        score.adjusted(weights.points("transplant.itself_last"), "Last Cultivation: swap Transplant itself")
                    else -> score.adjusted(0, "Only Transplant itself or a Ready card to swap")
                }
            }
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE -> {
                addBestGain(bestRaise(dice, 1), "Best +1 target")
                if (phase == CardPhase.BATTLE && context.battle != null) {
                    val worst = StrikeRow.entries.map { RowNeedHeuristics.calculate(context, it) }
                        .filter { it.available }
                        .minByOrNull { it.margin }
                    if (worst != null && worst.margin <= -5) {
                        score = score.adjusted(25, "A badly lost row can be abandoned")
                    }
                }
            }
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS -> {
                val best = revisedRaiseDice.maxOfOrNull { RootsCCardPlay.onARollGain(it.sides, it.value) } ?: 0.0
                // Designer, 20 Dec 2026: the effect is not optional, so a loss counts as a loss (no floor at zero).
                addPips(best, "Best expected reroll gain (3+ average minus the current face)")
            }
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT -> addPips(
                RootsCCardPlay.appreciationGain(context.self.board.worms, context.self.board.wormValue),
                "Purchase value the new and boosted Worms add"
            )
            GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE -> {
                val reserveBonus = when (context.self.board.water) {
                    0 -> 20
                    1 -> 10
                    else -> -10
                }
                score = score.adjusted(reserveBonus, "Water reserve")
            }
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND -> {
                score = score.adjusted(context.self.board.worms * 10, "Existing Worms benefit from the +2 round boost")
            }
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_PLUS_1_THIS_ROUND -> {
                score = score.adjusted(context.self.board.worms * 5, "Existing Worms benefit from the +1 round boost")
            }
            GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS -> {
                val limit = if (context.self.board.creature.any { it.type == PlantType.FLOWER }) 2 else 1
                val vp = minOf(limit, revisedRaiseDice.count { it.value == 1 })
                score = score.adjusted(vpPoints(vp, 8), "Vine Yield VP from showing 1s")
            }
            GameEffect.GAIN_VP_PER_ONE_SHOWING -> {
                val ones = dice.count { it.value == 1 }
                score = score.adjusted(vpPoints(ones, 8), "VP from dice already showing 1")
            }
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE -> {
                val ones = dice.count { it.value == 1 }
                val sacrifice = dice.filter { it.value >= 2 }.minOfOrNull { it.value - 1 } ?: 10
                score = score.adjusted(vpPoints(ones, 8) - sacrifice * POINTS_PER_VALUE, "VP from existing 1s versus sacrificed die value")
            }
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE -> {
                val cap = when (effect) {
                    GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE -> 2
                    GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE -> 3
                    else -> Int.MAX_VALUE
                }
                val improvement = dice
                    .map { max(0.0, DieValueHeuristics.expectedRerollGain(it)).roundToInt() }
                    .sortedDescending()
                    .take(cap)
                    .sum()
                score = score.adjusted(improvement * 3, "Poor dice can be replaced")
            }
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW -> {
                val best = revisedRaiseDice.mapNotNull { RootsCCardPlay.awakeningGain(context, it.sides, it.value) }.maxOrNull()
                // Designer, 17 Dec (R-12): the upgraded die is kept, so Awakening gets the lasting-upgrade
                // credit, and its change now counts as it is (a loss now is set against the lasting gain).
                addPips(best ?: 0.0, "Best upgraded die's average minus its current face")
                if (best != null && phase == CardPhase.CULTIVATION) {
                    score = score.adjusted(laterRoundsUpgradeCredit(context, weights), "Upgrade remains useful in later rounds")
                }
            }
            GameEffect.UPGRADE_DIE_AND_USE_NOW,
            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS -> {
                val eligibleDice = dice
                val upgrades = eligibleDice.mapNotNull { die ->
                    val upgradedSides = DieValueHeuristics.nextNormalUpgradeSides(die.sides)
                    if (upgradedSides == null || (context.grove.graftBed[DieSides.from(upgradedSides)] ?: 0) <= 0) null
                    else ExpectedDrawProjection.upgradeDelta(die.sides, die.value, upgradedSides)
                }
                val bestUpgrade = upgrades.maxOrNull()
                if (bestUpgrade != null) {
                    score = score.adjusted((bestUpgrade * POINTS_PER_VALUE).roundToInt(),
                        "Projected upgraded die's mean roll versus current die")
                    if (phase == CardPhase.CULTIVATION && bestUpgrade > 0) {
                        val crossing = PurchaseThresholdHeuristics.availableCostTiers(context.grove)
                            .count { it > buyPower && it <= buyPower + bestUpgrade }
                        score = score.adjusted(minOf(1, crossing) * tierPoints, "Projected upgrade Buy tiers")
                    }
                }
                score = score.adjusted(laterRoundsUpgradeCredit(context, weights), "Upgrade remains useful in later rounds")
            }
            // Designer, 20 Dec 2026: the flip is not optional, so a loss counts as a loss (no floor at zero).
            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE -> addPips(
                revisedRaiseDice.mapNotNull { RootsCCardPlay.causeGain(it.sides, it.value) }.maxOrNull() ?: 0.0,
                "Best opposite-face gain"
            )
            GameEffect.SET_DIE_TO_MATCH_ANOTHER -> {
                // Roots B (17 Dec): copy upward only; with no raising copy a human holds the card.
                val gain = RootsBCardPlay.bestKindredGain(dice.map { it.sides to it.value }) ?: 0
                addPips(maxOf(0, gain).toDouble(), if (gain > 0) "Best upward copy" else "No copy raises a die")
            }
            GameEffect.MULCH_DIE_FROM_DISCARD -> {
                val best = context.self.board.discard.maxOfOrNull { it.sides } ?: 0
                score = score.adjusted(best / 2, "High-sided discard die can be prepared on Mulch")
                if (context.self.board.mulch.size + context.self.board.pendingMulch.size < 2) {
                    score = score.adjusted(10, "Below desired Mulch reserve")
                }
            }
            GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE -> if (phase == CardPhase.CULTIVATION) {
                // Vines A (17 Dec): measured; a Main Action still to come is added in PlantActivationPriority.
                val shiftId = context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id
                score = score.adjusted(
                    VinesACardPlay.shiftCultivationGain(context, shiftId, HumanBaselineCardScorerRegistry(), mainActionAfter = false),
                    "Best Shift Happens flip: a Spent Plant readied for later, or the Refresh completed"
                )
            } else {
                val registry = HumanBaselineCardScorerRegistry()
                val own = PlantResourceProjection.bestRefresh(context, registry)
                val opposing = if (phase == CardPhase.BATTLE) {
                    PlantResourceProjection.bestOpponentDenial(context, registry, rootsAndVinesOnly = true)
                } else 0
                score = score.adjusted(maxOf(own, opposing), "Best eligible Shift Happens flip")
            }
            GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE,
            GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE -> {
                val registry = HumanBaselineCardScorerRegistry()
                val value = if (phase == CardPhase.BATTLE) {
                    PlantResourceProjection.bestOpponentDenial(context, registry, rootsAndVinesOnly = true)
                } else PlantResourceProjection.bestRefresh(context, registry)
                score = score.adjusted(value, "Best eligible Plant facing consequence")
            }
            GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT -> if (phase == CardPhase.CULTIVATION) {
                // Vines A (17 Dec): what the best Spent Root or Vine effect gains if used now.
                score = score.adjusted(VinesACardPlay.vineAndAgainGain(context, HumanBaselineCardScorerRegistry()),
                    "Best Spent Root or Vine effect, used now")
            } else {
                score = score.adjusted(
                    PlantResourceProjection.bestReuse(context, HumanBaselineCardScorerRegistry()),
                    "Best spent Root or Vine effect available to replay"
                )
            }
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX -> addBestGain(
                SharedDieEffectOutcome.bestProjectedPips(effect, revisedRaiseDice) ?: 0,
                "Best lowest-value die can be set to maximum"
            )
            GameEffect.FLIP_OWN_PLANT_OR_WOUND_EACH_OPPONENT_IN_BATTLE -> {
                if (phase == CardPhase.BATTLE) {
                    score = score.adjusted(context.opponents.size * 20, "Affects every opponent")
                } else score = score.adjusted(
                    PlantResourceProjection.bestRefresh(context, HumanBaselineCardScorerRegistry()),
                    "Best spent Plant available to refresh"
                )
            }
            GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE -> if (phase == CardPhase.CULTIVATION) {
                // Vines B (17 Dec): the optional own flip, scored like Shift Happens's.
                val thornId = context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id
                score = score.adjusted(
                    VinesACardPlay.shiftCultivationGain(context, thornId, HumanBaselineCardScorerRegistry(), mainActionAfter = false),
                    "Best own flip: a Spent Plant readied for later, or the Refresh completed"
                )
            } else {
                // Battle is the Wound projection (VinesBBattlePriority).
                score = score.adjusted(
                    PlantResourceProjection.bestOpponentDenial(context, HumanBaselineCardScorerRegistry(), rootsAndVinesOnly = false),
                    "Best legal Plant facing or denial option"
                )
            }
            GameEffect.GAIN_TWO_SUNLIGHT_TOKENS ->
                // Flowers A (17 Dec): two tokens at the designer-set Sunlight worth; Battle in FlowersABattlePriority.
                addPips(FlowersACardPlay.sunflowerPips(context), "Two Sunlight tokens, as many as the Grove holds")
            GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE -> {
                // Flowers B (17 Dec): Bloom Backflip's own flip; its Battle is FlowersBBattlePriority.
                val own = revisedRaiseDice.filter { it.sides > 4 && it.value in 1..it.sides }
                    .maxOfOrNull { DieValueHeuristics.flipGain(it.sides, it.value) } ?: 0
                addBestGain(own.coerceAtLeast(0), "Best own opposite-face Flip")
                if (phase == CardPhase.BATTLE && effect == GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE) {
                    score = score.adjusted(bestBattleRowNeed(context) / 2, "Opponent flip in an eligible Strike")
                }
            }
            GameEffect.RAISE_ALL_TWO_PER_FLOWER -> {
                val amount = 2 * context.self.board.creature.count { it.type == PlantType.FLOWER }
                addBestGain(revisedRaiseDice.sumOf { DieValueHeuristics.actualRaiseGain(it, amount) },
                    "Twice the grafted Flower count on each die")
            }
            GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE -> {
                val amount = 2 * context.self.board.creature.count { it.type == PlantType.VINE }
                addBestGain(bestRaise(revisedRaiseDice, amount), "Twice the grafted Vine count on one die")
            }
            GameEffect.REROLL_PER_DISTINCT_SIZE ->
                // Flowers B (17 Dec): each required reroll on the die with most expected gain.
                addPips(
                    FlowersBCardPlay.gustPips(dice.map { it.sides to it.value }, FlowersBCardPlay.gustCount(dice.map { it.sides })),
                    "One reroll per distinct die size, each on the die with most to gain"
                )
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT -> addBestGain(
                revisedRaiseDice.filter { it.sides == 8 }.sumOf { DieValueHeuristics.actualRaiseGain(it, 4) },
                "Capped D8 gain before Root activation"
            )
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT -> addBestGain(
                revisedRaiseDice.sumOf { DieValueHeuristics.actualRaiseGain(it, 2) },
                "Capped +2 gain before Root activation"
            )
            GameEffect.RAISE_ALL_DICE_PLUS_2 -> addBestGain(
                dice.sumOf { DieValueHeuristics.actualRaiseGain(it, 2) },
                "Total +2 gain across all dice"
            )
            GameEffect.SPEND_CRITTER_TO_RAISE_FIVE,
            GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5 -> {
                // Vines B (17 Dec): +5 less the paid critter's one-shot Raise (Worm 1, Bee 2); it goes to the Grove.
                val critter = VinesBCardPlay.cheapestCritter(context)
                if (critter == null) {
                    score = score.adjusted(0, "No Bee or Worm to pay")
                } else {
                    val gain = bestRaise((if (effect == GameEffect.SPEND_CRITTER_TO_RAISE_FIVE) revisedRaiseDice else dice), 5)
                    if (gain > 0) {
                        addBestGain(gain, "Best +5 target")
                        score = score.adjusted(-VinesBCardPlay.critterPips(critter) * POINTS_PER_VALUE,
                            "Pays a ${critter.name.lowercase()} back to the Grove")
                    }
                }
            }
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT -> if (phase == CardPhase.CULTIVATION) {
                // Vines C (17 Dec): the two draws' expected rolls less the discarded face, for the die that loses least.
                val best = revisedRaiseDice.maxOfOrNull {
                    ExpectedDrawProjection.forecast(context, count = 2, removeHandDieIndex = it.index).buyingPowerDelta
                }
                if (best != null && best > 0.0) addPips(best, "Discard the die that loses least; draw two")
            } else {
                val best = revisedRaiseDice.maxOfOrNull {
                    ExpectedDrawProjection.scoreAdjustment(ExpectedDrawProjection.forecast(context, count = 2, removeHandDieIndex = it.index), true)
                }
                if (best != null) score = score.adjusted(best, "Projected discard-and-draw outcome")
            }
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO -> {
                val candidates = dice.map { die ->
                    ExpectedDrawProjection.forecast(context, count = 2, removeHandDieIndex = die.index)
                }
                val best = candidates.maxOfOrNull {
                    ExpectedDrawProjection.scoreAdjustment(it, phase == CardPhase.BATTLE)
                }
                if (best != null) score = score.adjusted(best, "Projected discard-and-draw outcome")
            }
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER -> {
                val count = context.self.board.creature.count { it.type == PlantType.FLOWER }
                addBestGain(bestRaise(revisedRaiseDice, count), "Best single die +$count from grafted Flowers")
            }
            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER -> {
                val count = context.self.board.creature.count {
                    it.type == PlantType.VINE || it.type == PlantType.FLOWER
                }
                addBestGain(
                    revisedRaiseDice.sumOf { DieValueHeuristics.actualRaiseGain(it, count) },
                    "Total +$count gain per die from Vine/Flower grafts"
                )
            }
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE -> {
                val count = context.self.board.creature.count { it.type == PlantType.ROOT || it.type == PlantType.VINE }
                val realizable = realizableSequentialRaises(dice, count)
                score = score.adjusted(realizable * 5, "Realizable +1 Raises from Root/Vine grafts")
            }
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE -> {
                val count = context.self.board.creature.count {
                    it.type == PlantType.ROOT || it.type == PlantType.VINE
                }
                // Capacity-aware upper bound; real strategy still chooses a fresh
                // pair on each iteration, as enforced by the live effect handler.
                val remaining = revisedRaiseDice.map { (it.sides - it.value).coerceAtLeast(0) }.toMutableList()
                var gained = 0
                repeat(count) {
                    remaining.indices.sortedByDescending { remaining[it] }
                        .filter { remaining[it] > 0 }.take(2).forEach { index ->
                            remaining[index]--
                            gained++
                        }
                }
                addBestGain(gained, "Up to $gained total pips from per-graft distinct-die pairs")
            }
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 -> if (phase == CardPhase.CULTIVATION) {
                // Vines A (17 Dec): the reroll's expected change plus the chance of a 3 drawing a die.
                // Designer, 20 Dec 2026: the effect is not optional, so a loss counts as a loss (no floor at zero).
                addPips(dice.maxOfOrNull { VinesACardPlay.punishmentGain(context, it.sides, it.value) } ?: 0.0,
                    "Best reroll, counting the chance of a 3 drawing a die")
            } else {
                // Battle is the Strike-row projection (BattleCollateralActivationPriority).
                score = score.adjusted(bestBattleRowNeed(context) / 2, "Can reduce an opposing Strike row by 3")
            }
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3 -> {
                val rerollGain = dice.maxOfOrNull { DieValueHeuristics.expectedRerollGain(it) } ?: 0.0
                score = score.adjusted((rerollGain * 3).roundToInt(), "Best reroll expectation")
                score = score.adjusted(8, "Chance to Draw when reroll lands on 3")
                if (phase == CardPhase.BATTLE) {
                    score = score.adjusted(bestBattleRowNeed(context) / 2, "Can reduce an opposing Strike row by 3")
                }
            }
            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 -> {
                if (phase == CardPhase.CULTIVATION) {
                    val gain = dice.maxOfOrNull { max(0, 3 - it.value) } ?: 0
                    addBestGain(gain, "Useful set-to-3 target")
                } else {
                    score = score.adjusted(bestBattleRowNeed(context) / 2, "Can pressure a needy Battle row")
                }
            }
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX -> addBestGain(
                (if (effect == GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT) revisedRaiseDice else dice).filter { it.sides <= 12 }.maxOfOrNull { DieValueHeuristics.setToMaximumGain(it) } ?: 0,
                "Best eligible die-to-maximum gain"
            )
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW -> {
                addBestGain(bestRaise(dice, 2), "Initial +2 Raise")
                if (phase == CardPhase.BATTLE) score = score.adjusted(bestBattleRowNeed(context) / 2, "Row drain is strongest where help is needed")
            }
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW -> {
                addBestGain(bestRaise(dice, 2), "Initial +2 Raise")
                if (phase == CardPhase.BATTLE) score = score.adjusted(bestBattleRowNeed(context) / 2 + 8, "Independent anchor die makes the row drain more flexible")
            }
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT ->
                // Flowers A (17 Dec): the Butterfly gained or stolen (VP included) plus the refresh, in pips.
                addPips(FlowersACardPlay.nectarPips(context), "Butterfly gained or stolen, and Butterflies refreshed")
            GameEffect.STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES -> {
                score = score.adjusted(
                    PlantResourceProjection.butterflySequence(context, effect),
                    "Projected Butterfly acquisition, refresh and opponent denial"
                )
            }
            GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S -> {
                // Flowers B (17 Dec): a D4 drawn and used now, its VP, and D4s below a Draw cycled.
                // It cannot steal: with no Grove D4 it does nothing. Battle is FlowersBBattlePriority.
                if ((context.grove.graftBed[dugsolutions.leaf.v35.random.die.DieSides.D4] ?: 0) > 0) {
                    addDraw(4, "A D4 drawn and used now")
                    score = score.adjusted(RootsCCardPlay.points(FlowersBCardPlay.petalVpPips(context)), "1 VP per owned D4 for each Petal grafted")
                    addPips(FlowersBCardPlay.petalCyclePips(context), "D4s below a Draw cycled for one")
                }
            }
            GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S -> {
                val projected = PetalAcquisitionProjection.activationScore(context, effect)
                score = score.adjusted(projected.total - 50, "Projected Petal acquisition and optional cycling")
            }
            GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4 -> {
                val bestBranch = if (phase == CardPhase.BATTLE) {
                    BattlePetalToDie4Analyzer()
                        .evaluateAll(context)
                        .maxOfOrNull { analysis -> petalToDie4BattleBranchScore(context, analysis).total }
                } else {
                    petalToDie4CultivationChoices(context)
                        .maxOfOrNull { petalToDie4BranchScore(context, it).total }
                }
                if (bestBranch != null) {
                    score = score.adjusted(
                        bestBranch,
                        if (phase == CardPhase.BATTLE) {
                            "Best complete Petal To Die 4 Battle branch"
                        } else {
                            "Best Petal To Die 4 branch"
                        }
                    )
                }
            }
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE -> {
                val weakest = dice.minByOrNull { it.value }
                if (weakest != null) score = score.adjusted(max(0.0, expectedNextDraw(context) - weakest.value).roundToInt() * 3, "Replace weakest die")
                if (phase == CardPhase.BATTLE) score = score.adjusted(10, "Optional row-improving swap")
            }
            GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE -> {
                score = score.adjusted(expectedNextDraw(context).roundToInt() * 3, "Adds an extra die")
                if (phase == CardPhase.BATTLE) score = score.adjusted(16, "Mandatory swap also raises one swapped die +2")
            }
            GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT -> {
                // Flowers B (17 Dec): the Bee gained or stolen; the boost counts only when it reaches a new cost.
                val source = FlowersBCardPlay.bestBeeSource(context)
                if (source > 0.0) score = score.adjusted(RootsCCardPlay.points(source - 2.0), "Bee gained or stolen")
                if (FlowersBCardPlay.beeBoostReachesNewCost(context)) {
                    addPips(FlowersBCardPlay.beeBoostPower(context).toDouble(), "Bees spent now, boosted, reach a higher cost")
                } else if (source > 0.0) {
                    score = score.adjusted(RootsCCardPlay.points(2.0), "The Bee kept for a later +2")
                }
            }
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND -> {
                score = score.adjusted(
                    PlantResourceProjection.beeSequence(context, effect),
                    "Projected Bee acquisition, round value and opponent denial"
                )
            }
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER -> {
                val count = context.self.board.creature.count { it.type == PlantType.VINE || it.type == PlantType.FLOWER }
                val realizable = realizableSequentialRaises(dice, count)
                score = score.adjusted(realizable * 5, "Realizable +1 Raises from Vine/Flower grafts")
            }
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW -> {
                addBestGain(bestRaise(dice, 1), "Initial +1 Raise")
                if (phase == CardPhase.BATTLE) score = score.adjusted(bestBattleRowNeed(context) / 2, "Can flip opposing dice in a needy row")
            }
            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW -> {
                val gain = dice.maxOfOrNull { DieValueHeuristics.expectedRerollGain(it) } ?: 0.0
                score = score.adjusted((gain * 3).roundToInt(), "Best own reroll expectation")
                if (phase == CardPhase.BATTLE) score = score.adjusted(bestBattleRowNeed(context) / 3, "Can disturb higher opposing dice")
            }
            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE -> {
                val targets = dice.ifEmpty { emptyList() }
                val best = targets.maxOfOrNull { target ->
                    val maxAfter = dice.count { die ->
                        val result = if (die.index == target.index) minOf(die.sides, die.value + 1) else die.value
                        result == die.sides
                    }
                    val draws = ExpectedDrawProjection.forecast(context, maxAfter)
                    val raise = minOf(1, target.sides - target.value)
                    raise * POINTS_PER_VALUE + ExpectedDrawProjection.scoreAdjustment(draws, phase == CardPhase.BATTLE)
                }
                if (best != null) score = score.adjusted(best, "Projected capped Raise and resulting Draws")
            }
            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA -> if (phase == CardPhase.CULTIVATION) {
                // Flowers C (17 Dec): the chained Vine (added below), then a Draw per die at its maximum, up to 2.
                val vine = FlowersCCardPlay.chainedVine(context, effect, HumanBaselineCardScorerRegistry())?.first
                ExpectedDrawProjection.forecast(context, FlowersCCardPlay.burstingDraws(context, vine)).sides
                    .forEach { addDraw(it, "A Draw for a die at its maximum") }
            }
            GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE -> if (phase == CardPhase.CULTIVATION) {
                // Flowers C (17 Dec): the biggest Discard die used now is worth a Draw of its size.
                FlowersCCardPlay.bestDiscardSides(context)?.let { addDraw(it, "The biggest Discard die used now") }
            }
            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE -> if (phase == CardPhase.CULTIVATION) {
                // Flowers C (17 Dec): a Draw, then the better of a second Draw and the Vine less its hold cost.
                val sides = ExpectedDrawProjection.forecast(context, 2).sides
                sides.firstOrNull()?.let { addDraw(it, "First Draw") }
                val second = sides.getOrNull(1)?.let { PipScale.points(DieValueHeuristics.expectedRoll(it)) }
                val vine = FlowersCCardPlay.chainedVine(context, effect, HumanBaselineCardScorerRegistry())
                if (vine != null && vine.second > (second ?: 0)) {
                    score = score.adjusted(vine.second, "Activates ${vine.first.title}: its gain now less its hold-for-Battle cost")
                } else sides.getOrNull(1)?.let { addDraw(it, "Second Draw rather than a Vine") }
            }
            GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND,
            GameEffect.USE_DIE_FROM_DISCARD_NOW -> {
                val candidates = context.self.board.discard.map { die ->
                    val availability = FutureDiceAvailability.forDiscardDie(context, die)
                    val quality = (DieValueHeuristics.expectedRoll(die.sides) * 3).roundToInt()
                    val acceleration = (availability.approximateDrawsUntilAvailable - 1).coerceAtLeast(0)
                    val battleTiming = if (availability.battleIsNext && acceleration > 0) 12 else 0
                    Triple(die, quality + acceleration.coerceAtMost(12) + battleTiming, availability)
                }
                val best = candidates.maxByOrNull { it.second }
                if (best != null) {
                    score = score.adjusted(best.second, "Valuable discard die can return earlier")
                    if (best.third.battleIsNext && best.third.approximateDrawsUntilAvailable > 1) {
                        score = score.adjusted(8, "Recovered die would not naturally return before imminent Battle")
                    }
                }
            }
            // O Edelweiss receives its complete two-choice projected score from
            // BattleOEdelweissAnalyzer, including in Cultivation. Do not add
            // the obsolete spent-Plant bonus here.
            GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE -> Unit
            GameEffect.DRAW_TWO_DICE,
            GameEffect.RESEARCH_DRAW_FOUR_DICE -> {
                val requested = requireNotNull(SimpleEffectMagnitude.drawCount(effect))
                val forecast = ExpectedDrawProjection.forecast(context, requested)
                score = score.adjusted(
                    ExpectedDrawProjection.scoreAdjustment(forecast, phase == CardPhase.BATTLE),
                    "Projected $requested Draws (${forecast.projectedPlacementCount} placeable; mean values and tiers)"
                )
            }
            GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD -> {
                // Wisps (17 Dec): the biggest Discard die stored for later, at its average roll.
                val pips = WispsCardPlay.pocketedSparkPips(context)
                score = score.adjusted(if (phase == CardPhase.BATTLE) pips.roundToInt() else PipScale.points(pips),
                    "Biggest Discard die stored on a Mulch for later")
            }
            GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE -> {
                if (phase == CardPhase.CULTIVATION) {
                    // Wisps (17 Dec): the best same-size swap: your gain plus deny.share of the opponent's loss.
                    val best = context.opponents.flatMap { o -> o.board.hand }.flatMap { theirs ->
                        dice.filter { it.sides == theirs.sides && theirs.value > it.value }.map { (theirs.value - it.value).toDouble() }
                    }.maxOrNull()
                    if (best != null) addPips(best * (1 + PipEquivalents.current["deny.share"]), "Best same-size swap, and the opponent's loss")
                }
                if (phase == CardPhase.BATTLE) {
                    val tactical = pollenTheftBattleTacticalAdjustment(context)
                    if (tactical != null) {
                        score = if (tactical.passesSpendingGate) {
                            score.adjusted(
                                tactical.analysis.tacticalValue.roundToInt(),
                                "Battle value of B13-selected Pollen Theft swap"
                            )
                        } else {
                            score.adjusted(
                                -10_000,
                                "No B13-selected Pollen Theft swap meets the meaningful-VP gate"
                            )
                        }
                    }
                }
            }
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW -> {
                if (phase == CardPhase.BATTLE) {
                    val tactical = overgrowthBattleTacticalAdjustment(context)
                    if (tactical != null && tactical != 0) {
                        score = score.adjusted(
                            tactical,
                            "Expected Battle value of B13-selected Overgrowth target"
                        )
                    }
                } else {
                    // Wisps (17 Dec): the die two sizes up, used now, plus the lasting-upgrade credit (R-12).
                    val best = dice.maxOfOrNull { DieValueHeuristics.expectedRoll(nextSides(nextSides(it.sides))) - it.value }
                    if (best != null) {
                        addPips(best, "Best die two sizes up, used now")
                        score = score.adjusted(laterRoundsUpgradeCredit(context), "The upgraded die is kept")
                    }
                }
            }
            GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW -> {
                if (phase == CardPhase.BATTLE) {
                    val tactical = immediateStrikeResolveBattleAdjustment(context)
                    score = if (tactical == null) {
                        score.adjusted(
                            -10_000,
                            "No Strike row meets the B13 immediate-resolution policy"
                        )
                    } else {
                        score.adjusted(
                            (tactical.currentStrikeVp * PipEquivalents.current.vp).roundToInt(),
                            "Strike VP banked now, at the VP worth"
                        )
                    }
                }
            }
            else -> Unit
        }

        // Flowers C (17 Dec): Bursting Blossom's and Forget-Me-Not's mandatory chained Ready Vine.
        if (phase == CardPhase.CULTIVATION && (effect == FlowersCCardPlay.BURSTING || effect == FlowersCCardPlay.FORGET_ME_NOT)) {
            FlowersCCardPlay.chainedVine(context, effect, HumanBaselineCardScorerRegistry())?.let { (vine, value) ->
                score = score.adjusted(value, "Activates ${vine.title}: its gain now less its hold-for-Battle cost")
            }
        }

        // Vines C (17 Dec): the mandatory chained Ready Root, worth its gain now less its hold-for-Battle cost.
        if (phase == CardPhase.CULTIVATION && effect in VinesCCardPlay.CHAIN) {
            val sourceId = context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id
            VinesCCardPlay.chainedRoot(context, effect, sourceId, HumanBaselineCardScorerRegistry())?.let { (root, value) ->
                score = score.adjusted(value, "Activates ${root.title}: its gain now less its hold-for-Battle cost")
            }
        }

        return score
    }

    /**
     * B15F2-1 top-level Overgrowth alignment. The downstream B13 target policy
     * first restricts to the largest legal resulting die size, then uses
     * expected current-Battle value to choose among equivalent results.
     *
     * Top-level Wisp willingness must therefore use the tactical value of that
     * same policy-selected family rather than independently choosing the most
     * tactically attractive legal upgrade. The card's configured Battle base
     * remains its intrinsic/persistent-upgrade value; this method adds only the
     * expected current-Battle consequence of the target B13 will actually use.
     */
    /**
     * B15F2-2 top-level Pollen Theft alignment. The downstream B13 target
     * strategy chooses the legal swap with the best complete multi-row tactical
     * value. Top-level Wisp willingness must inspect that same realization and
     * apply the evaluator's established meaningful-VP spending gate before the
     * Wisp is committed.
     */
    /**
     * B15F2-3 top-level Wisp's Last Word alignment. The downstream B13 row
     * strategy only treats rows passing the established immediate-resolution
     * lock-in policy as worthwhile. Top-level Wisp willingness must therefore
     * require that same policy-qualified realization instead of treating any
     * current lead as sufficient reason to spend the Wisp.
     */
    private fun immediateStrikeResolveBattleAdjustment(
        context: DecisionContext
    ) = BattleImmediateStrikeResolveEvaluator()
        .evaluateAll(context, StrikeRow.entries)
        .filter { it.passesPolicy }
        .maxByOrNull { it.currentStrikeVp }

    private fun pollenTheftBattleTacticalAdjustment(
        context: DecisionContext
    ) = BattlePollenTheftEvaluator()
        .evaluateAll(context, BattlePollenTheftEvaluator().legalChoices(context))
        .maxByOrNull { it.analysis.tacticalValue }

    private fun overgrowthBattleTacticalAdjustment(
        context: DecisionContext
    ): Int? {
        val battle = context.battle ?: return null
        val legalChoices = battle.rows
            .asSequence()
            .filterNot { it.closed }
            .flatMap { row -> row.forPlayer(context.self.id)?.dice.orEmpty().asSequence() }
            .distinctBy { it.handIndex }
            .map { die ->
                EffectDieChoice(
                    index = die.handIndex,
                    sides = die.sides,
                    value = die.value
                )
            }
            .toList()

        val evaluations = BattleTwoStepUpgradeEvaluator().evaluateAll(context, legalChoices)
        if (evaluations.isEmpty()) return null

        val bestResultingSides = evaluations.maxOf { it.resultingSides.value }
        return evaluations
            .asSequence()
            .filter { it.resultingSides.value == bestResultingSides }
            .maxOfOrNull { it.battleAnalysis?.tacticalValue?.roundToInt() ?: 0 }
    }

    fun acquireScore(
        context: DecisionContext,
        card: PlantCard,
        neutralPlayBase: Int
    ): PriorityScore {
        var score = PriorityScore(neutralPlayBase / 5)
        val vp = projectedVp(context, effectiveScoringRule(context, card))
        if (vp > 0) score = score.adjusted(vp * 3, "Projected end-game VP")
        val effectiveEffect = effectiveEffect(context, card)
        if (SimpleEffectMagnitude.drawCount(effectiveEffect) != null || effectiveEffect == GameEffect.UPGRADE_DIE_AND_USE_NOW || effectiveEffect == GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS || effectiveEffect == GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW) {
            score = score.adjusted(4, "Broadly useful effect")
        }
        return score
    }

    fun lossValue(
        context: DecisionContext,
        card: CreatureCardView,
        neutralPlayBase: Int
    ): Int = neutralPlayBase + projectedVp(context, card.scoringRule) * 10

    fun wispPlayScore(
        context: DecisionContext,
        card: WispCard,
        base: Int
    ): PriorityScore {
        val phase = CardPhase.from(context.phase)
        val battle = phase == CardPhase.BATTLE
        var score = playScore(context, phase, card.effect, card.name, base)
        // Wisps (designer, 17 Dec): the measured gain against the end-game VP the played Wisp gives up.
        fun points(pips: Double) = if (battle) pips.roundToInt() else PipScale.points(pips)
        val gain: Pair<Double, String>? = when {
            WispsCardPlay.isPollinating(card.effect) -> WispsCardPlay.pollinatingPips(context, card.effect) to
                "Butterfly gained for the rest of the game, or refreshed"
            card.effect == GameEffect.GAIN_ANY_TWO_CRITTERS -> WispsCardPlay.critterPips(context) to "Two critters held"
            card.effect == GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP -> WispsCardPlay.honorPips(context, battle) to
                "A stolen Wisp's VP (unseen: the deck's average), and the opponent's loss"
            card.effect == GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR -> WispsCardPlay.berryPips(context, battle) to
                "1 VP from each opponent holding a Wisp"
            else -> null
        }
        if (gain != null) score = score.adjusted(points(gain.first), gain.second)
        if (card.endGameVp > 0) score = score.adjusted(-points(WispsCardPlay.vpCost(context, card, battle)), "Gives up the Wisp's ${card.endGameVp} VP")
        return score
    }

    fun effectiveEffect(context: DecisionContext, card: PlantCard): GameEffect =
        context.grove.plantStacks.firstOrNull { it.name == card.name }?.effect
            ?: context.self.board.creature.firstOrNull { it.name == card.name }?.effect
            ?: card.effect

    fun effectiveScoringRule(context: DecisionContext, card: PlantCard): PlantScoringRule =
        context.grove.plantStacks.firstOrNull { it.name == card.name }?.scoringRule
            ?: context.self.board.creature.firstOrNull { it.name == card.name }?.scoringRule
            ?: card.scoringRule

    fun projectedVp(context: DecisionContext, rule: PlantScoringRule): Int =
        when (rule) {
            is PlantScoringRule.Fixed -> rule.points
            PlantScoringRule.PerButterfly -> context.self.board.butterflies.size
            PlantScoringRule.PerGraftedVine -> context.self.board.creature.count { it.type == PlantType.VINE }
            PlantScoringRule.PerGraftedFlower -> context.self.board.creature.count { it.type == PlantType.FLOWER }
            PlantScoringRule.PerOwnedD4 ->
                (context.self.board.supply + context.self.board.hand + context.self.board.discard)
                    .count { it.sides == 4 } +
                    context.self.board.mulch.count { it.storedDieSides?.value == 4 } +
                    context.self.board.pendingMulch.count { it.storedDieSides?.value == 4 }
        }

    fun scoreDieTarget(
        effect: GameEffect,
        context: DecisionContext,
        die: EffectDieChoice,
        normalPurchasingPower: Int? = null
    ): PriorityScore {
        val gain = SharedDieEffectOutcome.projectedPips(effect, die.sides, die.value) ?: when (effect) {
            GameEffect.DOUBLE_ONE_DIE -> minOf(die.sides, die.value * 2) - die.value
            // Vines C (17 Dec): Reap discards the die that loses least: its face.
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT -> -die.value
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20 -> DieValueHeuristics.actualRaiseGain(
                die.sides, die.value, requireNotNull(SimpleEffectMagnitude.raiseAmount(effect))
            )
            GameEffect.DISTRIBUTE_FOUR_RAISES,
            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_D8_PLUS_1,
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE,
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE -> DieValueHeuristics.actualRaiseGain(die.sides, die.value, 1)
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW -> DieValueHeuristics.actualRaiseGain(die.sides, die.value, 2)
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS ->
                RootsCCardPlay.onARollGain(die.sides, die.value).let { if (it.isInfinite()) -100 else it.roundToInt() }
            GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE -> DieValueHeuristics.actualRaiseGain(
                die.sides, die.value, 2 * context.self.board.creature.count { it.type == PlantType.VINE }
            )
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.REROLL_PER_DISTINCT_SIZE,
            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3 -> DieValueHeuristics.expectedRerollGain(die.sides, die.value).roundToInt()
            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
            GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE -> DieValueHeuristics.flipGain(die.sides, die.value)
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE -> -(die.value - 1)
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX,
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX -> DieValueHeuristics.setToMaximumGain(die.sides, die.value)
            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 -> 3 - die.value
            GameEffect.UPGRADE_DIE_AND_USE_NOW,
            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS -> nextSides(die.sides) - die.sides
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW ->
                DieValueHeuristics.expectedConditionalAwakeningGain(die.sides, die.value)?.roundToInt() ?: 0
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE ->
                DieValueHeuristics.actualRaiseGain(die.sides, die.value, 1)
            else -> 0
        }
        var score = PriorityScore(50).adjusted(gain * 4, "Target value swing")
        if (effect == GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND ||
            effect == GameEffect.USE_DIE_FROM_DISCARD_NOW || effect == GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE) {
            val discardDie = context.self.board.discard.firstOrNull { it.index == die.index }
            if (discardDie != null) {
                val availability = FutureDiceAvailability.forDiscardDie(context, discardDie)
                score = score.adjusted(die.sides * 2, "Recover a higher-sided discarded die")
                score = score.adjusted(
                    (availability.approximateDrawsUntilAvailable - 1).coerceIn(0, 12),
                    "Accelerate natural recycle availability"
                )
                if (availability.battleIsNext && availability.approximateDrawsUntilAvailable > 1) {
                    score = score.adjusted(15, "Make die available before imminent Battle")
                }
            }
        }
        if (context.phase != null && CardPhase.from(context.phase) == CardPhase.CULTIVATION && gain > 0) {
            val power = normalPurchasingPower
                ?: PurchaseThresholdHeuristics.purchasingPower(context.self.board)
            val bonus = PurchaseThresholdHeuristics.thresholdBonus(
                power,
                power + gain,
                PurchaseThresholdHeuristics.availableCostTiers(context.grove),
                10
            )
            if (bonus != 0) score = score.adjusted(bonus, "Target crosses Buy threshold")
        }
        return score
    }

    /**
     * Candidate branches visible to Petal To Die 4 during Cultivation. The
     * effect executor remains the owner of legality; this helper mirrors the
     * player-visible branch conditions only so top-level card valuation and the
     * later branch decision can use the same ordinary-human comparison.
     */
    fun petalToDie4CultivationChoices(context: DecisionContext): List<PetalToDie4Choice> =
        buildList {
            if ((context.grove.graftBed[DieSides.D4] ?: 0) > 0) {
                add(PetalToDie4Choice.GainD4)
            }
            context.self.board.hand
                .filter { it.sides == DieSides.D4.value }
                .forEach { die ->
                    add(
                        PetalToDie4Choice.TrashD4AndRaiseAll(
                            EffectDieChoice(die.index, die.sides, die.value)
                        )
                    )
                }
        }

    /**
     * Shared Petal To Die 4 branch valuation. A common zero base is deliberate:
     * callers care about relative branch benefit, while the card's own base score
     * remains in its card scorer.
     */
    fun petalToDie4BranchScore(
        context: DecisionContext,
        choice: PetalToDie4Choice
    ): PriorityScore =
        when (choice) {
            PetalToDie4Choice.GainD4 ->
                PriorityScore(0)
                    .adjusted(18, "Gain a D4 set to 4")
                    .adjusted(PETAL_D4_END_GAME_VP_POINTS, "Additional D4 increases Petal To Die 4 end-game VP")

            is PetalToDie4Choice.TrashD4AndRaiseAll -> {
                val gain = context.self.board.hand
                    .filterNot { it.index == choice.die.index }
                    .sumOf { DieValueHeuristics.actualRaiseGain(it.sides, it.value, 4) }
                PriorityScore(0)
                    .adjusted(gain * 3, "Raise all remaining dice +4")
                    .adjusted(-8, "Trash one D4")
                    .adjusted(-PETAL_D4_END_GAME_VP_POINTS, "Trashed D4 reduces Petal To Die 4 end-game VP")
            }
        }

    /**
     * Petal To Die 4 Battle branch value combines the existing complete tactical
     * realization with the D4's persistent scoring value. Immediate Strike VP
     * adds a graded premium: two gained VP is deliberately meaningful, but not
     * a hard branch-selection threshold.
     */
    fun petalToDie4BattleBranchScore(
        @Suppress("UNUSED_PARAMETER") context: DecisionContext,
        analysis: dugsolutions.leaf.v35.player.decision.baseline.battle.BattleActionAnalysis<PetalToDie4Choice>
    ): PriorityScore {
        val d4Vp = when (analysis.realization) {
            PetalToDie4Choice.GainD4 -> PETAL_D4_END_GAME_VP_POINTS
            is PetalToDie4Choice.TrashD4AndRaiseAll -> -PETAL_D4_END_GAME_VP_POINTS
        }
        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(d4Vp, if (d4Vp > 0) {
                "Additional D4 increases Petal To Die 4 end-game VP"
            } else {
                "Trashed D4 reduces Petal To Die 4 end-game VP"
            })
            .adjusted(
                analysis.vpImpact.gain * PETAL_IMMEDIATE_BATTLE_VP_POINTS,
                "Immediate Petal To Die 4 Battle VP benefit"
            )
    }

    private fun realizableSequentialRaises(dice: List<DieView>, raises: Int): Int =
        minOf(raises, dice.sumOf { (it.sides - it.value).coerceAtLeast(0) })

    fun rowNeedBonus(context: DecisionContext, row: StrikeRow): Int =
        RowNeedHeuristics.calculate(context, row).needScore / 2

    fun preservationValue(context: DecisionContext, ownerIsSelf: Boolean, cardName: String): Int {
        val cards = if (ownerIsSelf) context.self.board.creature else context.opponents.flatMap { it.board.creature }
        val card = cards.firstOrNull { it.name == cardName } ?: return 0
        return 20 + card.cost * 2 + projectedVp(context, card.scoringRule) * 6
    }

    private fun bestRaise(dice: List<DieView>, amount: Int): Int =
        dice.maxOfOrNull { DieValueHeuristics.actualRaiseGain(it, amount) } ?: 0

    private fun bestLowestToMax(dice: List<DieView>): Int {
        val low = dice.minOfOrNull { it.value } ?: return 0
        return dice.filter { it.value == low }.maxOfOrNull { DieValueHeuristics.setToMaximumGain(it) } ?: 0
    }

    private fun bestBattleRowNeed(context: DecisionContext): Int =
        if (context.battle == null) 0 else StrikeRow.entries.maxOfOrNull { RowNeedHeuristics.calculate(context, it).needScore } ?: 0

    private fun expectedNextDraw(context: DecisionContext): Double {
        val next = context.self.board.supply.minByOrNull { it.sides }
            ?: context.self.board.discard.minByOrNull { it.sides }
        return next?.let { CultivationPipOutcome.expectedNewDie(it.sides) } ?: 0.0
    }

    private const val PETAL_D4_END_GAME_VP_POINTS = 10
    private const val PETAL_IMMEDIATE_BATTLE_VP_POINTS = 5

    private fun nextSides(sides: Int): Int = when (sides) {
        4 -> 6
        6 -> 8
        8 -> 10
        10 -> 12
        12 -> 20
        else -> sides
    }
}
