package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Real official CSV -> converter -> executable identity -> Human Baseline scorer. */
class RevisedRaiseCatalogIntegrationTest {
    @Test
    fun currentCsvIdentitiesAndScorersAgreeWithoutReusingOldEffects() {
        val plants = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }
        val scorers = HumanBaselineCardScorerRegistry()
        val executor = DefaultGameEffectExecutor()
        val expected = mapOf(
            "Vine_07_04" to Triple("Vine Yield", 7, GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS),
            "Vine_11_02" to Triple("Berry Tasty", 11, GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT),
            "Vine_11_03" to Triple("Rise and Vine", 11, GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT),
            "Flower_11_02" to Triple("Bloom Backbone", 11, GameEffect.RAISE_ALL_TWO_PER_FLOWER)
        )
        for ((id, spec) in expected) {
            val card = assertNotNull(plants.getCard(id))
            assertEquals(spec.first, card.title, id)
            assertEquals(spec.second, card.cost, id)
            assertEquals(spec.third, card.effect, id)
            assertTrue(card.effect in CardEffectReadiness.pending, id)
            assertFalse(executor.supports(card.effect), id)
            kotlin.test.assertFailsWith<IllegalArgumentException> { scorers.forPlant(card) }
            assertNotNull(GameEffectDecisionRequirements.forEffect(card.effect), id)
        }
        assertEquals(PlantScoringRule.Fixed(1), plants.getCard("Vine_07_04")?.scoringRule)
        assertEquals(PlantScoringRule.Fixed(3), plants.getCard("Vine_11_02")?.scoringRule)
        assertEquals(PlantScoringRule.Fixed(2), plants.getCard("Vine_11_03")?.scoringRule)
        assertEquals(PlantScoringRule.PerGraftedFlower, plants.getCard("Flower_11_02")?.scoringRule)

        // The new Saplink Trellis effect has a separate executable identity;
        // it is not the old single-die Raise applied twice.
        val saplink = assertNotNull(plants.getCard("Vine_09_03"))
        assertEquals("Saplink Trellis", saplink.title)
        assertEquals(GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE, saplink.effect)
        assertEquals(saplink.effect, scorers.forPlant(saplink).effect)
        assertFalse(saplink.effect in CardEffectReadiness.pending)
        assertTrue(executor.supports(saplink.effect))
        assertNotNull(GameEffectDecisionRequirements.forEffect(saplink.effect))
    }
}
