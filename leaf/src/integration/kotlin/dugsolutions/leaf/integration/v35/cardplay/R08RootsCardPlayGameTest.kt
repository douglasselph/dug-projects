package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * R-08: one fixed-seed Full game per card with the card forced into the Grove. Each
 * checks that the card is offered, bought and resolved in both phases with no wasted
 * spend, and that every recorded choice for it follows CARD_PLAY_GUIDE.md.
 */
class R08RootsCardPlayGameTest {

    companion object {
        private val SIDES = Regex("""D(\d+)@""")

        private fun CardPlayGame.Evidence.decisions(kind: String): List<GameEntry.PlantEffectDecision> =
            chronicle.filterIsInstance<GameEntry.PlantEffectDecision>()
                .filter { it.plantId == cardId && it.decisionKind.toString() == kind }

        private fun sides(id: String?): List<Int> = SIDES.findAll(id.orEmpty()).map { it.groupValues[1].toInt() }.toList()

        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Root Transplant never swaps away a Ready card when something else could go`() {
        val game = CardPlayGame.play("Root_07_03", seed = 3) // seed 3 until R-15 changed that game; seed 1 until the Round cards changed that game
        game.assertPlayed()
        val decisions = game.decisions("TRANSPLANT")
        assertTrue(decisions.isNotEmpty())
        for (decision in decisions) {
            // TRANSPLANT:PLANT:<name>:<id>:<faceUp>:<replacement>
            fun parts(id: String) = id.split(":").let { Triple(it[2], it[4].toBoolean(), it[5]) }
            val (name, faceUp) = parts(checkNotNull(decision.selectedChoiceId))
            val readyOther = faceUp && name != "Root_07_03"
            val alternative = decision.legalChoiceIds.map(::parts).any { (n, up) -> !up || n == "Root_07_03" }
            assertTrue(!readyOther || !alternative, "swapped a Ready card: $decision")
        }
    }

    @Test
    fun `Root & Scoot cycles only small Supply dice ahead of big ones`() {
        val game = CardPlayGame.play("Root_09_01", seed = 1) // seed 14, then 30 (R-11), 15 (R-12), 6 (R-15): card-play changes moved the game; then 1 (Wisps)
        game.assertPlayed()
        val decisions = game.decisions("DICE")
        assertTrue(decisions.isNotEmpty())
        for (decision in decisions) {
            val legal = decision.legalChoiceIds.flatMap(::sides)
            val chosen = sides(decision.selectedChoiceId)
            val expected = if (legal.none { it >= 8 }) emptyList() else legal.filter { it <= 6 }.sorted().take(3)
            assertEquals(expected, chosen.sorted(), "Supply $legal")
        }
    }

    @Test
    fun `Root Loot always draws the biggest Supply die`() {
        val game = CardPlayGame.play("Root_09_03", seed = 1) // seed 14 until R-12 changed that game; seed 15 until the Round cards changed that game
        game.assertPlayed()
        val decisions = game.decisions("DIE_SIZE")
        assertEquals(game.resolutions.size, decisions.size)
        for (decision in decisions) {
            val legal = decision.legalChoiceIds.map { it.substringAfterLast(":D").toInt() }
            assertEquals("DIE_SIZE:D${legal.max()}", decision.selectedChoiceId)
        }
        assertTrue(game.outputs.all { it.newHandDice == 1 }, "${game.outputs}")
    }

    @Test
    fun `Root Recall always Mulches the biggest Discard die`() {
        val game = CardPlayGame.play("Root_09_04", seed = 6) // seed 14, then 18 after R-12, then 6 after R-14; then 3 (Wisps); seed 3 until the Round cards changed that game
        game.assertPlayed()
        val decisions = game.decisions("DIE")
        assertTrue(decisions.isNotEmpty())
        for (decision in decisions) {
            assertEquals(decision.legalChoiceIds.flatMap(::sides).max(), sides(decision.selectedChoiceId).single(), "$decision")
        }
    }
}
