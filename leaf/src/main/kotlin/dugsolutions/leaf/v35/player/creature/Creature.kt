package dugsolutions.leaf.v35.player.creature

import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantType

/**
 * Owns the topology and facing state of one player's Plant Creature.
 *
 * Geometry is modeled logically rather than visually:
 *
 * - Plant Core is fixed at (0, 0).
 * - Player Dice Supply is fixed at (0, -1).
 * - Roots grow horizontally from the Supply or another Root.
 * - Vines grow left/right from the Core, then left/right/above another Vine.
 * - Flowers grow left/right/above a Vine and never act as connectors.
 *
 * Every grafted card belongs to the LEFT or RIGHT side established by the
 * initial Root/Vine branch from the Supply/Core.
 */
class Creature {
    companion object {
        val PLANT_CORE_POSITION = CreaturePosition(0, 0)
        val DICE_SUPPLY_POSITION = CreaturePosition(0, -1)
    }

    /** One event per committed structural change, independent of research hooks. */
    data class Change(
        val before: Int,
        val after: Int,
        val removed: CreatureCard?,
        val added: CreatureCard?
    )

    internal var onSizeChange: ((Change) -> Unit)? = null

    private fun report(change: Change) {
        onSizeChange?.invoke(change)
        onChange?.invoke(change)
    }

    var onChange: ((Change) -> Unit)? = null
    var onGraft: ((CreatureCard) -> Unit)? = null
    var onSnip: ((CreatureCard) -> Unit)? = null
    var onReplacement: ((CreatureCard, CreatureCard) -> Unit)? = null

    private val cardsById = linkedMapOf<CreatureCardId, CreatureCard>()
    private var nextCardId = 1

    val cards: List<CreatureCard>
        get() = cardsById.values.toList()

    val leftCards: List<CreatureCard>
        get() = cards.filter { it.side == CreatureSide.LEFT }

    val rightCards: List<CreatureCard>
        get() = cards.filter { it.side == CreatureSide.RIGHT }

    val roots: List<CreatureCard>
        get() = cards.filter { it.card.type == PlantType.ROOT }

    val vines: List<CreatureCard>
        get() = cards.filter { it.card.type == PlantType.VINE }

    val flowers: List<CreatureCard>
        get() = cards.filter { it.card.type == PlantType.FLOWER }

    val size: Int
        get() = cardsById.size

    val isEmpty: Boolean
        get() = cardsById.isEmpty()

    val allFaceDown: Boolean
        get() = cards.isNotEmpty() && cards.all { it.isFaceDown }

    fun get(id: CreatureCardId): CreatureCard? =
        cardsById[id]

    /**
     * Returns every currently legal physical position for [card].
     *
     * The returned list is suitable for a decision strategy: choose one of
     * these placements, then pass it to [graft].
     */
    fun legalPlacements(card: PlantCard): List<GraftPlacement> =
        when (card.type) {
            PlantType.ROOT -> legalRootPlacements()
            PlantType.VINE -> legalVinePlacements()
            PlantType.FLOWER -> legalFlowerPlacements()
        }

    fun canGraft(
        card: PlantCard,
        placement: GraftPlacement
    ): Boolean =
        placement in legalPlacements(card)

    /**
     * Grafts a newly gained Plant card face down.
     */
    fun graft(
        card: PlantCard,
        placement: GraftPlacement
    ): CreatureCard {
        require(canGraft(card, placement)) {
            "Illegal ${card.type} placement at ${placement.position} on ${placement.side} side"
        }

        val grafted = CreatureCard(
            id = CreatureCardId(nextCardId++),
            card = card,
            side = placement.side,
            position = placement.position,
            facing = CreatureCard.Facing.FACE_DOWN
        )

        cardsById[grafted.id] = grafted
        report(Change(size - 1, size, null, grafted))
        onGraft?.invoke(grafted)
        return grafted
    }

    fun faceUp(id: CreatureCardId): Boolean =
        replace(id) { it.faceUp() }

    fun faceDown(id: CreatureCardId): Boolean =
        replace(id) { it.faceDown() }

    fun flip(id: CreatureCardId): Boolean =
        replace(id) { it.flip() }

    fun faceUpAll() {
        cardsById.keys.toList().forEach { id ->
            replace(id) { it.faceUp() }
        }
    }

    /**
     * Cards that satisfy the rulebook definition of an outer card:
     * removing one of them leaves every remaining Plant card connected.
     */
    val snippableCards: List<CreatureCard>
        get() = cards.filter { canSnip(it.id) }

    fun canSnip(id: CreatureCardId): Boolean {
        if (id !in cardsById) return false
        return structureIsConnected(excluding = id)
    }

    /**
     * Removes an outer card. Returns null if the card does not exist or if its
     * removal would disconnect another Plant card.
     */
    fun snip(id: CreatureCardId): CreatureCard? {
        if (!canSnip(id)) return null
        val removed = cardsById.remove(id)
        if (removed != null) {
            report(Change(size + 1, size, removed, null))
            onSnip?.invoke(removed)
        }
        return removed
    }

