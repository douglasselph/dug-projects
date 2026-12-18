package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.projection.ExpectedDrawProjection
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import kotlin.math.max

/**
 * Flowers C in Battle (designer-agreed 17 Dec 2026), 1 point per pip of Strike margin. The chained Ready Vine
 * counts its own Battle score above the origin; Draws count their expected Strike placement.
 * - Bursting Blossom: the Vine, then a Draw per die at its maximum, up to 2.
 * - Forget-Me-Not: the biggest Discard die placed in its best Strike, then the Vine.
 * - Queen's Blossom: a Draw, then the better of a second Draw and the Vine.
 * O Edelweiss keeps `BattleOEdelweissAnalyzer`.
 */
class FlowersCBattlePriority(
    private val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
) {
    private val origin = BattleUtilityPolicy.ORIGIN

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (context.battle == null || effect !in FlowersCCardPlay.VINE_CHAIN) return null
        val vine = bestVine(context, effect)
        val vineValue = vine?.second?.toDouble() ?: 0.0
        val vineName = vine?.first?.title ?: "no Ready Vine"
        return when (effect) {
            FlowersCCardPlay.BURSTING -> {
                val draws = FlowersCCardPlay.burstingDraws(context, vine?.first)
                val drawn = if (draws == 0) 0.0 else ExpectedDrawProjection.forecast(context, draws).tacticalEstimate
                BattleProjectedActionScore.fromCompleteProjection(vineValue + drawn, "Activates $vineName; $draws Draws for dice at max")
            }
            FlowersCCardPlay.FORGET_ME_NOT -> {
                val sides = FlowersCCardPlay.bestDiscardSides(context)
                    ?: return PriorityScore(origin - 100).adjusted(0, "No die in the Discard")
                val placed = BattleDiePlacementAnalyzer()(context, DieValueHeuristics.expectedRoll(sides), BattleAnalysisMode.EXPECTED)
                    .maxOfOrNull { it.tacticalValue } ?: return PriorityScore(origin - 100).adjusted(0, "No open Strike Square")
                BattleProjectedActionScore.fromCompleteProjection(placed + vineValue, "D$sides from the Discard into a Strike; activates $vineName")
            }
            else -> {
                val one = ExpectedDrawProjection.forecast(context, 1).tacticalEstimate
                val second = ExpectedDrawProjection.forecast(context, 2).tacticalEstimate - one
                BattleProjectedActionScore.fromCompleteProjection(one + max(second, vineValue),
                    if (vineValue > second) "A Draw, then activates $vineName" else "Two Draws")
            }
        }
    }

    private fun bestVine(context: DecisionContext, effect: GameEffect): Pair<CreatureCardView, Int>? {
        val vinesA = VinesABattlePriority(cardScorers)
        return VinesCCardPlay.readyPlants(context, FlowersCCardPlay.sourceId(context, effect), PlantType.VINE)
            .mapNotNull { v -> vinesA.effectScore(context, v)?.let { v to (it.total - origin).coerceAtLeast(0) } }
            .maxByOrNull { it.second }
    }
}
