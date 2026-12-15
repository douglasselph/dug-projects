package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.handler.EffectHandler
import dugsolutions.leaf.v35.effect.handler.decisionContextFor
import dugsolutions.leaf.v35.effect.handler.handChoices
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectDiceRequest
import dugsolutions.leaf.v35.random.die.Die

/** A single deck event. Each player chooses against the same pre-reroll state. */
class LastDrawWispquakeEffect : EffectHandler {
    override fun canExecute(request: GameEffectRequest): Boolean =
        request.effect == GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE &&
            (request.source as? GameEffectSource.Wisp)?.card?.effect == request.effect &&
            request.game.grove.wispDeck.canResolveQuake(request.actor.id)

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        require(canExecute(request))
        val game = request.game
        game.grove.wispDeck.beginQuake(request.actor.id)
        val grid = request.battleState?.grid
        val rerolls = game.players.flatMap { player ->
            val choices = handChoices(player) { die ->
                val row = grid?.locationOf(die)?.row
                row == null || !grid.isRowClosed(row)
            }
            if (choices.isEmpty()) return@flatMap emptyList<Pair<Player, Die>>()
            val limit = minOf(choices.size, if (player === request.actor) 2 else 1)
            val keep = player.decisions.effect.chooseDice(ChooseEffectDiceRequest(
                effect = request.effect,
                legalChoices = choices,
                minChoices = 0,
                maxChoices = limit,
                context = request.decisionContextFor(player)
            )).selected
            decisionCheck(keep.size <= limit && keep.all { it in choices } &&
                keep.distinctBy { it.index }.size == keep.size) { "Illegal Wispquake keep selection" }
            choices.filterNot { it in keep }.map { player to player.dice.hand[it.index] }
        }

        // The deck has already been exhausted. A 2 produces WISP_UNAVAILABLE.
        val rolls = RollResolver(
            grove = game.grove,
            chronicle = game.chronicle,
            mechanicalIntervention = game.mechanicalIntervention,
            eventRolls = game.eventRollRandomness,
            currentRoundNumber = { game.roundNumber },
            decisionContext = { request.decisionContextFor(it) }
        )
        for ((player, die) in rerolls) rolls.roll(player, die)
    }
}
