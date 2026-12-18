package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardEffect
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Selection-level checks: same Main scorer, no fabricated fixed Round premiums. */
class C04RoundScaleMixedSelectionTest {
    private val context = DecisionContext.EMPTY.copy(
        phase = RoundCardType.BATTLE,
        self = DecisionContext.EMPTY.self.copy(board = DecisionContext.EMPTY.self.board.copy(
            id = PlayerId(0), supply = listOf(DieView(0, 4, 1))
        ))
    )

    private fun round(first: GameEffect) = RoundCard(
        quantity = 1,
        name = "C04_round_scale",
        type = RoundCardType.BATTLE,
        firstEffect = RoundCardEffect("first", "", "", "", null, first),
        secondEffect = RoundCardEffect("second", "", "", "", null, GameEffect.GAIN_ONE_VP),
        backImage = ""
    )

    @Test fun `immediate non Strike VP uses the weights file VP worth rather than fixed 60`() {
        val card = round(GameEffect.GAIN_ONE_VP)
        val vp = BattleMainPriority.score(context, card, BattleMainAction.RoundEffect1)
        val draw = BattleMainPriority.score(context, card, BattleMainAction.Draw)
        assertEquals(40, vp.total) // 35 + vp (5 pips)
        assertEquals(38, draw.total)
        assertTrue(vp.total > draw.total)
        assertTrue(vp.adjustments.any { "non-Strike" in it.reason })
    }

    @Test fun `refresh is not assigned an unsupported fixed 55 premium`() {
        val value = BattleMainPriority.score(context, round(GameEffect.REFRESH_CREATURE), BattleMainAction.RoundEffect1)
        assertEquals(0, value.total)
        assertTrue(value.adjustments.any { "No active" in it.reason || "No available" in it.reason })
    }

    @Test fun `two Worms are worth two held Worms, not a fixed premium`() {
        val value = BattleMainPriority.score(context.copy(grove = context.grove.copy(worms = 2)), round(GameEffect.GAIN_TWO_WORMS), BattleMainAction.RoundEffect1)
        assertEquals(35 + 4, value.total)
    }

    @Test fun `Round and Draw use the same score path across Main stages`() {
        val card = round(GameEffect.GAIN_ONE_VP)
        for (action in listOf(BattleMainAction.Draw, BattleMainAction.RoundEffect1, BattleMainAction.RoundEffect2)) {
            assertEquals(
                BattleFirstMainPriority()(context, card, action).total,
                BattleMainPriority.score(context, card, action).total
            )
        }
    }
}
