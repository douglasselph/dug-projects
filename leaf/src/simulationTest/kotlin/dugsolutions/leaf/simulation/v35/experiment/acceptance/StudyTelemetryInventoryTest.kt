package dugsolutions.leaf.simulation.v35.experiment.acceptance

import dugsolutions.leaf.simulation.v35.experiment.baseline.loadCatalogs
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.FirstGameDefault
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What an ordinary finished game already records about each step from "available" to "realized" (Playground PG-08).
 * Backs doc/playground/STUDY_PATH_INVENTORY.md: a step listed there as recorded must occur here, and a step listed
 * as missing must stay absent until its task adds it.
 */
class StudyTelemetryInventoryTest {
    companion object {
        private const val GAMES = 4
        private const val SEED = 20261222800L
    }

    private fun games(): List<List<GameEntry>> {
        val app = koinApplication { modules(appModules) }
        try {
            val koin = app.koin
            loadCatalogs(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val plants = koin.get<PlantCardManager>()
            val grove = FirstGameDefault.PLANT_NAMES.map { requireNotNull(plants.getCard(it)) }
            return (0 until GAMES).map { i ->
                val game = koin.get<GameFactory>()(GameConfig(
                    selectedPlantCards = grove,
                    playerDecisionFactories = List(2) { PlayerDecisionFactory.humanBaseline() },
                    seed = SEED + i, strategySeed = SEED + 1_000 + i
                ))
                koin.get<GameRunner>().run(game)
                game.chronicle.entries.toList()
            }
        } finally {
            app.close()
        }
    }

    @Test fun `ordinary games record availability, opportunity, selection and realized effect`() {
        val entries = games().flatten()
        val buys = entries.filterIsInstance<GameEntry.BuyDecision>()
        val mains = entries.filterIsInstance<GameEntry.RoundEffectChoice>()
        val supports = entries.filterIsInstance<GameEntry.CultivationSupportDecision>()
        val wisps = entries.filterIsInstance<GameEntry.WispPlayDecision>()
        val steps = linkedMapOf(
            "Plant in stock at a Buy" to buys.sumOf { it.plants.size },
            "Plant legal to buy" to buys.sumOf { b -> b.plants.count { it.legal } },
            "Plant bought" to entries.count { it is GameEntry.Purchase && it.kind.name == "PLANT" },
            "Plant legal to activate, Cultivation" to mains.filter { it.phase == ChroniclePhase.CULTIVATION }.sumOf { it.legalPlantCardNames.size },
            "Plant activation selected, Cultivation" to mains.count { it.selectedPlantCardName != null },
            "Plant activated as a Main Action, Battle" to entries.count { it is GameEntry.MainAction &&
                it.phase == ChroniclePhase.BATTLE && it.action.name == "ACTIVATE_PLANT" },
            "Plant effect resolved" to entries.count { it is GameEntry.EffectResolved && it.sourceKind == EffectSourceKind.PLANT },
            "Growth Pop legal, Cultivation" to supports.sumOf { s -> s.legalActionIds.count { "GROWTH_POP:" in it } },
            "Butterfly state" to entries.count { it is GameEntry.ButterflyState },
            "Growth Pop awarded or used" to entries.count { it is GameEntry.GrowthPop },
            "Wisp legal to play" to wisps.sumOf { it.legalWispNames.size },
            "Wisp played" to wisps.count { it.selectedWispName != null },
            "Round effect opportunity, Cultivation" to entries.count { it is GameEntry.RoundEffectOpportunity }
        )
        steps.forEach { (step, count) -> println("STUDY_TELEMETRY,$step,$count") }
        steps.forEach { (step, count) -> assertTrue(count > 0, "$step was not recorded in $GAMES games") }
    }

    @Test fun `steps recorded as missing are still missing`() {
        val entries = games().flatten()
        assertEquals(0, entries.count { it is GameEntry.DecisionReasoning }, "scored alternatives are opt-in")
        // Three Engagements chooses through ThreeEngagementBattle, which records none of the legal choices.
        val battle = ChroniclePhase.BATTLE
        assertEquals(0, entries.count { it is GameEntry.RoundEffectChoice && it.phase == battle }, "Battle Main choices")
        assertEquals(0, entries.count { it is GameEntry.RoundEffectOpportunity && it.phase == battle }, "Battle Round effects")
        assertEquals(0, entries.count { it is GameEntry.WispPlayDecision && it.phase == battle }, "Battle Wisp choices")
        assertEquals(0, entries.count { it is GameEntry.SunlightSupportOpportunity }, "Battle Sunlight choices")
        assertEquals(0, entries.filterIsInstance<GameEntry.WispPlayDecision>()
            .count { d -> d.legalWispNames.any { "Quake" in it } }, "Wispquake is an event, not a play")
    }
}
