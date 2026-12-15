package dugsolutions.leaf.v35.player.decision.baseline.common

import dugsolutions.leaf.v35.game.operation.UpgradeResolver
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.player.decision.context.DieView
import kotlin.math.max
import kotlin.math.min

/**
 * Pure numeric helpers for reasoning about one visible die.
 *
 * These functions deliberately evaluate face value only. Roll Rewards are a
 * separate strategic consideration and should be scored explicitly by the
 * caller rather than hidden inside a die-value calculation.
 */
object DieValueHeuristics {

    /** Expected face value of a fair [sides]-sided die. */
    fun expectedRoll(sides: Int): Double {
        require(sides > 0) { "Die sides must be positive: $sides" }
        return (sides + 1) / 2.0
    }

    /** Actual value gained by Raise +[amount], respecting the die maximum. */
    fun actualRaiseGain(
        sides: Int,
        value: Int,
        amount: Int
    ): Int {
        requireDie(sides, value)
        require(amount >= 0) { "Raise amount cannot be negative: $amount" }
        if (value >= sides) return 0
        return min(sides, value + amount) - value
    }

    fun actualRaiseGain(
        die: DieView,
        amount: Int
    ): Int = actualRaiseGain(die.sides, die.value, amount)

    /** Value gained by setting this die to its normal maximum face. */
    fun setToMaximumGain(
        sides: Int,
        value: Int
    ): Int {
        requireDie(sides, value)
        return max(0, sides - value)
    }

    fun setToMaximumGain(die: DieView): Int =
        setToMaximumGain(die.sides, die.value)

    /**
     * Opposite face for a flippable die, or null for D4 and smaller dice.
     *
     * Flip is a face operation, so a temporarily boosted value above the
     * physical side count is rejected instead of inventing a non-face result.
     */
    fun flippedValue(
        sides: Int,
        value: Int
    ): Int? {
        requireDie(sides, value)
        if (sides <= 4) return null
        require(value <= sides) {
            "Cannot evaluate opposite face for boosted D$sides value $value"
        }
        return (sides + 1) - value
    }

    /** Signed value change from flipping; non-flippable D4s have gain 0. */
    fun flipGain(
        sides: Int,
        value: Int
    ): Int =
        flippedValue(sides, value)?.minus(value) ?: 0

    fun flipGain(die: DieView): Int =
        flipGain(die.sides, die.value)

    /**
     * Next size in the normal one-step Upgrade ladder.
     *
     * This mirrors the fixed normal Upgrade progression used by the rules
     * engine: D4 -> D6 -> D8 -> D10 -> D12 -> D20. Missing Graft Bed sizes
     * are not skipped by a normal one-step Upgrade; legality remains owned by
     * the engine/request that supplies the strategy's legal choices.
     */
    fun nextNormalUpgradeSides(sides: Int): Int? = when (sides) {
        4 -> 6
        6 -> 8
        8 -> 10
        10 -> 12
        12 -> 20
        20 -> null
        else -> null
    }

    fun conditionalAwakeningUpgradeSides(sides: Int, value: Int, bed: Map<DieSides, Int>): Int? =
        if (bed.isEmpty()) conditionalAwakeningUpgradeSides(sides, value)
        else UpgradeResolver.awakeningSize(DieSides.from(sides), value) { (bed[it] ?: 0) > 0 }?.value

    /** Nominal target for partial projections that omit the Graft Bed. */
    fun conditionalAwakeningUpgradeSides(sides: Int, value: Int): Int? {
        val one = nextNormalUpgradeSides(sides) ?: return null
        return if (value == 3) nextNormalUpgradeSides(one) else one
    }

    fun expectedConditionalAwakeningGain(sides: Int, value: Int): Double? =
        conditionalAwakeningUpgradeSides(sides, value)?.let { expectedRoll(it) - value }

    /**
     * Expected signed face-value change for "Upgrade a die; use it now."
     * The replacement has not been rolled yet, so this is mathematical
     * expectation only and never consumes mechanical RNG.
     */
    fun expectedNormalUpgradeUseNowGain(
        sides: Int,
        value: Int
    ): Double? {
        requireDie(sides, value)
        val nextSides = nextNormalUpgradeSides(sides) ?: return null
        return expectedRoll(nextSides) - value
    }

    /** Signed expected face-value change if the current result is rerolled. */
    fun expectedRerollGain(
        sides: Int,
        value: Int
    ): Double {
        requireDie(sides, value)
        return expectedRoll(sides) - value
    }

    fun expectedRerollGain(die: DieView): Double =
        expectedRerollGain(die.sides, die.value)

    /**
     * Signed expected face-value change when rerolling repeatedly until the
     * result is at least [minimum]. Rejection sampling leaves a uniform
     * distribution over the accepted faces [minimum]..[sides].
     */
    fun expectedRerollUntilAtLeastGain(
        sides: Int,
        value: Int,
        minimum: Int
    ): Double {
        requireDie(sides, value)
        require(minimum in 1..sides) {
            "Minimum accepted face must be within the die: $minimum for D$sides"
        }
        val expectedAcceptedFace = (minimum + sides) / 2.0
        return expectedAcceptedFace - value
    }

    /**
     * Expected gain when a reroll may be rejected after it is seen, as with a
     * Butterfly. This is E[max(original, reroll)] - original.
     */
    fun expectedKeepBestRerollGain(
        sides: Int,
        value: Int
    ): Double {
        requireDie(sides, value)
        if (value >= sides) return 0.0

        val gainSum = ((value + 1)..sides).sumOf { rolled ->
            rolled - value
        }
        return gainSum.toDouble() / sides
    }

    fun expectedKeepBestRerollGain(die: DieView): Double =
        expectedKeepBestRerollGain(die.sides, die.value)

    private fun requireDie(
        sides: Int,
        value: Int
    ) {
        require(sides > 0) { "Die sides must be positive: $sides" }
        require(value > 0) { "Die value must be positive: $value" }
    }
}
