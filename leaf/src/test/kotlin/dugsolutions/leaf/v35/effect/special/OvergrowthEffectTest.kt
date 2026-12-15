package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.effect.EffectTestFixture
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.random.die.DieSides
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OvergrowthEffectTest {

    private val effect = OvergrowthEffect()
    private val nested = GameEffectExecutor { }

    @Test
    fun skipsMissingSizesAndUsesSecondAvailableLargerSizeNow() {
        val old = FixedEffectDie(4, 4)
        val actor = EffectTestFixture.player(1, hand = listOf(old))
        val game = EffectTestFixture.game(actor, EffectTestFixture.player(2))

        empty(game, DieSides.D6)
        empty(game, DieSides.D10)
        empty(game, DieSides.D12)
        /* Remaining larger sizes above D4 are D8 then D20. */

        val request = EffectTestFixture.request(
            game,
            actor,
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW
        )

        assertTrue(effect.canExecute(request))
        effect.execute(request, nested)

        assertEquals(1, actor.dice.handSize)
        assertEquals(20, actor.dice.hand.single().sides)
        assertEquals(0, actor.dice.discardSize)
        assertEquals(1, game.grove.graftBed.count(DieSides.D4))
        assertEquals(9, game.grove.graftBed.count(DieSides.D8))
        assertEquals(8, game.grove.graftBed.count(DieSides.D20))
        assertTrue(game.chronicle.entries.any {
            it is GameEntry.DieRolled && it.playerId == actor.id
        })
    }

    @Test
    fun oneAvailableSizeWorksInBothPhasesAndNoSizeIsIllegal() {
        val old = FixedEffectDie(4, 4)
        val actor = EffectTestFixture.player(1, hand = listOf(old))
        val other = EffectTestFixture.player(2)
        val game = EffectTestFixture.game(actor, other)
        empty(game, DieSides.D6)
        empty(game, DieSides.D8)
        empty(game, DieSides.D10)
        empty(game, DieSides.D12)

        val request = EffectTestFixture.request(
            game,
            actor,
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW
        )

        val battleState = BattleState(listOf(actor, other))
        battleState.grid.placeDie(actor, StrikeRow.TOP, old)
        val battle = request.copy(phase = GameEffectPhase.BATTLE, battleState = battleState)
        assertTrue(effect.canExecute(request))
        assertTrue(effect.canExecute(battle))
        empty(game, DieSides.D20)
        assertFalse(effect.canExecute(request))
        assertFalse(effect.canExecute(battle))
        assertTrue(actor.dice.hand.single() === old)
    }

    @Test
    fun battleUpgradePreservesOriginalStrikeSquare() {
        val old = FixedEffectDie(4, 4)
        val actor = EffectTestFixture.player(1, hand = listOf(old))
        val other = EffectTestFixture.player(2)
        val game = EffectTestFixture.game(actor, other)
        empty(game, DieSides.D6)
        empty(game, DieSides.D10)
        empty(game, DieSides.D12)
        /* D8 then D20 are the two available larger steps. */

        val battleState = BattleState(listOf(actor, other))
        battleState.grid.placeDie(
            actor,
            StrikeRow.BOTTOM,
            old
        )

        val request = EffectTestFixture.request(
            game,
            actor,
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW
        ).copy(
            phase = GameEffectPhase.BATTLE,
            battleState = battleState
        )

        assertTrue(effect.canExecute(request))
        effect.execute(request, nested)

        val replacement = actor.dice.hand.single()
        assertEquals(20, replacement.sides)
        assertEquals(
            StrikeRow.BOTTOM,
            battleState.grid.locationOf(replacement)?.row
        )
        assertEquals(null, battleState.grid.locationOf(old))
        assertEquals(1, game.grove.graftBed.count(DieSides.D4))
    }

    private fun empty(
        game: dugsolutions.leaf.v35.game.Game,
        sides: DieSides
    ) {
        while (game.grove.graftBed.take(sides)) {
            // drain stack
        }
    }
}
