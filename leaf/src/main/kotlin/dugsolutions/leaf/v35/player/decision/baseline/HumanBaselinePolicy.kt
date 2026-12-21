package dugsolutions.leaf.v35.player.decision.baseline

import dugsolutions.leaf.v35.player.decision.baseline.common.DevelopmentTargetConfig
import dugsolutions.leaf.v35.player.decision.baseline.common.DevelopmentTargetHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.ReserveResource
import dugsolutions.leaf.v35.player.decision.baseline.common.ResourceReserveTargets
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Shared, experiment-friendly tuning policy for cross-cutting Human Baseline behavior.
 *
 * The companion constants are the canonical defaults. Production strategies should
 * not read those constants directly; they should call the overridable methods on the
 * injected policy instead. This creates three layers:
 *
 * `default constant -> overridable policy method -> strategy/scorer`
 *
 * Simple experiments can construct a policy with different constructor values.
 * Context-sensitive experiments can subclass this type and override one or more
 * methods. The same policy instance is wired through [HumanBaselineDecisionDirector].
 *
 * Keep this class limited to cross-cutting assumptions. Card-specific and
 * action-specific valuation constants belong beside the scorer they describe.
 *
 * See `doc/policies/human-baseline/HUMAN_BASELINE_POLICY.md` for the score scale, current defaults,
 * extension examples, the Cultivation decisions that introduced this layer, and
 * the Battle Stage-A thresholds added during Battle B1.
 */
