package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers C: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 */
class R18FlowersCardPlayGameTest {

    /** Battle coverage only (designer, 23 Dec 2026): no game in seeds 1..40 used it in Cultivation. Any such use is still checked. */
    @Test
    fun `Bursting Blossom is bought and used in Battle`() {
        CardPlayGame.sweep("Flower_17_01", covered = { "BATTLE" in it.phases })
    }

    /**
     * Battle coverage only (designer, 20 Dec 2026): with the fitted-dice Buy and the 19 Dec candidate, no game in
     * seeds 1..40 used Forget-Me-Not in Cultivation. Any Cultivation use that does occur is still checked.
     */
    @Test
    fun `Forget-Me-Not is bought and used in Battle`() {
        CardPlayGame.sweep("Flower_17_02", covered = { "BATTLE" in it.phases })
    }

    @Test
    fun `O Edelweiss is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_17_03")
    }

    /** Battle coverage only (designer, 23 Dec 2026): no game in seeds 1..40 used it in Cultivation. Any such use is still checked. */
    @Test
    fun `Queen's Blossom is bought and used in Battle`() {
        CardPlayGame.sweep("Flower_17_04", covered = { "BATTLE" in it.phases })
    }
}
