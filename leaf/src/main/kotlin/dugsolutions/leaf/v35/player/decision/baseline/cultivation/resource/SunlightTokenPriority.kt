package dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.baseline.context.PhaseProximity
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType
import kotlin.math.roundToInt

/**
 * Value of ACQUIRING a Sunlight token during Cultivation, not the value of an
 * obsolete Raise +3. Battle spending is evaluated separately by
 * SunlightBattleSpendingValue using the actual funded Main Action.
 *
 * On the one value scale (35 + 4 per pip, as DrawPriority); the token's pip
 * worth comes from the weights file, set by designer scenarios (R-12).
 * Random decision variability is intentionally deferred to the shared DV layer.
 */
object SunlightTokenPriority {
    private const val DRAW_COMPARISON_ORIGIN = PipScale.ORIGIN
    private const val PRIORITY_PER_PIP = PipScale.POINTS_PER_PIP

    data class Observation(
        val battlesRemaining: Int,
        val roundsUntilBattle: Int?,
        val sunlightHeld: Int,
        val estimatedPipValue: Double,
        val finalPriority: Int
    )

    /** Weights file: sunlight, sunlight.battle_next, sunlight.per_held, sunlight.surplus (pips). */
    fun observe(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Observation {
        val remaining = context.progress.battleRoundsRemaining
            ?: context.progress.upcomingRoundTypes.count { it == RoundCardType.BATTLE }
        val untilBattle = PhaseProximity.roundsUntilBattle(context)
        val held = context.self.board.sunlight
        val estimate = when {
            remaining <= 0 -> 0.0
            held >= remaining -> weights["sunlight.surplus"] // token is surplus relative to remaining Battles
            else -> (weights["sunlight"] + (if (untilBattle == 1) weights["sunlight.battle_next"] else 0.0) +
                held * weights["sunlight.per_held"]).coerceAtLeast(weights["sunlight.surplus"])
        }
        return Observation(
            battlesRemaining = remaining,
            roundsUntilBattle = untilBattle,
            sunlightHeld = held,
            estimatedPipValue = estimate,
            finalPriority = if (remaining <= 0) 0
                else DRAW_COMPARISON_ORIGIN + (PRIORITY_PER_PIP * estimate).roundToInt()
        )
    }

    fun score(context: DecisionContext): PriorityScore {
        val observation = observe(context)
        if (observation.battlesRemaining <= 0) return PriorityScore(0)
            .adjusted(0, "No remaining Battle in which to spend a Sunlight token")
        return PriorityScore(DRAW_COMPARISON_ORIGIN)
            .adjusted(
                observation.finalPriority - DRAW_COMPARISON_ORIGIN,
                "Gain one Sunlight token: ${observation.estimatedPipValue} future-action pip equivalents"
            )
    }
}
