package dugsolutions.leaf.v35.plant

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.effect.GameEffectDecisionRequirements
import dugsolutions.leaf.v35.player.decision.learned.cultivation.support.LearnedCultivationSupportCatalog
import dugsolutions.leaf.v35.player.decision.learned.cultivation.support.LearnedCultivationSupportWeights
import dugsolutions.leaf.v35.player.decision.learned.plant.LearnedPlantEffectCatalog
import dugsolutions.leaf.v35.player.decision.learned.plant.LearnedPlantEffectWeights
import dugsolutions.leaf.v35.player.decision.learned.wisp.LearnedWispPlayCatalog
import dugsolutions.leaf.v35.player.decision.learned.wisp.LearnedWispPlayWeights
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OfficialCardSourceTest {
    @Test
    fun `official cards load without research overrides and pending Plants reject legacy scorers`() {
        val registry = PlantCardRegistry()
        registry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
            CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)
        )
        assertEquals(36, registry.getAllCards().size)
        assertEquals(PlantScoringRule.Fixed(1), registry.getCard("Vine_07_04")?.scoringRule)
        val scorers = HumanBaselineCardScorerRegistry()
        val plants = registry.getAllCards()
        val keys = LearnedPlantEffectCatalog.prepare(LearnedPlantEffectWeights.zeros(), plants).namedWeights()
        for (kind in listOf("TRANSPLANT", "SHIFT", "DRAW_OR_VINE")) {
            assertEquals(0.0, keys[LearnedPlantEffectWeights.decisionFeature(kind)])
        }
        val support = LearnedCultivationSupportCatalog.namedFeatureKeys(plants)
        assertTrue(LearnedCultivationSupportWeights.actionEffectFeature("GROWTH_POP", GameEffect.GAIN_SUNLIGHT_TOKEN) in support)
        for (card in plants) {
            assertNotNull(GameEffectDecisionRequirements.forEffect(card.effect), card.name)
            assertTrue(LearnedPlantEffectWeights.plantFeature(card.name) in keys)
            assertTrue(!card.name.startsWith("zFlower_"))
            assertEquals(card.name, assertNotNull(registry.getCard(card.name)).name)
            if (card.effect in dugsolutions.leaf.v35.effect.CardEffectReadiness.pending) {
                kotlin.test.assertFailsWith<IllegalArgumentException> { scorers.forPlant(card) }
            } else {
                assertNotNull(scorers.findByName(card.name), card.name)
                assertEquals(card.effect, scorers.forPlant(card).effect, card.name)
            }
        }
        assertEquals(
            registry.getCard("Flower_14_04"),
            registry.getCard("zFlower_14_04")
        )
        assertEquals(GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT, registry.getCard("Root_07_02")?.effect)
        assertEquals(GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY, registry.getCard("Root_07_03")?.effect)
        assertEquals(GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S, registry.getCard("Flower_14_04")?.effect)
        assertEquals(GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE, registry.getCard("Flower_11_03")?.effect)
        assertEquals(GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE, registry.getCard("Flower_17_03")?.effect)
    }

    @Test
    fun `official Wisps and Rounds load`() {
        val converter = GameEffectConverter()
        val wisps = WispCardRegistry(converter)
        wisps.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
        assertEquals(12, wisps.getAllCards().size)
        val scorers = HumanBaselineCardScorerRegistry()
        val keys = LearnedWispPlayCatalog.prepare(LearnedWispPlayWeights.zeros(), wisps.getAllCards()).namedWeights()
        wisps.getAllCards().forEach { card ->
            assertEquals(card.count > 0, LearnedWispPlayWeights.wispFeature(card.name) in keys, card.name)
            assertNotNull(GameEffectDecisionRequirements.forEffect(card.effect), card.name)
            assertTrue(scorers.forWisp(card) in scorers.forEffect(card.effect), card.name)
        }
        val rounds = RoundCardRegistry(converter)
        rounds.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        assertEquals(12, rounds.getAllCards().size)
        rounds.getAllCards().forEach { card ->
            for (slot in listOf(card.firstEffect, card.secondEffect)) {
                assertNotNull(GameEffectDecisionRequirements.forEffect(slot.effect), card.name)
            }
        }
        assertEquals(GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP, wisps.getCard("Wisp_Award_VP")?.effect)
        assertEquals(GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR, wisps.getCard("Wisp_Award_VP2")?.effect)
        assertEquals(GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW, wisps.getCard("Wisps_Last_Word")?.effect)
        assertEquals(GameEffect.GAIN_UP_TO_D12_TO_DISCARD, rounds.getCard("Battle_Surge_Bath")?.firstEffect?.effect)
        assertEquals(GameEffect.GAIN_UP_TO_D10_TO_DISCARD, rounds.getCard("Battle_Swell_Bloom")?.firstEffect?.effect)
    }
}
