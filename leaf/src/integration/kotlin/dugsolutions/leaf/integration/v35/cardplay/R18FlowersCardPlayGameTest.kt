package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers C: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..120 where the card is bought and used in both phases). Each checks
 * that the card is offered, bought and resolved in both phases with no wasted use (CARD_PLAY_GUIDE.md).
 */
class R18FlowersCardPlayGameTest {

    companion object {
        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Bursting Blossom is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_01", seed = 52).assertPlayed() // seed 10 until the Wisps changed that game; seed 6 until the Round cards changed that game
    }

    @Test
    fun `Forget-Me-Not is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_02", seed = 4).assertPlayed() // seed 21 until the Wisps changed that game; seed 112 until the Round cards changed that game
    }

    @Test
    fun `O Edelweiss is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_03", seed = 19).assertPlayed() // seed 7 until the Wisps changed that game
    }

    @Test
    fun `Queen's Blossom is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_04", seed = 19).assertPlayed() // seed 10 until the Wisps changed that game
    }
}
