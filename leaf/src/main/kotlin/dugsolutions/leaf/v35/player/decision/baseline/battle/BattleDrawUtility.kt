package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import kotlin.math.roundToInt

/**
 * Battle-specific Draw value: each face the die may roll is placed in its best
 * currently legal Strike row, and the faces are averaged. The face value is NOT multiplied by the old
 * Cultivation-specific four-points-per-pip coefficient.
 *
 * Non-tactical benefit of gaining an extra Battle die is valued at one
 * decision point per expected pip. The existing Strike projector supplies
 * tactical win/tie/wound benefit once (including Strike VP, never twice).
 */
internal object BattleDrawUtility {
    private const val ORIGIN = BattleUtilityPolicy.ORIGIN

    fun score(
        context: DecisionContext,
        evaluator: BattleConsequenceEvaluator = BattleConsequenceEvaluator()
    ): PriorityScore {
        val sides = context.self.board.supply.minOfOrNull { it.sides }
            ?: context.self.board.discard.minOfOrNull { it.sides }
            ?: return PriorityScore(0).adjusted(0, "No drawable Battle die")
        val expected = (sides + 1) / 2.0
        // NORMAL Battle Draw resolves roll rewards before its new die is placed.
        // The resource option is independent of Strike VP; count it exactly once.
        val rewardOption = BattleDrawRollRewardUtility.expected(context, sides)
        val intrinsic = PriorityScore(ORIGIN).adjusted(
            (expected + rewardOption).roundToInt(),
            "Battle D$sides expected pips and available roll rewards (not Cultivation x4)"
        )
        // The die is placed after it is rolled, so each face takes its own best Strike; average over the faces.
        // Scoring the average roll as if it were certain made a likely win equal to a sure one (designer, 23 Dec 2026).
        val outcomes = (1..sides).mapNotNull { face ->
            evaluator.placedDie(context, face.toDouble(), BattleAnalysisMode.EXPECTED)
                .filter { it.legal }.maxOfOrNull { it.tacticalPreference }
        }
        if (outcomes.isEmpty()) return intrinsic.adjusted(0, "No projectable legal Strike row")
        return intrinsic.adjusted(
            outcomes.average().roundToInt(),
            "Projected Battle Strike consequence, averaged over the die's faces; Strike VP included once"
        )
    }
}
