package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.withoutRefresh
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.d
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.score
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Flowers C: the agreed human play for Bursting Blossom, Forget-Me-Not and Queen's Blossom
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale; the Queen's choice, O Edelweiss and
 * Forget-Me-Not against a Draw are covered by `DesignerScenarioTest.FlowersCChains`. Flowers attach to a grafted Vine.
 */
class R18FlowersCardPlayTest {

    companion object {
        const val BURSTING = "Flower_17_01"
        const val FORGET_ME_NOT = "Flower_17_02"
        const val QUEEN = "Flower_17_04"
        const val LOW_AND_BEHOLD = "Vine_09_01"
    }

    @Test
    fun `Bursting Blossom activates Low & Behold, then draws 2 for the dice at their maximum`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(LOW_AND_BEHOLD), CardPlayTable.Graft(BURSTING)),
            hand = listOf(d(6, 6), d(8, 8), d(10, 3)), supply = listOf(d(6, 3), d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(BURSTING).total > CardCalibration.drawScore(6), "${table.score(BURSTING)}")
        table.resolve(BURSTING)
        assertEquals(5, table.actor.dice.hand.size)
        assertEquals(10, table.actor.dice.hand.first { it.sides == 10 }.value)
        assertFalse(table.plant(LOW_AND_BEHOLD).isFaceUp)
    }

    @Test
    fun `Bursting Blossom is held with no Ready Vine and no die at its maximum`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(LOW_AND_BEHOLD, ready = false), CardPlayTable.Graft(BURSTING)),
            hand = listOf(d(6, 2), d(8, 3)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(BURSTING).withoutRefresh() < CardCalibration.drawScore(4), "${table.score(BURSTING)}")
    }

    @Test
    fun `Forget-Me-Not uses the biggest Discard die`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(LOW_AND_BEHOLD, ready = false), CardPlayTable.Graft(FORGET_ME_NOT)),
            hand = listOf(d(6, 2)), supply = listOf(d(6, 3)), discard = listOf(d(6, 1), d(20, 1)), laterCultivationRounds = 1)
        table.resolve(FORGET_ME_NOT)
        assertTrue(table.actor.dice.hand.any { it.sides == 20 }, "${table.actor.dice.hand.map { it.sides }}")
    }

    @Test
    fun `Queen's Blossom with no Ready Vine is worth two Draws`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(LOW_AND_BEHOLD, ready = false), CardPlayTable.Graft(QUEEN)),
            hand = listOf(d(6, 2)), supply = listOf(d(6, 3), d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(QUEEN).total > CardCalibration.drawScore(6), "${table.score(QUEEN)}")
        table.resolve(QUEEN)
        assertEquals(3, table.actor.dice.hand.size)
    }
}
