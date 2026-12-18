package dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.GameProgressView
import dugsolutions.leaf.v35.player.decision.context.MulchView
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MulchCompostDecisionQualityTest {
    @Test
    fun `Mulch grades current rolls without a hard five cutoff`() {
        val low = die(0, 12, 2)
        val five = die(1, 12, 5)
        val six = die(2, 12, 6)
        val context = context(hand = listOf(low, five, six))

        val lowScore = MulchPriority.targetScore(context, low, 20).total
        val fiveScore = MulchPriority.targetScore(context, five, 20).total
        val sixScore = MulchPriority.targetScore(context, six, 20).total

        assertTrue(lowScore > fiveScore)
        assertTrue(fiveScore > sixScore)
        assertTrue(sixScore > -1000)
    }

    @Test
    fun `Mulch is worth the stored die's average plus the premium, less the face given up`() {
        val d8 = die(0, 8, 1)
        val context = context(hand = listOf(d8))
        // 4.5 + 3 - 1 = 6.5 pips over the origin; no Buy cost in reach.
        assertEquals(PipScale.ORIGIN + PipScale.points(6.5), MulchPriority.targetScore(context, d8, 0).total)
    }

    @Test
    fun `at the same face, a bigger die is the better Mulch`() {
        val d6 = die(0, 6, 3)
        val d20 = die(1, 20, 3)
        val context = context(hand = listOf(d6, d20))
        assertEquals(d20, MulchPriority.preferredTarget(context, 0))
    }

    @Test
    fun `Mulch exposes approximate natural recycle timing`() {
        val target = die(4, 12, 3)
        val context = context(
            hand = listOf(target),
            supply = listOf(die(0, 4, 1), die(1, 8, 4)),
            discard = listOf(die(2, 6, 3), die(3, 20, 7))
        )

        assertEquals(4, MulchPriority.timingObservation(context, target).approximateNaturalRecycleDraws)
    }

    @Test
    fun `Compost certification exposes existing permanent upgrade timing and guardrail concepts`() {
        val target = die(0, 4, 2)
        val context = context(
            hand = listOf(target, die(1, 20, 2)),
            upcoming = listOf(RoundCardType.BATTLE),
            cultivationRoundsRemaining = 3,
            graftBed = mapOf(DieSides.D6 to 1)
        )
        val observation = CompostPriority.certificationObservation(context, 4, developmentBonus = 7)

        assertEquals(target, observation.target)
        assertEquals(2, observation.permanentUpgradeSides)
        assertEquals(2, observation.currentRollOpportunityCost)
        assertEquals(3, observation.cultivationRoundsRemaining)
        assertTrue(observation.battleIsNext)
        assertTrue(observation.belowBuyPowerGuardrail)
        assertEquals(7, observation.developmentBonus)
        assertTrue(observation.score.adjustments.any { it.reason == "Current-round Buy threshold impact" })
    }

    private fun die(index: Int, sides: Int, value: Int) = DieView(index, sides, value)

    private fun context(
        hand: List<DieView> = emptyList(),
        supply: List<DieView> = emptyList(),
        discard: List<DieView> = emptyList(),
        mulch: List<MulchView> = emptyList(),
        upcoming: List<RoundCardType> = emptyList(),
        cultivationRoundsRemaining: Int? = null,
        graftBed: Map<DieSides, Int> = emptyMap()
    ): DecisionContext = DecisionContext.EMPTY.copy(
        phase = RoundCardType.CULTIVATION,
        progress = GameProgressView.EMPTY.copy(
            cultivationRoundsRemaining = cultivationRoundsRemaining,
            upcomingRoundTypes = upcoming
        ),
        self = DecisionContext.EMPTY.self.copy(
            board = DecisionContext.EMPTY.self.board.copy(
                hand = hand,
                supply = supply,
                discard = discard,
                mulch = mulch
            )
        ),
        grove = DecisionContext.EMPTY.grove.copy(graftBed = graftBed)
    )
}
