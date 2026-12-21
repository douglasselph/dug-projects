package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Critter

/**
 * Roots C in Battle (designer-agreed 17 Dec 2026): Root Awakening and Root Appreciation scored by
 * the change in Strike Square totals and what it does to each Strike, like the other projected
 * cards. Root on a Roll and Root Cause already have projections.
 */
class RootsCBattlePriority(
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    private val ownTotal: BattleOwnTotalChangeAnalyzer = BattleOwnTotalChangeAnalyzer(policy)
) {
    companion object {
        val EFFECTS: Set<GameEffect> = setOf(
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT
        )
        private const val ORIGIN = BattleUtilityPolicy.ORIGIN
        private const val NOTHING_TO_GAIN = -100
    }

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        val battle = context.battle ?: return null
        val open = battle.rows.filterNot { it.closed }.mapNotNull { row ->
            row.forPlayer(context.self.id)?.takeUnless { it.withdrawn }?.let { row.row to it }
        }
        return when (effect) {
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW -> {
                // The new die is rolled now in the same Strike: average the consequence over its faces.
                val best = open.flatMap { (row, side) -> side.dice.map { row to it } }.mapNotNull { (row, die) ->
                    val upgraded = DieValueHeuristics.conditionalAwakeningUpgradeSides(die.sides, die.value, context.grove.graftBed)
                        ?: return@mapNotNull null
                    val outcomes = (1..upgraded).mapNotNull { face ->
                        ownTotal(context, die.handIndex, row, (face - die.value).toDouble(), BattleAnalysisMode.EXPECTED)?.tacticalValue
                    }
                    if (outcomes.size == upgraded) outcomes.average() else null
                }.maxOrNull()
                if (best == null) PriorityScore(ORIGIN).adjusted(NOTHING_TO_GAIN, "No die can be upgraded")
                else BattleProjectedActionScore.fromCompleteProjection(best, "Expected Strike consequence of the upgraded die, over its faces")
            }
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT -> {
                // The new Worm (worth one more than now) and +1 for each held Worm, all placed free in one
                // Strike; Worms already in a Strike Square also gain +1 there.
                val held = context.self.board.worms
                val newValue = context.self.board.wormValue + 1
                val placed = open.associate { (row, side) -> row to side.critters.count { it == Critter.WORM }.toDouble() }
                val best = open.mapNotNull { (row, _) ->
                    val changes = placed.toMutableMap()
                    changes[row] = (changes[row] ?: 0.0) + newValue + held
                    ownTotal(context, row, changes.filterValues { it != 0.0 }, BattleAnalysisMode.DETERMINISTIC)?.tacticalValue
                }.maxOrNull()
                if (best == null) PriorityScore(ORIGIN).adjusted(NOTHING_TO_GAIN, "No open Strike for the Worms")
                else BattleProjectedActionScore.fromCompleteProjection(best, "Boosted Worms placed free in the best Strike")
            }
            else -> null
        }
    }
}
