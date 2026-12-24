package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.projection.ExpectedDrawProjection
import dugsolutions.leaf.v35.player.decision.baseline.projection.VineFirstStepProjection
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Vines C in Battle (designer-agreed 17 Dec 2026): the first step's Strike projection plus the mandatory
 * chained Ready Root's own Battle value, measured on the Strikes as the first step leaves them (designer,
 * 23 Dec 2026). A Root that can only lose counts as a loss, because the chain must use it.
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
        // The die the first step sets to its maximum or discards.
        var chosen: Int? = null
        val first: Pair<Double, String> = when (effect) {
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT -> raiseAll(context, dice.filter { it.sides == 8 }, 4) to "+4 on every D8"
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT -> raiseAll(context, dice, 2) to "+2 on every die"
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT -> {
                val best = dice.filter { it.sides <= 12 }
                    .mapNotNull { die -> raises.fourMorePlan(context, listOf(die), die.sides - die.value)?.let { die.index to it.second } }
                    .maxByOrNull { it.second }
                chosen = best?.first
                (best?.second ?: 0.0) to "Best die up to a D12 set to its maximum"
            }
            else -> {
                val best = context.self.board.hand.map {
                    it to ExpectedDrawProjection.forecast(context, count = 2, removeHandDieIndex = it.index).tacticalEstimate
                }.maxWithOrNull(compareBy({ it.second }, { -it.first.value }))
                chosen = best?.first?.index
                (best?.second ?: 0.0) to "Discard one, draw two into the Strikes"
            }
        }
        var score = BattleProjectedActionScore.fromCompleteProjection(first.first, first.second)
        val sourceId = context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id
        val afterStep = VineFirstStepProjection.after(context, effect, chosen)
        VinesCCardPlay.readyRoots(context, sourceId)
            .map { root -> root to rootValue(afterStep, root) }
            .maxByOrNull { it.second }
            ?.let { (root, value) -> score = score.adjusted(value, "Activates ${root.title}") }
        return score
    }

    /**
     * What activating [root] now does to the Strikes, in points above doing nothing. The chain must activate it, so a
     * Root that has to change a die or leave a Strike can be worth less than zero (designer, 20 Dec 2026).
     */
    fun rootValue(context: DecisionContext, root: CreatureCardView): Int {
        val value = (VinesABattlePriority(cardScorers).effectScore(context, root) ?: return 0).total - origin
        if (value >= 0) return value
        return when (root.effect) {
            in VinesCCardPlay.CAN_LOSE -> value
            GameEffect.SET_DIE_TO_MATCH_ANOTHER -> raises.forcedKindred(context)?.roundToInt() ?: 0
            in BattleWithdrawalActivationPriority.EFFECTS ->
                BattleWithdrawalActivationPriority().forcedValue(context, root.effect)?.roundToInt() ?: 0
            else -> 0
        }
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
