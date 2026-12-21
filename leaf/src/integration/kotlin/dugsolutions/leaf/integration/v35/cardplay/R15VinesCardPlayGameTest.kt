package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test

/**
 * Vines C: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 */
class R15VinesCardPlayGameTest {

    @Test
    fun `Reap What You Roll is bought and used in both phases`() {
        CardPlayGame.sweep("Vine_11_01")
    }

    /**
     * Designer, 20 Dec 2026: Berry Tasty's value is its +4 on each D8 plus the Root it activates, so a use with
     * no D8 that still gains through the Root is a fair choice. The same holds for the other two cards that
     * activate a Root, Rise and Vine and Vine's the Limit (designer, 20 Dec 2026).
     */
    @Test
    fun `Berry Tasty is bought and gains something each use`() {
        CardPlayGame.sweep("Vine_11_02") { it.assertEveryUseGains() }
    }

    @Test
    fun `Rise and Vine is bought and gains something each use`() {
        CardPlayGame.sweep("Vine_11_03") { it.assertEveryUseGains() }
    }

    @Test
    fun `Vine's the Limit is bought and gains something each use`() {
        CardPlayGame.sweep("Vine_11_04") { it.assertEveryUseGains() }
    }
}
