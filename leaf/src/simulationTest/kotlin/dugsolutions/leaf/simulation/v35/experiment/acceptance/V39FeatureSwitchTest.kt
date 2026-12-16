package dugsolutions.leaf.simulation.v35.experiment.acceptance

import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameFeatures
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.TestInstance
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * R-06: each v39 feature switched off on its own in Full games, with everything else matched.
 * The feature never appears; the other features still do; default switches change nothing.
 * Not balance evidence.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class V39FeatureSwitchTest {
    companion object {
        private val FULL = GameFeatures.of(GameMode.FULL)
        private val SWITCHED_OFF = mapOf(
            "wisps" to FULL.copy(wisps = false, wispquake = false),
            "butterflies" to FULL.copy(butterflies = false),
            "growthPops" to FULL.copy(growthPops = false),
            "wispquake" to FULL.copy(wispquake = false)
        )
        private val PLAYERS = listOf(2, 4)
        private val POLICIES = listOf("human-baseline", "mechanical-control")
        private const val SEEDS = 3
        private const val SEED = 20261216600L
    }

    private data class Seen(val wispsGained: Int, val butterfliesHeld: Int, val growthPops: Int, val quakes: Int)

    private lateinit var application: KoinApplication
    private lateinit var factory: GameFactory
    private lateinit var runner: GameRunner

    @BeforeAll
    fun load() {
        application = koinApplication { modules(appModules) }
        val koin = application.koin
        val plants = koin.get<PlantCardRegistry>().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }
        val wisps = koin.get<WispCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)) }
        val rounds = koin.get<RoundCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)) }
        koin.get<PlantCardManager>().loadCards(plants)
        koin.get<WispCardManager>().loadCards(wisps)
        koin.get<RoundCardManager>().loadCards(rounds)
        factory = koin.get()
        runner = koin.get()
    }

    @AfterAll
    fun close() = application.close()

    private fun config(mode: GameMode, players: Int, policy: String, seed: Int, features: GameFeatures?) = GameConfig(
        playerDecisionFactories = List(players) {
            if (policy == "human-baseline") PlayerDecisionFactory.humanBaseline() else PlayerDecisionFactory.mechanicalControl()
        },
        roundSetup = GameRoundSetup.standard(),
        battleStructure = BattleStructure.THREE_ENGAGEMENTS,
        gameMode = mode,
        seed = SEED + 101L * players + (if (policy == "human-baseline") 0 else 7) + seed,
        strategySeed = SEED + 5_000L + 101L * players + seed,
        researchFeatures = features
    )

    private fun play(config: GameConfig): Pair<Game, Seen> {
        val game = factory(config)
        runner.run(game)
        assertTrue(game.isComplete)
        val entries = game.chronicle.entries
        return game to Seen(
            wispsGained = entries.count { it is GameEntry.WispAcquired },
            butterfliesHeld = game.players.sumOf { it.butterflies.size },
            growthPops = entries.count { it is GameEntry.GrowthPop },
            quakes = entries.count {
                it is GameEntry.EffectResolved && it.sourceKind == EffectSourceKind.WISP && it.sourceName == "Wisp_Quake"
            }
        )
    }

    private fun total(seen: List<Seen>) = Seen(seen.sumOf { it.wispsGained }, seen.sumOf { it.butterfliesHeld },
        seen.sumOf { it.growthPops }, seen.sumOf { it.quakes })

    @TestFactory
    fun defaultSwitchesChangeNothing(): List<DynamicTest> = GameMode.entries.flatMap { mode ->
        POLICIES.map { policy ->
            DynamicTest.dynamicTest("$mode / $policy") {
                val (plain, _) = play(config(mode, 2, policy, 0, null))
                val (explicit, _) = play(config(mode, 2, policy, 0, GameFeatures.of(mode)))
                assertEquals(plain.chronicle.entries, explicit.chronicle.entries, "$mode: explicit default switches changed the game")
            }
        }
    }

    @TestFactory
    fun eachFeatureSwitchedOffAlone(): List<DynamicTest> {
        val baseline by lazy { gather(null) }
        return SWITCHED_OFF.map { (name, features) ->
            DynamicTest.dynamicTest("$name off") {
                val on = baseline
                val off = gather(features)
                println("V39_FEATURE_SWITCH,off=$name,games=${PLAYERS.size * POLICIES.size * SEEDS},on=$on,off=$off")
                when (name) {
                    "wisps" -> {
                        assertTrue(on.wispsGained > 0 && on.quakes > 0, "Default games must exercise Wisps and Wispquake: $on")
                        assertEquals(0, off.wispsGained); assertEquals(0, off.quakes)
                    }
                    "butterflies" -> {
                        assertTrue(on.butterfliesHeld > 0, "Default games must exercise Butterflies: $on")
                        assertEquals(0, off.butterfliesHeld)
                    }
                    "growthPops" -> {
                        assertTrue(on.growthPops > 0, "Default games must exercise Growth Pops: $on")
                        assertEquals(0, off.growthPops)
                    }
                    "wispquake" -> {
                        assertTrue(on.quakes > 0, "Default games must fire Wispquake: $on")
                        assertEquals(0, off.quakes)
                        assertTrue(off.wispsGained > 0, "Wisps must stay in play without Wispquake")
                    }
                }
                // Every other feature is still in play.
                if (name != "wisps" && name != "wispquake") assertTrue(off.wispsGained > 0 && off.quakes > 0, "$name off removed Wisps")
                // Butterflies are gained only from Pollinating Wisps or Alluring Nectar, so with Wisps off they
                // stay in the Grove but are rarely gained; gather() checks the Grove supply instead.
                if (name != "butterflies" && name != "wisps") assertTrue(off.butterfliesHeld > 0, "$name off removed Butterflies")
                if (name != "growthPops") assertTrue(off.growthPops > 0, "$name off removed Growth Pops")
            }
        }
    }

    private fun gather(features: GameFeatures?): Seen = total(PLAYERS.flatMap { players ->
        POLICIES.flatMap { policy ->
            (0 until SEEDS).map { seed ->
                val (game, seen) = play(config(GameMode.FULL, players, policy, seed, features))
                features?.let { f ->
                    if (!f.wisps) assertEquals(0, game.grove.wispDeck.remaining + game.players.sumOf { it.wisps.cards.cards.size })
                    if (!f.butterflies) assertEquals(0, game.grove.butterflies.size)
                    else assertEquals(4, game.grove.butterflies.size + game.players.sumOf { it.butterflies.size },
                        "Butterflies must stay in play when only another feature is off")
                    if (!f.growthPops) assertTrue(game.grove.startingGrowthPops.isEmpty())
                }
                seen
            }
        }
    })
}
