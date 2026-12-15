package dugsolutions.leaf.v35.battle

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.DoomDieSnapshot
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.operation.TrashResolver
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.random.die.DieSides

/** Immutable snapshot of one die Trashed by Doom. */
data class DoomedDie(
    val playerId: PlayerId,
    val row: StrikeRow,
    val sides: DieSides,
    val value: Int,
    val returnedToGraftBed: Boolean
)

data class DoomResult(
    val dice: List<DoomedDie>
) {
    val count: Int
        get() = dice.size

    val valuesTrashed: List<Int>
        get() = dice.map { it.value }.distinct()
}

/**
 * Executes Doom under either Battle structure.
 *
 * The legacy whole-Battle [execute] Trashes every die showing the lowest value. If that removed fewer than
 * two dice total, it continues with the next-lowest value, always taking the
 * complete value group. When fewer than two dice exist, it Trashes everything
 * available and stops.
 *
 * The same physical Trash rule applies to both paths: Doomed D4s return to the Graft
 * Bed; larger Doomed dice leave the game.
 */
class DoomResolver(
    private val trashResolver: TrashResolver = TrashResolver()
) {
    companion object {
        private const val MINIMUM_DOOMED_DICE = 2
    }

    /** v38: Doom only this resolved Strike, trashing exactly its minimum-value group. */
    fun executeRow(game: Game, battleState: BattleState, row: StrikeRow): DoomResult {
        stateCheck(battleState.grid.isRowClosed(row), context = "DoomResolver") {
            "Doom requires a resolved Strike: $row"
        }
        val placements = battleState.grid.diePlacements.filter { it.row == row }
        val lowest = placements.minOfOrNull { it.die.value }
            ?: return DoomResult(emptyList())
        return battleState.grid.withResolvedRowRemoval(row) {
            // Select the global minimum before sparing protected owners. Never retarget.
            trashPlacements(game, battleState, placements.filter {
                it.die.value == lowest && !battleState.player(it.playerId).battleModifiers.endure
            })
        }
    }

    /** Legacy whole-Battle Doom; intentionally unchanged for old experiment replay. */
    fun execute(
        game: Game,
        battleState: BattleState
    ): DoomResult {
        val byValue =
            battleState.grid.diePlacements
                .groupBy { it.die.value }
                .toSortedMap()

        if (byValue.isEmpty()) {
            return DoomResult(emptyList())
        }

        val doomedPlacements = mutableListOf<dugsolutions.leaf.v35.battle.domain.BattleDiePlacement>()

        for ((_, placements) in byValue) {
            doomedPlacements += placements
            if (doomedPlacements.size >= MINIMUM_DOOMED_DICE) {
                break
            }
        }

        return trashPlacements(game, battleState, doomedPlacements)
    }

    private fun trashPlacements(
        game: Game,
        battleState: BattleState,
        doomedPlacements: List<dugsolutions.leaf.v35.battle.domain.BattleDiePlacement>
    ): DoomResult {
        var results = emptyList<DoomedDie>()
        game.chronicle.scoped(
            parent = {
                Moment.Doom(
                    dice = results.map { die ->
                        DoomDieSnapshot(
                            playerId = die.playerId,
                            row = die.row,
                            sides = die.sides,
                            value = die.value,
                            returnedToGraftBed = die.returnedToGraftBed
                        )
                    }
                )
            }
        ) {
            results = doomedPlacements.map { placement ->
                val player = battleState.player(placement.playerId)
                val value = placement.die.value
                val sides = DieSides.from(placement.die.sides)

                val removed = battleState.grid.removeDie(placement.die)
                stateCheck(
                    removed != null &&
                        removed.playerId == placement.playerId &&
                        removed.row == placement.row,
                    context = "DoomResolver"
                ) {
                    "Doom die lost its expected Grid placement: $placement"
                }

                val trash = trashResolver.trashDieFromHand(
                    game = game,
                    player = player,
                    die = placement.die,
                    reason = "DOOM"
                )

                DoomedDie(
                    playerId = placement.playerId,
                    row = placement.row,
                    sides = sides,
                    value = value,
                    returnedToGraftBed = trash.returnedToGraftBed
                )
            }
        }

        return DoomResult(results)
    }
}
