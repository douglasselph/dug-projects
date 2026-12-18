package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import dugsolutions.leaf.v35.cardplay.CardPlayTable
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** R-12: cards on the one value scale start from the Draw origin, so gaining nothing never beats a Draw. */
class CardCalibrationTest {
    private val scorers = HumanBaselineCardScorerRegistry()

    @Test
    fun `every on-scale card starts from the Draw origin`() {
        val onScale = CardPlayTable.REGISTRY.getAllCards().filter { CardCalibration.onScale(scorers.forPlant(it)) }
        val wisps = WispCardRegistry(GameEffectConverter()).also { it.loadFromCsv("data/Wisp_Cards.csv") }
            .getAllCards().filter { CardCalibration.onScale(scorers.forWisp(it)) }
        assertEquals(CardCalibration.ON_SCALE, (onScale.map { it.name } + wisps.map { it.name }).toSet())
        onScale.forEach { assertEquals(PipScale.ORIGIN, scorers.forPlant(it).cultivationPlayBase, it.title) }
        wisps.forEach {
            assertEquals(PipScale.ORIGIN, scorers.forWisp(it).cultivationPlayBase, it.title)
            assertEquals(PipScale.ORIGIN, scorers.forWisp(it).battlePlayBase, it.title)
        }
    }

    @Test
    fun `an on-scale card that gains nothing scores below the smallest Draw`() {
        // Every die at its max and nothing in Supply or Discard: no Root has anything to gain.
        val hand = listOf(FixedEffectDie(4, 4), FixedEffectDie(6, 6), FixedEffectDie(8, 8))
        val smallestDraw = CardCalibration.drawScore(4)
        // Root Awakening is left out: upgrading a die for good is a lasting gain (designer, 17 Dec).
        val nothing = listOf("Root_05_01", "Root_05_02", "Root_05_03", "Root_07_04",
            "Root_09_01", "Root_09_02", "Root_09_03", "Root_09_04")
        for (id in nothing) {
            val table = CardPlayTable(false, listOf(CardPlayTable.Graft(id)), hand = hand)
            val score = PlantActivationPriority.score(table.context(), table.plant(id), scorers, HumanBaselinePolicy())
            assertTrue(score.total < smallestDraw, "${table.plant(id).card.title} gains nothing yet scores $score")
        }
    }
}
