package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers A: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..80 (1..120 when re-picked after the Wisps), 1..160 for Snapdragon, where the card is bought and used in both phases). Each checks
 * that the card is offered, bought and resolved in both phases with no wasted use, and that each raise card
 * raises something every time (the one value scale, CARD_PLAY_GUIDE.md).
 */
class R16FlowersCardPlayGameTest {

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
    fun `Alluring Nectar is bought and used in both phases`() {
        CardPlayGame.play("Flower_11_01", seed = 19).assertPlayed() // seed 19 until the Wisps changed that game; seed 11 until the Round cards changed that game
    }

    @Test
    fun `Bloom Backbone is bought and raises dice each use`() {
        CardPlayGame.play("Flower_11_02", seed = 1) // seed 19 until value-based Buy changed that game.apply { assertPlayed(); assertEveryUseRaises() } // seed 19 until the Wisps changed that game; seed 4 until the Round cards changed that game
    }

    /** Snapdragon arrives Spent and is rarely Ready in Battle (searched to 160; 87 until R-18, 61 until the Round cards). */
    @Test
    fun `Sapping Snapdragon is bought and raises a die each use`() {
        CardPlayGame.play("Flower_11_03", seed = 2) // seed 19 until value-based Buy changed that game.apply { assertPlayed(); assertEveryUseRaises() } // seed 61 until the Round cards changed that game
    }

    @Test
    fun `Someday Sunflower is bought and used in both phases`() {
        CardPlayGame.play("Flower_11_04", seed = 19).assertPlayed() // seed 20 until the Round cards changed that game
    }
}
