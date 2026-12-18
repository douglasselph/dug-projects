package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Vines C: the agreed human play for Reap What You Roll, Berry Tasty, Rise and Vine and Vine's the Limit
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale. Each must then activate a Ready
 * Root that can act. Battle hands are placed Top, Middle, Bottom in order, for both players.
 */
class R15VinesCardPlayTest {

    companion object {
        const val REAP = "Vine_11_01"
        const val BERRY = "Vine_11_02"
        const val RISE = "Vine_11_03"
        const val LIMIT = "Vine_11_04"
        const val FOUR_MORE = "Root_05_02"
        const val CAUSE = "Root_09_02"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        fun CardPlayTable.score(id: String) = PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy())
        fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name
        fun cultivation(grafts: List<CardPlayTable.Graft>, hand: List<Die>) =
            CardPlayTable(false, grafts, hand = hand, supply = listOf(d(6, 3), d(8, 4)), laterCultivationRounds = 1)
    }

    @Test
    fun `Berry Tasty raises every D8 by up to 4 and leaves other sizes`() {
        val table = cultivation(listOf(CardPlayTable.Graft(BERRY)), listOf(d(8, 2), d(8, 6), d(10, 1)))
        assertTrue(table.score(BERRY).total > CardCalibration.drawScore(6), "${table.score(BERRY)}")
        table.resolve(BERRY)
        assertEquals(listOf("D8=6", "D8=8", "D10=1"), table.values())
    }

    @Test
    fun `Berry Tasty with no D8 and no Ready Root is held`() {
        val table = cultivation(listOf(CardPlayTable.Graft(BERRY)), listOf(d(6, 2), d(10, 1)))
        assertTrue(table.score(BERRY).total < CardCalibration.drawScore(4), "${table.score(BERRY)}")
    }

    @Test
    fun `Rise and Vine with every die at its maximum and no Ready Root is held`() {
        val table = cultivation(listOf(CardPlayTable.Graft(RISE)), listOf(d(6, 6), d(4, 4)))
        assertTrue(table.score(RISE).total < CardCalibration.drawScore(4), "${table.score(RISE)}")
    }

    @Test
    fun `Rise and Vine activates the Ready Root that gains most and counts it`() {
        // Root Cause flips the D20 showing 4 (to 17, after +2) against Four More's +4.
        val table = cultivation(listOf(CardPlayTable.Graft(RISE), CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft(CAUSE)),
            listOf(d(20, 2), d(6, 3)))
        val score = table.score(RISE)
        assertTrue(score.adjustments.any { it.reason.contains("Root Cause") && it.amount > 0 }, "$score")
        table.resolve(RISE)
        assertFalse(table.plant(CAUSE).isFaceUp)
        assertTrue(table.plant(FOUR_MORE).isFaceUp)
    }

    @Test
    fun `Vine's the Limit maximizes the die with most room up to a D12, never a D20`() {
        val table = cultivation(listOf(CardPlayTable.Graft(LIMIT)), listOf(d(20, 1), d(12, 3), d(8, 2)))
        table.resolve(LIMIT)
        assertEquals(listOf("D20=1", "D12=12", "D8=2"), table.values())
    }

    @Test
    fun `Reap What You Roll discards the die that loses least and draws two`() {
        val table = cultivation(listOf(CardPlayTable.Graft(REAP)), listOf(d(6, 1), d(8, 7)))
        assertTrue(table.score(REAP).total > CardCalibration.drawScore(6), "${table.score(REAP)}")
        table.resolve(REAP)
        val hand = table.values()
        assertEquals(3, hand.size, "$hand")
        assertTrue("D8=7" in hand && "D6=1" !in hand, "$hand")
    }

    @Test
    fun `Rise and Vine in Battle is played when its +2s win a Strike`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(RISE)),
            hand = listOf(d(8, 6), d(6, 1), d(4, 1)), opponentHand = listOf(d(8, 7), d(20, 20), d(20, 19)))
        assertEquals(RISE, table.battleChoice().plantName())
    }
}
