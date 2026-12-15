package dugsolutions.leaf.v35.game.operation

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.*
import dugsolutions.leaf.v35.effect.handler.ResourceEffectHandler
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.round.battle.BattleActionCoordinator
import dugsolutions.leaf.v35.game.round.battle.BattleCleanupCoordinator
import dugsolutions.leaf.v35.game.round.cultivation.CultivationCleanupCoordinator
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.player.decision.mechanical.effect.MechanicalEffectStrategy
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.tokens.Token
import org.junit.jupiter.api.Test
import kotlin.test.*

class V39SharedOperationsTest {
    private val cards = RoundCardRegistry(GameEffectConverter()).apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
    }

    private class Fixed(sides: Int, private val result: Int = 1) : Die(sides) {
        override fun roll(): Die = adjustTo(result)
    }

    private class Table(strategy: EffectStrategy = MechanicalEffectStrategy()) {
        val actor = Player(PlayerId(1), DecisionDirector.mechanicalControl().copy(effect = strategy))
        val game = GameEngineTestFixture.game(
            players = listOf(actor, Player(PlayerId(2), DecisionDirector.mechanicalControl())),
            populateWispDeck = true
        )
        val effects = DefaultGameEffectExecutor()
        val rolls = RollResolver(game.grove, game.chronicle)
        val refresh = RefreshResolver(game.chronicle)
        val support = SupportActionExecutor(rolls, refresh, effects)
        val tokens = actor.tokens
        val grove = game.grove
        val dice = actor.dice
        fun waterTotal() = tokens.waterCount + grove.tokens.waterCount
        fun assertNoRoll() = assertTrue(game.chronicle.entries.none {
            it is GameEntry.DieRolled || it is GameEntry.RollReward
        })
    }

    private fun Table.request(id: String, slot: RoundEffectSlot, state: BattleState? = null): GameEffectRequest {
        val card = requireNotNull(cards.getCard(id))
        val ability = if (slot == RoundEffectSlot.FIRST) card.firstEffect else card.secondEffect
        val phase = if (card.type == RoundCardType.BATTLE) GameEffectPhase.BATTLE else GameEffectPhase.CULTIVATION
        return GameEffectRequest(game, actor, ability.effect, GameEffectSource.Round(card, slot), phase, state)
    }

    @Test
    fun bubbleOnlyReplacesEligibleDiscardDieAndNoOtherZoneChanges() = with(Table()) {
        val bubble = request("Battle_Bubble_Burrow", RoundEffectSlot.FIRST, BattleState(game.players))
        val held = Fixed(4)
        dice.addToHand(held)
        dice.addToDiscard(Fixed(20))
        assertFalse(effects.canExecute(bubble))
        val missing = Fixed(6)
        dice.addToDiscard(missing)
        while (grove.graftBed.take(DieSides.D8)) Unit
        assertFalse(effects.canExecute(bubble))
        dice.addToDiscard(Fixed(4))
        val fours = grove.graftBed.count(DieSides.D4)
        val sixes = grove.graftBed.count(DieSides.D6)
        assertTrue(effects.canExecute(bubble))
        effects.execute(bubble)
        assertTrue(dice.hand.single() === held)
        assertTrue(dice.discard.any { it === missing })
        assertEquals(listOf(6, 6, 20), dice.discard.map { it.sides }.sorted())
        assertEquals(fours + 1, grove.graftBed.count(DieSides.D4))
        assertEquals(sixes - 1, grove.graftBed.count(DieSides.D6))
        assertFalse(effects.canExecute(bubble))
        assertNoRoll()
    }

    @Test
    fun secondSlotsGrantOnlyTheirPrintedResourcesAndRespectShortages() = with(Table()) {
        val state = BattleState(game.players)
        fun second(id: String) = request(id, RoundEffectSlot.SECOND, state)
        val burrow = second("Battle_Bubble_Burrow")
        effects.execute(burrow)
        assertEquals(2, actor.critters.count(Critter.WORM))
        while (grove.critters.count(Critter.WORM) > 1) grove.critters.remove(Critter.WORM)
        effects.execute(burrow)
        assertEquals(3, actor.critters.count(Critter.WORM))
        assertFalse(effects.canExecute(burrow))
        effects.execute(second("Battle_Surge_Bath"))
        assertEquals(1, tokens.pendingWaterCount)
        effects.execute(second("Battle_Surge_Sunsoak"))
        assertEquals(1, tokens.sunlightCount)
        assertTrue(SunlightTokenResolver.spend(game, actor))
        effects.execute(second("Battle_Swell_Bloom"))
        assertEquals(1, actor.vp)
        assertEquals(0, game.players.last().vp)
        assertNoRoll()
    }

    @Test
    fun bothCompostWordingsAndEitherSlotUpgradeFromHandToDiscard() {
        for ((id, slot) in listOf(
            "Resource_Compost_Mulch" to RoundEffectSlot.FIRST,
            "Resource_Sunlight_Compost" to RoundEffectSlot.SECOND,
            "Resource_Water_Compost" to RoundEffectSlot.SECOND
        )) with(Table()) {
            val compost = request(id, slot)
            assertEquals(GameEffect.UPGRADE_DIE_FROM_HAND, compost.effect)
            dice.addToHand(Fixed(6))
            effects.execute(compost)
            assertTrue(dice.hand.isEmpty())
            assertEquals(8, dice.discard.single().sides)
            assertNoRoll()
        }
    }

    @Test
    fun oldWaterPaysOnceAndNewWaterMaturesAtCleanup() = with(Table()) {
        val water = request("Resource_Sunlight_Water", RoundEffectSlot.SECOND)
        effects.execute(water)
        CultivationCleanupCoordinator(refresh).execute(game)
        effects.execute(water)
        dice.addToHand(Fixed(6).adjustTo(5))
        val board = DecisionContextFactory.create(game, actor).self.board
        assertEquals(2, board.water)
        assertEquals(1, board.spendableWater)
        support.executeCultivation(game, actor, SupportAction.UseWaterReroll(HandDieChoice(0, 6, 5)))
        assertEquals(1, actor.critters.all.size)
        assertEquals(listOf(true, false), game.assetProvenance.roundEffectConsequences.map { it.spentOrUsed })
        assertEquals(1, tokens.waterCount)
        assertNull(tokens.pull(Token.WATER))
        for (action in listOf(SupportAction.UseWaterRefresh, SupportAction.UseWaterReroll(HandDieChoice(0, 6, 1)))) {
            assertFailsWith<InvalidDecisionException> { support.executeCultivation(game, actor, action) }
        }
        assertEquals(9, waterTotal())
        CultivationCleanupCoordinator(refresh).execute(game)
        support.executeCultivation(game, actor, SupportAction.UseWaterRefresh)
        assertEquals(9, grove.tokens.waterCount)
        assertEquals(0, tokens.waterCount)
    }

    @Test
    fun bathDoesNotOfferOrFundEitherBattleSupportUntilCleanup() = with(Table()) {
        dice.addToHand(Fixed(8).adjustTo(4))
        val state = BattleState(game.players)
        state.placeInitialHands()
        val bath = request("Battle_Surge_Bath", RoundEffectSlot.SECOND, state)
        val card = (bath.source as GameEffectSource.Round).card
        val coordinator = BattleActionCoordinator(rolls, effects, support)
        fun offers() = coordinator.researchLegalSupports(game, actor, card, state)
        effects.execute(bath)
        assertEquals(1, tokens.pendingWaterCount)
        for (action in listOf(SupportAction.UseWaterRefresh, SupportAction.UseWaterReroll(HandDieChoice(0, 8, 4)))) {
            assertFalse(BattleSupportAction.Shared(action) in offers())
            assertFailsWith<InvalidDecisionException> { support.executeBattle(game, actor, state, action) }
        }
        assertNoRoll()
        BattleCleanupCoordinator(refresh).execute(game, state)
        assertEquals(1, tokens.spendableWaterCount)
        assertEquals(9, waterTotal())
    }

    @Test
    fun rootWellTransferAloneIsImmediateAndDoesNotUnlockOrdinaryWater() = with(Table()) {
        val ordinary = request("Resource_Sunlight_Water", RoundEffectSlot.SECOND)
        effects.execute(ordinary)
        val well = GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT
        assertFalse(effects.supports(well))
        // Exercise the transfer boundary only. Task 12 owns the full activation.
        val registry = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST))
        }
        val plant = requireNotNull(registry.getCard("Root_05_04"))
        assertEquals(well, plant.effect)
        val graft = actor.creature.graft(plant, actor.creature.legalPlacements(plant).first())
        ResourceEffectHandler().gainWater(ordinary.copy(effect = well, source = GameEffectSource.Plant(graft)))
        assertEquals(1, tokens.spendableWaterCount)
        support.executeCultivation(game, actor, SupportAction.UseWaterRefresh)
        assertTrue(actor.creature.get(graft.id)!!.isFaceUp)
        assertFalse(game.assetProvenance.roundEffectConsequences.single().spentOrUsed)
        assertEquals(1, tokens.pendingWaterCount)
        assertFalse(tokens.canSpendWater)
        assertEquals(9, waterTotal())
    }

    @Test
    fun battleWaterRerollsInPlaceWithImmediateRewardsEvenForSameFace() {
        for (face in 1..2) with(Table()) {
            val die = Fixed(6, face).adjustTo(face)
            dice.addToHand(die)
            val state = BattleState(game.players)
            state.placeInitialHands()
            val location = state.grid.locationOf(die)
            tokens.add(requireNotNull(grove.tokens.pull(Token.WATER)))
            val action = SupportAction.UseWaterReroll(HandDieChoice(0, 6, face))
            support.executeBattle(game, actor, state, action)
            assertEquals(location, state.grid.locationOf(die))
            assertEquals(if (face == 1) 1 else 0, actor.critters.all.size)
            assertEquals(if (face == 2) 1 else 0, actor.wisps.size)
            assertEquals(32, actor.wisps.size + grove.wispDeck.remaining)
            assertEquals(9, grove.tokens.waterCount)
        }
    }

    @Test
    fun crittersContributeWithoutChangingFacesAndReturnOnCleanup() = with(Table()) {
        val die = Fixed(6).adjustTo(3)
        dice.addToHand(die)
        val state = BattleState(game.players)
        state.placeInitialHands()
        val row = requireNotNull(state.grid.locationOf(die)).row
        val card = requireNotNull(cards.getCard("Battle_Surge_Bath"))
        val coordinator = BattleActionCoordinator(rolls, effects, support)
        for ((critter, value) in listOf(Critter.BEE to 2, Critter.WORM to 1)) {
            assertTrue(grove.critters.remove(critter))
            actor.critters.add(critter)
            assertEquals(value, actor.critterValues.valueOf(critter))
            coordinator.researchTakeSupport(game, actor, card, state, BattleSupportAction.PlaceCritter(critter, row))
            assertEquals(0, actor.critters.count(critter))
            assertEquals(8, grove.critters.count(critter))
            assertEquals(3, die.value)
        }
        BattleCleanupCoordinator(refresh).execute(game, state)
        for (critter in Critter.entries) assertEquals(9, grove.critters.count(critter))
        assertNoRoll()
    }

    @Test
    fun mulchWaitsButSunlightCanBeSpentImmediately() = with(Table()) {
        dice.addToHand(Fixed(6))
        effects.execute(request("Resource_Compost_Mulch", RoundEffectSlot.SECOND))
        assertEquals(1, tokens.pendingMulchCount)
        assertTrue(dice.hand.isEmpty())
        val use = SupportAction.UseMulch(Token.MULCH(DieSides.D6))
        assertFailsWith<InvalidDecisionException> { support.executeCultivation(game, actor, use) }
        effects.execute(request("Resource_Sunlight_Water", RoundEffectSlot.FIRST))
        assertTrue(SunlightTokenResolver.spend(game, actor))
        assertEquals(9, grove.tokens.sunlightCount)
        assertNoRoll()
        CultivationCleanupCoordinator(refresh).execute(game)
        support.executeCultivation(game, actor, use)
        assertEquals(6, dice.hand.single().sides)
        assertEquals(9, grove.tokens.mulchCount)
        assertEquals(0, tokens.pendingMulchCount + tokens.mulchCount)
        assertEquals(1, game.chronicle.entries.count { it is GameEntry.DieRolled })
    }

    @Test
    fun unavailableCompostAllowsKeepingOrTrashingExactlyTheSelectedDie() {
        for (keep in listOf(true, false)) {
            val strategy = object : EffectStrategy by MechanicalEffectStrategy() {
                override fun chooseOptionalDie(request: ChooseOptionalEffectDieRequest): EffectDieChoice? {
                    val selected = request.legalChoices.single()
                    assertEquals(0, selected.index)
                    return if (keep) null else selected
                }
            }
            with(Table(strategy)) {
                val first = Fixed(4)
                val second = Fixed(4)
                dice.addToHand(first).addToHand(second)
                repeat(9) { assertTrue(grove.graftBed.take(DieSides.D6)) }
                effects.execute(request("Resource_Compost_Mulch", RoundEffectSlot.FIRST))
                assertEquals(keep, dice.hand.any { it === first })
                assertTrue(dice.hand.any { it === second })
                assertEquals(2, dice.handSize + grove.graftBed.count(DieSides.D4))
                assertEquals(9, grove.graftBed.count(DieSides.D8))
                assertTrue(dice.discard.isEmpty())
                assertNoRoll()
            }
        }
    }

    @Test
    fun useNowUpgradeRollsTheReplacementOnceAndKeepsItInHand() = with(Table()) {
        val registry = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST))
        }
        val plant = requireNotNull(registry.getCard("Root_07_01"))
        val graft = actor.creature.graft(plant, actor.creature.legalPlacements(plant).first())
        actor.creature.faceUp(graft.id)
        dice.addToHand(Fixed(4).adjustTo(3))
        effects.execute(GameEffectRequest(
            game, actor, plant.effect, GameEffectSource.Plant(requireNotNull(actor.creature.get(graft.id))),
            GameEffectPhase.CULTIVATION
        ))
        val replacement = dice.hand.single()
        assertEquals(8, replacement.sides)
        assertEquals(1, grove.graftBed.count(DieSides.D4))
        assertEquals(8, grove.graftBed.count(DieSides.D8))
        assertTrue(dice.discard.isEmpty())
        val roll = game.chronicle.entries.filterIsInstance<GameEntry.DieRolled>().single()
        assertEquals(replacement.value, roll.value)
        assertEquals(if (roll.value == 1) 1 else 0, actor.critters.all.size)
        assertEquals(if (roll.value == 2) 1 else 0, actor.wisps.size)
    }

    @Test
    fun compostAndSurgeGoToDiscardWithoutRolling() = with(Table()) {
        dice.addToHand(Fixed(4))
        effects.execute(request("Resource_Compost_Mulch", RoundEffectSlot.FIRST))
        assertEquals(6, dice.discard.single().sides)
        assertEquals(1, grove.graftBed.count(DieSides.D4))
        assertEquals(8, grove.graftBed.count(DieSides.D6))
        val before = grove.graftBed.counts.values.sum()
        effects.execute(request("Battle_Surge_Bath", RoundEffectSlot.FIRST, BattleState(game.players)))
        assertEquals(before - 1, grove.graftBed.counts.values.sum())
        assertEquals(2, dice.discard.size)
        assertTrue(dice.hand.isEmpty())
        assertNoRoll()
    }

    @Test
    fun faceChangesAndDiscardNeverRollOrEarnRewards() = with(Table()) {
        val d4 = Fixed(4).adjustTo(2)
        val d8 = Fixed(8).adjustTo(7)
        dice.addToHand(d4).addToHand(d8)
        assertEquals(2, d4.flip().value)
        assertEquals(2, d8.flip().value)
        assertEquals(8, d8.adjustBy(20).value)
        assertEquals(1, d8.adjustBy(-20).value)
        assertEquals(2, d8.adjustTo(2).value)
        dice.discardHand()
        assertTrue(dice.hand.isEmpty())
        assertEquals(listOf(2, 2), dice.discard.map { it.value })
        assertEquals(32, grove.wispDeck.remaining)
        assertTrue(actor.critters.isEmpty)
        assertNoRoll()
    }
}
