package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/** Shared Buy facts. What a purchase is worth is [PurchaseWorth]. */
object PurchasePriority {
    /** Rulebook p. 17: a permanent Growth Pop when the Creature first reaches 5 and again at 8 grafted Plant cards. */
    private val GROWTH_POP_THRESHOLDS = listOf(5, 8)

    /** The Growth Pop threshold (5 or 8 grafted Plant cards) this graft would reach, or null. */
    fun reachedGrowthPop(context: DecisionContext): Int? {
        if (!context.grove.growthPopsEnabled) return null
        val after = context.self.board.creature.size + 1
        return GROWTH_POP_THRESHOLDS.firstOrNull { it == after && it !in context.self.board.earnedGrowthPops }
    }

    fun tags(item: BuyItem): Set<DecisionTag> = when (item) {
        is BuyItem.Die -> emptySet()
        is BuyItem.Plant -> when (item.card.type) {
            PlantType.ROOT -> setOf(DecisionTag.ACQUIRE_ROOT)
            PlantType.VINE -> setOf(DecisionTag.ACQUIRE_VINE)
            PlantType.FLOWER -> setOf(DecisionTag.ACQUIRE_FLOWER)
        }
    }
}
