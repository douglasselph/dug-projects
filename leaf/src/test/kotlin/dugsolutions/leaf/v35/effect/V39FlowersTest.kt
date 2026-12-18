package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.battle.*
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.game.round.cultivation.CultivationRound
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.cultivation.*
import dugsolutions.leaf.v35.chronicle.domain.RollRewardKind
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.*
import dugsolutions.leaf.v35.game.round.battle.*
import dugsolutions.leaf.v35.game.round.cultivation.CultivationCleanupCoordinator
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.player.FreeBattleSupport
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.player.decision.support.*
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.test.*

class V39FlowersTest {
    private val registry = PlantCardRegistry().apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
            CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
    }
    private val engine = DefaultGameEffectExecutor()
    private val definitions = mapOf(
        "Flower_11_01" to Triple("Alluring Nectar", GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT, PlantScoringRule.PerButterfly),
        "Flower_11_02" to Triple("Bloom Backbone", GameEffect.RAISE_ALL_TWO_PER_FLOWER, PlantScoringRule.PerGraftedFlower),
        "Flower_11_03" to Triple("Sapping Snapdragon", GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE, PlantScoringRule.PerGraftedVine),
        "Flower_11_04" to Triple("Someday Sunflower", GameEffect.GAIN_TWO_SUNLIGHT_TOKENS, PlantScoringRule.Fixed(2)),
        "Flower_14_01" to Triple("Bee-loved Bloom", GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT, PlantScoringRule.Fixed(2)),
        "Flower_14_02" to Triple("Bloom Backflip", GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE, PlantScoringRule.Fixed(2)),
        "Flower_14_03" to Triple("Gust of Petals", GameEffect.REROLL_PER_DISTINCT_SIZE, PlantScoringRule.Fixed(2)),
        "Flower_14_04" to Triple("Petal To Die 4", GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S, PlantScoringRule.PerOwnedD4),
        "Flower_17_01" to Triple("Bursting Blossom", GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA, PlantScoringRule.Fixed(2)),
        "Flower_17_02" to Triple("Forget-Me-Not", GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE, PlantScoringRule.Fixed(2)),
        "Flower_17_03" to Triple("O Edelweiss", GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE, PlantScoringRule.Fixed(2)),
        "Flower_17_04" to Triple("Queen's Blossom", GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE, PlantScoringRule.Fixed(2)),
    )

    private inner class Table(
        id: String,
        battle: Boolean = true,
        strategy: EffectStrategy = FirstEffectChoiceStrategy(),
        hand: List<Die> = listOf(FixedEffectDie(8, 3), FixedEffectDie(6, 2)),
        vineId: String = "Vine_09_01",
        ready: Boolean = false,
        extras: List<String> = emptyList(),
        noEffectActivations: Boolean = false
    ) {
        val actor = Player(PlayerId(1), DecisionDirector.mechanicalControl().copy(
            considersNoEffectActivations = noEffectActivations,
            effect = strategy,
            cultivation = object : CultivationStrategy {
                override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction {
                    if (request.mainActionsRemaining == 0) return CultivationAction.Done
                    if (request.mainActionsRemaining == 1) return CultivationAction.Main(CultivationMainAction.Draw)
                    return request.legalChoices.filterIsInstance<CultivationAction.Main>().single {
                        (it.action as? CultivationMainAction.ActivatePlant)?.card?.card?.name == id
                    }
                }
            }
        )).also { player ->
            hand.forEach { player.dice.addToHand(it) }
        }
        val other = EffectTestFixture.player(2).apply {
            dice.addToHand(FixedEffectDie(8, 7)).addToHand(FixedEffectDie(6, 2))
        }
        val game = GameEngineTestFixture.game(
            cultivationRounds = if (battle) 0 else 1,
            battleRounds = if (battle) 1 else 0,
            battleStructure = BattleStructure.THREE_ENGAGEMENTS,
            players = listOf(actor, other),
            rootCards = (listOf(id, vineId) + extras).map { checkNotNull(registry.getCard(it)) }
        )
        val vine = graft(vineId, ready)
        val source = graft(id)
        val state = if (battle) BattleState(game.players).apply {
            activateThreeEngagements()
            for (owner in game.players) owner.dice.hand.forEachIndexed { index, die ->
                grid.placeDie(owner, StrikeRow.entries[index], die)
            }
        } else null
        val request = GameEffectRequest(game, actor, source.card.effect, GameEffectSource.Plant(source),
            if (battle) GameEffectPhase.BATTLE else GameEffectPhase.CULTIVATION, state)
        val values get() = actor.dice.hand.map { it.value }
        val entries get() = game.chronicle.entries
        val round = checkNotNull(game.roundDeck.next())

        fun graft(id: String, ready: Boolean = true): dugsolutions.leaf.v35.player.creature.CreatureCard {
            val card = checkNotNull(game.grove.plantMarket.stackFor(id)?.take())
            val creature = actor.creature
            val placed = creature.graft(card, creature.legalPlacements(card).first())
            if (ready) creature.faceUp(placed.id)
            return checkNotNull(creature.get(placed.id))
        }

        fun play() {
            assertTrue(engine.canExecute(request))
            if (state == null) {
                engine.execute(request)
            } else {
                val coordinator = BattleRound(engine).researchActionCoordinator(game, state)
                val action = BattleMainAction.ActivatePlant(source)
                assertTrue(action in coordinator.researchLegalMains(game, actor, round, state))
                coordinator.researchTakeMain(game, actor, round, state, action, BattleMainActionStage.FIRST)
                assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
                assertEquals(1, entries.count { it is GameEntry.MainAction })
                assertTrue(entries.none { it is GameEntry.SupportAction })
            }
        }

        fun cleanup() {
            val refresh = RefreshResolver(game.chronicle)
            if (state == null) CultivationCleanupCoordinator(refresh).execute(game)
            else {
                for (row in StrikeRow.entries) {
                    StrikeFinishCoordinator().finish(game, state, row) { DecisionContext.EMPTY }
                }
                BattleCleanupCoordinator(refresh).executeFinalRefresh(game, state)
            }
        }
    }

    @TestFactory
    fun legalBuildActivations() = definitions.keys.map { id ->
        DynamicTest.dynamicTest("Build $id") {
            with(Table(id, battle = false, ready = true)) {
                if (id == "Flower_14_04") game.grove.graftBed.returnD4()
                if (id == "Flower_17_02") actor.dice.addToDiscard(FixedEffectDie(8, 4))
                repeat(4) { actor.dice.addToSupply(FixedEffectDie(6, 4)) }
                repeat(2) { other.dice.addToSupply(FixedEffectDie(6, 4)) }
                val result = CultivationRound(engine).executeBuildActions(game, round)
                val actions = result.actions.filter { it.playerId == actor.id }.map { it.action }
                assertEquals(2, actions.size)
                assertEquals(CultivationMainAction.ActivatePlant(source), actions.first())
                assertEquals(CultivationMainAction.Draw, actions.last())
                assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
                assertEquals(1, entries.filterIsInstance<GameEntry.EffectResolved>().count {
                    it.effect == source.card.effect
                })
            }
        }
    }

    /** Designer ruling, 16 Dec 2026: a Ready Plant may be activated only to spend it. */
    @Test
    fun noEffectActivationSpendsTheReadyPlantInBuildAndBattle() {
        // Bursting Blossom with no Ready Vine and no maximum die has no performable part.
        with(Table("Flower_17_01", battle = false, noEffectActivations = true)) {
            repeat(4) { actor.dice.addToSupply(FixedEffectDie(6, 4)) }
            repeat(2) { other.dice.addToSupply(FixedEffectDie(6, 4)) }
            assertFalse(engine.canExecute(request))
            val result = CultivationRound(engine).executeBuildActions(game, round)
            val actions = result.actions.filter { it.playerId == actor.id }.map { it.action }
            assertEquals(CultivationMainAction.ActivatePlant(source, noEffect = true), actions.first())
            assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
            assertTrue(entries.none { it is GameEntry.EffectResolved && it.effect == source.card.effect })
            assertTrue(entries.any { it is GameEntry.Marker && it.message.contains("No-effect activation") })
            assertTrue(checkNotNull(actor.creature.get(vine.id)).isFaceDown)
        }
        with(Table("Flower_17_01", noEffectActivations = true)) {
            val active = checkNotNull(state)
            assertFalse(engine.canExecute(request))
            val coordinator = BattleRound(engine).researchActionCoordinator(game, active)
            val action = BattleMainAction.ActivatePlant(source, noEffect = true)
            assertTrue(action in coordinator.researchLegalMains(game, actor, round, active))
            val before = actor.dice.hand.map { it.value }
            coordinator.researchTakeMain(game, actor, round, active, action, BattleMainActionStage.FIRST)
            assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
            assertEquals(before, values)
            assertTrue(entries.none { it is GameEntry.EffectResolved })
        }
        // Policies that do not evaluate such spends keep their previous choice sets.
        with(Table("Flower_17_01")) {
            val active = checkNotNull(state)
            assertFalse(BattleMainAction.ActivatePlant(source) in
                BattleRound(engine).researchActionCoordinator(game, active).researchLegalMains(game, actor, round, active))
        }
    }

    @Test
    fun actualCatalogScorersAndRoutes() {
        val policies = HumanBaselineCardScorerRegistry()
        val flowers = registry.getAllCards().filter { it.name.startsWith("Flower_") }
        assertEquals(definitions.keys, flowers.map { it.name }.toSet())
        for (card in flowers) {
            val (title, effect, scoring) = definitions.getValue(card.name)
            assertEquals(title, card.title)
            assertEquals(6, card.quantity)
            assertEquals(card.name.substring(7, 9).toInt(), card.cost)
            assertEquals(effect, card.effect)
            assertEquals(scoring, card.scoringRule)
            assertEquals(effect, policies.forPlant(card).effect)
            assertTrue(engine.supports(effect))
            assertNotNull(GameEffectDecisionRequirements.forEffect(effect))
            if (effect in CardEffectReadiness.awaitingFlowerVerification) {
                val game = GameEngineTestFixture.game(rootCards = listOf(card))
                val failure = assertFailsWith<IllegalStateException> { CardEffectReadiness.requireExecutableGame(game) }
                assertTrue(failure.message.orEmpty().contains(card.name))
            } else {
                val game = GameEngineTestFixture.game(rootCards = listOf(card))
                val blocked = runCatching { CardEffectReadiness.requireExecutableGame(game) }
                assertFalse(blocked.exceptionOrNull()?.message.orEmpty().contains("Plant ${card.name}:"), card.name)
            }
        }
    }

    @Test
    fun nectarRefreshesExistingAndNewButterfliesAndBeeBoostStacks() {
        for (battle in listOf(false, true)) {
            with(Table("Flower_11_01", battle)) {
                val old = game.grove.butterflies.all.first()
                assertTrue(game.grove.butterflies.remove(old))
                actor.butterflies.add(old)
                actor.butterflies.faceDown(old)
                play()
                assertEquals(2, actor.butterflies.size)
                assertTrue(actor.butterflies.all.all { actor.butterflies.isFaceUp(it) })
                val use = BattleSupportAction.Shared(SupportAction.UseButterfly(old, HandDieChoice(0, 8, 3)))
                assertEquals(if (battle) 0 else 1, BattleSupportActionCost.paidSlots(actor, use))
                if (state != null) {
                    assertTrue(BattleSupportActionCost.affordable(actor, use, 0))
                    BattleRound(engine).researchActionCoordinator(game, state)
                        .researchTakeSupport(game, actor, round, state, use)
                    assertTrue(actor.butterflies.isFaceDown(old))
                }
                assertEquals(1, BattleSupportActionCost.paidSlots(other, use))
                cleanup()
                assertFalse(actor.freeBattleSupports.contains(FreeBattleSupport.BUTTERFLY))
            }
            with(Table("Flower_14_01", battle)) {
                val second = graft("Flower_14_01")
                play()
                assertEquals(4, actor.critterValues.valueOf(Critter.BEE))
                if (state == null) {
                    engine.execute(request.copy(source = GameEffectSource.Plant(second)))
                } else {
                    actor.tokens.add(checkNotNull(game.grove.tokens.pull(Token.SUNLIGHT)))
                    val again = BattleSupportAction.UseSunlight(BattleMainAction.ActivatePlant(second))
                    BattleRound(engine).researchActionCoordinator(game, state)
                        .researchTakeSupport(game, actor, round, state, again)
                    assertTrue(checkNotNull(actor.creature.get(second.id)).isFaceDown)
                }
                assertEquals(2, actor.critters.count(Critter.BEE))
                assertEquals(6, actor.critterValues.valueOf(Critter.BEE))
                assertEquals(2, other.critterValues.valueOf(Critter.BEE))
                val bee = BattleSupportAction.PlaceCritter(Critter.BEE, StrikeRow.TOP)
                assertEquals(if (battle) 0 else 1, BattleSupportActionCost.paidSlots(actor, bee))
                if (state != null) {
                    assertTrue(BattleSupportActionCost.affordable(actor, bee, 0))
                    BattleRound(engine).researchActionCoordinator(game, state)
                        .researchTakeSupport(game, actor, round, state, bee)
                    assertEquals(1, actor.critters.count(Critter.BEE))
                }
                assertEquals(1, BattleSupportActionCost.paidSlots(other, bee))
                cleanup()
                assertEquals(2, actor.critterValues.valueOf(Critter.BEE))
                assertFalse(actor.freeBattleSupports.contains(FreeBattleSupport.BEE))
            }
        }
    }

    @Test
    fun sunflowerCanFundAnImmediateExtraMain() {
        with(Table("Flower_11_04", false)) {
            game.grove.tokens.set(Token.SUNLIGHT, 0)
            assertFalse(engine.canExecute(request))
            game.grove.tokens.set(Token.SUNLIGHT, 1)
            play()
            assertEquals(1, actor.tokens.sunlightCount)
            assertEquals(0, game.grove.tokens.sunlightCount)
        }
        with(Table("Flower_11_04")) {
            actor.dice.addToSupply(FixedEffectDie(6, 4))
            play()
            assertEquals(2, actor.tokens.sunlightCount)
            val active = checkNotNull(state)
            val action = BattleSupportAction.UseSunlight(BattleMainAction.Draw)
            val coordinator = BattleRound(engine).researchActionCoordinator(game, active)
            assertEquals(1, BattleSupportActionCost.paidSlots(actor, action))
            coordinator.researchTakeSupport(game, actor, round, active, action)
            assertEquals(1, actor.tokens.sunlightCount)
            assertEquals(3, actor.dice.handSize)
        }
    }

    @Test
    fun backboneCountsSpentFlowersAndSnapdragonUsesAnyLiveTargetAfterRaise() {
        for (battle in listOf(false, true)) {
            with(Table("Flower_11_02", battle)) {
                graft("Flower_11_02", false)
                play()
                assertEquals(listOf(7, 6), values)
                assertTrue(entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
            }
            for (own in listOf(false, true)) {
                val target = object : FirstEffectChoiceStrategy() {
                    override fun chooseBattleDie(request: ChooseEffectBattleDieRequest): EffectBattleDieChoice {
                        val raised = request.legalChoices.single { it.ownerId.value == 1 && it.row == StrikeRow.TOP }
                        assertEquals(7, raised.die.value)
                        return if (own) raised else request.legalChoices.single {
                            it.ownerId.value == 2 && it.row == StrikeRow.MIDDLE
                        }
                    }
                }
                with(Table("Flower_11_03", battle, target)) {
                    graft("Vine_09_01")
                    play()
                    assertEquals(listOf(if (battle && own) 3 else 7, 2), values)
                    assertEquals(if (battle && !own) 1 else 2, other.dice.hand.last().value)
                    assertTrue(entries.none { it is GameEntry.RollReward })
                }
            }
        }
    }

    @Test
    fun backflipExcludesD4CurrentAndAlreadyFinishedRows() {
        val strategy = object : FirstEffectChoiceStrategy() {
            override fun chooseBattleDie(request: ChooseEffectBattleDieRequest): EffectBattleDieChoice {
                assertEquals(listOf(StrikeRow.MIDDLE), request.legalChoices.map { it.row })
                return request.legalChoices.single()
            }
        }
        with(Table("Flower_14_02", strategy = strategy, hand = listOf(FixedEffectDie(4, 2), FixedEffectDie(8, 2)))) {
            val small = FixedEffectDie(4, 1)
            other.dice.addToHand(small)
            checkNotNull(state).grid.placeDie(other, StrikeRow.BOTTOM, small)
            play()
            assertEquals(listOf(2, 7), values)
            assertEquals(listOf(7, 5, 1), other.dice.hand.map { it.value })
            assertTrue(entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
        }
        with(Table("Flower_14_02")) {
            checkNotNull(state).grid.closeRow(StrikeRow.MIDDLE)
            play()
            assertEquals(listOf(6, 2), values)
            assertEquals(listOf(7, 2), other.dice.hand.map { it.value })
        }
        with(Table("Flower_14_02", false, hand = listOf(FixedEffectDie(4, 2)))) {
            assertFalse(engine.canExecute(request))
        }
        // Designer ruling, 16 Dec 2026: the opponent half resolves without an own flip.
        with(Table("Flower_14_02", hand = listOf(FixedEffectDie(4, 2)))) {
            play()
            assertEquals(listOf(2), values)
            assertEquals(listOf(7, 5), other.dice.hand.map { it.value })
        }
    }

    @Test
    fun gustUsesInitialDistinctCountAndCanRepeatTheSamePhysicalDie() {
        val strategy = object : FirstEffectChoiceStrategy() {
            var calls = 0
            override fun chooseBattleDie(request: ChooseEffectBattleDieRequest): EffectBattleDieChoice {
                calls++
                if (calls == 1) return request.legalChoices.first { it.ownerId.value == 2 }
                assertTrue(request.legalChoices.all { it.ownerId.value == 1 })
                return request.legalChoices.first()
            }
        }
        for (battle in listOf(false, true)) {
            val repeated = object : FixedEffectDie(8, 5) {
                var rolls = 0
                override fun roll() = adjustTo(++rolls)
            }
            val last = if (battle) 10 else 6
            with(Table("Flower_14_03", battle, strategy,
                listOf(repeated, FixedEffectDie(6, 3), FixedEffectDie(last, 3)))) {
                play()
                assertEquals(2, repeated.rolls)
                assertEquals(if (battle) 3 else 2, entries.count { it is GameEntry.DieRolled })
                assertEquals(2, entries.count { it is GameEntry.RollReward })
            }
        }
        assertEquals(3, strategy.calls)
    }

    @Test
    fun petalRequiresStockAndCyclesBothExistingAndNewD4s() {
        val all = object : FirstEffectChoiceStrategy() {
            override fun chooseDice(request: ChooseEffectDiceRequest) = EffectDiceChoice(request.legalChoices)
        }
        for (battle in listOf(false, true)) with(Table("Flower_14_04", battle, all,
            listOf(FixedEffectDie(4, 2), FixedEffectDie(6, 4)))) {
            assertFalse(engine.canExecute(request))
            game.grove.graftBed.returnD4()
            actor.dice.addToSupply(FixedEffectDie(8, 5)).addToSupply(FixedEffectDie(10, 6))
            play()
            assertEquals(0, game.grove.graftBed.count(DieSides.D4))
            assertEquals(listOf(4, 4), actor.dice.discard.map { it.sides })
            assertEquals(listOf(4, 5, 6), values)
            assertEquals(3, entries.count { it is GameEntry.DieRolled })
            if (state != null) assertTrue(actor.dice.hand.all { state.grid.placementOf(it) != null })
        }
    }

    @Test
    fun burstingCountsAfterVineAndCapsBeforeDrawing() {
        for (battle in listOf(false, true)) {
            with(Table("Flower_17_01", battle, ready = true)) {
                actor.dice.addToSupply(FixedEffectDie(4, 4)).addToSupply(FixedEffectDie(10, 7))
                play()
                assertEquals(listOf(3, 6, 4), values)
                assertEquals(1, actor.dice.supplySize)
                assertTrue(checkNotNull(actor.creature.get(vine.id)).isFaceDown)
            }
            with(Table("Flower_17_01", battle, hand = listOf(
                FixedEffectDie(8, 8), FixedEffectDie(6, 6), FixedEffectDie(4, 4)))) {
                repeat(3) { actor.dice.addToSupply(FixedEffectDie(10, 5)) }
                play()
                assertEquals(2, entries.count { it is GameEntry.DieRolled })
                assertEquals(1, actor.dice.supplySize)
            }
        }
    }

    @Test
    fun forgetRollsAndRewardsBeforeVineSelectsTheNewMinimum() {
        for (battle in listOf(false, true)) with(Table("Flower_17_02", battle, ready = true)) {
            val recovered = SequenceEffectDie(10, 9, 1)
            actor.dice.addToDiscard(recovered)
            play()
            assertSame(recovered, actor.dice.hand.last())
            assertEquals(10, recovered.value)
            assertEquals(RollRewardKind.CRITTER_GAINED, entries.filterIsInstance<GameEntry.RollReward>().single().kind)
            assertTrue(checkNotNull(actor.creature.get(vine.id)).isFaceDown)
            if (state != null) assertNotNull(state.grid.placementOf(recovered))
        }
    }

    @Test
    fun queenDecidesAfterFirstDrawAndRejectsAnUnavailableBranch() {
        for (choice in DrawOrVine.entries) {
            val strategy = object : FirstEffectChoiceStrategy() {
                override fun chooseDrawOrVine(request: ChooseDrawOrVineRequest): DrawOrVine {
                    assertEquals(3, request.context.self.board.hand.size)
                    assertEquals(DrawOrVine.entries.toList(), request.legalChoices)
                    return choice
                }
            }
            for (battle in listOf(false, true)) with(Table("Flower_17_04", battle, strategy, ready = true)) {
                actor.dice.addToSupply(FixedEffectDie(4, 1)).addToSupply(FixedEffectDie(10, 3))
                play()
                assertEquals(if (choice == DrawOrVine.DRAW) listOf(3, 2, 1, 3) else listOf(3, 2, 4), values)
                assertEquals(choice == DrawOrVine.DRAW, actor.creature.get(vine.id)?.isFaceUp)
            }
        }
        val bad = object : FirstEffectChoiceStrategy() {
            override fun chooseDrawOrVine(request: ChooseDrawOrVineRequest) = DrawOrVine.VINE
        }
        with(Table("Flower_17_04", false, bad)) {
            repeat(2) { actor.dice.addToSupply(FixedEffectDie(8, 4)) }
            assertFailsWith<InvalidDecisionException> { engine.execute(request) }
            assertEquals(1, actor.dice.supplySize)
        }
    }

    @Test
    fun unavailableStepsNeverCreateDiceOrReplaySpentVines() {
        for (id in listOf("Flower_17_01", "Flower_17_02", "Flower_17_04")) {
            with(Table(id)) {
                assertFalse(engine.canExecute(request))
                val active = checkNotNull(state)
                assertFalse(BattleMainAction.ActivatePlant(source) in
                    BattleRound(engine).researchActionCoordinator(game, active)
                        .researchLegalMains(game, actor, round, active))
            }
            with(Table(id, ready = true)) {
                play()
                assertEquals(listOf(3, 6), values)
                assertTrue(entries.none { it is GameEntry.DieRolled })
                assertTrue(checkNotNull(actor.creature.get(vine.id)).isFaceDown)
            }
        }
        with(Table("Flower_17_02")) {
            actor.dice.addToDiscard(FixedEffectDie(6, 4))
            play()
            assertEquals(listOf(3, 2, 4), values)
        }
        with(Table("Flower_17_04")) {
            actor.dice.addToSupply(FixedEffectDie(8, 5))
            play()
            assertEquals(listOf(3, 2, 5), values)
        }
    }

    @Test
    fun flowerVineRootConsumesOneMainAndRespectsAncestorPath() {
        with(Table("Flower_17_01", vineId = "Vine_11_03", ready = true, extras = listOf("Root_09_02"))) {
            val root = graft("Root_09_02")
            assertFalse(engine.canExecute(request.copy(plantEffectPath = listOf(vine.id))))
            play()
            assertEquals(listOf(4, 4), values)
            assertTrue(listOf(source, vine, root).all { actor.creature.get(it.id)?.isFaceDown == true })
            assertEquals(3, entries.count { it is GameEntry.EffectResolved })
        }
    }

    @Test
    fun edelweissCanFlipAnotherCopyTwiceButCannotPlayIt() {
        val flips = object : FirstEffectChoiceStrategy() {
            var calls = 0
            override fun chooseOEdelweiss(request: ChooseOEdelweissRequest): OEdelweissChoice {
                calls++
                assertTrue(OEdelweissChoice.Done in request.legalChoices)
                assertFalse(request.legalChoices.filterIsInstance<OEdelweissChoice.Play>()
                    .any { it.card.cardName == "Flower_17_03" })
                return request.legalChoices.filterIsInstance<OEdelweissChoice.Flip>()
                    .single { it.card.cardName == "Flower_17_03" }
            }
        }
        with(Table("Flower_17_03", strategy = flips)) {
            val another = graft("Flower_17_03")
            play()
            assertEquals(2, flips.calls)
            assertTrue(checkNotNull(actor.creature.get(another.id)).isFaceUp)
        }
        val illegal = object : FirstEffectChoiceStrategy() {
            override fun chooseOEdelweiss(request: ChooseOEdelweissRequest) =
                OEdelweissChoice.Play(request.legalChoices.filterIsInstance<OEdelweissChoice.Flip>()
                    .single { it.card.cardName == "Flower_17_03" }.card)
        }
        with(Table("Flower_17_03", false, illegal)) {
            val another = graft("Flower_17_03")
            assertFailsWith<InvalidDecisionException> { engine.execute(request) }
            assertTrue(checkNotNull(actor.creature.get(another.id)).isFaceUp)
        }
    }

    @Test
    fun edelweissStopsOrPlaysTwoDifferentReadyCardsInOrder() {
        for (count in 0..2) {
            val strategy = object : FirstEffectChoiceStrategy() {
                override fun chooseOEdelweiss(request: ChooseOEdelweissRequest): OEdelweissChoice {
                    if (request.choiceNumber > count) return OEdelweissChoice.Done
                    val id = if (request.choiceNumber == 1) "Vine_09_01" else "Flower_11_02"
                    return request.legalChoices.filterIsInstance<OEdelweissChoice.Play>().single { it.card.cardName == id }
                }
            }
            with(Table("Flower_17_03", strategy = strategy, ready = true, extras = listOf("Flower_11_02"))) {
                val backbone = graft("Flower_11_02")
                play()
                assertEquals(count == 0, actor.creature.get(vine.id)?.isFaceUp)
                assertEquals(count < 2, actor.creature.get(backbone.id)?.isFaceUp)
                assertEquals(listOf(listOf(3, 2), listOf(3, 6), listOf(7, 6))[count], values)
            }
        }
    }
}
