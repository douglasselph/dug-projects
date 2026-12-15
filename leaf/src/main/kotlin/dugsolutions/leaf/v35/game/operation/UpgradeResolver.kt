package dugsolutions.leaf.v35.game.operation

import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.UpgradeDestination
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.random.die.DieSides

data class UpgradeResolution(
    val from: DieSides,
    val to: DieSides,
    val replacement: Die
)

/**
 * Shared Upgrade rules.
 *
 * This resolver owns the size ladder, Graft Bed availability, replacement of
 * the old die, D4 return, and the destination of the new die. Card handlers
 * remain responsible for interpreting special instructions such as "skip
 * missing sizes" or "use the gained die now" and for rolling that die when
 * appropriate.
 */
class UpgradeResolver {

    companion object {
        /** v39 Overgrowth counts stocked sizes, stopping early if only one remains. */
        fun overgrowthSize(from: DieSides, stocked: (DieSides) -> Boolean): DieSides? =
            ladder.asSequence().filter { it.value > from.value && stocked(it) }.take(2).lastOrNull()

        /** Awakening skips shortages only after determining the printed destination. */
        fun awakeningSize(from: DieSides, face: Int, stocked: (DieSides) -> Boolean): DieSides? =
            ladder.drop(ladder.indexOf(from) + if (face == 3) 2 else 1).firstOrNull(stocked)

        private val ladder = DieSides.entries.sortedBy { it.value }
    }

    private enum class Destination {
        HAND,
        DISCARD
    }

    fun nextNormalStep(sides: DieSides): DieSides? =
        when (sides) {
            DieSides.D4 -> DieSides.D6
            DieSides.D6 -> DieSides.D8
            DieSides.D8 -> DieSides.D10
            DieSides.D10 -> DieSides.D12
            DieSides.D12 -> DieSides.D20
            DieSides.D20 -> null
        }

    fun largerSizes(sides: DieSides): List<DieSides> {
        val index = ladder.indexOf(sides)
        return if (index < 0 || index == ladder.lastIndex) {
            emptyList()
        } else {
            ladder.drop(index + 1)
        }
    }

    /** Exact size N positions higher in the fixed ladder, ignoring stock only for the intermediate sizes. */
    fun normalStep(sides: DieSides, steps: Int): DieSides? {
        require(steps >= 1) { "Normal Upgrade step must be >= 1: $steps" }
        return largerSizes(sides).getOrNull(steps - 1)
    }

    fun canUpgradeNormalSteps(game: Game, die: Die, steps: Int): Boolean =
        normalStep(DieSides.from(die.sides), steps)?.let(game.grove.graftBed::has) == true

    /** Larger sizes that are currently available in the shared Graft Bed. */
    fun availableLargerSizes(
        game: Game,
        sides: DieSides
    ): List<DieSides> =
        largerSizes(sides).filter { game.grove.graftBed.has(it) }

    /**
     * Returns the Nth currently available larger size, where step 1 is the
     * first available larger size. Missing sizes are skipped.
     */
    fun availableStep(
        game: Game,
        sides: DieSides,
        step: Int
    ): DieSides? {
        require(step >= 1) { "Available Upgrade step must be >= 1: $step" }
        return availableLargerSizes(game, sides).getOrNull(step - 1)
    }

    fun canUpgradeNormalStep(
        game: Game,
        die: Die
    ): Boolean {
        val from = DieSides.from(die.sides)
        val to = nextNormalStep(from) ?: return false
        return game.grove.graftBed.has(to)
    }

    fun canUpgradeAvailableSteps(
        game: Game,
        die: Die,
        steps: Int
    ): Boolean =
        availableStep(
            game = game,
            sides = DieSides.from(die.sides),
            step = steps
        ) != null

    fun upgradeFromHandToDiscard(
        game: Game,
        player: Player,
        die: Die
    ): UpgradeResolution {
        val from = DieSides.from(die.sides)
        val to = stateNotNull(nextNormalStep(from)) {
            "D20 cannot be upgraded by a normal one-step Upgrade"
        }
        return replaceDie(
            game = game,
            player = player,
            die = die,
            to = to,
            destination = Destination.DISCARD
        )
    }

    /**
     * Replaces a Hand die with a specific larger available size and leaves the
     * new die in Hand. The caller may then roll/use it according to the effect.
     */
    fun upgradeFromHandToHand(
        game: Game,
        player: Player,
        die: Die,
        to: DieSides
    ): UpgradeResolution =
        replaceDie(
            game = game,
            player = player,
            die = die,
            to = to,
            destination = Destination.HAND
        )

    fun upgradeInDiscard(game: Game, player: Player, die: Die): UpgradeResolution {
        val to = stateNotNull(nextNormalStep(DieSides.from(die.sides))) { "No next die size" }
        return replaceDie(game, player, die, to, Destination.DISCARD, fromDiscard = true)
    }

    private fun replaceDie(
        game: Game,
        player: Player,
        die: Die,
        to: DieSides,
        destination: Destination,
        fromDiscard: Boolean = false
    ): UpgradeResolution {
        val source = if (fromDiscard) player.dice.discard else player.dice.hand
        val current = source.firstOrNull { it === die }
        stateCheck(current != null) {
            "Upgrade die is not in the selected zone: $die"
        }

        val from = DieSides.from(current.sides)
        val fromValue = current.value
        stateCheck(to in largerSizes(from)) {
            "Upgrade target must be larger than source: from=$from to=$to"
        }
        stateCheck(game.grove.graftBed.has(to)) {
            "Upgrade size is unavailable in Graft Bed: $to"
        }

        /* Validate every expected failure before mutating any game state. */
        stateCheck(game.grove.graftBed.take(to)) {
            "Validated Upgrade die became unavailable in Graft Bed: $to"
        }
        val removed = if (fromDiscard) player.dice.removeFromDiscard(current) else player.dice.removeExactFromHand(current)
        stateCheck(removed != null) {
            "Validated Upgrade die could not be removed: $current"
        }

        if (from == DieSides.D4) {
            game.grove.graftBed.returnD4()
        }

        val replacement = game.dieFactory(to)
        if (game.config.eventBasedDieRolls || player.dice.onUpgrade != null) {
            player.dice.inheritStableDieId(current, replacement)
        }
        when (destination) {
            Destination.HAND -> player.dice.addToHand(replacement)
            Destination.DISCARD -> player.dice.addToDiscard(replacement)
        }

        game.chronicle.record(
            Moment.Upgrade(
                playerId = player.id,
                from = from,
                to = to,
                destination = when (destination) {
                    Destination.HAND -> UpgradeDestination.HAND
                    Destination.DISCARD -> UpgradeDestination.DISCARD
                },
                fromValue = fromValue
            )
        )

        return UpgradeResolution(
            from = from,
            to = to,
            replacement = replacement
        )
    }
}
