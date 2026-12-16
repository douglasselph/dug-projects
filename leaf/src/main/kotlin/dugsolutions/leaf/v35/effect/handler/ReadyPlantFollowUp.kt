package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectPlantRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectPlantChoice

/** Recompute after the parent effect. A nested activation never buys another action. */
internal class ReadyPlantFollowUp(
    private val engine: GameEffectExecutor,
    private val type: PlantType
) {
    fun activate(request: GameEffectRequest, executor: GameEffectExecutor) {
        val legal = choices(request)
        if (legal.isEmpty()) return
        val selected = request.effectDecisionStrategy().choosePlantEffect(
            ChooseEffectPlantRequest(request.effect, legal, request.decisionContext())
        )
        decisionCheck(selected in legal && selected in choices(request)) { "Invalid Ready $type: $selected" }
        val creature = request.actor.creature
        val plant = checkNotNull(creature.get(selected.cardId))
        executor.execute(nested(request, plant))
        // Transplant may have replaced itself. Its new identity stays Ready.
        if (creature.get(plant.id) != null) {
            stateCheck(creature.faceDown(plant.id)) { "Could not spend activated $type: $selected" }
        }
    }

    fun choices(request: GameEffectRequest): List<EffectPlantChoice> =
        request.actor.creature.cards.filter {
            it.card.type == type &&
                it.isFaceUp && it.id !in request.plantEffectPath &&
                it.id != (request.source as? GameEffectSource.Plant)?.card?.id &&
                engine.canExecute(nested(request, it))
        }.map { EffectPlantChoice(it.id, it.card.name, it.isFaceUp) }

    private fun nested(request: GameEffectRequest, plant: CreatureCard): GameEffectRequest {
        val source = (request.source as? GameEffectSource.Plant)?.card
        return GameEffectRequest(
            request.game, request.actor, request.game.effectFor(request.actor, plant.card),
            GameEffectSource.Plant(plant), request.phase, request.battleState,
            plantEffectPath = request.plantEffectPath + listOfNotNull(source?.id)
        )
    }
}
