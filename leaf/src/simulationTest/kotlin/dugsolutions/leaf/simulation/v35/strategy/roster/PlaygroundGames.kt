package dugsolutions.leaf.simulation.v35.strategy.roster

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameConfig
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
import org.koin.dsl.koinApplication

/** Plays one game per call in a fresh application, recording scored decision reasoning in the chronicle. */
object PlaygroundGames {
    class Played(val chronicle: String, val summary: GameSummary) {
        val lines: List<String> get() = chronicle.lines()
    }

    fun play(seats: List<PlayerDecisionFactory>, seed: Long, mode: GameMode = GameMode.FULL): Played {
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            val plants = koin.get<PlantCardRegistry>().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                    CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
            }
            val wisps = koin.get<WispCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)) }
            val rounds = koin.get<RoundCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)) }
            koin.get<PlantCardManager>().loadCards(plants)
            koin.get<WispCardManager>().loadCards(wisps)
            koin.get<RoundCardManager>().loadCards(rounds)
            val config = GameConfig(
                playerDecisionFactories = seats,
                roundSetup = GameRoundSetup.standard(),
                battleStructure = BattleStructure.THREE_ENGAGEMENTS,
                seed = seed,
                strategySeed = seed + 10_000L,
                gameMode = mode,
                recordDecisionReasoning = true
            )
            val game = koin.get<GameFactory>()(config)
            val result = koin.get<GameRunner>().run(game)
            return Played(ChronicleTextRenderer.render(game.chronicle.entries, detail = true),
                GameSummaryExtractor.extract(game, result))
        } finally {
            application.close()
        }
    }
}
