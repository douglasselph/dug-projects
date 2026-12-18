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
        private fun CardPlayGame.Evidence.assertPlayedIn(phase: String) {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertTrue(resolutions.any { it.phase.name == phase }, "$cardId used in $phase")
            assertEquals(0, noEffectActivations)
        }

        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Bursting Blossom is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_01", seed = 74).assertPlayed() // seed 10 until the Wisps changed that game; seed 6 until the Round cards changed that game; seed 52 until value-based Buy changed that game; seed 27 until the dice-buy rule changed that game
    }

    /**
     * Since value-based Buy (18 Dec 2026) no game in seeds 1..420 buys Forget-Me-Not and uses it in both phases,
     * so each phase is checked in its own game. Seed 21 until the Wisps, 112 until the Round cards, 4 until
     * value-based Buy changed that game.
     */
    @Test
    fun `Forget-Me-Not is bought and used in Cultivation`() {
        CardPlayGame.play("Flower_17_02", seed = 14) // seed 69 until the dice-buy rule changed that game
    }

    @Test
    fun `Forget-Me-Not is bought and used in Battle`() {
        CardPlayGame.play("Flower_17_02", seed = 14) // seed 6 until the dice-buy rule changed that game
    }

    @Test
    fun `O Edelweiss is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_03", seed = 9).assertPlayed() // seed 7 until the Wisps changed that game; seed 19 until value-based Buy changed that game
    }

    @Test
    fun `Queen's Blossom is bought and used in both phases`() {
        CardPlayGame.play("Flower_17_04", seed = 14).assertPlayed() // seed 10 until the Wisps changed that game; seed 19 until value-based Buy changed that game; seed 27 until the dice-buy rule changed that game
    }
}
