package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest

class BattleRoundModifierHandler : EffectHandler {
    override fun canExecute(request: GameEffectRequest): Boolean {
        if (request.phase != GameEffectPhase.BATTLE) return false
        val active = request.actor.battleModifiers
        return when (request.effect) {
            GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS -> !active.barkskin
            GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND -> !active.swish
            GameEffect.SPARE_OWN_DOOMED_DICE -> !active.endure
            else -> false
        }
    }

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        require(canExecute(request)) { "Unavailable Battle modifier: ${request.effect}" }
        val active = request.actor.battleModifiers
        when (request.effect) {
            GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS -> active.barkskin = true
            GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND -> active.swish = true
            GameEffect.SPARE_OWN_DOOMED_DICE -> active.endure = true
            else -> error("Unknown Battle modifier: ${request.effect}")
        }
    }
}
