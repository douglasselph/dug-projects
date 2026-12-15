package dugsolutions.leaf.v35.battle

import dugsolutions.leaf.v35.battle.domain.BattleDiePlacement
import dugsolutions.leaf.v35.battle.domain.BattleGridRowSnapshot
import dugsolutions.leaf.v35.battle.domain.BattleGridSnapshot
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.research.provenance.AssetProvenance
import dugsolutions.leaf.v35.battle.domain.BattleGrid
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.random.Randomizer

/**
 * Mutable state that exists for one Battle Round.
 *
 * The ordered Players are the round's left-to-right Grid/Battle order. Player
 * and dice ownership remain in the normal Game/Player graph; [grid] adds only
 * Battle-specific location and committed-Critter state.
 */
class BattleState(
    playersInBattleOrder: List<Player>
) {
    val playersInBattleOrder: List<Player> =
        playersInBattleOrder.toList()

    init {
        require(this.playersInBattleOrder.size in 2..4) {
            "BattleState requires 2 to 4 players: ${this.playersInBattleOrder.size}"
        }
        require(
            this.playersInBattleOrder.map { it.id }.distinct().size ==
                this.playersInBattleOrder.size
        ) {
            "BattleState player IDs must be unique: ${this.playersInBattleOrder.map { it.id }}"
        }
    }

    val playerIdsInBattleOrder: List<PlayerId>
        get() = playersInBattleOrder.map { it.id }

    private val mutableDonePlayerIds = linkedSetOf<PlayerId>()

    /**
     * Players whose Final Main Action has completely resolved this Battle.
     *
     * Done is player-level Battle action state, not withdrawal. Done players
     * still participate in Strike resolution and remain legal effect targets
     * whenever the underlying effect permits them. The defensive copy keeps
     * strategies/observers from mutating authoritative Battle state.
     */
    val donePlayerIds: Set<PlayerId>
        get() = mutableDonePlayerIds.toSet()

    /** True after [playerId]'s Final Main Action has completely resolved. */
    fun isDone(playerId: PlayerId): Boolean =
        playerId in mutableDonePlayerIds

    /**
     * Marks a participating player Done after their Final Main fully resolves.
     *
     * Done is monotonic within one [BattleState]. Duplicate completion or a
     * non-participant indicates an engine lifecycle bug and is rejected.
     */
    fun markDone(playerId: PlayerId) {
        stateCheck(playerId in playerIdsInBattleOrder, context = "BattleState") {
            "Cannot mark non-participating player ${playerId.value} Done"
        }
        stateCheck(mutableDonePlayerIds.add(playerId), context = "BattleState") {
            "Player ${playerId.value} is already Done"
        }
    }

    val grid: BattleGrid =
        BattleGrid(playerIdsInBattleOrder)

    private val frozenResolvedRows = mutableMapOf<StrikeRow, BattleGridRowSnapshot>()
    // A legacy whole-grid resolution leaves rows open until cleanup.
    private val resolvedRows = mutableSetOf<StrikeRow>()
    internal fun wasResolved(row: StrikeRow): Boolean = row in resolvedRows

    internal fun beginResolution(row: StrikeRow) {
        stateCheck(resolvedRows.add(row), context = "BattleState") {
            "Strike already resolved: $row"
        }
    }

    private val completedStrikes = mutableMapOf<StrikeRow, FinishedStrike>()
    /** Mode of the actual running scheduler, independent of research config fallback. */
    var isThreeEngagements: Boolean = false
        private set

    fun activateThreeEngagements() {
        stateCheck(grid.playerIdsInGridOrder.isNotEmpty() && completedStrikes.isEmpty(),
            context = "BattleState") { "Cannot switch Battle scheduling after a Strike finishes" }
        isThreeEngagements = true
    }

    fun finishedStrike(row: StrikeRow): FinishedStrike? = completedStrikes[row]

    fun recordFinishedStrike(row: StrikeRow, finished: FinishedStrike) {
        stateCheck(grid.isRowClosed(row) && frozenResolvedRows.containsKey(row) &&
            !completedStrikes.containsKey(row), context = "BattleState") {
            "Cannot record duplicate or unlocked finished Strike: $row"
        }
        completedStrikes[row] = finished
    }

    /** The immutable decision/reporting total of a previously settled Strike. */
    fun frozenResolvedRow(row: StrikeRow): BattleGridRowSnapshot? = frozenResolvedRows[row]

    /** v38: capture effective Critter/die values before Doom and row cleanup. */
    fun lockResolvedRow(row: StrikeRow, provenance: AssetProvenance? = null) {
        stateCheck(!grid.isRowClosed(row) && !frozenResolvedRows.containsKey(row), context = "BattleState") {
            "Strike is already locked: $row"
        }
        frozenResolvedRows[row] = BattleGridSnapshot.row(this, row, provenance)
        grid.closeRow(row)
    }

    fun player(playerId: PlayerId): Player =
        stateNotNull(
            playersInBattleOrder.firstOrNull { it.id == playerId },
            context = "BattleState"
        ) {
            "Player ${playerId.value} is not participating in this Battle Round"
        }

    /**
     * Performs only the initial dice-location portion of Rank and Place.
     * Gnomes/UI are intentionally absent from the simulator state.
     */
    fun placeInitialHands(): List<BattleDiePlacement> =
        playersInBattleOrder.flatMap { player ->
            grid.placeInitialHand(player)
        }

    companion object {
        /** Rank the supplied Game players and create fresh per-round Battle state. */
        fun create(
            players: List<Player>,
            randomizer: Randomizer
        ): BattleState =
            BattleState(
                BattleOrder.determine(
                    players = players,
                    randomizer = randomizer
                )
            )
    }
}
