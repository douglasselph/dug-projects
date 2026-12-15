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
    // Both executable Battle pairs have Surge in the first slot.
    private val main = BattleMainAction.RoundEffect1
    private val sunlight = BattleSupportAction.UseSunlight(main)

    init {
        requireNotNull(game.roundDeck.next())
        for (player in game.players) repeat(3) {
            player.dice.addToHand(object : Die(6) {
                init { adjustTo(3) }
                override fun roll(): Die = this
            })
        }
        state.placeInitialHands()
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
