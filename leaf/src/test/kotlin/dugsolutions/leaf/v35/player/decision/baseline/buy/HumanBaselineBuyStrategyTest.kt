package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.buy.*
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Critter
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Value-based Human Baseline Buy (designer, 18 Dec 2026). Designer choices are in DesignerScenarioTest. */
class HumanBaselineBuyStrategyTest {

    @Nested
    inner class Planning {
        @Test
        fun `the planned dice group is the payment`() {
            val root5 = plant("Root_05_02", PlantType.ROOT, 5, GameEffect.DISTRIBUTE_FOUR_RAISES)
            val context = context(
                plantCards = emptyList(),
                dice = listOf(DieView(0, 6, 5), DieView(1, 6, 5), DieView(2, 6, 1))
            )
            val options = listOf(BuyItem.Plant(root5))
            val strategy = strategy()
            val choice = strategy.choosePurchase(ChoosePurchaseRequest(options, context, marketOptions = options))
            assertEquals(BuyItem.Plant(root5), assertIs<BuyChoice.Purchase>(choice).item)

            val payment = strategy.choosePayment(
                ChoosePaymentRequest(
                    item = BuyItem.Plant(root5),
                    availableDice = context.self.board.hand.map { BuyDieResource(it.sides, it.value) },
                    availableCritters = emptyList(),
                    context = context
                )
            )
            assertEquals(listOf(BuyDieResource(6, 5)), payment.dice)
        }

        @Test
        fun `planner can project a Flower becoming legal after buying a Vine`() {
            val vine11 = plant("Vine_11_04", PlantType.VINE, 11, GameEffect.SET_DIE_UP_TO_D12_TO_MAX)
            val flower17 = plant("Flower_17_04", PlantType.FLOWER, 17, GameEffect.DRAW_TWO_DICE)
            val context = context(plantCards = emptyList(), dice = listOf(DieView(0, 12, 11), DieView(1, 20, 17)))
            val market = listOf(BuyItem.Plant(vine11), BuyItem.Plant(flower17))

            val planned = planner().plan(ChoosePurchaseRequest(listOf(BuyItem.Plant(vine11)), context, marketOptions = market))

            assertEquals(listOf<BuyItem>(BuyItem.Plant(vine11), BuyItem.Plant(flower17)), planned.map { it.item })
        }

        @Test
        fun `planner never returns more than two purchases`() {
            val root5 = plant("Root_05_02", PlantType.ROOT, 5, GameEffect.DISTRIBUTE_FOUR_RAISES)
            val context = context(plantCards = emptyList(), dice = List(4) { DieView(it, 6, 5) })
            val market = listOf(BuyItem.Plant(root5), BuyItem.Die(DieSides.D10))

            val planned = planner().plan(ChoosePurchaseRequest(market, context, marketOptions = market))

            assertTrue(planned.size in 1..2)
        }

        @Test
        fun `a die below the dice average is not bought by a player with enough dice`() {
            val base = context(dice = listOf(DieView(0, 6, 4), DieView(1, 6, 1)))
            val context = base.copy(self = base.self.copy(board = base.self.board.copy(supply = List(3) { DieView(it + 2, 8, 1) })))
            val market = listOf(BuyItem.Die(DieSides.D4))

            assertEquals(BuyChoice.Done, strategy().choosePurchase(ChoosePurchaseRequest(market, context, marketOptions = market)))
        }

        @Test
        fun `a player short of dice buys even a small die`() {
            val context = context(dice = listOf(DieView(0, 6, 4), DieView(1, 6, 1)))
            val market = listOf(BuyItem.Die(DieSides.D4))

            val choice = strategy().choosePurchase(ChoosePurchaseRequest(market, context, marketOptions = market))

            assertEquals(BuyItem.Die(DieSides.D4), assertIs<BuyChoice.Purchase>(choice).item)
        }

        @Test
        fun `Critters top up a purchase only when the dice fall short, and their held worth counts against it`() {
            val base = context(dice = listOf(DieView(0, 10, 9)), worms = 1, bees = 1)
            val context = base.copy(self = base.self.copy(board = base.self.board.copy(supply = List(3) { DieView(it + 1, 4, 1) })))
            val market = listOf(BuyItem.Die(DieSides.D10))

            val planned = planner().plan(ChoosePurchaseRequest(market, context, marketOptions = market))

            // A Worm (held worth 2) bridges the one point short; a Bee (worth 3) would cost more.
            assertEquals(listOf(BuyCritterResource(Critter.WORM, 1)), planned.single().payment.critters)
        }

        @Test
        fun `the chosen plan and its rivals are recorded with their worth in pips`() {
            val recorded = mutableListOf<DecisionReasoning>()
            val root5 = plant("Root_05_02", PlantType.ROOT, 5, GameEffect.DISTRIBUTE_FOUR_RAISES)
            val context = context(plantCards = emptyList(), dice = listOf(DieView(0, 6, 5)))
            val market = listOf(BuyItem.Plant(root5))

            strategy(sink = { recorded += it }).choosePurchase(ChoosePurchaseRequest(market, context, marketOptions = market))

            val reasoning = recorded.single()
            assertEquals("buy-plan", reasoning.observations["decisionFamily"])
            assertTrue(reasoning.adjustments.any { it.reason.contains("Effect gains") })
        }
    }

