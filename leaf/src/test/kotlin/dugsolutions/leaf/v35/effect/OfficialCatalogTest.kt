package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OfficialCatalogTest {
    private val converter = GameEffectConverter()

    @Test
    fun definitionsAndPhysicalCopiesAreDistinct() {
        val plants = PlantCardRegistry(converter).apply {
            loadFromCsv(
                CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)
            )
        }.getAllCards()
        for (type in PlantType.entries) {
            val group = plants.filter { it.type == type }
            assertEquals(12, group.size, type.name)
            assertEquals(72, group.sumOf { it.quantity })
        }
        val wisps = WispCardRegistry(converter).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
        }.getAllCards()
        assertEquals(12, wisps.size)
        assertEquals(33, wisps.sumOf { it.quantity })
        assertEquals(32, wisps.sumOf { it.count })
        assertEquals("Wisp_Quake", wisps.single { it.count == 0 }.name)
        val rounds = RoundCardRegistry(converter).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        }.getAllCards()
        for (type in RoundCardType.entries) {
            val group = rounds.filter { it.type == type }
            assertEquals(6, group.size)
            assertEquals(if (type == RoundCardType.BATTLE) 6 else 12, group.sumOf { it.quantity })
        }
        val slots = plants.map { it.effect } + wisps.map { it.effect } +
            rounds.flatMap { listOf(it.firstEffect.effect, it.secondEffect.effect) }
        assertEquals(72, slots.size)
        assertEquals(60, slots.toSet().size)
        val executor = DefaultGameEffectExecutor()
        assertEquals(CardEffectReadiness.pending, slots.filterNot { executor.supports(it) }.toSet())
        slots.forEach { assertTrue(GameEffectDecisionRequirements.forEffect(it) != null, it.name) }
    }

    @Test
    fun reusedRootIdsCannotDispatchOldScorers() {
        val registry = PlantCardRegistry()
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST))
        val scorers = HumanBaselineCardScorerRegistry()
        val kindred = requireNotNull(registry.getCard("Root_07_04"))
        assertEquals(GameEffect.SET_DIE_TO_MATCH_ANOTHER, scorers.forPlant(kindred).effect)
        val transplant = requireNotNull(registry.getCard("Root_07_03"))
        assertEquals(GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY, scorers.forPlant(transplant).effect)
    }

    @Test
    fun invalidInputsFailClosed(@TempDir directory: File) {
        fun invalid(name: String, old: String, replacement: String, load: (String) -> Unit) {
            val text = File(CardDataFiles.dataPath(name)).readText()
            assertTrue(old in text, old)
            val file = File(directory, name)
            file.writeText(text.replaceFirst(old, replacement))
            assertFailsWith<IllegalArgumentException> { load(file.path) }
        }
        val wisp = CardDataFiles.WISP_LIST
        invalid(wisp, "Wispquake,0,", "Wispquake,1,") { WispCardRegistry(converter).loadFromCsv(it) }
        invalid(wisp, "Wisp of Honor,2,", "Wisp of Honor,0,") { WispCardRegistry(converter).loadFromCsv(it) }
        invalid(CardDataFiles.VF_CARD_LIST, "victory_per_flower2", "unknown_vp") {
            PlantCardRegistry().loadFromCsv(it)
        }
        invalid(CardDataFiles.ROOT_CARD_LIST, "Raise x2 one die.", "Unrecognized new action.") {
            PlantCardRegistry().loadFromCsv(it)
        }
        invalid(CardDataFiles.ROUND_CARD_LIST, "1,Battle_Barkskin", "2,Battle_Barkskin") {
            RoundCardRegistry(converter).loadFromCsv(it)
        }
    }
}
