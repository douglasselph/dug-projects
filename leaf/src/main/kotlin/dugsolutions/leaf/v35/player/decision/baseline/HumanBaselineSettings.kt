package dugsolutions.leaf.v35.player.decision.baseline

import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.DecisionSeat
import dugsolutions.leaf.v35.player.decision.HumanBaseline
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.battle.BattleMainPolicy
import dugsolutions.leaf.v35.player.decision.battle.BattleStrategy
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportPolicy
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainPolicy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportPolicy
import dugsolutions.leaf.v35.player.decision.effect.EffectStrategy
import dugsolutions.leaf.v35.player.decision.mulch.MulchTargetPolicy
import dugsolutions.leaf.v35.player.decision.placement.CreaturePlacementStrategy
import dugsolutions.leaf.v35.player.decision.plant.PlantEffectPolicy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.reward.RewardStrategy
import dugsolutions.leaf.v35.player.decision.support.SupportStrategy
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayPolicy
import dugsolutions.leaf.v35.player.decision.wound.WoundStrategy
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * One seat's Human Baseline settings: immutable weights and the policy built from them.
 *
 * Human Baseline code reads its weights through [PipEquivalents.current] and builds default policies through
 * [HumanBaselinePolicy.active] in many places. Both answer for the seat whose settings are active on the current
 * thread, and fall back to the weights file and a default policy outside any seat, so code that never uses
 * settings behaves exactly as before. A seat's settings are active while its director is built ([director]) and
 * during every call into it ([scope]), so two seats in one match never see each other's values. Engine helpers that
 * decide for a player outside its decision areas (Battle timing) run through the director's [DecisionSeat].
 *
 * Inside [isolatedMatch] a read made outside any seat is refused instead of falling back, which exposes a seat
 * that was not given explicit settings or a value computed after a decision returned.
 *
 * Isolated workers (separate JVMs or threads running different experiments) need none of this: the active seat is
 * per thread, and the weights file is read once per JVM.
 *
 * A policy subclass must keep no mutable state: one instance serves every director built from these settings.
 */
class HumanBaselineSettings private constructor(
    val weights: PipEquivalents,
    val policy: HumanBaselinePolicy
) : DecisionSeat {
    companion object {
        private val active = ThreadLocal<Frame?>()
        private val isolated = ThreadLocal<Int>()

        /** The weights file and the default policy, stated explicitly. */
        fun defaults(): HumanBaselineSettings = of(PipEquivalents.file())

        /** Settings with [weights]; [policy] is built while [weights] are active, so its defaults come from them. */
        fun of(
            weights: PipEquivalents,
            policy: () -> HumanBaselinePolicy = { HumanBaselinePolicy() }
        ): HumanBaselineSettings = HumanBaselineSettings(weights, within(Frame(weights, null), policy))

        /** Runs [block] (usually a whole game) refusing any Human Baseline settings read made outside a seat. */
        fun <T> isolatedMatch(block: () -> T): T {
            isolated.set((isolated.get() ?: 0) + 1)
            try {
                return block()
            } finally {
                val depth = isolated.get() - 1
                if (depth == 0) isolated.remove() else isolated.set(depth)
            }
        }

        /** The active seat's weights, or null outside any seat. */
        internal fun activeWeights(): PipEquivalents? = activeFrame()?.weights

        /** The active seat's policy, or null outside any seat or while its policy is being built. */
        internal fun activePolicy(): HumanBaselinePolicy? = activeFrame()?.policy

        private fun activeFrame(): Frame? {
            val frame = active.get()
            check(frame != null || (isolated.get() ?: 0) == 0) {
                "Human Baseline settings were read outside any seat during an isolated match: give every seat " +
                    "explicit HumanBaselineSettings and keep its reads inside its decisions"
            }
            return frame
        }

        private fun <T> within(frame: Frame, block: () -> T): T {
            val previous = active.get()
            active.set(frame)
            try {
                return block()
            } finally {
                if (previous == null) active.remove() else active.set(previous)
            }
        }
    }

    private class Frame(val weights: PipEquivalents, val policy: HumanBaselinePolicy?)

    private val frame = Frame(weights, policy)

    /** Runs [block] as this seat. */
    override fun <T> run(block: () -> T): T = within(frame, block)

    /** A fresh Human Baseline director for one seat, built and run with these settings. */
    fun director(
        strategyRandomizer: StrategyRandomizer = StrategyRandomizer.create(),
        reasoningSink: DecisionReasoningSink = DecisionReasoningSink.NONE
    ): DecisionDirector = scope(run {
        HumanBaseline.createDirector(strategyRandomizer = strategyRandomizer, reasoningSink = reasoningSink,
            policy = policy)
    })

    /** [director] with every decision area answering under these settings. */
    fun scope(director: DecisionDirector): DecisionDirector = director.copy(
        reward = wrap(director.reward, RewardStrategy::class.java),
        wound = wrap(director.wound, WoundStrategy::class.java),
        placement = wrap(director.placement, CreaturePlacementStrategy::class.java),
        cultivation = wrap(director.cultivation, CultivationStrategy::class.java),
        cultivationMain = wrap(director.cultivationMain, CultivationMainPolicy::class.java),
        cultivationSupport = wrap(director.cultivationSupport, CultivationSupportPolicy::class.java),
        battle = wrap(director.battle, BattleStrategy::class.java),
        battleMain = wrap(director.battleMain, BattleMainPolicy::class.java),
        battleSupport = wrap(director.battleSupport, BattleSupportPolicy::class.java),
        wispPlay = wrap(director.wispPlay, WispPlayPolicy::class.java),
        buy = wrap(director.buy, BuyStrategy::class.java),
        support = wrap(director.support, SupportStrategy::class.java),
        effect = wrap(director.effect, EffectStrategy::class.java),
        plantEffect = wrap(director.plantEffect, PlantEffectPolicy::class.java),
        mulchTarget = wrap(director.mulchTarget, MulchTargetPolicy::class.java),
        seat = this
    )

    private fun <T : Any> wrap(target: T, type: Class<T>): T =
        type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            run {
                try {
                    method.invoke(target, *(args ?: emptyArray()))
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
            }
        })
}
