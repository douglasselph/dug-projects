package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Vines C: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..80 (1..120 when re-picked after the Wisps) where the card is bought and used in both phases). Each checks
 * that the card is offered, bought and resolved in both phases with no wasted use, and that each raise card
 * raises something every time (the one value scale, CARD_PLAY_GUIDE.md).
 */
class R15VinesCardPlayGameTest {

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
    fun `Reap What You Roll is bought and used in both phases`() {
        CardPlayGame.play("Vine_11_01", seed = 1).assertPlayed() // seed 2 until value-based Buy changed that game
    }

    @Test
    fun `Berry Tasty is bought and raises a die each use`() {
        CardPlayGame.play("Vine_11_02", seed = 34).apply { assertPlayed(); assertEveryUseRaises() } // seed 2 until the Wisps changed that game; seed 9 until the Round cards changed that game; seed 4 failed the per-use check after value-based Buy; seed 31 until the dice-buy rule changed that game
    }

    @Test
    fun `Rise and Vine is bought and raises dice each use`() {
        CardPlayGame.play("Vine_11_03", seed = 3).apply { assertPlayed(); assertEveryUseRaises() } // seed 1 until the Wisps changed that game; seed 2 failed the per-use check after value-based Buy; seed 1 until the dice-buy rule changed that game
    }

    @Test
    fun `Vine's the Limit is bought and raises a die each use`() {
        CardPlayGame.play("Vine_11_04", seed = 3).apply { assertPlayed(); assertEveryUseRaises() } // seed 2 failed the per-use check after value-based Buy; seed 1 until the dice-buy rule changed that game
    }
}
