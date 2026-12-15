package dugsolutions.leaf.v35.battle

import kotlin.math.ceil

/** v39-01 p. 15. Apply once per leader, after excluding an all-player tie. */
object StrikeScoring {
    const val VERSION = "v39-01-attack-ceil-5"

    /** Keep projected fractional totals until the final rounding step. */
    fun award(attackTotal: Double): Int = ceil(attackTotal / 5.0).toInt().coerceAtLeast(0)
}
