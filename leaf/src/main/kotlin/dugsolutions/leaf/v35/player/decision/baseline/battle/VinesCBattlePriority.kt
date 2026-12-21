package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.projection.ExpectedDrawProjection
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Vines C in Battle (designer-agreed 17 Dec 2026): the first step's Strike projection plus the mandatory
 * chained Ready Root's own Battle score (each measured on the current Strikes; the Root's own use is not
 * re-projected after the first step).
 */
class VinesCBattlePriority(
    private val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
) {
    private val origin = BattleUtilityPolicy.ORIGIN
    private val raises = RootsBBattlePriority(policy)

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (effect !in VinesCCardPlay.CHAIN || context.battle == null) return null
        val dice = openDice(context)
        val first: Pair<Double, String> = when (effect) {
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT -> raiseAll(context, dice.filter { it.sides == 8 }, 4) to "+4 on every D8"
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT -> raiseAll(context, dice, 2) to "+2 on every die"
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT ->
                (dice.filter { it.sides <= 12 }.mapNotNull { raises.fourMorePlan(context, listOf(it), it.sides - it.value)?.second }
                    .maxOrNull() ?: 0.0) to "Best die up to a D12 set to its maximum"
            else -> (context.self.board.hand.maxOfOrNull {
                ExpectedDrawProjection.forecast(context, count = 2, removeHandDieIndex = it.index).tacticalEstimate
            } ?: 0.0) to "Discard one, draw two into the Strikes"
        }
        var score = BattleProjectedActionScore.fromCompleteProjection(first.first, first.second)
        val sourceId = context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id
        val vinesA = VinesABattlePriority(cardScorers)
        VinesCCardPlay.readyRoots(context, sourceId)
            .mapNotNull { root -> vinesA.effectScore(context, root)?.let { root to (it.total - origin).coerceAtLeast(0) } }
            .maxByOrNull { it.second }
            ?.let { (root, value) -> score = score.adjusted(value, "Activates ${root.title}") }
        return score
    }

    /** Every open own Strike die raised by up to [amount], capped. */
    fun raiseAllOpen(context: DecisionContext, amount: Int): Double = raiseAll(context, openDice(context), amount)

    fun openDiceOf(context: DecisionContext): List<EffectDieChoice> = openDice(context)

    /** Every die in [dice] raised by up to [amount], capped: the one plan that places all of them. */
    private fun raiseAll(context: DecisionContext, dice: List<EffectDieChoice>, amount: Int): Double {
        val total = dice.sumOf { min(amount, it.sides - it.value) }
        if (total == 0) return 0.0
        return raises.fourMorePlan(context, dice, total, perDieCap = amount)?.second ?: 0.0
    }

    private fun openDice(context: DecisionContext): List<EffectDieChoice> =
        context.battle?.rows.orEmpty().filterNot { it.closed }.flatMap { row ->
            row.forPlayer(context.self.id)?.takeUnless { it.withdrawn }?.dice.orEmpty()
                .map { EffectDieChoice(it.handIndex, it.sides, it.value) }
        }
}
