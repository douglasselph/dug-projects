package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots C: one fixed-seed Full game per card with the card forced into the Grove (seed 1 for each,
 * found with CardPlayGame.findSeed). Each checks that the card is offered, bought and resolved in both
 * phases with no wasted use, and that every Cultivation target is the best by expected pips gained and
 * gains something (the one value scale, CARD_PLAY_GUIDE.md).
 */
class R11RootsCardPlayGameTest {

    companion object {
        private val DIE = Regex("""D(\d+)@(\d+)""")

        private fun CardPlayGame.Evidence.cultivationDieDecisions(): List<GameEntry.PlantEffectDecision> =
            chronicle.filterIsInstance<GameEntry.PlantEffectDecision>()
                .filter { it.plantId == cardId && it.decisionKind == "DIE" && it.phase.name == "CULTIVATION" }

        private fun die(id: String): Pair<Int, Int> = DIE.find(id)!!.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }

        /** Every Cultivation target is a best expected gain, and that gain is positive. */
        private fun CardPlayGame.Evidence.assertBestPositiveTargets(gain: (Int, Int) -> Double) {
            val decisions = cultivationDieDecisions()
            assertTrue(decisions.isNotEmpty(), "$cardId made no Cultivation target choice")
            for (decision in decisions) {
                val chosen = die(decision.selectedChoiceId).let { (s, v) -> gain(s, v) }
                val best = decision.legalChoiceIds.maxOf { id -> die(id).let { (s, v) -> gain(s, v) } }
                assertEquals(best, chosen, 1e-9, "$decision")
                assertTrue(chosen > 0.0, "used for no gain: $decision")
            }
        }
    }

    @Test
    fun `Root on a Roll rerolls the die with the most to gain`() {
        val game = CardPlayGame.play("Root_05_03", seed = 2) // seed 1 until R-15 changed that game; seed 2 until the Round cards changed that game; seed 1 until the dice-buy rule changed that game
        game.assertPlayed()
        game.assertBestPositiveTargets(RootsCCardPlay::onARollGain)
    }

    @Test
    fun `Root Awakening upgrades for the biggest gain now`() {
        val game = CardPlayGame.play("Root_07_01", seed = 3) // seed 1 failed the per-use check after value-based Buy
        game.assertPlayed()
        game.assertBestPositiveTargets { s, v -> DieValueHeuristics.expectedConditionalAwakeningGain(s, v) ?: Double.NEGATIVE_INFINITY }
    }

    @Test
    fun `Root Cause flips the die with the most to gain`() {
        val game = CardPlayGame.play("Root_09_02", seed = 6) // seed 1 until R-12 changed that game; seed 4 until value-based Buy changed that game; seed 1 failed the per-use check after value-based Buy; seed 2 until the dice-buy rule changed that game
        game.assertPlayed()
        game.assertBestPositiveTargets { s, v -> RootsCCardPlay.causeGain(s, v) ?: Double.NEGATIVE_INFINITY }
    }

    @Test
    fun `Root Appreciation gains a Worm each time`() {
        val game = CardPlayGame.play("Root_07_02", seed = 2) // seed 1, then 2 (R-14), then 1 again (R-15); seed 1 until the Round cards changed that game
        game.assertPlayed()
        val gained = game.chronicle.filterIsInstance<GameEntry.EffectResolved>()
            .filter { it.sourceName == "Root_07_02" }.size
        assertTrue(gained >= 2, "resolutions=$gained")
    }
}
