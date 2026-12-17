package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * R-07: the per-card integration pattern. A fixed-seed Full game with a forced Grove shows the
 * card offered, bought, activated and resolving with real output, with no wasted use.
 * Card-play batches R-08 to R-18 add one such test per card with that card's agreed checks.
 */
class CardPlayGameIntegrationTest {

    @Test
    fun `Root Four More is offered, bought, activated and raises dice`() {
        val game = CardPlayGame.play("Root_05_02", seed = SEED)
        assertTrue(game.offered)
        assertTrue(game.bought.sum() > 0, "bought=${game.bought}")
        assertTrue(game.used, "never resolved")
        assertEquals(game.resolutions.size, game.outputs.size, "every resolution is measured")
        assertTrue(game.outputs.all { it.existingHandDieValueDelta in 1..4 && it.immediateVpDelta == 0 && it.newHandDice == 0 },
            "each resolution raises existing dice by 1 to 4 and does nothing else: ${game.outputs}")
        assertEquals(0, game.noEffectActivations)
    }

    @Test
    fun `the same seed replays the same game`() {
        assertEquals(CardPlayGame.play("Root_05_02", SEED).chronicle, CardPlayGame.play("Root_05_02", SEED).chronicle)
    }

    companion object {
        private const val SEED = 1L
    }
}
