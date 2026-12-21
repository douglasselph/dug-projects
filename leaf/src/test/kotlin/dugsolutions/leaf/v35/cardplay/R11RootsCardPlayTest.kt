package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.SequenceEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleUtilityPolicy
import dugsolutions.leaf.v35.player.decision.baseline.battle.RootsCBattlePriority
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.DrawPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Roots C: the agreed human play for Root on a Roll, Root Awakening, Root Appreciation and Root Cause
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), scored on the one value scale: expected pips gained,
 * measured like a Cultivation Draw. Battle hands are placed High, Mid, Low in order, for both players.
 */
class R11RootsCardPlayTest {

    companion object {
        private const val ON_A_ROLL = "Root_05_03"
        private const val AWAKENING = "Root_07_01"
        private const val APPRECIATION = "Root_07_02"
        private const val CAUSE = "Root_09_02"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        private fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        private fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        private fun CardPlayTable.score(id: String) =
            PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy())
        private fun CardPlayTable.draw() = DrawPriority.score(context()).total

        /** A Cultivation table with a D10 to draw, so Draw is a real alternative. */
        private fun cultivation(id: String, hand: List<Die>) =
            CardPlayTable(false, listOf(CardPlayTable.Graft(id)), hand = hand, supply = listOf(d(10, 5)), laterCultivationRounds = 1)
    }

    // Root on a Roll

    @Test
    fun `On a Roll rerolls the die with the most to gain, not only a 1 or 2`() {
        // D20@5 expects 11.5 (+6.5); D6@2 expects 4.5 (+2.5).
        val table = cultivation(ON_A_ROLL, listOf(SequenceEffectDie(6, 2, 4), SequenceEffectDie(20, 5, 12), d(8, 6)))
        table.resolve(ON_A_ROLL)
        assertEquals(listOf("D6=2", "D20=12", "D8=6"), table.values())
    }

    @Test
    fun `On a Roll is held when no die is below its 3-plus average`() {
        val table = cultivation(ON_A_ROLL, listOf(d(8, 7), d(6, 5), d(4, 4)))
        assertTrue(table.score(ON_A_ROLL).total < table.draw(), "${table.score(ON_A_ROLL)}")
    }

    @Test
    fun `designer scenario - Cultivation, On a Roll's only die is a D6 showing 6 - the forced reroll scores a loss`() {
        // Designer, 20 Dec 2026: rerolling a 6 on a D6 evaluates negatively; it does not bottom out at zero.
        // Rerolling until 3+ expects 4.5, so the reroll loses 1.5 pips.
        val score = cultivation(ON_A_ROLL, listOf(d(6, 6))).score(ON_A_ROLL)
        assertEquals(PipScale.points(-1.5), score.adjustments.first { it.reason.startsWith("Best expected reroll gain") }.amount, "$score")
    }

    // Root Awakening

    @Test
    fun `Awakening upgrades the die showing 3 two steps for the biggest gain now`() {
        // D10@3 becomes a D20 (expects 10.5, +7.5); D4@3 would become a D8 (+1.5).
        val table = cultivation(AWAKENING, listOf(d(4, 3), d(10, 3), d(12, 7)))
        table.resolve(AWAKENING)
        assertTrue(table.actor.dice.hand.any { it.sides == 20 }, "${table.values()}")
        assertTrue(table.actor.dice.hand.none { it.sides == 10 }, "${table.values()}")
    }

    @Test
    fun `a card that gains nothing gets no credit for moving toward the all-Spent Refresh`() {
        // Seed 1 found this: D4@4 and D6@6 (D12@3 cannot take two steps) scored above a D4 Draw on Refresh credit alone.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(AWAKENING)),
            hand = listOf(d(4, 4), d(6, 6), d(12, 3)), supply = listOf(d(4, 2)), laterCultivationRounds = 1)
        val score = table.score(AWAKENING)
        assertTrue(score.adjustments.none { it.reason == "Shared Creature Refresh Value" }, "$score")
        assertTrue(score.total < table.draw(), "$score draw=${table.draw()}")
    }

    @Test
    fun `Awakening sets a loss now against the lasting upgrade`() {
        // Designer, 17 Dec (R-12): the upgraded die is kept, so Awakening gets the lasting-upgrade credit like
        // any upgrade. D4@4 to D6 expects 3.5, a loss of half a pip now, set against that credit.
        val table = cultivation(AWAKENING, listOf(d(8, 7), d(6, 5), d(4, 4)))
        val score = table.score(AWAKENING)
        assertEquals(PipScale.points(-0.5), score.adjustments.first { it.reason.startsWith("Best upgraded die") }.amount)
        assertTrue(score.adjustments.any { it.reason == "Upgrade remains useful in later rounds" }, "$score")
        assertTrue(score.adjustments.any { it.reason == "Behind permanent dice-development target" }, "$score")
    }

    // Root Cause

    @Test
    fun `Root Cause flips the die with the biggest gain and beats a Draw`() {
        val table = cultivation(CAUSE, listOf(d(6, 1), d(20, 4), d(4, 1)))
        assertTrue(table.score(CAUSE).total > table.draw())
        table.resolve(CAUSE)
        assertEquals(listOf("D6=1", "D20=17", "D4=1"), table.values())
    }

    @Test
    fun `Root Cause is held when no flip gains`() {
        val table = cultivation(CAUSE, listOf(d(8, 7), d(6, 5), d(4, 4)))
        assertTrue(table.score(CAUSE).total < table.draw(), "${table.score(CAUSE)}")
    }

    @Test
    fun `designer scenario - Cultivation, Root Cause can only flip a D6 showing 6 or a D10 showing 7 - the forced flip scores a loss`() {
        // Designer, 20 Dec 2026: moving a 6 to a 1 evaluates negatively; it does not bottom out at zero.
        // D6@6 flips to 1 (-5) and D10@7 to 4 (-3), so the best flip still loses 3 pips (seed 32 found this).
        val score = cultivation(CAUSE, listOf(d(6, 6), d(10, 7))).score(CAUSE)
        assertEquals(PipScale.points(-3.0), score.adjustments.first { it.reason == "Best opposite-face gain" }.amount, "$score")
    }

    // Root Appreciation

    @Test
    fun `Appreciation is worth the purchase value its Worms add, more with Worms held`() {
        fun gainPoints(worms: Int): Int {
            val table = cultivation(APPRECIATION, listOf(d(8, 4), d(6, 3)))
            repeat(worms) { table.actor.critters.add(Critter.WORM) }
            return table.score(APPRECIATION).adjustments.single { it.reason == "Purchase value the new and boosted Worms add" }.amount
        }
        assertEquals(8, gainPoints(0)) // one Worm worth 2
        assertEquals(16, gainPoints(2)) // three Worms worth 2 instead of two worth 1
    }

    @Test
    fun `Appreciation in Battle is scored by the Strike its Worms can swing`() {
        // Behind Low 2 to 3: the new Worm (worth 2) wins it; with every Strike safely won it changes nothing.
        val close = CardPlayTable(true, listOf(CardPlayTable.Graft(APPRECIATION)),
            hand = listOf(d(8, 7), d(6, 5), d(4, 2)), opponentHand = listOf(d(8, 2), d(6, 1), d(4, 3)))
        val safe = CardPlayTable(true, listOf(CardPlayTable.Graft(APPRECIATION)),
            hand = listOf(d(8, 7), d(6, 5), d(12, 9)), opponentHand = listOf(d(8, 2), d(6, 1), d(4, 1)))
        val effect = GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT
        val closeScore = checkNotNull(RootsCBattlePriority().score(close.context(), effect))
        val safeScore = checkNotNull(RootsCBattlePriority().score(safe.context(), effect))
        assertTrue(closeScore.total > safeScore.total, "close=$closeScore safe=$safeScore")
        assertTrue(closeScore.total > BattleUtilityPolicy.ORIGIN, "$closeScore")
    }

    @Test
    fun `Awakening in Battle is scored over the upgraded die's faces`() {
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(AWAKENING)),
            hand = listOf(d(8, 3), d(6, 2), d(12, 6)), opponentHand = listOf(d(8, 5), d(6, 1), d(4, 2)))
        val score = checkNotNull(RootsCBattlePriority().score(table.context(), GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW))
        assertTrue(score.adjustments.any { it.reason.startsWith("Expected Strike consequence of the upgraded die") }, "$score")
        assertTrue(score.total > BattleUtilityPolicy.ORIGIN, "$score")
    }
}
