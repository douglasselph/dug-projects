package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.battle.domain.BattleSquare
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.LegacyPreferenceBridge
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.BattleDieView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import dugsolutions.leaf.v35.player.decision.effect.EffectDiePairChoice
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Roots B in Battle (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md): activation and target
 * choice for Root Double Down, Root Four More, Root Kindred and Root Well use the shared
 * Strike-row projection, so the activation score and the later target agree.
 */
class RootsBBattlePriority(
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    private val ownTotal: BattleOwnTotalChangeAnalyzer = BattleOwnTotalChangeAnalyzer(policy),
    private val setDieToMatch: BattleSetDieToMatchAnalyzer = BattleSetDieToMatchAnalyzer(policy)
) {
    companion object {
        val EFFECTS: Set<GameEffect> = setOf(
            GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
            GameEffect.DISTRIBUTE_FOUR_RAISES,
            GameEffect.SET_DIE_TO_MATCH_ANOTHER,
            GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT
        )
        private const val ORIGIN = BattleUtilityPolicy.ORIGIN
        private const val NOTHING_TO_GAIN = -100
        private const val NO_WATER = -30
        private const val FOUR_MORE_RAISES = 4
    }

    private data class Located(val row: StrikeRow, val die: BattleDieView)

    /** Battle Main activation score, or null for other effects. */
    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (context.battle == null) return null
        val dice = openDice(context)
        return when (effect) {
            GameEffect.DOUBLE_DIE_DRAW_IF_MAX ->
                dice.maxOfOrNull { doubleDownValue(context, it.row, it.die.handIndex, it.die.sides, it.die.value) }
                    ?.let { PriorityScore(ORIGIN).adjusted(it, "Best Double Down Strike consequence, with the bonus draw at a max") }
            GameEffect.DISTRIBUTE_FOUR_RAISES ->
                fourMorePlan(context, dice.map { EffectDieChoice(it.die.handIndex, it.die.sides, it.die.value) }, FOUR_MORE_RAISES)
                    ?.let { (_, tactical) -> BattleProjectedActionScore.fromCompleteProjection(tactical, "Best four-Raise plan across Strikes") }
            GameEffect.SET_DIE_TO_MATCH_ANOTHER -> {
                val best = dice.flatMap { target -> dice.mapNotNull { source -> kindredTactical(context, source.die, target.die) } }.maxOrNull()
                if (best == null) PriorityScore(ORIGIN).adjusted(NOTHING_TO_GAIN, "No Kindred copy raises a die")
                else BattleProjectedActionScore.fromCompleteProjection(best, "Best upward Kindred copy")
            }
            GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT -> rootWellScore(context, dice)
            else -> null
        }
    }

    /** Double Down target: the doubled die's Strike consequence plus the bonus draw when it lands on its max. */
    fun doubleDownTarget(context: DecisionContext, choice: EffectDieChoice): PriorityScore? {
        val row = rowFor(context, choice.index) ?: return null
        return PriorityScore(ORIGIN).adjusted(doubleDownValue(context, row, choice.index, choice.sides, choice.value), "Double Down")
    }

    /**
     * Four More: the best way to spend [remaining] Raises over [legal] dice together, judged by the
     * Strike projection; returns raises per hand index and its tactical value. Re-planned at each
     * Raise, so the first die of the plan is always consistent with the whole plan.
     */
    fun fourMorePlan(
        context: DecisionContext,
        legal: List<EffectDieChoice>,
        remaining: Int,
        /** Most Raises one die may take (Saplink Trellis: one per Root or Vine). */
        perDieCap: Int = Int.MAX_VALUE
    ): Pair<Map<Int, Int>, Double>? {
        val dice = legal.mapNotNull { choice -> rowFor(context, choice.index)?.let { choice to it } }
            .filter { (choice, _) -> choice.value < choice.sides }
        if (dice.isEmpty()) return null
        fun room(c: EffectDieChoice) = min(perDieCap, c.sides - c.value)
        val raises = min(remaining, dice.sumOf { (c, _) -> room(c) })
        var best: Pair<Map<Int, Int>, Double>? = null
        fun visit(i: Int, left: Int, chosen: Map<Int, Int>) {
            if (i == dice.size - 1) {
                val (choice, _) = dice[i]
                if (left > room(choice)) return
                val plan = if (left > 0) chosen + (choice.index to left) else chosen
                val byRow = plan.entries.groupBy({ (index, _) -> dice.first { it.first.index == index }.second }, { it.value.toDouble() })
                    .mapValues { it.value.sum() }
                val tactical = ownTotal(context, plan, byRow, BattleAnalysisMode.DETERMINISTIC)?.tacticalValue ?: return
                if (best == null || tactical > best!!.second + 1e-9) best = plan to tactical
                return
            }
            val (choice, _) = dice[i]
            for (n in min(left, room(choice)) downTo 0) visit(i + 1, left - n, if (n > 0) chosen + (choice.index to n) else chosen)
        }
        visit(0, raises, emptyMap())
        return best
    }

    /** The die to raise now: the one given the most Raises in the best plan (lowest hand index on ties). */
    fun fourMoreNext(context: DecisionContext, legal: List<EffectDieChoice>, remaining: Int): EffectDieChoice? {
        val (plan, _) = fourMorePlan(context, legal, remaining) ?: return null
        val index = plan.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).first().key
        return legal.first { it.index == index }
    }

    private fun doubleDownValue(context: DecisionContext, row: StrikeRow, handIndex: Int, sides: Int, value: Int): Int {
        val change = (min(sides, value * 2) - value).toDouble()
        val tactical = ownTotal(context, handIndex, row, change, BattleAnalysisMode.DETERMINISTIC)?.tacticalValue ?: 0.0
        // The engine draws the bonus die only when it has a Strike Square to go to (designer, 20 Dec 2026).
        val draw = if (RootsBCardPlay.doubleDownReachesMax(sides, value) && RootsBCardPlay.drawBonusPips(context) > 0.0 &&
            hasBattleRoom(context)
        ) {
            BattleDrawUtility.score(context).total - ORIGIN
        } else 0
        return LegacyPreferenceBridge.battleTacticalAdjustment(tactical) + draw
    }

    /** Whether a newly drawn die has an open Strike Square with room, as the engine requires. */
    private fun hasBattleRoom(context: DecisionContext): Boolean =
        context.battle?.rows?.any { row ->
            val actor = row.forPlayer(context.self.id)
            !row.closed && actor != null && !actor.withdrawn && actor.dice.size < BattleSquare.MAX_DICE
        } ?: false

    private fun kindredTactical(context: DecisionContext, source: BattleDieView, target: BattleDieView): Double? {
        if (source.handIndex == target.handIndex || source.value > target.sides || source.value <= target.value) return null
        val pair = EffectDiePairChoice(
            source = EffectDieChoice(source.handIndex, source.sides, source.value),
            target = EffectDieChoice(target.handIndex, target.sides, target.value)
        )
        return setDieToMatch(context = context, pair = pair, realization = pair)?.tacticalValue
    }

    /** Kindred when it must be used: the least harmful legal copy, up or down; null when no copy is legal. */
    fun forcedKindred(context: DecisionContext): Double? {
        val dice = openDice(context).map { EffectDieChoice(it.die.handIndex, it.die.sides, it.die.value) }
        return dice.flatMap { source ->
            dice.filter { it.index != source.index && source.value <= it.sides }
                .mapNotNull { target -> EffectDiePairChoice(source, target).let { setDieToMatch(context, it, it)?.tacticalValue } }
        }.maxOrNull()
    }

    /** Root Well: the best two-die Water reroll it makes free, when any Water can be spent this Battle. */
    private fun rootWellScore(context: DecisionContext, dice: List<Located>): PriorityScore {
        val gainsNow = context.grove.rootWellWaterSameRound && context.grove.water > 0
        if (context.self.board.spendableWater + (if (gainsNow) 1 else 0) <= 0) {
            return PriorityScore(ORIGIN).adjusted(NO_WATER, "No Water to spend this Battle")
        }
        val best = dice.indices.flatMap { i -> (i until dice.size).map { j -> listOf(dice[i]) + if (j != i) listOf(dice[j]) else emptyList() } }
            .mapNotNull { pair ->
                val byRow = pair.groupBy({ it.row }, { DieValueHeuristics.expectedRerollGain(it.die.sides, it.die.value) }).mapValues { it.value.sum() }
                ownTotal(context, pair, byRow, BattleAnalysisMode.EXPECTED)?.tacticalValue
            }.maxOrNull() ?: return PriorityScore(ORIGIN).adjusted(NOTHING_TO_GAIN, "No die to reroll")
        return BattleProjectedActionScore.fromCompleteProjection(best, "Best free two-die Water reroll")
    }

    private fun openDice(context: DecisionContext): List<Located> =
        context.battle?.rows.orEmpty().filterNot { it.closed }.flatMap { row ->
            row.forPlayer(context.self.id)?.takeUnless { it.withdrawn }?.dice.orEmpty().map { Located(row.row, it) }
        }

    private fun rowFor(context: DecisionContext, handIndex: Int): StrikeRow? =
        openDice(context).firstOrNull { it.die.handIndex == handIndex }?.row
}
