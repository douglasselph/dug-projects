package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * R-08: the agreed human play for Root Transplant, Root Loot, Root Recall and Root & Scoot
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), with the real Human Baseline.
 */
class R08RootsCardPlayTest {

    companion object {
        private const val TRANSPLANT = "Root_07_03"
        private const val SCOOT = "Root_09_01"
        private const val LOOT = "Root_09_03"
        private const val RECALL = "Root_09_04"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        private fun dice(vararg sides: Int): List<Die> = sides.map { FixedEffectDie(it, 1) }

        /** The Human Baseline's activation score for [id] in this position. */
        private fun CardPlayTable.activation(id: String): Int {
            val card = plant(id).card
            return SCORERS.forPlant(card).playScore(context(), if (battle) CardPhase.BATTLE else CardPhase.CULTIVATION, card.name).total
        }

        private fun CardPlayTable.grafted(): List<String> = actor.creature.cards.map { it.card.name }
        private fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name
    }

    // Root Transplant: Vine Yield (7) has Low & Behold (9) as its +2; Transplant (7) has Root Loot (9).

    @Test
    fun `Transplant swaps another spent card and keeps itself`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = false)))
        table.resolve(TRANSPLANT)
        val after = table.grafted()
        assertTrue(TRANSPLANT in after && "Vine_09_01" in after && "Vine_07_04" !in after, "grafted: $after")
        assertTrue(table.actor.creature.cards.first { it.card.name == "Vine_09_01" }.isFaceUp)
    }

    @Test
    fun `Transplant swaps itself rather than a Ready card`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = true)))
        table.resolve(TRANSPLANT)
        val after = table.grafted()
        assertTrue("Vine_07_04" in after && LOOT in after && TRANSPLANT !in after, "grafted: $after")
    }

    @Test
    fun `Transplant is wanted more when a spent card can come back`() {
        val spent = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = false)))
        val ready = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = true)))
        // The table's only Cultivation round is the last, where swapping Transplant itself is fine (+5).
        assertEquals(45 + 20, spent.activation(TRANSPLANT))
        assertEquals(45 + 5, ready.activation(TRANSPLANT))
    }

    @Test
    fun `Transplant keeps itself for later when only a Ready card could be swapped`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = true)),
            laterCultivationRounds = 1)
        assertEquals(45 - 15, table.activation(TRANSPLANT))
    }

    @Test
    fun `Transplant reused by Vine and Again may swap the reused card away`() {
        // Designer, 16 Dec: the swap happens and Vine and Again's "stays spent" restore is skipped.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft("Vine_07_02"), CardPlayTable.Graft(TRANSPLANT, ready = false)))
        table.resolve("Vine_07_02")
        val after = table.actor.creature.cards.associate { it.card.name to it.isFaceUp }
        assertEquals(mapOf("Vine_07_02" to true, LOOT to true), after)
    }

    // Root Loot

    @Test
    fun `Loot draws the biggest Supply die`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(LOOT)), supply = dice(4, 6, 10, 12))
        table.resolve(LOOT)
        assertEquals(listOf(8, 6, 12), table.actor.dice.hand.map { it.sides })
        assertEquals(listOf(4, 6, 10), table.actor.dice.supply.map { it.sides }.sorted())
    }

    @Test
    fun `Loot is wanted only when it beats a plain Draw`() {
        fun score(vararg supply: Int) = CardPlayTable(false, listOf(CardPlayTable.Graft(LOOT)), supply = dice(*supply)).activation(LOOT)
        val big = score(4, 12)
        val same = score(6, 6)
        assertTrue(big > same, "D4+D12 $big vs D6+D6 $same")
        assertEquals(65 + 12, big, "base plus 3 points per expected pip over the D4 a Draw would take")
        assertEquals(65 - 15, same)
    }

    // Root Recall

    @Test
    fun `Recall Mulches the biggest Discard die`() {
        // A low-showing D4 must not beat a high-showing D8 (found in a seed-14 game).
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(RECALL)),
            discard = listOf(FixedEffectDie(4, 2), FixedEffectDie(8, 7)))
        table.resolve(RECALL)
        assertEquals(listOf(4), table.actor.dice.discard.map { it.sides })
    }

    @Test
    fun `Recall is wanted for a D8 or bigger, not for small dice`() {
        fun score(vararg discard: Int) = CardPlayTable(false, listOf(CardPlayTable.Graft(RECALL)), discard = dice(*discard)).activation(RECALL)
        assertEquals(55 + 12, score(4, 12))
        assertEquals(55 + 8, score(8))
        assertEquals(55 - 25, score(4, 6))
    }

    // Root & Scoot: Supply

    @Test
    fun `Scoot cycles the small dice at the front of the Supply`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(SCOOT)), supply = dice(10, 4, 12, 6, 4))
        table.resolve(SCOOT)
        assertEquals(listOf(10, 12), table.actor.dice.supply.map { it.sides }.sorted())
        assertEquals(listOf(4, 4, 6), table.actor.dice.discard.map { it.sides }.sorted())
    }

    @Test
    fun `Scoot keeps the Supply when nothing big waits behind`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(SCOOT)), supply = dice(4, 6, 6))
        table.resolve(SCOOT)
        assertEquals(3, table.actor.dice.supply.size)
        assertTrue(table.activation(SCOOT) < CardPlayTable(false, listOf(CardPlayTable.Graft(SCOOT)), supply = dice(4, 4, 12)).activation(SCOOT))
    }

    // Root & Scoot: Battle. Hand dice go TOP, MIDDLE in order.

    @Test
    fun `Scoot withdraws from a hopelessly lost Strike`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(SCOOT)),
            hand = listOf(FixedEffectDie(4, 1), FixedEffectDie(12, 11)),
            opponentHand = listOf(FixedEffectDie(20, 18), FixedEffectDie(6, 2)))
        assertEquals(SCOOT, table.battleChoice().plantName())
        val withdrawn = table.resolve(SCOOT).newEntries.filterIsInstance<GameEntry.RootAndScootWithdrawal>().map { it.row }
        assertEquals(listOf(StrikeRow.TOP), withdrawn)
    }

    @Test
    fun `Scoot is not played when only narrowly behind`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(SCOOT)),
            hand = listOf(FixedEffectDie(8, 3), FixedEffectDie(12, 11)),
            opponentHand = listOf(FixedEffectDie(8, 6), FixedEffectDie(6, 2)))
        assertFalse(table.battleChoice().plantName() == SCOOT, "chose Scoot while behind by only 3")
    }
}
