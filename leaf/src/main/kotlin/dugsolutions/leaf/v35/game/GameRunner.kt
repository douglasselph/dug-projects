package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.game.scoring.unplayedScoringWisps
import dugsolutions.leaf.v35.battle.StrikeScoring
import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.error.lifecycleCheck
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.scoring.FinalScorer
import dugsolutions.leaf.v35.game.scoring.FinalScoringResult

data class GameRunResult(
    val roundsCompleted: Int,
    val finalScoring: FinalScoringResult,
    val gameMode: GameMode = GameMode.FULL,
    val strikeScoringVersion: String = "unversioned"
)

/** Runs one fresh Game to completion through its round coordinator. */
class GameRunner(
    private val roundCoordinator: RoundCoordinator,
    private val finalScorer: FinalScorer = FinalScorer()
) {

    fun run(game: Game): GameRunResult {
        lifecycleCheck(game.status == GameStatus.READY) {
            "Game can only start from READY: ${game.status}"
        }
        // Reject partially implemented official effects before mutating game state.
        CardEffectReadiness.requireExecutableGame(game)
        game.start()

        var roundsCompleted = 0
        while (!game.roundDeck.isEmpty) {
            stateNotNull(roundCoordinator.executeNext(game)) {
                "RoundDeck reported cards remaining but revealed no card"
            }
            roundsCompleted++
        }

        val finalScoring = finalScorer.score(game)

        finalScoring.scores.forEach { score ->
            game.chronicle.record(
                Moment.FinalScore(
                    playerId = score.playerId,
                    existingVp = score.existingVp,
                    plantVp = score.plantVp,
                    unplayedWispVp = score.unplayedWispVp,
                    totalVp = score.totalVp,
                    graftedPlantCount = score.graftedPlantCount,
                    unplayedWispNames = game.unplayedScoringWisps(game.players.single { it.id == score.playerId }).map { it.name }
                )
            )
        }

        game.chronicle.record(
            Moment.FinalWinners(finalScoring.winnerIds)
        )

        game.complete()
        game.chronicle.record(
            Moment.GameCompleted(roundsCompleted)
        )

        return GameRunResult(
            roundsCompleted = roundsCompleted,
            finalScoring = finalScoring,
            gameMode = game.config.gameMode,
            strikeScoringVersion = StrikeScoring.VERSION
        )
    }
}
