package dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Gaining a Water token (designer-agreed 17 Dec 2026): worth what a kept Water is worth, `water` pips, however
 * many are held. It beats even a D12 Draw.
 */
object WaterPriority {
    val tags: Set<DecisionTag> = setOf(DecisionTag.ACQUIRE_WATER)

    fun score(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): PriorityScore =
        PriorityScore(PipScale.ORIGIN).adjusted(weights.points("water"), "Gain a Water, worth a kept Water")
}
