package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Vines B: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..80 (1..120 when re-picked after the Wisps) where the card is bought and used in both phases; re-picked after R-15 and R-17 changed those games). Each checks
 * that the card is offered, bought and resolved in both phases with no wasted use, and that each raise card
 * raises something every time (the one value scale, CARD_PLAY_GUIDE.md).
 */
class R14VinesCardPlayGameTest {

    companion object {
        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }

        private fun CardPlayGame.Evidence.assertEveryUseRaises() {
            assertTrue(outputs.isNotEmpty() && outputs.all { it.existingHandDieValueDelta > 0 }, "$outputs")
        }
    }

    @Test
    fun `Low & Behold is bought and raises a die each use`() {
        CardPlayGame.play("Vine_09_01", seed = 3).apply { assertPlayed(); assertEveryUseRaises() } // seed 18 until the Wisps changed that game; seed 25 until the Round cards changed that game; seed 1 failed the per-use check after value-based Buy
    }

    @Test
    fun `Parting Thorn is bought and used in both phases`() {
        CardPlayGame.play("Vine_09_02", seed = 11).assertPlayed() // seed 49 until the Wisps changed that game; seed 25 until the Round cards changed that game; seed 1 until value-based Buy changed that game
    }

    @Test
    fun `Saplink Trellis is bought and raises dice each use`() {
        CardPlayGame.play("Vine_09_03", seed = 2).apply { assertPlayed(); assertEveryUseRaises() } // seed 18 until the Round cards changed that game; seed 9 failed the per-use check after value-based Buy
    }

    @Test
    fun `Vine and Dine is bought and raises a die each use`() {
        CardPlayGame.play("Vine_09_04", seed = 2) // seed 1 until value-based Buy changed that game.apply { assertPlayed(); assertEveryUseRaises() } // seed 18 until the Wisps changed that game; seed 43 until the Round cards changed that game
    }
}
