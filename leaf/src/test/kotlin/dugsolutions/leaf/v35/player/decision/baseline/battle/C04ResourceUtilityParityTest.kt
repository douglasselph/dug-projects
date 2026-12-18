package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class C04ResourceUtilityParityTest {
    private val empty = DecisionContext.EMPTY.copy(phase = RoundCardType.BATTLE)

    @Test fun `a die gained to the Discard is worthless with no Cultivation round left`() {
        val last = empty.copy(progress = empty.progress.copy(battleRoundsRemaining = 1, cultivationRoundsRemaining = 0))
        assertEquals(0, BattleRoundEffectPriority.score(last, GameEffect.GAIN_D20_TO_DISCARD).total)
    }

    @Test fun `a die gained to the Discard is worth a quarter of its average per Cultivation round left`() {
        val two = empty.copy(progress = empty.progress.copy(cultivationRoundsRemaining = 2))
        val four = empty.copy(progress = empty.progress.copy(cultivationRoundsRemaining = 4))
        assertEquals(10.5 * 0.25 * 2, BattleRoundEffectPriority.lastingDiePips(two, 20), 1e-9)
        assertEquals(35 + 11, BattleRoundEffectPriority.score(four, GameEffect.GAIN_D20_TO_DISCARD).total) // 10.5 rounds to 11
    }

    @Test fun `unavailable Wisp and nonexistent opponent transfer do not inherit base priority`() {
        assertEquals(0, BattleRoundEffectPriority.score(empty, GameEffect.GAIN_ONE_WISP).total)
        assertEquals(0, BattleRoundEffectPriority.score(empty, GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS).total)
    }

    @Test fun `immediate VP and zero value Round effects do not pretend to be Strike transitions`() {
        assertEquals(40, BattleRoundEffectPriority.score(empty, GameEffect.GAIN_ONE_VP).total)
        // Two Worms held at `worm.held` each (Round cards, 17 Dec), when the Grove has them.
        assertEquals(0, BattleRoundEffectPriority.score(empty.copy(grove = empty.grove.copy(worms = 0)), GameEffect.GAIN_TWO_WORMS).total)
    }
}
