package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test

/**
 * Vines B: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 */
class R14VinesCardPlayGameTest {

    @Test
    fun `Low & Behold is bought and raises a die each use`() {
        CardPlayGame.sweep("Vine_09_01") { it.assertEveryUseRaises() }
    }

    @Test
    fun `Parting Thorn is bought and used in both phases`() {
        CardPlayGame.sweep("Vine_09_02")
    }

    @Test
    fun `Saplink Trellis is bought and raises dice each use`() {
        CardPlayGame.sweep("Vine_09_03") { it.assertEveryUseRaises() }
    }

    @Test
    fun `Vine and Dine is bought and raises a die each use`() {
        CardPlayGame.sweep("Vine_09_04") { it.assertEveryUseRaises() }
    }
}
