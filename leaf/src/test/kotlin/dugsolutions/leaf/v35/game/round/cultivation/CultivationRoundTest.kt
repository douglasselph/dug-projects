package dugsolutions.leaf.v35.game.round.cultivation

import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.DefaultGameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.player.decision.cultivation.BuildContest
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.RefreshResolver
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.SupportActionExecutor
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.round.RoundExecutor
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.BuyPayment
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.buy.ChoosePaymentRequest
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.dice.PlayerDice
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CultivationRoundTest {

    @Test
    fun executeRound_runsBuildThenBuyThenCleanupAndReturnsAllPhaseResults() {
        val first = player(1, listOf(die(8, 5)), DoneBuyStrategy())
        val second = player(2, listOf(die(6, 3)), DoneBuyStrategy())
        val game = game(first, second)
        val card = checkNotNull(game.roundDeck.next())
        val effects = RecordingEffectExecutor()
        val round = CultivationRound(effects)

        val result = round.executeRound(game, card)

        assertEquals(4, result.build.actions.size)
        assertEquals(listOf(first.id, second.id), result.buy.order)
        assertTrue(result.buy.purchases.isEmpty())
        assertEquals(2, result.cleanup.totalDiscardedDice)
        assertTrue(first.dice.hand.isEmpty())
        assertTrue(second.dice.hand.isEmpty())
        assertEquals(1, first.dice.discardSize)
        assertEquals(1, second.dice.discardSize)

        val entries = game.chronicle.entries
        val actionIndex = entries.indexOfFirst { it is GameEntry.MainAction }
        val buyIndex = entries.indexOfFirst { it is GameEntry.BuyOrder }
        val cleanupIndex = entries.indexOfFirst {
            it is GameEntry.Cleanup && it.phase == ChroniclePhase.CULTIVATION
        }
        assertTrue(actionIndex >= 0)
        assertTrue(actionIndex < buyIndex)
        assertTrue(buyIndex < cleanupIndex)
    }

    @Test
    fun executeRound_effectRequestsCarryTheExactGameContext() {
        val first = player(1, emptyList(), DoneBuyStrategy())
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = game(first, second)
        val card = checkNotNull(game.roundDeck.next())
        val effects = RecordingEffectExecutor()

        CultivationRound(effects).executeRound(game, card)

        assertEquals(4, effects.requests.size)
        assertTrue(effects.requests.all { it.game === game })
    }

    @Test
    fun executeRound_boughtPlantEntersFaceDownThenRefreshesAtCleanup() {
        val first = player(1, listOf(die(20, 20)), BuyOnePlantStrategy())
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = game(first, second)
        val card = checkNotNull(game.roundDeck.next())

        val result = CultivationRound(RecordingEffectExecutor())
            .executeRound(game, card)

        assertEquals(1, result.buy.purchases.size)
        assertTrue(result.buy.purchases.single().item is BuyItem.Plant)
        assertEquals(1, first.creature.size)
        assertTrue(first.creature.cards.single().isFaceUp)
        assertEquals(listOf(first.id), result.cleanup.refreshedPlayers)
    }

    @Test
    fun executeRound_boughtDieAndSpentPaymentRemainInDiscardAfterCleanup() {
        val first = player(1, listOf(die(20, 20)), BuyOneD6Strategy())
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = game(first, second)
        val card = checkNotNull(game.roundDeck.next())

        val result = CultivationRound(RecordingEffectExecutor())
            .executeRound(game, card)

        assertEquals(1, result.buy.purchases.size)
        assertEquals(2, first.dice.discardSize)
        assertTrue(first.dice.hand.isEmpty())
        assertEquals(0, result.cleanup.players.first().discardedDice)
        assertEquals(8, game.grove.graftBed.count(dugsolutions.leaf.v35.random.die.DieSides.D6))
    }

    @Test
    fun execute_asRoundExecutor_plugsDirectlyIntoRoundCoordinator() {
        val first = player(1, emptyList(), DoneBuyStrategy())
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = game(first, second)
        val round = CultivationRound(RecordingEffectExecutor())
        var battleCalled = false
        val coordinator = RoundCoordinator(
            cultivation = round,
            battle = RoundExecutor { _, _ -> battleCalled = true }
        )

        val execution = checkNotNull(coordinator.executeNext(game))

        assertEquals(RoundCardType.CULTIVATION, execution.card.type)
        assertEquals(1, execution.roundNumber)
        assertTrue(!battleCalled)
        val entries = game.chronicle.entries
        assertTrue(entries.first() is GameEntry.RoundRevealed)
        assertTrue(entries.last() is GameEntry.RoundCompleted)
        assertTrue(entries.any {
            it is GameEntry.Cleanup && it.phase == ChroniclePhase.CULTIVATION
        })
    }

    @Test
    fun executeRound_rejectsBattleCardBeforePlayerMutation() {
        val firstDie = die(8, 7)
        val first = player(1, listOf(firstDie), DoneBuyStrategy())
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = GameEngineTestFixture.game(
            cultivationRounds = 0,
            battleRounds = 1,
            players = listOf(first, second)
        )
        val battleCard = checkNotNull(game.roundDeck.next())
        assertEquals(RoundCardType.BATTLE, battleCard.type)

        assertFailsWith<IllegalArgumentException> {
            CultivationRound(RecordingEffectExecutor())
                .executeRound(game, battleCard)
        }

        assertEquals(listOf(firstDie), first.dice.hand)
        assertTrue(first.dice.discard.isEmpty())
        assertTrue(game.chronicle.entries.isEmpty())
    }

    private fun official(id: String): RoundCard {
        val registry = RoundCardRegistry(GameEffectConverter())
        registry.loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        return requireNotNull(registry.getCard(id))
    }

    private class ClaimThenDraw(private val challenge: Boolean) : CultivationStrategy {
        var replacements = 0
        override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction =
            when (request.mainActionsRemaining) {
                2 -> CultivationAction.Main(CultivationMainAction.RoundEffect1)
                1 -> CultivationAction.Main(CultivationMainAction.Draw)
                else -> CultivationAction.Done
            }

        override fun objectToShortage(request: BuildContest): Boolean {
            assertEquals(1, request.available)
            assertEquals(2, request.contenders)
            return challenge
        }

        override fun chooseReplacement(request: ChooseCultivationActionRequest): CultivationAction {
            replacements++
            assertTrue(CultivationAction.Main(CultivationMainAction.RoundEffect1) !in request.legalChoices)
            return request.legalChoices.first { it == CultivationAction.Main(CultivationMainAction.Draw) }
        }
    }

    @Test
    fun contestedOvergrowthWaitsUntilBuyAndReturnsTheUnavailableCopy() {
        fun seat(id: Int, value: Int): Player {
            val plan = object : CultivationStrategy {
                override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction {
                    val wisp = request.legalChoices.filterIsInstance<CultivationAction.Support>()
                        .firstOrNull { it.action is SupportAction.PlayWisp }
                    if (wisp != null) return wisp
                    return if (request.mainActionsRemaining > 0) CultivationAction.Main(CultivationMainAction.Draw)
                    else CultivationAction.Done
                }
                override fun chooseReplacement(request: ChooseCultivationActionRequest): CultivationAction {
                    assertEquals(0, request.mainActionsRemaining)
                    assertTrue(request.legalChoices.none { it is CultivationAction.Main })
                    return CultivationAction.Done
                }
            }
            return Player(PlayerId(id), DecisionDirector.mechanicalControl().copy(
                cultivation = plan, buy = DoneBuyStrategy()
            ), dice = PlayerDice(hand = listOf(die(12, value)), supply = listOf(die(4, 3), die(4, 4))))
        }
        val first = seat(1, 6)
        val second = seat(2, 10)
        val game = GameEngineTestFixture.game(players = listOf(first, second), populateWispDeck = true)
        val deck = game.grove.wispDeck
        val copies = deck.cards.cards.filter { it.name == "Wisp_Upgrade_Die" }
        game.players.forEachIndexed { index, player -> player.wisps.add(copies[index]) }
        deck.setupExact(emptyList())
        val stock = game.grove.graftBed
        while (stock.count(DieSides.D20) > 1) check(stock.take(DieSides.D20))
        val round = CultivationRound(DefaultGameEffectExecutor())
        val build = round.executeBuildActions(game, official("Resource_Compost_Mulch"))
        assertEquals(4, build.actions.size)
        assertEquals(2, build.supportActions.size)
        assertEquals(2, game.pendingBuild.size)
        assertEquals(1, stock.count(DieSides.D20))
        assertEquals(listOf(second.id, first.id), round.executeBuy(game).order)
        assertTrue(game.pendingBuild.isEmpty())
        assertTrue(second.wisps.isEmpty)
        assertTrue(second.dice.hand.any { it.sides == 20 })
        assertEquals(copies.first(), first.wisps.single())
        assertTrue(first.dice.hand.any { it.sides == 12 })
        assertEquals(0, stock.count(DieSides.D20))
    }

    @Test
    fun lastD6IsClaimedOnceAndLoserDrawsWithoutReorderingBuy() {
        for (challenge in listOf(false, true)) {
            val plans = listOf(ClaimThenDraw(challenge), ClaimThenDraw(challenge))
            fun seat(id: Int, face: Int) = Player(
                PlayerId(id), DecisionDirector.mechanicalControl().copy(
                    cultivation = plans[id - 1], buy = DoneBuyStrategy()
                ),
                dice = PlayerDice(hand = listOf(die(4, 3)), supply = listOf(die(8, face), die(20, 19)))
            )
            val first = seat(1, 4)
            val second = seat(2, 7)
            val game = game(first, second)
            repeat(8) { assertTrue(game.grove.graftBed.take(DieSides.D6)) }
            val round = CultivationRound(DefaultGameEffectExecutor())
            val built = round.executeBuildActions(game, official("Resource_Compost_Mulch"))
            assertEquals(4, built.actions.size)
            assertEquals(if (challenge) 1 else 0, game.grove.graftBed.count(DieSides.D6))
            assertEquals(if (challenge) 2 else 0, game.pendingBuild.size)
            if (challenge) {
                assertTrue(first.dice.discard.isEmpty() && second.dice.discard.isEmpty())
                assertFailsWith<IllegalStateException> { round.executeCleanup(game) }
            }
            val buy = round.executeBuy(game)
            assertEquals(listOf(second.id, first.id), buy.order)
            val winner = if (challenge) second else first
            val loser = if (challenge) first else second
            assertEquals(6, winner.dice.discard.single().sides)
            assertEquals(1, winner.dice.handSize)
            assertEquals(3, loser.dice.handSize)
            assertTrue(loser.dice.hand.any { it.value == 19 })
            assertEquals(1, plans.sumOf { it.replacements })
            assertTrue(game.pendingBuild.isEmpty())
            assertEquals(1, game.grove.graftBed.count(DieSides.D4))
            assertEquals(0, game.grove.graftBed.count(DieSides.D6))
            assertEquals(4, round.executeCleanup(game).totalDiscardedDice)
        }
    }

    @Test
    fun contestedWaterIsSettledBeforeEachPlayersPurchaseAndMaturesOnlyAtCleanup() {
        val seen = mutableListOf<Pair<Int, Int>>()
        fun seat(id: Int, face: Int): Player {
            val buyer = object : BuyStrategy {
                override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
                    val board = request.context.self.board
                    seen += id to board.pendingWater
                    assertEquals(0, board.spendableWater)
                    return BuyChoice.Done
                }
                override fun choosePayment(request: ChoosePaymentRequest) = error("No purchase")
            }
            return Player(PlayerId(id), DecisionDirector.mechanicalControl().copy(
                cultivation = ClaimThenDraw(true), buy = buyer
            ), dice = PlayerDice(supply = listOf(die(12, face), die(20, 17))))
        }
        val first = seat(1, 6)
        val second = seat(2, 9)
        val game = game(first, second)
        game.grove.tokens.set(Token.WATER, 1)
        val round = CultivationRound(DefaultGameEffectExecutor())
        round.executeBuildActions(game, official("Resource_Water_Compost"))
        assertEquals(1, game.grove.tokens.waterCount)
        round.executeBuy(game)
        assertEquals(listOf(2 to 1, 1 to 0), seen)
        assertEquals(0, game.grove.tokens.waterCount)
        round.executeCleanup(game)
        assertEquals(1, second.tokens.spendableWaterCount)
        assertEquals(0, first.tokens.waterCount)
    }

    @Test
    fun sunlightAfterBothTokensGrantsOneAdditionalDraw() {
        val strategy = object : CultivationStrategy {
            override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction =
                if (request.mainActionsRemaining == 0) CultivationAction.Done
                else CultivationAction.Main(CultivationMainAction.Draw)

            override fun chooseSunlightMain(request: ChooseCultivationActionRequest) =
                if (request.mainActionsRemaining == 0) CultivationMainAction.Draw else null
        }
        val first = Player(PlayerId(1), DecisionDirector.mechanicalControl().copy(
            cultivation = strategy, buy = DoneBuyStrategy()
        ), dice = PlayerDice(supply = List(3) { die(6, 4) }))
        val second = player(2, emptyList(), DoneBuyStrategy())
        val game = game(first, second)
        first.tokens.add(requireNotNull(game.grove.tokens.pull(Token.SUNLIGHT)))
        val round = CultivationRound(DefaultGameEffectExecutor())
        val build = round.executeBuildActions(game, official("Resource_Water_Compost"))
        assertEquals(2, build.actions.count { it.playerId == first.id })
        assertEquals(3, first.dice.handSize)
        assertEquals(0, first.tokens.sunlightCount)
        assertEquals(9, game.grove.tokens.sunlightCount)
        assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.SunlightMainAction>().size)
    }

    @Test
    fun spentPurchaseWaitsWithMixedFacesUntilWaterRefreshesTheGroup() {
        val actor = player(1, listOf(die(20, 20)), BuyOnePlantStrategy())
        val game = game(actor, player(2, emptyList(), DoneBuyStrategy()))
        val plant = game.config.selectedPlantCards.first()
        val existing = actor.creature.graft(plant, actor.creature.legalPlacements(plant).first())
        actor.creature.faceUp(existing.id)
        actor.butterflies.add(Butterfly.GREEN)
        actor.butterflies.faceDown(Butterfly.GREEN)
        requireNotNull(game.grove.tokens.pull(Token.WATER))
        actor.tokens.gainWaterForLater()
        val round = CultivationRound(DefaultGameEffectExecutor())
        round.executeBuy(game)
        assertEquals(2, actor.creature.size)
        assertTrue(actor.creature.cards.last().isFaceDown)
        assertTrue(round.executeCleanup(game).refreshedPlayers.isEmpty())
        assertTrue(actor.creature.cards.last().isFaceDown)
        assertTrue(actor.butterflies.isFaceDown(Butterfly.GREEN))
        assertTrue(actor.tokens.canSpendWater)
        SupportActionExecutor(
            RollResolver(game.grove, game.chronicle), RefreshResolver(game.chronicle), DefaultGameEffectExecutor()
        ).executeCultivation(game, actor, SupportAction.UseWaterRefresh)
        assertTrue(actor.creature.cards.all { it.isFaceUp })
        assertTrue(actor.butterflies.isFaceUp(Butterfly.GREEN))
        assertEquals(9, game.grove.tokens.waterCount)
    }

    private fun game(first: Player, second: Player): Game =
        GameEngineTestFixture.game(
            cultivationRounds = 1,
            battleRounds = 0,
            players = listOf(first, second)
        )

    private fun player(
        id: Int,
        hand: List<Die>,
        buy: BuyStrategy
    ): Player =
        Player(
            id = PlayerId(id),
            decisions = DecisionDirector.baseline().copy(
                cultivation = RoundEffectStrategy(),
                buy = buy
            ),
            dice = PlayerDice(hand = hand)
        )

    private class RoundEffectStrategy : CultivationStrategy {
        override fun chooseAction(
            request: ChooseCultivationActionRequest
        ): CultivationAction =
            if (request.mainActionsRemaining > 0) {
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            } else {
                CultivationAction.Done
            }
    }

    private class DoneBuyStrategy : BuyStrategy {
        override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice =
            BuyChoice.Done

        override fun choosePayment(request: ChoosePaymentRequest): BuyPayment =
            BuyPayment()
    }

    private abstract class BuyOnceStrategy : BuyStrategy {
        private var bought = false

        final override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
            if (bought) return BuyChoice.Done
            val item = chooseItem(request.options)
            bought = true
            return BuyChoice.Purchase(item)
        }

        final override fun choosePayment(request: ChoosePaymentRequest): BuyPayment =
            BuyPayment(
                dice = listOf(request.availableDice.first())
            )

        protected abstract fun chooseItem(options: List<BuyItem>): BuyItem
    }

    private class BuyOnePlantStrategy : BuyOnceStrategy() {
        override fun chooseItem(options: List<BuyItem>): BuyItem =
            options.filterIsInstance<BuyItem.Plant>().first()
    }

    private class BuyOneD6Strategy : BuyOnceStrategy() {
        override fun chooseItem(options: List<BuyItem>): BuyItem =
            options.filterIsInstance<BuyItem.Die>()
                .first { it.sides.value == 6 }
    }

    private class RecordingEffectExecutor : GameEffectExecutor {
        val requests = mutableListOf<GameEffectRequest>()

        override fun execute(request: GameEffectRequest) {
            requests.add(request)
        }
    }

    private fun die(sides: Int, value: Int): Die = FixedDie(sides, value)

    private class FixedDie(sides: Int, value: Int) : Die(sides) {
        init {
            adjustTo(value)
        }

        override fun roll(): Die = this
    }

}
