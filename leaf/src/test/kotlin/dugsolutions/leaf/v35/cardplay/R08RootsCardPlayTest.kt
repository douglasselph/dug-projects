package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.player.decision.baseline.cultivation.DrawPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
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
        // A later Cultivation round makes keeping Transplant worth it (in the last round it is a near-tie).
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(TRANSPLANT), CardPlayTable.Graft("Vine_07_04", ready = false)),
            laterCultivationRounds = 1)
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
        assertEquals(PipScale.ORIGIN, table.activation(TRANSPLANT), "held: the Draw origin, below any Draw")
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
    fun `Loot scores as a Draw of the die it takes, and loses the tie when a plain Draw takes the same die`() {
        fun table(vararg supply: Int) = CardPlayTable(false, listOf(CardPlayTable.Graft(LOOT)), supply = dice(*supply))
        // Designer, 19 Dec 2026: Loot always scores as a Draw of the biggest Supply die.
        val big = table(4, 12)
        assertTrue(big.activation(LOOT) > DrawPriority.score(big.context()).total, "Loot of the D12 beats Drawing the D4")
        val card = big.plant(LOOT).card
        val adjustments = SCORERS.forPlant(card).playScore(big.context(), CardPhase.CULTIVATION, card.name).adjustments
        assertEquals(PipScale.points(6.5), adjustments.single { it.reason.startsWith("Draws the biggest") }.amount)
        // One size: the same die as a plain Draw, one point behind it (R-08: avoid Loot when a Draw does the same).
        val same = table(6, 6)
        assertEquals(DrawPriority.score(same.context()).total - 1, same.activation(LOOT), "a plain Draw wins the tie by one point")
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
        // R-12: a Mulch token is worth its die's average plus the Battle premium (weights file).
        val premium = PipEquivalents.current.mulchBattlePremium
        assertEquals(PipScale.ORIGIN + PipScale.points(6.5 + premium), score(4, 12))
        assertEquals(PipScale.ORIGIN + PipScale.points(4.5 + premium), score(8))
        assertEquals(PipScale.ORIGIN, score(4, 6))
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
