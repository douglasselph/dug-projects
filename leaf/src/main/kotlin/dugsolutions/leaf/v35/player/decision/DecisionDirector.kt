package dugsolutions.leaf.v35.player.decision

import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.battle.BattleStrategy
import dugsolutions.leaf.v35.player.decision.battle.BattleMainPolicy
import dugsolutions.leaf.v35.player.decision.battle.HumanBattleMainPolicy
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportPolicy
import dugsolutions.leaf.v35.player.decision.battle.HumanBattleSupportPolicy
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainPolicy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportPolicy
import dugsolutions.leaf.v35.player.decision.cultivation.HumanCultivationSupportPolicy
import dugsolutions.leaf.v35.player.decision.effect.EffectStrategy
import dugsolutions.leaf.v35.player.decision.plant.PlantEffectPolicy
import dugsolutions.leaf.v35.player.decision.plant.HumanPlantEffectPolicy
import dugsolutions.leaf.v35.player.decision.placement.CreaturePlacementStrategy
import dugsolutions.leaf.v35.player.decision.reward.RewardStrategy
import dugsolutions.leaf.v35.player.decision.support.SupportStrategy
import dugsolutions.leaf.v35.player.decision.wound.WoundStrategy
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayPolicy
import dugsolutions.leaf.v35.player.decision.wisp.HumanWispPlayPolicy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.mulch.MulchTargetPolicy
import dugsolutions.leaf.v35.player.decision.mulch.HumanMulchTargetPolicy
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink

/**
 * Per-player composition of decision policies.
 *
 * Core exposes two named complete directors:
 * - [mechanicalControl]: deterministic engine/test control behavior.
 * - [humanBaseline]: canonical ordinary-human simulation baseline.
 *
 * The data-class shape remains important because simulation code can replace
 * one decision area while leaving all other areas unchanged. Cross-cutting
 * Human Baseline tuning can instead be injected through [HumanBaselinePolicy].
 */
data class DecisionDirector(
    val reward: RewardStrategy,
    val wound: WoundStrategy,
    val placement: CreaturePlacementStrategy,
    val cultivation: CultivationStrategy,
    val cultivationMain: CultivationMainPolicy,
    val cultivationSupport: CultivationSupportPolicy = HumanCultivationSupportPolicy(),
    val battle: BattleStrategy,
    val battleMain: BattleMainPolicy = HumanBattleMainPolicy(),
    val battleSupport: BattleSupportPolicy = HumanBattleSupportPolicy(),
    val wispPlay: WispPlayPolicy = HumanWispPlayPolicy(),
    val buy: BuyStrategy,
    val support: SupportStrategy,
    val effect: EffectStrategy,
    val plantEffect: PlantEffectPolicy = HumanPlantEffectPolicy(),
    val mulchTarget: MulchTargetPolicy = HumanMulchTargetPolicy(),
    /**
     * Designer ruling (16 Dec 2026): a Ready Plant may be activated even when no part of
     * its effect can be performed, simply to spend it. The engine supports this; the
     * option is offered only to policies that declare they can evaluate it. Current
     * Human Baseline, Mechanical Control and learned policies do not, so their choice
     * sets are unchanged (no policy tuning).
     */
    val considersNoEffectActivations: Boolean = false
) {
    companion object {

        fun mechanicalControl(): DecisionDirector =
            MechanicalControl.createDirector()

        fun humanBaseline(
            strategyRandomizer: StrategyRandomizer = StrategyRandomizer.create(),
            reasoningSink: DecisionReasoningSink = DecisionReasoningSink.NONE,
            policy: HumanBaselinePolicy = HumanBaselinePolicy()
        ): DecisionDirector =
            HumanBaseline.createDirector(
                strategyRandomizer = strategyRandomizer,
                reasoningSink = reasoningSink,
                policy = policy
            )

        /**
         * Canonical baseline now means Human Baseline. This name is retained
         * for source compatibility while callers migrate to [humanBaseline].
         */
        fun baseline(): DecisionDirector =
            humanBaseline()

        /** Backward-compatible old name for Mechanical Control. */
        @Deprecated(
            message = "Use mechanicalControl()",
            replaceWith = ReplaceWith("mechanicalControl()")
        )
        fun mechanicalBaseline(): DecisionDirector =
            mechanicalControl()
    }
}
