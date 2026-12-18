package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Critter
import kotlin.math.max

/**
 * Flowers B (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md) in Cultivation, in pips.
 * Battle projections live in `FlowersBBattlePriority`.
 *
 * - Bloom Backflip: the best own opposite-face flip (never a D4).
 * - Gust of Petals: one required reroll per distinct die size; each goes to the die with most expected gain,
 *   and rerolls left over repeat an already rerolled die (no expected change).
 * - Petal To Die 4: the D4 drawn and used now, `vp` per Petal grafted (1 VP per owned D4); the lasting D4 in
 *   the dice is ignored (designer: Petal beats a D6 Draw). D4s in hand below a Draw are cycled.
 * - Bee-loved Bloom: the Bee kept for later is worth its +2. Its +2 per Bee this round counts only when spending
 *   the Bees now reaches a higher Buy cost (designer: otherwise a D6 Draw wins and the Bloom is held).
 *   A steal also takes `deny.share` of the owner's Bee.
 */
object FlowersBCardPlay {
    val BACKFLIP = GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE
    val GUST = GameEffect.REROLL_PER_DISTINCT_SIZE
    val PETAL = GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S
    val BEE_LOVED = GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT

    private val BEE_PIPS = VinesBCardPlay.critterPips(Critter.BEE).toDouble()

    /** Expected total gain of [count] required rerolls over dice ([sides] to [value]), in pips. */
    fun gustPips(dice: List<Pair<Int, Int>>, count: Int): Double =
        dice.map { (sides, value) -> DieValueHeuristics.expectedRoll(sides) - value }
            .filter { it > 0.0 }.sortedDescending().take(count).sum()

    /** Gust's reroll count: distinct die sizes in [dice]. */
    fun gustCount(sides: List<Int>): Int = sides.distinct().size

    /** Expected gain of having a D4 that may be cycled for a Draw worth [draw]: E[max(0, draw - D4)]. */
    fun cycledD4Pips(draw: Double): Double = (1..4).sumOf { max(0.0, draw - it) } / 4.0

    /** Petals grafted (this one included): each scores 1 VP per owned D4. */
    fun petals(context: DecisionContext): Int =
        context.self.board.creature.count { it.scoringRule == PlantScoringRule.PerOwnedD4 }.coerceAtLeast(1)

    /** Petal's VP for the D4 gained, at the VP pip worth. */
    fun petalVpPips(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double =
        petals(context) * CardScoringHelpers.vpPips(context, weights)

    /** Petal's optional cycling: the new D4 and each D4 in hand below a Draw are swapped for one. */
    fun petalCyclePips(context: DecisionContext): Double {
        val draw = RootsBCardPlay.drawBonusPips(context)
        if (draw <= 0.0) return 0.0
        return cycledD4Pips(draw) + context.self.board.hand.filter { it.sides == 4 }.sumOf { max(0.0, draw - it.value) }
    }

    /** Pips of taking a Bee from the Grove ([ownerId] null) or an opponent, or null when there is none. */
    fun beeSourceValue(context: DecisionContext, ownerId: PlayerId?, weights: PipEquivalents = PipEquivalents.current): Double? {
        if (ownerId == null) return if (context.grove.bees > 0) BEE_PIPS else null
        if (context.opponents.none { it.id == ownerId && it.board.bees > 0 }) return null
        return BEE_PIPS + weights["deny.share"] * BEE_PIPS
    }

    /** The best Bee source's pips (steal first), or 0 with no Bee to take. */
    fun bestBeeSource(context: DecisionContext): Double =
        (listOf(beeSourceValue(context, null)) + context.opponents.map { beeSourceValue(context, it.id) })
            .filterNotNull().maxOrNull() ?: 0.0

    /** Buy power the Bees add this round with Bee-loved Bloom: +2 on each held, and the gained Bee at its boosted worth. */
    fun beeBoostPower(context: DecisionContext): Int {
        val board = context.self.board
        val gained = if (bestBeeSource(context) > 0.0) board.beeValue + 2 else 0
        return 2 * board.bees + gained
    }

    /** True when spending the Bees now, boosted, reaches a higher Buy cost than without the Bloom. */
    fun beeBoostReachesNewCost(context: DecisionContext): Boolean {
        val power = PurchaseThresholdHeuristics.purchasingPower(context.self.board)
        val tiers = PurchaseThresholdHeuristics.availableCostTiers(context.grove)
        return PurchaseThresholdHeuristics.change(power, power + beeBoostPower(context), tiers).tierSteps > 0
    }
}
