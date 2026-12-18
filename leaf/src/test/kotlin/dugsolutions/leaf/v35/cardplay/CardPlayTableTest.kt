package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** R-07: the per-card helper sets up a real position and reports the real Human Baseline's choices. */
class CardPlayTableTest {

    @Test
    fun `Battle position offers Ready Plants only and the Human Baseline picks a legal Main`() {
        val table = CardPlayTable(
            battle = true,
            grafts = listOf(CardPlayTable.Graft("Root_05_02"), CardPlayTable.Graft("Vine_09_01", ready = false))
        )
        val legal = table.legalBattleMains()
        assertTrue(BattleMainAction.ActivatePlant(table.plant("Root_05_02")) in legal)
        assertFalse(legal.any { (it as? BattleMainAction.ActivatePlant)?.card?.card?.name == "Vine_09_01" },
            "A face-down Plant cannot be activated")
        assertTrue(table.battleChoice() in legal)
    }

    @Test
    fun `resolve uses the Human Baseline's own choices and reports the change`() {
        val table = CardPlayTable(battle = true, grafts = listOf(CardPlayTable.Graft("Root_05_02")),
            hand = listOf(FixedEffectDie(8, 3), FixedEffectDie(6, 2)))
        val result = table.resolve("Root_05_02")
        assertEquals(listOf(3, 2), result.handBefore)
        assertEquals(4, result.handAfter.sum() - result.handBefore.sum(), "Root Four More distributes four raises")
        assertEquals(0, result.vpDelta)
        assertTrue(result.newEntries.any { it is GameEntry.EffectResolved && it.effect == GameEffect.DISTRIBUTE_FOUR_RAISES })
    }

    @Test
    fun `Build step reports the actor's first Main action`() {
        val table = CardPlayTable(battle = false, grafts = listOf(CardPlayTable.Graft("Root_05_02")),
            supply = List(4) { FixedEffectDie(6, 4) }, opponentSupply = List(2) { FixedEffectDie(6, 4) })
        val first = assertNotNull(table.buildChoice())
        assertTrue(first is CultivationMainAction, "Got $first")
    }

    @Test
    fun `a Plant with nothing to perform is offered only as a no-effect activation, and not chosen in Battle`() {
        // Bursting Blossom with no Ready Vine and no maximum die has no performable part.
        val table = CardPlayTable(battle = true,
            grafts = listOf(CardPlayTable.Graft("Vine_09_01", ready = false), CardPlayTable.Graft("Flower_17_01")))
        val activations = table.legalBattleMains().filterIsInstance<BattleMainAction.ActivatePlant>()
        assertTrue(activations.isNotEmpty() && activations.all { it.noEffect }, "$activations")
        assertFalse(table.battleChoice() is BattleMainAction.ActivatePlant)
    }
}
