package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Flowers A: the agreed human play for Bloom Backbone, Sapping Snapdragon and Someday Sunflower
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), on the one value scale; Alluring Nectar is covered by
 * `DesignerScenarioTest.AlluringNectarButterfly`. Flowers attach to a grafted Vine.
 */
class R16FlowersCardPlayTest {

    companion object {
        const val BACKBONE = "Flower_11_02"
        const val SNAPDRAGON = "Flower_11_03"
        const val SUNFLOWER = "Flower_11_04"
        const val VINE = "Vine_09_01"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        fun CardPlayTable.score(id: String) = PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy())

        /**
         * The score less the Refresh credit. Spending the last Ready Plant to Refresh the others is worth it even when
         * its effect gains nothing (designer, 17 Dec); these tests are about the effect alone.
         */
        fun dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore.withoutRefresh(): Int =
            total - adjustments.filter { it.reason == "Shared Creature Refresh Value" }.sumOf { it.amount }
        fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name
        fun cultivation(grafts: List<CardPlayTable.Graft>, hand: List<Die>) =
            CardPlayTable(false, grafts, hand = hand, supply = listOf(d(6, 3)), laterCultivationRounds = 1)
        fun sunflower(context: DecisionContext) =
            SCORERS.forName(SUNFLOWER).playScore(context, CardPhase.CULTIVATION, SUNFLOWER).total
    }

    @Test
    fun `Bloom Backbone raises every die by 2 per grafted Flower, capped`() {
        // Two Flowers (Backbone and a Spent Bursting Blossom; one design per cost slot): +4 on each die.
        val table = cultivation(listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft("Flower_17_01", ready = false),
            CardPlayTable.Graft(BACKBONE)), listOf(d(10, 3), d(6, 5)))
        assertTrue(table.score(BACKBONE).total > CardCalibration.drawScore(6), "${table.score(BACKBONE)}")
        table.resolve(BACKBONE)
        assertEquals(listOf("D10=7", "D6=6"), table.values())
    }

    @Test
    fun `Bloom Backbone is held when every die is at its maximum`() {
        val table = cultivation(listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(BACKBONE)), listOf(d(6, 6), d(4, 4)))
        assertTrue(table.score(BACKBONE).withoutRefresh() < CardCalibration.drawScore(4), "${table.score(BACKBONE)}")
    }

    @Test
    fun `Sapping Snapdragon raises the die with most room by 2 per grafted Vine`() {
        val table = cultivation(listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft("Vine_07_04", ready = false),
            CardPlayTable.Graft(SNAPDRAGON)), listOf(d(6, 5), d(10, 2)))
        table.resolve(SNAPDRAGON)
        assertEquals(listOf("D6=5", "D10=6"), table.values())
    }

    @Test
    fun `Someday Sunflower is worth two Sunlight tokens while Battles remain, and nothing after`() {
        val table = cultivation(listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(SUNFLOWER)), listOf(d(6, 2)))
        val base = table.context()
        val battlesLeft = base.copy(progress = base.progress.copy(battleRoundsRemaining = 2))
        assertTrue(sunflower(battlesLeft) > CardCalibration.drawScore(6), "${sunflower(battlesLeft)}")
        val none = base.copy(progress = base.progress.copy(battleRoundsRemaining = 0))
        assertTrue(sunflower(none) < CardCalibration.drawScore(4), "${sunflower(none)}")
    }

    @Test
    fun `Bloom Backbone in Battle is played when its Raises win a Strike`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(BACKBONE)),
            hand = listOf(d(8, 6), d(6, 1), d(4, 1)), opponentHand = listOf(d(8, 7), d(20, 20), d(20, 19)))
        assertEquals(BACKBONE, table.battleChoice().plantName())
    }

    @Test
    fun `two Ready Someday Sunflowers in Battle are scored without funding each other`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(VINE, ready = false), CardPlayTable.Graft(SUNFLOWER),
            CardPlayTable.Graft(SUNFLOWER)), hand = listOf(d(8, 6), d(6, 1), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 3), d(4, 2)))
        table.battleChoice()
    }
}
