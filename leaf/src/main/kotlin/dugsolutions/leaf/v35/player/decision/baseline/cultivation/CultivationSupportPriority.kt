package dugsolutions.leaf.v35.player.decision.baseline.cultivation

import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.ReserveResource
import dugsolutions.leaf.v35.player.decision.baseline.common.ResourceReserveHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import kotlin.math.roundToInt

/**
 * Values one concrete Cultivation Support opportunity.
 *
 * Unlike the earlier flat Support score, this scorer asks whether the specific
 * offered action produces enough visible value to justify using the resource
 * now. On the one value scale (R-12): the Draw origin plus the pips gained, less
 * the worth of what is spent (Water, Mulch, Butterfly, Worm) from the weights file
 * `data/ai/human-baseline-pip-equivalents.properties`. Done is the origin, so a
 * Support is used only when it gains more than it costs.
 *
 * This scorer evaluates the currently named target (die, Plant, stored Mulch,
 * or Wisp). B6 aligns downstream Effect target/branch valuation where a Support
 * or card launches a secondary choice; broader Effect-choice certification is
 * intentionally handled in its own Milestone-2 area.
 */
object CultivationSupportPriority {
    private const val ORIGIN = PipScale.ORIGIN

    /** Wisps are not on the one value scale yet (R-19); see [HumanBaselineCultivationStrategy]. */
    const val OFF_SCALE_DONE_GAP = 55 - PipScale.ORIGIN

    private const val WATER_REFRESH_PLANT_VALUE_DIVISOR = 4
    private const val WATER_REFRESH_BUTTERFLY_BONUS = 8

    private const val WORM_FLIP_CARD_VALUE_DIVISOR = 2

    fun score(
        context: DecisionContext,
        action: SupportAction,
        cardScorers: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy,
        weights: PipEquivalents = PipEquivalents.current
    ): PriorityScore =
        when (action) {
            is SupportAction.PlayWisp ->
                cardScorers.forWisp(action.card).wispPlayScore(context, action.card)

            // R-12: every Support scores the Draw origin plus the pips it gains, less what it spends
            // (weights file), so it beats Done (the origin) only when it gains more than it costs.
            is SupportAction.UseWaterReroll -> {
                val expectedGain = listOfNotNull(action.die, action.second).sumOf {
                    DieValueHeuristics.expectedRerollGain(it.sides, it.value)
                }
                PriorityScore(ORIGIN)
                    .adjusted(PipScale.points(expectedGain), "Expected reroll gain")
                    .spending(waterWorth(context, weights), "Water")
            }

            SupportAction.UseWaterRefresh -> {
                val spentPlantValue = context.self.board.creature
                    .filter { it.isFaceDown }
                    .sumOf { cardScorers.forPlant(it).lossValue(context, it) }
                val spentButterflies = context.self.board.butterflies.count { !it.isFaceUp }
                PriorityScore(ORIGIN)
                    .adjusted(
                        spentPlantValue / WATER_REFRESH_PLANT_VALUE_DIVISOR +
                            spentButterflies * WATER_REFRESH_BUTTERFLY_BONUS,
                        "Spent Plants and Butterflies made Ready"
                    )
                    .spending(waterWorth(context, weights), "Water")
            }

            is SupportAction.UseMulch -> {
                val sides = action.token.sides?.value ?: 4
                val roll = DieValueHeuristics.expectedRoll(sides)
                val power = policy.normalPurchasingPower(context)
                val newCost = PurchaseThresholdHeuristics.expectedThresholdBonus(
                    power, (1..sides).toList(),
                    PurchaseThresholdHeuristics.availableCostTiers(context.grove),
                    weights.points("buy.new_cost_reached")
                ).roundToInt()
                PriorityScore(ORIGIN)
                    .adjusted(PipScale.points(roll), "Stored D$sides rolled into this buy")
                    .adjusted(newCost, "Chance the die reaches a new Buy cost")
                    .spending(roll + weights.mulchBattlePremium, "Mulch (its die plus the Battle premium)")
            }

            is SupportAction.UseGrowthPop -> PlantActivationPriority.score(context, action.card, cardScorers, policy)
            is SupportAction.UseWormFlip -> {
                val card = context.self.board.creature.firstOrNull { it.id == action.cardId }
                if (card == null) {
                    PriorityScore(-30)
                } else if (card.isFaceDown) {
                    val cardValue = cardScorers.forPlant(card).lossValue(context, card)
                    PriorityScore(ORIGIN)
                        .adjusted(cardValue / WORM_FLIP_CARD_VALUE_DIVISOR, "Half the flipped Plant's value")
                        .spending(weights["worm.flip_cost"], "Worm")
                        .withReservePenalty(context, ReserveResource.WORM, policy)
                } else {
                    val otherFaceUp = context.self.board.creature.count { it.isFaceUp } - 1
                    val spent = context.self.board.creature.filter { it.isFaceDown }
                    // Flip down is most useful when it completes the natural Cleanup Refresh.
                    // With other face-up Plants remaining, conserve the Worm instead of
                    // repeatedly flipping cards back and forth.
                    if (otherFaceUp == 0 && spent.isNotEmpty()) {
                        val recoveredValue = spent.sumOf {
                            cardScorers.forPlant(it).lossValue(context, it).coerceAtLeast(0)
                        }
                        PriorityScore(45 - OFF_SCALE_DONE_GAP + recoveredValue / 4)
                            .adjusted(0, "Flip last face-up Plant down to enable Cleanup Refresh")
                            .withReservePenalty(context, ReserveResource.WORM, policy)
                    } else {
                        PriorityScore(-30).adjusted(0, "Does not complete group Refresh")
                    }
                }
            }

            is SupportAction.UseButterfly -> {
                val expectedGain = DieValueHeuristics.expectedKeepBestRerollGain(
                    action.die.sides,
                    action.die.value
                )
                val refreshDue = refreshDueAtCleanup(context)
                PriorityScore(ORIGIN)
                    .adjusted(PipScale.points(expectedGain), "Expected keep-the-better reroll gain")
                    .spending(
                        if (refreshDue) weights.butterflyRefreshDue else weights.butterfly,
                        if (refreshDue) "Butterfly (back at this Cleanup's Refresh)" else "Butterfly"
                    )
            }
        }

    /** Water's worth kept: more for the last one (weights file, designer scenarios R-12). */
    fun waterWorth(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double =
        if (context.self.board.water <= 1) weights.waterLast else weights.water

    /** Every Plant is Spent, so the Creature (Butterflies included) Refreshes at this Cleanup. */
    fun refreshDueAtCleanup(context: DecisionContext): Boolean {
        val creature = context.self.board.creature
        return creature.isNotEmpty() && creature.none { it.isFaceUp }
    }

    private fun PriorityScore.spending(pips: Double, what: String): PriorityScore {
        val cost = PipScale.points(pips)
        return if (cost == 0) this else adjusted(-cost, "Spends $what, worth $pips pips")
    }

    private fun PriorityScore.withReservePenalty(
        context: DecisionContext,
        resource: ReserveResource,
        policy: HumanBaselinePolicy
    ): PriorityScore {
        val targets = policy.protectedCultivationResourceReserve(context)
        val status = ResourceReserveHeuristics.status(context.self.board, resource, targets)
        val penalty = ResourceReserveHeuristics.spendPenalty(
            status = status,
            amount = 1,
            pointsPerMissingUnit = policy.cultivationReserveSpendPenaltyPerUnit(context, resource)
        )
        return if (penalty == 0) this else adjusted(penalty, "Spends into protected $resource reserve")
    }
}
