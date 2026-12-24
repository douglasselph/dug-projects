package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.BattleView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Sapping Snapdragon in Battle (designer scenarios, 23 Dec 2026): raise one own die by 2 per grafted Vine, then reduce
 * any die in an open Strike by as much. Both parts are worth what they do to the Strikes. The activation score, the
 * die raised and the die reduced all come from the same projection, so the targets realize the value that chose the card.
 */
class SnapdragonBattlePriority(
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    private val rowAssessor: BattleRowAssessor = BattleRowAssessor(policy),
    private val analyzer: BattleActionAnalyzer = BattleActionAnalyzer(BattleSwingEvaluator(policy))
) {
    companion object {
        val EFFECT = GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE
    }

    private data class Target(val owner: PlayerId, val index: Int)

    fun score(context: DecisionContext): PriorityScore? =
        targets(context).filter { it.owner == context.self.id }.mapNotNull { raiseValue(context, it.index) }.maxOrNull()
            ?.let { BattleProjectedActionScore.fromCompleteProjection(it, "Best Raise and cut across Strikes") }

    /** Raising the own die at [index], followed by the best cut. */
    fun raiseValue(context: DecisionContext, index: Int): Double? {
        val raise = Target(context.self.id, index)
        return targets(context).mapNotNull { value(context, listOf(raise to amount(context), it to -amount(context))) }.maxOrNull()
    }

    /** Cutting one die once the Raise is done. */
    fun cutValue(context: DecisionContext, owner: PlayerId, index: Int): Double? =
        value(context, listOf(Target(owner, index) to -amount(context)))

    private fun amount(context: DecisionContext) = 2 * context.self.board.creature.count { it.type == PlantType.VINE }

    private fun targets(context: DecisionContext): List<Target> = context.battle?.rows.orEmpty().filterNot { it.closed }
        .flatMap { row -> row.players.filterNot { it.withdrawn }.flatMap { p -> p.dice.map { Target(p.playerId, it.handIndex) } } }

    private fun value(context: DecisionContext, changes: List<Pair<Target, Int>>): Double? {
        val battle = context.battle ?: return null
        val after = changes.fold(battle) { view, (target, by) -> view.adjusted(target, by) }
        val rows = battle.rows.filter { row ->
            !row.closed && changes.any { (target, _) -> row.forPlayer(target.owner)?.dice?.any { it.handIndex == target.index } == true }
        }.map { it.row }
        val changed = rows.map { row ->
            val was = rowAssessor(context, row)
            val now = rowAssessor(context, row, after)
            if (!was.available || !now.available) return null
            BattleActionRowChange.from(was, now)
        }
        return analyzer(context, BattleActionRealization(changes, BattleAnalysisMode.DETERMINISTIC, changed)).tacticalValue
    }

    /** One die moved by [by], kept between 1 and its size, as the engine does. */
    private fun BattleView.adjusted(target: Target, by: Int): BattleView = copy(rows = rows.map { row ->
        row.copy(players = row.players.map { player ->
            val die = player.dice.firstOrNull { player.playerId == target.owner && it.handIndex == target.index }
            if (die == null) player else {
                val value = (die.value + by).coerceIn(1, die.sides)
                player.copy(dice = player.dice.map { if (it === die) it.copy(value = value) else it },
                    dieTotal = player.dieTotal + value - die.value, total = player.total + value - die.value)
            }
        })
    })
}