    @Nested
    inner class Payment {
        @Test
        fun `no offered purchases returns Done`() {
            assertEquals(BuyChoice.Done, strategy().choosePurchase(ChoosePurchaseRequest(options = emptyList(), context = context())))
        }

        @Test
        fun `a payment outside a plan spends the least Critter worth, then overpays least`() {
            val chosen = strategy().choosePayment(
                ChoosePaymentRequest(
                    item = BuyItem.Die(DieSides.D8),
                    availableDice = listOf(BuyDieResource(6, 6), BuyDieResource(4, 3)),
                    availableCritters = listOf(BuyCritterResource(Critter.BEE, 2), BuyCritterResource(Critter.WORM, 1)),
                    context = context()
                )
            )
            assertEquals(listOf(BuyDieResource(6, 6), BuyDieResource(4, 3)), chosen.dice)
            assertTrue(chosen.critters.isEmpty())
        }

        @Test
        fun `a payment that must use a Critter prefers the Worm`() {
            val chosen = strategy().choosePayment(
                ChoosePaymentRequest(
                    item = BuyItem.Die(DieSides.D8),
                    availableDice = listOf(BuyDieResource(8, 7)),
                    availableCritters = listOf(BuyCritterResource(Critter.BEE, 2), BuyCritterResource(Critter.WORM, 1)),
                    context = context()
                )
            )
            assertEquals(listOf(BuyCritterResource(Critter.WORM, 1)), chosen.critters)
        }

        @Test
        fun `complete payment candidates prefer exact sufficient payment`() {
            val chosen = strategy().choosePayment(
                ChoosePaymentRequest(
                    item = BuyItem.Die(DieSides.D6),
                    availableDice = listOf(BuyDieResource(sides = 4, value = 4), BuyDieResource(sides = 6, value = 6)),
                    availableCritters = emptyList(),
                    context = context()
                )
            )
            assertEquals(listOf(BuyDieResource(6, 6)), chosen.dice)
        }
    }

    private fun planner() = HumanBaselineBuyPlanner(
        policy = HumanBaselinePolicy(buyCloseCallBandValue = 0.0),
        cardScorers = HumanBaselineCardScorerRegistry(),
        purchaseScoreModifier = PurchaseScoreModifier.NONE,
        strategyRandomizer = QueueRandomizer(0)
    )

    private fun strategy(
        randomizer: StrategyRandomizer = QueueRandomizer(0),
        policy: HumanBaselinePolicy = HumanBaselinePolicy(buyCloseCallBandValue = 0.0),
        sink: DecisionReasoningSink = DecisionReasoningSink.NONE
    ) = HumanBaselineBuyStrategy(
        scoreEngine = BaselineScoreEngine(randomizer = randomizer, reasoningSink = sink),
        strategyRandomizer = randomizer,
        policy = policy
    )

    private fun context(
        plantCards: List<CreatureCardView> = listOf(view(plant("Root_05_01", PlantType.ROOT, 5, GameEffect.DOUBLE_ONE_DIE))),
        dice: List<DieView> = listOf(DieView(0, 20, 10), DieView(1, 20, 10)),
        bees: Int = 0,
        worms: Int = 0,
        cultivationRoundsRemaining: Int = 6,
        battleRoundsRemaining: Int = 3,
        finalCultivationRound: Boolean = false
    ): DecisionContext = DecisionContext.EMPTY.copy(
        phase = RoundCardType.CULTIVATION,
        progress = DecisionContext.EMPTY.progress.copy(
            cultivationRoundsRemaining = cultivationRoundsRemaining,
            battleRoundsRemaining = battleRoundsRemaining,
            isFinalCultivationRound = finalCultivationRound
        ),
        self = DecisionContext.EMPTY.self.copy(
            board = DecisionContext.EMPTY.self.board.copy(
                id = PlayerId(1),
                hand = dice,
                bees = bees,
                worms = worms,
                creature = plantCards
            )
        )
    )

    private fun plant(name: String, type: PlantType, cost: Int, effect: GameEffect) = PlantCard(
        quantity = 6,
        name = name,
        title = name,
        type = type,
        cost = cost,
        lineIcon = null,
        vpIcon = "",
        typeIcon = "",
        fgColor = "",
        textColor = "",
        fullImage = "",
        backgroundImage = "",
        cardBackgroundImage = "",
        effect = effect,
        scoringRule = PlantScoringRule.Fixed(1)
    )

    private fun view(card: PlantCard) = CreatureCardView(
        id = CreatureCardId(1),
        name = card.name,
        title = card.title,
        type = card.type,
        cost = card.cost,
        effect = card.effect,
        scoringRule = card.scoringRule,
        side = CreatureSide.LEFT,
        position = CreaturePosition(-1, 0),
        facing = CreatureCard.Facing.FACE_UP,
        isSnippable = true
    )

    private class QueueRandomizer(vararg values: Int) : StrategyRandomizer {
        private val values = ArrayDeque(values.toList())
        override fun nextInt(until: Int): Int {
            val value = if (values.isEmpty()) 0 else values.removeFirst()
            require(value in 0 until until) { "Scripted strategy random value $value is outside 0 until $until" }
            return value
        }
    }
}