open class HumanBaselinePolicy(
    private val protectedBeeReserveValue: Int = DEFAULT_PROTECTED_BEE_RESERVE,
    private val protectedWormReserveValue: Int = DEFAULT_PROTECTED_WORM_RESERVE,
    private val protectedWaterReserveValue: Int = DEFAULT_PROTECTED_WATER_RESERVE,
    private val protectedMulchReserveValue: Int = DEFAULT_PROTECTED_MULCH_RESERVE,
    private val postReserveBeeProbabilityValue: Double = DEFAULT_POST_RESERVE_BEE_PROBABILITY,
    private val graftAdequateGrowthSlotsValue: Int = DEFAULT_GRAFT_ADEQUATE_GROWTH_SLOTS,
    private val cultivationDiceDeficitPointsPerPowerValue: Int =
        DEFAULT_CULTIVATION_DICE_DEFICIT_POINTS_PER_POWER,
    private val cultivationDiceDeficitMaxBonusValue: Int =
        DEFAULT_CULTIVATION_DICE_DEFICIT_MAX_BONUS,
    private val cultivationDoneScoreValue: Int = DEFAULT_CULTIVATION_DONE_SCORE,
    private val cultivationReserveSpendPenaltyPerUnitValue: Int =
        DEFAULT_CULTIVATION_RESERVE_SPEND_PENALTY_PER_UNIT,
    private val battleTransitionScaleValue: Int = DEFAULT_BATTLE_TRANSITION_SCALE,
    private val battleCloseMarginValue: Int = DEFAULT_BATTLE_CLOSE_MARGIN,
    private val battleSecuredLeadValue: Int = DEFAULT_BATTLE_SECURED_LEAD,
    private val battleHopelessDeficitValue: Int = DEFAULT_BATTLE_HOPELESS_DEFICIT,
    private val battleMinimumMeaningfulVpGainValue: Int =
        DEFAULT_BATTLE_MINIMUM_MEANINGFUL_VP_GAIN,
    private val battleWaterRefreshMinImprovementStepsValue: Int =
        DEFAULT_BATTLE_WATER_REFRESH_MIN_IMPROVEMENT_STEPS,
    private val battleImmediateResolveMinLeadValue: Int =
        DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_LEAD,
    private val battleImmediateResolveMinOpponentSupportValue: Int =
        DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_OPPONENT_SUPPORT,
    private val holdForBattlePercentOfBattleValueValue: Int =
        DEFAULT_HOLD_FOR_BATTLE_PERCENT_OF_BATTLE_VALUE,
    private val holdForBattleMaxPenaltyValue: Int = DEFAULT_HOLD_FOR_BATTLE_MAX_PENALTY,
    private val holdForBattleTwoRoundsAwayPercentValue: Int =
        DEFAULT_HOLD_FOR_BATTLE_TWO_ROUNDS_AWAY_PERCENT,
    private val holdForBattleWithWaterPercentValue: Int =
        DEFAULT_HOLD_FOR_BATTLE_WITH_WATER_PERCENT,
    /** Close-call band for Buy (designer, 18 Dec): a personality may override the weights-file default. */
    private val buyCloseCallBandValue: Double = DEFAULT_BUY_CLOSE_CALL_BAND,
    private val developmentTargetConfig: DevelopmentTargetConfig = DevelopmentTargetConfig(),
    /** Fixed per-player tendencies used by Cultivation Round resource acquisition. */
    val resourcePersonality: ResourcePersonality = ResourcePersonality.NEUTRAL
) {
    init {
        require(protectedBeeReserveValue >= 0) { "Protected Bee reserve cannot be negative" }
        require(protectedWormReserveValue >= 0) { "Protected Worm reserve cannot be negative" }
        require(protectedWaterReserveValue >= 0) { "Protected Water reserve cannot be negative" }
        require(protectedMulchReserveValue >= 0) { "Protected Mulch reserve cannot be negative" }
        require(postReserveBeeProbabilityValue in 0.0..1.0) {
            "Post-reserve Bee probability must be between 0.0 and 1.0"
        }
        require(graftAdequateGrowthSlotsValue >= 2) {
            "Adequate Graft growth-slot threshold must be at least 2"
        }
        require(cultivationDiceDeficitPointsPerPowerValue >= 0) {
            "Cultivation dice-deficit points cannot be negative"
        }
        require(cultivationDiceDeficitMaxBonusValue >= 0) {
            "Cultivation dice-deficit max bonus cannot be negative"
        }
        require(cultivationDoneScoreValue >= 0) { "Cultivation Done score cannot be negative" }
        require(cultivationReserveSpendPenaltyPerUnitValue >= 0) {
            "Cultivation reserve-spend penalty cannot be negative"
        }
        listOf(
            holdForBattlePercentOfBattleValueValue,
            holdForBattleTwoRoundsAwayPercentValue,
            holdForBattleWithWaterPercentValue
        ).forEach { percentage ->
            require(percentage in 0..100) { "Human Baseline percentage must be 0..100: $percentage" }
        }
        require(buyCloseCallBandValue in 0.0..1.0) { "Buy close-call band must be 0.0..1.0: $buyCloseCallBandValue" }
        require(battleTransitionScaleValue > 0) { "Battle transition scale must be positive" }
        require(battleCloseMarginValue >= 0) { "Battle close margin cannot be negative" }
        require(battleSecuredLeadValue >= 0) { "Battle secured lead cannot be negative" }
        require(battleHopelessDeficitValue >= 0) { "Battle hopeless deficit cannot be negative" }
        require(battleMinimumMeaningfulVpGainValue >= 0) {
            "Battle minimum meaningful VP gain cannot be negative"
        }
        require(battleWaterRefreshMinImprovementStepsValue >= 0) {
            "Battle Water-refresh improvement-step threshold cannot be negative"
        }
        require(battleImmediateResolveMinLeadValue >= 0) {
            "Battle immediate-resolve lead cannot be negative"
        }
        require(battleImmediateResolveMinOpponentSupportValue >= 0) {
            "Battle immediate-resolve opponent Support threshold cannot be negative"
        }
        require(holdForBattleMaxPenaltyValue >= 0) { "Hold-for-Battle max penalty cannot be negative" }
    }

    companion object {
        /** The active seat's policy (see [HumanBaselineSettings]), or a new default policy outside any seat. */
        fun active(): HumanBaselinePolicy = HumanBaselineSettings.activePolicy() ?: HumanBaselinePolicy()

        /**
         * Hold or use a Ready Plant in Cultivation (designer-agreed direction, 17 Dec 2026).
         * A Plant spent now stays spent through the coming Battle unless the Creature
         * Refreshes first. The holding cost is this percentage of the Plant's Battle
         * value, capped, and applies only when the Plant is among the Ready Plants the
         * coming Battle can actually activate (see PhasePreservationValue).
         */
        const val DEFAULT_HOLD_FOR_BATTLE_PERCENT_OF_BATTLE_VALUE: Int = 30
        /** In pips: `hold_for_battle.max` in the weights file. */
        val DEFAULT_HOLD_FOR_BATTLE_MAX_PENALTY: Int get() = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents.current.points("hold_for_battle.max")

        /**
         * Share of the holding cost kept when Battle is two rounds away. Designer, 17 Dec (R-15): none;
         * a lot can happen in a full extra round.
         */
        const val DEFAULT_HOLD_FOR_BATTLE_TWO_ROUNDS_AWAY_PERCENT: Int = 0

        /** Share of the holding cost kept while holding Water, which can Refresh before or in Battle. */
        const val DEFAULT_HOLD_FOR_BATTLE_WITH_WATER_PERCENT: Int = 50


        /** `buy.close_call_band` in the weights file: a share of the best Buy plan's worth. */
        val DEFAULT_BUY_CLOSE_CALL_BAND: Double get() = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents.current["buy.close_call_band"]

        /** Normal Critter reserve Human Baseline tries to carry toward Battle. */
        const val DEFAULT_PROTECTED_BEE_RESERVE: Int = 2
        const val DEFAULT_PROTECTED_WORM_RESERVE: Int = 1
        const val DEFAULT_PROTECTED_WATER_RESERVE: Int = 1
        const val DEFAULT_PROTECTED_MULCH_RESERVE: Int = 1

        /** Neutral Critter rewards favor Bees two times out of three after the reserve is filled. */
        const val DEFAULT_POST_RESERVE_BEE_PROBABILITY: Double = 2.0 / 3.0

        /** Future Vine-growth slots at which Graft Placement considers expansion room adequate. */
        const val DEFAULT_GRAFT_ADEQUATE_GROWTH_SLOTS: Int = 3

        /**
         * Lasting-upgrade credit for being behind the dice-development target, in the weights
         * file as `upgrade.per_power_behind` and `upgrade.behind_max` (pips).
         */
        val DEFAULT_CULTIVATION_DICE_DEFICIT_POINTS_PER_POWER: Int get() = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents.current.points("upgrade.per_power_behind")
        val DEFAULT_CULTIVATION_DICE_DEFICIT_MAX_BONUS: Int get() = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents.current.points("upgrade.behind_max")

        /**
         * Benchmark that remaining Support choices must beat after Main Actions: the Draw origin
         * (R-12). A Support scores the origin plus its pips gained, less what it spends.
         */
        const val DEFAULT_CULTIVATION_DONE_SCORE: Int = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale.ORIGIN

        /**
         * Initial cost per protected resource unit spent during Cultivation.
         * The support rewrite will apply this knob once action-specific Support
         * scoring and the associated reserve targets are finalized.
         */
        val DEFAULT_CULTIVATION_RESERVE_SPEND_PENALTY_PER_UNIT: Int get() = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents.current.points("reserve.per_unit")


        /** Base spacing between Human Baseline Battle transition tiers. */
        const val DEFAULT_BATTLE_TRANSITION_SCALE: Int = 100

        /** Live-threat margin at or inside which a Strike Row is a close contest. */
        const val DEFAULT_BATTLE_CLOSE_MARGIN: Int = 4

        /** Live-threat lead at which Human Baseline treats a winning row as secured for now. */
        const val DEFAULT_BATTLE_SECURED_LEAD: Int = 10

        /** Score-benchmark deficit at which a non-winning row becomes potentially hopeless. */
        const val DEFAULT_BATTLE_HOPELESS_DEFICIT: Int = 10

        /** Minimum Strike-VP improvement that normally justifies a substantial Support commitment. */
        const val DEFAULT_BATTLE_MINIMUM_MEANINGFUL_VP_GAIN: Int = 2

        /** Minimum named-transition steps that normally justify spending Water to refresh. */
        const val DEFAULT_BATTLE_WATER_REFRESH_MIN_IMPROVEMENT_STEPS: Int = 2

        /** Minimum lead over every opponent before the immediate-resolve Wisp is considered. */
        const val DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_LEAD: Int = 5

        /** Minimum remaining Support moves on each live contender before immediate resolution is attractive. */
        const val DEFAULT_BATTLE_IMMEDIATE_RESOLVE_MIN_OPPONENT_SUPPORT: Int = 3
    }

    /**
     * Critters normally protected from ordinary purchasing power.
     *
     * The context parameter is intentionally part of the contract even though
     * the default is constant: simulations may override this by round, phase,
     * player state, or any other visible decision context.
     */
    open fun protectedCritterReserve(context: DecisionContext): ResourceReserveTargets =
        ResourceReserveTargets(
            bees = protectedBeeReserveValue,
            worms = protectedWormReserveValue
        )

    /**
     * Bee probability for an otherwise-neutral Critter reward after both
     * protected Critter minimums have been established.
     *
     * This is strategy variation, not game randomness. Reward strategy code
     * consumes StrategyRandomizer when applying it.
     */
    open fun postReserveBeeProbability(context: DecisionContext): Double =
        postReserveBeeProbabilityValue

    /**
     * Minimum future Vine-growth slots that Graft Placement treats as ADEQUATE.
     * Lower positive counts are CONSTRAINED; zero is BOXED IN.
     */
    open fun graftAdequateGrowthSlots(context: DecisionContext): Int =
        graftAdequateGrowthSlotsValue

    /**
     * Resources Human Baseline normally prefers to preserve during Cultivation.
     *
     * Critter values delegate to [protectedCritterReserve] so the canonical
     * 2-Bee/1-Worm assumption remains defined once. Water and Mulch begin with
     * one protected unit each. Experiments may override this method directly.
     */
    open fun protectedCultivationResourceReserve(context: DecisionContext): ResourceReserveTargets {
        val critters = protectedCritterReserve(context)
        return ResourceReserveTargets(
            bees = critters.bees,
            worms = critters.worms,
            water = protectedWaterReserveValue,
            mulch = protectedMulchReserveValue
        )
    }

    /**
     * Purchasing power Human Baseline perceives as spendable when judging which Buy costs it can reach: Hand
     * dice plus every Bee and Worm. Designer, 19 Dec 2026: Cultivation counts Critters the way Buy spends them;
     * Buy charges each spent Critter its held worth (`bee.held`, `worm.held`). The protected reserve still
     * guides Critter rewards and Cultivation Support spending.
     */
    open fun normalPurchasingPower(context: DecisionContext): Int {
        val board = context.self.board
        return board.hand.sumOf { it.value } + board.bees * board.beeValue + board.worms * board.wormValue
    }

    /** Normal starting dice-pool power used by coarse visible-development comparisons. */
    open fun startingDicePower(): Int = developmentTargetConfig.startingDicePower

    /**
     * Modest Cultivation bonus for being behind the expected dice-development
     * curve. Strong immediate opportunities should still be able to dominate it.
     */
    open fun cultivationDiceDevelopmentBonus(context: DecisionContext): Int {
        val deficit = DevelopmentTargetHeuristics.assess(
            context = context,
            config = developmentTargetConfig
        ).dicePowerDeficit
        return minOf(
            cultivationDiceDeficitMaxBonusValue,
            deficit * cultivationDiceDeficitPointsPerPowerValue
        )
    }

    /** Score assigned to `Done` after the two required Main Actions are complete. */
    open fun cultivationDoneScore(context: DecisionContext): Int =
        cultivationDoneScoreValue

    /**
     * Score penalty per protected resource unit consumed by a Cultivation
     * Support action. The resource argument makes future per-resource overrides
     * possible without changing scorer APIs.
     */
    open fun cultivationReserveSpendPenaltyPerUnit(
        context: DecisionContext,
        resource: ReserveResource
    ): Int = cultivationReserveSpendPenaltyPerUnitValue


    /**
     * Buy close calls (designer, 18 Dec 2026): a plan within this share of the best plan's worth may be
     * chosen instead, its chance tapering to zero at the band's edge. 0 always buys the best plan.
     */
    open fun buyCloseCallBand(context: DecisionContext): Double = buyCloseCallBandValue

    /** Base spacing used when Battle Swing assigns importance to named row transitions. */
    open fun battleTransitionScale(context: DecisionContext): Int =
        battleTransitionScaleValue

    /** Absolute Live-Threat margin that Human Baseline treats as a close Battle contest. */
    open fun battleCloseMargin(context: DecisionContext): Int =
        battleCloseMarginValue

    /** Live-Threat lead at which a currently winning row is treated as secured for this decision. */
    open fun battleSecuredLead(context: DecisionContext): Int =
        battleSecuredLeadValue

    /** Score-Benchmark deficit at which a non-winning row gets only exceptional tactical attention. */
    open fun battleHopelessDeficit(context: DecisionContext): Int =
        battleHopelessDeficitValue

    /** Minimum immediate Strike-VP improvement that normally justifies a large Support commitment. */
    open fun battleMinimumMeaningfulVpGain(context: DecisionContext): Int =
        battleMinimumMeaningfulVpGainValue

    /** Minimum named Battle-improvement steps that normally justify Water Refresh. */
    open fun battleWaterRefreshMinImprovementSteps(context: DecisionContext): Int =
        battleWaterRefreshMinImprovementStepsValue

    /** Minimum lead over every participating opponent for the immediate-Strike-resolution Wisp. */
    open fun battleImmediateResolveMinLead(context: DecisionContext): Int =
        battleImmediateResolveMinLeadValue

    /** Minimum Support capacity on each live contender that makes locking a won row attractive. */
    open fun battleImmediateResolveMinOpponentSupport(context: DecisionContext): Int =
        battleImmediateResolveMinOpponentSupportValue


    /** Holding cost of spending a Ready Plant before Battle, as a percentage of its Battle value. */
    open fun holdForBattlePercentOfBattleValue(context: DecisionContext): Int =
        holdForBattlePercentOfBattleValueValue

    /** Largest holding cost for spending one Ready Plant before Battle. */
    open fun holdForBattleMaxPenalty(context: DecisionContext): Int =
        holdForBattleMaxPenaltyValue

    /** Share of the holding cost kept when Battle is two rounds away. */
    open fun holdForBattleTwoRoundsAwayPercent(context: DecisionContext): Int =
        holdForBattleTwoRoundsAwayPercentValue

    /** Share of the holding cost kept while the player holds Water. */
    open fun holdForBattleWithWaterPercent(context: DecisionContext): Int =
        holdForBattleWithWaterPercentValue

}