    /** Geometry only. The acquiring effect owns cost, stock and facing. */
    fun canReplace(id: CreatureCardId, card: PlantCard): Boolean {
        val old = get(id) ?: return false
        val others = cards.filterNot { it.id == id }
        val attached = when (card.type) {
            PlantType.ROOT -> old.card.type == PlantType.ROOT
            PlantType.VINE, PlantType.FLOWER ->
                (card.type == PlantType.VINE && old.position.y == 0 && kotlin.math.abs(old.position.x) == 1) ||
                    others.any { it.card.type == PlantType.VINE && it.position.supports(old.position) }
        }
        return attached && connected(others + old.copy(card = card))
    }

    fun replaceGraft(id: CreatureCardId, card: PlantCard, facing: CreatureCard.Facing): CreatureCard? {
        if (!canReplace(id, card)) return null
        val old = cardsById.getValue(id)
        val replacement = old.copy(id = CreatureCardId(nextCardId++), card = card, facing = facing)
        cardsById.remove(id)
        cardsById[replacement.id] = replacement
        report(Change(size, size, old, replacement))
        onReplacement?.invoke(old, replacement)
        return replacement
    }

    fun clear() {
        cardsById.clear()
        nextCardId = 1
    }

    private fun legalRootPlacements(): List<GraftPlacement> {
        val result = mutableListOf<GraftPlacement>()

        addCandidate(
            result,
            CreatureSide.LEFT,
            DICE_SUPPLY_POSITION.move(GraftDirection.LEFT)
        )
        addCandidate(
            result,
            CreatureSide.RIGHT,
            DICE_SUPPLY_POSITION.move(GraftDirection.RIGHT)
        )

        roots.forEach { root ->
            addCandidate(
                result,
                root.side,
                root.position.move(GraftDirection.LEFT)
            )
            addCandidate(
                result,
                root.side,
                root.position.move(GraftDirection.RIGHT)
            )
        }

        return result.distinct()
    }

    private fun legalVinePlacements(): List<GraftPlacement> {
        val result = mutableListOf<GraftPlacement>()

        addCandidate(
            result,
            CreatureSide.LEFT,
            PLANT_CORE_POSITION.move(GraftDirection.LEFT)
        )
        addCandidate(
            result,
            CreatureSide.RIGHT,
            PLANT_CORE_POSITION.move(GraftDirection.RIGHT)
        )

        vines.forEach { vine ->
            GraftDirection.entries.forEach { direction ->
                addCandidate(
                    result,
                    vine.side,
                    vine.position.move(direction)
                )
            }
        }

        return result.distinct()
    }

    private fun legalFlowerPlacements(): List<GraftPlacement> {
        val result = mutableListOf<GraftPlacement>()

        vines.forEach { vine ->
            GraftDirection.entries.forEach { direction ->
                addCandidate(
                    result,
                    vine.side,
                    vine.position.move(direction)
                )
            }
        }

        return result.distinct()
    }

    private fun addCandidate(
        result: MutableList<GraftPlacement>,
        side: CreatureSide,
        position: CreaturePosition
    ) {
        if (!isOccupied(position)) {
            result += GraftPlacement(
                side = side,
                position = position
            )
        }
    }

    private fun isOccupied(position: CreaturePosition): Boolean =
        position == PLANT_CORE_POSITION ||
            position == DICE_SUPPLY_POSITION ||
            cards.any { it.position == position }

    private fun replace(
        id: CreatureCardId,
        replacement: (CreatureCard) -> CreatureCard
    ): Boolean {
        val current = cardsById[id] ?: return false
        cardsById[id] = replacement(current)
        return true
    }

    /**
     * Checks whether all cards that would remain after [excluding] are still
     * connected according to Creature geometry.
     *
     * Roots connect only through Roots to the Player Dice Supply.
     * Vines connect only through Vines to the Plant Core.
     * Flowers are endpoints: they must touch at least one remaining Vine, but
     * they never provide connectivity for another card.
     */
    private fun structureIsConnected(
        excluding: CreatureCardId
    ): Boolean {
        val remaining = cards.filterNot { it.id == excluding }

        return connected(remaining)
    }

    // Side records growth history. Branches can meet above the Core.
    private fun connected(remaining: List<CreatureCard>): Boolean {
        val roots = remaining.filter { it.card.type == PlantType.ROOT }
        val vines = remaining.filter { it.card.type == PlantType.VINE }
        return reachable(roots, DICE_SUPPLY_POSITION, horizontalOnly = true) &&
            reachable(vines, PLANT_CORE_POSITION, horizontalOnly = false) &&
            remaining.filter { it.card.type == PlantType.FLOWER }.all { flower ->
                vines.any { it.position.supports(flower.position) }
            }
    }

    private fun CreaturePosition.supports(target: CreaturePosition): Boolean =
        GraftDirection.entries.any { move(it) == target }

    private fun reachable(
        cards: List<CreatureCard>,
        anchor: CreaturePosition,
        horizontalOnly: Boolean
    ): Boolean {
        val remaining = cards.map { it.position }.toMutableSet()
        val queue = ArrayDeque<CreaturePosition>()
        queue.add(anchor)
        while (queue.isNotEmpty()) {
            val position = queue.removeFirst()
            val neighbors = remaining.filter { next ->
                val dx = kotlin.math.abs(position.x - next.x)
                val dy = kotlin.math.abs(position.y - next.y)
                dx + dy == 1 && (!horizontalOnly || dy == 0) &&
                    (position != anchor || dy == 0)
            }
            for (next in neighbors) {
                remaining.remove(next)
                queue.addLast(next)
            }
        }
        return remaining.isEmpty()
    }
}
