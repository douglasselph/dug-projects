package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * R-08: Root & Scoot in Battle. A withdrawn player neither wins nor takes a Wound in
 * that Strike, so a human withdraws only from a Strike they are hopelessly losing (a
 * Wound now and behind by the policy's hopeless deficit), choosing the one where
 * withdrawing helps most.
 * Row choice and activation share [BattleDeterministicStrikeRowTargetAnalyzer].
 */
class BattleWithdrawalActivationPriority(
    private val rowAssessor: BattleRowAssessor = BattleRowAssessor(),
    private val analyzer: BattleDeterministicStrikeRowTargetAnalyzer = BattleDeterministicStrikeRowTargetAnalyzer()
) {
    companion object {
        val EFFECTS = setOf(GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW)
        private const val NOT_HOPELESS = -100
    }

    /** Hopelessly lost Strikes this player still takes part in. */
    fun hopelessRows(context: DecisionContext): List<StrikeRow> =
        StrikeRow.entries.filter { row ->
            val assessment = rowAssessor(context, row)
            assessment.available && assessment.woundRisk && assessment.potentiallyHopeless
        }

    /** The least harmful withdrawal when one must be made; null when no Strike is left to leave. */
    fun forcedValue(context: DecisionContext, effect: GameEffect): Double? =
        StrikeRow.entries.mapNotNull { analyzer(context, effect, it)?.tacticalValue }.maxOrNull()

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (effect !in EFFECTS || context.battle == null) return null
        val best = hopelessRows(context).mapNotNull { analyzer(context, effect, it)?.tacticalValue }.maxOrNull()
            ?: return PriorityScore(NOT_HOPELESS).adjusted(0, "No hopelessly lost Strike to withdraw from")
        return BattleProjectedActionScore.fromCompleteProjection(best, "Withdraw from a hopelessly lost Strike")
    }
}
