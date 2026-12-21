package dugsolutions.leaf.integration.v35.cardplay

import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.integration.v35.support.CardPlayGame
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Vines A: each test sweeps seeds with the card forced into the Grove (CardPlayGame.sweep: a random start in
 * normal runs, every seed in cardPlayExhaustiveTest). Every game that uses the card is checked for no
 * wasted use and the card's agreed play (CARD_PLAY_GUIDE.md); the sweep must also see it used in both phases unless the test says otherwise.
 */
class R13VinesCardPlayGameTest {

    @Test
    fun `Shift Happens is bought and used in both phases`() {
        CardPlayGame.sweep("Vine_07_01")
    }

    @Test
    fun `Vine and Again is bought and used in both phases`() {
        CardPlayGame.sweep("Vine_07_02")
    }

    @Test
    fun `Vine and Punishment is bought and used in both phases`() {
        CardPlayGame.sweep("Vine_07_03")
    }

    /**
     * Cultivation coverage only: no game in seeds 1..60 used Vine Yield in Battle, where a VP (5 points) is
     * below any Raise that changes a Strike (designer scenarios) and a 1 sitting in a Strike is rare.
     * A use with no 1 showing gains no VP but spends the Plant toward a Refresh, which counts even when the card
     * gains nothing (designer, 17 Dec 2026; confirmed for Vine Yield 20 Dec 2026). So each use gains VP or
     * comes straight from an activation, by Main Action or Growth Pop, that spent the Plant.
     */
    @Test
    fun `Vine Yield is activated, and each use gains VP or spends the Plant toward a Refresh`() {
        CardPlayGame.sweep("Vine_07_04", covered = { "CULTIVATION" in it.phases }) { game ->
            assertEquals(game.resolutions.size, game.outputs.size, "every resolution is measured")
            val uses = game.chronicle.withIndex().filter { (_, e) -> e is GameEntry.EffectResolved && e.sourceName == "Vine_07_04" }
            uses.zip(game.outputs).forEach { (use, output) ->
                val player = (use.value as GameEntry.EffectResolved).playerId
                val activation = game.chronicle.getOrNull(use.index - 1).let {
                    (it is GameEntry.MainAction && it.playerId == player && it.action == MainActionKind.ACTIVATE_PLANT) ||
                        (it is GameEntry.SupportAction && it.playerId == player && it.action == SupportActionKind.GROWTH_POP)
                }
                assertTrue(output.immediateVpDelta > 0 || activation, "no VP and no activation spent the Plant: $output")
            }
        }
    }
}
