package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.plant.domain.PlantType

/** A cost-11 Vine resolves its printed first step before deciding which Root can activate. */
internal class VineRootEffect(
    engine: GameEffectExecutor,
    private val draws: EffectHandler
) : EffectHandler {
    private val followUp = ReadyPlantFollowUp(engine, PlantType.ROOT)

    private fun targets(request: GameEffectRequest) =
        if (request.phase == GameEffectPhase.BATTLE) battleHandChoices(request) else handChoices(request.actor)

    override fun canExecute(request: GameEffectRequest): Boolean = when (request.effect) {
        // Designer ruling (16 Dec 2026): the discard is required only for the Draw 2;
        // without one, the Ready Root activation still resolves.
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT ->
            draws.canExecute(request) || followUp.choices(request).isNotEmpty()
        GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT ->
            targets(request).any { it.sides == 8 } || followUp.choices(request).isNotEmpty()
        GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT ->
            targets(request).isNotEmpty() || followUp.choices(request).isNotEmpty()
        GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT ->
            targets(request).any { it.sides <= 12 } || followUp.choices(request).isNotEmpty()
        else -> false
    }

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        val dice = targets(request)
        when (request.effect) {
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT ->
                if (draws.canExecute(request)) draws.execute(request, executor)
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT ->
                dice.filter { it.sides == 8 }.forEach { resolveHandDie(request.actor, it).adjustBy(4) }
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT ->
                dice.forEach { resolveHandDie(request.actor, it).adjustBy(2) }
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT -> {
                val eligible = dice.filter { it.sides <= 12 }
                if (eligible.isNotEmpty()) chooseRequiredHandDie(request, eligible).adjustToMax()
            }
            else -> error("Unexpected Vine chain: ${request.effect}")
        }

        followUp.activate(request, executor)
    }
}
