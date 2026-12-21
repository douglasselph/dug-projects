package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import kotlin.math.max

/**
 * Flowers B in Battle (designer-agreed 17 Dec 2026), 1 point per pip of Strike margin, a VP at `vp`:
 * - Bloom Backflip: the best own flip plus the best flip of an opponent's die in a later Strike, by projection.
 * - Gust of Petals: one reroll per distinct die size on the dice with most expected gain; one may instead hit
 *   the opposing die showing most above its average.
 * - Petal To Die 4: the D4 placed in its best Strike, its VP, and D4s below a Draw cycled.
 * - Bee-loved Bloom: the Bee gained or stolen, and every Bee placed at its boosted worth for free.
 */
class FlowersBBattlePriority(
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    private val weights: PipEquivalents = PipEquivalents.current
) {
    private val origin = BattleUtilityPolicy.ORIGIN
    private val raises = RootsBBattlePriority(policy)
    private val changes = BattleDeterministicStrikeRowTargetAnalyzer(policy)

    private data class Die(val row: StrikeRow, val ownerId: PlayerId, val handIndex: Int, val sides: Int, val value: Int)

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (context.battle == null) return null
        return when (effect) {
            FlowersBCardPlay.BACKFLIP -> backflip(context)
            FlowersBCardPlay.GUST -> gust(context)
            FlowersBCardPlay.PETAL -> petal(context)
            FlowersBCardPlay.BEE_LOVED -> beeLoved(context)
            else -> null
        }
    }

    private fun openDice(context: DecisionContext): List<Die> =
        context.battle?.rows.orEmpty().filterNot { it.closed }.flatMap { row ->
            row.players.filterNot { it.withdrawn }.flatMap { p -> p.dice.map { Die(row.row, p.playerId, it.handIndex, it.sides, it.value) } }
        }

    /** Tactical value of signed die changes, own and opposing, judged together. */
    private fun tactical(context: DecisionContext, dice: List<Pair<Die, Double>>, mode: BattleAnalysisMode): Double {
        if (dice.isEmpty()) return 0.0
        val own = dice.filter { it.first.ownerId == context.self.id }.groupBy({ it.first.row }, { it.second }).mapValues { it.value.sum() }
        val opposing = dice.filter { it.first.ownerId != context.self.id }.groupBy { it.first.row }
            .mapValues { (_, list) -> list.groupBy({ it.first.ownerId }, { it.second }).mapValues { it.value.sum() } }
        return changes.dieChanges(context, Unit, own, opposing, mode)?.tacticalValue ?: 0.0
    }

    private fun flipChange(d: Die) = (d.sides + 1 - 2 * d.value).toDouble()

    private fun backflip(context: DecisionContext): PriorityScore {
        val dice = openDice(context).filter { it.sides > 4 && it.value in 1..it.sides }
        val own = dice.filter { it.ownerId == context.self.id }
            .maxOfOrNull { tactical(context, listOf(it to flipChange(it)), BattleAnalysisMode.DETERMINISTIC) } ?: 0.0
        val later = context.battle?.rows.orEmpty().filterNot { it.closed }.drop(1).map { it.row }.toSet()
        val opponent = dice.filter { it.ownerId != context.self.id && it.row in later }
            .maxOfOrNull { tactical(context, listOf(it to flipChange(it)), BattleAnalysisMode.DETERMINISTIC) } ?: 0.0
        return BattleProjectedActionScore.fromCompleteProjection(max(0.0, own) + max(0.0, opponent),
            "Best own flip, and an opponent's die flipped in a later Strike")
    }

    private fun gust(context: DecisionContext): PriorityScore {
        val dice = openDice(context)
        val mine = dice.filter { it.ownerId == context.self.id }
        val count = FlowersBCardPlay.gustCount(mine.map { it.sides })
        if (count == 0) return PriorityScore(origin - 100).adjusted(0, "No die to reroll")
        fun change(d: Die) = DieValueHeuristics.expectedRoll(d.sides) - d.value
        val ownBest = mine.map { it to change(it) }.filter { it.second > 0.0 }.sortedByDescending { it.second }
        val opposing = dice.filter { it.ownerId != context.self.id }.map { it to change(it) }.filter { it.second < 0.0 }
        val ownOnly = tactical(context, ownBest.take(count), BattleAnalysisMode.EXPECTED)
        val withOpponent = opposing.maxOfOrNull { tactical(context, ownBest.take(count - 1) + it, BattleAnalysisMode.EXPECTED) } ?: 0.0
        return BattleProjectedActionScore.fromCompleteProjection(max(ownOnly, withOpponent),
            "$count rerolls on the dice with most to gain, one perhaps on an opposing die")
    }

    private fun petal(context: DecisionContext): PriorityScore {
        if ((context.grove.graftBed[dugsolutions.leaf.v35.random.die.DieSides.D4] ?: 0) <= 0) {
            return PriorityScore(origin - 100).adjusted(0, "No D4 in the Grove")
        }
        val placed = BattleDiePlacementAnalyzer()(context, DieValueHeuristics.expectedRoll(4), BattleAnalysisMode.EXPECTED)
            .maxOfOrNull { it.tacticalValue } ?: return PriorityScore(origin - 100).adjusted(0, "No open Strike Square")
        val draw = RootsBCardPlay.drawBonusPips(context)
        val cycled = openDice(context).filter { it.ownerId == context.self.id && it.sides == 4 && it.value < draw }
            .map { it to (draw - it.value) }
        val vp = FlowersBCardPlay.petals(context) * weights.vp
        return BattleProjectedActionScore.fromCompleteProjection(
            placed + tactical(context, cycled, BattleAnalysisMode.EXPECTED) + vp,
            "A D4 placed in its best Strike, its VP, and low D4s cycled"
        )
    }

    private fun beeLoved(context: DecisionContext): PriorityScore {
        val board = context.self.board
        val source = FlowersBCardPlay.bestBeeSource(context)
        val bees = board.bees + if (source > 0.0) 1 else 0
        val mine = openDice(context).filter { it.ownerId == context.self.id }
            .map { EffectDieChoice(it.handIndex, it.sides, it.value) }
        fun placed(count: Int, worth: Int): Double =
            if (count == 0) 0.0 else raises.fourMorePlan(context, mine, count * worth, perDieCap = worth)?.second ?: 0.0
        val gain = placed(bees, board.beeValue + 2) - placed(board.bees, board.beeValue)
        val deny = (source - 2.0).coerceAtLeast(0.0)
        return BattleProjectedActionScore.fromCompleteProjection(max(0.0, gain) + deny,
            "Bee gained or stolen; every Bee placed free at +2 more")
    }
}
