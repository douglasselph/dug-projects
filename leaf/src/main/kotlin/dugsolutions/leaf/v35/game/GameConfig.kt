package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.player.decision.baseline.scoring.HumanScoringConfiguration
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionExperimentConfiguration
import dugsolutions.leaf.v35.tokens.SharedTokenStartingSupply
import dugsolutions.leaf.v35.game.replay.CultivationDecisionReplay

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.PlantValueResolver
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.game.intervention.MechanicalInterventionFactory
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.random.StrategySeedStreams
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.di.DieFactory
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.round.RoundValueResolver

/**
 * Creates a fresh DecisionDirector for one player each time a Game is built.
 *
 * GameConfig stores factories instead of live strategy objects so a reusable
 * simulation config cannot accidentally share mutable strategy state between
 * separate Games.
 */
fun interface PlayerDecisionFactory {
    fun create(): DecisionDirector

    /**
     * GameFactory uses this overload so a strategy receives randomness that is
     * isolated from dice, deck shuffles, and other mechanical game events.
     * Existing deterministic/scripted factories may ignore it by relying on
     * this default implementation.
     */
    fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector =
        create()

    /**
     * Optional runtime debug channel. Factories that do not produce scored
     * decisions may ignore it and inherit this default behavior.
     */
    fun create(
        strategyRandomizer: StrategyRandomizer,
        reasoningSink: DecisionReasoningSink
    ): DecisionDirector =
        create(strategyRandomizer)

    companion object {
        fun mechanicalControl(): PlayerDecisionFactory =
            PlayerDecisionFactory {
                DecisionDirector.mechanicalControl()
            }

        fun humanBaseline(): PlayerDecisionFactory =
            object : PlayerDecisionFactory {
                override fun create(): DecisionDirector =
                    DecisionDirector.humanBaseline()

                override fun create(
                    strategyRandomizer: StrategyRandomizer
                ): DecisionDirector =
                    DecisionDirector.humanBaseline(strategyRandomizer)

                override fun create(
                    strategyRandomizer: StrategyRandomizer,
                    reasoningSink: DecisionReasoningSink
                ): DecisionDirector =
                    DecisionDirector.humanBaseline(
                        strategyRandomizer = strategyRandomizer,
                        reasoningSink = reasoningSink
                    )
            }

        /**
         * Human Baseline playing with one seat's own [settings]. Each game gets a fresh director built and run under
         * them, so seats with different settings can share a match. With [HumanBaselineSettings.defaults] it plays
         * exactly as [humanBaseline].
         */
        fun humanBaseline(settings: HumanBaselineSettings): PlayerDecisionFactory =
            object : PlayerDecisionFactory {
                override fun create(): DecisionDirector = settings.director()

                override fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector =
                    settings.director(strategyRandomizer)

                override fun create(
                    strategyRandomizer: StrategyRandomizer,
                    reasoningSink: DecisionReasoningSink
                ): DecisionDirector = settings.director(strategyRandomizer, reasoningSink)
            }

        /** Canonical baseline means Human Baseline. */
        fun baseline(): PlayerDecisionFactory =
            humanBaseline()

        /** Backward-compatible old name for Mechanical Control. */
        @Deprecated(
            message = "Use mechanicalControl()",
            replaceWith = ReplaceWith("mechanicalControl()")
        )
        fun mechanicalBaseline(): PlayerDecisionFactory =
            mechanicalControl()
    }
}

/**
 * Immutable instructions for constructing one isolated Game.
 *
 * Mutable game state is deliberately absent. GameFactory creates fresh
 * Players, Grove, Chronicle, RoundDeck, Randomizer, and dice from this config.
 */
