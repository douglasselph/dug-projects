package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Flowers C (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md) in Cultivation.
 *
 * Bursting Blossom, Forget-Me-Not and Queen's Blossom (when it takes the Vine) must activate one Ready Vine
 * that can act; it is worth its gain now less its hold-for-Battle cost, as the Vines C chained Root.
 * - Bursting Blossom: the Vine, then one Draw per die at its maximum (the Vine's own max counted), up to 2.
 * - Forget-Me-Not: the biggest Discard die used now, worth a Draw of its size (designer: "gain that 10.5").
 * - Queen's Blossom: a Draw, then the better of a second Draw and the Vine (designer: the Vine mid-game;
 *   with Battle next, Draw and keep the Vine).
 * O Edelweiss is planned by `BattleOEdelweissAnalyzer` (designer: flip a Spent Root Cause up and play it).
 */
object FlowersCCardPlay {
    val BURSTING = GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA
    val FORGET_ME_NOT = GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE
    val QUEEN = GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE
    val EDELWEISS = GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE
    val VINE_CHAIN: Set<GameEffect> = setOf(BURSTING, FORGET_ME_NOT, QUEEN)

    /** Vine effects that set a die to its maximum, so Bursting Blossom counts one more die at max. */
    private val SETS_MAX = setOf(GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX, GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT)

    fun sourceId(context: DecisionContext, effect: GameEffect): CreatureCardId? =
        context.self.board.creature.firstOrNull { it.isFaceUp && it.effect == effect }?.id

    /** The Vine the chain must activate and its value (points), or null with none Ready. */
    fun chainedVine(
        context: DecisionContext,
        effect: GameEffect,
        registry: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
    ): Pair<CreatureCardView, Int>? = VinesCCardPlay.chained(context, sourceId(context, effect), PlantType.VINE, registry, policy)

    /** Bursting Blossom's Draws: dice at their maximum after [vine] acts, up to 2. */
    fun burstingDraws(context: DecisionContext, vine: CreatureCardView?): Int {
        val hand = context.self.board.hand
        val atMax = hand.count { it.value == it.sides }
        val setsOne = vine != null && vine.effect in SETS_MAX && hand.any { it.value < it.sides }
        return minOf(2, atMax + if (setsOne) 1 else 0)
    }

    /** Sides of the biggest die in the Discard, or null when it is empty. */
    fun bestDiscardSides(context: DecisionContext): Int? = context.self.board.discard.maxOfOrNull { it.sides }
}
