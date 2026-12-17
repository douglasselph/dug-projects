package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.CultivationSupportPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import kotlin.math.max
import kotlin.math.min

/**
 * Roots B: the agreed human play for Root Double Down, Root Four More, Root Well and
 * Root Kindred (doc/policies/human-baseline/CARD_PLAY_GUIDE.md). Battle Strike
 * projections live in `RootsBBattlePriority`.
 */
object RootsBCardPlay {
    /** Double Down: below this many pips, and with no draw, a human keeps the card. */
    const val DOUBLE_DOWN_MIN_PIPS = 3.0
    const val DOUBLE_DOWN_TOO_SMALL = -15
    /** Nothing to raise and nothing to draw: a human keeps the card Ready. */
    const val DOUBLE_DOWN_NOTHING = -40
    const val KINDRED_NO_RAISE = -30
    const val ROOT_WELL_NO_WATER = -25

    /**
     * The die a Draw takes next: the smallest Supply die, or the smallest Discard die once
     * the Supply is empty (it is recycled). Its expected face is what Double Down's bonus
     * draw is worth (designer: about one average Supply die). Zero when nothing can be drawn.
     */
    fun drawBonusPips(context: DecisionContext): Double {
        val board = context.self.board
        val sides = board.supply.minOfOrNull { it.sides } ?: board.discard.minOfOrNull { it.sides } ?: return 0.0
        return DieValueHeuristics.expectedRoll(sides)
    }

    fun doubleDownReachesMax(sides: Int, value: Int): Boolean = min(sides, value * 2) == sides

    /** Pips Double Down adds to one die, plus the bonus draw when the doubled die shows its max. */
    fun doubleDownPips(context: DecisionContext, sides: Int, value: Int): Double =
        (min(sides, value * 2) - value) + if (doubleDownReachesMax(sides, value)) drawBonusPips(context) else 0.0

    /** Kindred: what copying [sourceValue] onto a die does to it; negative means it lowers the die. */
    fun kindredGain(targetSides: Int, targetValue: Int, sourceValue: Int): Int =
        if (sourceValue > targetSides) Int.MIN_VALUE else sourceValue - targetValue

    /** Best gain of any legal Kindred copy among [dice] (sides to value); null with fewer than two dice. */
    fun bestKindredGain(dice: List<Pair<Int, Int>>): Int? =
        dice.indices.flatMap { t ->
            dice.indices.filter { it != t }.map { s -> kindredGain(dice[t].first, dice[t].second, dice[s].second) }
        }.filter { it != Int.MIN_VALUE }.maxOrNull()

    enum class WaterUse { REFRESH, REROLL }

    data class RootWellPlan(val use: WaterUse, val supportScore: Int, val activation: PriorityScore)

    /**
     * Root Well in Cultivation: the best use of the Water it makes available now, scored with
     * the same Support scores the Human Baseline later uses to spend it, against the Build
     * `Done` benchmark. Root Well is assumed spent, so a Refresh readies it too. Null when no
     * Water can be spent this round (same-round Water switched off, or none held or in the Grove).
     */
    fun rootWellPlan(
        context: DecisionContext,
        rootWell: CreatureCardView,
        cardScorers: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy,
        base: Int
    ): RootWellPlan? {
        val board = context.self.board
        val gainsNow = context.grove.rootWellWaterSameRound && context.grove.water > 0
        val usable = board.spendableWater + if (gainsNow) 1 else 0
        if (usable <= 0) return null
        val after = context.copy(self = context.self.copy(board = board.copy(
            water = board.water + if (context.grove.water > 0) 1 else 0,
            pendingWater = board.pendingWater + if (!gainsNow && context.grove.water > 0) 1 else 0,
            creature = board.creature.map { if (it.id == rootWell.id) it.copy(facing = CreatureCard.Facing.FACE_DOWN) else it }
        )))
        val refresh = CultivationSupportPriority.score(after, SupportAction.UseWaterRefresh, cardScorers, policy).total
        val hand = board.hand.map { HandDieChoice(it.index, it.sides, it.value) }
        val reroll = SupportAction.UseWaterReroll.choices(hand, enhanced = true)
            .maxOfOrNull { CultivationSupportPriority.score(after, it, cardScorers, policy).total }
        val use = if (reroll == null || refresh >= reroll) WaterUse.REFRESH else WaterUse.REROLL
        val best = max(refresh, reroll ?: Int.MIN_VALUE)
        val done = policy.cultivationDoneScore(context)
        return RootWellPlan(use, best, PriorityScore(base).adjusted(best - done,
            "Best Water use now (${use.name.lowercase()}) against the Done benchmark"))
    }
}
