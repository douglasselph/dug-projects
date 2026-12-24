package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.RollRewardKind
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.round.battle.BattleMainActionStage
import dugsolutions.leaf.v35.game.round.battle.BattleSupportActionCost
import dugsolutions.leaf.v35.game.round.battle.BattleRound
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.test.*

class V39VinesTest {
    private data class Spec(val id: String, val title: String, val effect: GameEffect, val vp: Int)

    private val specs = listOf(
        Spec("Vine_07_01", "Shift Happens", GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE, 2),
        Spec("Vine_07_02", "Vine and Again", GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT, 2),
        Spec("Vine_07_03", "Vine and Punishment", GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3, 2),
        Spec("Vine_07_04", "Vine Yield", GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS, 1),
        Spec("Vine_09_01", "Low & Behold", GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX, 2),
        Spec("Vine_09_02", "Parting Thorn", GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE, 2),
        Spec("Vine_09_03", "Saplink Trellis", GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE, 2),
        Spec("Vine_09_04", "Vine and Dine", GameEffect.SPEND_CRITTER_TO_RAISE_FIVE, 2),
        Spec("Vine_11_01", "Reap What You Roll", GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT, 2),
        Spec("Vine_11_02", "Berry Tasty", GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT, 3),
        Spec("Vine_11_03", "Rise and Vine", GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT, 2),
        Spec("Vine_11_04", "Vine's the Limit", GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT, 2),
    )
    private val registry = PlantCardRegistry().apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
            CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
    }
    private val engine = DefaultGameEffectExecutor()

    private inner class Table(
        id: String,
        battle: Boolean = false,
        strategy: EffectStrategy = FirstEffectChoiceStrategy(),
        hand: List<Die> = listOf(FixedEffectDie(8, 3), FixedEffectDie(6, 2))
    ) {
        // Dice(initialHand) sorts by size. Append in script order so first-choice
        // decisions and Battle row placements refer to the intended physical dice.
        val actor = EffectTestFixture.player(1, effectStrategy = strategy).also { player ->
            hand.forEach { die -> player.dice.addToHand(die) }
        }
        val other = EffectTestFixture.player(2).apply {
            dice.addToHand(FixedEffectDie(8, 7))
            dice.addToHand(FixedEffectDie(6, 2))
        }
        val game = GameEngineTestFixture.game(
            cultivationRounds = if (battle) 0 else 1,
            battleRounds = if (battle) 1 else 0,
            players = listOf(actor, other)
        )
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

        fun graft(id: String, ready: Boolean = true, owner: Player = actor): CreatureCard {
            val card = checkNotNull(registry.getCard(id))
            val creature = owner.creature
            val placed = creature.graft(card, creature.legalPlacements(card).first())
            if (ready) creature.faceUp(placed.id)
            return checkNotNull(creature.get(placed.id))
        }

        fun play() {
            assertTrue(engine.canExecute(request))
            engine.execute(request)
        }

        fun battleMain() {
            val active = checkNotNull(state)
            BattleRound(engine).researchActionCoordinator(game, active).researchTakeMain(
                game, actor, checkNotNull(game.roundDeck.next()), active,
                BattleMainAction.ActivatePlant(source), BattleMainActionStage.FIRST
            )
            assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
            assertEquals(1, entries.count { it is GameEntry.MainAction })
            assertTrue(entries.none { it is GameEntry.SupportAction })
        }
    }

    @Test
    fun catalogAndNamedPoliciesAgree() {
        val scorers = HumanBaselineCardScorerRegistry()
        assertEquals(specs.map { it.id }.sorted(),
            registry.getAllCards().filter { it.type == PlantType.VINE }.map { it.name }.sorted())
        for (spec in specs) {
            val card = assertNotNull(registry.getCard(spec.id))
            assertEquals(spec.title, card.title)
            assertEquals(spec.id.substring(5, 7).toInt(), card.cost)
            assertEquals(PlantScoringRule.Fixed(spec.vp), card.scoringRule)
            assertEquals(spec.effect, card.effect)
            assertEquals(spec.effect, scorers.forPlant(card).effect)
            assertTrue(engine.supports(card.effect))
            assertNotNull(GameEffectDecisionRequirements.forEffect(card.effect))
        }
    }

    @TestFactory
    fun costElevenChains() = specs.takeLast(4).flatMap { spec ->
        listOf(false, true).flatMap { battle ->
            listOf(false, true).map { ready ->
                DynamicTest.dynamicTest("${spec.title} battle=$battle ready=$ready") {
                    with(Table(spec.id, battle)) {
                        val cause = graft("Root_09_02", ready)
                        val recall = graft("Root_09_04")
                        // Recall would become valid after Reap, so exhaust the shared supply.
                        game.grove.tokens.set(dugsolutions.leaf.v35.tokens.Token.MULCH(), 0)
                        actor.dice.addToSupply(FixedEffectDie(4, 1)).addToSupply(FixedEffectDie(10, 6))
                        if (battle) battleMain() else play()
                        val expected = when (spec.id) {
                            "Vine_11_01" -> listOf(if (ready) 5 else 2, 1, 6)
                            "Vine_11_02" -> listOf(if (ready) 2 else 7, 2)
                            "Vine_11_03" -> listOf(if (ready) 4 else 5, 4)
                            "Vine_11_04" -> listOf(if (ready) 1 else 8, 2)
                            else -> error(spec.id)
                        }
                        assertEquals(expected, values)
                        assertTrue(checkNotNull(actor.creature.get(cause.id)).isFaceDown)
                        assertTrue(checkNotNull(actor.creature.get(recall.id)).isFaceUp)
                        val effects = entries.filterIsInstance<GameEntry.EffectResolved>()
                        assertEquals(if (ready) 2 else 1, effects.size)
                        assertEquals(if (ready) 1 else 0, effects.count { it.effect == cause.card.effect })
                        if (state != null) assertTrue(actor.dice.hand.all { state.grid.placementOf(it) != null })
                        if (spec.id == "Vine_11_01") {
                            assertEquals(8, actor.dice.discard.single().sides)
                            assertEquals(2, entries.count { it is GameEntry.DieRolled })
                            assertEquals(RollRewardKind.CRITTER_GAINED,
                                entries.filterIsInstance<GameEntry.RollReward>().single().kind)
                        } else assertTrue(entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
                    }
                }
            }
        }
    }

    @Test
    fun yieldNeedsASecondOneAndAFlowerForItsSecondPoint() {
        // v39-02 p. 20: at most 2 VP per activation, so three 1s still score 2.
        for (battle in listOf(false, true)) for (flower in listOf(false, true)) for (ones in 0..3) {
            val hand = listOf(FixedEffectDie(8, 3), FixedEffectDie(6, 2), FixedEffectDie(6, 4))
            with(Table("Vine_07_04", battle, hand = hand)) {
                if (flower) graft("Flower_11_04", false)
                assertTrue(actor.dice.hand.size >= ones)
                actor.dice.hand.take(ones).forEach { it.adjustTo(1) }
                // Designer ruling, 23 Dec 2026: with no 1 showing the card has no effect to perform.
                if (ones == 0) assertTrue(!engine.canExecute(request)) else play()
                assertEquals(minOf(ones, if (flower) 2 else 1), actor.vp)
                assertEquals(0, other.vp)
            }
        }
    }

    @Test
    fun shiftOffersOwnFlowersAndOnlyOpponentRootsAndVinesInBattle() {
        for (battle in listOf(false, true)) {
            val strategy = object : FirstEffectChoiceStrategy() {
                override fun chooseShiftTarget(request: ChooseShiftTargetRequest): ShiftTarget {
                    val opponents = request.legalChoices.filter { it.ownerId.value == 2 }
                    assertEquals(if (battle) setOf("Root_05_01", "Vine_09_01") else emptySet(),
                        opponents.map { it.plant.cardName }.toSet())
                    assertTrue(request.legalChoices.any { it.plant.cardName == "Flower_11_04" && it.ownerId.value == 1 })
                    return request.legalChoices.single {
                        it.plant.cardName == (if (battle) "Root_05_01" else "Flower_11_04") &&
                            it.ownerId.value == (if (battle) 2 else 1)
                    }
                }
            }
            with(Table("Vine_07_01", battle, strategy)) {
                val own = graft("Flower_11_04", false)
                val root = graft("Root_05_01", false, other)
                graft("Vine_09_01", true, other)
                graft("Flower_11_04", true, other)
                play()
                assertEquals(!battle, actor.creature.get(own.id)?.isFaceUp)
                assertEquals(battle, other.creature.get(root.id)?.isFaceUp)
            }
        }
    }

    @Test
    fun reuseDoesNotReadyTheSpentRootOrReenterAnAncestor() {
        with(Table("Vine_07_02")) {
            val root = graft("Root_09_02", false)
            play()
            assertEquals(6, values.first())
            assertTrue(checkNotNull(actor.creature.get(root.id)).isFaceDown)
            actor.creature.faceUp(root.id)
            val another = graft("Vine_07_02", false)
            actor.creature.faceDown(source.id)
            play()
            assertEquals(3, entries.count { it is GameEntry.EffectResolved &&
                it.effect == GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT })
            assertTrue(checkNotNull(actor.creature.get(another.id)).isFaceDown)
        }
    }

    @Test
    fun punishmentRollsOnlyInCultivationAndReducesAllOpposingDiceInOneRow() {
        for (face in listOf(1, 3, 4)) with(Table("Vine_07_03", hand = listOf(SequenceEffectDie(8, 5, face)))) {
            actor.dice.addToSupply(FixedEffectDie(6, 5))
            play()
            assertEquals(if (face == 3) 2 else 1, actor.dice.handSize)
            assertEquals(if (face == 1) 1 else 0, entries.count { it is GameEntry.RollReward })
        }
        with(Table("Vine_07_03", true)) {
            val extra = FixedEffectDie(4, 2)
            other.dice.addToHand(extra)
            checkNotNull(state).grid.placeDie(other, StrikeRow.TOP, extra)
            play()
            assertEquals(listOf(4, 2, 1), other.dice.hand.map { it.value })
            assertEquals(listOf(3, 2), values)
            assertTrue(entries.none { it is GameEntry.DieRolled || it is GameEntry.RollReward })
        }
    }

    @Test
    fun lowAndBeholdOffersAllTiedMinimaRegardlessOfSize() {
        val strategy = object : FirstEffectChoiceStrategy() {
            override fun chooseDie(request: ChooseEffectDieRequest): EffectDieChoice {
                assertEquals(setOf(4, 8), request.legalChoices.map { it.sides }.toSet())
                return request.legalChoices.single { it.sides == 8 }
            }
        }
        for (battle in listOf(false, true)) with(Table("Vine_09_01", battle, strategy,
            listOf(FixedEffectDie(4, 1), FixedEffectDie(8, 1), FixedEffectDie(10, 2)))) {
            play()
            assertEquals(listOf(1, 8, 2), values)
            assertTrue(entries.none { it is GameEntry.RollReward || it is GameEntry.DieRolled })
        }
    }

    @Test
    fun thornAllowsDecliningOwnFlipAndActorChoosesOpponentFlipThenSnip() {
        val strategy = object : FirstEffectChoiceStrategy() {
            var decline = true
            override fun chooseOptionalPlant(request: ChooseOptionalEffectPlantRequest) =
                if (decline) null else request.legalChoices.last()

            override fun chooseOpponentPlantWound(request: ChooseEffectOpponentPlantWoundRequest) =
                request.legalChoices.last()
        }
        with(Table("Vine_09_02", strategy = strategy)) {
            val own = graft("Root_05_01", false)
            play()
            assertTrue(checkNotNull(actor.creature.get(own.id)).isFaceDown)
            strategy.decline = false
            play()
            assertTrue(checkNotNull(actor.creature.get(own.id)).isFaceUp)
        }
        with(Table("Vine_09_02", true, strategy)) {
            val stack = checkNotNull(game.grove.plantMarket.stackFor("Root_1"))
            val card = checkNotNull(stack.take())
            val creature = other.creature
            val target = creature.graft(card, creature.legalPlacements(card).first())
            creature.faceUp(target.id)
            val second = graft("Vine_09_01", owner = other)
            play()
            assertTrue(checkNotNull(creature.get(target.id)).isFaceUp)
            assertTrue(checkNotNull(creature.get(second.id)).isFaceDown)
            creature.snip(second.id)
            play()
            assertTrue(checkNotNull(creature.get(target.id)).isFaceDown)
            play()
            assertNull(creature.get(target.id))
            assertEquals(card.quantity, stack.remaining)
        }
    }

    @Test
    fun saplinkCountsSpentAndReadyGraftsAndReselectsDistinctDiceForEachPair() {
        val strategy = object : FirstEffectChoiceStrategy() {
            val indices = mutableListOf<Int>()
            override fun chooseDie(request: ChooseEffectDieRequest) =
                request.legalChoices.first().also { indices.add(it.index) }
        }
        for (battle in listOf(false, true)) with(Table("Vine_09_03", battle, strategy,
            listOf(FixedEffectDie(8, 6), FixedEffectDie(6, 1), FixedEffectDie(8, 2)))) {
            strategy.indices.clear()
            graft("Root_05_01", false)
            graft("Vine_07_03")
            graft("Flower_11_04")
            play()
            assertEquals(listOf(0, 1, 0, 1, 1, 2), strategy.indices)
            assertEquals(listOf(8, 4, 3), values)
        }
    }

    @Test
    fun dineReturnsOneOwnedTokenAndRejectsInvalidPaymentBeforeMutation() {
        for (battle in listOf(false, true)) for (token in Critter.entries) {
            with(Table("Vine_09_04", battle, hand = listOf(FixedEffectDie(6, 4)))) {
                assertFalse(engine.canExecute(request))
                val stock = game.grove.critters.count(token)
                assertTrue(game.grove.critters.remove(token))
                actor.critters.add(token)
                play()
                assertEquals(listOf(6), values)
                assertEquals(0, actor.critters.count(token))
                assertEquals(stock, game.grove.critters.count(token))
            }
        }
        val invalid = object : FirstEffectChoiceStrategy() {
            override fun chooseCritterAndDie(request: ChooseEffectCritterDieRequest) =
                request.legalChoices.first().copy(critter = Critter.BEE)
        }
        with(Table("Vine_09_04", strategy = invalid)) {
            actor.critters.add(Critter.WORM)
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(1, actor.critters.count(Critter.WORM))
            assertEquals(listOf(3, 2), values)
        }
    }

    @Test
    fun chainRecomputesRootLegalityAndRejectsForgedSelection() {
        with(Table("Vine_11_03")) {
            val root = graft("Root_05_02")
            actor.dice.hand.forEach { it.adjustTo(it.sides - 1) }
            play()
            assertEquals(listOf(8, 6), values)
            assertTrue(checkNotNull(actor.creature.get(root.id)).isFaceUp)
        }
        val invalid = object : FirstEffectChoiceStrategy() {
            override fun choosePlantEffect(request: ChooseEffectPlantRequest) =
                request.legalChoices.single().copy(isFaceUp = false)
        }
        with(Table("Vine_11_02", strategy = invalid)) {
            val root = graft("Root_09_02")
            assertFailsWith<InvalidDecisionException> { play() }
            assertEquals(listOf(7, 2), values)
            assertTrue(checkNotNull(actor.creature.get(root.id)).isFaceUp)
        }
    }

    @Test
    fun growthPopChargesOnlyTheVineAndSpendsBothCards() {
        with(Table("Vine_11_03", true)) {
            val root = graft("Root_09_02")
            repeat(3) { graft("Root_05_01", false) }
            val active = checkNotNull(state)
            val action = BattleSupportAction.Shared(SupportAction.UseGrowthPop(5, source))
            assertEquals(1, BattleSupportActionCost.paidSlots(actor, action))
            BattleRound(engine).researchActionCoordinator(game, active).researchTakeSupport(
                game, actor, checkNotNull(game.roundDeck.next()), active, action
            )
            assertTrue(actor.growthPops.available.isEmpty())
            assertTrue(checkNotNull(actor.creature.get(source.id)).isFaceDown)
            assertTrue(checkNotNull(actor.creature.get(root.id)).isFaceDown)
            assertEquals(1, entries.count { it is GameEntry.SupportAction })
            assertTrue(entries.none { it is GameEntry.MainAction })
            assertEquals(listOf(4, 4), values)
        }
    }

    @Test
    fun rootOnlyFollowUpWhenThePrimaryStepCannotResolve() {
        for ((id, sides) in listOf("Vine_11_02" to 6, "Vine_11_04" to 20)) {
            with(Table(id, hand = listOf(FixedEffectDie(sides, 2)))) {
                assertFalse(engine.canExecute(request))
                graft("Root_09_02")
                play()
                assertEquals(listOf(sides - 1), values)
            }
        }
        // Designer ruling, 16 Dec 2026: the discard is required only for the Draw 2.
        for (battle in listOf(false, true)) {
            with(Table("Vine_11_01", battle, hand = emptyList())) {
                actor.dice.addToSupply(FixedEffectDie(10, 6))
                assertFalse(engine.canExecute(request))
                val well = graft("Root_05_04")
                play()
                assertTrue(actor.dice.hand.isEmpty())
                assertTrue(actor.dice.isDiscardEmpty)
                assertEquals(1, actor.dice.supplySize)
                assertTrue(actor.enhancedWater)
                assertTrue(checkNotNull(actor.creature.get(well.id)).isFaceDown)
            }
        }
    }

    @Test
    fun reapDiscardMakesRecallAvailableAfterBothDraws() {
        with(Table("Vine_11_01", true)) {
            val root = graft("Root_09_04")
            actor.dice.addToSupply(FixedEffectDie(4, 4)).addToSupply(FixedEffectDie(6, 4))
            battleMain()
            assertTrue(actor.dice.discard.isEmpty())
            assertEquals(8, actor.tokens.pendingMulchTokens.single().sides?.value)
            assertTrue(checkNotNull(actor.creature.get(root.id)).isFaceDown)
        }
    }
}
