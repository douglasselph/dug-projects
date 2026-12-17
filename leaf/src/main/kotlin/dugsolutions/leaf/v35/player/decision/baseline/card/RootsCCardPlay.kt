package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.LegacyPreferenceBridge
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.random.die.DieSides
import kotlin.math.roundToInt

/**
 * Roots C (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md), the first cards scored on the one value
 * scale: expected pips gained, with the same points per pip and origin as a Cultivation Draw
 * (35 + 4 per expected pip of the next die). A card gaining nothing scores the Draw origin, below
 * any real Draw and the Done benchmark, so it is held. Long-term value, such as keeping a bigger die
 * after Root Awakening, is left to the trained players (designer, 17 Dec).
 */
object RootsCCardPlay {
    /** The Cultivation base every Roots C card starts from: a Draw of a die worth nothing. */
    const val ORIGIN = LegacyPreferenceBridge.CULTIVATION_DRAW_ORIGIN

    val EFFECTS: Set<GameEffect> = setOf(
        GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
        GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
        GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
        GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE
    )

    fun points(pips: Double): Int = (pips * LegacyPreferenceBridge.POINTS_PER_EXPECTED_PIP).roundToInt()

    /** Root on a Roll keeps the first result of 3 or more, which averages (3 + max) / 2. */
    fun onARollGain(sides: Int, value: Int): Double =
        if (sides < 3) Double.NEGATIVE_INFINITY else (3 + sides) / 2.0 - value

    /** Root Cause: opposite face minus the current face; D4s cannot be flipped. */
    fun causeGain(sides: Int, value: Int): Double? =
        DieValueHeuristics.flippedValue(sides, value)?.let { (it - value).toDouble() }

    /** Root Awakening: the new die is rolled and used now, so its average minus the current face. */
    fun awakeningGain(context: DecisionContext, sides: Int, value: Int): Double? {
        val upgraded = DieValueHeuristics.conditionalAwakeningUpgradeSides(sides, value, context.grove.graftBed) ?: return null
        if (context.grove.graftBed.isNotEmpty() && (context.grove.graftBed[DieSides.from(upgraded)] ?: 0) <= 0) return null
        return DieValueHeuristics.expectedRoll(upgraded) - value
    }

    /**
     * Root Appreciation in Cultivation: the gain in what held Worms add to a purchase. The new Worm
     * and every held Worm are worth 1 more this round: (worms + 1) x (value + 1) - worms x value.
     */
    fun appreciationGain(worms: Int, wormValue: Int): Double =
        ((worms + 1) * (wormValue + 1) - worms * wormValue).toDouble()
}
