package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.battle.*
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.RollRewardKind
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.error.InvalidDecisionException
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
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.test.*

class V39RootsTest {
    private data class Spec(val id: String, val title: String, val effect: GameEffect, val vp: Int)

    private val specs = listOf(
        Spec("Root_05_01", "Root Double Down", GameEffect.DOUBLE_DIE_DRAW_IF_MAX, 1),
        Spec("Root_05_02", "Root Four More", GameEffect.DISTRIBUTE_FOUR_RAISES, 1),
        Spec("Root_05_03", "Root on a Roll", GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS, 1),
        Spec("Root_05_04", "Root Well", GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT, 1),
        Spec("Root_07_01", "Root Awakening", GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW, 2),
        Spec("Root_07_02", "Root Appreciation", GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT, 2),
        Spec("Root_07_03", "Root Transplant", GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY, 1),
        Spec("Root_07_04", "Root Kindred", GameEffect.SET_DIE_TO_MATCH_ANOTHER, 2),
        Spec("Root_09_01", "Root & Scoot", GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW, 2),
        Spec("Root_09_02", "Root Cause", GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE, 2),
        Spec("Root_09_03", "Root Loot", GameEffect.DRAW_CHOSEN_SUPPLY_DIE, 2),
        Spec("Root_09_04", "Root Recall", GameEffect.MULCH_CHOSEN_DISCARD_DIE, 2),
    )
    private val registry = PlantCardRegistry().apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST))
    }
    private val executor = DefaultGameEffectExecutor()

    private open class Choices : FirstEffectChoiceStrategy() {
        override fun chooseDieSize(request: ChooseEffectDieSizeRequest) = request.legalChoices.last()
        override fun chooseDice(request: ChooseEffectDiceRequest) =
            EffectDiceChoice(request.legalChoices.take(request.maxChoices))
    }

    private class CountingDie : FixedEffectDie(6, 4) {
        var rolls = 0
        override fun roll() = adjustTo(++rolls)
    }

    private inner class Table(id: String, battle: Boolean = false, strategy: EffectStrategy = Choices()) {
        val card = checkNotNull(registry.getCard(id))
        val first = CountingDie()
        val second = FixedEffectDie(8, 3)
        val actor = EffectTestFixture.player(1, listOf(first, second), strategy)
        val other = EffectTestFixture.player(2, listOf(FixedEffectDie(6, 5)))
        val game = GameEngineTestFixture.game(
            cultivationRounds = if (battle) 0 else 1,
            battleRounds = if (battle) 1 else 0,
            players = listOf(actor, other),
            rootCards = listOf(card)
        )
        val market = game.grove.plantMarket
        val creature = actor.creature
        val graft = plant(id)
        val state = if (battle) BattleState(game.players).apply {
            activateThreeEngagements()
            grid.placeDie(actor, StrikeRow.TOP, first)
            grid.placeDie(actor, StrikeRow.MIDDLE, second)
            grid.placeDie(other, StrikeRow.TOP, other.dice.hand.single())
        } else null
        val request = GameEffectRequest(game, actor, card.effect, GameEffectSource.Plant(graft),
            if (battle) GameEffectPhase.BATTLE else GameEffectPhase.CULTIVATION, state)

        fun plant(name: String): dugsolutions.leaf.v35.player.creature.CreatureCard {
            val physical = checkNotNull(market.stackFor(name)?.take())
            val placed = creature.graft(physical, creature.legalPlacements(physical).first())
            creature.faceUp(placed.id)
            return placed.faceUp()
        }

        fun play() {
            assertTrue(executor.canExecute(request), card.title)
            executor.execute(request)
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

    @Test
    fun identitiesMatchTheExportAndTheNamedScorers() {
        val scorers = HumanBaselineCardScorerRegistry()
        assertEquals(specs.map { it.id }.sorted(), registry.getAllCards().map { it.name }.sorted())
        specs.forEach { spec ->
            val card = checkNotNull(registry.getCard(spec.id))
            assertEquals(spec.title, card.title)
            assertEquals(spec.effect, card.effect)
            assertEquals(spec.effect, scorers.forPlant(card).effect)
            assertEquals(PlantScoringRule.Fixed(spec.vp), card.scoringRule)
            assertTrue(executor.supports(card.effect))
            val contract = assertNotNull(GameEffectDecisionRequirements.forEffect(card.effect))
            if (card.name == "Root_07_03") {
                val pair = setOf(EffectDecisionMechanism.EFFECT_TRANSPLANT_PAIR)
                assertEquals(pair, contract.cultivation)
                assertEquals(pair, contract.battle)
            }
            if (card.effect in CardEffectReadiness.awaitingRootVerification) {
                assertFailsWith<IllegalStateException> { CardEffectReadiness.requireExecutableGame(Table(spec.id).game) }
            } else {
                val blocked = runCatching { CardEffectReadiness.requireExecutableGame(Table(spec.id).game) }
                assertFalse(blocked.exceptionOrNull()?.message.orEmpty().contains("Plant ${card.name}:"), card.name)
            }
        }
    }

    @TestFactory
    fun bothPhases() = specs.flatMap { spec ->
        listOf(false, true).map { battle ->
            DynamicTest.dynamicTest("${spec.title} battle=$battle") {
                with(Table(spec.id, battle)) {
                    val dice = actor.dice
                    dice.addToSupply(FixedEffectDie(4, 4)).addToSupply(FixedEffectDie(12, 6))
                    dice.addToDiscard(FixedEffectDie(10, 5))
                    if (spec.id == "Root_09_01" && state != null) {
                        game.grove.critters.remove(Critter.BEE)
                        actor.critters.add(Critter.BEE)
                        state.grid.placeCritter(actor, StrikeRow.TOP, Critter.BEE)
                    }
                    if (state != null && spec.id == "Root_07_03") {
                        BattleRound(executor).researchActionCoordinator(game, state).researchTakeMain(
                            game, actor, checkNotNull(game.roundDeck.next()), state,
                            BattleMainAction.ActivatePlant(graft), BattleMainActionStage.FIRST
                        )
                    } else play()
                    when (spec.id) {
                        "Root_05_01" -> {
                            assertEquals(6, first.value)
                            assertEquals(4, dice.hand.last().sides)
                            assertEquals(3, dice.handSize)
                        }
                        "Root_05_02" -> assertEquals(listOf(6, 5), dice.hand.map { it.value })
                        "Root_05_03" -> {
                            assertEquals(3, first.rolls)
                            assertEquals(3, first.value)
                            assertEquals(List(3) { RollRewardKind.IGNORED },
                                game.chronicle.entries.filterIsInstance<GameEntry.RollReward>().map { it.kind })
                        }
                        "Root_05_04" -> {
                            assertTrue(actor.enhancedWater)
                            assertEquals(1, actor.tokens.spendableWaterCount)
                            assertFalse(other.enhancedWater)
                            assertEquals(battle, actor.freeBattleSupports.contains(FreeBattleSupport.WATER))
                            cleanup()
                            assertFalse(actor.enhancedWater)
                            assertFalse(actor.freeBattleSupports.contains(FreeBattleSupport.WATER))
                        }
                        "Root_07_01" -> {
                            assertEquals(2, dice.handSize)
                            assertTrue(dice.hand.none { it === first })
                            assertTrue(dice.hand.all { it.sides == 8 })
                            assertTrue(game.chronicle.entries.any { it is GameEntry.DieRolled })
                        }
                        "Root_07_02" -> {
                            play()
                            assertEquals(2, actor.critters.count(Critter.WORM))
                            assertEquals(3, actor.critterValues.valueOf(Critter.WORM))
                            assertEquals(1, other.critterValues.valueOf(Critter.WORM))
                            val worm = BattleSupportAction.PlaceCritter(Critter.WORM, StrikeRow.TOP)
                            assertEquals(if (battle) 0 else 1, BattleSupportActionCost.paidSlots(actor, worm))
                            assertEquals(1, BattleSupportActionCost.paidSlots(other, worm))
                            assertEquals(battle, actor.freeBattleSupports.contains(FreeBattleSupport.WORM))
                            cleanup()
                            assertEquals(1, actor.critterValues.valueOf(Critter.WORM))
                            assertFalse(actor.freeBattleSupports.contains(FreeBattleSupport.WORM))
                        }
                        "Root_07_03" -> {
                            val replacement = creature.cards.single()
                            assertEquals(graft.position, replacement.position)
                            assertNotEquals(graft.id, replacement.id)
                            assertEquals(card.cost + 2, replacement.card.cost)
                            assertTrue(replacement.isFaceUp)
                            assertEquals(card.quantity, market.stackFor(card)?.remaining)
                            assertEquals(replacement.card.quantity - 1, market.stackFor(replacement.card)?.remaining)
                        }
                        "Root_07_04" -> assertEquals(4, second.value)
                        "Root_09_01" -> {
                            assertTrue(dice.isSupplyEmpty)
                            assertEquals(if (battle) 4 else 3, dice.discardSize)
                            if (state != null) {
                                assertSame(second, dice.hand.single())
                                assertTrue(state.grid.isPlayerWithdrawn(actor.id, StrikeRow.TOP))
                                assertFalse(StrikeRow.TOP in BattlePlacementResolver().legalRows(state, actor))
                                assertEquals(9, game.grove.critters.count(Critter.BEE))
                                val result = StrikeFinishCoordinator().finish(game, state, StrikeRow.TOP) {
                                    DecisionContext.EMPTY
                                }.resolution
                                assertEquals(listOf(other.id), result.totals.map { it.playerId })
                                assertTrue(result.wounds.isEmpty())
                            }
                        }
                        "Root_09_02" -> {
                            assertEquals(3, first.value)
                            assertTrue(game.chronicle.entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
                        }
                        "Root_09_03" -> {
                            assertEquals(12, dice.hand.last().sides)
                            assertEquals(4, dice.supply.single().sides)
                        }
                        "Root_09_04" -> {
                            assertTrue(dice.isDiscardEmpty)
                            assertEquals(10, actor.tokens.pendingMulchTokens.single().sides?.value)
                            assertEquals(0, actor.tokens.mulchCount)
                        }
                        else -> error(spec.id)
                    }
                    if (state != null && spec.id in setOf("Root_05_01", "Root_09_03", "Root_07_01")) {
                        assertTrue(dice.hand.all { state.grid.placementOf(it) != null })
                    }
                }
            }
        }
    }

    @Test
    fun transplantCanReplaceAnotherSpentGraftWithoutChangingItsPosition() {
        val strategy = object : Choices() {
            override fun chooseTransplant(request: ChooseTransplantRequest) =
                request.legalChoices.single { it.target.cardName == "Vine_1" && it.replacementName == "Vine_2" }
        }
        with(Table("Root_07_03", strategy = strategy)) {
            val vine = plant("Vine_1")
            creature.faceDown(vine.id)
            play()
            assertNotNull(creature.get(graft.id))
            assertNull(creature.get(vine.id))
            val replacement = creature.cards.single { it.card.name == "Vine_2" }
            assertTrue(replacement.isFaceUp)
            assertEquals(vine.position, replacement.position)
            assertEquals(vine.card.quantity, market.stackFor(vine.card)?.remaining)
        }
    }

    @Test
    fun transplantRejectsWrongPriceAndMissingStockBeforeMutation() {
        val strategy = object : Choices() {
            override fun chooseTransplant(request: ChooseTransplantRequest) =
                request.legalChoices.first().copy(replacementName = "Root_1")
        }
        with(Table("Root_07_03", strategy = strategy)) {
            val stock = market.stacks.map { it.remaining }
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(stock, market.stacks.map { it.remaining })
            for (stack in market.stacks.filter { it.card.cost == 9 }) {
                repeat(stack.remaining) { assertNotNull(stack.take()) }
            }
            assertFalse(executor.canExecute(request))
            assertEquals(graft, creature.cards.single())
        }
    }

    @Test
    fun kindredRejectsAnOversizedSourceAndCauseExcludesD4() {
        val strategy = object : Choices() {
            override fun chooseDiePair(request: ChooseEffectDiePairRequest): EffectDiePairChoice {
                val only = request.legalChoices.single()
                return EffectDiePairChoice(only.target, only.source)
            }
        }
        with(Table("Root_07_04", strategy = strategy)) {
            second.adjustTo(8)
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(4, first.value)
            assertEquals(8, second.value)
        }
        with(Table("Root_09_02")) {
            actor.dice.clear()
            actor.dice.addToHand(FixedEffectDie(4, 1))
            assertFalse(executor.canExecute(request))
        }
    }

    @Test
    fun shortagesAndCaps() {
        with(Table("Root_05_04", battle = true)) {
            game.grove.tokens.set(Token.WATER, 0)
            play()
            assertEquals(0, actor.tokens.waterCount)
            assertTrue(actor.enhancedWater)
            assertTrue(actor.freeBattleSupports.contains(FreeBattleSupport.WATER))
        }
        with(Table("Root_07_01")) {
            first.adjustTo(3)
            val bed = game.grove.graftBed
            while (bed.take(DieSides.D10)) { /* exhaust */ }
            play()
            assertTrue(actor.dice.hand.any { it.sides == 12 })
            for (size in DieSides.entries.filter { it.value > 8 }) {
                while (bed.take(size)) { /* exhaust */ }
            }
            assertFalse(executor.canExecute(request))
        }
        with(Table("Root_09_04")) {
            assertFalse(executor.canExecute(request))
            actor.dice.addToDiscard(FixedEffectDie(6, 5))
            game.grove.tokens.set(Token.MULCH(), 0)
            assertFalse(executor.canExecute(request))
            assertEquals(1, actor.dice.discardSize)
        }
        with(Table("Root_05_01")) {
            first.adjustTo(2)
            actor.dice.addToSupply(FixedEffectDie(4, 4))
            play()
            assertEquals(4, first.value)
            assertEquals(1, actor.dice.supplySize)
            play()
            play()
            assertEquals(6, first.value)
            assertEquals(3, actor.dice.handSize)
        }
        with(Table("Root_05_02")) {
            first.adjustTo(6)
            second.adjustTo(7)
            play()
            assertEquals(8, second.value)
            assertFalse(executor.canExecute(request))
        }
    }

    @Test
    fun lootRefillsOnlyWhenEmptyAndRejectsAbsentSize() {
        with(Table("Root_09_03")) {
            assertFalse(executor.canExecute(request))
            actor.dice.addToDiscard(FixedEffectDie(8, 4))
            play()
            assertEquals(3, actor.dice.handSize)
            assertTrue(actor.dice.isDiscardEmpty)
        }
        val invalid = object : Choices() {
            override fun chooseDieSize(request: ChooseEffectDieSizeRequest) = DieSides.D20
        }
        with(Table("Root_09_03", strategy = invalid)) {
            actor.dice.addToSupply(FixedEffectDie(4, 2))
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(1, actor.dice.supplySize)
            assertEquals(2, actor.dice.handSize)
        }
    }

    @Test
    fun scootLimitsSupplyDiscardToThreeAndAllowsNone() {
        with(Table("Root_09_01")) {
            repeat(5) { actor.dice.addToSupply(FixedEffectDie(6, 2)) }
            play()
            assertEquals(3, actor.dice.discardSize)
            assertEquals(2, actor.dice.supplySize)
        }
        val invalid = object : Choices() {
            override fun chooseDice(request: ChooseEffectDiceRequest) =
                EffectDiceChoice(request.legalChoices.take(4))
        }
        with(Table("Root_09_01", battle = true, strategy = invalid)) {
            repeat(4) { actor.dice.addToSupply(FixedEffectDie(6, 3)) }
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(4, actor.dice.supplySize)
            assertFalse(checkNotNull(state).grid.isPlayerWithdrawn(actor.id, StrikeRow.TOP))
        }
        with(Table("Root_09_01", battle = true)) {
            play()
            assertSame(second, actor.dice.hand.single())
        }
    }

    /** Designer ruling, 16 Dec 2026: the Raise stands when Battle capacity prevents the Draw. */
    @Test
    fun doubleDownKeepsItsRaiseWithoutBattleCapacityToDraw() {
        with(Table("Root_05_01", battle = true)) {
            val grid = checkNotNull(state).grid
            first.adjustTo(3)
            repeat(2) {
                val filler = FixedEffectDie(4, 1)
                actor.dice.addToHand(filler)
                grid.placeDie(actor, StrikeRow.TOP, filler)
            }
            grid.withdrawPlayer(actor.id, StrikeRow.MIDDLE)
            grid.withdrawPlayer(actor.id, StrikeRow.BOTTOM)
            actor.dice.addToSupply(FixedEffectDie(4, 4))
            assertEquals(0, BattlePlacementResolver().availableSlots(state, actor))

            play()

            assertEquals(6, first.value)
            assertEquals(1, actor.dice.supplySize)
            assertEquals(4, actor.dice.handSize)
        }
    }

    /** Designer ruling, 16 Dec 2026: an empty Strike Square may still be withdrawn from. */
    @Test
    fun scootWithdrawsFromAnEmptyStrikeSquareAndReturnsItsCritters() {
        val offered = mutableListOf<StrikeRow>()
        val bottom = object : Choices() {
            override fun chooseStrikeRow(request: ChooseEffectStrikeRowRequest): StrikeRow {
                offered += request.legalChoices
                return StrikeRow.BOTTOM
            }
        }
        with(Table("Root_09_01", battle = true, strategy = bottom)) {
            val grid = checkNotNull(state).grid
            game.grove.critters.remove(Critter.WORM)
            actor.critters.add(Critter.WORM)
            grid.placeCritter(actor, StrikeRow.BOTTOM, Critter.WORM)
            val grovedWorms = game.grove.critters.count(Critter.WORM)
            assertTrue(grid.square(actor.id, StrikeRow.BOTTOM).dice.isEmpty())
            assertTrue(actor.dice.isSupplyEmpty)

            play()

            assertEquals(StrikeRow.entries.toList(), offered)
            assertTrue(grid.isPlayerWithdrawn(actor.id, StrikeRow.BOTTOM))
            assertTrue(grid.square(actor.id, StrikeRow.BOTTOM).critters.isEmpty())
            assertEquals(grovedWorms + 1, game.grove.critters.count(Critter.WORM))
            assertFalse(StrikeRow.BOTTOM in BattlePlacementResolver().legalRows(state, actor))
            assertEquals(2, actor.dice.handSize)
            assertTrue(actor.dice.isDiscardEmpty)
            assertFalse(grid.isPlayerWithdrawn(actor.id, StrikeRow.TOP))
        }
    }

    @Test
    fun scootResolvesTheDiscardWhenNoStrikeRemainsToLeave() {
        with(Table("Root_09_01", battle = true)) {
            val grid = checkNotNull(state).grid
            StrikeRow.entries.forEach { grid.withdrawPlayer(actor.id, it) }
            assertFalse(executor.canExecute(request))
            actor.dice.addToSupply(FixedEffectDie(6, 2))
            play()
            assertTrue(actor.dice.isSupplyEmpty)
            assertEquals(1, actor.dice.discardSize)
        }
    }

    @Test
    fun enhancedWaterSpendsOnceValidatesBothTargetsAndKeepsOrdinaryWaterPending() {
        for (battle in listOf(false, true)) with(Table("Root_05_04", battle)) {
            val support = SupportActionExecutor(RollResolver(game.grove, game.chronicle),
                RefreshResolver(game.chronicle), executor)
            fun use(action: SupportAction) {
                if (state == null) support.executeCultivation(game, actor, action)
                else support.executeBattle(game, actor, state, action)
            }
            game.grove.tokens.pull(Token.WATER)
            actor.tokens.gainWaterForLater()
            play()
            val a = HandDieChoice(0, 6, 4)
            val b = HandDieChoice(1, 8, 3)
            val pair = SupportAction.UseWaterReroll(a, b)
            assertEquals(3, SupportAction.UseWaterReroll.choices(listOf(a, b), true).size)
            assertFailsWith<InvalidDecisionException> { use(pair.copy(second = a)) }
            assertEquals(1, actor.tokens.spendableWaterCount)
            assertEquals(0, first.rolls)
            if (battle) {
                for (action in listOf(pair, SupportAction.UseWaterRefresh)) {
                    val shared = BattleSupportAction.Shared(action)
                    assertEquals(0, BattleSupportActionCost.paidSlots(actor, shared))
                    assertEquals(1, BattleSupportActionCost.paidSlots(other, shared))
                }
            }
            use(pair)
            assertEquals(2, game.chronicle.entries.count { it is GameEntry.DieRolled })
            assertFalse(actor.tokens.canSpendWater)
            assertTrue(actor.tokens.pendingWaterCount >= 1)
        }
    }
}
