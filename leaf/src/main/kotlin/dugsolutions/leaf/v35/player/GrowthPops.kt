package dugsolutions.leaf.v35.player

import dugsolutions.leaf.v35.player.creature.CreatureCardId

/** Permanent awards. Placement survives even the removal of the physical card until cleanup. */
class GrowthPops {
    private val awards = linkedSetOf<Int>()
    private val placements = mutableMapOf<Int, CreatureCardId>()

    val earned: List<Int> get() = awards.toList()
    val available: List<Int> get() = awards.filterNot(placements::containsKey)
    val usedOn: Map<Int, CreatureCardId> get() = placements.toMap()

    internal fun observe(before: Int, after: Int, onEarn: (Int) -> Unit) {
        for (threshold in listOf(5, 8)) {
            if (before < threshold && after >= threshold && awards.add(threshold)) onEarn(threshold)
        }
    }

    internal fun reserve(milestone: Int, target: CreatureCardId) {
        require(milestone in available) { "Growth Pop $milestone unavailable" }
        placements[milestone] = target
    }

    internal fun cancel(milestone: Int) {
        placements.remove(milestone)
    }

    internal fun resetRound() = placements.clear()
}
