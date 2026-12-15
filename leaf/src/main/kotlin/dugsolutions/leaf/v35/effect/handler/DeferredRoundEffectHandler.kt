package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest

/** Historical Sprawl is still deferred. */
class DeferredRoundEffectHandler : EffectHandler {
    companion object {
        val effects: Set<GameEffect> = setOf(GameEffect.GAIN_ANY_ROOT_OR_VINE)
    }

    override fun canExecute(request: GameEffectRequest): Boolean = false

    override fun execute(
        request: GameEffectRequest,
        executor: GameEffectExecutor
    ) {
        error("Deferred Battle Round effect is not implemented yet: ${request.effect}")
    }
}