class GameConfig(
    /**
     * Full Game Grove slot overrides. Training uses the prescribed nine cards. The list may contain zero through nine
     * cards; GameFactory fills every unspecified type/cost slot randomly from
     * the loaded Plant catalog using mechanical RNG.
     */
    selectedPlantCards: List<PlantCard> = emptyList(),
    playerDecisionFactories: List<PlayerDecisionFactory>,
    val roundSetup: GameRoundSetup = GameRoundSetup.standard(),
    /** Both schedules use current Strike scoring. Historical runs require their original revision. */
    val battleStructure: BattleStructure = BattleStructureSettings.load(
        java.nio.file.Paths.get("data/research/resync/game-rules-current.properties")
    ),
    /** Mechanical game RNG seed: dice, decks, random game effects, etc. */
    val seed: Long? = null,
    /** Opt-in event-keyed player die rolls for seed-matched counterfactual games. */
    val eventBasedDieRolls: Boolean = false,
    /** Opt-in C3 coupling: one stable percentile per matching roll event across die sizes. */
    val sharedPercentileDieRolls: Boolean = false,
    val dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
    /**
     * Base seed for strategy-only tie breaking. By default it follows [seed]
     * for whole-game reproducibility while remaining a separate RNG stream.
     * Set it independently to vary strategy ties without changing mechanics.
     */
    val strategySeed: Long? = seed,
    /**
     * When true, scored strategy choices emit their selected score explanation
     * into this game's Chronicle. Disabled by default for large simulations.
     */
    val recordDecisionReasoning: Boolean = false,
    /**
     * Human-facing Chronicle verbosity. Compact output is the default. When
     * enabled, report renderers may show line-by-line opening rolls and the
     * Game also records scored decision reasoning for those detailed reports.
     */
    val chronicleDetail: Boolean = false,
    /** Experiment-only mechanical outcome replacement; fresh policy per Game. */
    val mechanicalInterventionFactory: MechanicalInterventionFactory = MechanicalInterventionFactory.NONE,
    /**
     * Explicit per-game effective Plant experiment values. Canonical gameplay
     * uses [PlantValueResolver.CANONICAL]; research may supply an immutable
     * override resolver without mutating PlantCard definitions.
     */
    val plantValues: PlantValueResolver = PlantValueResolver.CANONICAL,
    /** Research only: effects substituted for particular seats, keyed by canonical Plant ID.
     * This does NOT modify Grove cards, costs, VP or opponents' effects. */
    val researchPlantEffectsBySeat: Map<Int, Map<String, GameEffect>> = emptyMap(),
    /** Opt-in immutable per-resolution mechanical deltas for effect calibration. */
    val recordResearchEffectOutputs: Boolean = false,
    /**
     * Explicit per-game effective Round-card effect values. Canonical gameplay
     * uses [RoundValueResolver.CANONICAL]; research may supply an immutable
     * resolver without mutating RoundCard definitions.
     */
    val roundValues: RoundValueResolver = RoundValueResolver.CANONICAL,
    /** Experiment-friendly shared Grove token starting counts; canonical defaults remain 9 each. */
    val sharedTokenStartingSupply: SharedTokenStartingSupply = SharedTokenStartingSupply.CANONICAL,
    /** Optional, game-local decision ledger / one-choice intervention for seeded replays. */
    val cultivationDecisionReplay: CultivationDecisionReplay? = null,
    /** Opt-in Phase B policy routing. Null preserves existing behavior. */
    val decisionExperiment: DecisionExperimentConfiguration? = null,
    val humanScoring: HumanScoringConfiguration = HumanScoringConfiguration.empty(),
    /** Zero-based seats whose Cultivation Main policy is subject to decisionExperiment. Null = all seats (legacy behavior). */
    val decisionExperimentSeats: Set<Int>? = null,
    val gameMode: GameMode = GameMode.FULL,
    /** Research only (R-06): explicit feature switches. Null follows [gameMode]. */
    researchFeatures: GameFeatures? = null
) {
    /** Effective feature switches for this game. */
    val features: GameFeatures = researchFeatures ?: GameFeatures.of(gameMode)

    val selectedPlantCards: List<PlantCard> =
        selectedPlantCards.toList()

    val playerDecisionFactories: List<PlayerDecisionFactory> =
        playerDecisionFactories.toList()

    init {
        require(researchPlantEffectsBySeat.keys.all { it in playerDecisionFactories.indices }) {
            "Research effect override seat outside player range"
        }
        require(researchPlantEffectsBySeat.values.all { effects -> effects.keys.all { it.isNotBlank() } })
        require(decisionExperimentSeats == null || decisionExperimentSeats.all { it in playerDecisionFactories.indices }) {
            "Experiment seat outside player range: $decisionExperimentSeats"
        }
        require(this.playerDecisionFactories.size in 2..4) {
            "Game requires 2 to 4 players: ${this.playerDecisionFactories.size}"
        }
    }

    val numPlayers: Int
        get() = playerDecisionFactories.size

    /**
     * Each player gets an independent deterministic strategy stream so one
     * player's equal-score choices do not advance another player's stream.
     */
    internal fun strategySeedForPlayer(playerIndex: Int): Long? =
        strategySeedForPlayer(playerIndex, StrategySeedStreams.Purpose.DECISIONS)

    internal fun strategySeedForPlayer(
        playerIndex: Int,
        purpose: StrategySeedStreams.Purpose
    ): Long? {
        require(playerIndex in playerDecisionFactories.indices) {
            "Strategy player index out of range: $playerIndex"
        }
        return StrategySeedStreams.seed(strategySeed, playerIndex, purpose)
    }

    companion object {

        /** Every player receives the deterministic Mechanical Control policy. */
        fun mechanicalControl(
            selectedPlantCards: List<PlantCard> = emptyList(),
            numPlayers: Int = 4,
            roundSetup: GameRoundSetup = GameRoundSetup.standard(),
            seed: Long? = null,
            dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
            strategySeed: Long? = seed,
            recordDecisionReasoning: Boolean = false,
            chronicleDetail: Boolean = false,
            gameMode: GameMode = GameMode.FULL
        ): GameConfig {
            require(numPlayers in 2..4) {
                "Game requires 2 to 4 players: $numPlayers"
            }

            return GameConfig(
                selectedPlantCards = selectedPlantCards,
                playerDecisionFactories = List(numPlayers) {
                    PlayerDecisionFactory.mechanicalControl()
                },
                roundSetup = roundSetup,
                seed = seed,
                dieConfig = dieConfig,
                strategySeed = strategySeed,
                recordDecisionReasoning = recordDecisionReasoning,
                chronicleDetail = chronicleDetail,
                gameMode = gameMode
            )
        }

        /** Every player receives the canonical Human Baseline policy. */
        fun humanBaseline(
            selectedPlantCards: List<PlantCard> = emptyList(),
            numPlayers: Int = 4,
            roundSetup: GameRoundSetup = GameRoundSetup.standard(),
            seed: Long? = null,
            dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
            strategySeed: Long? = seed,
            recordDecisionReasoning: Boolean = false,
            chronicleDetail: Boolean = false,
            gameMode: GameMode = GameMode.FULL
        ): GameConfig {
            require(numPlayers in 2..4) {
                "Game requires 2 to 4 players: $numPlayers"
            }

            return GameConfig(
                selectedPlantCards = selectedPlantCards,
                playerDecisionFactories = List(numPlayers) {
                    PlayerDecisionFactory.humanBaseline()
                },
                roundSetup = roundSetup,
                seed = seed,
                dieConfig = dieConfig,
                strategySeed = strategySeed,
                recordDecisionReasoning = recordDecisionReasoning,
                chronicleDetail = chronicleDetail,
                gameMode = gameMode
            )
        }

        /** Canonical baseline now means Human Baseline. */
        fun baseline(
            selectedPlantCards: List<PlantCard> = emptyList(),
            numPlayers: Int = 4,
            roundSetup: GameRoundSetup = GameRoundSetup.standard(),
            seed: Long? = null,
            dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
            strategySeed: Long? = seed,
            recordDecisionReasoning: Boolean = false,
            chronicleDetail: Boolean = false,
            gameMode: GameMode = GameMode.FULL
        ): GameConfig =
            humanBaseline(
                selectedPlantCards = selectedPlantCards,
                numPlayers = numPlayers,
                roundSetup = roundSetup,
                seed = seed,
                dieConfig = dieConfig,
                strategySeed = strategySeed,
                recordDecisionReasoning = recordDecisionReasoning,
                chronicleDetail = chronicleDetail,
                gameMode = gameMode
            )

        /** Backward-compatible old name for Mechanical Control. */
        @Deprecated(
            message = "Use mechanicalControl()",
            replaceWith = ReplaceWith("mechanicalControl(selectedPlantCards, numPlayers, roundSetup, seed, dieConfig, strategySeed, recordDecisionReasoning, chronicleDetail, gameMode)")
        )
        fun mechanicalBaseline(
            selectedPlantCards: List<PlantCard> = emptyList(),
            numPlayers: Int = 4,
            roundSetup: GameRoundSetup = GameRoundSetup.standard(),
            seed: Long? = null,
            dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
            strategySeed: Long? = seed,
            recordDecisionReasoning: Boolean = false,
            chronicleDetail: Boolean = false,
            gameMode: GameMode = GameMode.FULL
        ): GameConfig =
            mechanicalControl(
                selectedPlantCards = selectedPlantCards,
                numPlayers = numPlayers,
                roundSetup = roundSetup,
                seed = seed,
                dieConfig = dieConfig,
                strategySeed = strategySeed,
                recordDecisionReasoning = recordDecisionReasoning,
                chronicleDetail = chronicleDetail,
                gameMode = gameMode
            )
    }
}

