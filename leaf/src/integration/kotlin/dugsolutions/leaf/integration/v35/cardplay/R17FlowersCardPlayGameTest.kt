package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers B: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 */
class R17FlowersCardPlayGameTest {

    @Test
    fun `Bee-loved Bloom is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_14_01")
    }

    @Test
    fun `Bloom Backflip is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_14_02")
    }

    @Test
    fun `Gust of Petals is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_14_03")
    }

    @Test
    fun `Petal To Die 4 is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_14_04")
    }
}
