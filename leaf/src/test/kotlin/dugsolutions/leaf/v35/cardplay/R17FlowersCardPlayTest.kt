package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.withoutRefresh
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.d
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.plantName
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.score
import dugsolutions.leaf.v35.cardplay.R16FlowersCardPlayTest.Companion.values
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersBCardPlay
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers B: the agreed human play for Bloom Backflip, Gust of Petals and Petal To Die 4
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale; Petal's worth against a Draw and
 * Bee-loved Bloom are covered by `DesignerScenarioTest.FlowersBPetalAndBees`. Flowers attach to a grafted Vine.
 */
class R17FlowersCardPlayTest {

    companion object {
        const val BACKFLIP = "Flower_14_02"
        const val GUST = "Flower_14_03"
        const val PETAL = "Flower_14_04"
        const val VINE = "Vine_09_01"

        fun table(flower: String, hand: List<Die>, supply: List<Die> = listOf(d(6, 3))) = CardPlayTable(false,
            listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(flower)),
            hand = hand, supply = supply, laterCultivationRounds = 1)
    }

    @Test
    fun `Bloom Backflip flips the die with most to gain and beats a D6 Draw`() {
        val table = table(BACKFLIP, listOf(d(10, 2), d(6, 3)))
        assertTrue(table.score(BACKFLIP).total > CardCalibration.drawScore(6), "${table.score(BACKFLIP)}")
        table.resolve(BACKFLIP)
        assertEquals(listOf("D10=9", "D6=3"), table.values())
    }

    @Test
    fun `Bloom Backflip is held when no flip gains`() {
        val table = table(BACKFLIP, listOf(d(8, 7), d(4, 1)))
        assertTrue(table.score(BACKFLIP).withoutRefresh() < CardCalibration.drawScore(4), "${table.score(BACKFLIP)}")
    }

    @Test
    fun `Gust of Petals counts one reroll per distinct size, each on the die with most to gain`() {
        // Two sizes, two rerolls: the D10 showing 2 (+3.5) and the D6 showing 1 (+2.5); the D6 showing 6 is left.
        assertEquals(6.0, FlowersBCardPlay.gustPips(listOf(10 to 2, 6 to 1, 6 to 6), FlowersBCardPlay.gustCount(listOf(10, 6, 6))))
        val table = table(GUST, listOf(d(10, 2), d(6, 1), d(6, 6)))
        assertTrue(table.score(GUST).total > CardCalibration.drawScore(6), "${table.score(GUST)}")
    }

    @Test
    fun `Gust of Petals is held when every die shows above its average`() {
        val table = table(GUST, listOf(d(10, 9), d(6, 6)))
        assertTrue(table.score(GUST).withoutRefresh() < CardCalibration.drawScore(4), "${table.score(GUST)}")
    }

    @Test
    fun `Petal To Die 4 does nothing with no D4 in the Grove`() {
        val table = table(PETAL, listOf(d(10, 3), d(6, 5)))
        assertTrue(table.score(PETAL).withoutRefresh() < CardCalibration.drawScore(4), "${table.score(PETAL)}")
    }

    @Test
    fun `Petal To Die 4 cycles D4s showing less than a Draw and keeps one showing 4`() {
        val table = table(PETAL, listOf(d(4, 1), d(4, 4), d(10, 5)), supply = listOf(d(6, 3), d(6, 3)))
            .also { it.game.grove.graftBed.returnD4() }
        val cycled = table.resolve(PETAL).newEntries.filterIsInstance<GameEntry.PlantEffectDecision>().single().selectedChoiceId
        assertTrue("D4@1" in cycled && "D4@4" !in cycled, cycled)
        assertTrue("D4=4" in table.values(), "${table.values()}")
    }

    @Test
    fun `Bloom Backflip in Battle is played when its flip wins a Strike`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(BACKFLIP)),
            hand = listOf(d(8, 1), d(6, 1), d(4, 1)), opponentHand = listOf(d(8, 5), d(20, 20), d(20, 19)))
        assertEquals(BACKFLIP, table.battleChoice().plantName())
    }
}
