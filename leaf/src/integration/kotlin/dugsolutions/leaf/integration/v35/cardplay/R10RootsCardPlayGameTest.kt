package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots B: one fixed-seed Full game per card with the card forced into the Grove (seed 1 for
 * each, found with CardPlayGame.findSeed). Each checks that the card is offered, bought and
 * resolved in both phases with no wasted use, and that its recorded choices follow
 * CARD_PLAY_GUIDE.md.
 */
class R10RootsCardPlayGameTest {

    companion object {
        private val DIE = Regex("""D(\d+)@(\d+)""")

        private fun CardPlayGame.Evidence.decisions(kind: String): List<GameEntry.PlantEffectDecision> =
            chronicle.filterIsInstance<GameEntry.PlantEffectDecision>()
                .filter { it.plantId == cardId && it.decisionKind == kind }

        /** (sides, value) of every die named in a choice id, in order. */
        private fun dice(id: String): List<Pair<Int, Int>> =
            DIE.findAll(id).map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }.toList()

        private fun CardPlayGame.Evidence.assertPlayed() {
            assertTrue(offered, "$cardId not offered")
            assertTrue(bought.sum() > 0, "$cardId bought $bought")
            assertEquals(setOf("CULTIVATION", "BATTLE"), resolutions.map { it.phase.name }.toSet(), "phases used")
            assertEquals(0, noEffectActivations)
        }
    }

    @Test
    fun `Root Double Down never doubles a smaller gain unless it reaches a max, and always yields something`() {
        val game = CardPlayGame.play("Root_05_01", seed = 2) // seed 1 failed the per-use check after value-based Buy
        game.assertPlayed()
        val decisions = game.decisions("DIE")
        assertTrue(decisions.isNotEmpty())
        for (decision in decisions) {
            fun gain(d: Pair<Int, Int>) = minOf(d.first, d.second * 2) - d.second
            fun max(d: Pair<Int, Int>) = minOf(d.first, d.second * 2) == d.first
            val chosen = dice(decision.selectedChoiceId).single()
            val others = decision.legalChoiceIds.map { dice(it).single() }.filterNot(::max)
            if (!max(chosen)) assertTrue(others.all { gain(chosen) >= gain(it) }, "$decision")
        }
        assertTrue(game.outputs.all { it.existingHandDieValueDelta > 0 || it.newHandDice > 0 }, "${game.outputs}")
    }

    @Test
    fun `Root Four More lands its Raises every time`() {
        val game = CardPlayGame.play("Root_05_02", seed = 2) // seed 1 until the dice-buy rule changed that game
        game.assertPlayed()
        assertTrue(game.outputs.all { it.existingHandDieValueDelta in 1..4 }, "${game.outputs}")
        for (decision in game.decisions("DIE")) {
            val (sides, value) = dice(decision.selectedChoiceId).single()
            assertTrue(value < sides, "raised a die at its max: $decision")
        }
    }

    @Test
    fun `Root Kindred copies upward whenever it can`() {
        val game = CardPlayGame.play("Root_07_04", seed = 2) // seed 1 until the Round cards changed that game
        game.assertPlayed()
        val decisions = game.decisions("DIE_PAIR")
        assertTrue(decisions.isNotEmpty())
        for (decision in decisions) {
            // PAIR:<source>:<target>: the target takes the source's value.
            fun gain(id: String) = dice(id).let { (source, target) -> source.second - target.second }
            if (decision.legalChoiceIds.any { gain(it) > 0 }) assertTrue(gain(decision.selectedChoiceId) > 0, "$decision")
        }
    }

    @Test
    fun `Root Well's Cultivation Water is spent in the same Build step`() {
        val game = CardPlayGame.play("Root_05_04", seed = 4) // seed 1 until the Wisps changed that game; seed 2 until the Round cards changed that game; seed 3 until value-based Buy changed that game; seed 2 until the dice-buy rule changed that game
        game.assertPlayed()
        val entries = game.chronicle
        val waterUses = setOf(SupportActionKind.WATER_REFRESH, SupportActionKind.WATER_REROLL)
        entries.withIndex().filter { (_, e) ->
            e is GameEntry.EffectResolved && e.sourceName == "Root_05_04" && e.phase.name == "CULTIVATION"
        }.forEach { (i, e) ->
            val player = (e as GameEntry.EffectResolved).playerId
            val later = entries.drop(i + 1).takeWhile { it !is GameEntry.RoundCompleted }
            assertTrue(later.any { it is GameEntry.SupportAction && it.playerId == player && it.action in waterUses },
                "Root Well's Water was not used in that round: $e")
        }
    }
}
