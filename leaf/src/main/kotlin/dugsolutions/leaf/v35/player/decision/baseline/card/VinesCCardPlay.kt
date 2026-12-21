package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.context.PhasePreservationValue
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Vines C (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md): each cost-11 Vine does its first step, then must
 * activate one Ready Root that can act, which is then Spent. The chained Root is worth its gain now less its
 * hold-for-Battle cost (designer: with Battle next, save both cards; two rounds away, do not).
 */
object VinesCCardPlay {
    val CHAIN: Set<GameEffect> = setOf(
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
        GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
        GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
        GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT
    )

    fun readyRoots(context: DecisionContext, sourceId: CreatureCardId?): List<CreatureCardView> =
        readyPlants(context, sourceId, PlantType.ROOT)

    /** Ready Plants of [type] other than the source, which a chain may activate. */
    fun readyPlants(context: DecisionContext, sourceId: CreatureCardId?, type: PlantType): List<CreatureCardView> =
        context.self.board.creature.filter { it.isFaceUp && it.type == type && it.id != sourceId }

    /** Hold-for-Battle cost of spending [root] now (zero or negative, Cultivation points). */
    fun holdCost(context: DecisionContext, root: CreatureCardView, registry: HumanBaselineCardScorerRegistry, policy: HumanBaselinePolicy): Int {
        val preservation = PhasePreservationValue(registry, policy = policy)
        return preservation.priorityAdjustment(preservation.observe(context, root), context)
    }

    /**
     * The chained Root in Cultivation: its measured gain now plus its (negative) hold cost. Its Buy-cost
     * reasons are left out: the Vine's own step already counts the Buy cost the turn reaches.
     */
    fun rootValue(context: DecisionContext, root: CreatureCardView, registry: HumanBaselineCardScorerRegistry, policy: HumanBaselinePolicy): Int =
        VinesACardPlay.measuredGain(context, root, registry, laterRound = true) + holdCost(context, root, registry, policy)

    /** The Root the chain activates (the best value; the activation is mandatory) and its value, or null. */
    fun chainedRoot(
        context: DecisionContext,
        sourceId: CreatureCardId?,
        registry: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
    ): Pair<CreatureCardView, Int>? = chained(context, sourceId, PlantType.ROOT, registry, policy)

    /** The Ready Plant of [type] a mandatory chain activates (the best value) and its value, or null. */
    fun chained(
        context: DecisionContext,
        sourceId: CreatureCardId?,
        type: PlantType,
        registry: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
    ): Pair<CreatureCardView, Int>? =
        readyPlants(context, sourceId, type).map { it to rootValue(context, it, registry, policy) }.maxByOrNull { it.second }
}
