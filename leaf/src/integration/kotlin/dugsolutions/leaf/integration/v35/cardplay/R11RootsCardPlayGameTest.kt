package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots C: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
 * Every Cultivation target is the best by expected pips gained.
 */
class R11RootsCardPlayGameTest {

    companion object {
        private val DIE = Regex("""D(\d+)@(\d+)""")

        private fun CardPlayGame.Evidence.cultivationDieDecisions(): List<GameEntry.PlantEffectDecision> =
            chronicle.filterIsInstance<GameEntry.PlantEffectDecision>()
                .filter { it.plantId == cardId && it.decisionKind == "DIE" && it.phase.name == "CULTIVATION" }

        private fun die(id: String): Pair<Int, Int> = DIE.find(id)!!.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

        /** Both phases, and at least one Cultivation target choice to check. */
        private fun covered(sweep: CardPlayGame.Sweep): Boolean =
            sweep.phases == CardPlayGame.BOTH_PHASES && sweep.used.any { it.cultivationDieDecisions().isNotEmpty() }

        /**
         * Every Cultivation target is a best expected gain. With [positive], that gain is above zero too, unless the
         * use need not gain (CardPlayGame.Evidence.mustGain: chained from another card, a free Growth Pop, or the last
         * Ready Plant spent to Refresh).
         */
        private fun CardPlayGame.Evidence.assertBestTargets(positive: Boolean = true, gain: (Int, Int) -> Double) {
            for (decision in cultivationDieDecisions()) {
                val chosen = die(decision.selectedChoiceId).let { (s, v) -> gain(s, v) }
                val best = decision.legalChoiceIds.maxOf { id -> die(id).let { (s, v) -> gain(s, v) } }
                assertEquals(best, chosen, 1e-9, "$decision")
                val use = useOf(decision)
                if (positive && (use == null || mustGain(use))) assertTrue(chosen > 0.0, "used for no gain: $decision")
            }
        }
    }

    @Test
    fun `Root on a Roll rerolls the die with the most to gain`() {
        CardPlayGame.sweep("Root_05_03", ::covered) { it.assertBestTargets(gain = RootsCCardPlay::onARollGain) }
    }

    /**
     * The best target by its change now, which may be a loss: Awakening keeps the bigger die, so its score sets a
     * loss now against that lasting gain (designer, 17 Dec 2026), and the change now alone need not be positive.
     */
    @Test
    fun `Root Awakening upgrades for the biggest gain now`() {
        CardPlayGame.sweep("Root_07_01", ::covered) { game ->
            game.assertBestTargets(positive = false) { s, v -> DieValueHeuristics.expectedConditionalAwakeningGain(s, v) ?: Double.NEGATIVE_INFINITY }
        }
    }

    @Test
    fun `Root Cause flips the die with the most to gain`() {
        CardPlayGame.sweep("Root_09_02", ::covered) { game ->
            game.assertBestTargets { s, v -> RootsCCardPlay.causeGain(s, v) ?: Double.NEGATIVE_INFINITY }
        }
    }

    @Test
    fun `Root Appreciation gains a Worm each time`() {
        CardPlayGame.sweep("Root_07_02", covered = { sweep ->
            sweep.phases == CardPlayGame.BOTH_PHASES && sweep.used.sumOf { it.resolutions.size } >= 2
        })
    }
}
