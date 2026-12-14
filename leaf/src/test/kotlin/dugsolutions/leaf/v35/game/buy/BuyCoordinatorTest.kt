package dugsolutions.leaf.v35.game.buy

import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.chronicle.domain.BuyDecisionOutcome
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.GraftResolver
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.plant.PlantValueResolver
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyCritterResource
import dugsolutions.leaf.v35.player.decision.buy.BuyDieResource
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.BuyPayment
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.buy.ChoosePaymentRequest
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.dice.PlayerDice
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Critter
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BuyCoordinatorTest {

    @Test
    fun execute_processesPlayersInBuyOrderAndAllowsImmediateDone() {
        val calls = mutableListOf<Int>()
        val firstStrategy = strategy(
            purchase = { calls.add(1); BuyChoice.Done }
        )
        val secondStrategy = strategy(
            purchase = { calls.add(2); BuyChoice.Done }
        )
        val first = player(1, listOf(die(20, 15)), firstStrategy)
        val second = player(2, listOf(die(20, 20)), secondStrategy)
        val fixture = fixture(first, second)

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(listOf(2, 1), result.order.map { it.value })
        assertEquals(listOf(2, 1), calls)
        assertTrue(result.purchases.isEmpty())
        val buyOrder = fixture.game.chronicle.entries.filterIsInstance<GameEntry.BuyOrder>().single()
        assertEquals(PlayerId(2), buyOrder.order.first())
        assertEquals(
            listOf(DieSides.D20 to 20),
            buyOrder.resources.first { it.playerId == PlayerId(2) }.dice.map { it.sides to it.value }
        )
        assertEquals(
            listOf(DieSides.D20 to 15),
            buyOrder.resources.first { it.playerId == PlayerId(1) }.dice.map { it.sides to it.value }
        )
        val decisions = fixture.game.chronicle.entries.filterIsInstance<GameEntry.BuyDecision>()
        assertEquals(2, decisions.size)
        assertEquals(listOf(PlayerId(2), PlayerId(1)), decisions.map { it.playerId })
        assertTrue(decisions.all { it.outcome == BuyDecisionOutcome.PLAYER_DONE })
        assertEquals(20, decisions.first { it.playerId == PlayerId(2) }.purchasingPower)
        assertTrue(decisions.all { it.plants.isNotEmpty() })
        assertTrue(decisions.flatMap { it.plants }.all { it.remainingSupply > 0 })
    }

    @Test
    fun execute_buyOrderSnapshotsAllSpendableCrittersWithCurrentValues() {
        val first = player(1, listOf(die(8, 7), die(4, 3)), doneStrategy())
        first.critters.add(Critter.BEE).add(Critter.WORM)
        first.critterValues.boostForRound(Critter.WORM, 2)
        val second = player(2, listOf(die(6, 6)), doneStrategy())
        val fixture = fixture(first, second)

        fixture.coordinator.execute(fixture.game)

        val snapshot = fixture.game.chronicle.entries
            .filterIsInstance<GameEntry.BuyOrder>()
            .single()
            .resources
            .first { it.playerId == PlayerId(1) }

        assertEquals(10, snapshot.dice.sumOf { it.value })
        assertEquals(listOf(Critter.BEE to 2, Critter.WORM to 3), snapshot.critters.map { it.critter to it.value })
        assertEquals(15, snapshot.total)
    }

    @Test
    fun execute_playerCanMakeMultiplePurchasesAndOptionsRegenerate() {
        var purchaseCall = 0
        val buyerStrategy = strategy(
            purchase = { request ->
                purchaseCall++
                when (purchaseCall) {
                    1 -> BuyChoice.Purchase(request.options.filterIsInstance<BuyItem.Die>().first { it.sides == DieSides.D6 })
                    2 -> BuyChoice.Purchase(request.options.filterIsInstance<BuyItem.Die>().first { it.sides == DieSides.D8 })
                    else -> BuyChoice.Done
                }
            },
            payment = { request ->
                BuyPayment(dice = listOf(request.availableDice.first { it.value == request.cost }))
            }
        )
        val buyer = player(1, listOf(die(6, 6), die(8, 8), die(20, 20)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(listOf(DieSides.D6, DieSides.D8), result.purchases.map { (it.item as BuyItem.Die).sides })
        assertEquals(8, fixture.game.grove.graftBed.count(DieSides.D6))
        assertEquals(8, fixture.game.grove.graftBed.count(DieSides.D8))
        assertEquals(1, buyer.dice.handSize)
        assertEquals(4, buyer.dice.discardSize)
        assertEquals(3, buyerStrategy.purchaseRequests.size)
        assertFalse(buyerStrategy.paymentRequests[1].availableDice.any { it.value == 6 })
        assertTrue(
            buyerStrategy.purchaseRequests[1].options
                .filterIsInstance<BuyItem.Die>()
                .any { it.sides == DieSides.D8 }
        )
    }

    @Test
    fun execute_HumanBaselineCanMakeMultiplePurchasesUntilHandCanNoLongerBuy() {
        val dieOnlyPolicy = object : HumanBaselinePolicy(lowPlantFloorValue = 0) {
            override fun buyPlantPriorityPercentage(context: DecisionContext): Int = 0
        }
        val baselineBuy = DecisionDirector.humanBaseline(
            strategyRandomizer = StrategyRandomizer { 0 },
            policy = dieOnlyPolicy
        ).buy
        val buyer = player(1, listOf(die(20, 20), die(10, 10)), baselineBuy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        val result = fixture.coordinator.execute(fixture.game)

        val boughtDice = result.purchases
            .filter { it.playerId == buyer.id }
            .map { assertIs<BuyItem.Die>(it.item).sides }
        assertEquals(listOf(DieSides.D20, DieSides.D10), boughtDice)
        assertTrue(buyer.dice.hand.isEmpty())
    }

    @Test
    fun execute_diePurchaseAllowsOverpaymentAndRecordsResult() {
        val buyerStrategy = purchaseOnce(
            item = { it.filterIsInstance<BuyItem.Die>().first { die -> die.sides == DieSides.D6 } },
            payment = { BuyPayment(dice = listOf(it.availableDice.single())) }
        )
        val buyer = player(1, listOf(die(20, 9)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        val result = fixture.coordinator.execute(fixture.game)

        val purchase = result.purchases.single()
        assertEquals(6, purchase.cost)
        assertEquals(9, purchase.paymentTotal)
        assertEquals(3, purchase.overpayment)
        assertEquals(2, buyer.dice.discardSize)
        assertEquals(9, buyer.dice.discard.first().value)
        assertEquals(6, buyer.dice.discard.last().sides)
        assertEquals(1, buyer.dice.discard.last().value)
    }

    @Test
    fun execute_temporaryCritterValuesAreVisibleToStrategyAndUsedForPayment() {
        val buyerStrategy = purchaseOnce(
            item = { it.filterIsInstance<BuyItem.Die>().first { die -> die.sides == DieSides.D6 } },
            payment = { request ->
                assertEquals(
                    listOf(
                        BuyCritterResource(Critter.WORM, 3),
                        BuyCritterResource(Critter.WORM, 3)
                    ),
                    request.availableCritters
                )
                BuyPayment(critters = request.availableCritters)
            }
        )
        val buyer = player(1, listOf(die(20, 1)), buyerStrategy)
        buyer.critters.add(Critter.WORM).add(Critter.WORM)
        buyer.critterValues.boostForRound(Critter.WORM, 2)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))
        val groveWorms = fixture.game.grove.critters.count(Critter.WORM)

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(6, result.purchases.single().paymentTotal)
        assertTrue(buyer.critters.isEmpty)
        assertEquals(groveWorms + 2, fixture.game.grove.critters.count(Critter.WORM))
    }

    @Test
    fun execute_futureBeeBoostUsesSamePlayerValueState() {
        val buyerStrategy = purchaseOnce(
            item = { it.filterIsInstance<BuyItem.Die>().first { die -> die.sides == DieSides.D8 } },
            payment = { BuyPayment(critters = it.availableCritters) }
        )
        val buyer = player(1, emptyList(), buyerStrategy)
        buyer.critters.add(Critter.BEE).add(Critter.BEE)
        buyer.critterValues.setForRound(Critter.BEE, 4)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(8, result.purchases.single().paymentTotal)
    }

    @Test
    fun execute_plantPurchaseDecrementsStackAndGraftsFaceDown() {
        lateinit var selected: BuyItem.Plant
        val buyerStrategy = purchaseOnce(
            item = { options -> options.filterIsInstance<BuyItem.Plant>().first().also { selected = it } },
            payment = { BuyPayment(dice = listOf(it.availableDice.single())) }
        )
        val buyer = player(1, listOf(die(20, 5)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(1, result.purchases.size)
        assertEquals(selected.card, buyer.creature.cards.single().card)
        assertTrue(buyer.creature.cards.single().isFaceDown)
        assertEquals(selected.card.quantity - 1, fixture.game.grove.plantMarket.stackFor(selected.card)!!.remaining)
        assertTrue(fixture.game.chronicle.entries.any {
            it is GameEntry.Graft && it.playerId == buyer.id
        })
        assertTrue(fixture.game.chronicle.entries.any {
            it is GameEntry.Purchase && it.playerId == buyer.id
        })
    }

    @Test
    fun execute_filtersIllegalUnavailableUnaffordableAndD4Items() {
        val observing = doneStrategy()
        // A02: a legal nine-slot Grove has only one cost-5 Root. Once it and
        // the D6 supply are exhausted, a 6-pip buyer has no legal purchase,
        // so the Buy coordinator correctly skips the strategy entirely.
        // Give the observer 7 pips so the cost-7 Root remains available while
        // we verify that depleted, illegal, and unaffordable items are filtered.
        val buyer = player(1, listOf(die(20, 7)), observing)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))
        val unavailable = fixture.game.grove.plantMarket.stacks.first()
        repeat(unavailable.card.quantity) { fixture.game.grove.plantMarket.take(unavailable.card) }
        repeat(9) { fixture.game.grove.graftBed.take(DieSides.D6) }

        fixture.coordinator.execute(fixture.game)

        val options = observing.purchaseRequests.single().options
        assertTrue(options.any { it is BuyItem.Plant && it.cost == 7 },
            "Control: a legal cost-7 Plant must remain so the Buy strategy is consulted")
        assertFalse(options.any { it is BuyItem.Plant && it.card == unavailable.card })
        assertFalse(options.any { it is BuyItem.Plant && it.cost > 7 })
        assertFalse(options.any { it is BuyItem.Die && it.sides == DieSides.D4 })
        assertFalse(options.any { it is BuyItem.Die && it.sides == DieSides.D6 })
        assertFalse(options.any { it.cost > 7 })
    }

    @Test
    fun execute_returnedD4IsOfferedAsARealBuyOption() {
        val observing = doneStrategy()
        val buyer = player(1, listOf(die(20, 4)), observing)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))
        fixture.game.grove.graftBed.returnD4()

        fixture.coordinator.execute(fixture.game)

        assertTrue(
            observing.purchaseRequests.single().options
                .any { it == BuyItem.Die(DieSides.D4) }
        )
    }

    /** R0: Buy power is the aggregate of dice and Critters, not a per-die cap. */
    @Test
    fun r0_twoDice12And9CanTogetherBuyCost17FlowerWhenGraftIsLegal() {
        val resolver = plantValues(costs = mapOf("Flower_1" to 17))
        val buyerStrategy = purchaseOnce(
            item = { options ->
                options.filterIsInstance<BuyItem.Plant>()
                    .single { it.card.name == "Flower_1" }
            },
            payment = { request ->
                assertEquals(17, request.cost)
                BuyPayment(dice = request.availableDice)
            }
        )
        val buyer = player(1, listOf(die(20, 12), die(20, 9)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()), resolver)
        val vine = fixture.game.grove.plantMarket.availableStacks
            .first { it.card.type == dugsolutions.leaf.v35.plant.domain.PlantType.VINE }.card
        buyer.creature.graft(vine, buyer.creature.legalPlacements(vine).first())

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(1, result.purchases.size)
        assertEquals(17, result.purchases.single().cost)
        assertEquals(21, result.purchases.single().paymentTotal)
        assertEquals(4, result.purchases.single().overpayment)
        assertEquals(0, buyer.dice.handSize)
        assertEquals(2, buyer.dice.discardSize)
        assertEquals(1, buyer.creature.flowers.size)
        assertEquals("Flower_1", buyer.creature.flowers.single().card.name)
    }

    /** The same affordable Flower is NOT legal without a Vine to support it. */
    @Test
    fun r0_affordableCost17FlowerWithoutVineIsNotOffered() {
        val resolver = plantValues(costs = mapOf("Flower_1" to 17))
        val observer = doneStrategy()
        val buyer = player(1, listOf(die(20, 12), die(20, 9)), observer)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()), resolver)

        fixture.coordinator.execute(fixture.game)

        assertTrue(observer.purchaseRequests.single().options.none {
            it is BuyItem.Plant && it.card.name == "Flower_1"
        })
        assertEquals(21, fixture.game.chronicle.entries.filterIsInstance<GameEntry.BuyDecision>()
            .first { it.playerId == buyer.id }.purchasingPower)
    }

    @Test
    fun execute_flowerWithoutLegalPlacementIsNotOffered() {
        val observing = doneStrategy()
        val buyer = player(1, listOf(die(20, 20)), observing)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        fixture.coordinator.execute(fixture.game)

        assertFalse(
            observing.purchaseRequests.single().options
                .filterIsInstance<BuyItem.Plant>()
                .any { it.card.type == dugsolutions.leaf.v35.plant.domain.PlantType.FLOWER }
        )
    }

    @Test
    fun execute_invalidPaymentIsRejectedBeforeAnyMutation() {
        val buyerStrategy = purchaseOnce(
            item = { it.filterIsInstance<BuyItem.Die>().first { die -> die.sides == DieSides.D6 } },
            payment = { BuyPayment(dice = listOf(BuyDieResource(20, 20))) }
        )
        val owned = die(20, 6)
        val buyer = player(1, listOf(owned), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))
        val before = fixture.game.grove.graftBed.count(DieSides.D6)

        assertFailsWith<InvalidDecisionException> { fixture.coordinator.execute(fixture.game) }

        assertEquals(listOf(owned), buyer.dice.hand)
        assertTrue(buyer.dice.discard.isEmpty())
        assertEquals(before, fixture.game.grove.graftBed.count(DieSides.D6))
    }

    @Test
    fun execute_unofferedItemIsRejectedBeforeMutation() {
        val unavailable = BuyItem.Die(DieSides.D4)
        val buyerStrategy = strategy(purchase = { BuyChoice.Purchase(unavailable) })
        val buyer = player(1, listOf(die(20, 20)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        assertFailsWith<InvalidDecisionException> { fixture.coordinator.execute(fixture.game) }

        assertEquals(0, fixture.game.grove.graftBed.count(DieSides.D4))
        assertEquals(1, buyer.dice.handSize)
    }

    @Test
    fun execute_duplicateEquivalentDiceCanBothPayOnceAndCannotBeReused() {
        var calls = 0
        val buyerStrategy = strategy(
            purchase = { request ->
                calls++
                if (calls == 1) {
                    BuyChoice.Purchase(request.options.filterIsInstance<BuyItem.Die>().first { it.sides == DieSides.D8 })
                } else BuyChoice.Done
            },
            payment = { BuyPayment(dice = it.availableDice.filter { die -> die.value == 4 }) }
        )
        val buyer = player(1, listOf(die(6, 4), die(6, 4), die(20, 20)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        fixture.coordinator.execute(fixture.game)

        assertEquals(1, buyer.dice.handSize)
        assertEquals(20, buyer.dice.hand.single().value)
        assertEquals(
            2,
            buyerStrategy.paymentRequests.single().availableDice.count { it.value == 4 }
        )
    }

    @Test
    fun execute_spentDieCannotBeReusedForSecondPurchase() {
        var purchaseCalls = 0
        var firstPayment: BuyDieResource? = null
        val buyerStrategy = strategy(
            purchase = { request ->
                purchaseCalls++
                if (purchaseCalls <= 2) {
                    BuyChoice.Purchase(
                        request.options.filterIsInstance<BuyItem.Die>()
                            .first { it.sides == DieSides.D6 }
                    )
                } else BuyChoice.Done
            },
            payment = { request ->
                if (firstPayment == null) {
                    firstPayment = request.availableDice.first { it.value == 6 }
                }
                BuyPayment(dice = listOf(firstPayment!!))
            }
        )
        val buyer = player(1, listOf(die(6, 6), die(8, 8)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()))

        assertFailsWith<InvalidDecisionException> {
            fixture.coordinator.execute(fixture.game)
        }

        assertEquals(8, fixture.game.grove.graftBed.count(DieSides.D6))
        assertEquals(listOf(8), buyer.dice.hand.map { it.value })
        assertEquals(2, buyer.dice.discardSize)
    }

    @Test
    fun execute_experimentalPlantCostControlsAffordabilityPaymentAndRecordedCost() {
        val resolver = plantValues(costs = mapOf("Root_1" to 6))
        lateinit var offeredPlant: BuyItem.Plant
        val buyerStrategy = purchaseOnce(
            item = { options ->
                options.filterIsInstance<BuyItem.Plant>()
                    .first { it.card.name == "Root_1" }
                    .also { offeredPlant = it }
            },
            payment = { request ->
                assertEquals(6, request.cost)
                BuyPayment(dice = listOf(request.availableDice.single()))
            }
        )
        val buyer = player(1, listOf(die(6, 6)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()), resolver)

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(5, offeredPlant.card.cost)
        assertEquals(6, offeredPlant.cost)
        assertEquals(
            6,
            buyerStrategy.purchaseRequests.first().context.grove.plantStacks
                .single { it.name == "Root_1" }.cost
        )
        assertEquals(6, result.purchases.single().cost)
        val purchase = fixture.game.chronicle.entries.filterIsInstance<GameEntry.Purchase>().single()
        assertEquals(6, purchase.cost)
    }

    @Test
    fun execute_experimentalPlantCostControlsWhetherPlantIsAffordable() {
        val resolver = plantValues(costs = mapOf("Root_1" to 6))
        val buyerStrategy = strategy(
            purchase = { request ->
                assertTrue(request.options.filterIsInstance<BuyItem.Plant>().none { it.card.name == "Root_1" })
                BuyChoice.Done
            }
        )
        val buyer = player(1, listOf(die(6, 5)), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()), resolver)

        val result = fixture.coordinator.execute(fixture.game)

        assertTrue(result.purchases.isEmpty())
    }

    @Test
    fun execute_zeroExperimentalPlantCostIsAffordableWithoutPaymentAndDoesNotExclude() {
        val resolver = plantValues(costs = mapOf("Root_1" to 0))
        val buyerStrategy = purchaseOnce(
            item = { options ->
                options.filterIsInstance<BuyItem.Plant>().first { it.card.name == "Root_1" }
            },
            payment = { request ->
                assertEquals(0, request.cost)
                BuyPayment()
            }
        )
        val buyer = player(1, emptyList(), buyerStrategy)
        val fixture = fixture(buyer, player(2, emptyList(), doneStrategy()), resolver)

        val result = fixture.coordinator.execute(fixture.game)

        assertEquals(0, result.purchases.single().cost)
        assertEquals("Root_1", assertIs<BuyItem.Plant>(result.purchases.single().item).card.name)
        assertEquals(0, result.purchases.single().paymentTotal)
    }

    @Test
    fun execute_otherPlayersResourcesRemainIsolated() {
        val first = player(1, listOf(die(20, 20)), doneStrategy())
        val secondDie = die(8, 8)
        val second = player(2, listOf(secondDie), doneStrategy())
        val fixture = fixture(first, second)

        fixture.coordinator.execute(fixture.game)

        assertEquals(listOf(secondDie), second.dice.hand)
        assertTrue(second.dice.discard.isEmpty())
    }

    @Test
    fun nextBuyerChoosesAnAlternativeAfterTheLastD6IsBought() {
        fun buyer(id: Int, face: Int) = player(id, listOf(die(12, face)), purchaseOnce(
            item = { options ->
                val dice = options.filterIsInstance<BuyItem.Die>()
                if (id == 2) assertFalse(dice.any { it.sides == DieSides.D6 })
                dice.firstOrNull { it.sides == DieSides.D6 } ?: dice.first { it.sides == DieSides.D8 }
            },
            payment = { BuyPayment(dice = it.availableDice) }
        ))
        val first = buyer(1, 10)
        val second = buyer(2, 8)
        val fixture = fixture(first, second)
        repeat(8) { assertTrue(fixture.game.grove.graftBed.take(DieSides.D6)) }
        val result = fixture.coordinator.execute(fixture.game)
        assertEquals(listOf(6, 8), result.purchases.map { it.cost })
        assertEquals(listOf(4, 0), result.purchases.map { it.overpayment })
        assertEquals(listOf(6, 12), first.dice.discard.map { it.sides }.sorted())
        assertEquals(listOf(8, 12), second.dice.discard.map { it.sides }.sorted())
        assertEquals(0, fixture.game.grove.graftBed.count(DieSides.D6))
        assertTrue(first.dice.hand.isEmpty() && second.dice.hand.isEmpty())
    }

    private fun fixture(
        first: Player,
        second: Player,
        plantValues: PlantValueResolver = PlantValueResolver.CANONICAL
    ): Fixture {
        val game = GameEngineTestFixture.game(
            cultivationRounds = 1,
            battleRounds = 0,
            players = listOf(first, second),
            plantValues = plantValues
        )
        return Fixture(
            game,
            BuyCoordinator(
                graftResolver = GraftResolver(game.chronicle),
                createDie = { FixedDie(it.value, 1) }
            )
        )
    }

    private fun player(id: Int, dice: List<Die>, buy: BuyStrategy): Player = Player(
        id = PlayerId(id),
        decisions = DecisionDirector.baseline().copy(buy = buy),
        dice = PlayerDice(hand = dice)
    )

    private fun doneStrategy() = strategy(purchase = { BuyChoice.Done })

    private fun purchaseOnce(
        item: (List<BuyItem>) -> BuyItem,
        payment: (ChoosePaymentRequest) -> BuyPayment
    ): ScriptedBuyStrategy {
        var called = false
        return strategy(
            purchase = {
                if (called) BuyChoice.Done
                else BuyChoice.Purchase(item(it.options)).also { called = true }
            },
            payment = payment
        )
    }

    private fun strategy(
        purchase: (ChoosePurchaseRequest) -> BuyChoice,
        payment: (ChoosePaymentRequest) -> BuyPayment = { BuyPayment() }
    ) = ScriptedBuyStrategy(purchase, payment)

    private class ScriptedBuyStrategy(
        private val purchase: (ChoosePurchaseRequest) -> BuyChoice,
        private val payment: (ChoosePaymentRequest) -> BuyPayment
    ) : BuyStrategy {
        val purchaseRequests = mutableListOf<ChoosePurchaseRequest>()
        val paymentRequests = mutableListOf<ChoosePaymentRequest>()
        override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
            purchaseRequests.add(request)
            return purchase(request)
        }
        override fun choosePayment(request: ChoosePaymentRequest): BuyPayment {
            paymentRequests.add(request)
            return payment(request)
        }
    }


    private fun plantValues(costs: Map<String, Int>): PlantValueResolver = object : PlantValueResolver {
        override fun costFor(card: PlantCard): Int = costs[card.name] ?: card.cost
        override fun isAvailable(card: PlantCard): Boolean = true
    }

    private fun die(sides: Int, value: Int): Die = FixedDie(sides, value)

    private class FixedDie(sides: Int, value: Int) : Die(sides) {
        init { adjustTo(value) }
        override fun roll(): Die = this
    }

    private data class Fixture(val game: Game, val coordinator: BuyCoordinator)
}
