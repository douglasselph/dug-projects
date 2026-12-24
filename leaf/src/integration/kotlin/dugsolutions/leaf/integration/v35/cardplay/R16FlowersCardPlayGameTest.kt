package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test

/**
 * Flowers A: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 */
class R16FlowersCardPlayGameTest {

    @Test
    fun `Alluring Nectar is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_11_01")
    }

    @Test
    fun `Bloom Backbone is bought and raises dice each use`() {
        CardPlayGame.sweep("Flower_11_02") { it.assertEveryUseRaises() }
    }

    /** Snapdragon arrives Spent and is rarely Ready in Battle. */
    @Test
    fun `Sapping Snapdragon is bought and raises or cuts a die each use`() {
        CardPlayGame.sweep("Flower_11_03") { it.assertEveryUseGains() }
    }

    @Test
    fun `Someday Sunflower is bought and used in both phases`() {
        CardPlayGame.sweep("Flower_11_04")
    }
}
