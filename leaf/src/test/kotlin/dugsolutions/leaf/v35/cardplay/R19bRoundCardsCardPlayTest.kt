package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleRoundEffectPriority
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round cards in Battle: the agreed human play (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), 1 point per pip.
 * The designer's own choices are in `DesignerScenarioTest.RoundCards`.
 */
class R19bRoundCardsCardPlayTest {
    companion object {
        private const val ORIGIN = 35
        private const val FOUR_MORE = "Root_05_02"
        private const val ROOT_CAUSE = "Root_09_02"

        private fun d(sides: Int, value: Int) = FixedEffectDie(sides, value)

        private fun score(context: DecisionContext, effect: GameEffect) = BattleRoundEffectPriority.score(context, effect)

        private fun withRoundsLeft(context: DecisionContext, rounds: Int) =
            context.copy(progress = context.progress.copy(cultivationRoundsRemaining = rounds))
    }

    @Test
    fun `Endure is worth the lasting worth of the dice Doom would trash`() {
        // Top: my D8 showing 1 is the row's lowest die.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
            hand = listOf(d(8, 1), d(6, 6), d(4, 4)), opponentHand = listOf(d(8, 8), d(6, 2), d(4, 1)))
        val context = withRoundsLeft(table.context(), 4)
        // D8 4.5 x 0.25 x 4 = 4.5; the Bottom D4 showing 1 is theirs.
        assertEquals(ORIGIN + 5, score(context, GameEffect.SPARE_OWN_DOOMED_DICE).total)
        assertEquals(ORIGIN, score(withRoundsLeft(context, 0), GameEffect.SPARE_OWN_DOOMED_DICE).total)
    }

    @Test
    fun `Sunlight is spent now on a Ready Plant that turns a Strike, else kept at the token worth`() {
        // Middle: losing 3 to 6; Root Four More's +4 turns it.
        val ready = CardPlayTable(true, listOf(CardPlayTable.Graft(FOUR_MORE)),
            hand = listOf(d(8, 8), d(6, 3), d(4, 4)), opponentHand = listOf(d(8, 2), d(6, 6), d(4, 1)))
        val now = score(ready.context(), GameEffect.GAIN_SUNLIGHT_TOKEN)
        assertTrue(now.adjustments.any { "spent on another Ready Plant now" in it.reason }, "$now")

        val spent = CardPlayTable(true, listOf(CardPlayTable.Graft(FOUR_MORE, ready = false)),
            hand = listOf(d(8, 8), d(6, 3), d(4, 4)), opponentHand = listOf(d(8, 2), d(6, 6), d(4, 1)))
        val kept = score(spent.context(), GameEffect.GAIN_SUNLIGHT_TOKEN)
        assertTrue(kept.adjustments.any { "kept, at the token worth" in it.reason }, "$kept")
        assertTrue(now.total > kept.total, "now $now vs kept $kept")
    }

    @Test
    fun `Bubble is worth the lasting difference between the Discard die and its upgrade`() {
        val base = DecisionContext.EMPTY
        val context = base.copy(
            phase = RoundCardType.BATTLE,
            progress = base.progress.copy(cultivationRoundsRemaining = 4),
            grove = base.grove.copy(graftBed = mapOf(DieSides.D12 to 1)),
            self = base.self.copy(board = base.self.board.copy(discard = listOf(DieView(0, 10, 1))))
        )
        // D10 to D12: (6.5 - 5.5) x 0.25 x 4 = 1.
        assertEquals(ORIGIN + 1, score(context, GameEffect.UPGRADE_DISCARD_IN_PLACE).total)
    }

    @Test
    fun `gaining Water in Battle is worth a kept Water`() {
        assertEquals(ORIGIN + 7, score(DecisionContext.EMPTY, GameEffect.GAIN_WATER_TOKEN).total)
    }

    @Test
    fun `a die gained for good is worth less each Battle as Cultivation rounds run out`() {
        val context = DecisionContext.EMPTY.copy(phase = RoundCardType.BATTLE)
        val values = listOf(4, 2, 0).map { BattleRoundEffectPriority.lastingDiePips(withRoundsLeft(context, it), 20) }
        assertEquals(listOf(10.5, 5.25, 0.0), values)
        assertEquals(0, score(withRoundsLeft(context, 0), GameEffect.GAIN_D20_TO_DISCARD).total)
        assertEquals(ORIGIN + values[1].roundToInt(), score(withRoundsLeft(context, 2), GameEffect.GAIN_D20_TO_DISCARD).total)
    }
}
