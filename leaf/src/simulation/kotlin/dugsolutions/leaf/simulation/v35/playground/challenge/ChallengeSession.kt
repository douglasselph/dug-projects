package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.learning.cultivation.loadCultivationResearchCards
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.domain.PlantCard
import org.koin.dsl.koinApplication

/**
 * One application, card catalog and set of roster players for many challenge games in one JVM. Every challenge game
 * (run, replay, observation) is built here, so they cannot drift apart: the two seats' players, the mechanical and
 * strategy seeds and the roster's mode, everything else at the Full defaults. The finished [Game] keeps its
 * chronicle, which observation reads after the game; nothing is added to the game itself.
 */
class ChallengeSession(roster: ReferenceRoster) : AutoCloseable {
    private val application = koinApplication { modules(appModules) }
    private val mode = GameMode.valueOf(roster.mode)
    private val profiles = roster.members.associate { it.name to it.profile.decisionFactory }
    private val factory: GameFactory
    private val runner: GameRunner

    /** The loaded Plant catalog by card name. */
    val plants: Map<String, PlantCard>

    init {
        val koin = application.koin
        loadCultivationResearchCards(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
        factory = koin.get()
        runner = koin.get()
        plants = koin.get<PlantCardManager>().getAllCards().cards.associateBy { it.name }
    }

    class Played(val game: Game, val summary: GameSummary)

    fun play(game: ScheduledGame): Played {
        val played = factory(GameConfig(
            playerDecisionFactories = listOf(profiles.getValue(game.seat1), profiles.getValue(game.seat2)),
            seed = game.mechanicalSeed,
            strategySeed = game.strategySeed,
            gameMode = mode
        ))
        return Played(played, GameSummaryExtractor.extract(played, runner.run(played)))
    }

    override fun close() = application.close()
}
