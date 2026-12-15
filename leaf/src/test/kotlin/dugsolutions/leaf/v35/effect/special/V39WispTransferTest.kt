package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.effect.*
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.RefreshResolver
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.SupportActionExecutor
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import org.junit.jupiter.api.Test
import kotlin.test.*

class V39WispTransferTest {
    private val executor = DefaultGameEffectExecutor()

    private fun support(game: Game) = SupportActionExecutor(
        RollResolver(game.grove, game.chronicle), RefreshResolver(game.chronicle), executor
    )

    private fun Game.deal(vararg names: String) {
        val deck = grove.wispDeck
        val cards = deck.cards.cards.toMutableList()
        names.forEachIndexed { seat, hand ->
            hand.split(" ").filter { it.isNotEmpty() }.forEach { name ->
                players[seat].wisps.add(cards.removeAt(cards.indexOfFirst { it.name == "Wisp_$name" }))
            }
        }
        deck.setupExact(cards)
    }

    @Test
    fun honorChoosesByPublicCountsThenInspectsOnlyTheChosenOpponent() {
        val actor = EffectTestFixture.player(1, effectStrategy = object : FirstEffectChoiceStrategy() {
            override fun choosePlayer(request: ChooseEffectPlayerRequest): PlayerId {
                assertEquals(listOf(PlayerId(2), PlayerId(4)), request.legalChoices)
                assertEquals(listOf(1, 0, 2), request.context.opponents.map { it.wispCount })
                return PlayerId(4)
            }

            override fun chooseWispTransfer(request: ChooseWispTransferRequest): EffectWispChoice {
                assertEquals(PlayerId(1), request.context.self.id)
                assertEquals(PlayerId(4), request.donor)
                assertEquals(listOf("Wisp_Gain_Red", "Wisp_Award_VP2"), request.legalChoices.map { it.name })
                return request.legalChoices.last()
            }
        })
        val game = GameEngineTestFixture.game(
            players = listOf(actor) + (2..4).map { EffectTestFixture.player(it) }, populateWispDeck = true
        )
        game.deal("Award_VP", "Gain_Green", "", "Gain_Red Award_VP2")
        support(game).executeCultivation(game, actor, SupportAction.PlayWisp(actor.wisps.single()))
        assertEquals("Wisp_Award_VP2", actor.wisps.single().name)
        assertEquals("Wisp_Gain_Green", game.players[1].wisps.single().name)
        assertEquals("Wisp_Gain_Red", game.players.last().wisps.single().name)
    }

    @Test
    fun honorRejectsSelfBeforeOfferingPrivateCards() {
        val actor = EffectTestFixture.player(1, effectStrategy = object : FirstEffectChoiceStrategy() {
            override fun choosePlayer(request: ChooseEffectPlayerRequest) = request.context.self.id
            override fun chooseWispTransfer(request: ChooseWispTransferRequest): EffectWispChoice =
                error("No inspection before target validation")
        })
        val game = GameEngineTestFixture.game(players = listOf(actor, EffectTestFixture.player(2)), populateWispDeck = true)
        game.deal("Award_VP", "Gain_Red")
        assertFailsWith<InvalidDecisionException> {
            support(game).executeCultivation(game, actor, SupportAction.PlayWisp(actor.wisps.single()))
        }
        assertEquals("Wisp_Award_VP", actor.wisps.single().name)
        assertEquals("Wisp_Gain_Red", game.players.last().wisps.single().name)
    }

    @Test
    fun berryCollectsPrivateGiftsBeyondFiveAndRemovesOnlyPlayedCard() {
        val asked = mutableListOf<Int>()
        fun donor(id: Int, index: Int) = EffectTestFixture.player(id, effectStrategy = object : FirstEffectChoiceStrategy() {
            override fun chooseWispTransfer(request: ChooseWispTransferRequest): EffectWispChoice {
                asked.add(id)
                assertEquals(PlayerId(id), request.donor)
                assertEquals(request.donor, request.context.self.id)
                assertEquals(PlayerId(1), request.recipient)
                assertEquals(5, request.context.opponents.single { it.id == request.recipient }.wispCount)
                assertEquals(2, request.legalChoices.size)
                return request.legalChoices[index]
            }
        })
        val actor = EffectTestFixture.player(1)
        val game = GameEngineTestFixture.game(
            players = listOf(actor, donor(2, 1), donor(3, 0), donor(4, 0)), populateWispDeck = true
        )
        game.deal("Award_VP2 Gain_Green Gain_Green Gain_Green Gain_Green", "Gain_Red Gain_Purple", "Award_VP Gain_Yellow")
        support(game).executeBattle(game, actor, BattleState(game.players), SupportAction.PlayWisp(actor.wisps.first()))
        assertEquals(listOf(2, 3), asked)
        assertEquals(List(4) { "Wisp_Gain_Green" } + listOf("Wisp_Gain_Purple", "Wisp_Award_VP"), actor.wisps.map { it.name })
        assertEquals("Wisp_Gain_Red", game.players[1].wisps.single().name)
        assertEquals("Wisp_Gain_Yellow", game.players[2].wisps.single().name)
    }

    @Test
    fun invalidSecondGiftLeavesAllHandsIntact() {
        val bad = EffectTestFixture.player(3, effectStrategy = object : FirstEffectChoiceStrategy() {
            override fun chooseWispTransfer(request: ChooseWispTransferRequest) = request.legalChoices.first().copy(index = 99)
        })
        val actor = EffectTestFixture.player(1)
        val game = GameEngineTestFixture.game(players = listOf(actor, EffectTestFixture.player(2), bad), populateWispDeck = true)
        game.deal("Award_VP2", "Gain_Green", "Gain_Red")
        val before = game.players.map { it.wisps.toList() }
        assertFailsWith<InvalidDecisionException> {
            support(game).executeCultivation(game, actor, SupportAction.PlayWisp(actor.wisps.single()))
        }
        assertEquals(before, game.players.map { it.wisps.toList() })
    }

    @Test
    fun emptyOpponentsLeaveNoHonorTargetAndGiveNothingForBerry() {
        val game = GameEngineTestFixture.game(populateWispDeck = true)
        game.deal("Award_VP Award_VP2")
        val actor = game.players.first()
        val honor = actor.wisps.first()
        assertFalse(executor.canExecute(EffectTestFixture.request(game, actor, honor.effect, GameEffectSource.Wisp(honor))))
        support(game).executeCultivation(game, actor, SupportAction.PlayWisp(actor.wisps.last()))
        assertEquals(honor, actor.wisps.single())
    }
}
