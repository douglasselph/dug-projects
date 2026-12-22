package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import kotlin.math.roundToInt

/**
 * The moderate Dice First preference (Playground PG-07b.2, designer 21 Dec 2026), added to HB-v39-02-C's purchase
 * worth in Cultivation before the first Battle only ([OpeningPreferenceModifier.isOpening]).
 *
 * A die whose average roll is above the average roll of the dice the player owns (Supply, Hand and Discard, as C's
 * purchase worth counts them) gains [pipsPerLiftPip] pips for every pip it lifts: from the starting dice (average 3.0)
 * a D12 lifts 3.5, a D6 only 0.5. Within a two-purchase plan the second die is judged against the average after the
 * first. Plants are left exactly as C values them: no penalty for the fifth Plant. Holds no state.
 */
class DiceLiftPreferenceModifier(val pipsPerLiftPip: Int) : PurchaseScoreModifier {
    init {
        require(pipsPerLiftPip >= 0) { "A lift bonus is a non-negative number of pips: $pipsPerLiftPip" }
    }

    override fun modify(context: DecisionContext, item: BuyItem, score: PriorityScore): PriorityScore {
        if (item !is BuyItem.Die || pipsPerLiftPip == 0 || !OpeningPreferenceModifier.isOpening(context)) return score
        val average = OpeningPreferenceModifier.ownedAverage(context)
        val lift = DieValueHeuristics.expectedRoll(item.sides.value) - average
        if (lift <= 0.0) return score
        val pips = pipsPerLiftPip * lift
        return score.adjusted((pips * PipScale.POINTS_PER_PIP).roundToInt(),
            "Dice First (moderate): D${item.sides.value} lifts your dice average of ${"%.2f".format(average)} by " +
                "${"%.2f".format(lift)} before Battle 1 (+${"%.1f".format(pips)} pips)")
    }
}
