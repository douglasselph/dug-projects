package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.integration.v35.support.CardPlayGame
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots B: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases.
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

        private fun CardPlayGame.Sweep.hasDecisions(kind: String): Boolean = used.any { it.decisions(kind).isNotEmpty() }
    }

    /**
     * Cultivation targets are checked by pips gained. Battle targets are chosen by their effect on the Strikes
     * (designer, 17 Dec 2026), which the chronicle does not record; a designer scenario in
     * R10RootsCardPlayTest covers them (designer, 20 Dec 2026). Uses that need not gain: CardPlayGame.Evidence.mustGain.
     */
    @Test
    fun `Root Double Down never doubles a smaller gain in Cultivation unless it reaches a max, and always yields something`() {
        CardPlayGame.sweep("Root_05_01", covered = { it.phases == CardPlayGame.BOTH_PHASES && it.hasDecisions("DIE") }) { game ->
            for (decision in game.decisions("DIE").filter { it.phase.name == "CULTIVATION" }) {
                fun gain(d: Pair<Int, Int>) = minOf(d.first, d.second * 2) - d.second
                fun max(d: Pair<Int, Int>) = minOf(d.first, d.second * 2) == d.first
                val chosen = dice(decision.selectedChoiceId).single()
                val others = decision.legalChoiceIds.map { dice(it).single() }.filterNot(::max)
                if (!max(chosen)) assertTrue(others.all { gain(chosen) >= gain(it) }, "$decision")
            }
            assertEquals(game.resolutions.size, game.outputs.size, "every resolution is measured")
            game.resolutions.zip(game.outputs).filter { (use, _) -> game.mustGain(use) }.forEach { (_, output) ->
                assertTrue(output.existingHandDieValueDelta > 0 || output.newHandDice > 0, "gained nothing: $output")
            }
        }
    }

    @Test
    fun `Root Four More lands its Raises every time`() {
        CardPlayGame.sweep("Root_05_02") { game ->
            assertEquals(game.resolutions.size, game.outputs.size, "every resolution is measured")
            game.resolutions.zip(game.outputs).forEach { (use, output) ->
                val least = if (game.mustGain(use)) 1 else 0
                assertTrue(output.existingHandDieValueDelta in least..4, "$output")
            }
            for (decision in game.decisions("DIE")) {
                val (sides, value) = dice(decision.selectedChoiceId).single()
                assertTrue(value < sides, "raised a die at its max: $decision")
            }
        }
    }

    @Test
    fun `Root Kindred copies upward whenever it can`() {
        CardPlayGame.sweep("Root_07_04", covered = { it.phases == CardPlayGame.BOTH_PHASES && it.hasDecisions("DIE_PAIR") }) { game ->
            for (decision in game.decisions("DIE_PAIR")) {
                // PAIR:<source>:<target>: the target takes the source's value.
                fun gain(id: String) = dice(id).let { (source, target) -> source.second - target.second }
                if (decision.legalChoiceIds.any { gain(it) > 0 }) assertTrue(gain(decision.selectedChoiceId) > 0, "$decision")
            }
        }
    }

    @Test
    fun `Root Well's Cultivation Water is spent in the same Build step`() {
        CardPlayGame.sweep("Root_05_04") { game ->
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
}
