package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.context.PhasePreservationValue
import dugsolutions.leaf.v35.player.decision.baseline.projection.VineFirstStepProjection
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

    /** Roots that must change a die once activated, so a chain can be forced to lose by them. */
    val CAN_LOSE: Set<GameEffect> = setOf(
        GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS, GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE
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
        VinesACardPlay.measuredGain(context, root, registry, laterRound = true, forced = root.effect in CAN_LOSE) + holdCost(context, root, registry, policy)

    /**
     * The Root the chain activates (the best value; the activation is mandatory) and its value, or null. The Root is
     * measured on the dice as [effect]'s own step leaves them (designer, 23 Dec 2026).
     */
    fun chainedRoot(
        context: DecisionContext,
        effect: GameEffect,
        sourceId: CreatureCardId?,
        registry: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
    ): Pair<CreatureCardView, Int>? = chained(VineFirstStepProjection.after(context, effect, firstStepDie(context, effect)), sourceId, PlantType.ROOT, registry, policy)

    /** The die the Vine's own step sets to its maximum or discards in Cultivation, as its target choice picks it. */
    private fun firstStepDie(context: DecisionContext, effect: GameEffect): Int? = when (effect) {
        GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT ->
            context.self.board.hand.filter { it.sides <= 12 }.maxByOrNull { it.sides - it.value }?.index
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT -> context.self.board.hand.minByOrNull { it.value }?.index
        else -> null
    }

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
