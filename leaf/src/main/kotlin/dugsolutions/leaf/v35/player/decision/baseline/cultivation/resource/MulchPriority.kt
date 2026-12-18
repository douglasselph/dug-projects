package dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource

import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.context.DicePoolQuality
import dugsolutions.leaf.v35.player.decision.baseline.context.PhaseProximity
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView

/**
 * Mulching a Hand die (designer-agreed 17 Dec 2026, on the one value scale): the stored die is a Mulch token
 * worth its average roll plus `mulch.battle_premium`, less the face given up now, and less
 * `buy.new_cost_reached` when that face was what reached a Buy cost. A D8 showing 1 (+6.5 pips) beats a D6
 * Draw; a D6 showing 5 (+1.5) does not. The die cycles as before once the Mulch is used, so its later draws
 * are unchanged. No random willingness gate.
 */
object MulchPriority {
    private const val NO_TARGET_PENALTY = 100

    data class TimingObservation(
        val battleIsNext: Boolean,
        val preparedMulchCount: Int,
        val upcomingSupplySides: List<Int>,
        val upcomingSupplyAverageSides: Double?,
        val approximateNaturalRecycleDraws: Int
    )

    fun score(context: DecisionContext, normalPurchasingPower: Int): PriorityScore {
        require(normalPurchasingPower >= 0) { "Normal purchasing power cannot be negative" }
        val bestTarget = preferredTarget(context, normalPurchasingPower)
            ?: return PriorityScore(PipScale.ORIGIN - NO_TARGET_PENALTY).adjusted(0, "No Hand die to Mulch")
        return targetScore(context, bestTarget, normalPurchasingPower)
    }

    fun preferredTarget(context: DecisionContext, normalPurchasingPower: Int): DieView? =
        context.self.board.hand.maxByOrNull { targetScore(context, it, normalPurchasingPower).total }

    /** The pips Mulching [die] gains. */
    fun gainPips(context: DecisionContext, die: DieView, weights: PipEquivalents = PipEquivalents.current): Double =
        DieValueHeuristics.expectedRoll(die.sides) + weights["mulch.battle_premium"] - die.value

    fun targetScore(context: DecisionContext, die: DieView, normalPurchasingPower: Int): PriorityScore {
        require(normalPurchasingPower >= 0) { "Normal purchasing power cannot be negative" }
        val weights = PipEquivalents.current
        val after = (normalPurchasingPower - die.value).coerceAtLeast(0)
        return PriorityScore(PipScale.ORIGIN)
            .adjusted(PipScale.points(DieValueHeuristics.expectedRoll(die.sides) + weights["mulch.battle_premium"]),
                "Mulch token: the D${die.sides}'s average roll plus the Mulch premium")
            .adjusted(-PipScale.points(die.value.toDouble()), "Gives up the ${die.value} showing now")
            .adjusted(PurchaseThresholdHeuristics.newCostBonus(normalPurchasingPower, after,
                PurchaseThresholdHeuristics.availableCostTiers(context.grove), weights.points("buy.new_cost_reached")),
                "Buy cost lost this round")
    }

    /** Approximate visible timing if this Hand die instead had to cycle naturally. */
    fun timingObservation(context: DecisionContext, die: DieView): TimingObservation {
        require(die in context.self.board.hand) { "Mulch timing observation requires a Hand die" }
        val quality = DicePoolQuality.observe(context)
        val lowerDiscardAhead = context.self.board.discard.count { candidate ->
            candidate.sides < die.sides || (candidate.sides == die.sides && candidate.index < die.index)
        }
        return TimingObservation(
            battleIsNext = PhaseProximity.battleIsNext(context),
            preparedMulchCount = quality.preparedMulchCount,
            upcomingSupplySides = quality.nextSupplySides,
            upcomingSupplyAverageSides = quality.nextSupplySides.takeIf { it.isNotEmpty() }?.average(),
            approximateNaturalRecycleDraws = context.self.board.supply.size + lowerDiscardAhead + 1
        )
    }
}
