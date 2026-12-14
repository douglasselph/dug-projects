package dugsolutions.leaf.v35.wisp

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WispCardRegistryTest {

    private lateinit var registry: WispCardRegistry

    @BeforeEach
    fun setup() {
        registry = WispCardRegistry(GameEffectConverter())
    }

    @Test
    fun loadFromCsv_loadsAllWispDefinitions() {
        // Act
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        // Assert
        assertEquals(12, registry.getAllCards().size)
    }

    @Test
    fun loadFromCsv_parsesWispCardFieldsAndEffect() {
        // Act
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        // Assert
        val card = assertNotNull(registry.getCard("Wisp_Award_VP"))
        assertEquals(2, card.quantity)
        assertEquals("Wisp of Honor", card.title)
        assertEquals(2, card.count)
        assertEquals(GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP, card.effect)
        assertEquals("{{ images.wisp_bg.url }}", card.lineIcons)
        assertEquals(80, card.lineIconsHeight)
        assertEquals("{{ images.victory_victory.url }}", card.vpIcon)
        assertEquals("{{ images.cloud_honor.url }}", card.mainBackdrop)
        assertEquals(2, card.endGameVp)
    }

    @Test
    fun loadFromCsv_parsesAllWispEndGameVpValues() {
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        assertEquals(3, assertNotNull(registry.getCard("Wisp_Award_VP2")).endGameVp)
        assertEquals(1, assertNotNull(registry.getCard("Wisp_Gain_Critters")).endGameVp)
        assertEquals(0, assertNotNull(registry.getCard("Wisp_Quake")).endGameVp)
        assertEquals(1, assertNotNull(registry.getCard("Wisps_Last_Word")).endGameVp)
    }

    @Test
    fun getCard_whenCaseAndWhitespaceDiffer_returnsCard() {
        // Arrange
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        // Act
        val result = registry.getCard("  WISP_AWARD_VP  ")

        // Assert
        assertEquals("Wisp_Award_VP", result?.name)
    }

    @Test
    fun getCard_whenNameDoesNotExist_returnsNull() {
        // Arrange
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        // Act
        val result = registry.getCard("Not_A_Wisp")

        // Assert
        assertNull(result)
    }

    @Test
    fun loadFromCsv_whenSameFileLoadedTwice_rejectsDuplicateNames() {
        // Arrange
        val file = CardDataFiles.dataPath(CardDataFiles.WISP_LIST)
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
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        // Act
        registry.clear()

        // Assert
        assertEquals(emptyList(), registry.getAllCards())
    }

    @Test
    fun loadFromCsv_parsesCurrentWispDeckAndTimingMetadata() {
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))

        val quake = assertNotNull(registry.getCard("Wisp_Quake"))
        val resolve = assertNotNull(registry.getCard("Wisps_Last_Word"))
        val pollenTheft = assertNotNull(registry.getCard("Wisp_Swap_Die"))

        assertEquals(1, quake.quantity)
        assertEquals(GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE, quake.effect)
        assertEquals(0, quake.count)
        assertEquals(0, quake.lineIconsHeight)
        assertEquals("{{ images.cloud_honor.url }}", quake.mainBackdrop)
        assertEquals(false, quake.playImmediately)
        assertEquals(false, quake.battleOnly)
        assertEquals("Wisp's Last Word", resolve.title)
        assertEquals(2, resolve.quantity)
        assertEquals(GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW, resolve.effect)
        assertEquals(true, resolve.battleOnly)
        assertEquals(true, pollenTheft.battleOnly)
        assertNull(registry.getCard("Wisp_Reckoning"))
    }

}
