package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.WispAcquisitionSourceKind
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.handler.EffectHandler
import dugsolutions.leaf.v35.effect.handler.decisionContextFor
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectPlayerRequest
import dugsolutions.leaf.v35.player.decision.effect.ChooseWispTransferRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectWispChoice

class WispTransferEffect : EffectHandler {
    override fun canExecute(request: GameEffectRequest): Boolean {
        val source = request.source as? GameEffectSource.Wisp ?: return false
        if (!request.game.config.gameMode.wispsEnabled || source.card.effect != request.effect) return false
        return when (request.effect) {
            GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP -> donors(request).isNotEmpty()
            GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR -> true
            else -> false
        }
    }

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        effectCheck(canExecute(request)) { "Unavailable Wisp transfer: ${request.effect}" }
        val actor = request.actor
        val honor = request.effect == GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP
        val eligible = donors(request)
        val selected = if (honor) {
            val ids = eligible.map { it.id }
            val target = actor.decisions.effect.choosePlayer(
                ChooseEffectPlayerRequest(request.effect, ids, request.decisionContextFor(actor))
            )
            decisionCheck(target in ids) { "Honor requires an opponent holding Wisps" }
            eligible.filter { it.id == target }
        } else eligible

        // No donor sees another donor's hand or an earlier transfer in their decision context.
        val transfers = selected.map { donor ->
            val chooser = if (honor) actor else donor
            val cards = donor.wisps.cards.cards
            val choices = cards.mapIndexed { index, card ->
                EffectWispChoice(index, card.name, card.title, card.effect, card.endGameVp)
            }
            val choice = chooser.decisions.effect.chooseWispTransfer(
                ChooseWispTransferRequest(request.effect, donor.id, actor.id, choices, request.decisionContextFor(chooser))
            )
            decisionCheck(choices.getOrNull(choice.index) == choice) { "Invalid private Wisp choice" }
            donor to cards[choice.index]
        }
        val source = (request.source as GameEffectSource.Wisp).card
        for ((donor, card) in transfers) {
            check(donor.wisps.remove(card))
            actor.wisps.add(card)
            request.game.chronicle.record(Moment.WispAcquired(
                actor.id, card.name,
                if (honor) WispAcquisitionSourceKind.STEAL else WispAcquisitionSourceKind.GIFT,
                source.name
            ))
        }
        // SupportActionExecutor disposes of the played copy after resolution.
    }

    private fun donors(request: GameEffectRequest) =
        request.game.players.filter { it !== request.actor && it.wisps.isNotEmpty }
}
