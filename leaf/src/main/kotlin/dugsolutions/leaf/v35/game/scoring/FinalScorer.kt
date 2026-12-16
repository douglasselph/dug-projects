package dugsolutions.leaf.v35.game.scoring

import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.wisp.domain.WispCard
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId

/** Final VP breakdown for one player. */
data class PlayerFinalScore(
    val playerId: PlayerId,
    /** VP already earned during play and represented by VP tokens/state. */
    val existingVp: Int,
    val plantVp: Int,
    val unplayedWispVp: Int,
    val totalVp: Int,
    /** Used only as the first tiebreaker after total VP. */
    val graftedPlantCount: Int
)

/**
 * Complete end-game scoring result.
 *
 * [winnerIds] contains one player when the Plant-count tiebreaker resolves the
 * tie, or multiple players when the title remains shared after that tiebreaker.
 */
data class FinalScoringResult(
    val scores: List<PlayerFinalScore>,
    val winnerIds: List<PlayerId>
)

/** Only physical cards still held in Full contribute printed Wisp VP. */
fun Game.unplayedScoringWisps(player: Player): List<WispCard> =
    if (config.gameMode.wispsEnabled) player.wisps.filter {
        it.effect != GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE
    } else emptyList()

/** Value of one surviving copy, including the configured research scoring rule. */
fun Game.finalPlantVp(player: Player, card: PlantCard): Int =
    when (val rule = config.plantValues.scoringRuleFor(card)) {
        is PlantScoringRule.Fixed -> rule.points
        PlantScoringRule.PerGraftedVine -> player.creature.vines.size
        PlantScoringRule.PerGraftedFlower -> player.creature.flowers.size
        PlantScoringRule.PerButterfly -> if (config.gameMode.butterfliesEnabled) player.butterflies.size else 0
        PlantScoringRule.PerOwnedD4 ->
            (player.dice.supply + player.dice.hand + player.dice.discard).count { it.sides == 4 } +
                player.tokens.mulchTokens.count { it.sides?.value == 4 } +
                player.tokens.pendingMulchTokens.count { it.sides?.value == 4 }
    }

/** Final scoring and shared victory, v39-01 p. 16. */
class FinalScorer {

    fun score(game: Game): FinalScoringResult {
        val scores = game.players.map { player -> scorePlayer(game, player) }
        if (scores.isEmpty()) {
            return FinalScoringResult(
                scores = emptyList(),
                winnerIds = emptyList()
            )
        }

        val highestVp = scores.maxOf { it.totalVp }
        val vpLeaders = scores.filter { it.totalVp == highestVp }
        val highestPlantCount = vpLeaders.maxOf { it.graftedPlantCount }
        val winners = vpLeaders
            .filter { it.graftedPlantCount == highestPlantCount }
            .map { it.playerId }

        return FinalScoringResult(
            scores = scores,
            winnerIds = winners
        )
    }


    private fun scorePlayer(game: Game, player: Player): PlayerFinalScore {
        val plantVp = player.creature.cards.sumOf { game.finalPlantVp(player, it.card) }
        val wispVp = game.unplayedScoringWisps(player).sumOf { it.endGameVp }
        val total = player.vp + plantVp + wispVp

        return PlayerFinalScore(
            playerId = player.id,
            existingVp = player.vp,
            plantVp = plantVp,
            unplayedWispVp = wispVp,
            totalVp = total,
            graftedPlantCount = player.creature.size
        )
    }
}
