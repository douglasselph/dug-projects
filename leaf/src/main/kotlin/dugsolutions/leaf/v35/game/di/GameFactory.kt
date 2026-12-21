package dugsolutions.leaf.v35.game.di

import dugsolutions.leaf.v35.chronicle.ChronicleDecisionReasoningSink
import dugsolutions.leaf.v35.chronicle.GameChronicle
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.grove.di.GroveFactory
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.plant.GrovePlantResolver
import dugsolutions.leaf.v35.player.di.PlayerFactory
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.random.StrategySeedStreams
import dugsolutions.leaf.v35.player.decision.DecisionSeat
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.random.die.di.DieFactory
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundDeck
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.wisp.domain.WispCard

/**
 * Creates a complete isolated mutable Game graph.
 *
 * GameFactory itself may be application-wide because it retains only shared
 * catalog/factory dependencies. Every invocation creates fresh game state.
 */
class GameFactory(
    private val groveFactory: GroveFactory,
    private val roundCardManager: RoundCardManager,
    private val grovePlantResolver: GrovePlantResolver
) {
    operator fun invoke(
        config: GameConfig,
        randomizer: Randomizer = Randomizer.create(config.seed),
        exactRoundCards: List<RoundCard>? = null,
        exactWispCards: List<WispCard>? = null
    ): Game {
        val dieFactory =
            DieFactory(randomizer)

        dieFactory.config =
            config.dieConfig

        /*
         * PlayerFactory captures die creation and therefore this Game's
         * DieFactory/Randomizer. It is intentionally constructed per Game.
         */
        val playerFactory =
            PlayerFactory { sides ->
                dieFactory(sides)
            }

        val chronicle = GameChronicle()

        val players =
            config.playerDecisionFactories.mapIndexed { index, decisionFactory ->
                val playerId = PlayerId(index + 1)
                val strategyRandomizer =
                    StrategyRandomizer.create(
                        config.strategySeedForPlayer(index)
                    )
                val reasoningSink =
                    if (config.chronicleDetail || config.recordDecisionReasoning) {
                        ChronicleDecisionReasoningSink(
                            chronicle = chronicle,
                            playerId = playerId
                        )
                    } else {
                        DecisionReasoningSink.NONE
                    }

                val originalDecisions = decisionFactory.create(
                    strategyRandomizer = strategyRandomizer,
                    reasoningSink = reasoningSink
                )
                val experiment = config.decisionExperiment?.takeIf {
                    config.decisionExperimentSeats == null || index in config.decisionExperimentSeats
                }
                // The experiment's policy is built here, outside the seat, so it cannot honor per-seat settings.
                check(experiment == null || originalDecisions.seat === DecisionSeat.SHARED) {
                    "Seat ${index + 1} has its own Human Baseline settings; a decision experiment cannot be isolated " +
                        "to it. Run the experiment with shared settings."
                }
                val decisions = if (experiment == null) originalDecisions else originalDecisions.copy(
                    cultivationMain = dugsolutions.leaf.v35.player.decision.cultivation.ConfiguredCultivationMainPolicy(
                        learned = originalDecisions.cultivationMain,
                        scoring = config.humanScoring,
                        experiment = experiment,
                        randomizer = StrategyRandomizer.create(
                            config.strategySeedForPlayer(index, StrategySeedStreams.Purpose.SCORE_RANGES)
                        ),
                        reasoningSink = reasoningSink
                    )
                )
                playerFactory(id = playerId, decisions = decisions)
            }

        val resolvedPlantCards =
            grovePlantResolver.resolve(
                overrides = config.selectedPlantCards,
                randomizer = randomizer,
                plantValues = config.plantValues,
                gameMode = config.gameMode
            )

        val grove =
            groveFactory(
                selectedPlantCards =
                    resolvedPlantCards,
                randomizer =
                    randomizer,
                exactWispCards =
                    exactWispCards,
                sharedTokenStartingSupply =
                    config.sharedTokenStartingSupply,
                gameMode = config.gameMode,
                features = config.features
            )

        val roundDeck =
            RoundDeck(
                roundCardManager =
                    roundCardManager,
                randomizer =
                    randomizer
            )

        if (exactRoundCards != null) {
            require(exactRoundCards.size == config.roundSetup.totalRounds) {
                "Exact Round deck size must match configured total rounds: " +
                    "exact=${exactRoundCards.size}, configured=${config.roundSetup.totalRounds}"
            }
            roundDeck.setupExact(exactRoundCards)
        } else {
            setupRoundDeck(
                roundDeck = roundDeck,
                setup = config.roundSetup
            )
        }

        return Game(
            config = config,
            grove = grove,
            players = players,
            chronicle = chronicle,
            roundDeck = roundDeck,
            randomizer = randomizer,
            mechanicalIntervention = config.mechanicalInterventionFactory.create(),
            dieFactory = dieFactory
        )
    }

    private fun setupRoundDeck(
        roundDeck: RoundDeck,
        setup: GameRoundSetup
    ) {
        roundDeck.setup(setup.roundTypes)
    }
}
