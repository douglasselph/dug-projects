package dugsolutions.leaf.simulation.v35.strategy

import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.HumanBaseline
import dugsolutions.leaf.v35.player.decision.MechanicalControl
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.simulation.v35.strategy.planned.CreaturePlan
import dugsolutions.leaf.simulation.v35.strategy.planned.PlannedBaselineStrategy
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry

/**
 * Named simulation strategy configuration.
 *
 * [levels] describes each independent decision area. [decisionFactory] creates
 * a fresh director for each player/game so stateful strategies never leak.
 */
class StrategyProfile(
    val name: String,
    levels: Map<DecisionArea, StrategyLevel>,
    val decisionFactory: PlayerDecisionFactory
) {
    val levels: Map<DecisionArea, StrategyLevel> = levels.toMap()

    init {
        require(name.isNotBlank()) { "Strategy profile name cannot be blank" }
        require(this.levels.keys == DecisionArea.entries.toSet()) {
            "Strategy profile must classify every DecisionArea"
        }
    }

    fun levelFor(area: DecisionArea): StrategyLevel =
        levels.getValue(area)

    fun createDirector(): DecisionDirector =
        decisionFactory.create()

    fun createDirector(
        strategyRandomizer: StrategyRandomizer
    ): DecisionDirector =
        decisionFactory.create(strategyRandomizer)

    fun withDecisionArea(
        name: String,
        area: DecisionArea,
        level: StrategyLevel,
        transform: (DecisionDirector) -> DecisionDirector
    ): StrategyProfile =
        StrategyProfile(
            name = name,
            levels = levels + (area to level),
            decisionFactory = object : PlayerDecisionFactory {
                override fun create(): DecisionDirector =
                    transform(decisionFactory.create())

                override fun create(
                    strategyRandomizer: StrategyRandomizer
                ): DecisionDirector =
                    transform(
                        decisionFactory.create(strategyRandomizer)
                    )
            }
        )

    companion object {
        /** Deterministic engine/test control profile. */
        fun mechanicalControl(): StrategyProfile =
            StrategyProfile(
                name = MechanicalControl.NAME,
                levels = DecisionArea.entries.associateWith {
                    StrategyLevel.MECHANICAL_CONTROL
                },
                decisionFactory = PlayerDecisionFactory.mechanicalControl()
            )

        /** Canonical simulation baseline. */
        fun humanBaseline(): StrategyProfile =
            StrategyProfile(
                name = HumanBaseline.NAME,
                levels = DecisionArea.entries.associateWith {
                    StrategyLevel.HUMAN_BASELINE
                },
                decisionFactory = PlayerDecisionFactory.humanBaseline()
            )

        /**
         * A named reference player from the registry, verified against its candidate record on load; see
         * [ReferencePlayerRegistry]. Only published names resolve unless [allowProvisional].
         */
        fun named(name: String, players: Int, allowProvisional: Boolean = false): StrategyProfile =
            ReferencePlayerRegistry().resolve(name, players, allowProvisional)

        /** Canonical shorthand for simulation callers. */
        fun baseline(): StrategyProfile =
            humanBaseline()

        /** Human Baseline with an exact Plant-acquisition plan layered onto Buy. */
        fun plannedBaseline(
            plan: CreaturePlan,
            name: String? = null
        ): StrategyProfile =
            if (name == null) {
                PlannedBaselineStrategy.profile(plan)
            } else {
                PlannedBaselineStrategy.profile(plan, name)
            }

        /** Backward-compatible old name for the Level-0 control profile. */
        @Deprecated("Use mechanicalControl()")
        fun mechanicalBaseline(): StrategyProfile =
            mechanicalControl()
    }
}
