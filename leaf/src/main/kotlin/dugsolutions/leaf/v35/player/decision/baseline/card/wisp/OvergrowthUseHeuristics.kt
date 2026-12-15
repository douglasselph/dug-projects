package dugsolutions.leaf.v35.player.decision.baseline.card.wisp

import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.game.operation.UpgradeResolver
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType

/**
 * Small shared facts used only to decide whether Human Baseline is willing to
 * spend Overgrowth now. The actual effect-target strategy remains authoritative
 * for which die is selected after the Wisp is committed.
 */
object OvergrowthUseHeuristics {

    /**
     * Starting size of the legal target that reaches the largest
     * available result. Ties prefer the larger starting die, matching the human
     * intent to save Overgrowth for the strongest persistent upgrade.
     */
    fun preferredTargetSides(context: DecisionContext): Int? {
        val candidateSides =
            if (context.phase == RoundCardType.BATTLE) {
                context.battle?.rows.orEmpty()
                    .asSequence()
                    .filterNot { it.closed }
                    .mapNotNull { it.forPlayer(context.self.id) }
                    .flatMap { it.dice.asSequence() }
                    .map { it.sides }
                    .toList()
            } else {
                context.self.board.hand.map { it.sides }
            }

        return candidateSides
            .distinct()
            .mapNotNull { sides ->
                overgrowthResult(context, sides)?.let { result ->
                    TargetResult(startingSides = sides, resultingSides = result)
                }
            }
            .maxWithOrNull(
                compareBy<TargetResult> { it.resultingSides }
                    .thenBy { it.startingSides }
            )
            ?.startingSides
    }

    private fun overgrowthResult(
        context: DecisionContext,
        startingSides: Int
    ): Int? {
        val from = DieSides.entries.firstOrNull { it.value == startingSides } ?: return null
        return UpgradeResolver.overgrowthSize(from) { (context.grove.graftBed[it] ?: 0) > 0 }?.value
    }

    private data class TargetResult(
        val startingSides: Int,
        val resultingSides: Int
    )
}
