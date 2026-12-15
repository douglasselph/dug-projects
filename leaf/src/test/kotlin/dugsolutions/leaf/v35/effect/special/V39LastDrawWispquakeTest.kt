package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.RollRewardKind
import dugsolutions.leaf.v35.effect.*
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.RollRewardResult
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectDiceRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectDiceChoice
import org.junit.jupiter.api.Test
import kotlin.test.*

class V39LastDrawWispquakeTest {
    private val executor = DefaultGameEffectExecutor()
    private val quake = GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE

    @Test
    fun lastRollGainGrantsOnceAndRerollsOnlyUnkeptDiceInEitherPhase() {
        for (phase in listOf(GameEffectPhase.CULTIVATION, GameEffectPhase.BATTLE)) {
            for (keep in 0..2) checkLastDraw(phase, keep)
        }
    }

    private fun checkLastDraw(phase: GameEffectPhase, keep: Int) {
        val asked = mutableListOf<Int>()
        fun strategy(id: Int) = object : FirstEffectChoiceStrategy() {
            override fun chooseDice(request: ChooseEffectDiceRequest): EffectDiceChoice {
                asked.add(id)
                assertEquals(quake, request.effect)
                assertEquals(PlayerId(id), request.context.self.id)
                assertEquals(0, request.minChoices)
                assertEquals(if (id == 1) 2 else 1, request.maxChoices)
                if (id == 1) assertEquals(1, request.context.self.wispCount)
                return EffectDiceChoice(request.legalChoices.take(minOf(keep, request.maxChoices)))
            }
        }
        val first = SequenceEffectDie(6, 6, 3)
        val second = SequenceEffectDie(6, 4, 5)
        val trigger = FixedEffectDie(6, 2)
        val other = SequenceEffectDie(6, 5, 4)
        val reward = SequenceEffectDie(6, 3, 1)
        val actor = EffectTestFixture.player(1, listOf(first, second, trigger), strategy(1))
        val opponent = EffectTestFixture.player(2, listOf(other, reward), strategy(2))
        val game = GameEngineTestFixture.game(players = listOf(actor, opponent), populateWispDeck = true)
        val deck = game.grove.wispDeck
        val finalCard = deck.cards.cards.first { it.name == "Wisp_Gain_Green" }
        deck.setupExact(listOf(finalCard))
        val battle = if (phase == GameEffectPhase.BATTLE) BattleState(game.players) else null
        battle?.grid?.placeDie(actor, StrikeRow.TOP, first)
        battle?.grid?.placeDie(opponent, StrikeRow.TOP, reward)
        val rolls = RollResolver(game.grove, game.chronicle, immediateWispHandler = { drawer, event ->
            val request = GameEffectRequest(game, drawer, event.effect, GameEffectSource.Wisp(event), phase, battle)
            executor.execute(request)
            assertFalse(executor.canExecute(request))
        })
        assertEquals(RollRewardResult.WispGained(finalCard), rolls.roll(actor, trigger).reward)
        assertEquals(listOf(1, 2), asked)
        assertEquals(if (keep >= 1) 6 else 3, first.value)
        assertEquals(if (keep == 2) 4 else 5, second.value)
        assertEquals(if (keep == 0) 4 else 5, other.value)
        assertEquals(1, reward.value)
        assertEquals(1, opponent.critters.size)
        if (battle != null) assertEquals(StrikeRow.TOP, battle.grid.locationOf(reward)?.row)
        val rewards = game.chronicle.entries.filterIsInstance<GameEntry.RollReward>().map { it.kind }
        assertEquals(listOf(RollRewardKind.WISP_GAINED, RollRewardKind.WISP_UNAVAILABLE, RollRewardKind.CRITTER_GAINED), rewards)
        assertEquals(RollRewardResult.WispUnavailable, rolls.roll(actor, trigger).reward)
        assertTrue(deck.isEmpty)
        assertEquals(finalCard, actor.wisps.single())
        assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.EffectResolved>().count { it.effect == quake })
    }

    @Test
    fun directGainTriggersOnlyOnFinalCardEvenWithEmptyDiceHands() {
        val game = GameEngineTestFixture.game(populateWispDeck = true)
        val deck = game.grove.wispDeck
        deck.setupExact(deck.cards.cards.filter { it.name == "Wisp_Gain_Green" }.take(2))
        val actor = game.players.last()
        val gain = EffectTestFixture.request(game, actor, GameEffect.GAIN_ONE_WISP)
        executor.execute(gain)
        assertTrue(game.chronicle.entries.filterIsInstance<GameEntry.EffectResolved>().none { it.effect == quake })
        executor.execute(gain)
        assertEquals(2, actor.wisps.size)
        assertFalse(executor.canExecute(gain))
        val event = game.chronicle.entries.filterIsInstance<GameEntry.EffectResolved>().single { it.effect == quake }
        assertEquals(actor.id, event.playerId)
    }

    @Test
    fun opponentCannotKeepTwoAndNoRerollsPrecedeValidation() {
        val die = SequenceEffectDie(6, 4, 1)
        val actor = EffectTestFixture.player(1, listOf(die), object : FirstEffectChoiceStrategy() {
            override fun chooseDice(request: ChooseEffectDiceRequest) = EffectDiceChoice(emptyList())
        })
        val opponent = EffectTestFixture.player(2, listOf(FixedEffectDie(6, 4), FixedEffectDie(6, 5)),
            object : FirstEffectChoiceStrategy() {
                override fun chooseDice(request: ChooseEffectDiceRequest) = EffectDiceChoice(request.legalChoices)
            })
        val game = GameEngineTestFixture.game(players = listOf(actor, opponent), populateWispDeck = true)
        val deck = game.grove.wispDeck
        deck.setupExact(deck.cards.cards.take(1))
        assertFailsWith<InvalidDecisionException> {
            executor.execute(EffectTestFixture.request(game, actor, GameEffect.GAIN_ONE_WISP))
        }
        assertEquals(4, die.value)
    }

    @Test
    fun trainingNeverDrawsOrDispatchesAnEventOnTwo() {
        val game = GameEngineTestFixture.game(gameMode = GameMode.TRAINING)
        val rolls = RollResolver(game.grove, game.chronicle, immediateWispHandler = { _, _ -> error("Training event") })
        val actor = game.players.first()
        assertEquals(RollRewardResult.None, rolls.roll(actor, FixedEffectDie(6, 2)).reward)
        assertTrue(actor.wisps.isEmpty)
        assertTrue(game.grove.wispDeck.isEmpty)
    }
}
