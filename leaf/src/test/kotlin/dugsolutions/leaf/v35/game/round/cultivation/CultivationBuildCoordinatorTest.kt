package dugsolutions.leaf.v35.game.round.cultivation

import dugsolutions.leaf.v35.error.InvalidDecisionException
import dugsolutions.leaf.v35.error.InvalidGameStateException
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.RoundEffectSlot
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.game.operation.RefreshResolver
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.SupportActionExecutor
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.creature.GraftPlacement
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainPolicy
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportDecision
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportPolicy
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.player.dice.PlayerDice
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.wisp.domain.WispCard
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CultivationBuildCoordinatorTest {

    @Test
    fun execute_routesHighLevelMainChoiceThroughIndependentMainPolicy() {
        val strategy = SequenceStrategy(
            CultivationAction.Main(CultivationMainAction.RoundEffect1),
            CultivationAction.Main(CultivationMainAction.RoundEffect1),
            CultivationAction.Done
        )
        val first = player(
            id = 1,
            supply = emptyList(),
            strategy = strategy,
            mainPolicy = CultivationMainPolicy { request ->
                // Both Round effects are legal in this fixture. Replacing the
                // reference choice proves the new seam controls WHICH Main is
                // executed without taking over Cultivation Support timing.
                assertTrue(CultivationMainAction.RoundEffect2 in request.legalActions)
                CultivationMainAction.RoundEffect2
            }
        )
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        val result = fixture.coordinator.executeActions(fixture.game, fixture.card)

        assertEquals(
            listOf(CultivationMainAction.RoundEffect2, CultivationMainAction.RoundEffect2),
            result.actions.filter { it.playerId == first.id }.map { it.action }
        )
        val choices = fixture.game.chronicle.entries
            .filterIsInstance<GameEntry.RoundEffectChoice>()
            .filter { it.playerId == first.id && it.selectedMainAction != null }
        assertTrue(choices.isNotEmpty())
        assertEquals(MainActionKind.ROUND_EFFECT_1, choices.first().humanBaselineSelectedMainAction)
        assertEquals(MainActionKind.ROUND_EFFECT_2, choices.first().selectedMainAction)
        assertEquals(listOf(2, 1, 0), strategy.requests.map { it.mainActionsRemaining })
    }


    @Test
    fun execute_openingDrawsThree_thenRequiresExactlyTwoMainActionsAndDone() {
        val strategy = RoundEffectStrategy()
        val first = player(1, dice(4), strategy)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        val result = fixture.coordinator.execute(fixture.game, fixture.card)

        assertEquals(3, result.openingDrawCounts.getValue(first.id))
        assertEquals(listOf(2, 1, 0), strategy.requests.map { it.mainActionsRemaining })
        assertEquals(2, result.actions.count { it.playerId == first.id })
        assertTrue(result.supportActions.none { it.playerId == first.id })
    }

    @Test
    fun execute_recordsMainActionDecisionProbabilityMetadataWithoutChangingLegality() {
        val strategy = SequenceStrategy(
            CultivationAction.Main(
                action = CultivationMainAction.RoundEffect1,
                decisionProbabilityPercent = 75
            ),
            CultivationAction.Main(CultivationMainAction.RoundEffect2),
            CultivationAction.Done
        )
        val first = player(1, emptyList(), strategy)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val recorded = fixture.game.chronicle.entries
            .filterIsInstance<GameEntry.MainAction>()
            .first { it.playerId == first.id }
        assertEquals(75, recorded.decisionProbabilityPercent)
        val opportunities = fixture.game.chronicle.entries
            .filterIsInstance<GameEntry.RoundEffectOpportunity>()
            .filter { it.playerId == first.id }
        assertTrue(opportunities.isNotEmpty())
        assertTrue(opportunities.first().firstExecutable)
        assertTrue(opportunities.first().secondExecutable)
        val choices = fixture.game.chronicle.entries
            .filterIsInstance<GameEntry.RoundEffectChoice>()
            .filter { it.playerId == first.id }
        assertTrue(choices.isNotEmpty())
        assertEquals(MainActionKind.ROUND_EFFECT_1, choices.first().selectedMainAction)
        assertTrue(MainActionKind.ROUND_EFFECT_1 in choices.first().legalMainActions)
        assertTrue(MainActionKind.ROUND_EFFECT_2 in choices.first().legalMainActions)
    }

    @Test
    fun execute_supportMayOccurBeforeBetweenAndAfterMainActions() {
        val first = player(1, emptyList(), SequenceStrategy())
        first.tokens.add(Token.WATER)
        first.tokens.add(Token.MULCH(DieSides.D6))
        val grafted = graft(first, plant("FlipMe"), -1, 0)
        first.critters.add(Critter.WORM)

        val strategy = first.decisions.cultivation as SequenceStrategy
        strategy.actions.addAll(
            listOf(
                CultivationAction.Support(SupportAction.UseWaterRefresh),
                CultivationAction.Main(CultivationMainAction.RoundEffect1),
                CultivationAction.Support(SupportAction.UseWormFlip(grafted.id)),
                CultivationAction.Main(CultivationMainAction.RoundEffect2),
                CultivationAction.Support(SupportAction.UseMulch(Token.MULCH(DieSides.D6))),
                CultivationAction.Done
            )
        )

        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))
        val result = fixture.coordinator.execute(fixture.game, fixture.card)

        assertEquals(2, result.actions.count { it.playerId == first.id })
        assertEquals(3, result.supportActions.count { it.playerId == first.id })
        assertEquals(listOf(2, 2, 1, 1, 0, 0), strategy.requests.map { it.mainActionsRemaining })
        assertTrue(first.creature.get(grafted.id)!!.isFaceDown)
        assertEquals(1, first.dice.handSize) // Mulch die
    }

    @Test
    fun execute_doneIsNotOfferedUntilBothMainActionsAreUsed() {
        val strategy = RecordingStrategy()
        val first = player(1, emptyList(), strategy)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        assertFalse(CultivationAction.Done in strategy.requests[0].legalChoices)
        assertFalse(CultivationAction.Done in strategy.requests[1].legalChoices)
        assertTrue(CultivationAction.Done in strategy.requests[2].legalChoices)
    }

    @Test
    fun execute_supportPassFinishesWhenNoLegalMainRemainsEvenWithUnusedMainTokens() {
        val strategy = SequenceStrategy(
            CultivationAction.Support(SupportAction.UseMulch(Token.MULCH(DieSides.D6)))
        )
        val first = player(
            id = 1,
            supply = emptyList(),
            strategy = strategy,
            supportPolicy = CultivationSupportPolicy { CultivationSupportDecision.Pass }
        )
        first.tokens.add(Token.MULCH(DieSides.D6))
        val effects = RecordingEffectExecutor(executable = { false })
        val fixture = fixture(
            first,
            player(2, emptyList(), RoundEffectStrategy()),
            effects
        )

        val result = fixture.coordinator.executeActions(fixture.game, fixture.card)

        assertTrue(result.actions.none { it.playerId == first.id })
        assertTrue(result.supportActions.none { it.playerId == first.id })
        assertEquals(1, strategy.requests.size)
        assertEquals(2, strategy.requests.single().mainActionsRemaining)
    }

    @Test
    fun executeActions_finishesWhenPlayerHasNoLegalCultivationAction() {
        val strategy = RecordingStrategy()
        val first = player(1, emptyList(), strategy)
        val effects = RecordingEffectExecutor(executable = { false })
        val fixture = fixture(
            first,
            player(2, emptyList(), RoundEffectStrategy()),
            effects
        )

        val result = fixture.coordinator.executeActions(fixture.game, fixture.card)

        assertTrue(result.actions.none { it.playerId == first.id })
        assertTrue(result.supportActions.none { it.playerId == first.id })
        assertTrue(strategy.requests.isEmpty())
    }

    @Test
    fun execute_repeatedDecisionStateFailsInsteadOfLoopingForever() {
        val strategy = RepeatWispStrategy()
        val first = player(1, emptyList(), strategy)
        val loopingWisp = wisp("Looping")
        first.wisps.addAll(listOf(loopingWisp))

        val effects = RecordingEffectExecutor(
            onExecute = { request ->
                val source = request.source
                if (source is GameEffectSource.Wisp) {
                    // Simulate a broken effect/executor that leaves the same Support
                    // Action available after it resolves. The coordinator must catch
                    // the repeated decision state instead of trusting the strategy to
                    // eventually choose something else.
                    request.actor.wisps.addAll(listOf(source.card))
                }
            }
        )
        val fixture = fixture(
            first,
            player(2, emptyList(), RoundEffectStrategy()),
            effects
        )

        val error = assertFailsWith<InvalidGameStateException> {
            fixture.coordinator.execute(fixture.game, fixture.card)
        }

        assertTrue(error.reason.contains("could loop forever"))
        assertEquals(1, strategy.requests.size)
    }

    @Test
    fun execute_changingDecisionStateStillHasHardLoopCeiling() {
        val strategy = RepeatWispStrategy()
        val first = player(1, emptyList(), strategy)
        val loopingWisp = wisp("ChangingLoop")
        first.wisps.addAll(listOf(loopingWisp))

        val effects = RecordingEffectExecutor(
            onExecute = { request ->
                val source = request.source
                if (source is GameEffectSource.Wisp) {
                    // Keep the same Support Action alive, but also change visible
                    // state so the repeated-state guard alone cannot catch it.
                    request.actor.wisps.addAll(listOf(source.card))
                    request.actor.addVp(1)
                }
            }
        )
        val fixture = fixture(
            first,
            player(2, emptyList(), RoundEffectStrategy()),
            effects
        )

        val error = assertFailsWith<InvalidGameStateException> {
            fixture.coordinator.execute(fixture.game, fixture.card)
        }

        assertTrue(error.reason.contains("Build may be looping"))
        assertEquals(100, strategy.requests.size)
    }

    @Test
    fun execute_supportDoesNotConsumeMainAction() {
        val strategy = SequenceStrategy()
        val first = player(1, emptyList(), strategy)
        first.tokens.add(Token.WATER)
        strategy.actions.addAll(
            listOf(
                CultivationAction.Support(SupportAction.UseWaterRefresh),
                CultivationAction.Main(CultivationMainAction.RoundEffect1),
                CultivationAction.Main(CultivationMainAction.RoundEffect2),
                CultivationAction.Done
            )
        )
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        assertEquals(listOf(2, 2, 1, 0), strategy.requests.map { it.mainActionsRemaining })
    }

    @Test
    fun execute_offersOwnedNormalWispButNotImmediateOrBattleOnlyWisp() {
        val strategy = RecordingStrategy()
        val first = player(1, emptyList(), strategy)
        val normal = wisp("Normal")
        val immediate = wisp("Quake", playImmediately = true)
        val battleOnly = wisp("Battle", battleOnly = true)
        first.wisps.addAll(listOf(normal, immediate, battleOnly))
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val offered = strategy.requests.first().legalChoices
            .filterIsInstance<CultivationAction.Support>()
            .map { it.action }
            .filterIsInstance<SupportAction.PlayWisp>()
            .map { it.card }
        assertEquals(listOf(normal), offered)
    }

    @Test
    fun execute_offersWaterMulchWormButterflySupportOnlyWhenAvailable() {
        val strategy = RecordingStrategy()
        val die = FixedDie(8, 5)
        val first = player(1, emptyList(), strategy, hand = listOf(die))
        first.tokens.add(Token.WATER)
        first.tokens.add(Token.MULCH(DieSides.D8))
        first.critters.add(Critter.WORM)
        first.butterflies.add(Butterfly.GREEN)
        val grafted = graft(first, plant("Vine"), -1, 0)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val supports = strategy.requests.first().legalChoices
            .filterIsInstance<CultivationAction.Support>()
            .map { it.action }
        assertTrue(SupportAction.UseWaterRefresh in supports)
        assertTrue(supports.any { it is SupportAction.UseWaterReroll })
        assertTrue(SupportAction.UseMulch(Token.MULCH(DieSides.D8)) in supports)
        assertTrue(SupportAction.UseWormFlip(grafted.id) in supports)
        assertTrue(supports.any { it is SupportAction.UseButterfly })
    }

    @Test
    fun execute_pendingMulchIsNotOfferedAsSupportDuringSameBuild() {
        val strategy = RecordingStrategy()
        val first = player(1, emptyList(), strategy, hand = listOf(FixedDie(8, 5)))
        first.tokens.add(Token.PENDING_MULCH(DieSides.D8))
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val offeredSupports = strategy.requests
            .flatMap { it.legalChoices }
            .filterIsInstance<CultivationAction.Support>()
            .map { it.action }

        assertFalse(offeredSupports.any { it is SupportAction.UseMulch })
        assertEquals(1, first.tokens.pendingMulchCount)
        assertEquals(0, first.tokens.mulchCount)
    }

    @Test
    fun execute_supportActionIsRegeneratedAfterResourceIsConsumed() {
        val strategy = SequenceStrategy()
        val first = player(1, emptyList(), strategy)
        first.tokens.add(Token.WATER)
        strategy.actions.addAll(
            listOf(
                CultivationAction.Support(SupportAction.UseWaterRefresh),
                CultivationAction.Main(CultivationMainAction.RoundEffect1),
                CultivationAction.Main(CultivationMainAction.RoundEffect2),
                CultivationAction.Done
            )
        )
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        assertFalse(
            strategy.requests[1].legalChoices.any {
                it == CultivationAction.Support(SupportAction.UseWaterRefresh)
            }
        )
    }

    @Test
    fun execute_baselineStillUsesTwoMainActionsThenFinishes() {
        val first = player(1, dice(5), DecisionDirector.baseline().cultivation)
        first.tokens.add(Token.WATER)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        val result = fixture.coordinator.execute(fixture.game, fixture.card)

        // A change to the official Round/Plant market may change which two
        // Main Actions are best.  This regression tests the TWO-action rule,
        // not a particular Human Baseline score ordering.
        assertEquals(2, result.actions.count { it.playerId == first.id })
        assertTrue(result.supportActions.none { it.playerId == first.id })
        assertEquals(1, first.tokens.waterCount)
    }

    @Test
    fun execute_selectedPlantEffectRunsThenPlantFlipsFaceDown() {
        val strategy = SelectPlantStrategy()
        val first = player(1, emptyList(), strategy)
        val active = graft(first, plant("Active", GameEffect.GAIN_ONE_VP), -1, 0)
        first.creature.faceUp(active.id)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val request = fixture.effects.requests.first { it.source is GameEffectSource.Plant }
        assertEquals(GameEffect.GAIN_ONE_VP, request.effect)
        assertEquals(active.id, assertIs<GameEffectSource.Plant>(request.source).card.id)
        assertTrue(first.creature.get(active.id)!!.isFaceDown)
    }

    @Test
    fun execute_roundEffectsMayStillBeUsedRepeatedly() {
        val first = player(1, emptyList(), RoundEffectStrategy())
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        fixture.coordinator.execute(fixture.game, fixture.card)

        val requests = fixture.effects.requests.filter { it.actor === first }
        assertEquals(2, requests.size)
        assertTrue(requests.all {
            assertIs<GameEffectSource.Round>(it.source).slot == RoundEffectSlot.FIRST
        })
    }


    @Test
    fun execute_offersOnlyMainAndWispEffectsReportedExecutable() {
        val strategy = RecordingStrategy()
        val first = player(1, emptyList(), strategy)
        val supportedWisp = wisp("Supported")
        val unsupportedWisp = wisp("Unsupported").copy(effect = GameEffect.SET_DIE_TO_MATCH_ANOTHER)
        first.wisps.addAll(listOf(supportedWisp, unsupportedWisp))

        val effects = RecordingEffectExecutor { request ->
            when (val source = request.source) {
                is GameEffectSource.Round -> source.slot == RoundEffectSlot.FIRST
                is GameEffectSource.Wisp -> source.card == supportedWisp
                is GameEffectSource.Plant -> false
            }
        }
        val fixture = fixture(
            first,
            player(2, emptyList(), RoundEffectStrategy()),
            effects
        )

        fixture.coordinator.execute(fixture.game, fixture.card)

        val firstChoices = strategy.requests.first().legalChoices
        assertTrue(
            CultivationAction.Main(CultivationMainAction.RoundEffect1) in firstChoices
        )
        assertFalse(
            CultivationAction.Main(CultivationMainAction.RoundEffect2) in firstChoices
        )
        val wisps = firstChoices
            .filterIsInstance<CultivationAction.Support>()
            .map { it.action }
            .filterIsInstance<SupportAction.PlayWisp>()
            .map { it.card }
        assertEquals(listOf(supportedWisp), wisps)
    }

    @Test
    fun execute_invalidSupportChoiceIsRejectedBeforeMutation() {
        val invalid = CultivationAction.Support(
            SupportAction.UseWormFlip(CreatureCardId(999))
        )
        val strategy = SequenceStrategy(invalid)
        val first = player(1, emptyList(), strategy)
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))

        assertFailsWith<InvalidDecisionException> {
            fixture.coordinator.execute(fixture.game, fixture.card)
        }

        assertTrue(fixture.effects.requests.isEmpty())
        assertTrue(fixture.game.chronicle.entries.none {
            it is GameEntry.SupportAction && it.playerId == first.id
        })
    }

    @Test
    fun execute_interleavesDecisionsInDeterministicSeatingOrder() {
        val order = mutableListOf<Int>()
        val first = player(1, emptyList(), RoundEffectStrategy { order += 1 })
        val second = player(2, emptyList(), RoundEffectStrategy { order += 2 })
        val fixture = fixture(first, second)

        fixture.coordinator.execute(fixture.game, fixture.card)

        // Each strategy is asked twice for Main Actions and once to choose Done.
        assertEquals(listOf(1, 2, 1, 2, 1, 2), order)
    }

    @Test
    fun execute_whenBattleCardProvided_rejectsBeforeMutation() {
        val first = player(1, dice(3), RoundEffectStrategy())
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()))
        val battle = fixture.game.roundDeck.cards.cards.first { it.type == RoundCardType.BATTLE }

        assertFailsWith<IllegalArgumentException> {
            fixture.coordinator.execute(fixture.game, battle)
        }

        assertTrue(first.dice.hand.isEmpty())
        assertTrue(fixture.game.chronicle.entries.isEmpty())
    }

    @Test
    fun growthPopBuildAfterBothMainsRequiresReadyExecutablePlantAndSurvivesRefreshAndSnip() {
        val strategy = RoundEffectStrategy()
        val first = player(1, emptyList(), strategy, supportPolicy = CultivationSupportPolicy { request ->
            val pop = request.legalActions.filterIsInstance<SupportAction.UseGrowthPop>().firstOrNull()
            if (pop != null && request.observation.mainActionsRemaining == 0) CultivationSupportDecision.Use(pop)
            else CultivationSupportDecision.Pass
        })
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()),
            RecordingEffectExecutor(executable = { it.source !is GameEffectSource.Plant || it.effect == GameEffect.GAIN_ONE_VP }))
        val vine = plant("Test Vine", GameEffect.GAIN_ONE_VP)
        val creature = first.creature
        repeat(4) {
            val blocked = plant("Blocked")
            creature.graft(blocked, creature.legalPlacements(blocked).first())
        }
        val target = creature.graft(vine, creature.legalPlacements(vine).first())
        fun build() = fixture.coordinator.executeActions(fixture.game, fixture.card)
        assertTrue(build().supportActions.isEmpty())
        assertEquals(listOf(5), first.growthPops.available)
        val refresh = RefreshResolver(fixture.game.chronicle)
        assertTrue(refresh.refresh(first))
        val result = build()
        assertEquals(2, result.actions.count { it.playerId == first.id })
        val pop = assertIs<SupportAction.UseGrowthPop>(result.supportActions.single().action)
        assertEquals(target.id, pop.card.id)
        assertTrue(requireNotNull(creature.get(target.id)).isFaceDown)
        assertTrue(refresh.refresh(first))
        assertTrue(first.growthPops.available.isEmpty())
        assertTrue(creature.snip(target.id) != null)
        assertEquals(target.id, first.growthPops.usedOn[5])
        CultivationCleanupCoordinator(refresh).execute(fixture.game)
        assertEquals(listOf(5), first.growthPops.available)
        assertTrue(first.growthPops.usedOn.isEmpty())
    }

    @Test
    fun growthPopCancelledWhenEarlierSimultaneousEffectRemovesTarget() {
        val second = player(2, emptyList(), RoundEffectStrategy(), supportPolicy = CultivationSupportPolicy { request ->
            CultivationSupportDecision.Use(request.legalActions.filterIsInstance<SupportAction.UseGrowthPop>().single())
        })
        val creature = second.creature
        val vine = plant("Test Vine", GameEffect.GAIN_ONE_VP)
        repeat(5) { creature.graft(vine, creature.legalPlacements(vine).first()) }
        val target = creature.cards.last()
        creature.faceUp(target.id)
        val effects = RecordingEffectExecutor(onExecute = {
            if (it.actor !== second && creature.get(target.id) != null) creature.snip(target.id)
        })
        val fixture = fixture(player(1, emptyList(), RoundEffectStrategy()), second, effects)
        val result = fixture.coordinator.executeActions(fixture.game, fixture.card)
        assertTrue(result.supportActions.isEmpty())
        assertEquals(listOf(5), second.growthPops.available)
        assertTrue(effects.requests.none { it.source is GameEffectSource.Plant })
        assertTrue(fixture.game.chronicle.entries.filterIsInstance<GameEntry.GrowthPop>().all { it.plantCardId == null })
    }

    @Test
    fun growthPopCanReuseRefreshedPlantWithSecondAwardEvenIfActivationRemovesIt() {
        val first = player(1, emptyList(), RoundEffectStrategy(), supportPolicy = CultivationSupportPolicy { request ->
            CultivationSupportDecision.Use(request.legalActions.filterIsInstance<SupportAction.UseGrowthPop>().first())
        })
        val creature = first.creature
        val vine = plant("Reusable", GameEffect.GAIN_ONE_VP)
        repeat(8) { creature.graft(vine, creature.legalPlacements(vine).first()) }
        val target = creature.cards.last()
        creature.faceUp(target.id)
        val effects = RecordingEffectExecutor(onExecute = { request ->
            if (request.actor === first) {
                when (request.source) {
                    is GameEffectSource.Round -> creature.faceUp(target.id)
                    is GameEffectSource.Plant -> if (first.growthPops.available.isEmpty()) {
                        requireNotNull(creature.snip(target.id))
                    }
                    else -> Unit
                }
            }
        })
        val fixture = fixture(first, player(2, emptyList(), RoundEffectStrategy()), effects)
        val result = fixture.coordinator.executeActions(fixture.game, fixture.card)
        assertEquals(2, result.actions.count { it.playerId == first.id })
        assertEquals(2, result.supportActions.size)
        assertEquals(mapOf(5 to target.id, 8 to target.id), first.growthPops.usedOn)
        assertTrue(creature.get(target.id) == null)
        val events = fixture.game.chronicle.entries.filterIsInstance<GameEntry.GrowthPop>()
        assertEquals(listOf(target.id.value, target.id.value), events.mapNotNull { it.plantCardId })
    }

    private fun fixture(
        first: Player,
        second: Player,
        effects: RecordingEffectExecutor = RecordingEffectExecutor()
    ): Fixture {
        val game = GameEngineTestFixture.game(
            cultivationRounds = 1,
            battleRounds = 1,
            players = listOf(first, second)
        )
        val roll = RollResolver(game.grove, game.chronicle)
        return Fixture(
            game = game,
            card = game.roundDeck.cards.cards.first { it.type == RoundCardType.CULTIVATION },
            effects = effects,
            coordinator = CultivationBuildCoordinator(
                rollResolver = roll,
                effectExecutor = effects,
                supportActionExecutor = SupportActionExecutor(
                    rollResolver = roll,
                    refreshResolver = RefreshResolver(game.chronicle),
                    effectExecutor = effects
                )
            )
        )
    }

    private fun player(
        id: Int,
        supply: List<Die>,
        strategy: CultivationStrategy,
        hand: List<Die> = emptyList(),
        mainPolicy: CultivationMainPolicy? = null,
        supportPolicy: CultivationSupportPolicy? = null
    ): Player {
        val baseline = DecisionDirector.baseline()
        return Player(
            id = PlayerId(id),
            decisions = baseline.copy(
                cultivation = strategy,
                cultivationMain = mainPolicy ?: baseline.cultivationMain,
                cultivationSupport = supportPolicy ?: baseline.cultivationSupport
            ),
            dice = PlayerDice(supply = supply, hand = hand)
        )
    }

    private fun dice(count: Int): List<Die> =
        List(count) { FixedDie(6, 4) }

    private fun graft(
        player: Player,
        card: PlantCard,
        x: Int,
        y: Int
    ): CreatureCard = player.creature.graft(
        card,
        GraftPlacement(
            side = if (x < 0) CreatureSide.LEFT else CreatureSide.RIGHT,
            position = CreaturePosition(x, y)
        )
    )

    private fun plant(
        name: String,
        effect: GameEffect = GameEffect.UNKNOWN
    ): PlantCard = PlantCard(
        quantity = 1,
        name = name,
        title = name,
        type = PlantType.VINE,
        cost = 5,
        lineIcon = null,
        vpIcon = "",
        typeIcon = "",
        fgColor = "",
        textColor = "",
        fullImage = "",
        backgroundImage = "",
        cardBackgroundImage = "",
        effect = effect
    )

    private fun wisp(
        name: String,
        playImmediately: Boolean = false,
        battleOnly: Boolean = false
    ): WispCard = WispCard(
        quantity = 1,
        name = name,
        title = name,
        count = 1,
        effect = GameEffect.GAIN_ONE_VP,
        lineIcons = null,
        lineIconsHeight = 0,
        vpIcon = null,
        mainBackdrop = "",
        playImmediately = playImmediately,
        battleOnly = battleOnly
    )

    private class FixedDie(sides: Int, value: Int) : Die(sides) {
        init {
            adjustTo(value)
        }
        override fun roll(): Die = this
    }

    private open class RoundEffectStrategy(
        private val onChoose: () -> Unit = {}
    ) : CultivationStrategy {
        val requests = mutableListOf<ChooseCultivationActionRequest>()

        override fun chooseAction(
            request: ChooseCultivationActionRequest
        ): CultivationAction {
            requests += request
            onChoose()
            return if (request.mainActionsRemaining > 0) {
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            } else {
                CultivationAction.Done
            }
        }
    }

    private class RecordingStrategy : RoundEffectStrategy()

    private class SelectPlantStrategy : CultivationStrategy {
        override fun chooseAction(
            request: ChooseCultivationActionRequest
        ): CultivationAction {
            if (request.mainActionsRemaining == 0) return CultivationAction.Done
            val plant = request.legalChoices
                .filterIsInstance<CultivationAction.Main>()
                .map { it.action }
                .filterIsInstance<CultivationMainAction.ActivatePlant>()
                .firstOrNull()
            return CultivationAction.Main(
                plant ?: CultivationMainAction.RoundEffect1
            )
        }
    }

    private class RepeatWispStrategy : CultivationStrategy {
        val requests = mutableListOf<ChooseCultivationActionRequest>()

        override fun chooseAction(
            request: ChooseCultivationActionRequest
        ): CultivationAction {
            requests += request
            return request.legalChoices
                .filterIsInstance<CultivationAction.Support>()
                .first { it.action is SupportAction.PlayWisp }
        }
    }

    private class SequenceStrategy(
        vararg initial: CultivationAction
    ) : CultivationStrategy {
        val actions = ArrayDeque(initial.toList())
        val requests = mutableListOf<ChooseCultivationActionRequest>()

        override fun chooseAction(
            request: ChooseCultivationActionRequest
        ): CultivationAction {
            requests += request
            return actions.removeFirst()
        }
    }

    private class RecordingEffectExecutor(
        private val onExecute: (GameEffectRequest) -> Unit = {},
        private val executable: (GameEffectRequest) -> Boolean = { true }
    ) : GameEffectExecutor {
        val requests = mutableListOf<GameEffectRequest>()

        override fun canExecute(request: GameEffectRequest): Boolean =
            executable(request)

        override fun execute(request: GameEffectRequest) {
            requests += request
            onExecute(request)
        }
    }

    private data class Fixture(
        val game: Game,
        val card: RoundCard,
        val effects: RecordingEffectExecutor,
        val coordinator: CultivationBuildCoordinator
    )
}
