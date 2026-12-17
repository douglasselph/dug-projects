package dugsolutions.leaf.v35.battle

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.WoundResolution
import dugsolutions.leaf.v35.game.operation.WoundResolver
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.dice.PlayerDice
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.error.InvalidGameStateException
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import org.junit.jupiter.api.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StrikeResolverTest {

    @Test
    fun boostedCritterCountsButTwoWoundsDoNotAddVp() {
        val p1 = player(1, die(20, 10))
        val p2 = player(2, die(20, 8))
        val p3 = player(3, die(20, 3))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2, p3))
        val state = BattleState(listOf(p1, p2, p3))
        state.grid.placeDie(p1, StrikeRow.TOP, p1.dice.hand.single())
        state.grid.placeDie(p2, StrikeRow.TOP, p2.dice.hand.single())
        state.grid.placeDie(p3, StrikeRow.TOP, p3.dice.hand.single())

        // Bee-loved style current value is used in the Strike total.
        game.grove.critters.remove(Critter.BEE)
        p1.critters.add(Critter.BEE)
        p1.critterValues.setForRound(Critter.BEE, 4)
        state.grid.placeCritter(p1, StrikeRow.TOP, Critter.BEE)

        // Give one wounded player a real legal Plant wound target.
        val woundedPlant = graftFaceUpRoot(game, p3)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(listOf(PlayerId(1)), result.winnerIds)
        assertEquals(listOf(PlayerId(2), PlayerId(3)), result.woundedPlayerIds)
        assertEquals(3, result.vpPerWinner)
        assertEquals(3, p1.vp)
        assertEquals(0, p2.vp)
        assertEquals(0, p3.vp)
        assertEquals(
            listOf(14, 8, 3),
            result.totals.map { it.total }
        )
        assertEquals(4, result.totals.first().critterTotal)
        assertIs<WoundResolution.NoLegalTarget>(result.wounds[0].resolution)
        assertIs<WoundResolution.Flipped>(result.wounds[1].resolution)
        assertTrue(p3.creature.get(woundedPlant.id)!!.isFaceDown)
    }

    @Test
    fun contributionLedgerSeparatesWinningAssociationFromIndividualDecisiveness() {
        val p1 = player(1, die(12, 6), die(6, 2))
        val p2 = player(2, die(12, 7))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = BattleState(listOf(p1, p2))
        p1.dice.hand.forEach { state.grid.placeDie(p1, StrikeRow.TOP, it) }
        state.grid.placeDie(p2, StrikeRow.TOP, p2.dice.hand.single())

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)
        val p1Contributions = result.contributionLedger.contributions
            .filter { it.playerId == p1.id }

        assertEquals(listOf(PlayerId(1)), result.winnerIds)
        assertEquals(2, result.vpPerWinner)
        assertEquals(listOf(2, 6), p1Contributions.map { it.magnitude }.sorted())
        assertTrue(p1Contributions.all { it.used && it.contributesValue })
        assertTrue(p1Contributions.all { it.associatedBattleVp == 2 })
        assertTrue(p1Contributions.all { it.individuallyWinnerDecisive })

        val sixContribution = p1Contributions.single { it.magnitude == 6 }
        val twoContribution = p1Contributions.single { it.magnitude == 2 }

        assertTrue(sixContribution.individuallyWoundDecisive)
        assertFalse(twoContribution.individuallyWoundDecisive)
    }

    @Test
    fun contributionCanBeWoundDecisiveWithoutBeingWinnerDecisive() {
        val p1 = player(1, die(12, 7), die(6, 2))
        val p2 = player(2, die(12, 4))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = BattleState(listOf(p1, p2))
        p1.dice.hand.forEach { state.grid.placeDie(p1, StrikeRow.TOP, it) }
        state.grid.placeDie(p2, StrikeRow.TOP, p2.dice.hand.single())

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)
        val twoPointContribution = result.contributionLedger.contributions
            .single { it.playerId == p1.id && it.magnitude == 2 }

        assertEquals(listOf(PlayerId(1)), result.winnerIds)
        assertEquals(listOf(PlayerId(2)), result.woundedPlayerIds)
        assertTrue(!twoPointContribution.individuallyWinnerDecisive)
        assertTrue(twoPointContribution.individuallyWoundDecisive)
        assertEquals(2, twoPointContribution.associatedBattleVp)
    }

    @Test
    fun tiedHighPlayersEachGetFullAttackAward() {
        val p1 = player(1, die(12, 10))
        val p2 = player(2, die(12, 10))
        val p3 = player(3, die(8, 4))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2, p3))
        val state = placedTop(p1, p2, p3)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(listOf(PlayerId(1), PlayerId(2)), result.winnerIds)
        assertEquals(listOf(PlayerId(3)), result.woundedPlayerIds)
        assertEquals(2, result.vpPerWinner)
        assertEquals(2, p1.vp)
        assertEquals(2, p2.vp)
        assertEquals(0, p3.vp)
    }

    @Test
    fun everyoneTiedMeansNoWinnerNoVpAndNoWounds() {
        val p1 = player(1, die(6, 5))
        val p2 = player(2, die(8, 5))
        val p3 = player(3, die(10, 5))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2, p3))
        val state = placedTop(p1, p2, p3)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertTrue(result.winnerIds.isEmpty())
        assertTrue(result.wounds.isEmpty())
        assertEquals(0, result.vpPerWinner)
        assertEquals(listOf(0, 0, 0), listOf(p1.vp, p2.vp, p3.vp))
    }

    @Test
    fun loserLessThanFiveBehindIsNotWounded() {
        val p1 = player(1, die(10, 9))
        val p2 = player(2, die(10, 5))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = placedTop(p1, p2)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(listOf(PlayerId(1)), result.winnerIds)
        assertTrue(result.wounds.isEmpty())
        assertEquals(2, p1.vp)
    }

    @Test
    fun withdrawnPlayerIsExcludedFromTotalsWoundsAndWinnerCalculation() {
        val p1 = player(1, die(20, 12))
        val p2 = player(2, die(12, 6))
        val p3 = player(3, die(6, 1))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2, p3))
        val state = placedTop(p1, p2, p3)

        // Withdrawal state is authoritative even if stale Grid contents remain.
        state.grid.withdrawPlayer(p1.id, StrikeRow.TOP)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(
            listOf(PlayerId(2), PlayerId(3)),
            result.totals.map { it.playerId }
        )
        assertEquals(listOf(PlayerId(2)), result.winnerIds)
        assertEquals(listOf(PlayerId(3)), result.woundedPlayerIds)
        assertEquals(2, result.vpPerWinner)
        assertEquals(0, p1.vp)
        assertEquals(2, p2.vp)
    }

    @Test
    fun oneRemainingParticipantWinsInsteadOfBeingTreatedAsAnAllPlayerTie() {
        val p1 = player(1, die(8, 8))
        val p2 = player(2, die(6, 2))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = placedTop(p1, p2)
        state.grid.withdrawPlayer(p1.id, StrikeRow.TOP)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(listOf(PlayerId(2)), result.winnerIds)
        assertEquals(1, result.vpPerWinner)
        assertEquals(1, p2.vp)
    }

    /** Found in a Full game (seed 50): Root & Scoot withdrew one player; the other's square there was empty. */
    @Test
    fun loneParticipantWithAnEmptySquareWinsZeroVpWithoutFailing() {
        val p1 = player(1, die(8, 8))
        val p2 = player(2)
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = BattleState(listOf(p1, p2)).also { it.grid.placeDie(p1, StrikeRow.TOP, p1.dice.hand.single()) }
        state.grid.withdrawPlayer(p1.id, StrikeRow.TOP)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertEquals(listOf(PlayerId(2)), result.winnerIds)
        assertEquals(0, result.vpPerWinner)
        assertEquals(0, p2.vp)
    }

    @Test
    fun noRemainingParticipantsProducesNoContestWithoutClosingTheRow() {
        val p1 = player(1, die(8, 8))
        val p2 = player(2, die(6, 2))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = placedTop(p1, p2)
        state.grid.withdrawPlayer(p1.id, StrikeRow.TOP)
        state.grid.withdrawPlayer(p2.id, StrikeRow.TOP)

        val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)

        assertTrue(result.totals.isEmpty())
        assertTrue(result.winnerIds.isEmpty())
        assertTrue(result.wounds.isEmpty())
        assertEquals(0, result.vpPerWinner)
        assertTrue(!state.grid.isRowClosed(StrikeRow.TOP))
    }

    @Test
    fun resolveAllUsesTopToBottomAndSkipsClosedRows() {
        val p1 = player(1, die(6, 6), die(6, 5), die(6, 4))
        val p2 = player(2, die(6, 3), die(6, 2), die(6, 1))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        val state = BattleState(listOf(p1, p2))
        state.placeInitialHands()
        state.grid.closeRow(StrikeRow.MIDDLE)

        val result = resolver(game).resolveAll(game, state)

        assertEquals(
            listOf(StrikeRow.TOP, StrikeRow.BOTTOM),
            result.strikes.map { it.row }
        )
        // Strike resolution itself never removes dice from the Grid.
        assertEquals(6, state.grid.diePlacements.size)
    }

    @Test
    fun attackBandsIncludeCrittersAndContinueBeyondSixty() {
        for ((total, expected) in mapOf(5 to 1, 6 to 2, 10 to 2, 11 to 3, 41 to 9, 60 to 12, 61 to 13)) {
            val dice = when (total) {
                41 -> listOf(20, 20, 1)
                60, 61 -> listOf(20, 20, 20)
                else -> listOf(total)
            }
            val leader = player(1, *dice.map { die(20, it) }.toTypedArray())
            val other = player(2, die(6, 4))
            val game = GameEngineTestFixture.game(players = listOf(leader, other))
            val state = BattleState(listOf(leader, other))
            leader.dice.hand.forEach { state.grid.placeDie(leader, StrikeRow.TOP, it) }
            state.grid.placeDie(other, StrikeRow.TOP, other.dice.hand.single())
            if (total == 61) {
                game.grove.critters.remove(Critter.WORM)
                leader.critters.add(Critter.WORM)
                state.grid.placeCritter(leader, StrikeRow.TOP, Critter.WORM)
            }
            val result = resolver(game).resolveRow(game, state, StrikeRow.TOP)
            assertEquals(total, result.winningTotal)
            assertEquals(expected, result.vpPerWinner, "attack $total")
            assertFailsWith<InvalidGameStateException> {
                resolver(game).resolveRow(game, state, StrikeRow.TOP)
            }
            assertEquals(expected, leader.vp)
        }
    }

    @Test
    fun exactFiveSnipsBeforeDoomTakesBothIndividualMinimaThenCleanup() {
        val leader = player(1, die(8, 4), die(6, 2))
        val loser = player(2, die(6, 2))
        val game = GameEngineTestFixture.game(players = listOf(leader, loser))
        val root = graftFaceUpRoot(game, loser)
        val stack = requireNotNull(game.grove.plantMarket.stackFor(root.card))
        val before = stack.remaining
        assertTrue(loser.creature.faceDown(root.id))
        val state = BattleState(listOf(leader, loser))
        state.activateThreeEngagements()
        leader.dice.hand.forEach { state.grid.placeDie(leader, StrikeRow.TOP, it) }
        state.grid.placeDie(loser, StrikeRow.TOP, loser.dice.hand.single())
        val worms = game.grove.critters.count(Critter.WORM)
        game.grove.critters.remove(Critter.WORM)
        leader.critters.add(Critter.WORM)
        state.grid.placeCritter(leader, StrikeRow.TOP, Critter.WORM)
        val finished = StrikeFinishCoordinator().finish(game, state, StrikeRow.TOP) { DecisionContext.EMPTY }
        assertEquals(2, leader.vp)
        assertIs<WoundResolution.Snipped>(finished.resolution.wounds.single().resolution)
        assertEquals(null, loser.creature.get(root.id))
        assertEquals(before + 1, requireNotNull(game.grove.plantMarket.stackFor(root.card)).remaining)
        assertEquals(listOf(2, 2), finished.doom.dice.map { it.value })
        assertEquals(1, finished.cleanup.totalDiscardedDice)
        assertEquals(4, leader.dice.discard.single().value)
        assertEquals(1, finished.cleanup.totalReturnedCritters)
        assertEquals(worms, game.grove.critters.count(Critter.WORM))
        assertEquals(7, finished.resolution.winningTotal)
        assertTrue(state.grid.diePlacements.isEmpty())
        val events = game.chronicle.entries
        val wound = events.filterIsInstance<GameEntry.Wound>().single()
        val doom = events.filterIsInstance<GameEntry.Doom>().single()
        assertTrue(wound.sequence < doom.sequence)
        assertTrue(doom.sequence < events.filterIsInstance<GameEntry.Cleanup>().first().sequence)
    }

    @Test
    fun barkskinOnlyProtectsTheOwnerAtNineAndExpiresOnCleanup() {
        for (margin in listOf(9, 10)) {
            val leader = player(1, die(20, margin + 2))
            val owner = player(2, die(6, 2))
            val other = player(3, die(6, 2))
            val game = GameEngineTestFixture.game(players = listOf(leader, owner, other))
            val state = placedTop(leader, owner, other)
            val effect = dugsolutions.leaf.v35.effect.GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS
            val request = dugsolutions.leaf.v35.effect.EffectTestFixture.request(game, owner, effect)
                .copy(phase = dugsolutions.leaf.v35.effect.GameEffectPhase.BATTLE, battleState = state)
            val executor = dugsolutions.leaf.v35.effect.DefaultGameEffectExecutor()
            executor.execute(request)
            assertFalse(executor.canExecute(request))
            val view = dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory.create(game, owner, state)
            val preview = dugsolutions.leaf.v35.player.decision.baseline.battle.BattleRowAssessor()
            assertEquals(margin == 10, preview(view, StrikeRow.TOP).woundRisk)
            val strike = resolver(game).resolveRow(game, state, StrikeRow.TOP)
            assertEquals(margin == 10, owner.id in strike.woundedPlayerIds)
            assertTrue(other.id in strike.woundedPlayerIds)
            assertEquals(10, owner.battleModifiers.woundMargin)
            assertEquals(5, other.battleModifiers.woundMargin)
            dugsolutions.leaf.v35.game.round.battle.BattleCleanupCoordinator(
                dugsolutions.leaf.v35.game.operation.RefreshResolver(game.chronicle)
            ).execute(game, state)
            assertEquals(5, owner.battleModifiers.woundMargin)
        }
    }

    private fun resolver(game: dugsolutions.leaf.v35.game.Game) =
        StrikeResolver(
            WoundResolver(
                grove = game.grove,
                chronicle = game.chronicle
            )
        )

    private fun placedTop(vararg players: Player): BattleState =
        BattleState(players.toList()).also { state ->
            players.forEach { player ->
                state.grid.placeDie(
                    player,
                    StrikeRow.TOP,
                    player.dice.hand.single()
                )
            }
        }

    private fun graftFaceUpRoot(
        game: dugsolutions.leaf.v35.game.Game,
        player: Player
    ): CreatureCard {
        val stack = game.grove.plantMarket.stacks.first {
            it.card.type == PlantType.ROOT
        }
        val card = requireNotNull(game.grove.plantMarket.take(stack.card))
        val grafted = player.creature.graft(
            card,
            player.creature.legalPlacements(card).first()
        )
        player.creature.faceUp(grafted.id)
        return player.creature.get(grafted.id)!!
    }

    @Test
    fun immediateDieEffectProvenanceConnectsRaisedDieToStrikeContribution() {
        val raised = die(12, 6)
        val p1 = player(1, raised)
        val p2 = player(2, die(12, 5))
        val game = GameEngineTestFixture.game(players = listOf(p1, p2))
        game.assetProvenance.recordImmediateDieEffect(
            p1, raised, "Root_05_02", dugsolutions.leaf.v35.effect.GameEffect.RAISE_DIE_PLUS_4, 2, 6
        )
        val state = BattleState(listOf(p1, p2))
        state.grid.placeDie(p1, StrikeRow.TOP, raised)
        state.grid.placeDie(p2, StrikeRow.TOP, p2.dice.hand.single())
        game.assetProvenance.markBattlePlacement(p1.id, raised, StrikeRow.TOP)

        resolver(game).resolveRow(game, state, StrikeRow.TOP)

        val record = game.assetProvenance.immediateDieEffects.single()
        assertEquals("Root_05_02", record.sourceCard)
        assertEquals(4, record.magnitude)
        assertTrue(record.placedInBattle)
        assertTrue(record.contributedToWinningStrike)
        assertTrue(record.individuallyWinnerDecisive)
        assertEquals(2, record.associatedBattleVp)
    }

    private fun player(
        id: Int,
        vararg dice: Die
    ): Player =
        Player(
            id = PlayerId(id),
            decisions = DecisionDirector.baseline(),
            dice = PlayerDice(hand = dice.toList())
        )

    private fun die(sides: Int, value: Int): Die =
        object : Die(sides) {
            init { adjustTo(value) }
            override fun roll(): Die = this
        }
}
