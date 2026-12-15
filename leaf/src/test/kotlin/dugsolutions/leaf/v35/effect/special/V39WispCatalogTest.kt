package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.*
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.operation.*
import dugsolutions.leaf.v35.game.round.battle.BattleSupportActionCost
import dugsolutions.leaf.v35.game.scoring.FinalScorer
import dugsolutions.leaf.v35.player.FreeBattleSupport
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.reward.*
import dugsolutions.leaf.v35.player.decision.support.*
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import dugsolutions.leaf.v35.wisp.domain.WispCard
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.test.*

class V39WispCatalogTest {
    private val executor = DefaultGameEffectExecutor()
    private val catalog = WispCardRegistry(GameEffectConverter()).apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
    }
    private val colors = mapOf(
        "Wisp_Gain_Green" to Butterfly.GREEN, "Wisp_Gain_Red" to Butterfly.RED,
        "Wisp_Gain_Purple" to Butterfly.PURPLE, "Wisp_Gain_Yellow" to Butterfly.YELLOW
    )
    private val battleOnly = setOf("Wisp_Swap_Die", "Wisps_Last_Word")

    @TestFactory
    fun everyPhysicalDefinitionHasARealPlayInEachAllowedPhase(): List<DynamicTest> {
        val cards = catalog.getAllCards()
        assertEquals(listOf("Wisp_Quake"), cards.filter { it.count == 0 }.map { it.name })
        assertEquals(11, cards.count { it.count > 0 })
        assertEquals(32, cards.sumOf { it.count })
        return cards.filter { it.count > 0 }.flatMap { card ->
            listOf(GameEffectPhase.CULTIVATION, GameEffectPhase.BATTLE).map { phase ->
                DynamicTest.dynamicTest("${card.name} in $phase") { exercise(card.name, phase) }
            }
        }
    }

    @Test
    fun referenceIsDispatchedOnlyByExhaustion() {
        val game = GameEngineTestFixture.game(populateWispDeck = true)
        val actor = game.players.first()
        val event = requireNotNull(catalog.getCard("Wisp_Quake"))
        val deck = game.grove.wispDeck
        assertEquals(0, event.endGameVp)
        assertFailsWith<IllegalArgumentException> { deck.setupExact(listOf(event)) }
        val request = EffectTestFixture.request(game, actor, event.effect, GameEffectSource.Wisp(event))
        assertFalse(executor.canExecute(request))
        deck.setupExact(deck.cards.cards.take(1))
        executor.execute(EffectTestFixture.request(game, actor, GameEffect.GAIN_ONE_WISP))
        assertFalse(executor.canExecute(request))
        assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.EffectResolved>().count { it.effect == event.effect })
        assertTrue(deck.isEmpty)
        assertNotEquals(event, actor.wisps.single())
    }

    @Test
    fun everyColorCanRefreshAndTransferFaceUpThenRefreshWithTheCreature() {
        for ((id, color) in colors) {
            val game = GameEngineTestFixture.game(populateWispDeck = true)
            val actor = game.players.first()
            val actions = support(game)
            fun play(player: Player) {
                val card = deal(game, player, id)
                actions.executeCultivation(game, player, SupportAction.PlayWisp(card))
                assertTrue(player.butterflies.isFaceUp(color))
                assertTrue(player.wisps.isEmpty)
                assertFalse(color in game.grove.butterflies.all)
                assertEquals(1, game.players.sumOf { it.butterflies.all.count { owned -> owned == color } })
            }
            play(actor)
            actor.butterflies.faceDown(color)
            play(actor)
            // Purple has only two physical copies. Use a fresh game for transfer.
            val transfer = GameEngineTestFixture.game(populateWispDeck = true)
            val (previous, other) = transfer.players
            for (owner in transfer.players) {
                val card = deal(transfer, owner, id)
                support(transfer).executeCultivation(transfer, owner, SupportAction.PlayWisp(card))
                assertTrue(owner.butterflies.isFaceUp(color))
                assertTrue(owner.butterflies.faceDown(color))
            }
            assertTrue(previous.butterflies.isEmpty)
            assertFalse(color in transfer.grove.butterflies.all)
            assertTrue(RefreshResolver(transfer.chronicle).refresh(other))
            assertTrue(other.butterflies.isFaceUp(color))
        }
    }

    @Test
    fun whisperingWingsChoosesFromLiveStockTwiceOrStopsAtShortage() {
        for (picks in listOf(listOf(Critter.BEE, Critter.WORM), listOf(Critter.WORM, Critter.WORM), listOf(Critter.BEE))) {
            var decisions = 0
            val strategy = object : RewardStrategy {
                override fun chooseCritter(request: ChooseCritterRequest): Critter {
                    assertEquals(picks.drop(decisions).toSet(), request.legalChoices.toSet())
                    return picks[decisions++]
                }
            }
            val actor = Player(PlayerId(1), DecisionDirector.mechanicalControl().copy(reward = strategy))
            val game = GameEngineTestFixture.game(players = listOf(actor, EffectTestFixture.player(2)), populateWispDeck = true)
            game.grove.critters.clear()
            picks.forEach { game.grove.critters.add(it) }
            val card = deal(game, actor, "Wisp_Gain_Critters")
            support(game).executeCultivation(game, actor, SupportAction.PlayWisp(card))
            assertEquals(picks.size, decisions)
            assertEquals(picks, actor.critters.all)
            assertTrue(game.grove.critters.isEmpty)
            assertFalse(executor.canExecute(EffectTestFixture.request(game, actor, card.effect, GameEffectSource.Wisp(card))))
        }
    }

    @Test
    fun battleButterflyPaysOnlyForADifferentKeptRewardFace() {
        for ((original, rolled) in listOf(4 to 1, 4 to 2, 1 to 1, 2 to 2, 1 to 2, 2 to 1)) {
            for (keep in ButterflyRollChoice.entries) {
                val die = SequenceEffectDie(6, original, rolled)
                val strategy = object : SupportStrategy {
                    override fun chooseButterflyRoll(request: ChooseButterflyRollRequest): ButterflyRollChoice {
                        assertEquals(original, request.originalValue)
                        assertEquals(rolled, request.rerolledValue)
                        assertEquals(0, request.context.self.wispCount)
                        assertEquals(32, request.context.grove.wispDeckRemaining)
                        return keep
                    }
                }
                val player = Player(PlayerId(1), DecisionDirector.mechanicalControl().copy(support = strategy))
                player.dice.addToHand(die)
                val game = GameEngineTestFixture.game(players = listOf(player, EffectTestFixture.player(2)), populateWispDeck = true)
                val state = BattleState(game.players)
                state.grid.placeDie(player, StrikeRow.TOP, die)
                val color = Butterfly.GREEN
                assertTrue(game.grove.butterflies.remove(color))
                player.butterflies.add(color)
                val use = SupportAction.UseButterfly(color, HandDieChoice(0, 6, original))
                val shared = BattleSupportAction.Shared(use)
                assertEquals(1, BattleSupportActionCost.paidSlots(player, shared))
                player.freeBattleSupports.grant(FreeBattleSupport.BUTTERFLY)
                assertEquals(0, BattleSupportActionCost.paidSlots(player, shared))
                val actions = support(game)
                actions.executeBattle(game, player, state, use)
                val changed = keep == ButterflyRollChoice.REROLLED && original != rolled
                assertEquals(if (changed) rolled else original, die.value)
                assertEquals(if (changed && rolled == 1) 1 else 0, player.critters.size)
                assertEquals(if (changed && rolled == 2) 1 else 0, player.wisps.size)
                assertEquals(if (changed) 1 else 0, game.chronicle.entries.filterIsInstance<GameEntry.RollReward>().size)
                assertTrue(player.butterflies.isFaceDown(color))
                assertEquals(StrikeRow.TOP, state.grid.locationOf(die)?.row)
                assertFailsWith<InvalidDecisionException> {
                    actions.executeBattle(game, player, state, SupportAction.UseButterfly(color, HandDieChoice(0, 6, die.value)))
                }
            }
        }
    }

    @Test
    fun pocketedSparkNeedsBothDiscardAndEmptyMulch() {
        val game = GameEngineTestFixture.game(populateWispDeck = true)
        val actor = game.players.first()
        val card = deal(game, actor, "Wisp_Mulch_Die")
        val request = EffectTestFixture.request(game, actor, card.effect, GameEffectSource.Wisp(card))
        assertFalse(executor.canExecute(request))
        val die = FixedEffectDie(6, 5)
        actor.dice.addToDiscard(die)
        assertTrue(executor.canExecute(request))
        val tokens = game.grove.tokens
        tokens.mulchTokens.forEach { assertNotNull(tokens.pull(it)) }
        assertFalse(executor.canExecute(request))
        assertSame(die, actor.dice.discard.single())
        assertEquals(card, actor.wisps.single())
    }

    @Test
    fun trainingRejectsInjectedWispAndButterflyBeforeSpending() {
        val game = GameEngineTestFixture.game(gameMode = GameMode.TRAINING)
        val player = game.players.first()
        val card = requireNotNull(catalog.getCard("Wisp_Gain_Critters"))
        player.wisps.add(card)
        player.dice.addToHand(SequenceEffectDie(6, 4, 1))
        player.butterflies.add(Butterfly.RED)
        val actions = support(game)
        assertFailsWith<InvalidDecisionException> {
            actions.executeCultivation(game, player, SupportAction.PlayWisp(card))
        }
        assertFailsWith<InvalidDecisionException> {
            actions.executeCultivation(game, player, SupportAction.UseButterfly(Butterfly.RED, HandDieChoice(0, 6, 4)))
        }
        assertEquals(card, player.wisps.single())
        assertTrue(player.butterflies.isFaceUp(Butterfly.RED))
        assertEquals(4, player.dice.hand.single().value)
    }

    private fun exercise(id: String, phase: GameEffectPhase) {
        val own = SequenceEffectDie(12, 1, 6)
        val theirs = SequenceEffectDie(12, 2, 7)
        val actor = EffectTestFixture.player(1, listOf(own))
        val opponent = EffectTestFixture.player(2, listOf(theirs))
        val game = GameEngineTestFixture.game(players = listOf(actor, opponent), populateWispDeck = true)
        val card = deal(game, actor, id)
        val gift = deal(game, opponent, "Wisp_Gain_Green")
        if (id == "Wisp_Upgrade_Die") game.grove.wispDeck.setupExact(emptyList())
        actor.dice.addToDiscard(FixedEffectDie(8, 4))
        val battle = if (phase == GameEffectPhase.BATTLE) BattleState(game.players).apply {
            activateThreeEngagements()
            grid.placeDie(actor, StrikeRow.TOP, own)
            grid.placeDie(opponent, StrikeRow.MIDDLE, theirs)
        } else null
        val expectedVp = when (id) {
            "Wisp_Award_VP" -> 2
            "Wisp_Award_VP2" -> 3
            else -> 1
        }
        fun unplayed() = FinalScorer().score(game).scores.first { it.playerId == actor.id }.unplayedWispVp
        assertEquals(expectedVp, unplayed())
        assertEquals(id in battleOnly, card.battleOnly)
        val play = SupportAction.PlayWisp(card)
        val actions = support(game)
        val request = GameEffectRequest(game, actor, card.effect, GameEffectSource.Wisp(card), phase, battle)
        if (battle == null && id in battleOnly) {
            assertFalse(executor.canExecute(request))
            assertFailsWith<InvalidDecisionException> { actions.executeCultivation(game, actor, play) }
            assertEquals(card, actor.wisps.single())
            return
        }
        assertTrue(executor.canExecute(request))
        if (battle == null) actions.executeCultivation(game, actor, play)
        else {
            val shared = BattleSupportAction.Shared(play)
            assertEquals(1, BattleSupportActionCost.paidSlots(actor, shared))
            assertFalse(BattleSupportActionCost.affordable(actor, shared, 0))
            actions.executeBattle(game, actor, battle, play)
        }
        assertTrue(actor.wisps.none { it.name == id })
        assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.EffectResolved>().count { it.sourceName == id })
        assertEquals(if (id == "Wisp_Award_VP" || id == "Wisp_Award_VP2") 1 else 0, unplayed())
        when (id) {
            "Wisp_Award_VP", "Wisp_Award_VP2" -> {
                assertTrue(opponent.wisps.isEmpty)
                assertEquals(gift, actor.wisps.single())
            }
            in colors -> assertTrue(actor.butterflies.isFaceUp(colors.getValue(id)))
            "Wisp_Gain_Critters" -> assertEquals(2, actor.critters.size)
            "Wisp_Mulch_Die" -> {
                assertEquals(DieSides.D8, actor.tokens.pendingMulchTokens.single().sides)
                assertTrue(actor.dice.discard.isEmpty())
            }
            "Wisp_Upgrade_Die" -> {
                val gained = actor.dice.hand.single()
                assertEquals(20, gained.sides)
                if (battle != null) assertEquals(StrikeRow.TOP, battle.grid.locationOf(gained)?.row)
                assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.DieRolled>().size)
            }
            "Wisp_Swap_Die" -> {
                assertSame(theirs, actor.dice.hand.single())
                assertSame(own, opponent.dice.hand.single())
                assertEquals(StrikeRow.TOP, requireNotNull(battle).grid.locationOf(theirs)?.row)
                assertEquals(StrikeRow.MIDDLE, battle.grid.locationOf(own)?.row)
                assertEquals(listOf(1, 2), listOf(own.value, theirs.value))
                assertTrue(game.chronicle.entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
            }
            "Wisps_Last_Word" -> {
                assertEquals(1, requireNotNull(battle).finishedStrike(StrikeRow.TOP)?.doom?.count)
                assertTrue(battle.grid.isRowClosed(StrikeRow.TOP))
                assertSame(theirs, opponent.dice.hand.single())
            }
            else -> error("No executable Wisp scenario for $id")
        }
    }

    private fun support(game: Game) = SupportActionExecutor(
        RollResolver(game.grove, game.chronicle), RefreshResolver(game.chronicle), executor
    )

    private fun deal(game: Game, player: Player, id: String): WispCard {
        val deck = game.grove.wispDeck
        val cards = deck.cards.cards.toMutableList()
        val index = cards.indexOfFirst { it.name == id }
        val card = cards.removeAt(index)
        deck.setupExact(cards)
        player.wisps.add(card)
        return card
    }
}
