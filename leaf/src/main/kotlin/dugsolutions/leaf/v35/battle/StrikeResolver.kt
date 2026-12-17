package dugsolutions.leaf.v35.battle

import dugsolutions.leaf.v35.battle.domain.BattleGridSnapshot
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.StrikeTotalSnapshot
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.operation.WoundResolution
import dugsolutions.leaf.v35.game.operation.WoundResolver
import dugsolutions.leaf.v35.player.PlayerId

/** Immutable per-player score snapshot for one Strike Row. */
data class StrikePlayerTotal(
    val playerId: PlayerId,
    val diceTotal: Int,
    val critterTotal: Int
) {
    val total: Int
        get() = diceTotal + critterTotal
}

data class StrikeWoundResult(
    val playerId: PlayerId,
    val resolution: WoundResolution
)

/** Result of resolving one open Strike Row. */
data class StrikeResolution(
    val row: StrikeRow,
    val totals: List<StrikePlayerTotal>,
    val winnerIds: List<PlayerId>,
    val wounds: List<StrikeWoundResult>,
    val vpPerWinner: Int,
    val contributionLedger: StrikeContributionLedger
) {
    val woundedPlayerIds: List<PlayerId>
        get() = wounds.map { it.playerId }

    val winningTotal: Int?
        get() = winnerIds.firstOrNull()?.let { winnerId ->
            totals.first { it.playerId == winnerId }.total
        }
}

data class BattleStrikeResolutionResult(
    val strikes: List<StrikeResolution>
) {
    val totalWounds: Int
        get() = strikes.sumOf { it.wounds.size }
}

/**
 * Resolves Battle Step 6 without changing Grid placements.
 *
 * Every player still participating in an open row contributes that square's
 * total. Root & Scoot withdrawals are player-specific and are omitted entirely
 * from that Strike; a globally closed row is still skipped by [resolveAll].
 */
class StrikeResolver(
    private val woundResolver: WoundResolver
) {
    /** Resolve every currently open Strike Row from TOP to BOTTOM. */
    fun resolveAll(
        game: Game,
        battleState: BattleState
    ): BattleStrikeResolutionResult {
        game.chronicle.record(
            Moment.BattleResolvePreview(
                rows = BattleGridSnapshot.rows(battleState)
            )
        )

        return BattleStrikeResolutionResult(
            strikes = StrikeRow.entries
                .filterNot { battleState.grid.isRowClosed(it) || battleState.wasResolved(it) }
                .map { row ->
                    resolveRow(
                        game = game,
                        battleState = battleState,
                        row = row
                    )
                }
        )
    }

    /**
     * Resolve exactly one open Strike Row.
     *
     * Wisp's Last Word uses this public seam to resolve one row immediately
     * before closing it.
     */
    fun resolveRow(
        game: Game,
        battleState: BattleState,
        row: StrikeRow
    ): StrikeResolution {
        stateCheck(
            !battleState.grid.isRowClosed(row),
            context = "StrikeResolver"
        ) {
            "Cannot resolve closed Strike Row $row"
        }

        val rowSnapshot = BattleGridSnapshot.row(battleState, row, game.assetProvenance)
        val totals = rowSnapshot.squares
            .filterNot { it.withdrawn }
            .map { square ->
                StrikePlayerTotal(
                    playerId = square.playerId,
                    diceTotal = square.dice.sumOf { it.value },
                    critterTotal = square.critters.sumOf { it.value }
                )
            }

        val high = totals.maxOfOrNull { it.total }
        val highPlayers =
            if (high == null) {
                emptyList()
            } else {
                totals.filter { it.total == high }
            }
        val everyoneTied =
            totals.size > 1 && highPlayers.size == totals.size

        val winners =
            if (everyoneTied) {
                emptyList()
            } else {
                highPlayers
            }

        val woundCandidates =
            if (winners.isEmpty()) {
                emptyList()
            } else {
                val winningTotal = winners.first().total
                totals.filter { total ->
                    total.playerId !in winners.map { it.playerId } &&
                        winningTotal - total.total >= battleState.player(total.playerId).battleModifiers.woundMargin
                }
            }
        val vpPerWinner = winners.firstOrNull()?.let { StrikeScoring.award(it.total.toDouble()) } ?: 0
        val winnerIds = winners.map { it.playerId }
        val woundedIds = woundCandidates.map { it.playerId }
        val contributionLedger = StrikeContributionAnalyzer.analyze(
            woundMargin = { battleState.player(it).battleModifiers.woundMargin },
            rowSnapshot = rowSnapshot,
            winnerIds = winnerIds,
            woundedPlayerIds = woundedIds,
            vpPerWinner = vpPerWinner
        )
        battleState.beginResolution(row)
        game.assetProvenance.observeStrike(contributionLedger)
        var wounds = emptyList<StrikeWoundResult>()

        game.chronicle.scoped(
            Moment.StrikeResolved(
                row = row,
                totals = totals.map { total ->
                    StrikeTotalSnapshot(
                        playerId = total.playerId,
                        diceTotal = total.diceTotal,
                        critterTotal = total.critterTotal,
                        total = total.total
                    )
                },
                rowSnapshot = rowSnapshot,
                winnerIds = winnerIds,
                woundedPlayerIds = woundedIds,
                vpPerWinner = vpPerWinner,
                contributionLedger = contributionLedger
            )
        ) {
            wounds = woundCandidates.map { wounded ->
                val player = battleState.player(wounded.playerId)
                StrikeWoundResult(
                    playerId = wounded.playerId,
                    resolution = woundResolver.resolve(player)
                )
            }

            // A lone participant can win with a total of 0 (the others withdrew; an empty square stays in):
            // ceil(0 / 5) is 0 VP, so there is nothing to award.
            if (vpPerWinner > 0) {
                winners.forEach { winner ->
                    battleState.player(winner.playerId).addVp(vpPerWinner)
                }
            }
        }

        return StrikeResolution(
            row = row,
            totals = totals,
            winnerIds = winnerIds,
            wounds = wounds,
            vpPerWinner = vpPerWinner,
            contributionLedger = contributionLedger
        )
    }
}
