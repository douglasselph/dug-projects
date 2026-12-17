package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Vines B: the agreed human play for Low & Behold, Parting Thorn, Saplink Trellis and Vine and Dine
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale. Battle hands are placed
 * Top, Middle, Bottom in order, for both players.
 */
class R14VinesCardPlayTest {

    companion object {
        const val LOW_AND_BEHOLD = "Vine_09_01"
        const val PARTING_THORN = "Vine_09_02"
        const val SAPLINK = "Vine_09_03"
        const val VINE_AND_DINE = "Vine_09_04"
        const val FOUR_MORE = "Root_05_02"
        const val CAUSE = "Root_09_02"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        fun CardPlayTable.score(id: String) = PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy())
        fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name
        fun cultivation(grafts: List<CardPlayTable.Graft>, hand: List<Die>) =
            CardPlayTable(false, grafts, hand = hand, supply = listOf(d(6, 3)), laterCultivationRounds = 1)
    }

    // Low & Behold

    @Test
    fun `Low & Behold sets the biggest die among those showing the lowest value`() {
        val table = cultivation(listOf(CardPlayTable.Graft(LOW_AND_BEHOLD)), listOf(d(6, 2), d(20, 2), d(8, 5)))
        assertTrue(table.score(LOW_AND_BEHOLD).total > CardCalibration.drawScore(6), "${table.score(LOW_AND_BEHOLD)}")
        table.resolve(LOW_AND_BEHOLD)
        assertEquals(listOf("D6=2", "D20=20", "D8=5"), table.values())
    }

    @Test
    fun `Low & Behold is held when the lowest die is already at its maximum`() {
        val table = cultivation(listOf(CardPlayTable.Graft(LOW_AND_BEHOLD)), listOf(d(4, 4), d(8, 6)))
        assertTrue(table.score(LOW_AND_BEHOLD).total < CardCalibration.drawScore(4), "${table.score(LOW_AND_BEHOLD)}")
    }

    // Saplink Trellis

    @Test
    fun `Saplink Trellis places only the Raises its dice can take, two different dice per Root or Vine`() {
        // Two Roots or Vines: D6@5 can take 1, D8@3 can take 2 (one per pair), D4@4 none.
        val table = cultivation(listOf(CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(SAPLINK)),
            listOf(d(6, 5), d(8, 3), d(4, 4)))
        val score = table.score(SAPLINK)
        assertTrue(score.adjustments.any { it.amount == 12 }, "3 pips: $score")
        table.resolve(SAPLINK)
        assertEquals(listOf("D6=6", "D8=5", "D4=4"), table.values())
    }

    @Test
    fun `Saplink Trellis in Battle is played when its two Raises tie a Strike`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(SAPLINK)),
            hand = listOf(d(8, 6), d(6, 1), d(4, 1)), opponentHand = listOf(d(8, 7), d(20, 20), d(20, 19)))
        assertEquals(SAPLINK, table.battleChoice().plantName())
    }

    // Vine and Dine

    @Test
    fun `Vine and Dine pays a Worm before a Bee and raises the die with most room`() {
        val table = cultivation(listOf(CardPlayTable.Graft(VINE_AND_DINE)), listOf(d(10, 3), d(6, 5)))
        table.actor.critters.add(Critter.WORM)
        table.actor.critters.add(Critter.BEE)
        table.resolve(VINE_AND_DINE)
        assertEquals(listOf("D10=8", "D6=5"), table.values())
        assertEquals(0, table.actor.critters.count(Critter.WORM))
        assertEquals(1, table.actor.critters.count(Critter.BEE))
    }

    @Test
    fun `Vine and Dine with no Bee or Worm is held`() {
        val table = cultivation(listOf(CardPlayTable.Graft(VINE_AND_DINE)), listOf(d(10, 3), d(6, 5)))
        assertTrue(table.score(VINE_AND_DINE).total < CardCalibration.drawScore(4), "${table.score(VINE_AND_DINE)}")
    }

    // Parting Thorn

    @Test
    fun `Parting Thorn in Cultivation readies the Spent Plant with the most gain`() {
        val table = cultivation(listOf(CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(PARTING_THORN),
            CardPlayTable.Graft(CAUSE, ready = false)), listOf(d(20, 2), d(6, 5)))
        table.resolve(PARTING_THORN)
        assertTrue(table.plant(CAUSE).isFaceUp)
        assertFalse(table.plant(FOUR_MORE).isFaceUp)
    }

    @Test
    fun `Parting Thorn in Battle Snips when all the opponent's Plants are Spent`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(PARTING_THORN)),
            hand = listOf(d(8, 5), d(6, 6), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 3), d(4, 4)),
            opponentGrafts = listOf(CardPlayTable.Graft(CAUSE, ready = false)))
        table.resolve(PARTING_THORN)
        assertTrue(table.opponent.creature.cards.isEmpty(), "${table.opponent.creature.cards}")
    }

    @Test
    fun `Parting Thorn in Battle flips down the opponent's Ready card`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(PARTING_THORN)),
            hand = listOf(d(8, 5), d(6, 6), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 3), d(4, 4)),
            opponentGrafts = listOf(CardPlayTable.Graft(FOUR_MORE)))
        table.resolve(PARTING_THORN)
        assertFalse(table.opponent.creature.get(table.opponentPlants.getValue(FOUR_MORE).id)!!.isFaceUp)
    }
}
