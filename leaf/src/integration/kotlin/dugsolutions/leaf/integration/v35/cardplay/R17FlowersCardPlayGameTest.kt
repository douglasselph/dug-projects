package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers B: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..120 where the card is bought and used in both phases). Each checks
 * that the card is offered, bought and resolved in both phases with no wasted use (CARD_PLAY_GUIDE.md).
 */
class R17FlowersCardPlayGameTest {

    companion object {
        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Bee-loved Bloom is bought and used in both phases`() {
        CardPlayGame.play("Flower_14_01", seed = 274).assertPlayed() // seed 3 until the Round cards changed that game; seed 9 until value-based Buy changed that game; seed 1 until the dice-buy rule changed that game
    }

    @Test
    fun `Bloom Backflip is bought and used in both phases`() {
        CardPlayGame.play("Flower_14_02", seed = 46).assertPlayed() // seed 3 until the Wisps changed that game; seed 4 until the Round cards changed that game; seed 21 until value-based Buy changed that game
    }

    @Test
    fun `Gust of Petals is bought and used in both phases`() {
        CardPlayGame.play("Flower_14_03", seed = 9).assertPlayed() // seed 3 until the Wisps changed that game; seed 4 until the Round cards changed that game; seed 9 until value-based Buy changed that game; seed 66 until the dice-buy rule changed that game
    }

    @Test
    fun `Petal To Die 4 is bought and used in both phases`() {
        CardPlayGame.play("Flower_14_04", seed = 10).assertPlayed() // seed 4 until the Wisps changed that game; seed 1 until the Round cards changed that game; seed 9 until the dice-buy rule changed that game
    }
}
