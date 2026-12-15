package dugsolutions.leaf.v35.game.round.battle

import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementChoice
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementDecision
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.HumanGuidedEngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.ThreeEngagementBattle
import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.BattleMainStage
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.effect.DefaultGameEffectExecutor
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.SunlightTokenResolver
import dugsolutions.leaf.v35.player.FreeBattleSupport
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class V39EngagementAccountingTest {
    private val round = BattleRound(DefaultGameEffectExecutor())
    private val actor = Player(PlayerId(1), DecisionDirector.mechanicalControl())
    private val other = Player(PlayerId(2), DecisionDirector.mechanicalControl())
    private val game = GameEngineTestFixture.game(
        cultivationRounds = 0, battleRounds = 1, players = listOf(actor, other),
        executableRoundCardsOnly = true
    )
    private val state = BattleState(listOf(actor, other))
    // Pin the source independently of the shuffled deck.
    private val main = BattleMainAction.RoundEffect1
    private val sunlight = BattleSupportAction.UseSunlight(main)

    private fun reveal(id: String) {
        val registry = dugsolutions.leaf.v35.round.RoundCardRegistry(dugsolutions.leaf.v35.effect.GameEffectConverter())
        val files = dugsolutions.leaf.v35.common.CardDataFiles
        registry.loadFromCsv(files.dataPath(files.ROUND_CARD_LIST))
        game.roundDeck.setupExact(listOf(requireNotNull(registry.getCard(id))))
        requireNotNull(game.roundDeck.next())
    }

    init {
        reveal("Battle_Surge_Bath")
        for (player in game.players) repeat(3) {
            player.dice.addToHand(object : Die(6) {
                init { adjustTo(3) }
                override fun roll(): Die = this
            })
        }
        state.placeInitialHands()
    }

    @Test
    fun lastWordStopsCurrentTurnAndSkipsRemainingActorsWithoutDoubleSettlement() {
        val catalog = dugsolutions.leaf.v35.wisp.WispCardRegistry(dugsolutions.leaf.v35.effect.GameEffectConverter())
        val files = dugsolutions.leaf.v35.common.CardDataFiles
        catalog.loadFromCsv(files.dataPath(files.WISP_LIST))
        val word = requireNotNull(catalog.getCard("Wisps_Last_Word"))
        // Both physical copies are held. Whichever Gnome starts must be the only actor on TOP.
        game.players.forEach { it.wisps.add(word) }
        val visits = mutableListOf<StrikeRow>()
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            assertFalse(state.grid.isRowClosed(turn.row))
            visits += turn.row
            if (turn.row == StrikeRow.TOP) {
                val play = turn.legalSupports.filterIsInstance<BattleSupportAction.Shared>()
                    .single { it.action is SupportAction.PlayWisp }
                EngagementChoice.Support(play)
            } else EngagementChoice.Pass
        })
        val top = result.engagements.first()
        assertEquals(1, visits.count { it == StrikeRow.TOP })
        assertEquals(1, top.opportunities.size)
        assertEquals(1, top.actions.single().supportsUsedInThisTurn)
        assertEquals(2, top.actions.single().normalMainsRemainingAfter)
        assertEquals(1, game.players.sumOf { it.wisps.size })
        assertEquals(StrikeRow.entries.toList(), game.chronicle.entries.filterIsInstance<GameEntry.StrikeResolved>().map { it.row })
        assertEquals(3, game.chronicle.entries.filterIsInstance<GameEntry.Doom>().size)
        for (row in StrikeRow.entries) {
            assertTrue(state.grid.isRowClosed(row))
            assertEquals(2, requireNotNull(state.finishedStrike(row)).doom.count)
        }
    }

    @Test
    fun growthPopsCostTwoPaidSupportsAndOnlyReturnAfterFinalStrike() {
        val root = game.config.selectedPlantCards.first().copy(effect = GameEffect.GAIN_ONE_VP)
        val creature = actor.creature
        repeat(8) { creature.graft(root, creature.legalPlacements(root).first()) }
        creature.faceUpAll()
        val visited = mutableSetOf<StrikeRow>()
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            val pops = turn.legalSupports.filterIsInstance<BattleSupportAction.Shared>()
                .filter { it.action is SupportAction.UseGrowthPop }
            if (turn.playerId != actor.id) {
                assertTrue(pops.isEmpty())
                return@EngagementPolicy EngagementChoice.Pass
            }
            visited += turn.row
            assertEquals(2, turn.normalMainsRemaining)
            if (turn.row == StrikeRow.TOP && turn.actionsAlreadyTaken < 2) {
                assertEquals(2 - turn.actionsAlreadyTaken, turn.supportSlotsRemaining)
                assertEquals(1, BattleSupportActionCost.paidSlots(actor, pops.first()))
                EngagementChoice.Support(pops.first())
            } else {
                assertTrue(pops.isEmpty())
                assertTrue(actor.growthPops.available.isEmpty())
                assertEquals(2, actor.growthPops.usedOn.values.distinct().size)
                EngagementChoice.Pass
            }
        })
        assertEquals(StrikeRow.entries.toSet(), visited)
        assertEquals(listOf(1, 2), result.engagements.first().actions.map { it.supportsUsedInThisTurn })
        assertEquals(listOf(5, 8), actor.growthPops.available)
        val events = game.chronicle.entries.filterIsInstance<GameEntry.GrowthPop>()
        assertEquals(listOf(5, 8, 5, 8), events.map { it.milestone })
        assertEquals(2, events.mapNotNull { it.plantCardId }.distinct().size)
        assertTrue(game.chronicle.entries.none { it is GameEntry.MainAction })
    }

    @Test
    fun supportsSurroundMainAndSunlightStillWorksWithNoNormalTokens() {
        repeat(2) { assertTrue(SunlightTokenResolver.gain(game, actor)) }
        actor.critters.set(Critter.BEE, 2)
        val later = BattleSupportAction.PlaceCritter(Critter.BEE, StrikeRow.BOTTOM)
        val calls = mutableListOf<StrikeRow>()
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            if (turn.playerId != actor.id) {
                calls += turn.row
                assertEquals(2, turn.normalMainsRemaining)
                return@EngagementPolicy EngagementChoice.Pass
            }
            assertTrue(turn.legalSupports.filterIsInstance<BattleSupportAction.PlaceCritter>()
                .all { it.row.ordinal >= turn.row.ordinal })
            when (turn.row) {
                StrikeRow.TOP -> when (turn.actionsAlreadyTaken) {
                    0 -> {
                        assertTrue(later in turn.legalSupports)
                        EngagementChoice.Support(later)
                    }
                    1 -> {
                        assertFalse(turn.normalMainUsedThisStrike)
                        assertEquals(1, turn.supportSlotsRemaining)
                        EngagementChoice.Main(main)
                    }
                    else -> {
                        assertTrue(turn.normalMainUsedThisStrike)
                        assertTrue(turn.legalMains.isEmpty())
                        assertEquals(1, turn.normalMainsRemaining)
                        assertTrue(sunlight in turn.legalSupports)
                        EngagementChoice.Support(sunlight)
                    }
                }
                StrikeRow.MIDDLE -> {
                    assertEquals(2, turn.supportSlotsRemaining)
                    if (turn.normalMainUsedThisStrike) EngagementChoice.Pass else EngagementChoice.Main(main)
                }
                StrikeRow.BOTTOM -> {
                    assertEquals(0, turn.normalMainsRemaining)
                    assertTrue(turn.legalMains.isEmpty())
                    if (turn.actionsAlreadyTaken == 0) EngagementChoice.Support(sunlight) else EngagementChoice.Pass
                }
            }
        })
        assertEquals(StrikeRow.entries.toList(), calls)
        val top = result.engagements.first().actions
        assertEquals(listOf(1, 1, 2), top.map { it.supportsUsedInThisTurn })
        assertEquals(listOf(2, 1, 1), top.map { it.normalMainsRemainingAfter })
        assertEquals(0, result.engagements.last().actions.single().normalMainsRemainingAfter)
        assertEquals(0, actor.tokens.sunlightCount)
        assertEquals(9, game.grove.tokens.sunlightCount)
        assertEquals(listOf(BattleMainStage.FIRST, BattleMainStage.SUNLIGHT,
            BattleMainStage.FINAL, BattleMainStage.SUNLIGHT),
            game.chronicle.entries.filterIsInstance<GameEntry.MainAction>().mapNotNull { it.battleStage })
        assertTrue(result.engagements.all { row ->
            row.opportunities.single { it.playerId == other.id }.endedByPass
        })
    }

    @Test
    fun secondNormalMainIsRejectedBeforeItCanTakeAnotherDie() {
        actor.critters.set(Critter.BEE, 1)
        assertFailsWith<IllegalArgumentException> {
            ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
                if (turn.actionsAlreadyTaken == 1) {
                    assertTrue(turn.legalMains.isEmpty())
                    assertEquals(1, turn.normalMainsRemaining)
                    assertTrue(turn.legalSupports.isNotEmpty())
                }
                EngagementChoice.Main(main)
            })
        }
        assertEquals(1, actor.dice.discardSize)
    }

    @Test
    fun passingHighLeavesBothTokensForLaterRows() {
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            if (turn.row == StrikeRow.TOP || turn.playerId != actor.id || turn.legalMains.isEmpty()) {
                EngagementChoice.Pass
            } else EngagementChoice.Main(main)
        })
        assertTrue(result.engagements.first().opportunities.all { it.endedByPass })
        assertEquals(listOf(1, 0), result.engagements.flatMap { it.actions }.map { it.normalMainsRemainingAfter })
    }

    @Test
    fun swishAfterTwoPaidSupportsReopensOnlyOwnersBudgetUntilBattleEnds() {
        reveal("Battle_Barkskin_Swish")
        actor.critters.set(Critter.BEE, 4)
        val bee = BattleSupportAction.PlaceCritter(Critter.BEE, StrikeRow.TOP)
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            if (turn.playerId != actor.id) {
                assertEquals(2, turn.supportSlotsRemaining)
                return@EngagementPolicy EngagementChoice.Pass
            }
            if (turn.row != StrikeRow.TOP) {
                assertTrue(turn.supportSlotsRemaining > 2)
                assertFalse(BattleMainAction.RoundEffect2 in turn.legalMains)
                return@EngagementPolicy EngagementChoice.Pass
            }
            when (turn.actionsAlreadyTaken) {
                0, 1 -> EngagementChoice.Support(bee)
                2 -> {
                    assertEquals(0, turn.supportSlotsRemaining)
                    assertFalse(bee in turn.legalSupports)
                    EngagementChoice.Main(BattleMainAction.RoundEffect2)
                }
                3 -> {
                    assertTrue(bee in turn.legalSupports)
                    assertFalse(bee in turn.freeSupportsAvailable)
                    EngagementChoice.Support(bee)
                }
                else -> EngagementChoice.Pass
            }
        })
        assertEquals(3, result.engagements.first().actions.last().supportsUsedInThisTurn)
        assertFalse(actor.battleModifiers.swish)
        assertEquals(0, BattleSupportActionCost.remaining(actor, 2))
    }

    @Test
    fun thirdPaidSupportRejectedBeforeSpendingEvenWhenNormalMainAvailable() {
        actor.critters.set(Critter.BEE, 3)
        val bee = BattleSupportAction.PlaceCritter(Critter.BEE, StrikeRow.TOP)
        assertFailsWith<IllegalArgumentException> {
            ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
                if (turn.supportSlotsRemaining == 0) {
                    assertTrue(turn.legalSupports.isEmpty())
                    assertTrue(main in turn.legalMains)
                }
                EngagementChoice.Support(bee)
            })
        }
        assertEquals(1, actor.critters.count(Critter.BEE))
        assertEquals(2, state.grid.square(actor.id, StrikeRow.TOP).critters.size)
    }

    @Test
    fun freePermissionAndBoostSurviveRowCleanupAndSpentPlantRefreshesOnlyAtEnd() {
        val stack = game.grove.plantMarket.stacks.first { it.card.name == "Root_1" }
        val root = requireNotNull(game.grove.plantMarket.take(stack.card))
        val plant = actor.creature.graft(root, actor.creature.legalPlacements(root).first())
        actor.freeBattleSupports.grant(FreeBattleSupport.WORM)
        actor.critterValues.setForRound(Critter.WORM, 2)
        actor.critters.set(Critter.WORM, 1)
        val result = ThreeEngagementBattle(round).execute(game, state, EngagementPolicy { turn ->
            if (turn.playerId != actor.id) return@EngagementPolicy EngagementChoice.Pass
            assertTrue(requireNotNull(actor.creature.get(plant.id)).isFaceDown)
            assertTrue(actor.freeBattleSupports.contains(FreeBattleSupport.WORM))
            assertEquals(2, actor.critterValues.valueOf(Critter.WORM))
            val worm = BattleSupportAction.PlaceCritter(Critter.WORM, StrikeRow.BOTTOM)
            if (turn.row == StrikeRow.BOTTOM && turn.actionsAlreadyTaken == 0) {
                assertTrue(worm in turn.freeSupportsAvailable)
                EngagementChoice.Support(worm)
            } else EngagementChoice.Pass
        })
        val action = result.engagements.last().actions.single()
        assertEquals(0, action.supportsUsedInThisTurn)
        assertEquals(1, action.freeSupportsUsedInThisTurn)
        assertEquals(0, actor.critters.count(Critter.WORM))
        assertFalse(actor.freeBattleSupports.contains(FreeBattleSupport.WORM))
        assertEquals(1, actor.critterValues.valueOf(Critter.WORM))
        assertTrue(requireNotNull(actor.creature.get(plant.id)).isFaceUp)
        assertEquals(1, game.chronicle.entries.filterIsInstance<GameEntry.Refresh>().size)
    }

    @Test
    fun guidedPolicyMayPassOnFreeWormAndReplansWhenFutureRowCloses() {
        val policy = HumanGuidedEngagementPolicy(game)
        actor.critters.set(Critter.WORM, 1)
        actor.freeBattleSupports.grant(FreeBattleSupport.WORM)
        val worm = BattleSupportAction.PlaceCritter(Critter.WORM, StrikeRow.TOP)
        fun decision() = EngagementDecision(
            StrikeRow.TOP, actor.id, 0, 2, listOf(main), emptyList(),
            round.researchDecisionContext(game, actor, state)
        )
        policy.choose(decision())
        assertEquals(3, requireNotNull(policy.mainPlan(actor.id, StrikeRow.TOP)).openRows.size)
        state.activateThreeEngagements()
        dugsolutions.leaf.v35.battle.StrikeFinishCoordinator().finish(game, state, StrikeRow.MIDDLE) {
            round.researchDecisionContext(game, it, state)
        }
        policy.choose(decision().copy(actionsAlreadyTaken = 1))
        assertEquals(listOf(StrikeRow.TOP, StrikeRow.BOTTOM),
            requireNotNull(policy.mainPlan(actor.id, StrikeRow.TOP)).openRows)
        val freeOnly = decision().copy(legalMains = emptyList(), normalMainsRemaining = 1,
            normalMainUsedThisStrike = true, supportSlotsRemaining = 0,
            legalSupports = listOf(worm), freeSupportsAvailable = listOf(worm))
        assertEquals(EngagementChoice.Pass, policy.choose(freeOnly))
        assertEquals(1, actor.critters.count(Critter.WORM))
    }
}
