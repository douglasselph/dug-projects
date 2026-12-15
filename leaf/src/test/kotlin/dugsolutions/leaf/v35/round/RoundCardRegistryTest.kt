package dugsolutions.leaf.v35.round

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RoundCardRegistryTest {

    private lateinit var registry: RoundCardRegistry

    @BeforeEach
    fun setup() {
        registry = RoundCardRegistry(GameEffectConverter())
    }

    @Test
    fun loadFromCsv_loadsAllRoundDefinitions() {
        // Act
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Assert
        assertEquals(12, registry.getAllCards().size)
    }

    @Test
    fun currentCatalogContainsOnlyApprovedPairsAndAllSlotsAreExecutableRoutes() {
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        val battle = setOf("Barkskin_Swish", "Bubble_Burrow", "Surge_Bath", "Surge_Sunsoak",
            "Swell_Bloom", "Swell_Endure")
        val cultivation = setOf("Compost_Mulch", "Sunlight_Compost", "Sunlight_Mulch",
            "Sunlight_Water", "Water_Compost", "Water_Mulch")
        val expected = battle.map { "Battle_$it" } + cultivation.map { "Resource_$it" }
        assertEquals(expected.toSet(), registry.getAllCards().map { it.name }.toSet())
        val executor = dugsolutions.leaf.v35.effect.DefaultGameEffectExecutor()
        for (id in expected) {
            val card = assertNotNull(registry.getCard(id))
            val slots = listOf(card.firstEffect, card.secondEffect)
            assertEquals(id.split('_').drop(1), slots.map { it.title })
            assertEquals(if (id.startsWith("Battle_")) 1 else 2, card.quantity)
            for (slot in slots) {
                kotlin.test.assertTrue(executor.supports(slot.effect), "$id ${slot.title}")
                assertNotNull(dugsolutions.leaf.v35.effect.GameEffectDecisionRequirements.forEffect(slot.effect))
            }
        }
    }

    @Test
    fun loadFromCsv_parsesBothEffectsAndPresentationFields() {
        // Act
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Assert
        val card = assertNotNull(registry.getCard("Battle_Barkskin_Swish"))
        assertEquals(1, card.quantity)
        assertEquals(RoundCardType.BATTLE, card.type)
        assertEquals("{{ images.battle_transition_back.url }}", card.backImage)

        assertEquals("Barkskin", card.firstEffect.title)
        assertEquals("a30000", card.firstEffect.backgroundColor)
        assertEquals("f8f5f2", card.firstEffect.textColor)
        assertEquals("{{ images.turn_surge_flower.url }}", card.firstEffect.image)
        assertNull(card.firstEffect.icon)
        assertEquals(GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS, card.firstEffect.effect)

        assertEquals("Swish", card.secondEffect.title)
        assertEquals("7a0000", card.secondEffect.backgroundColor)
        assertEquals("#f8f5f2", card.secondEffect.textColor)
        assertEquals("{{ images.turn_surge_D12.url }}", card.secondEffect.image)
        assertNull(card.secondEffect.icon)
        assertEquals(GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND, card.secondEffect.effect)
    }

    @Test
    fun loadFromCsv_parsesCultivationTypeAndQuantity() {
        // Act
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Assert
        val card = assertNotNull(registry.getCard("Resource_Water_Mulch"))
        assertEquals(2, card.quantity)
        assertEquals(RoundCardType.CULTIVATION, card.type)
        assertEquals(GameEffect.GAIN_WATER_TOKEN, card.firstEffect.effect)
        assertEquals(GameEffect.MULCH_DIE_FROM_HAND, card.secondEffect.effect)
    }

    @Test
    fun loadFromCsv_parsesCurrentSimpleBattleRoundEffects() {
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        val surge = assertNotNull(registry.getCard("Battle_Surge_Bath"))
        assertEquals(GameEffect.GAIN_UP_TO_D12_TO_DISCARD, surge.firstEffect.effect)

        val swell = assertNotNull(registry.getCard("Battle_Swell_Bloom"))
        assertEquals(GameEffect.GAIN_UP_TO_D10_TO_DISCARD, swell.firstEffect.effect)

        val bath = assertNotNull(registry.getCard("Battle_Surge_Bath"))
        assertEquals(GameEffect.GAIN_WATER_TOKEN, bath.secondEffect.effect)

        val flow = assertNotNull(registry.getCard("Battle_Bubble_Burrow"))
        assertEquals(GameEffect.UPGRADE_DISCARD_IN_PLACE, flow.firstEffect.effect)
    }

    @Test
    fun getCard_whenCaseAndWhitespaceDiffer_returnsCard() {
        // Arrange
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Act
        val result = registry.getCard("  BATTLE_BARKSKIN_SWISH  ")

        // Assert
        assertEquals("Battle_Barkskin_Swish", result?.name)
    }

    @Test
    fun getCard_whenNameDoesNotExist_returnsNull() {
        // Arrange
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Act
        val result = registry.getCard("Not_A_Round_Card")

        // Assert
        assertNull(result)
    }

    @Test
    fun loadFromCsv_whenSameFileLoadedTwice_rejectsDuplicateNames() {
        // Arrange
        val file = CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)
        registry.loadFromCsv(file)

        // Act / Assert
        assertFailsWith<IllegalArgumentException> {
            registry.loadFromCsv(file)
        }
    }

    @Test
    fun loadFromCsv_whenFileDoesNotExist_throws() {
        // Act / Assert
        assertFailsWith<IllegalArgumentException> {
            registry.loadFromCsv("data/v35/does-not-exist.csv")
        }
    }

    @Test
    fun clear_removesAllCards() {
        // Arrange
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))

        // Act
        registry.clear()

        // Assert
        assertEquals(emptyList(), registry.getAllCards())
    }

}
