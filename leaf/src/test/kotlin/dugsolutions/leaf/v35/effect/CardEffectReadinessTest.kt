package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.RoundValueResolver
import dugsolutions.leaf.v35.round.domain.RoundCard
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardEffectReadinessTest {

    @Test
    fun officialWispDeckIsReadyWithoutDealingTheEvent() {
        val game = GameEngineTestFixture.game(1, 0, populateWispDeck = true)
        val cards = game.grove.wispDeck.cards.cards
        assertEquals(32, cards.size)
        assertTrue(cards.none { it.name == "Wisp_Quake" || it.effect in CardEffectReadiness.pending })
        CardEffectReadiness.requireExecutableGame(game)
    }

    @Test
    fun newlyImplementedOfficialMechanicsAreExecutableButLegacySunlightRaiseIsNot() {
        val executor = DefaultGameEffectExecutor()
        val official = listOf(
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE
        )
        for (effect in official) {
            assertTrue(executor.supports(effect), effect.name)
            assertFalse(effect in CardEffectReadiness.pending)
            assertTrue(GameEffectDecisionRequirements.forEffect(effect) != null)
        }
        assertFalse(executor.supports(retiredSunlightEffect))
        assertTrue(executor.supports(GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS))
        val game = GameEngineTestFixture.game(cultivationRounds = 1, battleRounds = 0)
        CardEffectReadiness.requireExecutableGame(game)
    }

    @Test
    fun eventIsReachableEvenWhenTheOnlyPhysicalWispHasAnImplementedEffect() {
        val game = GameEngineTestFixture.game(1, 0, populateWispDeck = true)
        val deck = game.grove.wispDeck
        deck.setupExact(listOf(deck.cards.cards.first { it.name == "Wisp_Gain_Green" }))
        CardEffectReadiness.requireExecutableGame(game)
        assertTrue(DefaultGameEffectExecutor().supports(GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE))
        assertEquals(1, deck.remaining)
    }

    @Test
    fun everyPendingEffectRejectsBothQueriesAndExecutionByName() {
        val actor = EffectTestFixture.player(1)
        val game = EffectTestFixture.game(actor, EffectTestFixture.player(2))
        val executor = DefaultGameEffectExecutor()
        assertEquals(14, CardEffectReadiness.pending.size)
        assertEquals(7, CardEffectReadiness.awaitingRootVerification.size)
        for (effect in CardEffectReadiness.pending) {
            val request = EffectTestFixture.request(game, actor, effect)
            assertFalse(executor.supports(effect))
            assertTrue(GameEffectDecisionRequirements.forEffect(effect) != null)
            val query = assertFailsWith<IllegalArgumentException> { executor.canExecute(request) }
            val execution = assertFailsWith<IllegalArgumentException> { executor.execute(request) }
            assertTrue(query.message.orEmpty().contains(effect.name))
            assertTrue(execution.message.orEmpty().contains(effect.name))
        }
    }

    @Test
    fun pendingSourceCannotMasqueradeAsAnImplementedRequest() {
        val actor = EffectTestFixture.player(1)
        val game = EffectTestFixture.game(actor, EffectTestFixture.player(2))
        val card = EffectTestFixture.roundCard(GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS)
        val request = EffectTestFixture.request(
            game, actor, GameEffect.GAIN_ONE_VP,
            GameEffectSource.Round(card, RoundEffectSlot.FIRST)
        )
        val executor = DefaultGameEffectExecutor()
        assertFailsWith<IllegalArgumentException> { executor.canExecute(request) }
        assertFailsWith<IllegalArgumentException> { executor.execute(request) }
    }

    @Test
    fun retiredSunlightRaiseCannotExecuteAsAnOfficialEffect() {
        val actor = EffectTestFixture.player(1)
        val game = EffectTestFixture.game(actor, EffectTestFixture.player(2))
        val executor = DefaultGameEffectExecutor()
        val legacy = retiredSunlightEffect
        val request = EffectTestFixture.request(game, actor, legacy)
        assertFalse(executor.supports(legacy))
        assertFalse(executor.canExecute(request))
        val error = assertFailsWith<IllegalArgumentException> { executor.execute(request) }
        assertTrue(error.message.orEmpty().contains("Obsolete Sunlight Raise +3"))
    }

    @Test
    fun legacyCardEffectDoesNotBecomeAnAliasForStrongerCurrentVersion() {
        val converter = GameEffectConverter()
        assertEquals(GameEffect.RAISE_ALL_D8S_PLUS_1, converter("Raise all your D8s +1"))
        assertEquals(GameEffect.RAISE_ALL_D8S_PLUS_2, converter("Raise all your D8s +2"))
        assertFalse(GameEffect.RAISE_ALL_D8S_PLUS_2 in CardEffectReadiness.pending)
        assertTrue(DefaultGameEffectExecutor().supports(GameEffect.RAISE_ALL_D8S_PLUS_2))
    }
}
