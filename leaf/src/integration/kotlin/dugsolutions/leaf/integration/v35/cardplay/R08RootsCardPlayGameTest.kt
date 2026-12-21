package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots A: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases unless the test says otherwise.
 */
class R08RootsCardPlayGameTest {

    companion object {
        private val SIDES = Regex("""D(\d+)@""")

        private fun CardPlayGame.Evidence.decisions(kind: String): List<GameEntry.PlantEffectDecision> =
            chronicle.filterIsInstance<GameEntry.PlantEffectDecision>()
                .filter { it.plantId == cardId && it.decisionKind.toString() == kind }

        private fun sides(id: String?): List<Int> = SIDES.findAll(id.orEmpty()).map { it.groupValues[1].toInt() }.toList()

        private fun CardPlayGame.Sweep.hasDecisions(kind: String): Boolean = used.any { it.decisions(kind).isNotEmpty() }
    }

    @Test
    fun `Root Transplant never swaps away a Ready card when something else could go`() {
        CardPlayGame.sweep("Root_07_03", covered = { it.phases == CardPlayGame.BOTH_PHASES && it.hasDecisions("TRANSPLANT") }) { game ->
            for (decision in game.decisions("TRANSPLANT")) {
                // TRANSPLANT:PLANT:<name>:<id>:<faceUp>:<replacement>
                fun parts(id: String) = id.split(":").let { Triple(it[2], it[4].toBoolean(), it[5]) }
                val (name, faceUp) = parts(checkNotNull(decision.selectedChoiceId))
                val readyOther = faceUp && name != "Root_07_03"
                val alternative = decision.legalChoiceIds.map(::parts).any { (n, up) -> !up || n == "Root_07_03" }
                assertTrue(!readyOther || !alternative, "swapped a Ready card: $decision")
            }
        }
    }

    /**
     * Since value-based Buy (18 Dec 2026) no game in seeds 1..300 used Root & Scoot in Cultivation: the Human
     * Baseline no longer buys dice below its average, so its Supply rarely has small dice to cycle. Coverage
     * is the Battle use; any Supply-dice choice that does occur is checked.
     */
    @Test
    fun `Root & Scoot is bought and used in Battle, and cycles only small Supply dice ahead of big ones`() {
        CardPlayGame.sweep("Root_09_01", covered = { "BATTLE" in it.phases }) { game ->
            for (decision in game.decisions("DICE")) {
                val legal = decision.legalChoiceIds.flatMap(::sides)
                val chosen = sides(decision.selectedChoiceId)
                val expected = if (legal.none { it >= 8 }) emptyList() else legal.filter { it <= 6 }.sorted().take(3)
                assertEquals(expected, chosen.sorted(), "Supply $legal")
            }
        }
    }

    @Test
    fun `Root Loot always draws the biggest Supply die`() {
        CardPlayGame.sweep("Root_09_03") { game ->
            val decisions = game.decisions("DIE_SIZE")
            assertEquals(game.resolutions.size, decisions.size)
            for (decision in decisions) {
                val legal = decision.legalChoiceIds.map { it.substringAfterLast(":D").toInt() }
                assertEquals("DIE_SIZE:D${legal.max()}", decision.selectedChoiceId)
            }
            assertTrue(game.outputs.all { it.newHandDice == 1 }, "${game.outputs}")
        }
    }

    @Test
    fun `Root Recall always Mulches the biggest Discard die`() {
        CardPlayGame.sweep("Root_09_04", covered = { it.phases == CardPlayGame.BOTH_PHASES && it.hasDecisions("DIE") }) { game ->
            for (decision in game.decisions("DIE")) {
                assertEquals(decision.legalChoiceIds.flatMap(::sides).max(), sides(decision.selectedChoiceId).single(), "$decision")
            }
        }
    }
}
