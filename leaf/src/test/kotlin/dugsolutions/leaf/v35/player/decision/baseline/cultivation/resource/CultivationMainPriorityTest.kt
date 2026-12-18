package dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.GroveView
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CultivationMainPriorityTest {

    @Test
    fun `Compost applies the supplied modest dice-development nudge`() {
        val context = context(
            hand = listOf(DieView(index = 0, sides = 4, value = 2)),
            grove = DecisionContext.EMPTY.grove.copy(
                graftBed = mapOf(DieSides.D6 to 1)
            )
        )

        val withoutNudge = CompostPriority.score(
            context = context,
            normalPurchasingPower = 2,
            developmentBonus = 0
        )
        val withNudge = CompostPriority.score(
            context = context,
            normalPurchasingPower = 2,
            developmentBonus = 9
        )

        assertEquals(withoutNudge.total + 9, withNudge.total)
        assertTrue(withNudge.adjustments.any {
            it.amount == 9 && it.reason == "Dice development is behind target"
        })
    }

    @Test
    fun `Compost applies a strong guardrail when it would leave less than five Buy power`() {
        val context = context(
            hand = listOf(DieView(index = 0, sides = 4, value = 2)),
            grove = DecisionContext.EMPTY.grove.copy(
                graftBed = mapOf(DieSides.D6 to 1)
            )
        )

        val score = requireNotNull(
            CompostPriority.targetScore(
                context = context,
                die = context.self.board.hand.single(),
                normalPurchasingPower = 4
            )
        )

        assertTrue(score.adjustments.any {
            it.amount == -40 && it.reason == "Preserve at least 5 Hand-die Buy power"
        })
    }

    @Test
    fun `Compost use percentage favors low rolls and makes repeated die commitments rarer`() {
        val lowRoll = context(
            hand = listOf(
                DieView(index = 0, sides = 4, value = 2),
                DieView(index = 1, sides = 20, value = 5)
            ),
            grove = DecisionContext.EMPTY.grove.copy(graftBed = mapOf(DieSides.D6 to 1))
        )
        val ordinaryRoll = context(
            hand = listOf(
                DieView(index = 0, sides = 4, value = 3),
                DieView(index = 1, sides = 20, value = 5)
            ),
            grove = DecisionContext.EMPTY.grove.copy(graftBed = mapOf(DieSides.D6 to 1))
        )
        val belowBuyFloor = context(
            hand = listOf(
                DieView(index = 0, sides = 4, value = 2),
                DieView(index = 1, sides = 20, value = 2)
            ),
            grove = DecisionContext.EMPTY.grove.copy(graftBed = mapOf(DieSides.D6 to 1))
        )

        assertEquals(75, CompostPriority.usePercentage(lowRoll, 7, mainActionsRemaining = 2))
        assertEquals(50, CompostPriority.usePercentage(ordinaryRoll, 8, mainActionsRemaining = 2))
        assertEquals(10, CompostPriority.usePercentage(belowBuyFloor, 4, mainActionsRemaining = 2))
        assertEquals(37, CompostPriority.usePercentage(lowRoll, 7, mainActionsRemaining = 1))
    }

    @Test
    fun `Mulch threshold scoring uses supplied normal purchasing power`() {
        val context = context(
            hand = listOf(DieView(index = 0, sides = 10, value = 2)),
            grove = DecisionContext.EMPTY.grove.copy(
                graftBed = mapOf(DieSides.D10 to 1)
            )
        )

        val protectedCrittersExcluded = MulchPriority.score(
            context = context,
            normalPurchasingPower = 7
        )
        val hypotheticalAllCrittersSpendable = MulchPriority.score(
            context = context,
            normalPurchasingPower = 11
        )

        // D10=2 is a legal Human-Baseline Mulch target. At power 7, removing
        // it does not lose the D10 Buy tier because that tier was not affordable.
        // At power 11, removing it drops purchasing power to 9 and loses D10: `buy.new_cost_reached` (3 pips).
        assertEquals(
            protectedCrittersExcluded.total - 12,
            hypotheticalAllCrittersSpendable.total
        )
    }

    @Test
    fun `Plant activation threshold scoring can use reserve-aware purchasing power`() {
        val context = context(
            hand = listOf(DieView(index = 0, sides = 10, value = 5)),
            bees = 2,
            worms = 1,
            grove = DecisionContext.EMPTY.grove.copy(
                graftBed = mapOf(DieSides.D8 to 1)
            )
        )
        val reserveAwarePower = HumanBaselinePolicy().normalPurchasingPower(context)

        val reserveAware = CardScoringHelpers.playScore(
            context = context,
            phase = CardPhase.CULTIVATION,
            effect = GameEffect.RAISE_DIE_PLUS_4,
            cardName = "test",
            base = 0,
            normalPurchasingPower = reserveAwarePower
        )
        val legacyAllCrittersSpendable = CardScoringHelpers.playScore(
            context = context,
            phase = CardPhase.CULTIVATION,
            effect = GameEffect.RAISE_DIE_PLUS_4,
            cardName = "test",
            base = 0
        )

        // Hand power 5 + a visible +4 crosses D8. Counting the protected
        // 2 Bees + 1 Worm instead starts at 10 and hides that threshold gain (weights file).
        assertEquals(legacyAllCrittersSpendable.total + PipEquivalents.current.points("buy.new_cost_reached"), reserveAware.total)
    }



    @Test
    fun `Compost target scoring does not skip a missing normal Upgrade size`() {
        val context = context(
            hand = listOf(
                DieView(index = 0, sides = 4, value = 1),
                DieView(index = 1, sides = 6, value = 2)
            ),
            grove = DecisionContext.EMPTY.grove.copy(
                graftBed = mapOf(DieSides.D8 to 1)
            )
        )

        val trashFallback = requireNotNull(CompostPriority.targetScore(
            context = context,
            die = context.self.board.hand[0],
            normalPurchasingPower = 3
        ))
        val normalUpgrade = requireNotNull(CompostPriority.targetScore(
            context = context,
            die = context.self.board.hand[1],
            normalPurchasingPower = 3
        ))
        assertTrue(trashFallback.adjustments.any { "Trash" in it.reason })
        assertTrue(normalUpgrade.adjustments.any { "Permanent" in it.reason })
        assertTrue(trashFallback.total < normalUpgrade.total)
    }



    private fun context(
        supply: List<DieView> = emptyList(),
        hand: List<DieView> = emptyList(),
        bees: Int = 0,
        worms: Int = 0,
        grove: GroveView = DecisionContext.EMPTY.grove
    ): DecisionContext = DecisionContext.EMPTY.copy(
        phase = RoundCardType.CULTIVATION,
        self = DecisionContext.EMPTY.self.copy(
            board = DecisionContext.EMPTY.self.board.copy(
                supply = supply,
                hand = hand,
                bees = bees,
                worms = worms
            )
        ),
        grove = grove
    )

}
