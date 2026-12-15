package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.effect.ChooseTransplantRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectPlantChoice
import dugsolutions.leaf.v35.player.decision.effect.TransplantChoice

internal class TransplantEffect : EffectHandler {
    companion object {
        private fun choices(request: GameEffectRequest): List<TransplantChoice> {
            val market = request.game.grove.plantMarket
            val creature = request.actor.creature
            return creature.cards.flatMap { graft ->
                val home = market.stackFor(graft.card)
                if (home == null || home.remaining >= home.card.quantity) return@flatMap emptyList<TransplantChoice>()
                market.availableStacks.filter {
                    it.card.cost == graft.card.cost + 2 && creature.canReplace(graft.id, it.card)
                }.map {
                    TransplantChoice(EffectPlantChoice(graft.id, graft.card.name, graft.isFaceUp), it.card.name)
                }
            }
        }

        internal fun select(request: GameEffectRequest): TransplantChoice {
            val legal = choices(request)
            val choice = request.transplant ?: request.effectDecisionStrategy().chooseTransplant(
                ChooseTransplantRequest(legal, request.decisionContext())
            )
            decisionCheck(choice in legal) { "Unavailable or illegal Transplant pair: $choice" }
            return choice
        }
    }

    override fun canExecute(request: GameEffectRequest): Boolean {
        if (request.effect != GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY) return false
        val legal = choices(request)
        return request.transplant?.let { it in legal } ?: legal.isNotEmpty()
    }

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        val choice = select(request)
        val market = request.game.grove.plantMarket
        val creature = request.actor.creature
        val old = checkNotNull(creature.get(choice.target.cardId))
        val replacement = checkNotNull(market.stackFor(choice.replacementName)?.take())
        check(market.returnCard(old.card))
        checkNotNull(creature.replaceGraft(old.id, replacement, CreatureCard.Facing.FACE_UP))
    }
}
