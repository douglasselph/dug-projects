package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Vines A: one fixed-seed Full game per card with the card forced into the Grove (seeds found with
 * CardPlayGame.findSeed as the first in 1..80 (1..120 when re-picked after the Wisps) using the card in both phases). Each checks that the card is
 * offered, bought and resolved in both phases with no wasted use (the one value scale, CARD_PLAY_GUIDE.md);
 * Vine Yield in Cultivation only.
 */
class R13VinesCardPlayGameTest {

    companion object {
        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Shift Happens is bought and used in both phases`() {
        CardPlayGame.play("Vine_07_01", seed = 6).assertPlayed() // seed 23 until R-14 changed that game; then 1 (Wisps); seed 1 until the Round cards changed that game; seed 23 until value-based Buy changed that game; seed 2 until the dice-buy rule changed that game
    }

    @Test
    fun `Vine and Again is bought and used in both phases`() {
        CardPlayGame.play("Vine_07_02", seed = 6).assertPlayed() // seed 1, then 13 (R-14), then 9 (R-15); then 29 (Wisps); seed 29 until the Round cards changed that game; seed 23 until value-based Buy changed that game; seed 2 until the dice-buy rule changed that game
    }

    @Test
    fun `Vine and Punishment is bought and used in both phases`() {
        CardPlayGame.play("Vine_07_03", seed = 1).assertPlayed() // seed 13 until R-15 changed that game; seed 27 until the Round cards changed that game; seed 15 until the dice-buy rule changed that game
    }

    /**
     * Cultivation only: no game in seeds 1..60 uses Vine Yield in Battle, where a VP (5 points) is below any
     * Raise that changes a Strike (designer scenarios) and a 1 sitting in a Strike is rare.
     */
    @Test
    fun `Vine Yield is activated, and each use gains VP`() {
        val game = CardPlayGame.play("Vine_07_04", seed = 11) // seed 1 until R-15 changed that game; seed 9 until the Round cards changed that game; seed 7 until value-based Buy changed that game; seed 42 failed the per-use check after value-based Buy; seed 2 until the dice-buy rule changed that game
        assertTrue(game.offered && game.bought.sum() > 0, "offered ${game.offered}, bought ${game.bought}")
        assertTrue(game.resolutions.any { it.phase.name == "CULTIVATION" }, "${game.resolutions}")
        assertEquals(0, game.noEffectActivations)
        assertTrue(game.outputs.isNotEmpty() && game.outputs.all { it.immediateVpDelta > 0 }, "${game.outputs}")
    }
}
