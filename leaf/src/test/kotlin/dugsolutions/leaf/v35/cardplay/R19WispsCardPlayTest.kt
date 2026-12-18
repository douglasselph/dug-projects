package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.WispsCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.CultivationSupportPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.context.ButterflyView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.OpponentView
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Wisps: the agreed human play (doc/policies/human-baseline/CARD_PLAY_GUIDE.md). A played Wisp gives up its
 * end-game VP, so each is played only when its measured gain beats that VP. The designer's own choices are in
 * `DesignerScenarioTest.Wisps`.
 */
class R19WispsCardPlayTest {

    companion object {
        private val POLICY = HumanBaselinePolicy()
        private val SCORERS = HumanBaselineCardScorerRegistry()
        private val WEIGHTS = PipEquivalents.current
        private val WISPS = WispCardRegistry(GameEffectConverter()).also { it.loadFromCsv("data/Wisp_Cards.csv") }

        private fun wisp(name: String) = SupportAction.PlayWisp(checkNotNull(WISPS.getCard(name)))

        /** Ten rounds in all, [roundsLeft] left; the Grove holds every Butterfly and six of each critter. */
        private fun context(
            roundsLeft: Int = 6,
            own: List<ButterflyView> = emptyList(),
            discard: List<Int> = emptyList(),
            hand: List<DieView> = emptyList(),
            opponents: List<Pair<Int, List<DieView>>> = listOf(1 to emptyList())
        ): DecisionContext {
            val base = DecisionContext.EMPTY
            return base.copy(
                phase = RoundCardType.CULTIVATION,
                progress = base.progress.copy(totalRounds = 10, roundsCompleted = 10 - roundsLeft, cultivationRoundsRemaining = 3),
                grove = base.grove.copy(butterflies = Butterfly.entries.filter { b -> own.none { it.butterfly == b } }, bees = 6, worms = 6),
                self = base.self.copy(board = base.self.board.copy(
                    butterflies = own, hand = hand, discard = discard.mapIndexed { i, s -> DieView(i, s, 1) }
                )),
                opponents = opponents.mapIndexed { i, (wisps, dice) ->
                    OpponentView(base.self.board.copy(id = PlayerId(i + 2), hand = dice), wispCount = wisps)
                }
            )
        }

        private fun score(context: DecisionContext, action: SupportAction) =
            CultivationSupportPriority.score(context, action, SCORERS, POLICY).total
    }

    @Test
    fun `an owned Butterfly gets one use per two rounds left, at least one`() {
        assertEquals(4, WispsCardPlay.butterflyUses(context(roundsLeft = 8)))
        assertEquals(2, WispsCardPlay.butterflyUses(context(roundsLeft = 3)))
        assertEquals(1, WispsCardPlay.butterflyUses(context(roundsLeft = 1)))
        assertEquals(4 * WEIGHTS.butterfly, WispsCardPlay.ownedButterfly(context(roundsLeft = 8)), 1e-9)
    }

    @Test
    fun `Alluring Nectar's Butterfly is worth more early than late`() {
        val early = FlowersACardPlay.sourceValue(context(roundsLeft = 8), null, Butterfly.RED)!!
        val late = FlowersACardPlay.sourceValue(context(roundsLeft = 1), null, Butterfly.RED)!!
        assertEquals(4 * WEIGHTS.butterfly + WEIGHTS.vp, early, 1e-9)
        assertEquals(WEIGHTS.butterfly + WEIGHTS.vp, late, 1e-9)
    }

    @Test
    fun `a Pollinating Wisp is kept when its Butterfly is already owned and Ready`() {
        val ready = context(own = listOf(ButterflyView(Butterfly.RED, isFaceUp = true)))
        assertEquals(0.0, WispsCardPlay.pollinatingPips(ready, GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY), 1e-9)
        assertTrue(score(ready, wisp("Wisp_Gain_Red")) < POLICY.cultivationDoneScore(ready))
        val spent = context(own = listOf(ButterflyView(Butterfly.RED, isFaceUp = false)))
        assertEquals(WEIGHTS.butterfly, WispsCardPlay.pollinatingPips(spent, GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY), 1e-9)
    }

    @Test
    fun `Wisp of Honor is kept when no opponent holds a Wisp`() {
        val none = context(opponents = listOf(0 to emptyList()))
        assertEquals(0.0, WispsCardPlay.honorPips(none, battle = false), 1e-9)
        assertTrue(score(none, wisp("Wisp_Award_VP")) < POLICY.cultivationDoneScore(none))
    }

    @Test
    fun `Wisp of Honor is kept for its 2 VP even when an opponent holds a Wisp`() {
        val one = context()
        assertTrue(score(one, wisp("Wisp_Award_VP")) < POLICY.cultivationDoneScore(one))
    }

    @Test
    fun `Pocketed Spark is worth the biggest Discard die's average roll`() {
        assertEquals(10.5, WispsCardPlay.pocketedSparkPips(context(discard = listOf(6, 20, 8))), 1e-9)
        assertEquals(0.0, WispsCardPlay.pocketedSparkPips(context()), 1e-9)
    }

    @Test
    fun `Pollen Theft in Cultivation swaps a D20 showing 2 for an opponent's D20 showing 18`() {
        val swap = context(hand = listOf(DieView(0, 20, 2)), opponents = listOf(1 to listOf(DieView(0, 20, 18))))
        assertTrue(score(swap, wisp("Wisp_Swap_Die")) > POLICY.cultivationDoneScore(swap))
        val nothing = context(hand = listOf(DieView(0, 20, 18)), opponents = listOf(1 to listOf(DieView(0, 20, 2))))
        assertTrue(score(nothing, wisp("Wisp_Swap_Die")) < POLICY.cultivationDoneScore(nothing))
    }
}
