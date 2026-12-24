package dugsolutions.leaf.v35.cardplay

import kotlin.test.assertFailsWith
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.SequenceEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.DrawPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Vines A: the agreed human play for Shift Happens, Vine and Again, Vine and Punishment and Vine Yield
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale. Battle hands are placed
 * Top, Middle, Bottom in order, for both players.
 */
class R13VinesCardPlayTest {

    companion object {
        const val SHIFT = "Vine_07_01"
        const val AGAIN = "Vine_07_02"
        const val PUNISHMENT = "Vine_07_03"
        const val YIELD = "Vine_07_04"
        const val FOUR_MORE = "Root_05_02"
        const val CAUSE = "Root_09_02"
        const val BACKBONE = "Flower_11_02"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        fun CardPlayTable.score(id: String, mainActionsRemaining: Int = 1) =
            PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy(), mainActionsRemaining)
        fun CardPlayTable.draw() = DrawPriority.score(context()).total
        fun CardPlayTable.ready(id: String): Boolean = plant(id).isFaceUp
        fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name
    }

    // Vine and Again

    @Test
    fun `Vine and Again reuses the Spent Root with the most gain now`() {
        // Root Cause flips D20@2 to 19 (+17); Four More adds 4.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(AGAIN),
            CardPlayTable.Graft(CAUSE, ready = false)), hand = listOf(d(20, 2), d(6, 5)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(AGAIN).total > table.draw(), "${table.score(AGAIN)}")
        table.resolve(AGAIN)
        assertTrue("D20=19" in table.values(), "${table.values()}")
    }

    @Test
    fun `Vine and Again with no Spent Root or Vine is held`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft(AGAIN)),
            hand = listOf(d(20, 2), d(6, 5)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(AGAIN).total < table.draw(), "${table.score(AGAIN)}")
    }

    // Vine and Punishment

    @Test
    fun `Vine and Punishment rerolls the die with the most expected gain`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(PUNISHMENT)),
            hand = listOf(d(6, 1), SequenceEffectDie(20, 2, 15)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(PUNISHMENT).total > table.draw(), "${table.score(PUNISHMENT)}")
        table.resolve(PUNISHMENT)
        assertEquals(listOf("D6=1", "D20=15"), table.values())
    }

    @Test
    fun `Vine and Punishment is held when no reroll gains`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(PUNISHMENT)),
            hand = listOf(d(4, 4), d(6, 6)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(table.score(PUNISHMENT).total < table.draw(), "${table.score(PUNISHMENT)}")
    }

    @Test
    fun `designer scenario - Cultivation, Vine and Punishment can only reroll dice at their max - the forced reroll scores a loss`() {
        // Designer, 20 Dec 2026: a forced reroll of a die at its max evaluates negatively, not zero, even
        // counting the chance that a 3 draws a die.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(PUNISHMENT)),
            hand = listOf(d(4, 4), d(6, 6)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        val score = table.score(PUNISHMENT)
        assertTrue(score.adjustments.first { it.reason.startsWith("Best reroll") }.amount < 0, "$score")
    }

    @Test
    fun `Vine and Punishment in Battle reduces the row where -3 turns a loss into a win`() {
        // Top: 5 vs 7 becomes a win (7 to 4); Middle: 2 vs 6 still loses; Bottom: 1 vs 4 only ties.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(PUNISHMENT)),
            hand = listOf(d(8, 5), d(6, 2), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 6), d(4, 4)))
        assertEquals(PUNISHMENT, table.battleChoice().plantName())
        table.resolve(PUNISHMENT)
        val opponentTop = table.state!!.grid.square(table.opponent.id, StrikeRow.TOP).dice.map { it.value }
        assertEquals(listOf(4), opponentTop)
    }

    // Vine Yield

    @Test
    fun `Vine Yield with a die showing 1 beats a D6 Draw and is held without one`() {
        val one = CardPlayTable(false, listOf(CardPlayTable.Graft(YIELD)),
            hand = listOf(d(6, 1), d(8, 5)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        // Against a plain D6 Draw (no new Buy cost in reach): 5 pips against 3.5.
        assertTrue(one.score(YIELD).total > CardCalibration.drawScore(6), "${one.score(YIELD)}")
        val none = CardPlayTable(false, listOf(CardPlayTable.Graft(YIELD)),
            hand = listOf(d(6, 2), d(8, 5)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        assertTrue(none.score(YIELD).total < CardCalibration.drawScore(6), "${none.score(YIELD)}")
    }

    @Test
    fun `Vine Yield with a Flower gains 2 VP from two 1s`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(YIELD), CardPlayTable.Graft(BACKBONE)),
            hand = listOf(d(6, 1), d(4, 1), d(8, 5)), laterCultivationRounds = 1)
        assertEquals(2, table.resolve(YIELD).vpDelta)
    }

    @Test
    fun `Vine Yield with no die showing 1 counts as no effect, in Cultivation and in Battle`() {
        // Designer ruling, 23 Dec 2026: with no 1 showing, no part of the effect can be performed.
        fun battle(first: Int) = CardPlayTable(true, listOf(CardPlayTable.Graft(YIELD)),
            hand = listOf(d(6, first), d(8, 5), d(4, 3)), opponentHand = listOf(d(8, 7), d(6, 6), d(4, 4)))
            .legalBattleMains().filterIsInstance<BattleMainAction.ActivatePlant>().single()
        assertTrue(battle(2).noEffect)
        assertFalse(battle(1).noEffect)
        val none = CardPlayTable(false, listOf(CardPlayTable.Graft(YIELD)), hand = listOf(d(6, 2), d(8, 5)))
        assertFailsWith<IllegalStateException> { none.resolve(YIELD) }
        assertEquals(1, CardPlayTable(false, listOf(CardPlayTable.Graft(YIELD)), hand = listOf(d(6, 1), d(8, 5))).resolve(YIELD).vpDelta)
    }

    // Shift Happens

    @Test
    fun `Shift Happens readies the Spent Plant with the most gain`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(SHIFT),
            CardPlayTable.Graft(CAUSE, ready = false)), hand = listOf(d(20, 2), d(6, 5)), supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        table.resolve(SHIFT)
        assertTrue(table.ready(CAUSE))
        assertFalse(table.ready(FOUR_MORE))
    }

    @Test
    fun `Shift Happens flips down the last other Ready Plant when nothing Spent gains`() {
        // Root Cause flipping D8@8 or D6@6 loses; flipping Four More down makes every Plant Spent.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft(SHIFT),
            CardPlayTable.Graft(CAUSE, ready = false)), hand = listOf(d(8, 8), d(6, 6)), laterCultivationRounds = 1)
        table.resolve(SHIFT)
        assertFalse(table.ready(FOUR_MORE))
        assertFalse(table.ready(CAUSE))
    }

    @Test
    fun `Shift Happens in Battle flips down the opponent's Root that would win them a Strike`() {
        // The opponent's Four More would turn Middle (6 vs 3) from a loss into a win for them.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(SHIFT)),
            hand = listOf(d(8, 5), d(6, 6), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 3), d(4, 4)),
            opponentGrafts = listOf(CardPlayTable.Graft(FOUR_MORE)))
        table.resolve(SHIFT)
        assertFalse(table.opponentPlants.getValue(FOUR_MORE).let { table.opponent.creature.get(it.id)!!.isFaceUp })
    }
}