/**
 * Round-deck construction policy.
 *
 * [Ordered] selects shuffled Cultivation cards followed by shuffled Battle cards.
 * [Patterned] selects the same shuffled physical card pools, but arranges them as
 * Cultivation blocks separated by one Battle card. For example, 3/2/2 means:
 *
 * 3 Cultivation -> Battle -> 2 Cultivation -> Battle -> 2 Cultivation -> Battle.
 */
sealed interface GameRoundSetup {
    val cultivationRounds: Int
    val battleRounds: Int
    val roundTypes: List<RoundCardType>

    val totalRounds: Int
        get() = roundTypes.size

    data class Ordered(
        override val cultivationRounds: Int,
        override val battleRounds: Int
    ) : GameRoundSetup {
        init {
            require(cultivationRounds >= 0) {
                "Cultivation round count cannot be negative: $cultivationRounds"
            }
            require(battleRounds >= 0) {
                "Battle round count cannot be negative: $battleRounds"
            }
            require(cultivationRounds + battleRounds > 0) {
                "Game must contain at least one round"
            }
        }

        override val roundTypes: List<RoundCardType> =
            List(cultivationRounds) { RoundCardType.CULTIVATION } +
                List(battleRounds) { RoundCardType.BATTLE }
    }

    /**
     * Cultivation blocks separated by exactly one Battle round after each block.
     *
     * The block list is copied so setup remains immutable even when a mutable
     * caller list is supplied.
     */
    class Patterned(
        cultivationBlocks: List<Int>
    ) : GameRoundSetup {
        val cultivationBlocks: List<Int> = cultivationBlocks.toList()

        init {
            require(this.cultivationBlocks.isNotEmpty()) {
                "Patterned game must contain at least one Cultivation block"
            }
            require(this.cultivationBlocks.all { it > 0 }) {
                "Cultivation block sizes must all be positive: ${this.cultivationBlocks}"
            }
        }

        override val cultivationRounds: Int =
            this.cultivationBlocks.sum()

        override val battleRounds: Int =
            this.cultivationBlocks.size

        override val roundTypes: List<RoundCardType> =
            buildList {
                this@Patterned.cultivationBlocks.forEach { cultivationCount ->
                    repeat(cultivationCount) {
                        add(RoundCardType.CULTIVATION)
                    }
                    add(RoundCardType.BATTLE)
                }
            }

        override fun toString(): String =
            "Patterned(${cultivationBlocks.joinToString("/")})"
    }

    companion object {
        fun patterned(vararg cultivationBlocks: Int): GameRoundSetup =
            Patterned(cultivationBlocks.toList())

        fun firstGame(): GameRoundSetup =
            Ordered(
                cultivationRounds = 6,
                battleRounds = 3
            )

        fun standard(): GameRoundSetup =
            patterned(3, 2, 2)

        fun extended(): GameRoundSetup =
            Ordered(
                cultivationRounds = 9,
                battleRounds = 5
            )
    }
}

